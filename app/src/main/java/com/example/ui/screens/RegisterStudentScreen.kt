package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StudentEntity
import com.example.ui.MainViewModel
import com.example.ui.screens.components.ClassExportDialog
import com.example.ui.screens.components.ClassSectionCard
import com.example.ui.screens.components.EditStudentDialog
import com.example.ui.screens.components.ImportPromotedStudentsDialog
import com.example.ui.screens.components.PromoteClassDialog
import com.example.ui.screens.components.PromoteSingleStudentDialog

@Composable
fun RegisterStudentScreen(viewModel: MainViewModel) {
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current

    val regName by viewModel.regName.collectAsState()
    val regClass by viewModel.regClass.collectAsState()
    val regRfid by viewModel.regRfid.collectAsState()
    val regParentEmail by viewModel.regParentEmail.collectAsState()
    val regParentPhone by viewModel.regParentPhone.collectAsState()
    val regErrorMsg by viewModel.regErrorMsg.collectAsState()

    val students by viewModel.studentsList.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val unsyncedStudents by viewModel.unsyncedStudentsCount.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    var showEnrollForm by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Dialog States
    var exportDialogClass by remember { mutableStateOf<Pair<String, List<StudentEntity>>?>(null) }
    var promoteDialogClass by remember { mutableStateOf<Pair<String, List<StudentEntity>>?>(null) }
    var importDialogTargetClass by remember { mutableStateOf<String?>(null) }
    var promoteSingleStudentTarget by remember { mutableStateOf<StudentEntity?>(null) }

    // Group students by class
    val classGroups by remember(students, searchQuery) {
        derivedStateOf {
            val filtered = if (searchQuery.isBlank()) {
                students
            } else {
                students.filter {
                    it.name.contains(searchQuery, ignoreCase = true) ||
                            it.studentClass.contains(searchQuery, ignoreCase = true) ||
                            it.rfid.contains(searchQuery, ignoreCase = true)
                }
            }
            filtered.groupBy { it.studentClass.trim() }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        item {
            Text(
                text = "Register & Class Manager",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Separate class sections, RFID storage, export and student promotion",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Action toolbar: [Enroll New Card] and [Import Promoted Students]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        showEnrollForm = !showEnrollForm
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showEnrollForm) MaterialTheme.colorScheme.secondary else Color(0xFF6750A4)
                    )
                ) {
                    Icon(
                        imageVector = if (showEnrollForm) Icons.Default.ExpandLess else Icons.Default.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (showEnrollForm) "Hide Form" else "Enroll Card")
                }

                FilledTonalButton(
                    onClick = {
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        importDialogTargetClass = ""
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Promoted")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sync & Connectivity Banner (Persistent Local Storage + Realtime Google Sheets Mirror)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        !isOnline -> Color(0xFFFFF3E0)
                        unsyncedStudents > 0 -> Color(0xFFEDE7F6)
                        else -> Color(0xFFE8F5E9)
                    }
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(
                                        when {
                                            !isOnline -> Color(0xFFE65100)
                                            unsyncedStudents > 0 -> Color(0xFF6750A4)
                                            else -> Color(0xFF2E7D32)
                                        },
                                        CircleShape
                                    )
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = when {
                                        !isOnline -> "Offline Local Storage Active (${students.size} Students)"
                                        unsyncedStudents > 0 -> "$unsyncedStudents Queued • ${students.size} Local Students"
                                        else -> "Sheets Mirrored & Saved Locally (${students.size} Students)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        !isOnline -> Color(0xFFE65100)
                                        unsyncedStudents > 0 -> Color(0xFF6750A4)
                                        else -> Color(0xFF2E7D32)
                                    }
                                )
                                Text(
                                    text = when {
                                        !isOnline -> "Permanent Room DB backup ensures zero data loss while offline"
                                        unsyncedStudents > 0 -> if (isSyncing) "Syncing with Google Sheets..." else "Tap Sync to upload new cards and mirror sheet additions/deletions"
                                        else -> "Local database exactly matches Google Sheets (auto-mirrored on connect)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (isOnline) {
                            TextButton(
                                onClick = { viewModel.syncNow() },
                                enabled = !isSyncing
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Syncing...", fontSize = 12.sp)
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sync Sheets", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        // Enrollment Form (Collapsible / Expandable)
        item {
            AnimatedVisibility(visible = showEnrollForm) {
                Column {
                    // NFC Tap Auto-Fill Instruction Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEADDFF))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF21005D), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Nfc,
                                    contentDescription = "NFC Reader",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "NFC Auto-Fill Active",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF21005D)
                                )
                                Text(
                                    text = "Tap RFID card on back of phone to automatically fill Tag ID",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF21005D).copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "Student Credentials Form",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = regName,
                                onValueChange = { viewModel.regName.value = it },
                                label = { Text("Student Full Name *") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = regClass,
                                onValueChange = { viewModel.regClass.value = it },
                                label = { Text("Class / Grade (e.g. Grade 10-A) *") },
                                leadingIcon = { Icon(Icons.Default.Class, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = regRfid,
                                onValueChange = { viewModel.regRfid.value = it.uppercase() },
                                label = { Text("Card RFID Tag ID *") },
                                placeholder = { Text("Tap card to scan ID...") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Badge,
                                        contentDescription = null,
                                        tint = Color(0xFF6750A4)
                                    )
                                },
                                trailingIcon = {
                                    if (regRfid.isNotBlank()) {
                                        IconButton(onClick = { viewModel.regRfid.value = "" }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Clear RFID")
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Nfc,
                                            contentDescription = "Scan Card",
                                            tint = Color(0xFF6750A4)
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )

                            // Card Simulator Helper Chip
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (regRfid.isNotBlank()) "✓ Scanned ID: $regRfid" else "Hold card to back reader to auto-fill",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (regRfid.isNotBlank()) Color(0xFF2E7D32) else MaterialTheme.colorScheme.outline,
                                    fontWeight = FontWeight.Bold
                                )

                                OutlinedButton(
                                    onClick = {
                                        val simulatedRfid = "CARD-${(100..999).random()}"
                                        viewModel.handleRfidTap(simulatedRfid)
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Simulate Tap", fontSize = 11.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = regParentEmail,
                                onValueChange = { viewModel.regParentEmail.value = it },
                                label = { Text("Parent Email Address *") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = regParentPhone,
                                onValueChange = { viewModel.regParentPhone.value = it },
                                label = { Text("Parent Phone Number (for SMS) *") },
                                placeholder = { Text("+1234567890") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Phone,
                                        contentDescription = null,
                                        tint = Color(0xFF1976D2)
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )

                            if (regErrorMsg.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = regErrorMsg,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    try {
                                        textToolbar.hide()
                                        focusManager.clearFocus(force = true)
                                    } catch (_: Throwable) {}
                                    viewModel.registerStudent()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4))
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Register Student Card")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }

        // Search and Stats Overview
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Class Directories (${classGroups.size} Classes)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${students.size} enrolled students organized by class",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                if (students.isNotEmpty()) {
                    Surface(
                        color = Color(0xFFEDE7F6),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${students.size} RFID Cards",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6750A4),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (students.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter by student name, class, or RFID...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Search
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        // Empty State
        if (students.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color(0xFFEDE7F6), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = null,
                                tint = Color(0xFF6750A4),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Classes or Students Registered",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Enroll new cards with NFC or import promoted class rosters to organize students by class.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    try {
                                        textToolbar.hide()
                                        focusManager.clearFocus(force = true)
                                    } catch (_: Throwable) {}
                                    showEnrollForm = true
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Enroll First Card")
                            }
                            OutlinedButton(
                                onClick = {
                                    try {
                                        textToolbar.hide()
                                        focusManager.clearFocus(force = true)
                                    } catch (_: Throwable) {}
                                    importDialogTargetClass = ""
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Import Roster")
                            }
                        }
                    }
                }
            }
        } else if (classGroups.isEmpty()) {
            item {
                Text(
                    text = "No classes match '$searchQuery'",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            // Render each class in a separate section
            items(classGroups.keys.toList()) { className ->
                val studentsInClass = classGroups[className] ?: emptyList()
                ClassSectionCard(
                    className = className,
                    students = studentsInClass,
                    onExportClass = {
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        exportDialogClass = Pair(className, studentsInClass)
                    },
                    onPromoteClass = {
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        promoteDialogClass = Pair(className, studentsInClass)
                    },
                    onImportIntoClass = {
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        importDialogTargetClass = className
                    },
                    onPromoteSingleStudent = { student ->
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        promoteSingleStudentTarget = student
                    },
                    onEditStudent = { student ->
                        try {
                            textToolbar.hide()
                            focusManager.clearFocus(force = true)
                        } catch (_: Throwable) {}
                        viewModel.startEditingStudent(student)
                    },
                    onDeleteStudent = { rfid ->
                        viewModel.deleteStudent(rfid)
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Edit Student Dialog (Name, Class, Parent Email, Parent Phone)
    EditStudentDialog(viewModel = viewModel)

    // Export Data Dialog for Class
    exportDialogClass?.let { (className, classStudents) ->
        ClassExportDialog(
            className = className,
            students = classStudents,
            onDismiss = { exportDialogClass = null }
        )
    }

    // Promote Class Dialog
    promoteDialogClass?.let { (sourceClass, classStudents) ->
        PromoteClassDialog(
            sourceClass = sourceClass,
            students = classStudents,
            onDismiss = { promoteDialogClass = null },
            onConfirmPromotion = { selectedRfids, targetClass ->
                viewModel.promoteStudents(selectedRfids, targetClass)
                promoteDialogClass = null
            }
        )
    }

    // Universal / Class-specific Import Promoted Students Dialog
    importDialogTargetClass?.let { initialTarget ->
        ImportPromotedStudentsDialog(
            initialTargetClass = initialTarget,
            onDismiss = { importDialogTargetClass = null },
            onConfirmImport = { dataText, targetClass ->
                viewModel.importPromotedStudents(dataText, targetClass) { success, _ ->
                    if (success) {
                        importDialogTargetClass = null
                    }
                }
            }
        )
    }

    // Promote Single Student Dialog
    promoteSingleStudentTarget?.let { student ->
        PromoteSingleStudentDialog(
            student = student,
            onDismiss = { promoteSingleStudentTarget = null },
            onConfirm = { newClass ->
                viewModel.promoteStudent(student.rfid, newClass)
                promoteSingleStudentTarget = null
            }
        )
    }
}
