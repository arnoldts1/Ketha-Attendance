package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "attendance_records")
data class AttendanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // Format: YYYY-MM-DD
    val rfid: String,
    val studentName: String,
    val studentClass: String,
    val parentEmail: String,
    val tapInTime: String, // HH:mm:ss
    val tapOutTime: String? = null, // HH:mm:ss
    val duration: String? = null, // e.g. "6h 30m"
    val comment: String, // On-Time, Late, Early Departure, Security Tap
    val isSyncedToSheets: Boolean = false,
    val lateEmailSent: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
