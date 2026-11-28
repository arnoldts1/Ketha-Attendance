package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sms_notifications",
    indices = [
        Index(value = ["rfid", "date", "eventType"]),
        Index(value = ["status"])
    ]
)
data class SmsNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // Format: YYYY-MM-DD
    val rfid: String,
    val studentName: String,
    val studentClass: String,
    val parentPhone: String,
    val eventType: String, // "LATE" or "ABSENT"
    val messageBody: String,
    val status: String, // "SENT", "PENDING_RETRY", "FAILED"
    val attempts: Int = 1,
    val lastAttemptTime: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)
