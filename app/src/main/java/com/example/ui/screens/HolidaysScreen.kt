package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Today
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SpecialDayEntity
import com.example.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Calendar day representation compatible with all Android API levels.
 */
data class CalendarDay(
    val year: Int,
    val month: Int, // 0..11
    val dayOfMonth: Int
) : Comparable<CalendarDay> {
    val dateString: String
        get() = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)

    fun toCalendar(): Calendar {
        val cal = Calendar.getInstance()
        cal.set(year, month, dayOfMonth, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    val dayOfWeek: Int
        get() = toCalendar().get(Calendar.DAY_OF_WEEK) // 1 = Sunday, 7 = Saturday

    val isWeekend: Boolean
        get() = dayOfWeek == Calendar.SUNDAY || dayOfWeek == Calendar.SATURDAY

    fun plusDays(days: Int): CalendarDay {
        val cal = toCalendar()
        cal.add(Calendar.DAY_OF_MONTH, days)
        return fromCalendar(cal)
    }

    fun minusDays(days: Int): CalendarDay {
        return plusDays(-days)
    }

    override fun compareTo(other: CalendarDay): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return dayOfMonth.compareTo(other.dayOfMonth)
    }

    companion object {
        fun fromCalendar(cal: Calendar): CalendarDay {
            return CalendarDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun today(): CalendarDay {
            return fromCalendar(Calendar.getInstance())
        }

        fun fromDateString(str: String): CalendarDay? {
            return try {
                val parts = str.trim().split("-")
                if (parts.size == 3) {
                    CalendarDay(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
                } else null
            } catch (e: Exception) {
                null
            }
        }
    }
}

/**
 * Computes all dates inclusively between start and end.
 */
private fun getDaysInRange(start: CalendarDay, end: CalendarDay): List<CalendarDay> {
    val list = mutableListOf<CalendarDay>()
    val s = minOf(start, end)
    val e = maxOf(start, end)

    val currentCal = s.toCalendar()
    val endCal = e.toCalendar()

    while (!currentCal.after(endCal)) {
        list.add(CalendarDay.fromCalendar(currentCal))
        currentCal.add(Calendar.DAY_OF_MONTH, 1)
    }
    return list
}

private fun formatMonthYear(year: Int, month: Int): String {
    val cal = Calendar.getInstance()
    cal.set(year, month, 1)
    return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
}

private fun formatDayMonth(day: CalendarDay): String {
    val cal = day.toCalendar()
    return SimpleDateFormat("d MMM", Locale.getDefault()).format(cal.time)
}

private fun formatFullDate(day: CalendarDay): String {
    val cal = day.toCalendar()
    return SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(cal.time)
}

@Composable
fun HolidaysScreen(viewModel: MainViewModel) {
    val specialDays by viewModel.specialDays.collectAsState()

    // Map of existing registered holidays by date string
    val specialDaysMap = remember(specialDays) {
        specialDays.associateBy { it.date }
    }

    val today = remember { CalendarDay.today() }

    // Displayed Month navigation
    var currentYear by remember { mutableStateOf(today.year) }
    var currentMonth by remember { mutableStateOf(today.month) }

    // Pending selection state
    var selectedDays by remember { mutableStateOf<Set<CalendarDay>>(emptySet()) }
    var rangeStartAnchor by remember { mutableStateOf<CalendarDay?>(null) }
    var selectionMode by remember { mutableStateOf("INTERVAL") } // "INTERVAL" or "SINGLE"
    var selectedType by remember { mutableStateOf("HOLIDAY") } // "HOLIDAY" or "VACANCY"

    // Dialog & Inspection States
    var showApplyDialog by remember { mutableStateOf(false) }
    var inspectingDay by remember { mutableStateOf<Pair<CalendarDay, SpecialDayEntity>?>(null) }
    var holidayTitleInput by remember { mutableStateOf("") }
    var listFilter by remember { mutableStateOf("ALL") }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Holidays & Vacations, 1 = Class Days & Timetables

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF9FAFB))
    ) {
        // Top Drag Handle Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFD1D5DB))
            )
        }

        // Screen Title and Dynamic Subtitle
        Text(
            text = if (activeTab == 0) "Holidays & Vacations Calendar" else "Class Days & Study Timetable",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF111827),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Text(
            text = if (activeTab == 0)
                "Select days to suspend absent notifications (Email/SMS) & exclude from manifest"
            else
                "Configure weekly study days, start/going home times, and guard non-study days as weekends per class",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF6B7280),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Top Segmented Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFE5E7EB))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val isTab0 = activeTab == 0
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isTab0) Color.White else Color.Transparent)
                    .clickable { activeTab = 0 }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = if (isTab0) Color(0xFF111827) else Color(0xFF6B7280),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "School Holidays",
                        fontSize = 12.sp,
                        fontWeight = if (isTab0) FontWeight.Bold else FontWeight.Medium,
                        color = if (isTab0) Color(0xFF111827) else Color(0xFF6B7280)
                    )
                }
            }

            val isTab1 = activeTab == 1
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isTab1) Color.White else Color.Transparent)
                    .clickable { activeTab = 1 }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = if (isTab1) Color(0xFF1D4ED8) else Color(0xFF6B7280),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Class Days & Schedule",
                        fontSize = 12.sp,
                        fontWeight = if (isTab1) FontWeight.Bold else FontWeight.Medium,
                        color = if (isTab1) Color(0xFF1D4ED8) else Color(0xFF6B7280)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeTab == 0) {
            // Main Scrollable Area for School Holidays Calendar
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                item {
                    // Legend Row (matching the image with soft pastel circle dots)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendItem(dotColor = Color(0xFF81C784), label = "Holiday")
                    Spacer(modifier = Modifier.width(16.dp))
                    LegendItem(dotColor = Color(0xFFFFD54F), label = "Vacation")
                    Spacer(modifier = Modifier.width(16.dp))
                    LegendItem(dotColor = Color(0xFFF48FB1), label = "Weekend")
                    Spacer(modifier = Modifier.width(16.dp))
                    LegendItem(dotColor = Color(0xFF111827), label = "Selected")
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Top Pill Container Row (matching modern calendar pill styling)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Pill: Date Range Display
                    val rangeText = remember(selectedDays) {
                        if (selectedDays.isEmpty()) {
                            "Select dates"
                        } else if (selectedDays.size == 1) {
                            formatDayMonth(selectedDays.first())
                        } else {
                            val sorted = selectedDays.sorted()
                            val first = sorted.first()
                            val last = sorted.last()
                            val allContiguous = getDaysInRange(first, last).toSet() == selectedDays
                            if (allContiguous) {
                                "${formatDayMonth(first)} → ${formatDayMonth(last)}"
                            } else {
                                "${formatDayMonth(first)} → ${formatDayMonth(last)} (${selectedDays.size}d)"
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = if (selectedDays.isNotEmpty()) 1.5.dp else 1.dp,
                                color = if (selectedDays.isNotEmpty()) Color(0xFF111827) else Color(0xFFE5E7EB),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .background(Color.White)
                            .clickable {
                                if (selectedDays.isNotEmpty()) {
                                    showApplyDialog = true
                                }
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = if (selectedDays.isNotEmpty()) Color(0xFF111827) else Color(0xFF9CA3AF),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = rangeText,
                                fontSize = 12.sp,
                                fontWeight = if (selectedDays.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selectedDays.isNotEmpty()) Color(0xFF111827) else Color(0xFF9CA3AF),
                                maxLines = 1
                            )
                        }
                    }

                    // Middle Pill: Mode Selector (Interval / Single)
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(22.dp))
                            .background(if (selectionMode == "INTERVAL") Color(0xFFF3F4F6) else Color.White)
                            .clickable {
                                selectionMode = if (selectionMode == "INTERVAL") "SINGLE" else "INTERVAL"
                                rangeStartAnchor = null
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (selectionMode == "INTERVAL") Icons.Default.Today else Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = Color(0xFF111827),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (selectionMode == "INTERVAL") "Interval" else "Single",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF111827),
                                maxLines = 1
                            )
                        }
                    }

                    // Right Pill: Type Selector (Holiday / Vacation)
                    Box(
                        modifier = Modifier
                            .weight(0.95f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(22.dp))
                            .background(if (selectedType == "HOLIDAY") Color(0xFFE8F5E9) else Color(0xFFFFF8E1))
                            .clickable {
                                selectedType = if (selectedType == "HOLIDAY") "VACANCY" else "HOLIDAY"
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedType == "HOLIDAY") Icons.Default.EventBusy else Icons.Default.BeachAccess,
                                contentDescription = null,
                                tint = if (selectedType == "HOLIDAY") Color(0xFF2E7D32) else Color(0xFFB45309),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (selectedType == "HOLIDAY") "Holiday" else "Vacation",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedType == "HOLIDAY") Color(0xFF2E7D32) else Color(0xFFB45309),
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Calendar Container Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // Month Header with previous and next navigation arrows
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentMonth == 0) {
                                        currentMonth = 11
                                        currentYear -= 1
                                    } else {
                                        currentMonth -= 1
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous Month",
                                    tint = Color(0xFF374151)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = formatMonthYear(currentYear, currentMonth),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF111827)
                                )
                                if (currentYear != today.year || currentMonth != today.month) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFF3F4F6))
                                            .clickable {
                                                currentYear = today.year
                                                currentMonth = today.month
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("Today", fontSize = 10.sp, color = Color(0xFF4B5563))
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (currentMonth == 11) {
                                        currentMonth = 0
                                        currentYear += 1
                                    } else {
                                        currentMonth += 1
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Next Month",
                                    tint = Color(0xFF374151)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Weekday labels: S M T W T F S
                        val weekdays = listOf("S", "M", "T", "W", "T", "F", "S")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            weekdays.forEachIndexed { idx, label ->
                                Text(
                                    text = label,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (idx == 0 || idx == 6) Color(0xFF9CA3AF) else Color(0xFF4B5563)
                                )
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            thickness = 0.5.dp,
                            color = Color(0xFFF3F4F6)
                        )

                        // Calendar Grid Days
                        val calendarDays = remember(currentYear, currentMonth) {
                            buildMonthGrid(currentYear, currentMonth)
                        }

                        // Chunk into 7-day rows
                        val weeks = remember(calendarDays) {
                            calendarDays.chunked(7)
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            weeks.forEach { week ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    week.forEachIndexed { colIdx, day ->
                                        if (day == null) {
                                            Spacer(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                            )
                                        } else {
                                            val isSelected = selectedDays.contains(day)
                                            val establishedSpecialDay = specialDaysMap[day.dateString]

                                            // Connection calculations for visual range band
                                            val prevDaySelected = selectedDays.contains(day.minusDays(1))
                                            val nextDaySelected = selectedDays.contains(day.plusDays(1))

                                            val hasLeft = colIdx > 0 && prevDaySelected
                                            val hasRight = colIdx < 6 && nextDaySelected
                                            val isMiddleDay = prevDaySelected && nextDaySelected

                                            CalendarDayCell(
                                                day = day,
                                                isSelected = isSelected,
                                                hasLeft = hasLeft,
                                                hasRight = hasRight,
                                                isMiddleDay = isMiddleDay,
                                                isToday = day == today,
                                                establishedSpecialDay = establishedSpecialDay,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    if (establishedSpecialDay != null) {
                                                        // Tap on already established holiday -> inspect / remove day
                                                        inspectingDay = Pair(day, establishedSpecialDay)
                                                    } else if (isSelected) {
                                                        // Tapping an already selected day REMOVES it from the selection
                                                        // (Supports removing one day from an interval during the process)
                                                        selectedDays = selectedDays - day
                                                        if (rangeStartAnchor == day) {
                                                            rangeStartAnchor = null
                                                        }
                                                    } else {
                                                        // Adding day: check current selection mode
                                                        if (selectionMode == "SINGLE") {
                                                            selectedDays = selectedDays + day
                                                        } else {
                                                            // INTERVAL MODE
                                                            if (rangeStartAnchor == null) {
                                                                rangeStartAnchor = day
                                                                selectedDays = selectedDays + day
                                                            } else {
                                                                // Range addition from anchor to tapped day
                                                                val start = minOf(rangeStartAnchor!!, day)
                                                                val end = maxOf(rangeStartAnchor!!, day)
                                                                val range = getDaysInRange(start, end)
                                                                selectedDays = selectedDays + range
                                                                rangeStartAnchor = null
                                                            }
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Quick selection hint based on current mode
                        Text(
                            text = if (selectionMode == "INTERVAL") {
                                "Interval Mode: Tap start day then end day to select range. Tap any day inside to remove it."
                            } else {
                                "Single Mode: Tap individual days to select or deselect them. Switch to Interval for bulk ranges."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = Color(0xFF6B7280),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Established Holidays Section Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Established Off Days (${specialDays.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = listFilter == "ALL",
                            onClick = { listFilter = "ALL" },
                            label = { Text("All", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF111827),
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = listFilter == "HOLIDAY",
                            onClick = { listFilter = "HOLIDAY" },
                            label = { Text("Holidays", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF2E7D32),
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = listFilter == "VACANCY",
                            onClick = { listFilter = "VACANCY" },
                            label = { Text("Vacation", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFB45309),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // List of Established Holidays
            val filteredSpecialDays = specialDays.filter {
                if (listFilter == "ALL") true else it.type == listFilter
            }

            if (filteredSpecialDays.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventAvailable,
                                contentDescription = null,
                                tint = Color(0xFF9CA3AF),
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (specialDays.isEmpty()) "No custom holidays or vacations registered yet." else "No items match current filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF6B7280)
                            )
                            Text(
                                text = "Select dates on the calendar above and click Apply to add.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9CA3AF)
                            )
                        }
                    }
                }
            } else {
                items(filteredSpecialDays) { day ->
                    EstablishedDayListItem(
                        day = day,
                        onDeleteSingle = { viewModel.deleteHoliday(day.date) },
                        onDeleteSeries = {
                            // Find all days with the same title and delete in batch
                            val matchingDates = specialDays.filter { it.title == day.title }.map { it.date }
                            viewModel.deleteHolidays(matchingDates)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Bottom Action Bar (Fixed at bottom matching user UI: "Reset" on left, "Apply" on right)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Reset Text Button
                TextButton(
                    onClick = {
                        selectedDays = emptySet()
                        rangeStartAnchor = null
                    },
                    enabled = selectedDays.isNotEmpty()
                ) {
                    Text(
                        text = "Reset",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selectedDays.isNotEmpty()) Color(0xFF4B5563) else Color(0xFFD1D5DB)
                    )
                }

                // Right: Apply Button (Solid Black Pill like screenshot)
                Button(
                    onClick = {
                        if (selectedDays.isNotEmpty()) {
                            showApplyDialog = true
                        }
                    },
                    enabled = selectedDays.isNotEmpty(),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF111827),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFFE5E7EB),
                        disabledContentColor = Color(0xFF9CA3AF)
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = if (selectedDays.isEmpty()) "Apply" else "Apply (${selectedDays.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
        } else {
            // Tab 1: Class Days & Timetables Panel
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                item {
                    com.example.ui.screens.components.ClassDaysSchedulePanel(
                        viewModel = viewModel,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // Apply / Save Dialog
    if (showApplyDialog && selectedDays.isNotEmpty()) {
        val sortedDates = remember(selectedDays) { selectedDays.sorted().map { it.dateString } }

        AlertDialog(
            onDismissRequest = { showApplyDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (selectedType == "HOLIDAY") Icons.Default.EventBusy else Icons.Default.BeachAccess,
                        contentDescription = null,
                        tint = if (selectedType == "HOLIDAY") Color(0xFF2E7D32) else Color(0xFFB45309)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Mark ${selectedDays.size} Day(s) as Off",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "These dates will suppress parent absent notifications and won't be counted as school days in attendance manifests.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF4B5563)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Selected dates preview
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F4F6))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Selected Dates (${sortedDates.size}):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF374151)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val displayPreview = if (sortedDates.size <= 5) {
                                sortedDates.joinToString(", ")
                            } else {
                                "${sortedDates.take(4).joinToString(", ")} ... and ${sortedDates.size - 4} more (${sortedDates.last()})"
                            }
                            Text(
                                text = displayPreview,
                                fontSize = 11.sp,
                                color = Color(0xFF6B7280)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Type Selector
                    Text("Type:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedType == "HOLIDAY",
                            onClick = { selectedType = "HOLIDAY" },
                            label = { Text("Holiday") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFE8F5E9),
                                selectedLabelColor = Color(0xFF2E7D32)
                            )
                        )
                        FilterChip(
                            selected = selectedType == "VACANCY",
                            onClick = { selectedType = "VACANCY" },
                            label = { Text("Vacation / Recess") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFFFF8E1),
                                selectedLabelColor = Color(0xFFB45309)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Title Input
                    OutlinedTextField(
                        value = holidayTitleInput,
                        onValueChange = { holidayTitleInput = it },
                        label = { Text("Title (e.g. Winter Break, National Day)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Preset title chips for fast 1-tap naming
                    Text("Quick Presets:", fontSize = 11.sp, color = Color(0xFF6B7280))
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val presets = listOf(
                            "Winter Break",
                            "Spring Vacation",
                            "Summer Recess",
                            "National Holiday",
                            "Teacher Training",
                            "Mid-Term Break",
                            "Public Holiday"
                        )
                        items(presets) { preset ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFE5E7EB))
                                    .clickable { holidayTitleInput = preset }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(preset, fontSize = 11.sp, color = Color(0xFF1F2937))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = if (holidayTitleInput.isBlank()) {
                            if (selectedType == "VACANCY") "School Vacation" else "School Holiday"
                        } else {
                            holidayTitleInput.trim()
                        }
                        viewModel.addHolidays(sortedDates, title, selectedType)
                        selectedDays = emptySet()
                        rangeStartAnchor = null
                        holidayTitleInput = ""
                        showApplyDialog = false
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827))
                ) {
                    Text("Save Off Days (${sortedDates.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showApplyDialog = false }) {
                    Text("Cancel", color = Color(0xFF6B7280))
                }
            }
        )
    }

    // Inspect Existing Holiday Dialog (allows removing single day or entire period)
    inspectingDay?.let { (day, entity) ->
        val sameSeriesDays = specialDays.filter { it.title.equals(entity.title, ignoreCase = true) }

        AlertDialog(
            onDismissRequest = { inspectingDay = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (entity.type == "HOLIDAY") Icons.Default.EventBusy else Icons.Default.BeachAccess,
                        contentDescription = null,
                        tint = if (entity.type == "HOLIDAY") Color(0xFF2E7D32) else Color(0xFFB45309)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = entity.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Date: ${formatFullDate(day)}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color(0xFF111827)
                    )
                    Text(
                        text = "Type: ${if (entity.type == "HOLIDAY") "Holiday" else "Vacation"}",
                        fontSize = 12.sp,
                        color = if (entity.type == "HOLIDAY") Color(0xFF2E7D32) else Color(0xFFB45309),
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "This day is registered as a non-school day. Student absences on this date will not send alerts to parents.",
                        fontSize = 12.sp,
                        color = Color(0xFF4B5563)
                    )

                    if (sameSeriesDays.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Part of '${entity.title}' (${sameSeriesDays.size} days total). You can remove just this single date, or the entire series.",
                            fontSize = 11.sp,
                            color = Color(0xFF6B7280)
                        )
                    }
                }
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    // Remove This Single Day Button
                    Button(
                        onClick = {
                            viewModel.deleteHoliday(entity.date)
                            inspectingDay = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove This Single Day (${day.dayOfMonth} ${SimpleDateFormat("MMM", Locale.getDefault()).format(day.toCalendar().time)})")
                    }

                    if (sameSeriesDays.size > 1) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                viewModel.deleteHolidays(sameSeriesDays.map { it.date })
                                inspectingDay = null
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Remove Entire Series (${sameSeriesDays.size} days)", color = MaterialTheme.colorScheme.error)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = { inspectingDay = null }) {
                        Text("Keep / Close", color = Color(0xFF4B5563))
                    }
                }
            }
        )
    }
}

/**
 * Builds the 7-column calendar grid for a given year and month (0..11).
 * Places null for leading empty cells before day 1.
 */
private fun buildMonthGrid(year: Int, month: Int): List<CalendarDay?> {
    val cal = Calendar.getInstance()
    cal.set(year, month, 1)
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1 = Sunday, 7 = Saturday
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val list = mutableListOf<CalendarDay?>()

    // Leading empty slots (Sunday is column 0)
    val leadingEmpty = firstDayOfWeek - Calendar.SUNDAY
    for (i in 0 until leadingEmpty) {
        list.add(null)
    }

    // Month days
    for (d in 1..daysInMonth) {
        list.add(CalendarDay(year, month, d))
    }

    // Trailing empty slots to make rows complete multiples of 7
    while (list.size % 7 != 0) {
        list.add(null)
    }

    return list
}

/**
 * Individual Calendar Day Cell rendered according to the visual screenshot.
 */
@Composable
private fun CalendarDayCell(
    day: CalendarDay,
    isSelected: Boolean,
    hasLeft: Boolean,
    hasRight: Boolean,
    isMiddleDay: Boolean,
    isToday: Boolean,
    establishedSpecialDay: SpecialDayEntity?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(vertical = 2.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Continuous range connector band (matching screenshot)
        if (isSelected) {
            val bandColor = Color(0xFFE5E7EB) // Soft gray band
            if (hasLeft) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(36.dp)
                        .align(Alignment.CenterStart)
                        .background(bandColor)
                )
            }
            if (hasRight) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(36.dp)
                        .align(Alignment.CenterEnd)
                        .background(bandColor)
                )
            }
        }

        // Center Day Element
        when {
            isSelected -> {
                // Selected Day
                if (isMiddleDay) {
                    // Middle day in a continuous interval (shows gray band with dark text like screenshot)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFFE5E7EB)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${day.dayOfMonth}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111827)
                        )
                    }
                } else {
                    // Endpoint or single selected day: Solid Black Circle with White Text (exact screenshot look)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF111827)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${day.dayOfMonth}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
            establishedSpecialDay != null -> {
                // Established Holiday / Vacation
                val isHoliday = establishedSpecialDay.type == "HOLIDAY"
                val bgColor = if (isHoliday) Color(0xFFD1FAE5) else Color(0xFFFEF3C7) // Pastel mint or pastel amber
                val textColor = if (isHoliday) Color(0xFF065F46) else Color(0xFF92400E)

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "${day.dayOfMonth}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor
                        )
                        // Tiny dot
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(textColor)
                        )
                    }
                }
            }
            day.isWeekend -> {
                // Weekend Days (Saturdays and Sundays have soft pastel pink badges in the screenshot)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFE4E6)), // Pastel Rose/Pink
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${day.dayOfMonth}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF9F1239)
                    )
                }
            }
            isToday -> {
                // Current Day (subtle border)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color(0xFF111827), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${day.dayOfMonth}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                }
            }
            else -> {
                // Normal standard day
                Text(
                    text = "${day.dayOfMonth}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF1F2937)
                )
            }
        }
    }
}

/**
 * Small Legend Item with colored circle
 */
@Composable
private fun LegendItem(dotColor: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color(0xFF4B5563),
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Established Day List Item for the management list
 */
@Composable
private fun EstablishedDayListItem(
    day: SpecialDayEntity,
    onDeleteSingle: () -> Unit,
    onDeleteSeries: () -> Unit
) {
    val isHoliday = day.type == "HOLIDAY"
    val badgeBg = if (isHoliday) Color(0xFFD1FAE5) else Color(0xFFFEF3C7)
    val badgeText = if (isHoliday) Color(0xFF065F46) else Color(0xFF92400E)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Type Icon badge
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isHoliday) Icons.Default.EventBusy else Icons.Default.BeachAccess,
                        contentDescription = null,
                        tint = badgeText,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column {
                    Text(
                        text = day.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = day.date,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            color = Color(0xFF6B7280)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (isHoliday) "Holiday" else "Vacation",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeText
                            )
                        }
                    }
                }
            }

            // Quick Delete Button for this single date
            IconButton(onClick = onDeleteSingle) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Single Day",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
