package com.example.util

object AttendanceNotificationHelper {

    fun generateLateNotificationBody(
        studentName: String,
        studentClass: String,
        dateStr: String,
        timeStr: String
    ): String {
        return "Dear Parent/Guardian,\n\nThis is to notify you that $studentName ($studentClass) arrived late to school today ($dateStr) at $timeStr.\n\nThank you,\nSchool Administration"
    }

    fun generateLateNotificationSubject(studentName: String): String {
        return "School Attendance Alert: $studentName arrived LATE"
    }

    fun generateAbsentNotificationBody(
        studentName: String,
        studentClass: String,
        dateStr: String
    ): String {
        return "Dear Parent/Guardian,\n\nOur records show that $studentName ($studentClass) was marked ABSENT for school on $dateStr.\nIf you have any questions, please contact the school office.\n\nThank you,\nSchool Administration"
    }

    fun generateAbsentNotificationSubject(studentName: String): String {
        return "School Attendance Alert: $studentName ABSENT"
    }
}
