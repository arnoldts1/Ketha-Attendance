package com.example.data.local

data class StudentAttendanceHistory(
    val student: StudentEntity,
    val totalRecordedDays: Int = 0,
    val presentDays: Int = 0,
    val onTimeDays: Int = 0,
    val lateDays: Int = 0,
    val absentDays: Int = 0,
    val holidayDays: Int = 0,
    val attendancePercentage: Double = 0.0,
    val punctualityPercentage: Double = 100.0,
    val absentDates: List<String> = emptyList(),
    val dailyRecords: List<StudentDayRecord> = emptyList()
) {
    val totalDaysRecorded: Int get() = totalRecordedDays
    val attendanceRate: Double get() = attendancePercentage
}

data class StudentDayRecord(
    val date: String,
    val dayOfWeek: String = "",
    val status: String, // "PRESENT", "LATE", "ABSENT", "HOLIDAY", "PENDING", "NOT_ENROLLED"
    val tapInTime: String? = null,
    val tapOutTime: String? = null,
    val duration: String? = null,
    val comment: String = ""
) {
    val dateStr: String get() = date
}
