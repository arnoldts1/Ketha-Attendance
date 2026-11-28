package com.example

import com.example.data.local.StudentEntity
import com.example.util.StudentImportExportHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun `test student export and import preserves rfid and updates class`() {
        val originalStudents = listOf(
            StudentEntity(
                rfid = "04:A2:3B:1F",
                name = "Alice Smith",
                studentClass = "Grade 10-A",
                parentEmail = "alice.parent@example.com"
            ),
            StudentEntity(
                rfid = "CARD-789",
                name = "Bob Johnson",
                studentClass = "Grade 10-A",
                parentEmail = "bob.parent@example.com"
            )
        )

        // 1. Test CSV export
        val csv = StudentImportExportHelper.exportToCsv(originalStudents)
        assertTrue(csv.contains("04:A2:3B:1F"))
        assertTrue(csv.contains("Alice Smith"))
        assertTrue(csv.contains("CARD-789"))

        // 2. Test CSV parsing
        val parsed = StudentImportExportHelper.parseStudentData(csv)
        assertEquals(2, parsed.size)
        assertEquals("04:A2:3B:1F", parsed[0].rfid)
        assertEquals("Alice Smith", parsed[0].name)

        // 3. Test Promotion: Change class only, preserve RFID UID
        val promotedClass = "Grade 11-A"
        val promotedStudents = parsed.map { it.copy(studentClass = promotedClass) }

        assertEquals(2, promotedStudents.size)
        assertEquals("04:A2:3B:1F", promotedStudents[0].rfid)
        assertEquals("Grade 11-A", promotedStudents[0].studentClass)
        assertEquals("Alice Smith", promotedStudents[0].name)
        assertEquals("CARD-789", promotedStudents[1].rfid)
        assertEquals("Grade 11-A", promotedStudents[1].studentClass)
    }

    @Test
    fun `test json export and parse`() {
        val students = listOf(
            StudentEntity(
                rfid = "TAG-001",
                name = "Charlie Brown",
                studentClass = "Grade 9-B",
                parentEmail = "charlie@example.com"
            )
        )
        val json = StudentImportExportHelper.exportToJson(students)
        assertTrue(json.contains("TAG-001"))
        assertTrue(json.contains("Charlie Brown"))

        val parsed = StudentImportExportHelper.parseStudentData(json)
        assertEquals(1, parsed.size)
        assertEquals("TAG-001", parsed[0].rfid)
        assertEquals("Charlie Brown", parsed[0].name)
    }
}

