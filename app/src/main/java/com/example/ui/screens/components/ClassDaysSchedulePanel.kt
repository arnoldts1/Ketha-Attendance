package com.example.ui.screens.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ClassDayScheduleEntity
import com.example.ui.MainViewModel
import java.util.Calendar

data class DayConfigItem(
    val dayOfWeek: Int,
    val dayName: String,
    var isStudyDay: Boolean,
    var startTime: String,
    var endTime: String,
    var gracePeriodMinutes: Int
)

private val STANDARD_DAYS = listOf(
    Pair(Calendar.MONDAY, "Monday"),
    Pair(Calendar.TUESDAY, "Tuesday"),
    Pair(Calendar.WEDNESDAY, "Wednesday"),
    Pair(Calendar.THURSDAY, "Thursday"),
    Pair(Calendar.FRIDAY, "Friday"),
    Pair(Calendar.SATURDAY, "Saturday"),
    Pair(Calendar.SUNDAY, "Sunday")
)

@Composable
fun ClassDaysSchedulePanel(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val students by viewModel.studentsList.collectAsState()
    val classDaySchedules by viewModel.classDaySchedules.collectAsState()
    val defaultSettings by viewModel.settings.collectAsState()

    // Pull distinct registered classes from the Student Register section, plus any previously configured classes
    val registeredClasses = remember(students, classDaySchedules) {
        val fromStudents = students.map { it.studentClass.trim() }.filter { it.isNotBlank() }
        val fromSchedules = classDaySchedules.map { it.className.trim() }.filter { it.isNotBlank() }
        (fromStudents + fromSchedules).distinct().sorted()
    }

    // Student counts per class
    val studentCountByClass = remember(students) {
        students.groupBy { it.studentClass.trim() }.mapValues { it.value.size }
    }

    var selectedClass by remember { mutableStateOf("") }
    var showAddClassDialog by remember { mutableStateOf(false) }
    var newClassNameInput by remember { mutableStateOf("") }

    // Auto-select first registered class if none selected yet
    LaunchedEffect(registeredClasses) {
        if (selectedClass.isEmpty() && registeredClasses.isNotEmpty()) {
            selectedClass = registeredClasses.first()
        }
    }

    // Local mutable state for the 7 days of the selected class
    val dayConfigs = remember {
        mutableStateListOf<DayConfigItem>().apply {
            STANDARD_DAYS.forEach { (dow, name) ->
                val isDefaultStudy = (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY)
                add(
                    DayConfigItem(
                        dayOfWeek = dow,
                        dayName = name,
                        isStudyDay = isDefaultStudy,
                        startTime = "08:00",
                        endTime = "15:00",
                        gracePeriodMinutes = 15
                    )
                )
            }
        }
    }

    // Reload 7-day configuration whenever selectedClass or DB records change
    LaunchedEffect(selectedClass, classDaySchedules) {
        if (selectedClass.isBlank()) return@LaunchedEffect
        val forClass = classDaySchedules.filter { it.className.equals(selectedClass, ignoreCase = true) }
        val map = forClass.associateBy { it.dayOfWeek }

        STANDARD_DAYS.forEachIndexed { index, (dow, name) ->
            val existing = map[dow]
            if (existing != null) {
                dayConfigs[index] = DayConfigItem(
                    dayOfWeek = dow,
                    dayName = name,
                    isStudyDay = existing.isStudyDay,
                    startTime = existing.startTime,
                    endTime = existing.endTime,
                    gracePeriodMinutes = existing.gracePeriodMinutes
                )
            } else {
                val isDefaultStudy = (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY)
                dayConfigs[index] = DayConfigItem(
                    dayOfWeek = dow,
                    dayName = name,
                    isStudyDay = isDefaultStudy,
                    startTime = defaultSettings.defaultStartTime.ifBlank { "08:00" },
                    endTime = defaultSettings.defaultEndTime.ifBlank { "15:00" },
                    gracePeriodMinutes = 15
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Informational Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBFDBFE))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = Color(0xFF1D4ED8),
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "Class Days & Study Schedules",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF1E3A8A)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Configure the whole week for each class independently. Days marked as non-study will be guarded as weekends (exempt from absent notifications and manifest penalties). Customize start and going home times per day (e.g. earlier dismissal on Wed & Fri).",
                        fontSize = 12.sp,
                        color = Color(0xFF1E40AF),
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Section: Class Selector (pulled from Register section)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Select Class to Configure",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                TextButton(
                    onClick = { showAddClassDialog = true }
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Class", fontSize = 12.sp)
                }
            }

            if (registeredClasses.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No classes found in Register section yet.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { showAddClassDialog = true },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Create Class Schedule Rule")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    registeredClasses.forEach { cls ->
                        val isSelected = cls.equals(selectedClass, ignoreCase = true)
                        val count = studentCountByClass[cls] ?: 0
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedClass = cls },
                            label = {
                                Text(
                                    text = if (count > 0) "$cls ($count std)" else cls,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(20.dp)
                        )
                    }
                }
            }
        }

        if (selectedClass.isNotBlank()) {
            // Selected Class Header & Quick Presets Toolbar
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Weekly Timetable for: $selectedClass",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val studyCount = dayConfigs.count { it.isStudyDay }
                            val weekendCount = 7 - studyCount
                            Text(
                                text = "$studyCount Study Days • $weekendCount Guarded Weekend Days",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Quick Presets:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Preset 1: Standard Mon-Fri
                        OutlinedButton(
                            onClick = {
                                dayConfigs.forEachIndexed { i, d ->
                                    val isStudy = d.dayOfWeek != Calendar.SATURDAY && d.dayOfWeek != Calendar.SUNDAY
                                    dayConfigs[i] = d.copy(isStudyDay = isStudy, startTime = "08:00", endTime = "15:00")
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Mon-Fri (08:00-15:00)", fontSize = 11.sp)
                        }

                        // Preset 2: Wed & Fri Early Dismissal (2pm)
                        OutlinedButton(
                            onClick = {
                                dayConfigs.forEachIndexed { i, d ->
                                    if (d.dayOfWeek == Calendar.WEDNESDAY || d.dayOfWeek == Calendar.FRIDAY) {
                                        dayConfigs[i] = d.copy(isStudyDay = true, startTime = "08:00", endTime = "14:00")
                                    } else if (d.dayOfWeek != Calendar.SATURDAY && d.dayOfWeek != Calendar.SUNDAY) {
                                        dayConfigs[i] = d.copy(isStudyDay = true, startTime = "08:00", endTime = "16:00")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Wed & Fri Ends 2pm (14:00)", fontSize = 11.sp)
                        }

                        // Preset 3: Off on Thu, Fri, Sat, Sun
                        OutlinedButton(
                            onClick = {
                                dayConfigs.forEachIndexed { i, d ->
                                    val isOff = d.dayOfWeek == Calendar.THURSDAY ||
                                            d.dayOfWeek == Calendar.FRIDAY ||
                                            d.dayOfWeek == Calendar.SATURDAY ||
                                            d.dayOfWeek == Calendar.SUNDAY
                                    dayConfigs[i] = d.copy(isStudyDay = !isOff)
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Weekend: Thu, Fri, Sat, Sun", fontSize = 11.sp)
                        }

                        // Preset 4: Copy Monday times to all study days
                        OutlinedButton(
                            onClick = {
                                val mon = dayConfigs.firstOrNull { it.dayOfWeek == Calendar.MONDAY }
                                if (mon != null) {
                                    dayConfigs.forEachIndexed { i, d ->
                                        if (d.isStudyDay) {
                                            dayConfigs[i] = d.copy(
                                                startTime = mon.startTime,
                                                endTime = mon.endTime,
                                                gracePeriodMinutes = mon.gracePeriodMinutes
                                            )
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Copy Monday Times to Study Days", fontSize = 11.sp)
                        }
                    }
                }
            }

            // 7 Days of the Week Cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                dayConfigs.forEachIndexed { index, config ->
                    DayScheduleCard(
                        config = config,
                        onConfigChanged = { updated ->
                            dayConfigs[index] = updated
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Save Weekly Schedule Button
            Button(
                onClick = {
                    val entities = dayConfigs.map {
                        ClassDayScheduleEntity(
                            className = selectedClass.trim(),
                            dayOfWeek = it.dayOfWeek,
                            dayName = it.dayName,
                            isStudyDay = it.isStudyDay,
                            startTime = it.startTime.trim().ifBlank { "08:00" },
                            endTime = it.endTime.trim().ifBlank { "15:00" },
                            gracePeriodMinutes = it.gracePeriodMinutes
                        )
                    }
                    viewModel.saveClassWeeklySchedule(selectedClass.trim(), entities)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Save Weekly Schedule for $selectedClass",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }

        // Section: Configured Classes Overview Table
        val configuredClasses = remember(classDaySchedules) {
            classDaySchedules.map { it.className.trim() }.distinct().sorted()
        }

        if (configuredClasses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Configured Classes Summary",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                configuredClasses.forEach { cls ->
                    val schedules = classDaySchedules.filter { it.className.equals(cls, ignoreCase = true) }
                    val studyDays = schedules.filter { it.isStudyDay }
                    val weekendDays = schedules.filter { !it.isStudyDay }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = cls,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color(0xFF111827)
                                    )
                                    val count = studentCountByClass[cls] ?: 0
                                    if (count > 0) {
                                        Surface(
                                            color = Color(0xFFF3F4F6),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "$count students",
                                                fontSize = 10.sp,
                                                color = Color(0xFF4B5563),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                if (studyDays.isNotEmpty()) {
                                    val studyDaysSummary = studyDays.joinToString(", ") { d ->
                                        "${d.dayName.take(3)} (${d.startTime}-${d.endTime})"
                                    }
                                    Text(
                                        text = "Study: $studyDaysSummary",
                                        fontSize = 11.sp,
                                        color = Color(0xFF15803D)
                                    )
                                }

                                if (weekendDays.isNotEmpty()) {
                                    val weekendDaysSummary = weekendDays.joinToString(", ") { it.dayName.take(3) }
                                    Text(
                                        text = "Guarded Weekends: $weekendDaysSummary",
                                        fontSize = 11.sp,
                                        color = Color(0xFFBE123C),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { selectedClass = cls },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog for adding a class manually
    if (showAddClassDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddClassDialog = false
                newClassNameInput = ""
            },
            title = { Text("Add Class Schedule Rule") },
            text = {
                Column {
                    Text(
                        text = "Enter class name to configure weekly study days and weekend guards:",
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newClassNameInput,
                        onValueChange = { newClassNameInput = it },
                        label = { Text("Class Name (e.g. Grade 10-A)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newClassNameInput.trim()
                        if (name.isNotBlank()) {
                            selectedClass = name
                            showAddClassDialog = false
                            newClassNameInput = ""
                        }
                    }
                ) {
                    Text("Select & Configure")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddClassDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DayScheduleCard(
    config: DayConfigItem,
    onConfigChanged: (DayConfigItem) -> Unit
) {
    val isWeekend = !config.isStudyDay
    val cardColor = if (isWeekend) Color(0xFFFFF1F2) else Color(0xFFF9FAFB)
    val borderColor = if (isWeekend) Color(0xFFFECDD3) else Color(0xFFE5E7EB)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Day Name and Status Toggle Switch / Segmented Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isWeekend) Color(0xFFFFE4E6) else Color(0xFFDCFCE7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isWeekend) Icons.Default.BeachAccess else Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = if (isWeekend) Color(0xFFE11D48) else Color(0xFF16A34A),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Column {
                        Text(
                            text = config.dayName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isWeekend) Color(0xFF881337) else Color(0xFF111827)
                        )
                        Text(
                            text = if (isWeekend) "Guarded as Weekend (Not studied)" else "Study Day (${config.startTime} - ${config.endTime})",
                            fontSize = 11.sp,
                            color = if (isWeekend) Color(0xFFBE123C) else Color(0xFF4B5563)
                        )
                    }
                }

                // Toggle between Study Day and Weekend
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFE5E7EB))
                        .padding(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (config.isStudyDay) Color.White else Color.Transparent)
                            .clickable {
                                onConfigChanged(config.copy(isStudyDay = true))
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Study",
                            fontSize = 11.sp,
                            fontWeight = if (config.isStudyDay) FontWeight.Bold else FontWeight.Normal,
                            color = if (config.isStudyDay) Color(0xFF15803D) else Color(0xFF6B7280)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (!config.isStudyDay) Color(0xFFE11D48) else Color.Transparent)
                            .clickable {
                                onConfigChanged(config.copy(isStudyDay = false))
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Weekend",
                            fontSize = 11.sp,
                            fontWeight = if (!config.isStudyDay) FontWeight.Bold else FontWeight.Normal,
                            color = if (!config.isStudyDay) Color.White else Color(0xFF6B7280)
                        )
                    }
                }
            }

            if (isWeekend) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFFE4E6))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Color(0xFFBE123C),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Guarded as Weekend: Students will not be marked absent on this day.",
                        fontSize = 11.sp,
                        color = Color(0xFF9F1239),
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = config.startTime,
                        onValueChange = { onConfigChanged(config.copy(startTime = it)) },
                        label = { Text("Start Time") },
                        placeholder = { Text("08:00") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )

                    OutlinedTextField(
                        value = config.endTime,
                        onValueChange = { onConfigChanged(config.copy(endTime = it)) },
                        label = { Text("Going Home Time") },
                        placeholder = { Text("15:00") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )

                    OutlinedTextField(
                        value = config.gracePeriodMinutes.toString(),
                        onValueChange = {
                            val v = it.toIntOrNull() ?: 0
                            onConfigChanged(config.copy(gracePeriodMinutes = v))
                        },
                        label = { Text("Grace (m)") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.width(85.dp),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }
        }
    }
}
