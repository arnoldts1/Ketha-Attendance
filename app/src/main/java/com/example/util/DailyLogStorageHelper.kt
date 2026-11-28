package com.example.util

import android.content.Context
import android.os.Environment
import com.example.data.local.AttendanceEntity
import com.example.data.local.StudentAttendanceHistory
import com.example.data.local.StudentEntity
import com.example.ui.DailyManifestState
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DailyLogStorageHelper {

    fun getDailyLogsDirectory(context: Context): File {
        val extDocs = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
        val dir = if (extDocs != null) {
            File(extDocs, "DailyLogs")
        } else {
            File(context.filesDir, "daily_logs")
        }
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getStudentReportsDirectory(context: Context): File {
        val extDocs = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
        val dir = if (extDocs != null) {
            File(extDocs, "StudentReports")
        } else {
            File(context.filesDir, "student_reports")
        }
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Automatically saves the daily attendance manifest sorted by date to device storage by default.
     */
    fun autoSaveDailyManifest(
        context: Context,
        manifest: DailyManifestState,
        schoolName: String
    ): File {
        val dir = getDailyLogsDirectory(context)
        val dateStr = manifest.dateStr.ifBlank {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        }
        val file = File(dir, "Daily_Log_${dateStr}.txt")
        val content = formatDailyLogFullText(manifest, schoolName)
        file.writeText(content, Charsets.UTF_8)

        // Also maintain an index file with all saved log dates
        updateDailyLogsIndex(dir, dateStr, manifest)
        return file
    }

    /**
     * Automatically saves an itemized student attendance and absence report to the device storage by default.
     */
    fun autoSaveStudentReport(
        context: Context,
        history: StudentAttendanceHistory,
        schoolName: String
    ): File {
        val dir = getStudentReportsDirectory(context)
        val safeName = history.student.name.replace(Regex("[^a-zA-Z0-9_]"), "_")
        val safeClass = history.student.studentClass.replace(Regex("[^a-zA-Z0-9_]"), "_")
        val file = File(dir, "Student_Report_${safeClass}_${safeName}_${history.student.rfid}.txt")
        val content = formatStudentReportFullText(history, schoolName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    private fun updateDailyLogsIndex(dir: File, dateStr: String, manifest: DailyManifestState) {
        try {
            val indexFile = File(dir, "Daily_Logs_Catalog.txt")
            val existing = if (indexFile.exists()) indexFile.readLines().toMutableList() else mutableListOf()
            val headerLine = "=== AUTOMATIC DAILY LOGS ARCHIVE CATALOG (SORTED BY DATE) ==="
            val entryPrefix = "DATE: $dateStr"
            val newEntry = "DATE: $dateStr | Total: ${manifest.totalStudents} | Present: ${manifest.attendedCount} | Absent: ${manifest.absentCount} | Late: ${manifest.lateCount} | Updated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}"

            val filtered = existing.filter { !it.startsWith(entryPrefix) && it != headerLine }
            val updated = mutableListOf<String>().apply {
                add(headerLine)
                add(newEntry)
                addAll(filtered)
            }
            // Sort by date descending
            val dataLines = updated.drop(1).sortedByDescending { it.substringAfter("DATE: ").substringBefore(" |") }
            val finalContent = buildString {
                appendLine(headerLine)
                dataLines.forEach { appendLine(it) }
            }
            indexFile.writeText(finalContent, Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun listSavedDailyLogs(context: Context): List<File> {
        val dir = getDailyLogsDirectory(context)
        return dir.listFiles { f -> f.isFile && f.name.startsWith("Daily_Log_") && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name }
            ?: emptyList()
    }

    data class StoredDailyLogInfo(
        val file: File,
        val dateStr: String,
        val dayOfWeek: String,
        val totalStudents: Int,
        val attendedCount: Int,
        val absentCount: Int,
        val lateCount: Int,
        val onTimeCount: Int,
        val grade: String,
        val isHoliday: Boolean,
        val fileSizeBytes: Long,
        val lastModified: Long
    ) {
        val fileSizeFormatted: String get() {
            return if (fileSizeBytes < 1024) "$fileSizeBytes B"
            else String.format(Locale.US, "%.1f KB", fileSizeBytes / 1024.0)
        }
    }

    fun listSavedDailyLogInfos(context: Context): List<StoredDailyLogInfo> {
        val files = listSavedDailyLogs(context)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dayOfWeekFormat = SimpleDateFormat("EEEE", Locale.getDefault())

        return files.mapNotNull { file ->
            try {
                // filename format: Daily_Log_YYYY-MM-DD.txt
                val dateStr = file.name.removePrefix("Daily_Log_").removeSuffix(".txt")
                val dayOfWeek = try {
                    val parsed = sdf.parse(dateStr)
                    dayOfWeekFormat.format(parsed ?: Date())
                } catch (e: Exception) { "" }

                val lines = file.readLines(Charsets.UTF_8).take(40)
                var total = 0
                var present = 0
                var absent = 0
                var late = 0
                var onTime = 0
                var grade = "A"
                var isHoliday = false

                for (line in lines) {
                    when {
                        line.contains("Total Students Registered :") -> total = line.substringAfter(":").trim().toIntOrNull() ?: 0
                        line.contains("Total Students Present    :") -> present = line.substringAfter(":").substringBefore("(").trim().toIntOrNull() ?: 0
                        line.contains("Total Students Absent     :") -> absent = line.substringAfter(":").substringBefore("(").trim().toIntOrNull() ?: 0
                        line.contains("Total Students Late       :") -> late = line.substringAfter(":").substringBefore("(").trim().toIntOrNull() ?: 0
                        line.contains("Total On-Time Arrivals    :") -> onTime = line.substringAfter(":").substringBefore("(").trim().toIntOrNull() ?: 0
                        line.contains("Valuation Grade           :") -> grade = line.substringAfter(":").trim()
                        line.contains("Holiday/Weekend") || line.contains("OFF-DAY") -> isHoliday = true
                    }
                }

                StoredDailyLogInfo(
                    file = file,
                    dateStr = dateStr,
                    dayOfWeek = dayOfWeek,
                    totalStudents = total,
                    attendedCount = present,
                    absentCount = absent,
                    lateCount = late,
                    onTimeCount = onTime,
                    grade = grade,
                    isHoliday = isHoliday,
                    fileSizeBytes = file.length(),
                    lastModified = file.lastModified()
                )
            } catch (e: Exception) {
                null
            }
        }.sortedByDescending { it.dateStr }
    }

    fun readLogFileText(file: File): String {
        return try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            "Error reading log file: ${e.message}"
        }
    }

    /**
     * Formats full readable text report of a daily attendance manifest.
     */
    fun formatDailyLogFullText(manifest: DailyManifestState, schoolName: String): String {
        val valuation = ManifestReceiptGenerator.calculateValuation(manifest)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val border = "=".repeat(64)
        val subBorder = "-".repeat(64)

        return buildString {
            appendLine(border)
            appendLine(schoolName.uppercase(Locale.ROOT).center(64))
            appendLine("OFFICIAL DAILY ATTENDANCE MANIFEST REPORT".center(64))
            appendLine("AUTOMATICALLY ARCHIVED ON-DEVICE BY DATE".center(64))
            appendLine(border)
            appendLine("Date of Manifest : ${manifest.dateStr}")
            appendLine("Generated At     : $now")
            appendLine("Session Status   : ${if (manifest.isHolidayOrWeekend) "Holiday/Weekend" else "Normal School Day"}")
            appendLine(subBorder)
            appendLine("--- ATTENDANCE SUMMARY METRICS ---")
            appendLine("Total Students Registered : ${manifest.totalStudents}")
            appendLine("Total Students Present    : ${manifest.attendedCount} (${String.format(Locale.US, "%.1f", valuation.attendanceRate)}%)")
            val absentRate = if (manifest.totalStudents > 0) (manifest.absentCount.toDouble() / manifest.totalStudents * 100.0) else 0.0
            appendLine("Total Students Absent     : ${manifest.absentCount} (${String.format(Locale.US, "%.1f", absentRate)}%)")
            val lateRate = if (manifest.attendedCount > 0) (manifest.lateCount.toDouble() / manifest.attendedCount * 100.0) else 0.0
            appendLine("Total Students Late       : ${manifest.lateCount} (${String.format(Locale.US, "%.1f", lateRate)}%)")
            appendLine("Total On-Time Arrivals    : ${valuation.onTimeCount} (${String.format(Locale.US, "%.1f", valuation.punctualityRate)}%)")
            appendLine(subBorder)
            appendLine("--- VALUATION & PERFORMANCE GRADE ---")
            appendLine("Overall Attendance Score  : ${String.format(Locale.US, "%.1f", valuation.attendanceRate)}%")
            appendLine("Valuation Grade           : ${valuation.grade}")
            appendLine("Grade Assessment          : ${valuation.gradeDescription}")
            appendLine(subBorder)

            // ABSENT STUDENTS SECTION
            appendLine("--- ABSENT STUDENTS (${manifest.absentStudents.size}) ---")
            if (manifest.absentStudents.isEmpty()) {
                appendLine("✓ No absences recorded for this day! 100% Student Presence.")
            } else {
                manifest.absentStudents.forEachIndexed { i, s ->
                    appendLine("${i + 1}. ${s.name} [Class: ${s.studentClass}] (RFID: ${s.rfid})")
                    if (s.parentPhone.isNotBlank()) appendLine("    Parent Phone: ${s.parentPhone}")
                    if (s.parentEmail.isNotBlank()) appendLine("    Parent Email: ${s.parentEmail}")
                }
            }
            appendLine(subBorder)

            // LATE STUDENTS SECTION
            appendLine("--- LATE STUDENTS (${manifest.lateStudents.size}) ---")
            if (manifest.lateStudents.isEmpty()) {
                appendLine("✓ No late arrivals recorded! All attendees arrived on time.")
            } else {
                manifest.lateStudents.forEachIndexed { i, l ->
                    appendLine("${i + 1}. ${l.studentName} [Class: ${l.studentClass}]")
                    appendLine("    Tap-In Time : ${l.tapInTime} | Status: ${l.comment}")
                }
            }
            appendLine(subBorder)

            // ATTENDED STUDENTS FEED
            appendLine("--- CARD TAP AUDIT FEED (${manifest.attendedStudents.size}) ---")
            if (manifest.attendedStudents.isEmpty()) {
                appendLine("No student card taps recorded for this day.")
            } else {
                manifest.attendedStudents.forEachIndexed { i, a ->
                    val outInfo = if (a.tapOutTime != null) " | Tap-Out: ${a.tapOutTime} (${a.duration})" else " | On-Premise"
                    val syncInfo = if (a.isSyncedToSheets) " [Synced]" else " [Pending Sync]"
                    appendLine("${i + 1}. ${a.studentName} (${a.studentClass}) - In: ${a.tapInTime}$outInfo - ${a.comment}$syncInfo")
                }
            }
            appendLine(border)
            appendLine("Device: KOLON POS KL-R9 • 58mm POS Thermal Terminal Record")
            appendLine("Report archived locally on device storage by default.")
            appendLine(border)
        }
    }

    /**
     * Formats comprehensive text report for a student's attendance & absence history.
     */
    fun formatStudentReportFullText(history: StudentAttendanceHistory, schoolName: String): String {
        val s = history.student
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val border = "=".repeat(64)
        val subBorder = "-".repeat(64)

        return buildString {
            appendLine(border)
            appendLine(schoolName.uppercase(Locale.ROOT).center(64))
            appendLine("STUDENT ATTENDANCE & ABSENCE AUDIT REPORT".center(64))
            appendLine(border)
            appendLine("Student Name    : ${s.name}")
            appendLine("Class/Grade     : ${s.studentClass}")
            appendLine("RFID Card UID   : ${s.rfid}")
            appendLine("Parent Phone    : ${s.parentPhone.ifBlank { "N/A" }}")
            appendLine("Parent Email    : ${s.parentEmail.ifBlank { "N/A" }}")
            appendLine("Generated At    : $now")
            appendLine(subBorder)
            appendLine("--- ATTENDANCE & ABSENCE PERFORMANCE ---")
            appendLine("Total School Days Tracked : ${history.totalRecordedDays}")
            appendLine("Days Present              : ${history.presentDays}")
            appendLine("Days Late                 : ${history.lateDays}")
            appendLine("Days Absent               : ${history.absentDays}")
            appendLine("Overall Attendance Rate   : ${String.format(Locale.US, "%.1f", history.attendancePercentage)}%")
            val rating = when {
                history.totalRecordedDays == 0 -> "No session data"
                history.attendancePercentage >= 95.0 -> "EXCELLENT (A+)"
                history.attendancePercentage >= 85.0 -> "GOOD (B)"
                history.attendancePercentage >= 70.0 -> "SATISFACTORY (C)"
                else -> "FREQUENT ABSENTEEISM (CRITICAL)"
            }
            appendLine("Attendance Standing       : $rating")
            appendLine(subBorder)

            // WHENEVER HE/SHE HAD BEEN ABSENT SECTION
            appendLine("--- ABSENCE HISTORY (WHENEVER HE/SHE HAD BEEN ABSENT) ---")
            if (history.absentDates.isEmpty()) {
                appendLine("✓ PERFECT RECORD: This student has NEVER been absent on recorded school days!")
            } else {
                appendLine("Total Absences: ${history.absentDates.size} day(s)")
                history.absentDates.forEachIndexed { idx, d ->
                    val dayOfWeek = try {
                        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(d)
                        SimpleDateFormat("EEEE", Locale.getDefault()).format(parsed ?: Date())
                    } catch (e: Exception) { "" }
                    appendLine("${idx + 1}. $d ($dayOfWeek) - ABSENT (No Card Tap Detected)")
                }
            }
            appendLine(subBorder)

            // CHRONOLOGICAL DAILY RECORD
            appendLine("--- CHRONOLOGICAL DAILY ATTENDANCE LOG ---")
            if (history.dailyRecords.isEmpty()) {
                appendLine("No daily logs recorded yet for this student.")
            } else {
                history.dailyRecords.forEach { r ->
                    val statusTag = when (r.status) {
                        "ABSENT" -> "[ABSENT]"
                        "LATE" -> "[LATE  ]"
                        "PRESENT" -> "[PRESENT]"
                        else -> "[${r.status}]"
                    }
                    val times = if (r.status != "ABSENT") {
                        "In: ${r.tapInTime ?: "--:--"}" + (r.tapOutTime?.let { " | Out: $it (${r.duration})" } ?: "")
                    } else {
                        "Marked Absent"
                    }
                    val commentStr = if (r.comment.isNotBlank()) " | ${r.comment}" else ""
                    appendLine("${r.date} (${r.dayOfWeek.take(3)}) $statusTag - $times$commentStr")
                }
            }
            appendLine(border)
            appendLine("Admin Signature / School Stamp: ___________________________")
            appendLine("Report archived locally on device storage by default.")
            appendLine(border)
        }
    }

    private fun String.center(width: Int): String {
        if (this.length >= width) return this
        val pad = (width - this.length) / 2
        return " ".repeat(pad) + this
    }

    fun shareFile(context: Context, file: File, title: String) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, title)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = android.content.Intent.createChooser(intent, title).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            android.widget.Toast.makeText(context, "Error sharing file: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun viewFileInExternalApp(context: Context, file: File) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = androidx.core.content.FileProvider.getUriForFile(context, authority, file)
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "text/plain")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = android.content.Intent.createChooser(intent, "Open with...").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            android.widget.Toast.makeText(context, "Error opening file: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
