package com.example.data.local

import androidx.room.Entity

/**
 * Stores the specific day-by-day timetable and study/weekend status for each class.
 * dayOfWeek corresponds to java.util.Calendar constants:
 * Calendar.SUNDAY = 1, MONDAY = 2, TUESDAY = 3, WEDNESDAY = 4,
 * THURSDAY = 5, FRIDAY = 6, SATURDAY = 7
 */
@Entity(
    tableName = "class_day_schedules",
    primaryKeys = ["className", "dayOfWeek"]
)
data class ClassDayScheduleEntity(
    val className: String,
    val dayOfWeek: Int,
    val dayName: String, // "Monday", "Tuesday", "Wednesday", etc.
    val isStudyDay: Boolean = true, // false = guarded as weekend / not studied for this class
    val startTime: String = "08:00", // HH:mm
    val endTime: String = "15:00",   // HH:mm (e.g. 14:00 on Wed/Fri, 16:00 on other days)
    val gracePeriodMinutes: Int = 15
)
