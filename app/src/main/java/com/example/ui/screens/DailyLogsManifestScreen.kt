package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AttendanceEntity
import com.example.data.local.StudentDayRecord
import com.example.ui.MainViewModel
import com.example.util.DailyLogStorageHelper
import com.example.util.ManifestReceiptGenerator
import com.example.util.PosThermalPrinterHelper
import java.util.Locale

@Composable
fun DailyLogsManifestScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val manifest by viewModel.dailyManifest.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val isPrinting by viewModel.isPrinting.collectAsState()
    val printerDiagnostics by viewModel.printerDiagnostics.collectAsState()
    val preferredPrinterMode by viewModel.preferredPrinterMode.collectAsState()
    val selectedBluetoothAddress by viewModel.selectedBluetoothAddress.collectAsState()
    val lastPrintResult by viewModel.lastPrintResult.collectAsState()

    // State flows for date navigation, student history, and auto-save
    val selectedDate by viewModel.selectedDate.collectAsState()
    val availableDates by viewModel.availableRecordedDates.collectAsState()
    val dailyLogViewMode by viewModel.dailyLogViewMode.collectAsState()
    val selectedStudentRfid by viewModel.selectedStudentRfid.collectAsState()
    val selectedStudentHistory by viewModel.selectedStudentHistory.collectAsState()
    val studentSearchQuery by viewModel.studentSearchQuery.collectAsState()
    val studentRecordFilter by viewModel.studentRecordFilter.collectAsState()
    val allStudents by viewModel.studentsList.collectAsState()
    val printDensityPercent by viewModel.printDensityPercent.collectAsState()

    // Separately Stored Daily Logs states
    val storedDailyLogs by viewModel.storedDailyLogs.collectAsState()
    val viewingStoredLogContent by viewModel.viewingStoredLogContent.collectAsState()
    val viewingStoredLogTitle by viewModel.viewingStoredLogTitle.collectAsState()
    val isSyncingAllDailyLogs by viewModel.isSyncingAllDailyLogs.collectAsState()

    val valuation = remember(manifest) {
        ManifestReceiptGenerator.calculateValuation(manifest)
    }

    var showLateList by remember { mutableStateOf(false) }
    var showAbsentList by remember { mutableStateOf(true) }
    var showSlipPreviewDialog by remember { mutableStateOf(false) }
    var showStudentSlipPreviewDialog by remember { mutableStateOf(false) }
    var showPrinterSettingsDialog by remember { mutableStateOf(false) }

    // Filtered student attendance records computed at Composable top level
    val history = selectedStudentHistory
    val filteredRecords = remember(history?.dailyRecords, studentRecordFilter) {
        val recs = history?.dailyRecords ?: emptyList()
        when (studentRecordFilter) {
            "ABSENT_ONLY" -> recs.filter { it.status == "ABSENT" }
            "LATE_ONLY" -> recs.filter { it.status == "LATE" }
            "ON_TIME_ONLY" -> recs.filter { it.status == "PRESENT" }
            "PRESENT_ONLY" -> recs.filter { it.status == "PRESENT" || it.status == "LATE" }
            "HOLIDAY_ONLY" -> recs.filter { it.status == "HOLIDAY" }
            else -> recs
        }
    }

    // SAF File Creator Launchers: Prompts the user to choose their preferred location to save
    val textFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            viewModel.saveManifestTextToUri(uri)
        }
    }

    val imageFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            viewModel.saveManifestImageToUri(uri)
        }
    }

    val studentReportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && history != null) {
            viewModel.saveStudentReportToUri(uri, history)
        }
    }

    // Auto-print support if enabled in settings
    LaunchedEffect(manifest.dateStr) {
        if (settings.autoPrintOnManifest && manifest.totalStudents > 0) {
            viewModel.printDailyManifestThermal()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // TOP TAB ROW: SWITCH BETWEEN "BY DATE" (DAILY LOGS) AND "BY STUDENT" (STUDENT ABSENCE HISTORY)
        TabRow(
            selectedTabIndex = if (dailyLogViewMode == "BY_DATE") 0 else 1,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = dailyLogViewMode == "BY_DATE",
                onClick = { viewModel.setDailyLogViewMode("BY_DATE") },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Daily Logs (By Date)", fontWeight = FontWeight.Bold)
                    }
                }
            )
            Tab(
                selected = dailyLogViewMode == "BY_STUDENT",
                onClick = { viewModel.setDailyLogViewMode("BY_STUDENT") },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Student History & Absences", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (dailyLogViewMode == "BY_DATE") {
            // ==========================================
            // TAB 1: DAILY MANIFEST (SORTED BY DATE)
            // ==========================================
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                item {
                    // Header with Date Navigator
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Daily Attendance Logs",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${settings.schoolName} • Sorted by Date",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        IconButton(
                            onClick = { showSlipPreviewDialog = true },
                            modifier = Modifier
                                .size(42.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "Preview 48mm Slip",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // DATE SELECTION BAR (Admin can select any attendance log sorted by date)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Selected Date: $selectedDate",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (selectedDate != viewModel.todayDateString) {
                                    TextButton(
                                        onClick = { viewModel.selectDate(viewModel.todayDateString) }
                                    ) {
                                        Text("Jump to Today", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Scrollable list of available dates from DB sorted chronologically
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(availableDates) { d ->
                                    val isSelected = d == selectedDate
                                    val isToday = d == viewModel.todayDateString
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { viewModel.selectDate(d) },
                                        label = {
                                            Text(
                                                text = if (isToday) "$d (Today)" else d,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // AUTOMATIC DEVICE STORAGE STATUS BANNER (Saved on device by default)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F8E9)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFC8E6C9))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Saved on Device by Default",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1B5E20)
                                    )
                                    Text(
                                        text = "Documents/DailyLogs/Daily_Log_$selectedDate.txt",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = Color(0xFF388E3C)
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { viewModel.openDailyLogFile(context as Activity) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Launch,
                                        contentDescription = "Open File",
                                        tint = Color(0xFF2E7D32),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.shareDailyManifestFile(context as Activity) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "Share File",
                                        tint = Color(0xFF2E7D32),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // SEPARATELY STORED DAILY LOGS ARCHIVE
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .background(Color(0xFFE8F5E9), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Inventory2,
                                            contentDescription = null,
                                            tint = Color(0xFF2E7D32),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Separately Stored Daily Logs",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Every day stored separately (${storedDailyLogs.size} logs on device)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.outline,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { viewModel.syncAndSaveAllDailyLogs() },
                                    enabled = !isSyncingAllDailyLogs,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    if (isSyncingAllDailyLogs) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Saving...", fontSize = 11.sp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Save All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (storedDailyLogs.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No stored logs found yet. Tap 'Save All' to generate separate daily logs for every recorded date.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    storedDailyLogs.forEach { log ->
                                        StoredDailyLogItemCard(
                                            log = log,
                                            isSelected = log.dateStr == selectedDate,
                                            onSelect = { viewModel.selectDate(log.dateStr) },
                                            onRead = { viewModel.viewStoredDailyLog(log.dateStr) },
                                            onOpenFile = { DailyLogStorageHelper.viewFileInExternalApp(context, log.file) },
                                            onShare = { DailyLogStorageHelper.shareFile(context, log.file, "Daily Attendance Log ${log.dateStr}") },
                                            onPrint = {
                                                viewModel.selectDate(log.dateStr)
                                                viewModel.printDailyManifestThermal()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 130% DENSITY THERMAL PRINTER BADGE & BUTTON
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2E7D32))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Print,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "58mm Thermal Printing",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 14.sp
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFF1B5E20), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Density: $printDensityPercent% (Super Clear)",
                                        color = Color(0xFFFFF59D),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "KOLON POS KL-R9 58mm thermal head burn time & darkness set to $printDensityPercent% for sharp, high-contrast receipts.",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 11.sp
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.printDailyManifestThermal() },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                    enabled = !isPrinting
                                ) {
                                    if (isPrinting) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF2E7D32),
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Printing...", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    } else {
                                        Icon(Icons.Default.Print, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Print Manifest Slip", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        viewModel.refreshPrinterDiagnostics()
                                        showPrinterSettingsDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.7f))
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Density", color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // THE VALUATION CARD
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                valuation.attendanceRate >= 95.0 -> Color(0xFFE8F5E9)
                                valuation.attendanceRate >= 85.0 -> Color(0xFFE3F2FD)
                                valuation.attendanceRate >= 70.0 -> Color(0xFFFFF8E1)
                                else -> Color(0xFFFFEBEE)
                            }
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "THE VALUATION",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.DarkGray
                                )
                                Box(
                                    modifier = Modifier
                                        .background(
                                            when {
                                                valuation.attendanceRate >= 95.0 -> Color(0xFF2E7D32)
                                                valuation.attendanceRate >= 85.0 -> Color(0xFF1565C0)
                                                valuation.attendanceRate >= 70.0 -> Color(0xFFF57F17)
                                                else -> Color(0xFFC62828)
                                            },
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = valuation.grade,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "${String.format(Locale.US, "%.1f", valuation.attendanceRate)}% Attendance Rate",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.Black
                            )

                            Text(
                                text = valuation.gradeDescription,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color.DarkGray
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Punctuality: ${String.format(Locale.US, "%.1f", valuation.punctualityRate)}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.DarkGray
                                )
                                Text(
                                    text = "On-Time: ${valuation.onTimeCount} / ${manifest.attendedCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.DarkGray
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // BREAKDOWN CARD (Presents, Absent, Late)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (manifest.isHolidayOrWeekend) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFE65100))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Weekend or Marked Holiday! Parent absent emails are suspended today.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFFE65100),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                StatBadge(
                                    label = "Presents",
                                    count = "${manifest.attendedCount}",
                                    subLabel = "of ${manifest.totalStudents}",
                                    color = Color(0xFF2E7D32)
                                )
                                StatBadge(
                                    label = "Absent",
                                    count = "${manifest.absentCount}",
                                    subLabel = "Students",
                                    color = Color(0xFFC62828)
                                )
                                StatBadge(
                                    label = "Late",
                                    count = "${manifest.lateCount}",
                                    subLabel = "Tardy",
                                    color = Color(0xFFF57C00)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Divider()
                            Spacer(modifier = Modifier.height(10.dp))

                            // ABSENT STUDENTS SECTION (WITH JUMP-TO-STUDENT-HISTORY BUTTON!)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showAbsentList = !showAbsentList }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(Color(0xFFC62828), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Absent Students on $selectedDate (${manifest.absentCount})",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFFC62828)
                                    )
                                }
                                Icon(
                                    imageVector = if (showAbsentList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            AnimatedVisibility(visible = showAbsentList) {
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "⚡ Class-End Absent Alerts: Active (Sends SMS when session ends)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFC62828)
                                        )
                                        OutlinedButton(
                                            onClick = { viewModel.triggerClassEndAbsentCheck() },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Trigger Check", fontSize = 11.sp)
                                        }
                                    }
                                    if (manifest.absentStudents.isEmpty()) {
                                        Text(
                                            "All registered students attended on this day!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray
                                        )
                                    } else {
                                        manifest.absentStudents.forEachIndexed { idx, student ->
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "${idx + 1}. ${student.name}",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 13.sp,
                                                            color = Color(0xFFC62828)
                                                        )
                                                        Text(
                                                            text = "Class: ${student.studentClass} • RFID: ${student.rfid}",
                                                            fontSize = 11.sp,
                                                            color = Color.DarkGray
                                                        )
                                                    }

                                                    // JUMP TO STUDENT HISTORY
                                                    Button(
                                                        onClick = {
                                                            viewModel.selectStudent(student.rfid)
                                                            viewModel.setDailyLogViewMode("BY_STUDENT")
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text("View History", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // EXPANDABLE LATE STUDENTS
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showLateList = !showLateList }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(Color(0xFFF57C00), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Late Students (${manifest.lateCount})",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Icon(
                                    imageVector = if (showLateList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            AnimatedVisibility(visible = showLateList) {
                                Column(modifier = Modifier.padding(start = 18.dp, top = 6.dp)) {
                                    if (manifest.lateStudents.isEmpty()) {
                                        Text(
                                            "No late students on this day.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray
                                        )
                                    } else {
                                        manifest.lateStudents.forEachIndexed { idx, log ->
                                            Text(
                                                text = "${idx + 1}. ${log.studentName} (${log.studentClass}) - Tap: ${log.tapInTime} [${log.comment}]",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFFE65100)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // EXPORT OPTIONS (SAF Save Text / PNG)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Export Daily Manifest Report",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { textFileLauncher.launch("Daily_Manifest_${manifest.dateStr}.txt") },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Export .txt", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = { imageFileLauncher.launch("Daily_Manifest_48mm_${manifest.dateStr}.png") },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Export .png", fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { viewModel.shareDailyManifestFile(context as Activity) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Share", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "Card Taps on $selectedDate (${manifest.attendedStudents.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (manifest.attendedStudents.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No card taps recorded for $selectedDate.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                } else {
                    items(manifest.attendedStudents) { log ->
                        DetailedLogCard(log = log)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        } else {
            // ==========================================
            // TAB 2: STUDENT ATTENDANCE & ABSENCE HISTORY
            // ==========================================
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                item {
                    Text(
                        text = "Student Attendance & Absence Logs",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Select a student to inspect absence history & export individual reports",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // STUDENT SEARCH FIELD
                    OutlinedTextField(
                        value = studentSearchQuery,
                        onValueChange = { viewModel.setStudentSearchQuery(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search by student name, class, or card RFID...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (studentSearchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.setStudentSearchQuery("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Search
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // HORIZONTAL STUDENT CHIPS SELECTION
                    val filteredStudents = if (studentSearchQuery.isBlank()) allStudents
                    else allStudents.filter {
                        it.name.contains(studentSearchQuery, ignoreCase = true) ||
                                it.studentClass.contains(studentSearchQuery, ignoreCase = true) ||
                                it.rfid.contains(studentSearchQuery, ignoreCase = true)
                    }

                    if (filteredStudents.isEmpty()) {
                        Text("No students match your query", fontSize = 12.sp, color = Color.Gray)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filteredStudents) { st ->
                                val isSelected = st.rfid == selectedStudentRfid
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.selectStudent(st.rfid) },
                                    label = { Text("${st.name} (${st.studentClass})", fontSize = 12.sp) },
                                    leadingIcon = {
                                        Icon(
                                            if (isSelected) Icons.Default.Check else Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                }

                if (history == null) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Please select a student above to inspect absence history",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        // SELECTED STUDENT PROFILE CARD
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = history.student.name.take(1).uppercase(Locale.ROOT),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 20.sp,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = history.student.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Class: ${history.student.studentClass} • Card RFID: ${history.student.rfid}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (history.attendanceRate >= 80.0) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f", history.attendanceRate)}%",
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (history.attendanceRate >= 80.0) Color(0xFF2E7D32) else Color(0xFFC62828),
                                            fontSize = 13.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Divider()
                                Spacer(modifier = Modifier.height(12.dp))

                                // Summary Badges (Total, Present, Late, Absent)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    StatBadge(
                                        label = "Tracked Days",
                                        count = "${history.totalDaysRecorded}",
                                        subLabel = "In Session",
                                        color = Color(0xFF1565C0)
                                    )
                                    StatBadge(
                                        label = "Attended",
                                        count = "${history.presentDays}",
                                        subLabel = "${history.onTimeDays} on-time",
                                        color = Color(0xFF2E7D32)
                                    )
                                    StatBadge(
                                        label = "Late",
                                        count = "${history.lateDays}",
                                        subLabel = "Tardy",
                                        color = Color(0xFFF57C00)
                                    )
                                    StatBadge(
                                        label = "Absent",
                                        count = "${history.absentDays}",
                                        subLabel = "Missed",
                                        color = Color(0xFFC62828)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // WHENEVER HE/SHE HAD BEEN ABSENT - CARD
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (history.absentDays > 0) Color(0xFFFFEBEE) else Color(0xFFE8F5E9)
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (history.absentDays > 0) Color(0xFFFFCDD2) else Color(0xFFC8E6C9)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (history.absentDays > 0) Icons.Default.Cancel else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (history.absentDays > 0) Color(0xFFC62828) else Color(0xFF2E7D32),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (history.absentDays > 0) "Whenever He/She Had Been Absent (${history.absentDays} Dates)" else "Absence Log: 100% Perfect Attendance!",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (history.absentDays > 0) Color(0xFFC62828) else Color(0xFF2E7D32)
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                if (history.absentDays == 0) {
                                    Text(
                                        text = "${history.student.name} has zero absences across all ${history.totalDaysRecorded} tracked school days.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF1B5E20)
                                    )
                                } else {
                                    Text(
                                        text = "The admin can review every date this student was absent below:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.DarkGray
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))

                                    val absentRecords = history.dailyRecords.filter { it.status == "ABSENT" }
                                    absentRecords.forEachIndexed { i, rec ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(Color(0xFFC62828), CircleShape)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${rec.dateStr} (${rec.dayOfWeek}) - Absent (No tap recorded)",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFFB71C1C)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // AUTO-SAVED DEVICE STORAGE STATUS & EXPORT BUTTONS FOR STUDENT REPORT
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Student Report Auto-Saved to Device",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Documents/StudentReports/Report_${history.student.name.replace(" ", "_")}.txt",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }

                                    IconButton(onClick = { showStudentSlipPreviewDialog = true }) {
                                        Icon(Icons.Default.Visibility, contentDescription = "Preview Receipt")
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // 58mm Thermal Print at 130% Density
                                    Button(
                                        onClick = { viewModel.printStudentReportThermal(history) },
                                        modifier = Modifier.weight(1.3f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20)),
                                        enabled = !isPrinting
                                    ) {
                                        if (isPrinting) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Print 58mm Slip", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    // Share Report via system
                                    Button(
                                        onClick = { viewModel.shareStudentReportFile(context as Activity) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Share", fontSize = 12.sp)
                                    }

                                    // Export via SAF
                                    OutlinedButton(
                                        onClick = {
                                            studentReportFileLauncher.launch("Student_Report_${history.student.name.replace(" ", "_")}.txt")
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Save As", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // FILTER CHIPS FOR STUDENT DAY RECORDS
                        Text(
                            text = "Attendance Day Logs for ${history.student.name}:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = studentRecordFilter == "ALL",
                                onClick = { viewModel.setStudentRecordFilter("ALL") },
                                label = { Text("All Days (${history.dailyRecords.size})") }
                            )
                            FilterChip(
                                selected = studentRecordFilter == "PRESENT_ONLY",
                                onClick = { viewModel.setStudentRecordFilter("PRESENT_ONLY") },
                                label = { Text("Attended (${history.presentDays})") }
                            )
                            FilterChip(
                                selected = studentRecordFilter == "ON_TIME_ONLY",
                                onClick = { viewModel.setStudentRecordFilter("ON_TIME_ONLY") },
                                label = { Text("On-Time (${history.onTimeDays})") }
                            )
                            FilterChip(
                                selected = studentRecordFilter == "LATE_ONLY",
                                onClick = { viewModel.setStudentRecordFilter("LATE_ONLY") },
                                label = { Text("Late (${history.lateDays})") }
                            )
                            FilterChip(
                                selected = studentRecordFilter == "ABSENT_ONLY",
                                onClick = { viewModel.setStudentRecordFilter("ABSENT_ONLY") },
                                label = { Text("Absences (${history.absentDays})") }
                            )
                            if (history.holidayDays > 0) {
                                FilterChip(
                                    selected = studentRecordFilter == "HOLIDAY_ONLY",
                                    onClick = { viewModel.setStudentRecordFilter("HOLIDAY_ONLY") },
                                    label = { Text("Holidays (${history.holidayDays})") }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (filteredRecords.isEmpty()) {
                        item {
                            Text(
                                text = "No records match the selected filter.",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(filteredRecords) { rec ->
                            StudentDayRecordCard(record = rec)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }

    // 48mm Manifest Monospace Preview Dialog
    if (showSlipPreviewDialog) {
        val previewText = remember(manifest, settings.schoolName) {
            ManifestReceiptGenerator.format48mmTextReceipt(manifest, settings.schoolName)
        }

        AlertDialog(
            onDismissRequest = { showSlipPreviewDialog = false },
            title = {
                Text(
                    text = "48mm Thermal Slip Preview",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column {
                    Text(
                        text = "32 Columns Monospace • 130% Density Ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                            .background(Color(0xFFFFFDE7), RoundedCornerShape(8.dp))
                            .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        LazyColumn {
                            item {
                                Text(
                                    text = previewText,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = Color.Black
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showSlipPreviewDialog = false
                            viewModel.printReceiptViaSystem(context as Activity)
                        }
                    ) {
                        Text("System Print")
                    }
                    Button(
                        onClick = {
                            showSlipPreviewDialog = false
                            viewModel.printDailyManifestThermal()
                        }
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Thermal Print")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSlipPreviewDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Student Report 48mm Monospace Preview Dialog
    if (showStudentSlipPreviewDialog && history != null) {
        val studentReportText = remember(history, settings.schoolName) {
            ManifestReceiptGenerator.formatStudentTextReport(history, settings.schoolName)
        }

        AlertDialog(
            onDismissRequest = { showStudentSlipPreviewDialog = false },
            title = {
                Text(
                    text = "Student Slip Preview (${history.student.name})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column {
                    Text(
                        text = "Individual Attendance & Absence Report • 58mm Thermal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                            .background(Color(0xFFFFFDE7), RoundedCornerShape(8.dp))
                            .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        LazyColumn {
                            item {
                                Text(
                                    text = studentReportText,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = Color.Black
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showStudentSlipPreviewDialog = false
                            viewModel.printStudentReportViaSystem(context as Activity, history)
                        }
                    ) {
                        Text("System Print")
                    }
                    Button(
                        onClick = {
                            showStudentSlipPreviewDialog = false
                            viewModel.printStudentReportThermal(history)
                        }
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Thermal Print")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showStudentSlipPreviewDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // 58mm POS Printer Setup & Print Density Dialog
    if (showPrinterSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showPrinterSettingsDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "58mm POS Printer & Clearness", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                val diag = printerDiagnostics
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(scrollState)
                ) {
                    Text(
                        text = "Device: KOLON POS KL-R9 (Android 12) • 58mm Roll",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // PRINT DENSITY / CLEARNESS SELECTOR
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Print Density (Clearness):",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color(0xFF1B5E20)
                                )
                                Text(
                                    text = "$printDensityPercent%",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Higher density increases thermal burn time & darkness so text is clear and readable on 58mm paper.",
                                fontSize = 11.sp,
                                color = Color.DarkGray
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            val densities = listOf(100, 115, 130, 150)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                densities.forEach { d ->
                                    val isSelected = printDensityPercent == d
                                    Button(
                                        onClick = { viewModel.setPrintDensity(d) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSelected) Color(0xFF2E7D32) else Color.White
                                        ),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "$d%",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else Color.Black
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Hardware Status Checklist
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hardware Interfaces Status:",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(
                            onClick = { viewModel.refreshPrinterDiagnostics() },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Re-bind", fontSize = 11.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DiagnosticRow(
                                name = "Kolon Nyx Driver (KL-R9)",
                                status = if (diag?.nyxConnected == true) "Connected" else "Standby / Binding",
                                isOk = diag?.nyxConnected == true
                            )
                            DiagnosticRow(
                                name = "Bluetooth Adapter",
                                status = if (diag?.bluetoothEnabled == true) "On (${diag.pairedBluetoothDevices.size} Paired)" else "Off / Disabled",
                                isOk = diag?.bluetoothEnabled == true
                            )
                            DiagnosticRow(
                                name = "Active Density Setting",
                                status = "${diag?.printDensityPercent ?: 130}% (Super Clear)",
                                isOk = true
                            )
                        }
                    }

                    if (!diag?.pairedBluetoothDevices.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Paired Bluetooth Printers:",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        // Option to clear manual selection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setSelectedBluetoothAddress(null) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedBluetoothAddress == null,
                                onClick = { viewModel.setSelectedBluetoothAddress(null) }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "Auto-detect internal printer (InnerPrinter)", fontSize = 11.sp)
                        }
                        diag?.pairedBluetoothDevices?.forEach { devStr ->
                            val addr = if (devStr.contains("[")) devStr.substringAfter("[").substringBefore("]").trim()
                            else if (devStr.contains("(")) devStr.substringAfter("(").substringBefore(")").trim()
                            else devStr.trim()
                            val isSelected = selectedBluetoothAddress == addr
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.setSelectedBluetoothAddress(addr) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { viewModel.setSelectedBluetoothAddress(addr) }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = devStr, fontSize = 11.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Driver Mode Selection
                    Text(
                        text = "Active Strategy Mode:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    val modes = listOf(
                        PosThermalPrinterHelper.MODE_AUTO to "Auto-Detect (Try Nyx -> BT -> USB)",
                        PosThermalPrinterHelper.MODE_KOLON_NYX to "Kolon Nyx Driver (KL-R9)",
                        PosThermalPrinterHelper.MODE_BLUETOOTH to "Bluetooth SPP (InnerPrinter)",
                        PosThermalPrinterHelper.MODE_IPOS to "iPOS AIDL Service",
                        PosThermalPrinterHelper.MODE_SUNMI to "Sunmi Service"
                    )

                    modes.forEach { (modeKey, modeTitle) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setPreferredPrinterMode(modeKey) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferredPrinterMode == modeKey,
                                onClick = { viewModel.setPreferredPrinterMode(modeKey) }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = modeTitle, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quick Test Print
                    Button(
                        onClick = { viewModel.testPosPrinter() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Test Thermal Print @ $printDensityPercent% Clearness", fontSize = 12.sp)
                    }

                    if (lastPrintResult != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (lastPrintResult!!.isSuccess) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = if (lastPrintResult!!.isSuccess) "Print Succeeded" else "Print Result:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (lastPrintResult!!.isSuccess) Color(0xFF2E7D32) else Color(0xFFC62828)
                                )
                                Text(
                                    text = lastPrintResult!!.message,
                                    fontSize = 11.sp,
                                    color = Color.DarkGray
                                )
                                Text(
                                    text = "Channel: ${lastPrintResult!!.methodUsed}",
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPrinterSettingsDialog = false }) {
                    Text("Done")
                }
            }
        )
    }

    // In-App Stored Daily Log Viewer Dialog
    if (viewingStoredLogContent != null) {
        val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { viewModel.dismissStoredLogViewer() },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = viewingStoredLogTitle.ifBlank { "Stored Daily Log" },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    IconButton(
                        onClick = { viewModel.dismissStoredLogViewer() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            },
            text = {
                Column {
                    Text(
                        text = "Viewing archived .txt file stored in Documents/DailyLogs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                            .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = viewingStoredLogContent ?: "",
                            color = Color(0xFFEEEEEE),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(viewingStoredLogContent ?: ""))
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy Text")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissStoredLogViewer() }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun StoredDailyLogItemCard(
    log: DailyLogStorageHelper.StoredDailyLogInfo,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onRead: () -> Unit,
    onOpenFile: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelected) 1.5.dp else 1.dp,
            if (isSelected) Color(0xFF4CAF50) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = if (isSelected) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${log.dateStr} (${log.dayOfWeek})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSelected) {
                        Surface(
                            color = Color(0xFF2E7D32),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ACTIVE MANIFEST",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    Text(
                        text = log.fileSizeFormatted,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Documents/DailyLogs/${log.file.name}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Metrics row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (log.isHoliday) {
                    LogMiniBadge("Status", "HOLIDAY", Color(0xFF3949AB), Color(0xFFE8EAF6))
                } else {
                    LogMiniBadge("Total", "${log.totalStudents}", Color(0xFF1565C0), Color(0xFFE3F2FD))
                    LogMiniBadge("Present", "${log.attendedCount}", Color(0xFF2E7D32), Color(0xFFE8F5E9))
                    if (log.lateCount > 0) {
                        LogMiniBadge("Late", "${log.lateCount}", Color(0xFFE65100), Color(0xFFFFF3E0))
                    }
                    LogMiniBadge("Absent", "${log.absentCount}", Color(0xFFC62828), Color(0xFFFFEBEE))
                    LogMiniBadge("Grade", log.grade, Color(0xFF4A148C), Color(0xFFF3E5F5))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isSelected) {
                    Button(
                        onClick = onSelect,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Select", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = onRead,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F))
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Read Log", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onOpenFile,
                    modifier = Modifier.weight(0.9f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Open", fontSize = 11.sp)
                }

                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(16.dp))
                }

                IconButton(
                    onClick = onPrint,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = "Print", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun LogMiniBadge(label: String, value: String, textColor: Color, bgColor: Color) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label: ",
                fontSize = 10.sp,
                fontWeight = FontWeight.Normal,
                color = textColor.copy(alpha = 0.8f)
            )
            Text(
                text = value,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

@Composable
private fun StudentDayRecordCard(record: StudentDayRecord) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (record.status) {
                "PRESENT" -> Color(0xFFF1F8E9)
                "LATE" -> Color(0xFFFFF3E0)
                "ABSENT" -> Color(0xFFFFEBEE)
                "HOLIDAY" -> Color(0xFFE8EAF6)
                "PENDING" -> Color(0xFFFFF8E1)
                "NOT_ENROLLED" -> Color(0xFFF5F5F5)
                else -> Color(0xFFF5F5F5)
            }
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            when (record.status) {
                "PRESENT" -> Color(0xFFC8E6C9)
                "LATE" -> Color(0xFFFFE0B2)
                "ABSENT" -> Color(0xFFFFCDD2)
                "HOLIDAY" -> Color(0xFFC5CAE9)
                "PENDING" -> Color(0xFFFFE082)
                "NOT_ENROLLED" -> Color(0xFFE0E0E0)
                else -> Color(0xFFE0E0E0)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.dateStr,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.Black
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(${record.dayOfWeek})",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                when (record.status) {
                    "PRESENT", "LATE" -> {
                        val times = buildString {
                            if (record.tapInTime != null) append("Tap-In: ${record.tapInTime}")
                            if (record.tapOutTime != null) append(" • Tap-Out: ${record.tapOutTime}")
                            if (record.duration != null) append(" (${record.duration})")
                        }
                        Text(
                            text = times.ifBlank { "Present" },
                            fontSize = 11.sp,
                            color = Color.DarkGray
                        )
                        if (record.comment.isNotBlank()) {
                            Text(
                                text = record.comment,
                                fontSize = 10.sp,
                                color = if (record.status == "LATE") Color(0xFFE65100) else Color(0xFF2E7D32)
                            )
                        }
                    }
                    "HOLIDAY" -> {
                        Text(
                            text = record.comment.ifBlank { "Scheduled Holiday or Weekend" },
                            fontSize = 11.sp,
                            color = Color(0xFF3949AB)
                        )
                    }
                    "PENDING" -> {
                        Text(
                            text = "School Day Active (Pending card tap)",
                            fontSize = 11.sp,
                            color = Color(0xFFF57F17)
                        )
                    }
                    "NOT_ENROLLED" -> {
                        Text(
                            text = record.comment.ifBlank { "Not yet enrolled in school" },
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                    else -> {
                        Text(
                            text = "Absent - No card tap recorded",
                            fontSize = 11.sp,
                            color = Color(0xFFB71C1C)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .background(
                        when (record.status) {
                            "PRESENT" -> Color(0xFF2E7D32)
                            "LATE" -> Color(0xFFE65100)
                            "ABSENT" -> Color(0xFFC62828)
                            "HOLIDAY" -> Color(0xFF3949AB)
                            "PENDING" -> Color(0xFFF57F17)
                            "NOT_ENROLLED" -> Color.Gray
                            else -> Color.Gray
                        },
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = when (record.status) {
                        "PRESENT" -> "ON-TIME"
                        "LATE" -> "LATE"
                        "ABSENT" -> "ABSENT"
                        "HOLIDAY" -> "HOLIDAY"
                        "PENDING" -> "PENDING"
                        "NOT_ENROLLED" -> "NOT ENROLLED"
                        else -> record.status
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun DiagnosticRow(name: String, status: String, isOk: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = name, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (isOk) Color(0xFF2E7D32) else Color(0xFF9E9E9E), CircleShape)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = status,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isOk) Color(0xFF2E7D32) else Color(0xFF757575)
            )
        }
    }
}

@Composable
private fun StatBadge(label: String, count: String, subLabel: String = "", color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(color.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = count,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                fontSize = 17.sp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (subLabel.isNotBlank()) {
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun DetailedLogCard(log: AttendanceEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = log.studentName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(text = "Class: ${log.studentClass} | RFID: ${log.rfid}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                Text(
                    text = "Tap-In: ${log.tapInTime}" + (log.tapOutTime?.let { " | Tap-Out: $it ($log.duration)" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = log.comment,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (log.comment.contains("Late")) Color(0xFFC62828) else Color(0xFF2E7D32)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (log.isSyncedToSheets) Icons.Default.CheckCircle else Icons.Default.Sync,
                        contentDescription = null,
                        tint = if (log.isSyncedToSheets) Color(0xFF2E7D32) else Color.Gray,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (log.isSyncedToSheets) "Synced" else "Pending Sync",
                        fontSize = 10.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}
