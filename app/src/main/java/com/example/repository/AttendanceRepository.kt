package com.example.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassScheduleEntity
import com.example.data.local.ClassDayScheduleEntity
import com.example.data.local.SettingsEntity
import com.example.data.local.SpecialDayEntity
import com.example.data.local.StudentEntity
import com.example.data.local.StudentAttendanceHistory
import com.example.data.local.StudentDayRecord
import com.example.ui.DailyManifestState
import com.example.data.remote.GoogleSheetsApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class TapResult {
    data class Success(val record: AttendanceEntity, val student: StudentEntity, val isTapOut: Boolean, val message: String) : TapResult()
    data class CardCooldown(val studentName: String, val minutesLeft: Int) : TapResult()
    data class UnknownCard(val rfid: String) : TapResult()
    data class Error(val message: String) : TapResult()
}

class AttendanceRepository(private val context: Context) {

    private val db = AppDatabase.getDatabase(context)
    private val studentDao = db.studentDao()
    private val attendanceDao = db.attendanceDao()
    private val specialDayDao = db.specialDayDao()
    private val classScheduleDao = db.classScheduleDao()
    private val classDayScheduleDao = db.classDayScheduleDao()
    private val settingsDao = db.settingsDao()
    private val smsNotificationDao = db.smsNotificationDao()
    private val api = GoogleSheetsApi()
    val posSmsHelper = com.example.util.PosSmsHelper(context)

    val allStudents: Flow<List<StudentEntity>> = studentDao.getAllStudents()
    val studentCount: Flow<Int> = studentDao.getStudentCount()
    val settingsFlow: Flow<SettingsEntity?> = settingsDao.getSettingsFlow()
    val specialDaysFlow: Flow<List<SpecialDayEntity>> = specialDayDao.getAllSpecialDays()
    val classSchedulesFlow: Flow<List<ClassScheduleEntity>> = classScheduleDao.getAllClassSchedules()
    val classDaySchedulesFlow: Flow<List<ClassDayScheduleEntity>> = classDayScheduleDao.getAllClassDaySchedules()
    val pendingSmsCountFlow: Flow<Int> = smsNotificationDao.getPendingCountFlow()
    val pendingSmsFlow: Flow<List<com.example.data.local.SmsNotificationEntity>> = smsNotificationDao.getPendingNotificationsFlow()
    val allSmsNotificationsFlow: Flow<List<com.example.data.local.SmsNotificationEntity>> = smsNotificationDao.getAllNotificationsFlow()

    val allRecordedDatesFlow: Flow<List<String>> = attendanceDao.getAllRecordedDatesFlow()
    fun getTodayLogsFlow(dateStr: String): Flow<List<AttendanceEntity>> = attendanceDao.getAttendanceByDate(dateStr)
    fun getAllRecentLogsFlow(): Flow<List<AttendanceEntity>> = attendanceDao.getAllRecentLogs()

