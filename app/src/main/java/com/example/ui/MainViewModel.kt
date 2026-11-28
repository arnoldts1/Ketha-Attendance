package com.example.ui

import android.app.Activity
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassScheduleEntity
import com.example.data.local.ClassDayScheduleEntity
import com.example.data.local.SettingsEntity
import com.example.data.local.SmsNotificationEntity
import com.example.data.local.SpecialDayEntity
import com.example.data.local.StudentEntity
import com.example.data.local.StudentAttendanceHistory
import com.example.data.local.StudentDayRecord
import com.example.data.remote.GoogleSheetsApi
import com.example.repository.AttendanceRepository
import com.example.repository.TapResult
import com.example.service.AttendanceForegroundService
import com.example.util.DailyLogStorageHelper
import com.example.util.ManifestReceiptGenerator
import com.example.util.NetworkConnectivityObserver
import com.example.util.PosPrintResult
import com.example.util.PosThermalPrinterHelper
import com.example.util.PrinterDiagnostics
import com.example.util.SmsRetryReceiver
import com.example.util.SoundFeedbackHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DailyManifestState(
    val dateStr: String = "",
    val totalStudents: Int = 0,
    val attendedCount: Int = 0,
    val lateCount: Int = 0,
    val absentCount: Int = 0,
    val lateStudents: List<AttendanceEntity> = emptyList(),
    val absentStudents: List<StudentEntity> = emptyList(),
    val attendedStudents: List<AttendanceEntity> = emptyList(),
    val isHolidayOrWeekend: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AttendanceRepository(application)
    val networkObserver = NetworkConnectivityObserver(application)
    val posPrinterHelper = PosThermalPrinterHelper(application)

    // Online Connectivity State
    private val _isOnline = MutableStateFlow(networkObserver.isCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    // Unsynced Counts
    val unsyncedStudentsCount = MutableStateFlow(0)
    val unsyncedRecordsCount = MutableStateFlow(0)

    // Settings
    private val _settings = MutableStateFlow(SettingsEntity())
    val settings: StateFlow<SettingsEntity> = _settings.asStateFlow()

    // Export & POS Thermal Printing States
    val selectedExportMethod = MutableStateFlow("THERMAL_PRINTER")
    val isPrinting = MutableStateFlow(false)
    val lastPrintResult = MutableStateFlow<PosPrintResult?>(null)
    val lastSavedUri = MutableStateFlow<Uri?>(null)
    val lastSavedType = MutableStateFlow<String?>(null)
    val printerDiagnostics = MutableStateFlow<PrinterDiagnostics?>(posPrinterHelper.getDiagnostics())
    val pairedBluetoothPrinters = MutableStateFlow<List<BluetoothDevice>>(posPrinterHelper.getPairedBluetoothPrinters())
    val preferredPrinterMode = MutableStateFlow(posPrinterHelper.getPreferredMode())
    val selectedBluetoothAddress = MutableStateFlow(posPrinterHelper.getSelectedBluetoothAddress())

    // PIN Lock State
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    // First Run Setup Wizard State
    private val _showSetupWizard = MutableStateFlow(false)
    val showSetupWizard: StateFlow<Boolean> = _showSetupWizard.asStateFlow()

    // Active Card Tap Feedback for UI Dialog/Banner
    private val _latestTapResult = MutableStateFlow<TapResult?>(null)
    val latestTapResult: StateFlow<TapResult?> = _latestTapResult.asStateFlow()

    // Daily Manifest & Date Navigation
    val todayDateString: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val selectedDate = MutableStateFlow(todayDateString)
    val availableRecordedDates = MutableStateFlow<List<String>>(listOf(todayDateString))
    val autoSavedDailyLogFile = MutableStateFlow<File?>(null)
    val autoSavedStudentReportFile = MutableStateFlow<File?>(null)

    // Separately Stored Daily Logs Architecture
    val storedDailyLogs = MutableStateFlow<List<DailyLogStorageHelper.StoredDailyLogInfo>>(emptyList())
    val viewingStoredLogContent = MutableStateFlow<String?>(null)
    val viewingStoredLogTitle = MutableStateFlow<String>("")
    val isSyncingAllDailyLogs = MutableStateFlow(false)

    // Daily Logs View Mode: "BY_DATE" or "BY_STUDENT"
    val dailyLogViewMode = MutableStateFlow("BY_DATE")
    val selectedStudentRfid = MutableStateFlow<String?>(null)
    val selectedStudentHistory = MutableStateFlow<StudentAttendanceHistory?>(null)
    val studentSearchQuery = MutableStateFlow("")
    val studentRecordFilter = MutableStateFlow("ALL") // "ALL", "ABSENT_ONLY", "LATE_ONLY", "PRESENT_ONLY"
    val printDensityPercent = MutableStateFlow(posPrinterHelper.getPrintDensity())

    // Daily Manifest State
    private val _dailyManifest = MutableStateFlow(DailyManifestState())
    val dailyManifest: StateFlow<DailyManifestState> = _dailyManifest.asStateFlow()

    // Lists from DB
    val studentsList: StateFlow<List<StudentEntity>> = MutableStateFlow(emptyList())
    val recentLogs: StateFlow<List<AttendanceEntity>> = MutableStateFlow(emptyList())
    val specialDays: StateFlow<List<SpecialDayEntity>> = MutableStateFlow(emptyList())
    val classSchedules: StateFlow<List<ClassScheduleEntity>> = MutableStateFlow(emptyList())
    val classDaySchedules: StateFlow<List<ClassDayScheduleEntity>> = MutableStateFlow(emptyList())
    val isNfcServiceRunning: StateFlow<Boolean> = MutableStateFlow(false)

    // SMS Notifications State
    val pendingSmsCount = MutableStateFlow(0)
    val pendingSmsList = MutableStateFlow<List<SmsNotificationEntity>>(emptyList())
    val allSmsNotifications = MutableStateFlow<List<SmsNotificationEntity>>(emptyList())
    val isRetryingSms = MutableStateFlow(false)
    val smsStatusMessage = MutableStateFlow("")

    // Registration Form State
    val regName = MutableStateFlow("")
    val regClass = MutableStateFlow("")
    val regRfid = MutableStateFlow("")
    val regParentEmail = MutableStateFlow("")
    val regParentPhone = MutableStateFlow("")
    val regErrorMsg = MutableStateFlow("")

    // Student Editing State
    val studentToEdit = MutableStateFlow<StudentEntity?>(null)
    val editName = MutableStateFlow("")
    val editClass = MutableStateFlow("")
    val editParentEmail = MutableStateFlow("")
    val editParentPhone = MutableStateFlow("")
    val editErrorMsg = MutableStateFlow("")

    // Syncing State
    val isSyncing = MutableStateFlow(false)

    // Connection Diagnostic State
    val isTestingConnection = MutableStateFlow(false)
    val testConnectionResult = MutableStateFlow<GoogleSheetsApi.DiagnosticResult?>(null)

    init {
        // Monitor network connectivity and auto-sync when online
        viewModelScope.launch {
            networkObserver.isOnline.collectLatest { online ->
                val wasOffline = !_isOnline.value && online
                _isOnline.value = online
                if (online) {
                    autoSyncEverything(silent = !wasOffline)
                }
            }
        }

        // Monitor pending SMS counts and list
        viewModelScope.launch {
            repository.pendingSmsCountFlow.collectLatest { count ->
                pendingSmsCount.value = count
                val app = getApplication<Application>()
                if (count > 0) {
                    SmsRetryReceiver.scheduleRetry(app)
                } else {
                    SmsRetryReceiver.cancelRetry(app)
                }
            }
        }

        viewModelScope.launch {
            repository.pendingSmsFlow.collectLatest { list ->
                pendingSmsList.value = list
            }
        }

        viewModelScope.launch {
            repository.allSmsNotificationsFlow.collectLatest { list ->
                allSmsNotifications.value = list
            }
        }

        // Automatic 10-minute retry loop while app is active
        viewModelScope.launch {
            while (isActive) {
                delay(10 * 60 * 1000L) // 10 minutes
                val pending = repository.pendingSmsCountFlow.firstOrNull() ?: 0
                if (pending > 0) {
                    android.util.Log.i("MainViewModel", "Automatic 10-min SMS retry loop triggered ($pending pending)")
                    repository.retryUnsentSms()
                }
            }
        }

        // Automatic 5-minute two-way sync loop while app is active and online
        viewModelScope.launch {
            while (isActive) {
                delay(5 * 60 * 1000L) // 5 minutes
                if (_isOnline.value && _settings.value.webAppUrl.isNotBlank()) {
                    android.util.Log.i("MainViewModel", "Periodic 5-min two-way sync triggered")
                    repository.syncAllUnsynced()
                }
            }
        }

        // Automatic 60-second class-session-end absent notification monitor:
        // Automatically records absent students and dispatches SMS as each class session ends
        viewModelScope.launch {
            while (isActive) {
                delay(60 * 1000L) // 1 minute
                try {
                    val result = repository.checkAndDispatchClassEndAbsentNotifications()
                    if (result.totalAbsentRecorded > 0) {
                        android.util.Log.i(
                            "MainViewModel",
                            "Auto class-end absent check: Recorded ${result.totalAbsentRecorded} absent student(s) across classes ${result.processedClasses}, sent ${result.smsSentCount} SMS via POS SIM."
                        )
                        refreshDailyManifest()
                    }
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Auto class-end absent check error: ${e.message}")
                }
            }
        }

        // Monitor unsynced student counts
        viewModelScope.launch {
            repository.getUnsyncedStudentCountFlow().collectLatest { count ->
                unsyncedStudentsCount.value = count
            }
        }

        // Monitor unsynced attendance counts
        viewModelScope.launch {
            repository.getUnsyncedAttendanceCountFlow().collectLatest { count ->
                unsyncedRecordsCount.value = count
            }
        }

        viewModelScope.launch {
            repository.settingsFlow.collectLatest { s ->
                val current = s ?: SettingsEntity()
                _settings.value = current
                selectedExportMethod.value = current.defaultExportMethod
                if (!current.isSetupCompleted) {
                    _showSetupWizard.value = true
                }
                if (current.appPin.isNotBlank()) {
                    _isLocked.value = true
                }
                if (current.backgroundServiceEnabled && !AttendanceForegroundService.isRunning) {
                    AttendanceForegroundService.startService(getApplication())
                }
            }
        }

        viewModelScope.launch {
            repository.allStudents.collectLatest { list ->
                (studentsList as MutableStateFlow).value = list
                refreshDailyManifest()
            }
        }

        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        viewModelScope.launch {
            repository.getTodayLogsFlow(todayDate).collectLatest { logs ->
                refreshDailyManifest()
            }
        }

        viewModelScope.launch {
            repository.getAllRecentLogsFlow().collectLatest { logs ->
                (recentLogs as MutableStateFlow).value = logs
            }
        }

        viewModelScope.launch {
            repository.specialDaysFlow.collectLatest { days ->
                (specialDays as MutableStateFlow).value = days
                refreshDailyManifest()
            }
        }

        viewModelScope.launch {
            repository.classSchedulesFlow.collectLatest { scheds ->
                (classSchedules as MutableStateFlow).value = scheds
            }
        }

        viewModelScope.launch {
            repository.classDaySchedulesFlow.collectLatest { dayScheds ->
                (classDaySchedules as MutableStateFlow).value = dayScheds
                refreshDailyManifest()
            }
        }

        viewModelScope.launch {
            repository.allRecordedDatesFlow.collectLatest { dbDates ->
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val combined = (listOf(today) + dbDates).distinct().sortedDescending()
                availableRecordedDates.value = combined
                // Automatically ensure each recorded date has its own separate stored daily log file on device
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                for (date in combined) {
                    val manifest = repository.getDailyManifestForDate(date)
                    DailyLogStorageHelper.autoSaveDailyManifest(getApplication(), manifest, schoolName)
                }
                refreshStoredDailyLogs()
            }
        }
    }

    fun unlockApp(enteredPin: String): Boolean {
        if (enteredPin == _settings.value.appPin) {
            _isLocked.value = false
            return true
        }
        return false
    }

    fun lockApp() {
        if (_settings.value.appPin.isNotBlank()) {
            _isLocked.value = true
        }
    }

    fun completeSetupWizard(webAppUrl: String, pin: String) {
        viewModelScope.launch {
            val updated = _settings.value.copy(
                webAppUrl = webAppUrl.trim(),
                appPin = pin.trim(),
                isSetupCompleted = true
            )
            repository.updateSettings(updated)
            _showSetupWizard.value = false
            _isLocked.value = false
            showToast("Setup Completed Successfully!")
        }
    }

    fun updateSettings(
        webAppUrl: String,
        appPin: String,
        tapCooldown: Int,
        bgService: Boolean,
        smtpHost: String,
        smtpEmail: String,
        smtpPass: String,
        defaultStart: String,
        defaultEnd: String,
        defaultExportMethod: String = _settings.value.defaultExportMethod,
        autoPrintOnManifest: Boolean = _settings.value.autoPrintOnManifest,
        schoolName: String = _settings.value.schoolName,
        posPaperWidthMm: Int = 48,
        smtpPort: Int = _settings.value.smtpPort
    ) {
        viewModelScope.launch {
            val current = _settings.value
            val updated = current.copy(
                webAppUrl = webAppUrl.trim(),
                appPin = appPin.trim(),
                tapCooldownMinutes = tapCooldown,
                backgroundServiceEnabled = bgService,
                smtpHost = smtpHost.trim(),
                smtpPort = smtpPort,
                smtpEmail = smtpEmail.trim(),
                smtpPassword = smtpPass.trim(),
                defaultStartTime = defaultStart.trim(),
                defaultEndTime = defaultEnd.trim(),
                defaultExportMethod = defaultExportMethod,
                autoPrintOnManifest = autoPrintOnManifest,
                schoolName = schoolName.trim(),
                posPaperWidthMm = posPaperWidthMm
            )
            repository.updateSettings(updated)
            selectedExportMethod.value = defaultExportMethod

            val context = getApplication<Application>()
            if (bgService) {
                AttendanceForegroundService.startService(context)
            } else {
                AttendanceForegroundService.stopService(context)
            }

            showToast("Settings Saved!")
        }
        viewModelScope.launch {
            _settings.collectLatest { s ->
                (isNfcServiceRunning as MutableStateFlow).value = AttendanceForegroundService.isRunning || s.backgroundServiceEnabled
            }
        }
    }

    fun isNfcHardwareAvailable(): Boolean {
        val adapter = android.nfc.NfcAdapter.getDefaultAdapter(getApplication())
        return adapter != null
    }

    fun isNfcHardwareEnabled(): Boolean {
        val adapter = android.nfc.NfcAdapter.getDefaultAdapter(getApplication())
        return adapter?.isEnabled == true
    }

    fun toggleBackgroundService(enabled: Boolean) {
        viewModelScope.launch {
            val current = _settings.value
            val updated = current.copy(backgroundServiceEnabled = enabled)
            repository.updateSettings(updated)
            _settings.value = updated
            (isNfcServiceRunning as MutableStateFlow).value = enabled
            val context = getApplication<Application>()
            if (enabled) {
                AttendanceForegroundService.startService(context)
                showToast("NFC Card Reading Service Active & Listening")
            } else {
                AttendanceForegroundService.stopService(context)
                showToast("NFC Card Reading Service Stopped")
            }
        }
    }

    fun restartNfcService() {
        val context = getApplication<Application>()
        AttendanceForegroundService.stopService(context)
        AttendanceForegroundService.startService(context)
        (isNfcServiceRunning as MutableStateFlow).value = true
        showToast("NFC Card Reading Service Restarted & Active")
    }

    fun onServiceCardProcessed(rfid: String, message: String, resultType: String) {
        val cleanRfid = rfid.trim().uppercase()
        if (cleanRfid.isNotBlank()) {
            regRfid.value = cleanRfid
        }
        refreshDailyManifest()
        showToast(message)
    }

    fun handleRfidTap(rfid: String) {
        if (rfid.isBlank()) return
        val cleanRfid = rfid.trim().uppercase()
        // Automatically populate registration RFID field when any card is tapped on the reader
        regRfid.value = cleanRfid
        viewModelScope.launch {
            try {
                val result = repository.processCardTap(cleanRfid)
                _latestTapResult.value = result
                refreshDailyManifest()

                when (result) {
                    is TapResult.Success -> {
                        // High frequency tone (1800 Hz) for 400ms when card is recognized and accepted
                        SoundFeedbackHelper.playHighFrequencyTone(getApplication(), 400)
                        showToast("Card Tapped (${cleanRfid}): ${result.message}")
                    }
                    is TapResult.CardCooldown -> {
                        // Error tone (350 Hz buzz) for 400ms when card is unaccepted due to cooldown delay
                        SoundFeedbackHelper.playErrorTone(getApplication(), 400)
                        showToast("Card Tapped (${cleanRfid}). Wait ${result.minutesLeft}m for ${result.studentName}.")
                    }
                    is TapResult.UnknownCard -> {
                        // Error tone (350 Hz buzz) for 400ms when card is unknown / unaccepted
                        SoundFeedbackHelper.playErrorTone(getApplication(), 400)
                        showToast("New Card Scanned (${cleanRfid}). Auto-filled into form!")
                    }
                    is TapResult.Error -> {
                        // Error tone for other unsuccessful events for 400ms
                        SoundFeedbackHelper.playErrorTone(getApplication(), 400)
                        showToast(result.message)
                    }
                }
            } catch (e: Exception) {
                SoundFeedbackHelper.playErrorTone(getApplication(), 400)
                showToast("Card Tap Error: ${e.message ?: "Unknown error"}")
            }
        }
    }

    fun testHighFrequencyTone() {
        SoundFeedbackHelper.playHighFrequencyTone(getApplication(), 400)
        showToast("Playing High Frequency Tone (1800 Hz, 400ms)")
    }

    fun testErrorTone() {
        SoundFeedbackHelper.playErrorTone(getApplication(), 400)
        showToast("Playing Error Tone (350 Hz, 400ms)")
    }

    fun clearLatestTapResult() {
        _latestTapResult.value = null
    }

    fun registerStudent() {
        val name = regName.value.trim()
        val studentClass = regClass.value.trim()
        val rfid = regRfid.value.trim().uppercase()
        val parentEmail = regParentEmail.value.trim()
        val parentPhone = regParentPhone.value.trim()

        if (name.isBlank() || studentClass.isBlank() || rfid.isBlank() || parentEmail.isBlank() || parentPhone.isBlank()) {
            regErrorMsg.value = "All fields (Name, Class, RFID, Parent Email, Parent Phone) are required!"
            return
        }

        regErrorMsg.value = ""
        // Clear input form immediately so the administrator can scan/enter the next card without delay
        regName.value = ""
        regClass.value = ""
        regRfid.value = ""
        regParentEmail.value = ""
        regParentPhone.value = ""

        viewModelScope.launch {
            val student = StudentEntity(
                rfid = rfid,
                name = name,
                studentClass = studentClass,
                parentEmail = parentEmail,
                parentPhone = parentPhone,
                isSyncedToSheets = false
            )
            val success = repository.registerStudent(student)
            if (success) {
                showToast("Student $name registered & synced to Google Sheets!")
            } else {
                showToast("Student $name registered locally! Card is active and queued to sync once online.")
            }
        }
    }

    fun startEditingStudent(student: StudentEntity) {
        studentToEdit.value = student
        editName.value = student.name
        editClass.value = student.studentClass
        editParentEmail.value = student.parentEmail
        editParentPhone.value = student.parentPhone
        editErrorMsg.value = ""
    }

    fun cancelEditingStudent() {
        studentToEdit.value = null
        editErrorMsg.value = ""
    }

    fun saveStudentEdit() {
        val current = studentToEdit.value ?: return
        val name = editName.value.trim()
        val studentClass = editClass.value.trim()
        val parentEmail = editParentEmail.value.trim()
        val parentPhone = editParentPhone.value.trim()

        if (name.isBlank() || studentClass.isBlank() || parentEmail.isBlank() || parentPhone.isBlank()) {
            editErrorMsg.value = "Name, Class, Parent Email and Parent Phone are required!"
            return
        }

        viewModelScope.launch {
            val updated = current.copy(
                name = name,
                studentClass = studentClass,
                parentEmail = parentEmail,
                parentPhone = parentPhone
            )
            repository.updateStudent(updated)
            studentToEdit.value = null
            showToast("Student details updated for $name!")
        }
    }

    fun retryUnsentSms() {
        viewModelScope.launch {
            isRetryingSms.value = true
            try {
                showToast("Retrying unsent SMS via POS internal SIM...")
                val result = repository.retryUnsentSms()
                if (result.sentCount > 0) {
                    showToast("Delivered ${result.sentCount} queued SMS message(s)!")
                } else if (result.remainingPending > 0) {
                    showToast("SMS delivery failed (${result.failedCount}). Check POS SIM bundle balance. Retrying every 10m.")
                } else {
                    showToast("All SMS notifications are up to date.")
                }
            } catch (e: Exception) {
                showToast("SMS Retry error: ${e.message}")
            } finally {
                isRetryingSms.value = false
            }
        }
    }

    fun deletePendingSms(id: Long) {
        viewModelScope.launch {
            repository.deleteSmsNotification(id)
            showToast("Unsent SMS discarded and removed from queue.")
        }
    }

    fun ignoreAllPendingSms() {
        viewModelScope.launch {
            val count = pendingSmsCount.value
            repository.clearPendingSmsNotifications()
            showToast("Ignored and deleted $count unsent SMS message(s).")
        }
    }

    fun testSendSms(destination: String, customMessage: String? = null) {
        val clean = destination.trim()
        if (clean.isBlank()) {
            showToast("Please enter a phone number to test")
            return
        }
        viewModelScope.launch {
            smsStatusMessage.value = "Sending SMS via POS internal SIM..."
            showToast("Testing POS internal SIM SMS transmission...")
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            val testMsg = if (!customMessage.isNullOrBlank()) {
                customMessage.trim()
            } else {
                "[$schoolName] POS Internal SIM SMS Test - Attendance notification subsystem is active and operating normally."
            }
            val res = repository.posSmsHelper.sendSms(clean, testMsg)
            when (res) {
                is com.example.util.SmsSendResult.Success -> {
                    smsStatusMessage.value = "✓ Test SMS successfully sent to $clean via POS internal SIM"
                    showToast("Test SMS successfully sent via POS internal SIM!")
                }
                is com.example.util.SmsSendResult.Failure -> {
                    smsStatusMessage.value = "✗ Test SMS Failed: ${res.reason}"
                    showToast("Test SMS Failed: ${res.reason}")
                }
            }
        }
    }

    fun deleteStudent(rfid: String) {
        viewModelScope.launch {
            repository.deleteStudent(rfid)
            showToast("Student removed.")
        }
    }

    fun promoteStudent(rfid: String, newClass: String) {
        if (newClass.isBlank()) {
            showToast("Please enter target class name")
            return
        }
        viewModelScope.launch {
            val success = repository.updateStudentClass(rfid, newClass)
            if (success) {
                showToast("Promoted student to $newClass (RFID preserved)")
            } else {
                showToast("Student not found")
            }
        }
    }

    fun promoteStudents(rfids: List<String>, newClass: String) {
        if (rfids.isEmpty()) {
            showToast("No students selected")
            return
        }
        if (newClass.isBlank()) {
            showToast("Please enter target class name")
            return
        }
        viewModelScope.launch {
            val count = repository.promoteStudents(rfids, newClass)
            showToast("Promoted $count student(s) to $newClass! (RFIDs preserved)")
        }
    }

    fun promoteEntireClass(oldClass: String, newClass: String) {
        if (newClass.isBlank() || oldClass.isBlank()) {
            showToast("Please enter target class name")
            return
        }
        val studentsInClass = studentsList.value.filter { it.studentClass.equals(oldClass, ignoreCase = true) }
        val rfids = studentsInClass.map { it.rfid }
        promoteStudents(rfids, newClass)
    }

    fun deleteClass(className: String) {
        viewModelScope.launch {
            repository.deleteClass(className)
            showToast("Deleted all students in class $className")
        }
    }

    fun importPromotedStudents(
        dataText: String,
        targetClass: String,
        onComplete: (Boolean, String) -> Unit
    ) {
        val cleanClass = targetClass.trim()
        if (cleanClass.isBlank()) {
            onComplete(false, "Please specify a target class name!")
            return
        }
        val parsedStudents = com.example.util.StudentImportExportHelper.parseStudentData(dataText)
        if (parsedStudents.isEmpty()) {
            onComplete(false, "No valid student records found in input data.")
            return
        }

        viewModelScope.launch {
            try {
                val importedCount = repository.importPromotedStudents(parsedStudents, cleanClass)
                val msg = "Successfully imported & promoted $importedCount student(s) into $cleanClass! RFID UIDs remained intact."
                showToast(msg)
                onComplete(true, msg)
            } catch (e: Exception) {
                val errorMsg = "Error during import: ${e.message}"
                showToast(errorMsg)
                onComplete(false, errorMsg)
            }
        }
    }

    fun addHoliday(date: String, title: String, type: String) {
        viewModelScope.launch {
            if (date.isBlank() || title.isBlank()) {
                showToast("Please enter date and title")
                return@launch
            }
            repository.addSpecialDay(SpecialDayEntity(date = date, title = title, type = type))
            showToast("Special day added: $title")
        }
    }

    fun addHolidays(dates: List<String>, title: String, type: String) {
        viewModelScope.launch {
            if (dates.isEmpty()) {
                showToast("No dates selected")
                return@launch
            }
            val cleanTitle = if (title.isBlank()) (if (type == "VACATION") "School Vacation" else "School Holiday") else title.trim()
            val entities = dates.map { date ->
                SpecialDayEntity(date = date, title = cleanTitle, type = type)
            }
            repository.addSpecialDays(entities)
            showToast("Marked ${dates.size} day(s) as $cleanTitle")
        }
    }

    fun deleteHoliday(date: String) {
        viewModelScope.launch {
            repository.deleteSpecialDay(date)
            showToast("Special day removed")
        }
    }

    fun deleteHolidays(dates: List<String>) {
        viewModelScope.launch {
            if (dates.isEmpty()) return@launch
            repository.deleteSpecialDays(dates)
            showToast("Removed ${dates.size} holiday date(s)")
        }
    }

    fun setClassSchedule(className: String, startTime: String, endTime: String, grace: Int) {
        viewModelScope.launch {
            if (className.isBlank()) return@launch
            repository.setClassSchedule(
                ClassScheduleEntity(
                    className = className.trim(),
                    startTime = startTime.trim(),
                    endTime = endTime.trim(),
                    gracePeriodMinutes = grace
                )
            )
            showToast("Class schedule saved for $className")
        }
    }

    fun saveClassWeeklySchedule(className: String, schedules: List<ClassDayScheduleEntity>) {
        viewModelScope.launch {
            if (className.isBlank()) return@launch
            repository.saveClassWeeklySchedule(className.trim(), schedules)
            refreshDailyManifest()
            showToast("Weekly timetable and weekend days saved for $className")
        }
    }

    suspend fun getClassWeeklySchedule(className: String): List<ClassDayScheduleEntity> {
        return repository.getClassWeeklySchedule(className.trim())
    }

    fun autoSyncEverything(silent: Boolean = false) {
        viewModelScope.launch {
            val currentSettings = _settings.value
            if (currentSettings.webAppUrl.isBlank()) return@launch

            isSyncing.value = true
            val summary = repository.syncAllUnsynced()
            isSyncing.value = false

            if (summary.studentsSynced > 0 || summary.attendanceSynced > 0) {
                val parts = mutableListOf<String>()
                if (summary.studentsSynced > 0) parts.add("${summary.studentsSynced} student(s)")
                if (summary.attendanceSynced > 0) parts.add("${summary.attendanceSynced} attendance log(s)")
                if (!silent) {
                    showToast("Online auto-sync: ${parts.joinToString(" and ")} synced with Google Sheets!")
                }
            } else if (!silent && summary.totalFailed > 0) {
                showToast("Sync encountered errors. Will retry automatically once online.")
            }
        }
    }

    fun syncStudentsWithSheets() {
        viewModelScope.launch {
            isSyncing.value = true
            val result = repository.syncStudentsFromSheets()
            isSyncing.value = false
            showToast(result.message)
        }
    }

    fun syncDailyAttendanceFlow(dateStr: String = selectedDate.value) {
        viewModelScope.launch {
            isSyncing.value = true
            val result = repository.syncDailyAttendanceFromSheets(dateStr)
            isSyncing.value = false
            showToast(result.message)
        }
    }

    fun testSmtpConnection(
        host: String,
        port: Int,
        user: String,
        pass: String,
        toEmail: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.testSmtp(host, port, user, pass, toEmail)
            when (result) {
                is com.example.util.SmtpResult.Success -> {
                    showToast("SMTP Test Email Sent Successfully!")
                    onResult(true, "SMTP connection verified! Test email sent successfully to $toEmail")
                }
                is com.example.util.SmtpResult.Failure -> {
                    showToast("SMTP Test Failed: ${result.reason}")
                    onResult(false, result.reason)
                }
            }
        }
    }

    fun testConnection(url: String) {
        viewModelScope.launch {
            isTestingConnection.value = true
            testConnectionResult.value = null
            val result = repository.testConnection(url)
            isTestingConnection.value = false
            testConnectionResult.value = result
            if (result.success) {
                showToast("Connected to Google Apps Script successfully!")
            } else {
                showToast("Connection issue: ${result.message.take(60)}...")
            }
        }
    }

    fun clearConnectionTest() {
        testConnectionResult.value = null
    }

    fun syncNow() {
        viewModelScope.launch {
            isSyncing.value = true
            val summary = repository.syncAllUnsynced()
            isSyncing.value = false
            if (summary.studentsSynced > 0 || summary.attendanceSynced > 0) {
                val parts = mutableListOf<String>()
                if (summary.studentsSynced > 0) parts.add("${summary.studentsSynced} student(s)")
                if (summary.attendanceSynced > 0) parts.add("${summary.attendanceSynced} record(s)")
                showToast("Synced ${parts.joinToString(" and ")} with Google Sheets!")
            } else if (summary.totalFailed > 0) {
                showToast("Sync failed. Check connection or Web App URL in Settings.")
            } else {
                showToast("All students and attendance logs are up to date!")
            }
        }
    }

    fun sendAbsentParentNotifications() {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        viewModelScope.launch {
            val isHoliday = repository.isWeekendOrHoliday(dateStr)
            if (isHoliday) {
                showToast("Today is a Weekend/Holiday! Absent notifications skipped.")
                return@launch
            }
            showToast("Dispatching absent notifications via POS SIM & Email...")
            val result = repository.sendAbsentNotifications(dateStr)
            var msg = "Dispatched: ${result.smsSentCount} SMS via POS SIM, ${result.emailCount} Email(s)."
            if (result.smsPendingCount > 0) {
                msg += " ${result.smsPendingCount} SMS queued (check SIM bundle balance - retrying every 10m)."
            }
            showToast(msg)
            refreshDailyManifest()
        }
    }

    /**
     * Checks class schedules and immediately dispatches absent SMS for all classes
     * whose scheduled session end time has passed today.
     */
    fun triggerClassEndAbsentCheck() {
        viewModelScope.launch {
            try {
                showToast("Checking class session schedules...")
                val result = repository.checkAndDispatchClassEndAbsentNotifications()
                if (result.totalAbsentRecorded > 0) {
                    showToast("Class ended: Recorded ${result.totalAbsentRecorded} absent student(s), sent ${result.smsSentCount} SMS via POS SIM.")
                    refreshDailyManifest()
                } else if (result.processedClasses.isNotEmpty()) {
                    showToast("Class sessions ended (${result.processedClasses.joinToString()}): All absent students were already recorded and alerted.")
                } else {
                    showToast("Class sessions have not reached end time yet, or today is a non-study day.")
                }
            } catch (e: Exception) {
                showToast("Class end absent check error: ${e.message}")
            }
        }
    }

    fun selectDate(dateStr: String) {
        selectedDate.value = dateStr
        refreshDailyManifest()
        if (_isOnline.value && _settings.value.webAppUrl.isNotBlank()) {
            viewModelScope.launch {
                repository.syncDailyAttendanceFromSheets(dateStr)
            }
        }
    }

    fun setDailyLogViewMode(mode: String) {
        dailyLogViewMode.value = mode
    }

    fun selectStudent(rfid: String) {
        selectedStudentRfid.value = rfid
        loadStudentAttendanceHistory(rfid)
    }

    fun setStudentSearchQuery(query: String) {
        studentSearchQuery.value = query
    }

    fun setStudentRecordFilter(filter: String) {
        studentRecordFilter.value = filter
    }

    fun setPrintDensity(density: Int) {
        posPrinterHelper.setPrintDensity(density)
        printDensityPercent.value = density
        refreshPrinterDiagnostics()
        showToast("Printer clearness set to $density% (Super Clear)!")
    }

    fun loadStudentAttendanceHistory(rfid: String) {
        viewModelScope.launch {
            val history = repository.getStudentAttendanceHistory(rfid)
            selectedStudentHistory.value = history
            if (history != null) {
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                // Automatically save student report to device storage by default
                val savedFile = DailyLogStorageHelper.autoSaveStudentReport(getApplication(), history, schoolName)
                autoSavedStudentReportFile.value = savedFile
            }
        }
    }

    fun refreshDailyManifest() {
        val targetDate = selectedDate.value.ifBlank {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        }
        viewModelScope.launch {
            val manifest = repository.getDailyManifestForDate(targetDate)
            _dailyManifest.value = manifest
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            // Automatically save daily logs sorted by date to device storage by default
            val savedFile = DailyLogStorageHelper.autoSaveDailyManifest(getApplication(), manifest, schoolName)
            autoSavedDailyLogFile.value = savedFile
            refreshStoredDailyLogs()

            // Also refresh student history if one is currently selected
            selectedStudentRfid.value?.let { rfid ->
                loadStudentAttendanceHistory(rfid)
            }
        }
    }

    fun refreshStoredDailyLogs() {
        val list = DailyLogStorageHelper.listSavedDailyLogInfos(getApplication())
        storedDailyLogs.value = list
    }

    fun syncAndSaveAllDailyLogs(onComplete: (() -> Unit)? = null) {
        viewModelScope.launch {
            isSyncingAllDailyLogs.value = true
            try {
                val dates = repository.getAllRecordedDates()
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                for (date in dates) {
                    val manifest = repository.getDailyManifestForDate(date)
                    DailyLogStorageHelper.autoSaveDailyManifest(getApplication(), manifest, schoolName)
                }
                refreshStoredDailyLogs()
                showToast("All daily logs successfully stored separately on device!")
            } catch (e: Exception) {
                e.printStackTrace()
                showToast("Error saving daily logs: ${e.message}")
            } finally {
                isSyncingAllDailyLogs.value = false
                onComplete?.invoke()
            }
        }
    }

    fun viewStoredDailyLog(dateStr: String) {
        val dir = DailyLogStorageHelper.getDailyLogsDirectory(getApplication())
        val file = File(dir, "Daily_Log_${dateStr}.txt")
        if (file.exists()) {
            viewingStoredLogTitle.value = "Daily Log • $dateStr"
            viewingStoredLogContent.value = DailyLogStorageHelper.readLogFileText(file)
        } else {
            viewModelScope.launch {
                val manifest = repository.getDailyManifestForDate(dateStr)
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val saved = DailyLogStorageHelper.autoSaveDailyManifest(getApplication(), manifest, schoolName)
                refreshStoredDailyLogs()
                viewingStoredLogTitle.value = "Daily Log • $dateStr"
                viewingStoredLogContent.value = DailyLogStorageHelper.readLogFileText(saved)
            }
        }
    }

    fun dismissStoredLogViewer() {
        viewingStoredLogContent.value = null
        viewingStoredLogTitle.value = ""
    }

    fun setExportMethod(method: String) {
        selectedExportMethod.value = method
        viewModelScope.launch {
            val current = _settings.value
            if (current.defaultExportMethod != method) {
                repository.updateSettings(current.copy(defaultExportMethod = method))
            }
        }
    }

    fun printDailyManifestThermal(onComplete: ((Boolean, String) -> Unit)? = null) {
        viewModelScope.launch {
            isPrinting.value = true
            try {
                val manifest = _dailyManifest.value
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val density = posPrinterHelper.getPrintDensity()
                val textReceipt = ManifestReceiptGenerator.format48mmTextReceipt(manifest, schoolName)
                val escPosBytes = ManifestReceiptGenerator.generateEscPosBytes(manifest, schoolName, density)
                val receiptBitmap = ManifestReceiptGenerator.generate48mmReceiptBitmap(manifest, schoolName)

                val result = posPrinterHelper.printReceiptDirect(
                    receiptBitmap = receiptBitmap,
                    escPosBytes = escPosBytes,
                    textFallback = textReceipt
                )
                lastPrintResult.value = result
                refreshPrinterDiagnostics()
                showToast(result.message)
                onComplete?.invoke(result.isSuccess, result.message)
            } catch (e: Exception) {
                val err = "Print Error: ${e.message}"
                lastPrintResult.value = PosPrintResult(false, err, "Error", false)
                showToast(err)
                onComplete?.invoke(false, err)
            } finally {
                isPrinting.value = false
            }
        }
    }

    fun printStudentReportThermal(history: StudentAttendanceHistory, onComplete: ((Boolean, String) -> Unit)? = null) {
        viewModelScope.launch {
            isPrinting.value = true
            try {
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val density = posPrinterHelper.getPrintDensity()
                val textReceipt = ManifestReceiptGenerator.formatStudentTextReport(history, schoolName)
                val escPosBytes = ManifestReceiptGenerator.generateStudentEscPosBytes(history, schoolName, density)
                val receiptBitmap = ManifestReceiptGenerator.generateStudentReceiptBitmap(history, schoolName)

                val result = posPrinterHelper.printReceiptDirect(
                    receiptBitmap = receiptBitmap,
                    escPosBytes = escPosBytes,
                    textFallback = textReceipt
                )
                lastPrintResult.value = result
                refreshPrinterDiagnostics()
                showToast(result.message)
                onComplete?.invoke(result.isSuccess, result.message)
            } catch (e: Exception) {
                val err = "Print Error: ${e.message}"
                lastPrintResult.value = PosPrintResult(false, err, "Error", false)
                showToast(err)
                onComplete?.invoke(false, err)
            } finally {
                isPrinting.value = false
            }
        }
    }

    fun shareDailyManifestFile(activity: Activity) {
        val file = autoSavedDailyLogFile.value ?: run {
            val manifest = _dailyManifest.value
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            DailyLogStorageHelper.autoSaveDailyManifest(getApplication(), manifest, schoolName)
        }
        if (file != null && file.exists()) {
            DailyLogStorageHelper.shareFile(activity, file, "Daily Attendance Manifest - ${_dailyManifest.value.dateStr}")
        } else {
            showToast("Log file not found on device storage")
        }
    }

    fun shareStudentReportFile(activity: Activity) {
        val history = selectedStudentHistory.value ?: run {
            showToast("Please select a student first")
            return
        }
        val file = autoSavedStudentReportFile.value ?: run {
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            DailyLogStorageHelper.autoSaveStudentReport(getApplication(), history, schoolName)
        }
        if (file != null && file.exists()) {
            DailyLogStorageHelper.shareFile(activity, file, "Attendance Report - ${history.student.name}")
        } else {
            showToast("Student report file not found on device storage")
        }
    }

    fun openDailyLogFile(activity: Activity) {
        val file = autoSavedDailyLogFile.value ?: run {
            val manifest = _dailyManifest.value
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            DailyLogStorageHelper.autoSaveDailyManifest(getApplication(), manifest, schoolName)
        }
        if (file != null && file.exists()) {
            DailyLogStorageHelper.viewFileInExternalApp(activity, file)
        } else {
            showToast("File not available on device storage")
        }
    }

    fun openStudentReportFile(activity: Activity) {
        val history = selectedStudentHistory.value ?: return
        val file = autoSavedStudentReportFile.value ?: run {
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            DailyLogStorageHelper.autoSaveStudentReport(getApplication(), history, schoolName)
        }
        if (file != null && file.exists()) {
            DailyLogStorageHelper.viewFileInExternalApp(activity, file)
        } else {
            showToast("Report file not available on device storage")
        }
    }

    fun saveStudentReportToUri(uri: Uri, history: StudentAttendanceHistory) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val text = ManifestReceiptGenerator.formatStudentTextReport(history, schoolName)
                val context = getApplication<Application>()
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(text.toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                withContext(Dispatchers.Main) {
                    showToast("Exported student attendance report for ${history.student.name} successfully!")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Export failed: ${e.message}")
                }
            }
        }
    }

    fun saveManifestTextToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val manifest = _dailyManifest.value
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val text = ManifestReceiptGenerator.format48mmTextReceipt(manifest, schoolName)

                val context = getApplication<Application>()
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(text.toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                lastSavedUri.value = uri
                lastSavedType.value = "TEXT"
                withContext(Dispatchers.Main) {
                    showToast("Daily manifest text file saved successfully!")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Failed to save text file: ${e.message}")
                }
            }
        }
    }

    fun saveManifestImageToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val manifest = _dailyManifest.value
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val bitmap = ManifestReceiptGenerator.generate48mmReceiptBitmap(manifest, schoolName)

                val context = getApplication<Application>()
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)
                    os.flush()
                }
                lastSavedUri.value = uri
                lastSavedType.value = "IMAGE"
                withContext(Dispatchers.Main) {
                    showToast("Daily manifest 48mm receipt image saved!")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Failed to save image: ${e.message}")
                }
            }
        }
    }

    fun shareManifest(asImage: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val manifest = _dailyManifest.value
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val cacheDir = File(context.cacheDir, "manifest_exports")
                if (!cacheDir.exists()) cacheDir.mkdirs()

                val intent: Intent
                if (asImage) {
                    val bitmap = ManifestReceiptGenerator.generate48mmReceiptBitmap(manifest, schoolName)
                    val file = File(cacheDir, "Daily_Manifest_48mm_${manifest.dateStr}.png")
                    FileOutputStream(file).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        fos.flush()
                    }
                    val fileUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, fileUri)
                        putExtra(Intent.EXTRA_SUBJECT, "$schoolName Daily Attendance Manifest - ${manifest.dateStr}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    val text = ManifestReceiptGenerator.format48mmTextReceipt(manifest, schoolName)
                    val file = File(cacheDir, "Daily_Manifest_${manifest.dateStr}.txt")
                    file.writeText(text, Charsets.UTF_8)
                    val fileUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_STREAM, fileUri)
                        putExtra(Intent.EXTRA_TEXT, text)
                        putExtra(Intent.EXTRA_SUBJECT, "$schoolName Daily Attendance Manifest - ${manifest.dateStr}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }

                val chooser = Intent.createChooser(intent, "Share Daily Manifest").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showToast("Error sharing manifest: ${e.message}")
                }
            }
        }
    }

    fun refreshPrinterDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            posPrinterHelper.bindInternalPrinterServices()
            printerDiagnostics.value = posPrinterHelper.getDiagnostics()
            pairedBluetoothPrinters.value = posPrinterHelper.getPairedBluetoothPrinters()
            preferredPrinterMode.value = posPrinterHelper.getPreferredMode()
            selectedBluetoothAddress.value = posPrinterHelper.getSelectedBluetoothAddress()
        }
    }

    fun setPreferredPrinterMode(mode: String) {
        posPrinterHelper.setPreferredMode(mode)
        preferredPrinterMode.value = mode
        refreshPrinterDiagnostics()
    }

    fun setSelectedBluetoothAddress(address: String?) {
        posPrinterHelper.setSelectedBluetoothAddress(address)
        selectedBluetoothAddress.value = address
        refreshPrinterDiagnostics()
    }

    fun printReceiptViaSystem(activity: Activity) {
        viewModelScope.launch {
            val manifest = _dailyManifest.value
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            val bitmap = ManifestReceiptGenerator.generate48mmReceiptBitmap(manifest, schoolName)
            posPrinterHelper.printReceiptViaSystem(activity, bitmap, "Daily_Manifest_${manifest.dateStr}")
        }
    }

    fun printStudentReportViaSystem(activity: Activity, history: StudentAttendanceHistory) {
        viewModelScope.launch {
            val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
            val bitmap = ManifestReceiptGenerator.generateStudentReceiptBitmap(history, schoolName)
            posPrinterHelper.printReceiptViaSystem(activity, bitmap, "Student_Report_${history.student.name.replace(" ", "_")}")
        }
    }

    fun testPosPrinter() {
        viewModelScope.launch {
            isPrinting.value = true
            try {
                val schoolName = _settings.value.schoolName.ifBlank { "Ketha Academy" }
                val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                val testText = """
                    ================================
                    ${schoolName.uppercase(Locale.ROOT)}
                    58mm POS THERMAL PRINTER TEST
                    ================================
                    Target: KOLON POS KL-R9 (Android 12)
                    Paper: 58mm (384 Dots / 32 Chars)
                    Status: Online & Ready
                    Mode: ${posPrinterHelper.getPreferredMode()}
                    Time: $now
                    ================================
                    
                    
                """.trimIndent()

                val dummyManifest = _dailyManifest.value.copy(
                    totalStudents = 1,
                    attendedCount = 1,
                    lateCount = 0,
                    absentCount = 0
                )
                val bitmap = ManifestReceiptGenerator.generate48mmReceiptBitmap(dummyManifest, "$schoolName (TEST)")
                val escPos = ManifestReceiptGenerator.generateEscPosBytes(dummyManifest, "$schoolName (TEST)")

                val res = posPrinterHelper.printReceiptDirect(bitmap, escPos, testText)
                lastPrintResult.value = res
                refreshPrinterDiagnostics()
                showToast(res.message)
            } finally {
                isPrinting.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        posPrinterHelper.unbind()
    }

    private fun showToast(msg: String) {
        Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
    }
}
