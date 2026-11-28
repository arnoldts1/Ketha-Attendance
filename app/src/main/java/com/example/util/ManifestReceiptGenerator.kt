package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.local.StudentAttendanceHistory
import com.example.ui.DailyManifestState
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ManifestValuation(
    val attendanceRate: Double,
    val punctualityRate: Double,
    val grade: String,
    val gradeDescription: String,
    val onTimeCount: Int
)

object ManifestReceiptGenerator {

    // Standard 48mm thermal paper print area at 203 DPI = 384 dots (pixels)
    const val THERMAL_WIDTH_PX = 384
    // Standard ESC/POS character width for 48mm paper (Font A: 12x24 dots = 32 chars)
    const val CHARS_PER_LINE = 32

    fun calculateValuation(manifest: DailyManifestState): ManifestValuation {
        val total = manifest.totalStudents
        val present = manifest.attendedCount
        val late = manifest.lateCount
        val onTime = (present - late).coerceAtLeast(0)

        if (manifest.isHolidayOrWeekend && present == 0) {
            return ManifestValuation(
                attendanceRate = 100.0,
                punctualityRate = 100.0,
                grade = "OFF-DAY",
                gradeDescription = "Scheduled Holiday or Weekend Off-Day",
                onTimeCount = 0
            )
        }

        val attendanceRate = if (total > 0) (present.toDouble() / total.toDouble() * 100.0) else 0.0
        val punctualityRate = if (present > 0) (onTime.toDouble() / present.toDouble() * 100.0) else 100.0

        val (grade, desc) = when {
            total == 0 -> "NO DATA" to "No students registered"
            attendanceRate >= 95.0 -> "EXCELLENT (A+)" to "Outstanding Attendance"
            attendanceRate >= 85.0 -> "GOOD (B)" to "Normal Standard Operation"
            attendanceRate >= 70.0 -> "SATISFACTORY (C)" to "Attendance Follow-up Advised"
            else -> "CRITICAL (D)" to "High Absenteeism Alert"
        }

        return ManifestValuation(
            attendanceRate = attendanceRate,
            punctualityRate = punctualityRate,
            grade = grade,
            gradeDescription = desc,
            onTimeCount = onTime
        )
    }

