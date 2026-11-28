package com.example.ui.screens.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StudentEntity
import com.example.util.StudentImportExportHelper

@Composable
fun ClassExportDialog(
    className: String,
    students: List<StudentEntity>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    var exportFormat by remember { mutableStateOf("CSV") } // "CSV" or "JSON"

    DisposableEffect(Unit) {
        onDispose {
            try {
                textToolbar.hide()
                focusManager.clearFocus(force = true)
            } catch (_: Throwable) {}
        }
    }

    val dismissCleanly: (() -> Unit) -> Unit = { action ->
        try {
            textToolbar.hide()
            focusManager.clearFocus(force = true)
        } catch (_: Throwable) {}
        action()
    }

    val exportContent by remember(exportFormat, students) {
        derivedStateOf {
            if (exportFormat == "CSV") {
                StudentImportExportHelper.exportToCsv(students)
            } else {
                StudentImportExportHelper.exportToJson(students)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { dismissCleanly(onDismiss) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Export: $className",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${students.size} RFID Student Records",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Export this class's RFID information separately for backup or promoting to subsequent classes:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = exportFormat == "CSV",
                        onClick = { exportFormat = "CSV" },
                        label = { Text("CSV Format (Excel/Sheets)") }
                    )
                    FilterChip(
                        selected = exportFormat == "JSON",
                        onClick = { exportFormat = "JSON" },
                        label = { Text("JSON Format") }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Preview box
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    color = Color(0xFF1E1E2E),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = exportContent,
                            color = Color(0xFFCDD6F4),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("$className Export", exportContent)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied $className data to clipboard!", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copy")
                }

                Button(
                    onClick = {
                        StudentImportExportHelper.shareExportData(
                            context = context,
                            title = "$className RFID Records",
                            content = exportContent,
                            isCsv = exportFormat == "CSV"
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share / Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissCleanly(onDismiss) }) {
                Text("Close")
            }
        }
    )
}

@Composable
fun PromoteClassDialog(
    sourceClass: String,
    students: List<StudentEntity>,
    onDismiss: () -> Unit,
    onConfirmPromotion: (List<String>, String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    var targetClass by remember { mutableStateOf("") }
    val selectedRfids = remember(students) {
        mutableStateListOf<String>().apply { addAll(students.map { it.rfid }) }
    }
    var selectAll by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                textToolbar.hide()
                focusManager.clearFocus(force = true)
            } catch (_: Throwable) {}
        }
    }

    val dismissCleanly: (() -> Unit) -> Unit = { action ->
        try {
            textToolbar.hide()
            focusManager.clearFocus(force = true)
        } catch (_: Throwable) {}
        action()
    }

    AlertDialog(
        onDismissRequest = { dismissCleanly(onDismiss) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Upgrade,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Promote Students: $sourceClass",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Update class name while keeping RFID UIDs unchanged",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = targetClass,
                    onValueChange = { targetClass = it },
                    label = { Text("Target Promoted Class Name *") },
                    placeholder = { Text("e.g. Grade 11-A, Next Level...") },
                    leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Reassurance Banner
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "RFID Card UIDs will remain identical. Only the class assignment will change to the new class.",
                            fontSize = 12.sp,
                            color = Color(0xFF1B5E20),
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Students (${selectedRfids.size}/${students.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            if (selectAll) {
                                selectedRfids.clear()
                                selectAll = false
                            } else {
                                selectedRfids.clear()
                                selectedRfids.addAll(students.map { it.rfid })
                                selectAll = true
                            }
                        }
                    ) {
                        Text(if (selectAll) "Deselect All" else "Select All")
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    LazyColumn(modifier = Modifier.padding(4.dp)) {
                        items(students) { student ->
                            val isChecked = selectedRfids.contains(student.rfid)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isChecked) selectedRfids.remove(student.rfid)
                                        else selectedRfids.add(student.rfid)
                                        selectAll = selectedRfids.size == students.size
                                    }
                                    .padding(vertical = 4.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedRfids.add(student.rfid)
                                        else selectedRfids.remove(student.rfid)
                                        selectAll = selectedRfids.size == students.size
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = student.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "RFID: ${student.rfid}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (targetClass.isNotBlank() && selectedRfids.isNotEmpty()) {
                        val targets = selectedRfids.toList()
                        val newClass = targetClass.trim()
                        dismissCleanly {
                            onConfirmPromotion(targets, newClass)
                        }
                    }
                },
                enabled = targetClass.isNotBlank() && selectedRfids.isNotEmpty(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Upgrade, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Promote (${selectedRfids.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissCleanly(onDismiss) }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ImportPromotedStudentsDialog(
    initialTargetClass: String = "",
    onDismiss: () -> Unit,
    onConfirmImport: (dataText: String, targetClass: String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    var targetClass by remember { mutableStateOf(initialTargetClass) }
    var inputData by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            try {
                textToolbar.hide()
                focusManager.clearFocus(force = true)
            } catch (_: Throwable) {}
        }
    }

    val dismissCleanly: (() -> Unit) -> Unit = { action ->
        try {
            textToolbar.hide()
            focusManager.clearFocus(force = true)
        } catch (_: Throwable) {}
        action()
    }

    val parsedList by remember(inputData) {
        derivedStateOf {
            StudentImportExportHelper.parseStudentData(inputData)
        }
    }

    AlertDialog(
        onDismissRequest = { dismissCleanly(onDismiss) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Import Promoted Students",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Import data & assign new class without altering RFIDs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = targetClass,
                    onValueChange = { targetClass = it },
                    label = { Text("Target Promoted Class Name *") },
                    placeholder = { Text("e.g. Grade 11-A") },
                    leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Paste Exported Data (CSV / JSON):",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row {
                        TextButton(
                            onClick = {
                                try {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                } catch (_: Throwable) {}
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = clipboard.primaryClip
                                if (clip != null && clip.itemCount > 0) {
                                    val text = clip.getItemAt(0).text?.toString() ?: ""
                                    if (text.isNotBlank()) {
                                        inputData = text
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paste", fontSize = 12.sp)
                        }

                        TextButton(
                            onClick = {
                                try {
                                    textToolbar.hide()
                                    focusManager.clearFocus(force = true)
                                } catch (_: Throwable) {}
                                inputData = """
                                    RFID,Name,ParentEmail
                                    04:A2:3B:1F,Alex Morgan,alex.parent@example.com
                                    04:C5:7D:9E,Sarah Connor,sarah.parent@example.com
                                    04:88:99:AA,David Miller,david.parent@example.com
                                """.trimIndent()
                            }
                        ) {
                            Text("Sample", fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = inputData,
                    onValueChange = { inputData = it },
                    placeholder = { Text("Paste exported CSV or JSON data here...") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    shape = RoundedCornerShape(12.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Status info
                if (parsedList.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "✓ Found ${parsedList.size} students ready to promote",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2E7D32),
                                fontSize = 13.sp
                            )
                            Text(
                                text = "All ${parsedList.size} students will be imported into ${if (targetClass.isNotBlank()) "'$targetClass'" else "[Target Class]"} with their original RFID Card UIDs preserved.",
                                color = Color(0xFF1B5E20),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                } else if (inputData.isNotBlank()) {
                    Text(
                        text = "⚠️ No valid records found yet. Check format (CSV: RFID, Name, ParentEmail).",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (targetClass.isNotBlank() && parsedList.isNotEmpty()) {
                        val text = inputData
                        val target = targetClass.trim()
                        dismissCleanly {
                            onConfirmImport(text, target)
                        }
                    }
                },
                enabled = targetClass.isNotBlank() && parsedList.isNotEmpty(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Confirm & Promote (${parsedList.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissCleanly(onDismiss) }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun PromoteSingleStudentDialog(
    student: StudentEntity,
    onDismiss: () -> Unit,
    onConfirm: (newClass: String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current
    var newClass by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            try {
                textToolbar.hide()
                focusManager.clearFocus(force = true)
            } catch (_: Throwable) {}
        }
    }

    val dismissCleanly: (() -> Unit) -> Unit = { action ->
        try {
            textToolbar.hide()
            focusManager.clearFocus(force = true)
        } catch (_: Throwable) {}
        action()
    }

    AlertDialog(
        onDismissRequest = { dismissCleanly(onDismiss) },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Upgrade, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Promote Student", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    text = student.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Current Class: ${student.studentClass}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = Color(0xFFEDE7F6),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "RFID UID: ${student.rfid} (will stay unchanged)",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF512DA8),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = newClass,
                    onValueChange = { newClass = it },
                    label = { Text("New / Promoted Class *") },
                    placeholder = { Text("e.g. Grade 11-A") },
                    leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newClass.isNotBlank()) {
                        val target = newClass.trim()
                        dismissCleanly {
                            onConfirm(target)
                        }
                    }
                },
                enabled = newClass.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Promote Student")
            }
        },
        dismissButton = {
            TextButton(onClick = { dismissCleanly(onDismiss) }) {
                Text("Cancel")
            }
        }
    )
}
