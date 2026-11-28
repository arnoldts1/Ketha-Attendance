package com.example

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.service.AttendanceForegroundService
import com.example.ui.MainViewModel
import com.example.util.SoundFeedbackHelper
import com.example.ui.navigation.Screen
import com.example.ui.screens.AttendanceTapScreen
import com.example.ui.screens.DailyLogsManifestScreen
import com.example.ui.screens.HolidaysScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.RegisterStudentScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null

    private val keyBuffer = StringBuilder()
    private var lastKeyTime = 0L
    private var isRfidReceiverRegistered = false

    private fun extractRfidFromIntent(intent: Intent?): String? {
        if (intent == null) return null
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
            ?: intent.getStringExtra(AttendanceForegroundService.EXTRA_DIRECT_RFID)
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

    private val rfidBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            if (intent.action == AttendanceForegroundService.ACTION_CARD_PROCESSED) {
                val rfid = intent.getStringExtra("rfid") ?: ""
                val msg = intent.getStringExtra("message") ?: ""
                val resType = intent.getStringExtra("result_type") ?: ""
                Log.i("MainActivity", "Service processed card: $rfid -> $msg ($resType)")
                viewModel.onServiceCardProcessed(rfid, msg, resType)
                return
            }
            val rfid = extractRfidFromIntent(intent)
            if (!rfid.isNullOrBlank()) {
                Log.i("MainActivity", "POS broadcast RFID received: $rfid")
                triggerHapticFeedback()
                viewModel.handleRfidTap(rfid)
            } else if (intent.action == NfcAdapter.ACTION_TAG_DISCOVERED ||
                intent.action == NfcAdapter.ACTION_TECH_DISCOVERED ||
                intent.action == NfcAdapter.ACTION_NDEF_DISCOVERED
            ) {
                Log.w("MainActivity", "Unreadable NFC tag received via broadcast")
                SoundFeedbackHelper.playErrorTone(this@MainActivity, 400)
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        Log.d("MainActivity", "Permissions result: $permissions")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val permissionsToRequest = mutableListOf(
            android.Manifest.permission.SEND_SMS,
            android.Manifest.permission.READ_PHONE_STATE
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            permissionsToRequest.add(android.Manifest.permission.BLUETOOTH_CONNECT)
            permissionsToRequest.add(android.Manifest.permission.BLUETOOTH_SCAN)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissionsToRequest.toTypedArray())

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        processNfcIntent(intent)

        // Ensure NFC Background Attendance Service starts if enabled in settings
        lifecycleScope.launch {
            viewModel.settings.collect { s ->
                if (s.backgroundServiceEnabled && !AttendanceForegroundService.isRunning) {
                    AttendanceForegroundService.startService(this@MainActivity)
                }
            }
        }

        setContent {
            MyApplicationTheme {
                MainAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableNfc()
        registerRfidReceiver()
    }

    override fun onPause() {
        super.onPause()
        disableNfc()
        unregisterRfidReceiver()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        processNfcIntent(intent)
    }

    private fun processNfcIntent(intent: Intent?) {
        if (intent == null) return
        val rfid = extractRfidFromIntent(intent)
        if (!rfid.isNullOrBlank()) {
            Log.d("MainActivity", "NFC / RFID Intent Scanned: $rfid")
            triggerHapticFeedback()
            viewModel.handleRfidTap(rfid)
        } else if (intent.action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            intent.action == NfcAdapter.ACTION_TECH_DISCOVERED ||
            intent.action == NfcAdapter.ACTION_NDEF_DISCOVERED
        ) {
            SoundFeedbackHelper.playErrorTone(this, 400)
        }
    }

    private fun enableNfc() {
        nfcAdapter?.let { adapter ->
            if (adapter.isEnabled) {
                // 1. High-speed ReaderMode (Standard Android NFC, direct hardware tag callback)
                try {
                    val flags = NfcAdapter.FLAG_READER_NFC_A or
                            NfcAdapter.FLAG_READER_NFC_B or
                            NfcAdapter.FLAG_READER_NFC_F or
                            NfcAdapter.FLAG_READER_NFC_V or
                            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
                    val options = Bundle().apply {
                        putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)
                    }
                    adapter.enableReaderMode(this, { tag ->
                        val idBytes = tag.id
                        if (idBytes != null && idBytes.isNotEmpty()) {
                            val rfidHex = idBytes.joinToString(":") { "%02X".format(it) }
                            Log.i("MainActivity", "ReaderMode Tag Detected: $rfidHex")
                            runOnUiThread {
                                triggerHapticFeedback()
                                viewModel.handleRfidTap(rfidHex)
                            }
                        } else {
                            runOnUiThread {
                                SoundFeedbackHelper.playErrorTone(this@MainActivity, 400)
                            }
                        }
                    }, flags, options)
                } catch (e: Exception) {
                    Log.w("MainActivity", "enableReaderMode failed, using foreground dispatch: ${e.message}")
                    enableNfcForegroundDispatch()
                }
            }
        }
    }

    private fun disableNfc() {
        nfcAdapter?.let { adapter ->
            if (adapter.isEnabled) {
                try {
                    adapter.disableReaderMode(this)
                } catch (_: Exception) {}
                try {
                    adapter.disableForegroundDispatch(this)
                } catch (_: Exception) {}
            }
        }
    }

    private fun enableNfcForegroundDispatch() {
        nfcAdapter?.let { adapter ->
            if (adapter.isEnabled) {
                val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pendingIntent = PendingIntent.getActivity(
                    this, 0, intent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val techFilter = arrayOf(
                    arrayOf(
                        "android.nfc.tech.IsoDep",
                        "android.nfc.tech.NfcA",
                        "android.nfc.tech.NfcB",
                        "android.nfc.tech.NfcF",
                        "android.nfc.tech.NfcV",
                        "android.nfc.tech.Ndef",
                        "android.nfc.tech.MifareClassic",
                        "android.nfc.tech.MifareUltralight"
                    )
                )
                adapter.enableForegroundDispatch(this, pendingIntent, null, techFilter)
            }
        }
    }

    private fun registerRfidReceiver() {
        if (isRfidReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction("com.rfid.read")
            addAction("android.intent.action.RFID_READ")
            addAction("com.pos.action.RFID_READ")
            addAction("com.example.action.RFID_TAP")
            addAction(AttendanceForegroundService.ACTION_CARD_PROCESSED)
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
            isRfidReceiverRegistered = true
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to register RFID broadcast receiver: ${e.message}")
        }
    }

    private fun unregisterRfidReceiver() {
        if (isRfidReceiverRegistered) {
            try {
                unregisterReceiver(rfidBroadcastReceiver)
            } catch (_: Exception) {}
            isRfidReceiverRegistered = false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val now = System.currentTimeMillis()
            if (now - lastKeyTime > 1000) {
                keyBuffer.clear()
            }
            lastKeyTime = now

            val unicodeChar = event.unicodeChar
            if (unicodeChar > 0 && unicodeChar != '\n'.code && unicodeChar != '\r'.code) {
                keyBuffer.append(unicodeChar.toChar())
            }

            if (event.keyCode == KeyEvent.KEYCODE_ENTER) {
                val scanned = keyBuffer.toString().trim()
                keyBuffer.clear()
                if (scanned.length >= 4) {
                    Log.i("MainActivity", "Hardware wedge RFID scanned: $scanned")
                    triggerHapticFeedback()
                    viewModel.handleRfidTap(scanned)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun triggerHapticFeedback() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(100, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(100)
                }
            }
        } catch (_: Exception) {}
    }
}

@Composable
fun MainAppContent(viewModel: MainViewModel) {
    val showSetupWizard by viewModel.showSetupWizard.collectAsState()
    val isLocked by viewModel.isLocked.collectAsState()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    if (showSetupWizard) {
        SetupWizardScreen(
            onCompleteSetup = { webAppUrl, pin ->
                viewModel.completeSetupWizard(webAppUrl, pin)
            }
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        Screen.bottomNavItems.forEach { screen ->
                            val selected = currentRoute == screen.route
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                        contentDescription = screen.title
                                    )
                                },
                                label = { Text(screen.title) },
                                selected = selected,
                                onClick = {
                                    if (currentRoute != screen.route) {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = Screen.Attendance.route,
                    modifier = Modifier.padding(innerPadding)
                ) {
                    composable(Screen.Attendance.route) {
                        AttendanceTapScreen(viewModel = viewModel)
                    }
                    composable(Screen.Register.route) {
                        RegisterStudentScreen(viewModel = viewModel)
                    }
                    composable(Screen.Logs.route) {
                        DailyLogsManifestScreen(viewModel = viewModel)
                    }
                    composable(Screen.Holidays.route) {
                        HolidaysScreen(viewModel = viewModel)
                    }
                    composable(Screen.Settings.route) {
                        SettingsScreen(viewModel = viewModel)
                    }
                }
            }

            AnimatedVisibility(visible = isLocked) {
                PinLockScreen(
                    onUnlock = { pin -> viewModel.unlockApp(pin) }
                )
            }
        }
    }
}
