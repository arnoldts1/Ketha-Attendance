package com.example.util

import android.content.Context
import android.content.Intent
import com.example.data.local.StudentEntity
import org.json.JSONArray
import org.json.JSONObject

object StudentImportExportHelper {

    fun exportToCsv(students: List<StudentEntity>): String {
        val sb = StringBuilder()
        sb.append("RFID,Name,Class,ParentEmail,ParentPhone\n")
        students.forEach { s ->
            val cleanName = escapeCsv(s.name)
            val cleanClass = escapeCsv(s.studentClass)
            val cleanEmail = escapeCsv(s.parentEmail)
            val cleanPhone = escapeCsv(s.parentPhone)
            val cleanRfid = escapeCsv(s.rfid)
            sb.append("$cleanRfid,$cleanName,$cleanClass,$cleanEmail,$cleanPhone\n")
        }
        return sb.toString().trimEnd()
    }

    fun exportToJson(students: List<StudentEntity>): String {
        val array = JSONArray()
        students.forEach { s ->
            val obj = JSONObject().apply {
                put("rfid", s.rfid)
                put("name", s.name)
                put("studentClass", s.studentClass)
                put("parentEmail", s.parentEmail)
                put("parentPhone", s.parentPhone)
                put("registeredAt", s.registeredAt)
            }
            array.put(obj)
        }
        return array.toString(2)
    }

