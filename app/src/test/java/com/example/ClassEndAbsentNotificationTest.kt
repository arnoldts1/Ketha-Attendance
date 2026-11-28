package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassDayScheduleEntity
import com.example.data.local.StudentEntity
import com.example.repository.AttendanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClassEndAbsentNotificationTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: AttendanceRepository

    @Before
    fun setUp() = runBlocking(Dispatchers.IO) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = AppDatabase.getDatabase(context)
        db.clearAllTables()
        repository = AttendanceRepository(context)
    }

    @Test
    fun testClassSessionEnd_AbsentStudentRecordingAndSmsDispatch() = runBlocking {
        val studentDao = db.studentDao()
        val attendanceDao = db.attendanceDao()
        val smsDao = db.smsNotificationDao()
        val classDayDao = db.classDayScheduleDao()

        // 1. Configure two classes:
        // Grade 10-A: Monday session ends at 14:00
        // Grade 11-B: Monday session ends at 16:00
        val mondayGrade10A = ClassDayScheduleEntity(
            className = "Grade 10-A",
            dayOfWeek = Calendar.MONDAY,
            dayName = "Monday",
            isStudyDay = true,
            startTime = "08:00",
            endTime = "14:00",
            gracePeriodMinutes = 15
        )
        val mondayGrade11B = ClassDayScheduleEntity(
            className = "Grade 11-B",
            dayOfWeek = Calendar.MONDAY,
            dayName = "Monday",
            isStudyDay = true,
            startTime = "08:00",
            endTime = "16:00",
            gracePeriodMinutes = 15
        )
        classDayDao.insertClassDaySchedules(listOf(mondayGrade10A, mondayGrade11B))

        // 2. Register students
        // Grade 10-A:
        // - Student 1 (will attend)
        // - Student 2 (will be absent)
        // Grade 11-B:
        // - Student 3 (will be absent)
        val s1 = StudentEntity("RFID-G10-01", "Alice Attended", "Grade 10-A", "alice_parent@test.com", "+12345678901")
        val s2 = StudentEntity("RFID-G10-02", "Bob Absent", "Grade 10-A", "bob_parent@test.com", "+12345678902")
        val s3 = StudentEntity("RFID-G11-03", "Charlie Absent", "Grade 11-B", "charlie_parent@test.com", "+12345678903")
        studentDao.insertStudents(listOf(s1, s2, s3))

        // Monday date: 2026-10-05
        val mondayDate = "2026-10-05"

        // Student 1 taps in on time
        attendanceDao.insertAttendance(
            AttendanceEntity(
                date = mondayDate,
                rfid = "RFID-G10-01",
                studentName = "Alice Attended",
                studentClass = "Grade 10-A",
                parentEmail = "alice_parent@test.com",
                tapInTime = "08:05:00",
                comment = "On-Time",
                timestamp = System.currentTimeMillis()
            )
        )

        // TEST CASE 1: At 12:00 on Monday (before either class session ends)
        val resultBeforeEnd = repository.checkAndDispatchClassEndAbsentNotifications(
            targetDateStr = mondayDate,
            targetTimeStr = "12:00"
        )
        assertEquals("No absent SMS should be sent before session end", 0, resultBeforeEnd.totalAbsentRecorded)
        assertNull("Bob should not have an absent notification yet", smsDao.getNotification("RFID-G10-02", mondayDate, "ABSENT"))
        assertNull("Charlie should not have an absent notification yet", smsDao.getNotification("RFID-G11-03", mondayDate, "ABSENT"))

        // TEST CASE 2: At 14:15 on Monday (Grade 10-A ended at 14:00, Grade 11-B has NOT ended yet)
        val resultAfter10AEnds = repository.checkAndDispatchClassEndAbsentNotifications(
            targetDateStr = mondayDate,
            targetTimeStr = "14:15"
        )
        assertEquals("Grade 10-A absent student Bob should be recorded and alerted", 1, resultAfter10AEnds.totalAbsentRecorded)
        assertEquals(listOf("Grade 10-A"), resultAfter10AEnds.processedClasses)

        val bobNotification = smsDao.getNotification("RFID-G10-02", mondayDate, "ABSENT")
        assertNotNull("Bob should now have an absent SMS notification recorded", bobNotification)
        assertEquals("ABSENT", bobNotification?.eventType)
        assertEquals("Bob Absent", bobNotification?.studentName)
        assertEquals("+12345678902", bobNotification?.parentPhone)

        // Alice attended so no absent notification for Alice
        assertNull("Alice attended, so no absent alert", smsDao.getNotification("RFID-G10-01", mondayDate, "ABSENT"))

        // Charlie's class (Grade 11-B) has not ended yet (endTime is 16:00), so no alert for Charlie yet
        assertNull("Charlie's class has not ended yet, so no absent alert yet", smsDao.getNotification("RFID-G11-03", mondayDate, "ABSENT"))

        // TEST CASE 3: Deduplication check at 14:30 on Monday
        val resultDedup = repository.checkAndDispatchClassEndAbsentNotifications(
            targetDateStr = mondayDate,
            targetTimeStr = "14:30"
        )
        assertEquals("Deduplication should prevent re-sending alerts for Bob", 0, resultDedup.totalAbsentRecorded)

        // TEST CASE 4: At 16:05 on Monday (Grade 11-B has ended at 16:00)
        val resultAfter11BEnds = repository.checkAndDispatchClassEndAbsentNotifications(
            targetDateStr = mondayDate,
            targetTimeStr = "16:05"
        )
        assertEquals("Grade 11-B absent student Charlie should now be recorded and alerted", 1, resultAfter11BEnds.totalAbsentRecorded)
        val charlieNotification = smsDao.getNotification("RFID-G11-03", mondayDate, "ABSENT")
        assertNotNull("Charlie should now have an absent SMS notification recorded", charlieNotification)
        assertEquals("ABSENT", charlieNotification?.eventType)
        assertEquals("Charlie Absent", charlieNotification?.studentName)

        // TEST CASE 5: Weekend / Non-study day guard (Sunday 2026-10-04)
        val resultSunday = repository.checkAndDispatchClassEndAbsentNotifications(
            targetDateStr = "2026-10-04",
            targetTimeStr = "18:00"
        )
        assertEquals("Sunday is not a study day, so no absent alerts", 0, resultSunday.totalAbsentRecorded)
    }
}
