package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.repository.AttendanceRepository
import com.example.repository.TapResult
import com.example.util.SoundFeedbackHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AttendanceForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var repository: AttendanceRepository
    private var isReceiverRegistered = false

    private val rfidBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            if (intent.action == ACTION_CARD_PROCESSED) return
            val rfid = extractRfidFromIntent(intent)
            if (!rfid.isNullOrBlank()) {
                Log.i("AttendanceFgService", "NFC Controller Service sensed card: $rfid")
                processCardTapInBackground(rfid)
            } else if (intent.action == NfcAdapter.ACTION_TAG_DISCOVERED ||
                intent.action == NfcAdapter.ACTION_TECH_DISCOVERED ||
                intent.action == NfcAdapter.ACTION_NDEF_DISCOVERED
            ) {
                Log.w("AttendanceFgService", "NFC Controller Service sensed unreadable tag")
                SoundFeedbackHelper.playErrorTone(this@AttendanceForegroundService, 400)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        repository = AttendanceRepository(this)
        createNotificationChannel()
        val notification = buildNotification("Listening for RFID student card taps...")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w("AttendanceFgService", "startForeground typed failed, falling back: ${e.message}")
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (err: Exception) {
                Log.e("AttendanceFgService", "startForeground fatal error: ${err.message}", err)
            }
        }
        registerRfidReceiver()
        startClassEndAbsentMonitor()
        Log.i("AttendanceFgService", "AttendanceForegroundService started and listening for RFID taps")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val directRfid = intent?.getStringExtra(EXTRA_DIRECT_RFID)
        if (!directRfid.isNullOrBlank()) {
            processCardTapInBackground(directRfid)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        unregisterRfidReceiver()
        serviceScope.cancel()
        Log.i("AttendanceFgService", "AttendanceForegroundService destroyed")
    }

    private fun registerRfidReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction("com.rfid.read")
            addAction("android.intent.action.RFID_READ")
            addAction("com.pos.action.RFID_READ")
            addAction("com.example.action.RFID_TAP")
            addAction("com.android.server.scannerservice.broadcast")
            addAction("com.zkc.scancode")
            addAction("action.rfid.data")
            addAction("urovo.rcv.message")
            addAction("com.sunmi.scanner.ACTION_DATA_CODE_RECEIVED")
            addAction("com.symbol.datawedge.api.RESULT_ACTION")
            addAction("com.zebra.datacapture1.ACTION")
            addAction("android.intent.ACTION_DECODE_DATA")
            addAction("nlscan.action.SCANNER_RESULT")
            addAction("com.honeywell.decode.intent.action.EDIT_DATA")
            addAction("com.idatachina.SCAN_DATA")
            addAction("android.nfc.action.TAG_DISCOVERED")
            addAction("android.nfc.action.TECH_DISCOVERED")
            addAction("android.nfc.action.NDEF_DISCOVERED")
            addAction("com.android.scanner.service_result")
            addAction("scan.rcv.message")
            addAction("com.device.scan")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(rfidBroadcastReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(rfidBroadcastReceiver, filter)
            }
            isReceiverRegistered = true
        } catch (e: Exception) {
            Log.w("AttendanceFgService", "Failed to register RFID broadcast receiver: ${e.message}")
        }
    }

    private fun unregisterRfidReceiver() {
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(rfidBroadcastReceiver)
            } catch (_: Exception) {}
            isReceiverRegistered = false
        }
    }

    private fun extractRfidFromIntent(intent: Intent): String? {
        val stringExtra = intent.getStringExtra("rfid")
            ?: intent.getStringExtra("card_id")
            ?: intent.getStringExtra("data")
            ?: intent.getStringExtra("scannerdata")
            ?: intent.getStringExtra("code")
            ?: intent.getStringExtra("barcode")
            ?: intent.getStringExtra("value")
            ?: intent.getStringExtra("text")
            ?: intent.getStringExtra("tag_id")
            ?: intent.getStringExtra("extra_rfid")
            ?: intent.getStringExtra("scan_result")
            ?: intent.getStringExtra("se955_data")
            ?: intent.getStringExtra(EXTRA_DIRECT_RFID)
        if (!stringExtra.isNullOrBlank()) return stringExtra.trim().uppercase()

        val byteExtra = intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)
            ?: intent.getByteArrayExtra("tag")
            ?: intent.getByteArrayExtra("id")
            ?: intent.getByteArrayExtra("tag_id")
            ?: intent.getByteArrayExtra("data")
        if (byteExtra != null && byteExtra.isNotEmpty()) {
            return byteExtra.joinToString(":") { "%02X".format(it) }
        }

        try {
            val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            val tagId = tag?.id
            if (tagId != null && tagId.isNotEmpty()) {
                return tagId.joinToString(":") { "%02X".format(it) }
            }
        } catch (_: Exception) {}

        return null
    }

    private fun processCardTapInBackground(rfid: String) {
        serviceScope.launch {
            try {
                Log.i("AttendanceFgService", "NFC Controller Service processing card: $rfid")
                val res = repository.processCardTap(rfid)
                val statusText = when (res) {
                    is TapResult.Success -> {
                        // High frequency tone (1800 Hz) for 400ms when card is recognized and attendance recorded
                        SoundFeedbackHelper.playHighFrequencyTone(this@AttendanceForegroundService, 400)
                        "${res.student.name}: ${res.message}"
                    }
                    is TapResult.CardCooldown -> {
                        // Error tone (deeper frequency 320 Hz) for 400ms when unaccepted due to time delayed
                        SoundFeedbackHelper.playErrorTone(this@AttendanceForegroundService, 400)
                        "Wait ${res.minutesLeft}m for ${res.studentName}"
                    }
                    is TapResult.UnknownCard -> {
                        // Error tone (deeper frequency) for 400ms when card is unknown
                        SoundFeedbackHelper.playErrorTone(this@AttendanceForegroundService, 400)
                        "Unknown Card: $rfid"
                    }
                    is TapResult.Error -> {
                        // Error tone (deeper frequency) for 400ms on other unsuccessful events
                        SoundFeedbackHelper.playErrorTone(this@AttendanceForegroundService, 400)
                        res.message
                    }
                }
                updateNotification("Card Tapped: $statusText")

                // Broadcast result to update UI if active
                val notifyIntent = Intent(ACTION_CARD_PROCESSED).apply {
                    putExtra("rfid", rfid)
                    putExtra("message", statusText)
                    putExtra("result_type", when (res) {
                        is TapResult.Success -> "SUCCESS"
                        is TapResult.CardCooldown -> "COOLDOWN"
                        is TapResult.UnknownCard -> "UNKNOWN"
                        is TapResult.Error -> "ERROR"
                    })
                    setPackage(packageName)
                }
                sendBroadcast(notifyIntent)
            } catch (e: Exception) {
                Log.e("AttendanceFgService", "Error processing background card tap: ${e.message}", e)
                SoundFeedbackHelper.playErrorTone(this@AttendanceForegroundService, 400)
            }
        }
    }

    /**
     * Periodic ticker running in background:
     * Checks class schedules on study days and identifies absent students,
     * immediately sending parent SMS alerts as each class session ends.
     */
    private fun startClassEndAbsentMonitor() {
        serviceScope.launch {
            while (isActive) {
                try {
                    val result = repository.checkAndDispatchClassEndAbsentNotifications()
                    if (result.totalAbsentRecorded > 0) {
                        Log.i(
                            "AttendanceFgService",
                            "Class session ended: Recorded ${result.totalAbsentRecorded} absent student(s) across classes ${result.processedClasses}, sent ${result.smsSentCount} SMS, ${result.smsPendingCount} pending."
                        )
                        updateNotification("Recorded ${result.totalAbsentRecorded} absent student(s). SMS alerts dispatched.")
                    }
                } catch (e: Exception) {
                    Log.e("AttendanceFgService", "Error in class end absent monitor: ${e.message}", e)
                }
                delay(60 * 1000L) // Check every 60 seconds
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "NFC Attendance Controller Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Runs in background to process student card taps and sync with Google Sheets"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, AttendanceForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NFC Attendance Controller Active")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .addAction(R.drawable.ic_launcher_foreground, "Stop Service", stopPendingIntent)
            .build()
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    companion object {
        const val CHANNEL_ID = "nfc_attendance_foreground_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.example.service.STOP"
        const val ACTION_CARD_PROCESSED = "com.example.action.CARD_PROCESSED"
        const val EXTRA_DIRECT_RFID = "extra_direct_rfid"

        @Volatile
        var isRunning: Boolean = false

        fun startService(context: Context) {
            val intent = Intent(context, AttendanceForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, AttendanceForegroundService::class.java)
            context.stopService(intent)
            isRunning = false
        }
    }
}