    fun parseStudentData(rawText: String): List<StudentEntity> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            return parseJson(trimmed)
        }
        return parseCsv(trimmed)
    }

    private fun parseJson(text: String): List<StudentEntity> {
        val list = mutableListOf<StudentEntity>()
        try {
            if (text.startsWith("[")) {
                val array = JSONArray(text)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val rfid = obj.optString("rfid").ifBlank { obj.optString("uid", "") }
                    val name = obj.optString("name").ifBlank { obj.optString("studentName", "") }
                    val studentClass = obj.optString("studentClass").ifBlank { obj.optString("class", "") }
                    val email = obj.optString("parentEmail").ifBlank { obj.optString("email", "") }
                    val phone = obj.optString("parentPhone").ifBlank { obj.optString("phone", "").ifBlank { obj.optString("mobile", "") } }
                    if (rfid.isNotBlank() || name.isNotBlank()) {
                        list.add(
                            StudentEntity(
                                rfid = rfid.trim().uppercase(),
                                name = name.trim(),
                                studentClass = studentClass.trim(),
                                parentEmail = email.trim(),
                                parentPhone = phone.trim()
                            )
                        )
                    }
                }
            } else if (text.startsWith("{")) {
                val obj = JSONObject(text)
                val array = obj.optJSONArray("students") ?: obj.optJSONArray("records")
                if (array != null) {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val rfid = item.optString("rfid").ifBlank { item.optString("uid", "") }
                        val name = item.optString("name").ifBlank { item.optString("studentName", "") }
                        val studentClass = item.optString("studentClass").ifBlank { item.optString("class", "") }
                        val email = item.optString("parentEmail").ifBlank { item.optString("email", "") }
                        val phone = item.optString("parentPhone").ifBlank { item.optString("phone", "").ifBlank { item.optString("mobile", "") } }
                        if (rfid.isNotBlank() || name.isNotBlank()) {
                            list.add(
                                StudentEntity(
                                    rfid = rfid.trim().uppercase(),
                                    name = name.trim(),
                                    studentClass = studentClass.trim(),
                                    parentEmail = email.trim(),
                                    parentPhone = phone.trim()
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private fun parseCsv(text: String): List<StudentEntity> {
        val list = mutableListOf<StudentEntity>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        var rfidIdx = -1
        var nameIdx = -1
        var classIdx = -1
        var emailIdx = -1
        var phoneIdx = -1

        val firstLineCols = splitCsvLine(lines.first())
        val hasHeader = firstLineCols.any {
            val lower = it.lowercase()
            lower.contains("rfid") || lower.contains("uid") || lower.contains("tag") ||
                    lower.contains("name") || lower.contains("email") || lower.contains("class") ||
                    lower.contains("phone") || lower.contains("mobile") || lower.contains("sms")
        }

        val dataLines = if (hasHeader) {
            firstLineCols.forEachIndexed { i, header ->
                val h = header.lowercase()
                when {
                    h.contains("rfid") || h.contains("uid") || h.contains("tag") -> rfidIdx = i
                    h.contains("name") -> nameIdx = i
                    h.contains("class") || h.contains("grade") -> classIdx = i
                    h.contains("phone") || h.contains("mobile") || h.contains("sms") || h.contains("tel") -> phoneIdx = i
                    h.contains("email") || h.contains("parent") -> emailIdx = i
                }
            }
            lines.drop(1)
        } else {
            lines
        }

        for (line in dataLines) {
            val cols = splitCsvLine(line)
            if (cols.isEmpty()) continue

            var rfid = ""
            var name = ""
            var studentClass = ""
            var email = ""
            var phone = ""

            if (rfidIdx >= 0 && rfidIdx < cols.size) rfid = cols[rfidIdx]
            if (nameIdx >= 0 && nameIdx < cols.size) name = cols[nameIdx]
            if (classIdx >= 0 && classIdx < cols.size) studentClass = cols[classIdx]
            if (emailIdx >= 0 && emailIdx < cols.size) email = cols[emailIdx]
            if (phoneIdx >= 0 && phoneIdx < cols.size) phone = cols[phoneIdx]

            // If index wasn't resolved by header, use heuristic based on column count
            if (rfid.isBlank() && name.isBlank()) {
                when (cols.size) {
                    1 -> {
                        rfid = cols[0]
                    }
                    2 -> {
                        if (cols[0].contains("@")) {
                            email = cols[0]
                            name = cols[1]
                        } else if (looksLikeRfid(cols[0])) {
                            rfid = cols[0]
                            name = cols[1]
                        } else {
                            name = cols[0]
                            rfid = cols[1]
                        }
                    }
                    3 -> {
                        // RFID, Name, Email OR Name, RFID, Email
                        if (looksLikeRfid(cols[0])) {
                            rfid = cols[0]
                            name = cols[1]
                            email = cols[2]
                        } else {
                            name = cols[0]
                            rfid = cols[1]
                            email = cols[2]
                        }
                    }
                    4 -> {
                        // 4 columns: [RFID, Name, Class, Email] or [Name, Class, RFID, Email]
                        if (looksLikeRfid(cols[0])) {
                            rfid = cols[0]
                            name = cols.getOrElse(1) { "" }
                            studentClass = cols.getOrElse(2) { "" }
                            email = cols.getOrElse(3) { "" }
                        } else {
                            name = cols[0]
                            studentClass = cols.getOrElse(1) { "" }
                            rfid = cols.getOrElse(2) { "" }
                            email = cols.getOrElse(3) { "" }
                        }
                    }
                    else -> {
                        // 5 or more columns: [RFID, Name, Class, Email, Phone]
                        if (looksLikeRfid(cols[0])) {
                            rfid = cols[0]
                            name = cols.getOrElse(1) { "" }
                            studentClass = cols.getOrElse(2) { "" }
                            email = cols.getOrElse(3) { "" }
                            phone = cols.getOrElse(4) { "" }
                        } else {
                            name = cols[0]
                            studentClass = cols.getOrElse(1) { "" }
                            rfid = cols.getOrElse(2) { "" }
                            email = cols.getOrElse(3) { "" }
                            phone = cols.getOrElse(4) { "" }
                        }
                    }
                }
            }

            if (rfid.isNotBlank() || name.isNotBlank()) {
                list.add(
                    StudentEntity(
                        rfid = rfid.trim().uppercase(),
                        name = name.trim(),
                        studentClass = studentClass.trim(),
                        parentEmail = email.trim(),
                        parentPhone = phone.trim()
                    )
                )
            }
        }

        return list
    }

    private fun looksLikeRfid(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.contains(":") || trimmed.startsWith("CARD-", ignoreCase = true)) return true
        if (trimmed.length in 8..16 && trimmed.all { it.isDigit() || (it in 'a'..'f') || (it in 'A'..'F') }) return true
        return false
    }

    private fun splitCsvLine(line: String): List<String> {
        val delimiter = when {
            line.contains("\t") -> '\t'
            line.contains(";") -> ';'
            else -> ','
        }

        val result = mutableListOf<String>()
        val current = java.lang.StringBuilder()
        var inQuotes = false

        for (char in line) {
            when (char) {
                '"' -> inQuotes = !inQuotes
                delimiter -> {
                    if (inQuotes) {
                        current.append(char)
                    } else {
                        result.add(current.toString().trim())
                        current.setLength(0)
                    }
                }
                else -> current.append(char)
            }
        }
        result.add(current.toString().trim())
        return result
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    fun shareExportData(context: Context, title: String, content: String, isCsv: Boolean) {
        val mimeType = if (isCsv) "text/comma-separated-values" else "application/json"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val chooser = Intent.createChooser(intent, "Export: $title").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(chooser)
    }
}