    /**
     * Formats receipt as plain text formatted strictly for 32 columns (48 mm paper width).
     * Automatically wraps text responsively and aligns headers and labels.
     */
    fun format48mmTextReceipt(manifest: DailyManifestState, schoolName: String): String {
        val valuation = calculateValuation(manifest)
        val sb = StringBuilder()
        val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        val doubleLine = "=".repeat(CHARS_PER_LINE)
        val singleLine = "-".repeat(CHARS_PER_LINE)

        sb.appendLine(doubleLine)
        sb.appendLine(centerText(schoolName.uppercase(Locale.ROOT), CHARS_PER_LINE))
        sb.appendLine(centerText("DAILY ATTENDANCE MANIFEST", CHARS_PER_LINE))
        sb.appendLine(doubleLine)

        sb.appendLine(formatRow("Date:", manifest.dateStr, CHARS_PER_LINE))
        sb.appendLine(formatRow("Generated:", currentTime, CHARS_PER_LINE))
        val statusText = if (manifest.isHolidayOrWeekend) "Holiday/Weekend" else "Normal School Day"
        sb.appendLine(formatRow("Status:", statusText, CHARS_PER_LINE))

        sb.appendLine(singleLine)
        sb.appendLine(centerText("--- MANIFEST SUMMARY ---", CHARS_PER_LINE))
        sb.appendLine(formatRow("Total Registered:", "${manifest.totalStudents}", CHARS_PER_LINE))
        sb.appendLine(formatRow("Presents Count:", "${manifest.attendedCount} (${String.format(Locale.US, "%.1f", valuation.attendanceRate)}%)", CHARS_PER_LINE))
        val absentRate = if (manifest.totalStudents > 0) (manifest.absentCount.toDouble() / manifest.totalStudents * 100.0) else 0.0
        sb.appendLine(formatRow("No. of Absent:", "${manifest.absentCount} (${String.format(Locale.US, "%.1f", absentRate)}%)", CHARS_PER_LINE))
        val lateRate = if (manifest.attendedCount > 0) (manifest.lateCount.toDouble() / manifest.attendedCount * 100.0) else 0.0
        sb.appendLine(formatRow("No. of Late:", "${manifest.lateCount} (${String.format(Locale.US, "%.1f", lateRate)}%)", CHARS_PER_LINE))
        sb.appendLine(formatRow("On-Time Count:", "${valuation.onTimeCount} (${String.format(Locale.US, "%.1f", valuation.punctualityRate)}%)", CHARS_PER_LINE))

        sb.appendLine(singleLine)
        sb.appendLine(centerText("--- THE VALUATION ---", CHARS_PER_LINE))
        sb.appendLine(formatRow("Attendance Score:", "${String.format(Locale.US, "%.1f", valuation.attendanceRate)}%", CHARS_PER_LINE))
        sb.appendLine(formatRow("Valuation Grade:", valuation.grade, CHARS_PER_LINE))
        wrapText(valuation.gradeDescription, CHARS_PER_LINE).forEach { line ->
            sb.appendLine(centerText(line, CHARS_PER_LINE))
        }

        // Section: Late Students List
        sb.appendLine(singleLine)
        sb.appendLine(centerText("LATE STUDENTS (${manifest.lateStudents.size})", CHARS_PER_LINE))
        sb.appendLine(singleLine)
        if (manifest.lateStudents.isEmpty()) {
            sb.appendLine(centerText("None! All attended on time.", CHARS_PER_LINE))
        } else {
            manifest.lateStudents.forEachIndexed { index, log ->
                val numPrefix = "${index + 1}. "
                val nameLine = numPrefix + log.studentName
                wrapText(nameLine, CHARS_PER_LINE).forEach { sb.appendLine(it) }

                val details = "   Cls: ${log.studentClass} | In: ${log.tapInTime}"
                wrapText(details, CHARS_PER_LINE).forEach { sb.appendLine(it) }

                if (log.comment.isNotBlank()) {
                    val commentText = "   Status: ${log.comment}"
                    wrapText(commentText, CHARS_PER_LINE).forEach { sb.appendLine(it) }
                }
                sb.appendLine()
            }
        }

        // Section: Absent Students List
        sb.appendLine(singleLine)
        sb.appendLine(centerText("ABSENT STUDENTS (${manifest.absentStudents.size})", CHARS_PER_LINE))
        sb.appendLine(singleLine)
        if (manifest.absentStudents.isEmpty()) {
            sb.appendLine(centerText("None! 100% attendance today.", CHARS_PER_LINE))
        } else {
            manifest.absentStudents.forEachIndexed { index, student ->
                val numPrefix = "${index + 1}. "
                val nameLine = numPrefix + student.name
                wrapText(nameLine, CHARS_PER_LINE).forEach { sb.appendLine(it) }

                val classLine = "   Class: ${student.studentClass}"
                sb.appendLine(classLine)

                if (student.parentEmail.isNotBlank()) {
                    val emailLine = "   Email: ${student.parentEmail}"
                    wrapText(emailLine, CHARS_PER_LINE).forEach { sb.appendLine(it) }
                }
                sb.appendLine()
            }
        }

        sb.appendLine(doubleLine)
        sb.appendLine(centerText("48mm POS Thermal Terminal", CHARS_PER_LINE))
        sb.appendLine(centerText("Auto-Printed Manifest Report", CHARS_PER_LINE))
        sb.appendLine(doubleLine)
        sb.appendLine("\n\n") // Feed lines for thermal cutter

        return sb.toString()
    }

    /**
     * Generates raw ESC/POS binary command stream for built-in POS thermal printer (Text mode).
     * Automatically applies 130% print density heating configuration for crisp, dark printouts.
     */
    fun generateEscPosBytes(manifest: DailyManifestState, schoolName: String, densityPercent: Int = 130): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            // ESC @ : Initialize printer
            out.write(byteArrayOf(0x1B, 0x40))

            // ESC 7 n1 n2 n3 : Hardware heating parameter command for thermal darkness
            // n1 = 7 (64 dots max heating), n2 = burn time, n3 = 2 (interval)
            val burnTime = ((80 * densityPercent) / 100).coerceIn(70, 180).toByte()
            out.write(byteArrayOf(0x1B, 0x37, 0x07, burnTime, 0x02))

