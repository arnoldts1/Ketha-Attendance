package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "class_schedules")
data class ClassScheduleEntity(
    @PrimaryKey val className: String,
    val startTime: String = "08:00", // HH:mm
    val endTime: String = "15:00",   // HH:mm
    val gracePeriodMinutes: Int = 15
)
