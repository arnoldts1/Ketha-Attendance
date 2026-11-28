package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "students")
data class StudentEntity(
    @PrimaryKey val rfid: String,
    val name: String,
    val studentClass: String,
    val parentEmail: String,
    val parentPhone: String = "",
    val registeredAt: Long = System.currentTimeMillis(),
    val isSyncedToSheets: Boolean = false
)
