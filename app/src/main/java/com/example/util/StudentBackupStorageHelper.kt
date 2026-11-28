package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.local.StudentEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object StudentBackupStorageHelper {

    private const val TAG = "StudentBackupStorage"
    private const val BACKUP_FILE_NAME = "students_local_master_backup.json"

    fun saveBackup(context: Context, students: List<StudentEntity>) {
        if (students.isEmpty()) return
        try {
            val file = File(context.filesDir, BACKUP_FILE_NAME)
            val jsonArray = JSONArray()
            students.forEach { s ->
                jsonArray.put(JSONObject().apply {
                    put("rfid", s.rfid)
                    put("name", s.name)
                    put("studentClass", s.studentClass)
                    put("parentEmail", s.parentEmail)
                    put("parentPhone", s.parentPhone)
                    put("registeredAt", s.registeredAt)
                })
            }
            file.writeText(jsonArray.toString(2), Charsets.UTF_8)
            Log.d(TAG, "Successfully backed up ${students.size} students to persistent local storage")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save student backup: ${e.message}", e)
        }
    }

    fun loadBackup(context: Context): List<StudentEntity> {
        return try {
            val file = File(context.filesDir, BACKUP_FILE_NAME)
            if (!file.exists()) return emptyList()

            val text = file.readText(Charsets.UTF_8)
            val jsonArray = JSONArray(text)
            val list = mutableListOf<StudentEntity>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i) ?: continue
                val rfid = obj.optString("rfid", "").trim().uppercase()
                val name = obj.optString("name", "").trim()
                val studentClass = obj.optString("studentClass", "").trim()
                val email = obj.optString("parentEmail", "").trim()
                val phone = obj.optString("parentPhone", "").trim()
                val registeredAt = obj.optLong("registeredAt", System.currentTimeMillis())

                if (rfid.isNotBlank() && name.isNotBlank()) {
                    list.add(
                        StudentEntity(
                            rfid = rfid,
                            name = name,
                            studentClass = studentClass,
                            parentEmail = email,
                            parentPhone = phone,
                            registeredAt = registeredAt,
                            isSyncedToSheets = true
                        )
                    )
                }
            }
            Log.d(TAG, "Loaded ${list.size} students from persistent local storage backup")
            list
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read student backup: ${e.message}", e)
            emptyList()
        }
    }
}
