package com.example.data.remote

import android.util.Log
import com.example.data.local.AttendanceEntity
import com.example.data.local.StudentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GoogleSheetsApi {

    /**
     * Google Apps Script Web Apps return a 302 redirect for POST requests.
     * Some HTTP clients convert POST to GET upon encountering 302, which loses the payload.
     * This Interceptor ensures that when a 302/307/308 redirect is returned from script.google.com,
     * the request is re-dispatched with the original HTTP method and body to the new Location.
     */
    private val redirectInterceptor = Interceptor { chain ->
        var request = chain.request()
        var response = chain.proceed(request)
        var redirectCount = 0

        while (response.isRedirect && redirectCount < 5) {
            val location = response.header("Location") ?: break
            Log.d("GoogleSheetsApi", "Following redirect (${response.code}) to: $location")
            response.close()

            val newRequestBuilder = request.newBuilder()
                .url(location)

            // If it was a POST, preserve POST with body
            if (request.method.equals("POST", ignoreCase = true) && request.body != null) {
                newRequestBuilder.post(request.body!!)
            }

            request = newRequestBuilder.build()
            response = chain.proceed(request)
            redirectCount++
        }
        response
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(redirectInterceptor)
        .build()

    // Using text/plain avoids CORS preflight and pre-flight parser discrepancies on Google Apps Script
    private val postMediaType = "text/plain; charset=utf-8".toMediaType()

    fun cleanUrl(rawUrl: String): String {
        var url = rawUrl.trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .trim()
        while (url.endsWith("/") && url.length > 8) {
            url = url.substring(0, url.length - 1).trim()
        }
        return url
    }

    fun extractSpreadsheetId(url: String): String? {
        val pattern = Regex("docs\\.google\\.com/spreadsheets/d/([a-zA-Z0-9_-]+)")
        return pattern.find(url)?.groupValues?.getOrNull(1)
    }

    data class DiagnosticResult(
        val success: Boolean,
        val httpCode: Int = 0,
        val message: String,
        val rawResponse: String = ""
    )

    data class FetchStudentsResult(
        val isSuccess: Boolean,
        val students: List<StudentEntity> = emptyList(),
        val errorMessage: String = ""
    )

    data class FetchAttendanceResult(
        val isSuccess: Boolean,
        val records: List<AttendanceEntity> = emptyList(),
        val errorMessage: String = ""
    )

    /**
     * Tests the Web App URL connectivity with both GET and POST requests.
     * Returns a human-friendly diagnosis if deployment settings are misconfigured.
     */
    suspend fun testConnection(webAppUrl: String): DiagnosticResult = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank()) {
            return@withContext DiagnosticResult(
                success = false,
                message = "The Web App URL is blank. Paste the deployed URL in Settings."
            )
        }

        if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
            return@withContext DiagnosticResult(
                success = false,
                message = "Invalid URL format. URL must begin with https://..."
            )
        }

        // Check if user pasted a Google Sheet document link directly
        val spreadsheetId = extractSpreadsheetId(targetUrl)
        if (spreadsheetId != null) {
            // Test if public CSV export can be read
            val testCsvUrl = "https://docs.google.com/spreadsheets/d/$spreadsheetId/gviz/tq?tqx=out:csv"
            return@withContext try {
                val req = Request.Builder().url(testCsvUrl).header("User-Agent", "NFC-School-Attendance-Android/2.0").get().build()
                val resp = client.newCall(req).execute()
                val body = resp.body?.string() ?: ""
                if (body.contains("accounts.google.com") || body.contains("Sign in")) {
                    DiagnosticResult(
                        success = false,
                        message = "Google Spreadsheet detected, but it is private. In Google Sheets: click 'Share' > set 'General access' to 'Anyone with the link can view'."
                    )
                } else if (resp.isSuccessful) {
                    DiagnosticResult(
                        success = true,
                        httpCode = resp.code,
                        message = "Direct Google Sheet link detected and readable! Student lists can be fetched directly from this sheet."
                    )
                } else {
                    DiagnosticResult(
                        success = false,
                        httpCode = resp.code,
                        message = "Could not read Google Sheet (HTTP ${resp.code}). Verify link sharing permissions."
                    )
                }
            } catch (e: Exception) {
                DiagnosticResult(
                    success = false,
                    message = "Error testing Google Sheet: ${e.localizedMessage ?: e.message}"
                )
            }
        }

        if (!targetUrl.contains("script.google.com")) {
            return@withContext DiagnosticResult(
                success = false,
                message = "Warning: The URL does not appear to be a Google Apps Script URL (expected script.google.com)."
            )
        }

        if (targetUrl.endsWith("/edit") || targetUrl.contains("/edit#")) {
            return@withContext DiagnosticResult(
                success = false,
                message = "You pasted the script editor URL. Please click 'Deploy' > 'New deployment' > 'Web app' and copy the Web App URL that ends with /exec."
            )
        }

        // Test 1: GET Ping
        try {
            val getRequest = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .get()
                .build()

            val getResponse = client.newCall(getRequest).execute()
            val getCode = getResponse.code
            val getBody = getResponse.body?.string() ?: ""

            Log.d("GoogleSheetsApi", "Test GET ($getCode): $getBody")

            if (getBody.contains("accounts.google.com") || getBody.contains("Sign in - Google Accounts")) {
                return@withContext DiagnosticResult(
                    success = false,
                    httpCode = getCode,
                    message = "Google authorization error: Who has access must be set to 'Anyone' (not 'Only myself'). In Apps Script, click Deploy > Manage deployments > Edit > Who has access > Anyone.",
                    rawResponse = getBody
                )
            }

            if (getCode == 403) {
                return@withContext DiagnosticResult(
                    success = false,
                    httpCode = 403,
                    message = "HTTP 403 Forbidden: Google blocked public access. Solution: In your Google Sheet, click Extensions > Apps Script > Deploy > Manage deployments > Edit (pencil) > Set 'Who has access' to 'Anyone' and 'Execute as' to 'Me' > Click Deploy.",
                    rawResponse = getBody
                )
            }

            // Test 2: POST Ping
            val pingJson = JSONObject().apply {
                put("action", "ping")
            }
            val postBody = pingJson.toString().toRequestBody(postMediaType)
            val postRequest = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(postBody)
                .build()

            val postResponse = client.newCall(postRequest).execute()
            val postCode = postResponse.code
            val postResponseBody = postResponse.body?.string() ?: ""
            Log.d("GoogleSheetsApi", "Test POST ($postCode): $postResponseBody")

            if (postResponseBody.contains("accounts.google.com") || postResponseBody.contains("Sign in")) {
                return@withContext DiagnosticResult(
                    success = false,
                    httpCode = postCode,
                    message = "Permission Denied: Apps Script requires Google Login. Please redeploy with 'Who has access: Anyone'.",
                    rawResponse = postResponseBody
                )
            }

            if (postCode == 403) {
                return@withContext DiagnosticResult(
                    success = false,
                    httpCode = 403,
                    message = "HTTP 403 Forbidden: Web App does not allow public anonymous requests. In Apps Script, click Deploy > Manage deployments > Edit (pencil icon) > change 'Who has access' from 'Only myself' or your domain to 'Anyone' > Click Deploy.",
                    rawResponse = postResponseBody
                )
            }

            if (postResponse.isSuccessful || postResponseBody.contains("status")) {
                return@withContext DiagnosticResult(
                    success = true,
                    httpCode = postCode,
                    message = "Connection successful! Apps Script Web App is active and responsive.",
                    rawResponse = postResponseBody
                )
            }

            return@withContext DiagnosticResult(
                success = false,
                httpCode = postCode,
                message = "Received HTTP $postCode: ${postResponseBody.take(160)}",
                rawResponse = postResponseBody
            )

        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "Test connection failed: ${e.message}", e)
            return@withContext DiagnosticResult(
                success = false,
                message = "Network connection failed: ${e.localizedMessage ?: e.message}. Ensure device has active internet access."
            )
        }
    }

    suspend fun registerStudent(webAppUrl: String, student: StudentEntity): Boolean = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank()) return@withContext false
        try {
            val json = JSONObject().apply {
                put("action", "registerStudent")
                put("rfid", student.rfid.trim().uppercase())
                put("name", student.name.trim())
                put("studentClass", student.studentClass.trim())
                put("parentEmail", student.parentEmail.trim())
                put("parentPhone", student.parentPhone.trim())
            }

            val body = json.toString().toRequestBody(postMediaType)
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""
            Log.d("GoogleSheetsApi", "Register response (${response.code}): $responseBody")

            if (responseBody.contains("accounts.google.com") || responseBody.contains("Sign in")) {
                Log.e("GoogleSheetsApi", "Auth redirect detected - Who has access is not Anyone!")
                return@withContext false
            }

            if (!response.isSuccessful) return@withContext false
            if (responseBody.contains("\"status\":\"error\"") || responseBody.contains("\"status\": \"error\"")) {
                Log.e("GoogleSheetsApi", "Apps script returned error: $responseBody")
                return@withContext false
            }
            true
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "Failed to register student on Google Sheets: ${e.message}", e)
            false
        }
    }

    suspend fun syncStudents(
        webAppUrl: String,
        students: List<StudentEntity>
    ): Boolean = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank() || students.isEmpty()) return@withContext false
        try {
            val studentsArray = JSONArray()
            students.forEach { s ->
                studentsArray.put(JSONObject().apply {
                    put("rfid", s.rfid.trim().uppercase())
                    put("name", s.name.trim())
                    put("studentClass", s.studentClass.trim())
                    put("parentEmail", s.parentEmail.trim())
                    put("parentPhone", s.parentPhone.trim())
                })
            }

            val json = JSONObject().apply {
                put("action", "syncStudents")
                put("students", studentsArray)
            }

            val body = json.toString().toRequestBody(postMediaType)
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""
            Log.d("GoogleSheetsApi", "Sync students response (${response.code}): $responseBody")

            if (responseBody.contains("accounts.google.com") || responseBody.contains("Sign in")) {
                Log.e("GoogleSheetsApi", "Auth redirect detected - Who has access is not Anyone!")
                return@withContext false
            }

            if (response.isSuccessful && !responseBody.contains("\"status\":\"error\"") && !responseBody.contains("\"status\": \"error\"")) {
                return@withContext true
            }
            false
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "Failed to sync students to Google Sheets: ${e.message}", e)
            false
        }
    }

    suspend fun syncAttendanceRecords(
        webAppUrl: String,
        records: List<AttendanceEntity>
    ): Boolean = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank() || records.isEmpty()) return@withContext false
        try {
            val recordsArray = JSONArray()
            records.forEach { record ->
                recordsArray.put(JSONObject().apply {
                    put("date", record.date)
                    put("rfid", record.rfid)
                    put("studentName", record.studentName)
                    put("studentClass", record.studentClass)
                    put("parentEmail", record.parentEmail)
                    put("tapInTime", record.tapInTime)
                    put("tapOutTime", record.tapOutTime ?: "")
                    put("duration", record.duration ?: "")
                    put("comment", record.comment)
                })
            }

            val json = JSONObject().apply {
                put("action", "syncAttendance")
                put("records", recordsArray)
            }

            val body = json.toString().toRequestBody(postMediaType)
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""
            Log.d("GoogleSheetsApi", "Sync response (${response.code}): $responseBody")

            if (responseBody.contains("accounts.google.com") || responseBody.contains("Sign in")) {
                Log.e("GoogleSheetsApi", "Auth redirect detected - Who has access is not Anyone!")
                return@withContext false
            }

            response.isSuccessful && !responseBody.contains("\"status\":\"error\"") && !responseBody.contains("\"status\": \"error\"")
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "Failed to sync attendance to Google Sheets", e)
            false
        }
    }

    suspend fun sendParentEmailViaAppsScript(
        webAppUrl: String,
        parentEmail: String,
        subject: String,
        bodyText: String
    ): Boolean = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank() || parentEmail.isBlank()) return@withContext false
        try {
            val json = JSONObject().apply {
                put("action", "sendEmail")
                put("recipient", parentEmail.trim())
                put("subject", subject)
                put("body", bodyText)
            }

            val body = json.toString().toRequestBody(postMediaType)
            val request = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""
            response.isSuccessful && !responseBody.contains("\"status\":\"error\"")
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "Failed to send email via Apps Script", e)
            false
        }
    }

    /**
     * Fetches all registered students directly from Google Sheets "Students" master sheet or direct spreadsheet link.
     * Returns a detailed result object with students or human-friendly troubleshooting message.
     */
    suspend fun fetchStudentsDetailed(webAppUrl: String): FetchStudentsResult = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank()) {
            return@withContext FetchStudentsResult(false, emptyList(), "Web App URL is blank. Please configure it in Settings.")
        }

        // Direct Google Spreadsheet Document Link Handling
        val spreadsheetId = extractSpreadsheetId(targetUrl)
        if (spreadsheetId != null) {
            Log.i("GoogleSheetsApi", "Target is a Google Spreadsheet ($spreadsheetId). Fetching CSV...")
            return@withContext fetchStudentsFromSpreadsheetCsv(spreadsheetId)
        }

        // Apps Script Web App Handling
        val normalizedUrl = if (targetUrl.endsWith("/dev")) {
            Log.w("GoogleSheetsApi", "URL ended in /dev, switching to /exec deployment URL")
            targetUrl.substring(0, targetUrl.length - 4) + "/exec"
        } else targetUrl

        // Step 1: Try GET first (standard for reading data)
        try {
            val getUrl = if (normalizedUrl.contains("?")) "$normalizedUrl&action=getStudents" else "$normalizedUrl?action=getStudents"
            val getRequest = Request.Builder()
                .url(getUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .get()
                .build()

            val getResponse = client.newCall(getRequest).execute()
            val getCode = getResponse.code
            val getBody = getResponse.body?.string() ?: ""

            if (getBody.contains("accounts.google.com") || getBody.contains("Sign in")) {
                return@withContext FetchStudentsResult(
                    false, emptyList(),
                    "Google Login Required: In Apps Script, click Deploy > Manage deployments > Edit > set 'Who has access' to 'Anyone'."
                )
            }
            if (getCode == 403) {
                return@withContext FetchStudentsResult(
                    false, emptyList(),
                    "HTTP 403 Forbidden: In Google Apps Script, set 'Who has access' to 'Anyone'."
                )
            }
            if (getCode == 404) {
                return@withContext FetchStudentsResult(
                    false, emptyList(),
                    "HTTP 404 Not Found: Check Web App URL. Verify deployment is active and ends with /exec."
                )
            }

            if (getResponse.isSuccessful && getBody.isNotBlank()) {
                val parsed = parseStudentsResponse(getBody)
                if (parsed != null) {
                    return@withContext FetchStudentsResult(true, parsed)
                }
            }
        } catch (e: Exception) {
            Log.w("GoogleSheetsApi", "fetchStudents GET attempt encountered: ${e.message}")
        }

        // Step 2: Fallback to POST
        try {
            val json = JSONObject().apply {
                put("action", "getStudents")
            }
            val body = json.toString().toRequestBody(postMediaType)
            val postRequest = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(body)
                .build()

            val postResponse = client.newCall(postRequest).execute()
            val postCode = postResponse.code
            val postBody = postResponse.body?.string() ?: ""

            if (postBody.contains("accounts.google.com") || postBody.contains("Sign in")) {
                return@withContext FetchStudentsResult(
                    false, emptyList(),
                    "Google Login Required: In Apps Script, click Deploy > Manage deployments > Edit > set 'Who has access' to 'Anyone'."
                )
            }
            if (postCode == 403) {
                return@withContext FetchStudentsResult(
                    false, emptyList(),
                    "HTTP 403 Forbidden: Set 'Who has access' to 'Anyone' in Google Apps Script."
                )
            }

            if (postResponse.isSuccessful && postBody.isNotBlank()) {
                val parsed = parseStudentsResponse(postBody)
                if (parsed != null) {
                    return@withContext FetchStudentsResult(true, parsed)
                }
                if (postBody.contains("\"status\":\"error\"") || postBody.contains("\"status\": \"error\"")) {
                    val root = try { JSONObject(postBody) } catch (e: Exception) { null }
                    val err = root?.optString("message") ?: "Unknown Apps Script error"
                    return@withContext FetchStudentsResult(false, emptyList(), "Apps Script Error: $err")
                }
            }

            FetchStudentsResult(
                false, emptyList(),
                "Failed to fetch students (HTTP $postCode). Ensure Apps Script is deployed as Web App with access set to 'Anyone'."
            )
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "fetchStudents failed completely: ${e.message}", e)
            FetchStudentsResult(
                false, emptyList(),
                "Network Error: Unable to reach Google Sheets (${e.localizedMessage ?: e.message}). Check internet connection."
            )
        }
    }

    private suspend fun fetchStudentsFromSpreadsheetCsv(sheetId: String): FetchStudentsResult = withContext(Dispatchers.IO) {
        val urlsToTry = listOf(
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=Students",
            "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv",
            "https://docs.google.com/spreadsheets/d/$sheetId/export?format=csv&gid=0"
        )
        for (url in urlsToTry) {
            try {
                val req = Request.Builder().url(url).header("User-Agent", "NFC-School-Attendance-Android/2.0").get().build()
                val resp = client.newCall(req).execute()
                val body = resp.body?.string() ?: ""

                if (body.contains("accounts.google.com") || body.contains("Sign in")) {
                    return@withContext FetchStudentsResult(
                        false, emptyList(),
                        "Google Sheet is private. In Google Sheets: click Share > set 'General access' to 'Anyone with the link can view'."
                    )
                }

                if (resp.isSuccessful && body.isNotBlank() && !body.startsWith("<!DOCTYPE")) {
                    val parsed = com.example.util.StudentImportExportHelper.parseStudentData(body)
                    if (parsed.isNotEmpty()) {
                        Log.i("GoogleSheetsApi", "Read ${parsed.size} students from CSV endpoint: $url")
                        return@withContext FetchStudentsResult(true, parsed)
                    }
                }
            } catch (e: Exception) {
                Log.w("GoogleSheetsApi", "Error trying CSV URL $url: ${e.message}")
            }
        }
        FetchStudentsResult(
            false, emptyList(),
            "Could not load students from Google Sheet. Make sure the sheet contains student data and is shared as 'Anyone with link can view'."
        )
    }

    suspend fun fetchStudents(webAppUrl: String): List<StudentEntity>? {
        val result = fetchStudentsDetailed(webAppUrl)
        return if (result.isSuccess) result.students else null
    }

    fun parseStudentsResponse(rawJson: String): List<StudentEntity>? {
        if (rawJson.isBlank() || rawJson.contains("accounts.google.com")) return null
        return try {
            val jsonTrim = rawJson.trim()
            val array: JSONArray = when {
                jsonTrim.startsWith("[") -> JSONArray(jsonTrim)
                jsonTrim.startsWith("{") -> {
                    val root = JSONObject(jsonTrim)
                    if (root.optString("status") == "error") {
                        Log.e("GoogleSheetsApi", "Apps Script error in fetchStudents: ${root.optString("message")}")
                        return null
                    }
                    root.optJSONArray("students")
                        ?: root.optJSONArray("data")
                        ?: root.optJSONArray("records")
                        ?: root.optJSONArray("rows")
                        ?: return emptyList()
                }
                else -> return null
            }

            val result = mutableListOf<StudentEntity>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue

                // Check multiple casing and alternative field names
                val rfid = (obj.optString("rfid").ifBlank {
                    obj.optString("RFID").ifBlank {
                        obj.optString("id").ifBlank {
                            obj.optString("ID").ifBlank {
                                obj.optString("card").ifBlank {
                                    obj.optString("Card").ifBlank {
                                        obj.optString("uid").ifBlank {
                                            obj.optString("tag")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }).trim().uppercase()

                val name = (obj.optString("name").ifBlank {
                    obj.optString("Name").ifBlank {
                        obj.optString("studentName").ifBlank {
                            obj.optString("student_name").ifBlank {
                                obj.optString("fullName").ifBlank {
                                    obj.optString("Student Name")
                                }
                            }
                        }
                    }
                }).trim()

                val studentClass = (obj.optString("studentClass").ifBlank {
                    obj.optString("student_class").ifBlank {
                        obj.optString("class").ifBlank {
                            obj.optString("Class").ifBlank {
                                obj.optString("grade").ifBlank {
                                    obj.optString("Grade").ifBlank {
                                        obj.optString("section")
                                    }
                                }
                            }
                        }
                    }
                }).trim()

                val email = (obj.optString("parentEmail").ifBlank {
                    obj.optString("parent_email").ifBlank {
                        obj.optString("email").ifBlank {
                            obj.optString("Email").ifBlank {
                                obj.optString("Parent Email")
                            }
                        }
                    }
                }).trim()

                val phone = (obj.optString("parentPhone").ifBlank {
                    obj.optString("parent_phone").ifBlank {
                        obj.optString("phone").ifBlank {
                            obj.optString("Phone").ifBlank {
                                obj.optString("Parent Phone").ifBlank {
                                    obj.optString("mobile")
                                }
                            }
                        }
                    }
                }).trim()

                if (rfid.isNotBlank() && name.isNotBlank()) {
                    result.add(
                        StudentEntity(
                            rfid = rfid,
                            name = name,
                            studentClass = studentClass,
                            parentEmail = email,
                            parentPhone = phone,
                            registeredAt = System.currentTimeMillis(),
                            isSyncedToSheets = true
                        )
                    )
                }
            }
            result
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "JSON parsing failed in fetchStudents: ${e.message}")
            null
        }
    }

    /**
     * Fetches daily attendance records from the target date sheet tab in Google Sheets.
     * Returns detailed result with records or diagnostic failure explanation.
     */
    suspend fun fetchDailyAttendanceDetailed(webAppUrl: String, dateStr: String): FetchAttendanceResult = withContext(Dispatchers.IO) {
        val targetUrl = cleanUrl(webAppUrl)
        if (targetUrl.isBlank()) {
            return@withContext FetchAttendanceResult(false, emptyList(), "Web App URL is blank in Settings.")
        }
        if (dateStr.isBlank()) {
            return@withContext FetchAttendanceResult(false, emptyList(), "Target date string is blank.")
        }

        // Direct Google Spreadsheet Document Link Handling
        val spreadsheetId = extractSpreadsheetId(targetUrl)
        if (spreadsheetId != null) {
            return@withContext fetchDailyAttendanceFromSpreadsheetCsv(spreadsheetId, dateStr)
        }

        val normalizedUrl = if (targetUrl.endsWith("/dev")) {
            targetUrl.substring(0, targetUrl.length - 4) + "/exec"
        } else targetUrl

        // Step 1: Try GET first
        try {
            val urlWithParams = if (normalizedUrl.contains("?")) {
                "$normalizedUrl&action=getAttendance&date=${dateStr.trim()}"
            } else {
                "$normalizedUrl?action=getAttendance&date=${dateStr.trim()}"
            }
            val getRequest = Request.Builder()
                .url(urlWithParams)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .get()
                .build()

            val getResponse = client.newCall(getRequest).execute()
            val getCode = getResponse.code
            val getBody = getResponse.body?.string() ?: ""

            if (getBody.contains("accounts.google.com") || getBody.contains("Sign in")) {
                return@withContext FetchAttendanceResult(
                    false, emptyList(),
                    "Google Login Required: In Apps Script, set 'Who has access' to 'Anyone'."
                )
            }
            if (getCode == 403) {
                return@withContext FetchAttendanceResult(
                    false, emptyList(),
                    "HTTP 403 Forbidden: In Apps Script, set 'Who has access' to 'Anyone'."
                )
            }

            if (getResponse.isSuccessful && getBody.isNotBlank()) {
                val parsed = parseAttendanceResponse(getBody, dateStr)
                if (parsed != null) {
                    return@withContext FetchAttendanceResult(true, parsed)
                }
            }
        } catch (e: Exception) {
            Log.w("GoogleSheetsApi", "fetchDailyAttendance GET attempt: ${e.message}")
        }

        // Step 2: Fallback to POST
        try {
            val json = JSONObject().apply {
                put("action", "getAttendance")
                put("date", dateStr.trim())
            }
            val body = json.toString().toRequestBody(postMediaType)
            val postRequest = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", "NFC-School-Attendance-Android/2.0")
                .post(body)
                .build()

            val postResponse = client.newCall(postRequest).execute()
            val postCode = postResponse.code
            val postBody = postResponse.body?.string() ?: ""

            if (postBody.contains("accounts.google.com") || postBody.contains("Sign in")) {
                return@withContext FetchAttendanceResult(
                    false, emptyList(),
                    "Google Login Required: Set 'Who has access' to 'Anyone' in Apps Script."
                )
            }
            if (postCode == 403) {
                return@withContext FetchAttendanceResult(
                    false, emptyList(),
                    "HTTP 403 Forbidden: Set 'Who has access' to 'Anyone' in Apps Script."
                )
            }

            if (postResponse.isSuccessful && postBody.isNotBlank()) {
                val parsed = parseAttendanceResponse(postBody, dateStr)
                if (parsed != null) {
                    return@withContext FetchAttendanceResult(true, parsed)
                }
                if (postBody.contains("\"status\":\"error\"") || postBody.contains("\"status\": \"error\"")) {
                    val root = try { JSONObject(postBody) } catch (e: Exception) { null }
                    val err = root?.optString("message") ?: "Unknown Apps Script error"
                    return@withContext FetchAttendanceResult(false, emptyList(), "Apps Script Error: $err")
                }
            }

            FetchAttendanceResult(
                false, emptyList(),
                "Failed to fetch attendance for $dateStr (HTTP $postCode). Verify sheet tab exists in Google Sheets."
            )
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "fetchDailyAttendance failed: ${e.message}", e)
            FetchAttendanceResult(
                false, emptyList(),
                "Network Error: Unable to connect to Google Sheets (${e.localizedMessage ?: e.message})."
            )
        }
    }

    private suspend fun fetchDailyAttendanceFromSpreadsheetCsv(sheetId: String, dateStr: String): FetchAttendanceResult = withContext(Dispatchers.IO) {
        val url = "https://docs.google.com/spreadsheets/d/$sheetId/gviz/tq?tqx=out:csv&sheet=$dateStr"
        try {
            val req = Request.Builder().url(url).header("User-Agent", "NFC-School-Attendance-Android/2.0").get().build()
            val resp = client.newCall(req).execute()
            val body = resp.body?.string() ?: ""

            if (body.contains("accounts.google.com") || body.contains("Sign in")) {
                return@withContext FetchAttendanceResult(
                    false, emptyList(),
                    "Google Sheet is private. Set Sharing to 'Anyone with the link can view'."
                )
            }

            if (resp.isSuccessful && body.isNotBlank() && !body.startsWith("<!DOCTYPE")) {
                val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
                if (lines.size > 1) {
                    val records = mutableListOf<AttendanceEntity>()
                    // Skip header row
                    for (i in 1 until lines.size) {
                        val row = lines[i].split(",").map { it.trim().removeSurrounding("\"") }
                        if (row.isEmpty()) continue
                        val name = row.getOrNull(0) ?: ""
                        val studentClass = row.getOrNull(1) ?: ""
                        val tapIn = row.getOrNull(2) ?: ""
                        val tapOut = row.getOrNull(3)?.ifBlank { null }
                        val duration = row.getOrNull(4)?.ifBlank { null }
                        val comment = row.getOrNull(5) ?: "On-Time"
                        val rfid = row.getOrNull(6)?.uppercase()?.trim() ?: ""

                        if (name.isNotBlank() && tapIn.isNotBlank()) {
                            records.add(
                                AttendanceEntity(
                                    rfid = rfid,
                                    studentName = name,
                                    studentClass = studentClass,
                                    parentEmail = "",
                                    date = dateStr,
                                    tapInTime = tapIn,
                                    tapOutTime = tapOut,
                                    duration = duration,
                                    comment = comment,
                                    isSyncedToSheets = true,
                                    lateEmailSent = false,
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                    return@withContext FetchAttendanceResult(true, records)
                }
            }
        } catch (e: Exception) {
            Log.w("GoogleSheetsApi", "Error fetching attendance CSV for $dateStr: ${e.message}")
        }
        FetchAttendanceResult(
            false, emptyList(),
            "No attendance sheet tab found for date '$dateStr' in Google Spreadsheet."
        )
    }

    suspend fun fetchDailyAttendance(webAppUrl: String, dateStr: String): List<AttendanceEntity>? {
        val result = fetchDailyAttendanceDetailed(webAppUrl, dateStr)
        return if (result.isSuccess) result.records else null
    }

    fun parseAttendanceResponse(rawJson: String, dateStr: String): List<AttendanceEntity>? {
        if (rawJson.isBlank() || rawJson.contains("accounts.google.com")) return null
        return try {
            val jsonTrim = rawJson.trim()
            val array: JSONArray = when {
                jsonTrim.startsWith("[") -> JSONArray(jsonTrim)
                jsonTrim.startsWith("{") -> {
                    val root = JSONObject(jsonTrim)
                    if (root.optString("status") == "error") {
                        Log.e("GoogleSheetsApi", "Apps Script error in fetchAttendance: ${root.optString("message")}")
                        return null
                    }
                    root.optJSONArray("records")
                        ?: root.optJSONArray("attendance")
                        ?: root.optJSONArray("data")
                        ?: root.optJSONArray("rows")
                        ?: return emptyList()
                }
                else -> return null
            }

            val result = mutableListOf<AttendanceEntity>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue

                val name = (obj.optString("studentName").ifBlank {
                    obj.optString("student_name").ifBlank {
                        obj.optString("name").ifBlank {
                            obj.optString("Name")
                        }
                    }
                }).trim()

                val studentClass = (obj.optString("studentClass").ifBlank {
                    obj.optString("student_class").ifBlank {
                        obj.optString("class").ifBlank {
                            obj.optString("Class")
                        }
                    }
                }).trim()

                val tapIn = (obj.optString("tapInTime").ifBlank {
                    obj.optString("tap_in_time").ifBlank {
                        obj.optString("tapIn").ifBlank {
                            obj.optString("timeIn")
                        }
                    }
                }).trim()

                val tapOut = (obj.optString("tapOutTime").ifBlank {
                    obj.optString("tap_out_time").ifBlank {
                        obj.optString("tapOut").ifBlank {
                            obj.optString("timeOut")
                        }
                    }
                }).trim().ifBlank { null }

                val duration = (obj.optString("duration").ifBlank {
                    obj.optString("Duration")
                }).trim().ifBlank { null }

                val comment = (obj.optString("comment").ifBlank {
                    obj.optString("Comment").ifBlank {
                        obj.optString("status", "On-Time")
                    }
                }).trim()

                val rfid = (obj.optString("rfid").ifBlank {
                    obj.optString("RFID").ifBlank {
                        obj.optString("id").ifBlank {
                            obj.optString("card")
                        }
                    }
                }).trim().uppercase()

                if (name.isNotBlank() && tapIn.isNotBlank()) {
                    result.add(
                        AttendanceEntity(
                            rfid = rfid,
                            studentName = name,
                            studentClass = studentClass,
                            parentEmail = "",
                            date = dateStr,
                            tapInTime = tapIn,
                            tapOutTime = tapOut,
                            duration = duration,
                            comment = comment,
                            isSyncedToSheets = true,
                            lateEmailSent = false,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
            }
            result
        } catch (e: Exception) {
            Log.e("GoogleSheetsApi", "JSON parsing failed in fetchAttendance: ${e.message}")
            null
        }
    }
}