            // ESC E 1 : Emphasized (Bold) text mode for high-contrast rendering
            out.write(byteArrayOf(0x1B, 0x45, 0x01))

            // ESC a 0 : Align Left
            out.write(byteArrayOf(0x1B, 0x61, 0x00))

            val textContent = format48mmTextReceipt(manifest, schoolName)
            out.write(textContent.toByteArray(Charsets.UTF_8))

            // Feed 3 lines (ESC d 3)
            out.write(byteArrayOf(0x1B, 0x64, 0x03))
            // GS V 66 0 : Cut paper (Partial cut if supported)
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return out.toByteArray()
    }

    /**
     * Converts a receipt Bitmap to standard ESC/POS GS v 0 raster bit image commands.
     * Injects hardware density commands and enhanced contrast thresholding (130% density)
     * so text edges and graphics burn deep, sharp black on 58mm thermal heads.
     */
    fun bitmapToEscPosRaster(bitmap: Bitmap, densityPercent: Int = 130): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val widthBytes = (width + 7) / 8
        val out = ByteArrayOutputStream()

        try {
            // ESC @ (Initialize)
            out.write(byteArrayOf(0x1B, 0x40))

            // ESC 7 : Set thermal head heating time for darkness
            val burnTime = ((80 * densityPercent) / 100).coerceIn(70, 180).toByte()
            out.write(byteArrayOf(0x1B, 0x37, 0x07, burnTime, 0x02))

            // ESC a 1 (Align center)
            out.write(byteArrayOf(0x1B, 0x61, 0x01))

            // GS v 0 0 xL xH yL yH
            val xL = (widthBytes and 0xFF).toByte()
            val xH = ((widthBytes shr 8) and 0xFF).toByte()
            val yL = (height and 0xFF).toByte()
            val yH = ((height shr 8) and 0xFF).toByte()

            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH))

            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

            // High contrast threshold for 130% print density
            // Threshold at 195 ensures anti-aliased font strokes burn solid black
            val threshold = if (densityPercent >= 130) 195 else 165

            for (y in 0 until height) {
                for (xByte in 0 until widthBytes) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = xByte * 8 + bit
                        if (x < width) {
                            val pixel = pixels[y * width + x]
                            val r = (pixel shr 16) and 0xFF
                            val g = (pixel shr 8) and 0xFF
                            val bl = pixel and 0xFF
                            val luminance = (0.299 * r + 0.587 * g + 0.114 * bl).toInt()
                            // 0 = white, 1 = black on thermal head
                            if (luminance < threshold) {
                                b = b or (1 shl (7 - bit))
                            }
                        }
                    }
                    out.write(b)
                }
            }

            // Feed 3 lines (ESC d 3)
            out.write(byteArrayOf(0x1B, 0x64, 0x03))
            // GS V 66 0 (Cut paper)
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return out.toByteArray()
    }

    /**
     * Formats a 48mm monospace thermal receipt slip for a student's attendance and absence record.
     */
    fun formatStudentReportReceipt(history: StudentAttendanceHistory, schoolName: String): String {
        val s = history.student
        val sb = StringBuilder()
        val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val currentDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        val doubleLine = "=".repeat(CHARS_PER_LINE)
        val singleLine = "-".repeat(CHARS_PER_LINE)

        sb.appendLine(doubleLine)
        sb.appendLine(centerText(schoolName.uppercase(Locale.ROOT), CHARS_PER_LINE))
        sb.appendLine(centerText("STUDENT ATTENDANCE & ABSENCES", CHARS_PER_LINE))
        sb.appendLine(doubleLine)

        sb.appendLine(formatRow("Date:", currentDate, CHARS_PER_LINE))
        sb.appendLine(formatRow("Time:", currentTime, CHARS_PER_LINE))
        sb.appendLine(formatRow("Student:", s.name.take(20), CHARS_PER_LINE))
        sb.appendLine(formatRow("Class:", s.studentClass, CHARS_PER_LINE))
        sb.appendLine(formatRow("RFID UID:", s.rfid, CHARS_PER_LINE))
        if (s.parentPhone.isNotBlank()) {
            sb.appendLine(formatRow("Phone:", s.parentPhone, CHARS_PER_LINE))
        }

        sb.appendLine(singleLine)
        sb.appendLine(centerText("--- ATTENDANCE SUMMARY ---", CHARS_PER_LINE))
        sb.appendLine(formatRow("Total Days Tracked:", "${history.totalRecordedDays}", CHARS_PER_LINE))
        sb.appendLine(formatRow("Days Present:", "${history.presentDays}", CHARS_PER_LINE))
        sb.appendLine(formatRow("Days Late:", "${history.lateDays}", CHARS_PER_LINE))
        sb.appendLine(formatRow("Days Absent:", "${history.absentDays}", CHARS_PER_LINE))
        sb.appendLine(formatRow("Attendance Rate:", "${String.format(Locale.US, "%.1f", history.attendancePercentage)}%", CHARS_PER_LINE))

        val standing = when {
            history.totalRecordedDays == 0 -> "NO DATA"
            history.attendancePercentage >= 95.0 -> "EXCELLENT (A+)"
            history.attendancePercentage >= 85.0 -> "GOOD (B)"
            history.attendancePercentage >= 70.0 -> "SATISFACTORY (C)"
            else -> "CRITICAL ABSENTEEISM (D)"
        }
        sb.appendLine(formatRow("Standing:", standing, CHARS_PER_LINE))

        // ABSENCE LOG SECTION
        sb.appendLine(singleLine)
        sb.appendLine(centerText("WHENEVER ABSENT (${history.absentDates.size})", CHARS_PER_LINE))
        sb.appendLine(singleLine)
        if (history.absentDates.isEmpty()) {
            sb.appendLine(centerText("PERFECT! 0 Absences Recorded.", CHARS_PER_LINE))
        } else {
            history.absentDates.forEachIndexed { i, d ->
                val dayOfWeek = try {
                    val p = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(d)
                    SimpleDateFormat("EEE", Locale.getDefault()).format(p ?: Date())
                } catch (e: Exception) { "" }
                val line = "${i + 1}. $d ($dayOfWeek) [ABSENT]"
                wrapText(line, CHARS_PER_LINE).forEach { sb.appendLine(it) }
            }
        }

        // RECENT DAILY LOG (Last 5 days)
        sb.appendLine(singleLine)
        sb.appendLine(centerText("RECENT LOG AUDIT", CHARS_PER_LINE))
        sb.appendLine(singleLine)
        history.dailyRecords.take(5).forEach { r ->
            val tag = when (r.status) {
                "ABSENT" -> "ABSENT"
                "LATE" -> "LATE"
                else -> "PRESENT"
            }
            val time = if (r.status != "ABSENT") "In: ${r.tapInTime ?: "--:--"}" else "Absent"
            sb.appendLine(formatRow("${r.date.takeLast(5)} ($tag)", time, CHARS_PER_LINE))
        }

        sb.appendLine(doubleLine)
        sb.appendLine(centerText("KOLON POS KL-R9 58mm Thermal", CHARS_PER_LINE))
        sb.appendLine(centerText("Density 130% • High Contrast", CHARS_PER_LINE))
        sb.appendLine(doubleLine)
        sb.appendLine("\n\n")

        return sb.toString()
    }

    /**
     * Generates ESC/POS command stream for student attendance & absence slip.
     */
    fun generateStudentEscPosBytes(history: StudentAttendanceHistory, schoolName: String, densityPercent: Int = 130): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            out.write(byteArrayOf(0x1B, 0x40)) // ESC @
            // Thermal density heating
            val burnTime = ((80 * densityPercent) / 100).coerceIn(70, 180).toByte()
            out.write(byteArrayOf(0x1B, 0x37, 0x07, burnTime, 0x02))
            out.write(byteArrayOf(0x1B, 0x45, 0x01)) // Bold
            out.write(byteArrayOf(0x1B, 0x61, 0x00)) // Left
            val text = formatStudentReportReceipt(history, schoolName)
            out.write(text.toByteArray(Charsets.UTF_8))
            out.write(byteArrayOf(0x1B, 0x64, 0x03)) // Feed
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00)) // Cut
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return out.toByteArray()
    }

    /**
     * Generates a 384px-wide thermal receipt Bitmap for a student's attendance & absence report.
     */
    fun generateStudentReceiptBitmap(history: StudentAttendanceHistory, schoolName: String): Bitmap {
        val s = history.student
        val width = THERMAL_WIDTH_PX
        val padding = 16f
        val contentWidth = width - (padding * 2)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

        var estimatedHeight = 360f
        estimatedHeight += (history.absentDates.size * 30f).coerceAtLeast(30f)
        estimatedHeight += (history.dailyRecords.take(8).size * 28f).coerceAtLeast(30f)
        estimatedHeight += 120f

        val bitmapHeight = estimatedHeight.toInt().coerceAtLeast(500)
        val bitmap = Bitmap.createBitmap(width, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paintTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        val paintSubtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 13f
            textAlign = Paint.Align.CENTER
        }
        val paintBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 14f
        }
        val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 13f
        }
        val paintLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }

        var y = 28f
        canvas.drawText(schoolName.uppercase(Locale.ROOT), (width / 2).toFloat(), y, paintTitle)
        y += 20f
        canvas.drawText("STUDENT ATTENDANCE & ABSENCES", (width / 2).toFloat(), y, paintSubtitle)
        y += 14f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 18f

        canvas.drawText("Student: ${s.name}", padding, y, paintBold)
        y += 18f
        canvas.drawText("Class: ${s.studentClass} | RFID: ${s.rfid}", padding, y, paintText)
        y += 18f
        canvas.drawText("Generated: $now", padding, y, paintText)
        y += 14f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 20f

        // Stats Box
        val boxRect = RectF(padding, y, width - padding, y + 54f)
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF0F0F0.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(boxRect, 6f, 6f, boxPaint)
        canvas.drawRoundRect(boxRect, 6f, 6f, paintLine)

        val colW = contentWidth / 3f
        val statY1 = y + 24f
        val statY2 = y + 44f
        paintBold.textAlign = Paint.Align.CENTER
        paintBold.textSize = 16f

        canvas.drawText("${history.presentDays}/${history.totalRecordedDays}", padding + colW * 0.5f, statY1, paintBold)
        canvas.drawText("${history.lateDays}", padding + colW * 1.5f, statY1, paintBold)
        canvas.drawText("${history.absentDays}", padding + colW * 2.5f, statY1, paintBold)

        paintText.textAlign = Paint.Align.CENTER
        paintText.textSize = 11f
        canvas.drawText("Present", padding + colW * 0.5f, statY2, paintText)
        canvas.drawText("Late", padding + colW * 1.5f, statY2, paintText)
        canvas.drawText("Absent", padding + colW * 2.5f, statY2, paintText)

        y += 72f
        paintBold.textAlign = Paint.Align.LEFT
        paintText.textAlign = Paint.Align.LEFT

        // Rate & Score
        paintBold.textSize = 13f
        canvas.drawText("Attendance Rate: ${String.format(Locale.US, "%.1f", history.attendancePercentage)}%", padding, y, paintBold)
        y += 16f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 18f

        // Absent Dates List
        canvas.drawText("WHENEVER ABSENT (${history.absentDates.size} Days):", padding, y, paintBold)
        y += 16f
        if (history.absentDates.isEmpty()) {
            canvas.drawText("No absences! Perfect school presence.", padding, y, paintText)
            y += 20f
        } else {
            history.absentDates.forEachIndexed { i, d ->
                canvas.drawText("${i + 1}. $d - ABSENT", padding, y, paintBold)
                y += 18f
            }
        }

        y += 6f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 18f
        canvas.drawText("RECENT DAILY RECORDS:", padding, y, paintBold)
        y += 16f
        history.dailyRecords.take(6).forEach { r ->
            val desc = "${r.date}: ${r.status} ${if (r.tapInTime != null) "(${r.tapInTime})" else ""}"
            canvas.drawText(desc, padding, y, paintText)
            y += 18f
        }

        y += 10f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 16f
        paintText.textAlign = Paint.Align.CENTER
        paintText.textSize = 10f
        canvas.drawText("58mm Thermal Print • 130% High Density Clearness", (width / 2).toFloat(), y, paintText)
        y += 20f

        val finalH = y.toInt() + 10
        return if (finalH < bitmapHeight) Bitmap.createBitmap(bitmap, 0, 0, width, finalH) else bitmap
    }


    /**
     * Generates a 384px-wide high-contrast thermal receipt Bitmap.
     * Perfect for 48mm thermal paper, native Sunmi/POS printBitmap, or PNG file export.
     */
    fun generate48mmReceiptBitmap(manifest: DailyManifestState, schoolName: String): Bitmap {
        val valuation = calculateValuation(manifest)
        val width = THERMAL_WIDTH_PX
        val padding = 16f
        val contentWidth = width - (padding * 2)

        val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        // Calculate dynamic height
        // Base header + stats + valuation = ~380px
        var estimatedHeight = 380f

        // Late students
        estimatedHeight += 50f
        if (manifest.lateStudents.isEmpty()) {
            estimatedHeight += 30f
        } else {
            estimatedHeight += manifest.lateStudents.size * 54f
        }

        // Absent students
        estimatedHeight += 50f
        if (manifest.absentStudents.isEmpty()) {
            estimatedHeight += 30f
        } else {
            estimatedHeight += manifest.absentStudents.size * 54f
        }

        // Footer + margins
        estimatedHeight += 120f

        val bitmapHeight = estimatedHeight.toInt().coerceAtLeast(600)
        val bitmap = Bitmap.createBitmap(width, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background: Clean white thermal paper
        canvas.drawColor(Color.WHITE)

        val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 14f
        }

        val paintBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 15f
        }

        val paintTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 19f
            textAlign = Paint.Align.CENTER
        }

        val paintSubtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 13f
            textAlign = Paint.Align.CENTER
        }

        val paintLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }

        val paintDashedLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            strokeWidth = 1.0f
            style = Paint.Style.STROKE
        }

        var y = 28f

        // Top Header
        canvas.drawText(schoolName.uppercase(Locale.ROOT), (width / 2).toFloat(), y, paintTitle)
        y += 20f
        canvas.drawText("DAILY ATTENDANCE MANIFEST", (width / 2).toFloat(), y, paintSubtitle)
        y += 14f

        // Solid divider
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 18f

        // Date and Info row
        paintText.textSize = 13f
        canvas.drawText("Date: ${manifest.dateStr}", padding, y, paintText)
        val timeWidth = paintText.measureText("Time: $currentTime")
        canvas.drawText("Time: $currentTime", width - padding - timeWidth, y, paintText)
        y += 18f

        val statusText = if (manifest.isHolidayOrWeekend) "Status: Holiday / Weekend" else "Status: Normal School Day"
        canvas.drawText(statusText, padding, y, paintText)
        y += 16f

        // Dashed divider
        canvas.drawLine(padding, y, width - padding, y, paintDashedLine)
        y += 20f

        // Stat Grid Box
        val boxHeight = 64f
        val boxRect = RectF(padding, y, width - padding, y + boxHeight)
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF2F2F2.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(boxRect, 8f, 8f, boxPaint)
        canvas.drawRoundRect(boxRect, 8f, 8f, paintDashedLine)

        // 3 Column Stats inside Box
        val colWidth = contentWidth / 3f
        val statYTop = y + 26f
        val statYBottom = y + 50f

        // Attended
        val statPaintNum = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        val statPaintLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        canvas.drawText("${manifest.attendedCount}/${manifest.totalStudents}", padding + colWidth * 0.5f, statYTop, statPaintNum)
        canvas.drawText("Attended", padding + colWidth * 0.5f, statYBottom, statPaintLabel)

        // Late
        canvas.drawText("${manifest.lateCount}", padding + colWidth * 1.5f, statYTop, statPaintNum)
        canvas.drawText("Late", padding + colWidth * 1.5f, statYBottom, statPaintLabel)

        // Absent
        canvas.drawText("${manifest.absentCount}", padding + colWidth * 2.5f, statYTop, statPaintNum)
        canvas.drawText("Absent", padding + colWidth * 2.5f, statYBottom, statPaintLabel)

        y += boxHeight + 16f

        // Valuation Banner
        val valBoxHeight = 52f
        val valRect = RectF(padding, y, width - padding, y + valBoxHeight)
        val valBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8E8E8.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(valRect, 6f, 6f, valBgPaint)
        canvas.drawRoundRect(valRect, 6f, 6f, paintLine)

        paintBold.textAlign = Paint.Align.CENTER
        paintBold.textSize = 14f
        canvas.drawText("THE VALUATION: ${valuation.grade}", (width / 2).toFloat(), y + 22f, paintBold)

        statPaintLabel.textSize = 12f
        canvas.drawText("Score: ${String.format(Locale.US, "%.1f", valuation.attendanceRate)}% | ${valuation.gradeDescription}", (width / 2).toFloat(), y + 42f, statPaintLabel)
        y += valBoxHeight + 20f

        // Late Students Header
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 16f
        paintBold.textAlign = Paint.Align.LEFT
        paintBold.textSize = 14f
        canvas.drawText("LATE STUDENTS LIST (${manifest.lateStudents.size})", padding, y, paintBold)
        y += 8f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 16f

        paintText.textSize = 13f
        if (manifest.lateStudents.isEmpty()) {
            canvas.drawText("No late students today!", padding, y, paintText)
            y += 24f
        } else {
            manifest.lateStudents.forEachIndexed { i, s ->
                val title = "${i + 1}. ${s.studentName} (${s.studentClass})"
                canvas.drawText(title, padding, y, paintBold)
                y += 16f
                val sub = "    In: ${s.tapInTime}  [${s.comment}]"
                canvas.drawText(sub, padding, y, paintText)
                y += 20f
            }
        }

        // Absent Students Header
        y += 4f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 16f
        canvas.drawText("ABSENT STUDENTS LIST (${manifest.absentStudents.size})", padding, y, paintBold)
        y += 8f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 16f

        if (manifest.absentStudents.isEmpty()) {
            canvas.drawText("All registered students attended today!", padding, y, paintText)
            y += 24f
        } else {
            manifest.absentStudents.forEachIndexed { i, s ->
                val title = "${i + 1}. ${s.name} (${s.studentClass})"
                canvas.drawText(title, padding, y, paintBold)
                y += 16f
                val sub = "    Parent: ${s.parentEmail.ifBlank { "No email listed" }}"
                canvas.drawText(sub, padding, y, paintText)
                y += 20f
            }
        }

        // Footer
        y += 12f
        canvas.drawLine(padding, y, width - padding, y, paintLine)
        y += 18f
        statPaintLabel.textSize = 11f
        canvas.drawText("POS Thermal Terminal • Native Internal Print", (width / 2).toFloat(), y, statPaintLabel)
        y += 14f
        canvas.drawText("*** END OF DAILY MANIFEST ***", (width / 2).toFloat(), y, statPaintLabel)
        y += 20f

        // Trim or pad to actual final y
        val finalHeight = y.toInt() + 16
        if (finalHeight < bitmapHeight) {
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, finalHeight)
            return cropped
        }

        return bitmap
    }

    private fun centerText(text: String, width: Int): String {
        if (text.length >= width) return text.take(width)
        val spaces = (width - text.length) / 2
        return " ".repeat(spaces) + text
    }

    private fun formatRow(label: String, value: String, width: Int): String {
        val totalLength = label.length + value.length
        if (totalLength < width) {
            val padding = " ".repeat(width - totalLength)
            return "$label$padding$value"
        } else {
            // Text wrap if needed
            return "$label $value".take(width)
        }
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        val words = text.split(" ")
        var currentLine = StringBuilder()

        for (word in words) {
            if (currentLine.isEmpty()) {
                currentLine.append(word)
            } else if (currentLine.length + 1 + word.length <= maxChars) {
                currentLine.append(" ").append(word)
            } else {
                result.add(currentLine.toString())
                currentLine = StringBuilder(word)
            }
        }
        if (currentLine.isNotEmpty()) {
            result.add(currentLine.toString())
        }
        return result
    }

    fun formatStudentTextReport(history: StudentAttendanceHistory, schoolName: String): String =
        formatStudentReportReceipt(history, schoolName)
}