    init {
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                val current = studentDao.getAllStudentsList()
                if (current.isEmpty()) {
                    val backup = com.example.util.StudentBackupStorageHelper.loadBackup(context)
                    if (backup.isNotEmpty()) {
                        studentDao.insertStudents(backup)
                        Log.i("AttendanceRepo", "Restored ${backup.size} students from permanent storage backup")
                    }
                }
            } catch (e: Exception) {
                Log.e("AttendanceRepo", "Init backup check failed: ${e.message}")
            }
        }
    }

    suspend fun getSettings(): SettingsEntity {
        return settingsDao.getSettings() ?: SettingsEntity().also {
            settingsDao.updateSettings(it)
        }
    }

    suspend fun updateSettings(settings: SettingsEntity) {
        settingsDao.updateSettings(settings)
    }

    data class SyncSummary(
        val studentsSynced: Int,
        val attendanceSynced: Int,
        val totalFailed: Int
    )

    data class DualDispatchResult(
        val smsSuccess: Boolean,
        val emailSuccess: Boolean,
        val smsReason: String = "",
        val emailReason: String = ""
    )

    data class SheetSyncResult(
        val success: Boolean,
        val syncedCount: Int,
        val message: String
    )

    /**
     * Dispatches notifications to BOTH SMS (POS internal SIM) and Email (SMTP with Apps Script fallback).
     * Ensures Dual channel delivery on every alert sent.
     */
    suspend fun dispatchDualNotification(
        student: StudentEntity,
        eventType: String,
        subject: String,
        body: String,
        dateStr: String
    ): DualDispatchResult = withContext(Dispatchers.IO) {
        val settings = getSettings()
        var smsSuccess = false
        var smsReason = ""
        var emailSuccess = false
        var emailReason = ""

        // 1. Send SMS via native POS SIM
        if (student.parentPhone.isNotBlank()) {
            val smsResult = posSmsHelper.sendSms(student.parentPhone, body)
            when (smsResult) {
                is com.example.util.SmsSendResult.Success -> {
                    smsSuccess = true
                    smsNotificationDao.insertNotification(
                        com.example.data.local.SmsNotificationEntity(
                            date = dateStr,
                            rfid = student.rfid,
                            studentName = student.name,
                            studentClass = student.studentClass,
                            parentPhone = student.parentPhone,
                            eventType = eventType,
                            messageBody = body,
                            status = "SENT",
                            attempts = 1,
                            lastAttemptTime = System.currentTimeMillis()
                        )
                    )
                }
                is com.example.util.SmsSendResult.Failure -> {
                    smsReason = smsResult.reason
                    smsNotificationDao.insertNotification(
                        com.example.data.local.SmsNotificationEntity(
                            date = dateStr,
                            rfid = student.rfid,
                            studentName = student.name,
                            studentClass = student.studentClass,
                            parentPhone = student.parentPhone,
                            eventType = eventType,
                            messageBody = body,
                            status = "PENDING_RETRY",
                            attempts = 1,
                            lastAttemptTime = System.currentTimeMillis(),
                            errorMessage = smsResult.reason
                        )
                    )
                    val pendingCount = smsNotificationDao.getPendingNotifications().size
                    com.example.util.SmsBundleNotificationHelper.showUnsentSmsRechargeAlert(context, pendingCount)
                }
            }
        } else {
            smsReason = "No parent phone number provided"
        }

        // 2. Send Email (Dual Mode: SMTP first, fallback to Google Apps Script)
        if (student.parentEmail.isNotBlank()) {
            var sentViaSmtp = false
            if (settings.smtpHost.isNotBlank() && settings.smtpEmail.isNotBlank() && settings.smtpPassword.isNotBlank()) {
                val smtpRes = com.example.util.SmtpMailer.sendEmail(
                    host = settings.smtpHost,
                    port = settings.smtpPort,
                    username = settings.smtpEmail,
                    password = settings.smtpPassword,
                    recipient = student.parentEmail,
                    subject = subject,
                    bodyText = body,
                    fromName = settings.schoolName.ifBlank { "Ketha Academy" }
                )
                if (smtpRes is com.example.util.SmtpResult.Success) {
                    emailSuccess = true
                    sentViaSmtp = true
                    Log.i("AttendanceRepo", "Email successfully delivered via SMTP to ${student.parentEmail}")
                } else if (smtpRes is com.example.util.SmtpResult.Failure) {
                    emailReason = "SMTP: ${smtpRes.reason}"
                    Log.w("AttendanceRepo", "SMTP failed: ${smtpRes.reason}. Falling back to Apps Script...")
                }
            }

            if (!sentViaSmtp && settings.webAppUrl.isNotBlank()) {
                val scriptSent = api.sendParentEmailViaAppsScript(settings.webAppUrl, student.parentEmail, subject, body)
                if (scriptSent) {
                    emailSuccess = true
                    Log.i("AttendanceRepo", "Email successfully delivered via Google Apps Script to ${student.parentEmail}")
                } else if (emailReason.isBlank()) {
                    emailReason = "Apps Script email delivery failed"
                }
            }
        } else {
            emailReason = "No parent email provided"
        }

        DualDispatchResult(smsSuccess, emailSuccess, smsReason, emailReason)
    }

    suspend fun testSmtp(
        host: String,
        port: Int,
        user: String,
        pass: String,
        testRecipient: String
    ): com.example.util.SmtpResult {
        return com.example.util.SmtpMailer.sendEmail(
            host = host,
            port = port,
            username = user,
            password = pass,
            recipient = testRecipient,
            subject = "SMTP Test: NFC School Attendance",
            bodyText = "Hello,\n\nThis is a test notification confirming that SMTP Dual Email is active and operational!\n\nTimestamp: ${Date()}"
        )
    }

    fun getUnsyncedStudentCountFlow(): Flow<Int> = studentDao.getUnsyncedStudentCountFlow()
    fun getUnsyncedAttendanceCountFlow(): Flow<Int> = attendanceDao.getUnsyncedRecordCountFlow()
    suspend fun getUnsyncedStudentCount(): Int = studentDao.getUnsyncedStudentCount()
    suspend fun getUnsyncedAttendanceCount(): Int = attendanceDao.getUnsyncedRecordCount()

    suspend fun registerStudent(student: StudentEntity): Boolean = withContext(Dispatchers.IO) {
        val cleanStudent = student.copy(
            rfid = student.rfid.trim().uppercase(),
            name = student.name.trim(),
            studentClass = student.studentClass.trim(),
            parentEmail = student.parentEmail.trim(),
            parentPhone = student.parentPhone.trim(),
            isSyncedToSheets = false
        )
        studentDao.insertStudent(cleanStudent)
        // Persist local backup immediately
        try {
            com.example.util.StudentBackupStorageHelper.saveBackup(context, studentDao.getAllStudentsList())
        } catch (e: Exception) {
            Log.e("AttendanceRepo", "Error saving student backup: ${e.message}")
        }

        val settings = getSettings()
        if (settings.webAppUrl.isNotBlank()) {
            val synced = api.registerStudent(settings.webAppUrl, cleanStudent)
            if (synced) {
                studentDao.markStudentSynced(cleanStudent.rfid)
                return@withContext true
            }
        }
        return@withContext false
    }

    suspend fun updateStudent(student: StudentEntity): Boolean = withContext(Dispatchers.IO) {
        val cleanStudent = student.copy(
            rfid = student.rfid.trim().uppercase(),
            name = student.name.trim(),
            studentClass = student.studentClass.trim(),
            parentEmail = student.parentEmail.trim(),
            parentPhone = student.parentPhone.trim(),
            isSyncedToSheets = false
        )
        studentDao.updateStudentDetails(
            rfid = cleanStudent.rfid,
            name = cleanStudent.name,
            studentClass = cleanStudent.studentClass,
            parentEmail = cleanStudent.parentEmail,
            parentPhone = cleanStudent.parentPhone
        )
        // Persist local backup immediately
        try {
            com.example.util.StudentBackupStorageHelper.saveBackup(context, studentDao.getAllStudentsList())
        } catch (e: Exception) {
            Log.e("AttendanceRepo", "Error saving student backup: ${e.message}")
        }

        val settings = getSettings()
        if (settings.webAppUrl.isNotBlank()) {
            val synced = api.registerStudent(settings.webAppUrl, cleanStudent)
            if (synced) {
                studentDao.markStudentSynced(cleanStudent.rfid)
                return@withContext true
            }
        }
        return@withContext false
    }

    suspend fun deleteStudent(rfid: String) {
        studentDao.deleteStudent(rfid)
        try {
            com.example.util.StudentBackupStorageHelper.saveBackup(context, studentDao.getAllStudentsList())
        } catch (e: Exception) {
            Log.e("AttendanceRepo", "Error saving student backup: ${e.message}")
        }
    }

    suspend fun updateStudentClass(rfid: String, newClass: String): Boolean = withContext(Dispatchers.IO) {
        val cleanRfid = rfid.trim().uppercase()
        val cleanClass = newClass.trim()
        val student = studentDao.getStudentByRfid(cleanRfid) ?: return@withContext false
        val updated = student.copy(studentClass = cleanClass, isSyncedToSheets = false)
        studentDao.insertStudent(updated)
        val settings = getSettings()
        if (settings.webAppUrl.isNotBlank()) {
            val synced = api.registerStudent(settings.webAppUrl, updated)
            if (synced) {
                studentDao.markStudentSynced(cleanRfid)
            }
        }
        return@withContext true
    }

    suspend fun promoteStudents(rfids: List<String>, newClass: String): Int = withContext(Dispatchers.IO) {
        val cleanClass = newClass.trim()
        var count = 0
        val settings = getSettings()
        val updatedList = mutableListOf<StudentEntity>()
        for (rfid in rfids) {
            val student = studentDao.getStudentByRfid(rfid.trim().uppercase())
            if (student != null) {
                val updated = student.copy(studentClass = cleanClass, isSyncedToSheets = false)
                studentDao.insertStudent(updated)
                updatedList.add(updated)
                count++
            }
        }
        if (settings.webAppUrl.isNotBlank() && updatedList.isNotEmpty()) {
            val batchSuccess = api.syncStudents(settings.webAppUrl, updatedList)
            if (batchSuccess) {
                updatedList.forEach { studentDao.markStudentSynced(it.rfid) }
            } else {
                for (item in updatedList) {
                    if (api.registerStudent(settings.webAppUrl, item)) {
                        studentDao.markStudentSynced(item.rfid)
                    }
                }
            }
        }
        return@withContext count
    }

    suspend fun promoteEntireClass(oldClass: String, newClass: String): Int = withContext(Dispatchers.IO) {
        val cleanOld = oldClass.trim()
        val cleanNew = newClass.trim()
        val classStudents = studentDao.getAllStudents().firstOrNull()?.filter {
            it.studentClass.equals(cleanOld, ignoreCase = true)
        } ?: emptyList()

        if (classStudents.isEmpty()) return@withContext 0

        val updatedList = classStudents.map { it.copy(studentClass = cleanNew, isSyncedToSheets = false) }
        studentDao.insertStudents(updatedList)

        val settings = getSettings()
        if (settings.webAppUrl.isNotBlank()) {
            val batchSuccess = api.syncStudents(settings.webAppUrl, updatedList)
            if (batchSuccess) {
                updatedList.forEach { studentDao.markStudentSynced(it.rfid) }
            } else {
                for (item in updatedList) {
                    if (api.registerStudent(settings.webAppUrl, item)) {
                        studentDao.markStudentSynced(item.rfid)
                    }
                }
            }
        }
        return@withContext updatedList.size
    }

    suspend fun importPromotedStudents(students: List<StudentEntity>, targetClass: String): Int = withContext(Dispatchers.IO) {
        val cleanTargetClass = targetClass.trim()
        var count = 0
        val settings = getSettings()
        val updatedList = mutableListOf<StudentEntity>()
        for (item in students) {
            val cleanRfid = item.rfid.trim().uppercase()
            if (cleanRfid.isBlank()) continue
            val existing = studentDao.getStudentByRfid(cleanRfid)
            val updatedStudent = if (existing != null) {
                existing.copy(
                    studentClass = cleanTargetClass,
                    name = if (item.name.isNotBlank()) item.name.trim() else existing.name,
                    parentEmail = if (item.parentEmail.isNotBlank()) item.parentEmail.trim() else existing.parentEmail,
                    isSyncedToSheets = false
                )
            } else {
                StudentEntity(
                    rfid = cleanRfid,
                    name = item.name.trim(),
                    studentClass = cleanTargetClass,
                    parentEmail = item.parentEmail.trim(),
                    isSyncedToSheets = false
                )
            }
            studentDao.insertStudent(updatedStudent)
            updatedList.add(updatedStudent)
            count++
        }
        if (settings.webAppUrl.isNotBlank() && updatedList.isNotEmpty()) {
            val batchSuccess = api.syncStudents(settings.webAppUrl, updatedList)
            if (batchSuccess) {
                updatedList.forEach { studentDao.markStudentSynced(it.rfid) }
            } else {
                for (item in updatedList) {
                    if (api.registerStudent(settings.webAppUrl, item)) {
                        studentDao.markStudentSynced(item.rfid)
                    }
                }
            }
        }
        return@withContext count
    }

    suspend fun deleteClass(className: String) {
        studentDao.deleteClass(className.trim())
    }

    suspend fun addSpecialDay(day: SpecialDayEntity) {
        specialDayDao.insertSpecialDay(day)
    }

    suspend fun addSpecialDays(days: List<SpecialDayEntity>) {
        if (days.isNotEmpty()) {
            specialDayDao.insertSpecialDays(days)
        }
    }

    suspend fun deleteSpecialDay(date: String) {
        specialDayDao.deleteSpecialDay(date)
    }

    suspend fun deleteSpecialDays(dates: List<String>) {
        if (dates.isNotEmpty()) {
            specialDayDao.deleteSpecialDays(dates)
        }
    }

    suspend fun setClassSchedule(schedule: ClassScheduleEntity) {
        classScheduleDao.insertClassSchedule(schedule)
    }

    private fun dayOrder(calendarDayOfWeek: Int): Int {
        return when (calendarDayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 8
        }
    }

    suspend fun getClassWeeklySchedule(className: String): List<ClassDayScheduleEntity> = withContext(Dispatchers.IO) {
        val existing = classDayScheduleDao.getSchedulesForClass(className)
        if (existing.size == 7) {
            return@withContext existing.sortedBy { dayOrder(it.dayOfWeek) }
        }
        val existingMap = existing.associateBy { it.dayOfWeek }
        val defaultSettings = getSettings()
        val fallbackLegacy = classScheduleDao.getClassSchedule(className)
        val defaultStart = fallbackLegacy?.startTime ?: defaultSettings.defaultStartTime.ifBlank { "08:00" }
        val defaultEnd = fallbackLegacy?.endTime ?: defaultSettings.defaultEndTime.ifBlank { "15:00" }
        val defaultGrace = fallbackLegacy?.gracePeriodMinutes ?: 15

        val daysDef = listOf(
            Pair(Calendar.MONDAY, "Monday"),
            Pair(Calendar.TUESDAY, "Tuesday"),
            Pair(Calendar.WEDNESDAY, "Wednesday"),
            Pair(Calendar.THURSDAY, "Thursday"),
            Pair(Calendar.FRIDAY, "Friday"),
            Pair(Calendar.SATURDAY, "Saturday"),
            Pair(Calendar.SUNDAY, "Sunday")
        )

        daysDef.map { (dow, name) ->
            val isDefaultStudyDay = dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
            existingMap[dow] ?: ClassDayScheduleEntity(
                className = className,
                dayOfWeek = dow,
                dayName = name,
                isStudyDay = isDefaultStudyDay,
                startTime = defaultStart,
                endTime = defaultEnd,
                gracePeriodMinutes = defaultGrace
            )
        }
    }

    suspend fun saveClassWeeklySchedule(className: String, schedules: List<ClassDayScheduleEntity>) = withContext(Dispatchers.IO) {
        classDayScheduleDao.insertClassDaySchedules(schedules)
        val firstStudyDay = schedules.firstOrNull { it.isStudyDay } ?: schedules.firstOrNull()
        if (firstStudyDay != null) {
            classScheduleDao.insertClassSchedule(
                ClassScheduleEntity(
                    className = className,
                    startTime = firstStudyDay.startTime,
                    endTime = firstStudyDay.endTime,
                    gracePeriodMinutes = firstStudyDay.gracePeriodMinutes
                )
            )
        }
    }

    companion object {
        private val debounceLock = Any()
        @Volatile
        private var lastProcessedRfid: String? = null
        @Volatile
        private var lastProcessedTime: Long = 0L
        @Volatile
        private var lastProcessedResult: TapResult? = null
    }

    private fun recordAndCache(rfid: String, timestamp: Long, result: TapResult): TapResult {
        synchronized(debounceLock) {
            lastProcessedRfid = rfid
            lastProcessedTime = timestamp
            lastProcessedResult = result
        }
        return result
    }

    suspend fun processCardTap(rfid: String): TapResult = withContext(Dispatchers.IO) {
        val cleanRfid = rfid.trim().uppercase()
        if (cleanRfid.isBlank()) {
            return@withContext TapResult.Error("Invalid card ID")
        }

        val currentTime = System.currentTimeMillis()
        synchronized(debounceLock) {
            if (cleanRfid == lastProcessedRfid && (currentTime - lastProcessedTime) < 1500L) {
                lastProcessedResult?.let { return@withContext it }
            }
        }

        val student = studentDao.getStudentByRfid(cleanRfid)
            ?: return@withContext recordAndCache(cleanRfid, currentTime, TapResult.UnknownCard(cleanRfid))
        val canonicalRfid = student.rfid

        val settings = getSettings()
        val now = Date(currentTime)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val dateStr = dateFormat.format(now)
        val timeStr = timeFormat.format(now)

        val cooldownMs = (settings.tapCooldownMinutes * 60 * 1000).toLong()

        // Check last tap for 10-minute cooldown
        val lastTap = attendanceDao.getLastTapForStudent(canonicalRfid)
        if (lastTap != null) {
            val timeDiff = now.time - lastTap.timestamp
            if (timeDiff < cooldownMs) {
                val remainingMinutes = (((cooldownMs - timeDiff) / 1000) / 60).toInt() + 1
                return@withContext recordAndCache(cleanRfid, currentTime, TapResult.CardCooldown(student.name, remainingMinutes))
            }
        }

        val todayRecord = attendanceDao.getTodayRecordForStudent(canonicalRfid, dateStr)

        val cal = Calendar.getInstance().apply { time = now }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daySchedule = classDayScheduleDao.getScheduleForClassAndDay(student.studentClass, dayOfWeek)
        val fallbackSchedule = classScheduleDao.getClassSchedule(student.studentClass)

        if (todayRecord == null) {
            // === TAP IN ===
            val startTimeStr = daySchedule?.startTime ?: fallbackSchedule?.startTime ?: settings.defaultStartTime
            val graceMinutes = daySchedule?.gracePeriodMinutes ?: fallbackSchedule?.gracePeriodMinutes ?: 15
            val comment = determineTapInComment(timeStr, startTimeStr, graceMinutes)

            var record = AttendanceEntity(
                date = dateStr,
                rfid = canonicalRfid,
                studentName = student.name,
                studentClass = student.studentClass,
                parentEmail = student.parentEmail,
                tapInTime = timeStr,
                comment = comment,
                timestamp = now.time
            )

            val recordId = attendanceDao.insertAttendance(record)
            record = record.copy(id = recordId)

            // Send Late Notification (Dual: SMS via POS SIM & Email via SMTP / Apps Script) if student is late
            var emailSent = false
            if (comment.contains("Late", ignoreCase = true)) {
                val isHolidayOrWeekend = isWeekendOrHolidayForClass(dateStr, student.studentClass)
                if (!isHolidayOrWeekend) {
                    val subject = com.example.util.AttendanceNotificationHelper.generateLateNotificationSubject(student.name)
                    val body = com.example.util.AttendanceNotificationHelper.generateLateNotificationBody(student.name, student.studentClass, dateStr, timeStr)

                    val existingSms = smsNotificationDao.getNotification(cleanRfid, dateStr, "LATE")
                    if (existingSms == null) {
                        val dualRes = dispatchDualNotification(student, "LATE", subject, body, dateStr)
                        if (dualRes.emailSuccess) {
                            attendanceDao.markLateEmailSent(recordId)
                            record = record.copy(lateEmailSent = true)
                        }
                    }
                }
            }

            // Sync to Google Sheets
            val synced = api.syncAttendanceRecords(settings.webAppUrl, listOf(record))
            if (synced) {
                attendanceDao.markSynced(recordId)
                record = record.copy(isSyncedToSheets = true)
            }

            val successTapIn = TapResult.Success(
                record = record,
                student = student,
                isTapOut = false,
                message = "Tap-In Recorded (${record.comment})"
            )
            return@withContext recordAndCache(cleanRfid, currentTime, successTapIn)
        } else {
            // === TAP OUT ===
            val duration = calculateDuration(todayRecord.tapInTime, timeStr)
            val endTimeStr = daySchedule?.endTime ?: fallbackSchedule?.endTime ?: settings.defaultEndTime
            
            var comment = todayRecord.comment
            if (timeStr < endTimeStr && !comment.contains("Early")) {
                comment += " (Early Departure)"
            }

            var updatedRecord = todayRecord.copy(
                tapOutTime = timeStr,
                duration = duration,
                comment = comment,
                timestamp = now.time,
                isSyncedToSheets = false
            )

            attendanceDao.updateAttendance(updatedRecord)

            val synced = api.syncAttendanceRecords(settings.webAppUrl, listOf(updatedRecord))
            if (synced) {
                attendanceDao.markSynced(updatedRecord.id)
                updatedRecord = updatedRecord.copy(isSyncedToSheets = true)
            }

            val successTapOut = TapResult.Success(
                record = updatedRecord,
                student = student,
                isTapOut = true,
                message = "Tap-Out Recorded ($duration)"
            )
            return@withContext recordAndCache(cleanRfid, currentTime, successTapOut)
        }
    }

    suspend fun isWeekendOrHoliday(dateStr: String): Boolean {
        return isWeekendOrHolidayForClass(dateStr, "")
    }

    suspend fun isWeekendOrHolidayForClass(dateStr: String, className: String): Boolean {
        try {
            val specialDay = specialDayDao.getSpecialDayByDate(dateStr)
            if (specialDay != null) return true

            val format = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = format.parse(dateStr) ?: return false
            val cal = Calendar.getInstance().apply { time = date }
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)

            if (className.isNotBlank()) {
                val daySched = classDayScheduleDao.getScheduleForClassAndDay(className, dayOfWeek)
                if (daySched != null) {
                    // Not a study day -> guarded as weekend for this class!
                    return !daySched.isStudyDay
                }
            }

            return dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        } catch (e: Exception) {
            return false
        }
    }

    /**
     * Strictly synchronizes students between Google Sheets and local app database.
     * Ensures the student count and details in the app match Google Sheets exactly,
     * including manual additions or deletions made in Google Sheets.
     */
    suspend fun syncStudentsFromSheets(webAppUrl: String? = null): SheetSyncResult = withContext(Dispatchers.IO) {
        val targetUrl = (webAppUrl ?: getSettings().webAppUrl).trim().removeSurrounding("\"").trim()
        if (targetUrl.isBlank()) {
            return@withContext SheetSyncResult(false, 0, "Web App URL is blank in Settings")
        }

        try {
            // 1. Push any local unsynced students first
            val unsyncedLocal = studentDao.getUnsyncedStudents()
            if (unsyncedLocal.isNotEmpty()) {
                val pushed = api.syncStudents(targetUrl, unsyncedLocal)
                if (pushed) {
                    studentDao.markStudentsSynced(unsyncedLocal.map { it.rfid })
                }
            }

            // 2. Fetch all registered students from Google Sheets
            val fetchResult = api.fetchStudentsDetailed(targetUrl)
            if (!fetchResult.isSuccess) {
                return@withContext SheetSyncResult(
                    false, 0,
                    fetchResult.errorMessage.ifBlank { "Failed to fetch students from Google Sheets. Check Apps Script URL & access settings." }
                )
            }
            val remoteStudents = fetchResult.students

            val remoteRfids = remoteStudents.map { it.rfid.uppercase().trim() }.toSet()

            // 3. Upsert remote students into local DB
            for (remote in remoteStudents) {
                val existing = studentDao.getStudentByRfid(remote.rfid)
                if (existing == null) {
                    studentDao.insertStudent(remote.copy(isSyncedToSheets = true))
                } else {
                    studentDao.updateStudentDetails(
                        rfid = remote.rfid,
                        name = remote.name,
                        studentClass = remote.studentClass,
                        parentEmail = remote.parentEmail,
                        parentPhone = remote.parentPhone
                    )
                    studentDao.markStudentSynced(remote.rfid)
                }
            }

            // 4. Handle deletions in Google Sheets: delete local synced records no longer in remote
            if (remoteRfids.isNotEmpty()) {
                studentDao.deleteStudentsNotInList(remoteRfids.toList())
            }

            // 5. Update local permanent storage backup so data never collapses
            val allCurrent = studentDao.getAllStudentsList()
            try {
                com.example.util.StudentBackupStorageHelper.saveBackup(context, allCurrent)
            } catch (e: Exception) {
                Log.e("AttendanceRepo", "Error saving backup during sync: ${e.message}")
            }

            SheetSyncResult(true, allCurrent.size, "Successfully synced ${allCurrent.size} students with Google Sheets")
        } catch (e: Exception) {
            Log.e("AttendanceRepo", "Error syncing students: ${e.message}", e)
            SheetSyncResult(false, 0, "Sync failed: ${e.localizedMessage ?: e.message}")
        }
    }

    /**
     * Fetches daily attendance flow from the live Google Sheet for the given date,
     * reconciling any taps recorded in Sheets into local Room DB so LIVE TAP FLOW is accurate.
     */
    suspend fun syncDailyAttendanceFromSheets(dateStr: String, webAppUrl: String? = null): SheetSyncResult = withContext(Dispatchers.IO) {
        val targetUrl = (webAppUrl ?: getSettings().webAppUrl).trim().removeSurrounding("\"").trim()
        if (targetUrl.isBlank()) {
            return@withContext SheetSyncResult(false, 0, "Web App URL is blank in Settings")
        }

        try {
            // 1. Push any local unsynced records for dateStr first
            val unsyncedRecords = attendanceDao.getUnsyncedRecords().filter { it.date == dateStr }
            if (unsyncedRecords.isNotEmpty()) {
                val pushed = api.syncAttendanceRecords(targetUrl, unsyncedRecords)
                if (pushed) {
                    unsyncedRecords.forEach { attendanceDao.markSynced(it.id) }
                }
            }

            // 2. Fetch live rows from Google Sheets for dateStr
            val fetchResult = api.fetchDailyAttendanceDetailed(targetUrl, dateStr)
            if (!fetchResult.isSuccess) {
                return@withContext SheetSyncResult(
                    false, 0,
                    fetchResult.errorMessage.ifBlank { "Could not fetch attendance from Google Sheets for $dateStr" }
                )
            }
            val remoteRecords = fetchResult.records

            var mergedCount = 0
            for (remote in remoteRecords) {
                var rfid = remote.rfid.trim().uppercase()
                if (rfid.isBlank()) {
                    val found = studentDao.findStudentByNameAndClass(remote.studentName, remote.studentClass)
                    if (found != null) {
                        rfid = found.rfid
                    }
                }

                val existing = attendanceDao.findRecord(dateStr, rfid, remote.studentName, remote.studentClass)
                if (existing == null) {
                    val newEntity = remote.copy(
                        rfid = rfid,
                        isSyncedToSheets = true,
                        timestamp = System.currentTimeMillis()
                    )
                    attendanceDao.insertAttendance(newEntity)
                    mergedCount++
                } else {
                    val updated = existing.copy(
                        tapInTime = if (existing.tapInTime.isBlank()) remote.tapInTime else existing.tapInTime,
                        tapOutTime = remote.tapOutTime ?: existing.tapOutTime,
                        duration = remote.duration ?: existing.duration,
                        comment = remote.comment.ifBlank { existing.comment },
                        isSyncedToSheets = true
                    )
                    attendanceDao.updateAttendance(updated)
                    mergedCount++
                }
            }

            SheetSyncResult(true, mergedCount, "Fetched $mergedCount live attendance records for $dateStr")
        } catch (e: Exception) {
            Log.e("AttendanceRepo", "Error syncing daily attendance: ${e.message}", e)
            SheetSyncResult(false, 0, "Attendance sync error: ${e.localizedMessage ?: e.message}")
        }
    }

    suspend fun syncAllUnsynced(): SyncSummary = withContext(Dispatchers.IO) {
        val settings = getSettings()
        val cleanUrl = settings.webAppUrl.trim().removeSurrounding("\"").trim()
        if (cleanUrl.isBlank()) return@withContext SyncSummary(0, 0, 0)

        var studentsSynced = 0
        var attendanceSynced = 0
        var totalFailed = 0

        // 1. Sync local unsynced registered students
        val unsyncedStudents = studentDao.getUnsyncedStudents()
        if (unsyncedStudents.isNotEmpty()) {
            val batchSuccess = api.syncStudents(cleanUrl, unsyncedStudents)
            if (batchSuccess) {
                unsyncedStudents.forEach { studentDao.markStudentSynced(it.rfid) }
                studentsSynced = unsyncedStudents.size
            } else {
                for (student in unsyncedStudents) {
                    val ok = api.registerStudent(cleanUrl, student)
                    if (ok) {
                        studentDao.markStudentSynced(student.rfid)
                        studentsSynced++
                    } else {
                        totalFailed++
                    }
                }
            }
        }

        // 2. Strict sync: mirror students from Google Sheets so app count == sheet count
        syncStudentsFromSheets(cleanUrl)

        // 3. Sync unsynced attendance records
        val unsyncedRecords = attendanceDao.getUnsyncedRecords()
        if (unsyncedRecords.isNotEmpty()) {
            val success = api.syncAttendanceRecords(cleanUrl, unsyncedRecords)
            if (success) {
                unsyncedRecords.forEach { attendanceDao.markSynced(it.id) }
                attendanceSynced = unsyncedRecords.size
            } else {
                totalFailed += unsyncedRecords.size
            }
        }

        // 4. Live tap flow: fetch today's attendance flow from Google Sheets
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        syncDailyAttendanceFromSheets(todayStr, cleanUrl)

        // 5. Retry unsent SMS
        retryUnsentSms()

        SyncSummary(studentsSynced, attendanceSynced, totalFailed)
    }

    suspend fun syncUnsentRecords(): Int = withContext(Dispatchers.IO) {
        val summary = syncAllUnsynced()
        summary.attendanceSynced + summary.studentsSynced
    }

    suspend fun getAbsentStudentsForDate(dateStr: String): List<StudentEntity> = withContext(Dispatchers.IO) {
        val all = studentDao.getAllStudents().firstOrNull() ?: emptyList()
        val todayRecords = attendanceDao.getAttendanceByDate(dateStr).firstOrNull() ?: emptyList()
        val attendedRfids = todayRecords.map { it.rfid.uppercase() }.toSet()
        return@withContext all.filter { !attendedRfids.contains(it.rfid.uppercase()) }
    }

    data class NotificationDispatchResult(
        val emailCount: Int,
        val smsSentCount: Int,
        val smsPendingCount: Int
    )

    suspend fun sendAbsentNotifications(dateStr: String): NotificationDispatchResult = withContext(Dispatchers.IO) {
        val specialDay = specialDayDao.getSpecialDayByDate(dateStr)
        if (specialDay != null) return@withContext NotificationDispatchResult(0, 0, 0)
        val absents = getAbsentStudentsForDate(dateStr)
        var emailCount = 0
        var smsSentCount = 0
        var smsPendingCount = 0

        for (student in absents) {
            if (isWeekendOrHolidayForClass(dateStr, student.studentClass)) {
                // Guarded as weekend / non-study day for this class: do not mark absent
                continue
            }
            val subject = com.example.util.AttendanceNotificationHelper.generateAbsentNotificationSubject(student.name)
            val body = com.example.util.AttendanceNotificationHelper.generateAbsentNotificationBody(student.name, student.studentClass, dateStr)

            // Deduplication: Check if notification already dispatched/queued today for this student
            val existingNotification = smsNotificationDao.getNotification(student.rfid, dateStr, "ABSENT")

            if (existingNotification == null) {
                val dualResult = dispatchDualNotification(student, "ABSENT", subject, body, dateStr)
                if (dualResult.emailSuccess) emailCount++
                if (dualResult.smsSuccess) smsSentCount++ else smsPendingCount++
            }
        }

        if (smsPendingCount > 0) {
            val totalPending = smsNotificationDao.getPendingNotifications().size
            com.example.util.SmsBundleNotificationHelper.showUnsentSmsRechargeAlert(context, totalPending)
        }

        NotificationDispatchResult(emailCount, smsSentCount, smsPendingCount)
    }

    data class ClassEndAbsentResult(
        val processedClasses: List<String> = emptyList(),
        val totalAbsentRecorded: Int = 0,
        val smsSentCount: Int = 0,
        val smsPendingCount: Int = 0,
        val emailCount: Int = 0
    )

    /**
     * For each study day, automatically identifies absent students and sends SMS alerts
     * to their parents as soon as the scheduled class session ends (currentTime >= endTime).
     * Deduplicates so each absent student is only notified once per date.
     */
    suspend fun checkAndDispatchClassEndAbsentNotifications(
        targetDateStr: String? = null,
        targetTimeStr: String? = null
    ): ClassEndAbsentResult = withContext(Dispatchers.IO) {
        val now = Date()
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val sdfTime = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateStr = targetDateStr ?: sdfDate.format(now)
        val currentTimeStr = targetTimeStr ?: sdfTime.format(now)

        // Global school holiday / special day guard
        val specialDay = specialDayDao.getSpecialDayByDate(dateStr)
        if (specialDay != null) {
            return@withContext ClassEndAbsentResult()
        }

        val allStudents = studentDao.getAllStudentsList()
        if (allStudents.isEmpty()) {
            return@withContext ClassEndAbsentResult()
        }

        val cal = Calendar.getInstance().apply {
            time = try { sdfDate.parse(dateStr) ?: now } catch (_: Exception) { now }
        }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)

        val settings = getSettings()
        val studentsByClass = allStudents.groupBy { it.studentClass.trim() }
        val processedClasses = mutableListOf<String>()
        var totalAbsentRecorded = 0
        var totalSmsSent = 0
        var totalSmsPending = 0
        var totalEmail = 0

        for ((className, studentsInClass) in studentsByClass) {
            if (className.isBlank()) continue

            // 1. Guard: Check if today is a study day for this specific class
            if (isWeekendOrHolidayForClass(dateStr, className)) {
                // Not a study day for this class (weekend or class-specific off day)
                continue
            }

            // 2. Schedule lookup: determine scheduled end time for today
            val daySched = classDayScheduleDao.getScheduleForClassAndDay(className, dayOfWeek)
            val fallbackSched = classScheduleDao.getClassSchedule(className)
            val scheduledEndTime = (daySched?.endTime ?: fallbackSched?.endTime ?: settings.defaultEndTime.ifBlank { "15:00" }).take(5)

            // 3. Has the class session ended? (currentTime >= endTime)
            if (currentTimeStr < scheduledEndTime) {
                // Class session is still in progress
                continue
            }

            processedClasses.add(className)

            // 4. Record absent students and dispatch SMS to parents
            for (student in studentsInClass) {
                val cleanRfid = student.rfid.trim().uppercase()
                val todayRecord = attendanceDao.getTodayRecordForStudent(cleanRfid, dateStr)
                if (todayRecord != null) {
                    // Student attended (tapped card)
                    continue
                }

                // Deduplication: Has parent already been notified/recorded as ABSENT today?
                val existingNotification = smsNotificationDao.getNotification(cleanRfid, dateStr, "ABSENT")
                if (existingNotification != null) {
                    // Already recorded and alerted today
                    continue
                }

                // Student is absent for this study day's session: dispatch SMS & dual notification
                val subject = com.example.util.AttendanceNotificationHelper.generateAbsentNotificationSubject(student.name)
                val body = com.example.util.AttendanceNotificationHelper.generateAbsentNotificationBody(
                    student.name,
                    student.studentClass,
                    dateStr
                )

                val dualRes = dispatchDualNotification(student, "ABSENT", subject, body, dateStr)
                totalAbsentRecorded++
                if (dualRes.smsSuccess) totalSmsSent++ else totalSmsPending++
                if (dualRes.emailSuccess) totalEmail++
            }
        }

        if (totalAbsentRecorded > 0) {
            // Update the stored daily manifest so the absent record is formally archived on device storage
            try {
                val manifest = getDailyManifestForDate(dateStr)
                val schoolName = settings.schoolName.ifBlank { "Ketha Academy" }
                com.example.util.DailyLogStorageHelper.autoSaveDailyManifest(context, manifest, schoolName)
            } catch (e: Exception) {
                Log.e("AttendanceRepo", "Error updating daily manifest after absent SMS: ${e.message}")
            }
        }

        ClassEndAbsentResult(
            processedClasses = processedClasses,
            totalAbsentRecorded = totalAbsentRecorded,
            smsSentCount = totalSmsSent,
            smsPendingCount = totalSmsPending,
            emailCount = totalEmail
        )
    }

    suspend fun sendAbsentNotificationEmails(dateStr: String): Int = withContext(Dispatchers.IO) {
        val result = sendAbsentNotifications(dateStr)
        result.emailCount + result.smsSentCount
    }

    data class SmsRetryResult(
        val sentCount: Int,
        val failedCount: Int,
        val remainingPending: Int
    )

    suspend fun retryUnsentSms(): SmsRetryResult = withContext(Dispatchers.IO) {
        val pendingList = smsNotificationDao.getPendingNotifications()
        if (pendingList.isEmpty()) {
            com.example.util.SmsBundleNotificationHelper.clearAlert(context)
            return@withContext SmsRetryResult(0, 0, 0)
        }

        var sentCount = 0
        var failedCount = 0

        for (item in pendingList) {
            val result = posSmsHelper.sendSms(item.parentPhone, item.messageBody)
            val now = System.currentTimeMillis()
            when (result) {
                is com.example.util.SmsSendResult.Success -> {
                    smsNotificationDao.updateNotification(
                        item.copy(
                            status = "SENT",
                            attempts = item.attempts + 1,
                            lastAttemptTime = now,
                            errorMessage = null
                        )
                    )
                    sentCount++
                }
                is com.example.util.SmsSendResult.Failure -> {
                    smsNotificationDao.updateNotification(
                        item.copy(
                            attempts = item.attempts + 1,
                            lastAttemptTime = now,
                            errorMessage = result.reason
                        )
                    )
                    failedCount++
                }
            }
        }

        val remaining = smsNotificationDao.getPendingNotifications().size
        if (remaining > 0) {
            com.example.util.SmsBundleNotificationHelper.showUnsentSmsRechargeAlert(context, remaining)
        } else {
            com.example.util.SmsBundleNotificationHelper.clearAlert(context)
        }

        SmsRetryResult(sentCount, failedCount, remaining)
    }

    suspend fun deleteSmsNotification(id: Long) = withContext(Dispatchers.IO) {
        smsNotificationDao.deleteNotification(id)
        val remaining = smsNotificationDao.getPendingNotifications().size
        if (remaining == 0) {
            com.example.util.SmsBundleNotificationHelper.clearAlert(context)
        } else {
            com.example.util.SmsBundleNotificationHelper.showUnsentSmsRechargeAlert(context, remaining)
        }
    }

    suspend fun clearPendingSmsNotifications() = withContext(Dispatchers.IO) {
        smsNotificationDao.clearPendingNotifications()
        com.example.util.SmsBundleNotificationHelper.clearAlert(context)
    }

    suspend fun testConnection(url: String): GoogleSheetsApi.DiagnosticResult {
        return api.testConnection(url)
    }

    private fun determineTapInComment(tapIn: String, startTime: String, graceMinutes: Int): String {
        try {
            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            val tapDate = sdf.parse(tapIn.take(5)) ?: return "On-Time"
            val startDate = sdf.parse(startTime) ?: return "On-Time"
            val diffMs = tapDate.time - startDate.time
            val diffMinutes = TimeUnit.MILLISECONDS.toMinutes(diffMs)
            return if (diffMinutes > graceMinutes) {
                "Late (${diffMinutes}m)"
            } else {
                "On-Time"
            }
        } catch (e: Exception) {
            return "On-Time"
        }
    }

    private fun calculateDuration(start: String, end: String): String {
        try {
            val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            val startDate = sdf.parse(start) ?: return "N/A"
            val endDate = sdf.parse(end) ?: return "N/A"
            var diffMs = endDate.time - startDate.time
            if (diffMs < 0) diffMs += 24 * 60 * 60 * 1000 // Crosses midnight
            val hours = TimeUnit.MILLISECONDS.toHours(diffMs)
            val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMs) % 60
            return "${hours}h ${minutes}m"
        } catch (e: Exception) {
            return "N/A"
        }
    }

    suspend fun getAllRecordedDates(): List<String> = withContext(Dispatchers.IO) {
        val dates = attendanceDao.getAllRecordedDates().toMutableList()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        if (!dates.contains(today)) {
            dates.add(0, today)
        }
        dates.distinct().sortedDescending()
    }

    suspend fun getDailyManifestForDate(dateStr: String): DailyManifestState = withContext(Dispatchers.IO) {
        val all = studentDao.getAllStudents().firstOrNull() ?: emptyList()
        val logs = attendanceDao.getAttendanceListByDate(dateStr)
        val isHoliday = isWeekendOrHoliday(dateStr)
        val totalStudents = all.size
        val attendedCount = logs.size
        val lateStudents = logs.filter { it.comment.contains("Late", ignoreCase = true) }
        val attendedRfids = logs.map { it.rfid.uppercase() }.toSet()

        // If it is a weekend or holiday and no attendance logs exist, do not penalize students with absences
        val absentStudents = if (isHoliday && attendedCount == 0) {
            emptyList()
        } else {
            all.filter { student ->
                !attendedRfids.contains(student.rfid.uppercase()) && !isWeekendOrHolidayForClass(dateStr, student.studentClass)
            }
        }

        DailyManifestState(
            dateStr = dateStr,
            totalStudents = totalStudents,
            attendedCount = attendedCount,
            lateCount = lateStudents.size,
            absentCount = absentStudents.size,
            lateStudents = lateStudents,
            absentStudents = absentStudents,
            attendedStudents = logs,
            isHolidayOrWeekend = isHoliday
        )
    }

    suspend fun getStudentAttendanceHistory(rfid: String): StudentAttendanceHistory? = withContext(Dispatchers.IO) {
        val cleanRfid = rfid.trim().uppercase()
        val student = studentDao.getStudentByRfid(cleanRfid) ?: return@withContext null

        val allRecordedDates = getAllRecordedDates()
        val studentRecords = attendanceDao.getAttendanceForStudent(cleanRfid).associateBy { it.date }

        val dailyRecords = mutableListOf<StudentDayRecord>()
        val absentDates = mutableListOf<String>()
        var onTimeCount = 0
        var lateCount = 0
        var trackedSchoolDays = 0
        var holidayCount = 0

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dayOfWeekFormat = SimpleDateFormat("EEEE", Locale.getDefault())
        val todayStr = sdf.format(Date())

        // Determine student registration date string to prevent retroactive absences
        val regDateStr = try {
            if (student.registeredAt > 0) sdf.format(Date(student.registeredAt)) else ""
        } catch (e: Exception) { "" }

        for (date in allRecordedDates) {
            val dayOfWeek = try {
                val parsed = sdf.parse(date)
                dayOfWeekFormat.format(parsed ?: Date())
            } catch (e: Exception) { "" }

            val record = studentRecords[date]
            val isHoliday = isWeekendOrHolidayForClass(date, student.studentClass)
            val isBeforeEnrollment = regDateStr.isNotBlank() && date < regDateStr

            if (record != null) {
                trackedSchoolDays++
                val isLate = record.comment.contains("Late", ignoreCase = true)
                if (isLate) {
                    lateCount++
                } else {
                    onTimeCount++
                }
                dailyRecords.add(
                    StudentDayRecord(
                        date = date,
                        dayOfWeek = dayOfWeek,
                        status = if (isLate) "LATE" else "PRESENT",
                        tapInTime = record.tapInTime,
                        tapOutTime = record.tapOutTime,
                        duration = record.duration,
                        comment = record.comment
                    )
                )
            } else if (isBeforeEnrollment) {
                // Not yet registered on this date - do not mark as absent
                dailyRecords.add(
                    StudentDayRecord(
                        date = date,
                        dayOfWeek = dayOfWeek,
                        status = "NOT_ENROLLED",
                        comment = "Enrolled on $regDateStr"
                    )
                )
            } else if (isHoliday) {
                holidayCount++
                dailyRecords.add(
                    StudentDayRecord(
                        date = date,
                        dayOfWeek = dayOfWeek,
                        status = "HOLIDAY",
                        comment = "Class Weekend / Scheduled Holiday"
                    )
                )
            } else {
                // School day with no card tap
                val tapsInSchoolToday = if (date == todayStr) attendanceDao.getAttendanceListByDate(todayStr).size else 1
                if (date == todayStr && tapsInSchoolToday == 0) {
                    // School day has not recorded attendance yet
                    dailyRecords.add(
                        StudentDayRecord(
                            date = date,
                            dayOfWeek = dayOfWeek,
                            status = "PENDING",
                            comment = "School day in progress (Pending tap)"
                        )
                    )
                } else {
                    trackedSchoolDays++
                    absentDates.add(date)
                    dailyRecords.add(
                        StudentDayRecord(
                            date = date,
                            dayOfWeek = dayOfWeek,
                            status = "ABSENT",
                            comment = "Absent - No card tap recorded"
                        )
                    )
                }
            }
        }

        val totalPresent = onTimeCount + lateCount
        val absentCount = absentDates.size
        val attendancePercentage = if (trackedSchoolDays > 0) {
            (totalPresent.toDouble() / trackedSchoolDays * 100.0).coerceIn(0.0, 100.0)
        } else {
            100.0
        }
        val punctualityPercentage = if (totalPresent > 0) {
            (onTimeCount.toDouble() / totalPresent * 100.0).coerceIn(0.0, 100.0)
        } else {
            100.0
        }

        StudentAttendanceHistory(
            student = student,
            totalRecordedDays = trackedSchoolDays,
            presentDays = totalPresent,
            onTimeDays = onTimeCount,
            lateDays = lateCount,
            absentDays = absentCount,
            holidayDays = holidayCount,
            attendancePercentage = attendancePercentage,
            punctualityPercentage = punctualityPercentage,
            absentDates = absentDates,
            dailyRecords = dailyRecords
        )
    }
}

