package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ClassDayScheduleEntity
import com.example.data.local.SpecialDayEntity
import com.example.data.local.StudentEntity
import com.example.repository.AttendanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClassWeeklyScheduleTest {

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
    fun testClassWeeklySchedule_DayDifferentiationAndWeekendGuards() = runBlocking {
        val className = "Grade 10-A"

        // Configure weekly schedule where:
        // - Monday, Tuesday: Study (08:00 to 16:00)
        // - Wednesday, Friday: Study with early dismissal (08:00 to 14:00)
        // - Thursday, Saturday, Sunday: Not studied / Guarded as Weekend
        val schedules = listOf(
            ClassDayScheduleEntity(className, Calendar.MONDAY, "Monday", isStudyDay = true, startTime = "08:00", endTime = "16:00", gracePeriodMinutes = 15),
            ClassDayScheduleEntity(className, Calendar.TUESDAY, "Tuesday", isStudyDay = true, startTime = "08:00", endTime = "16:00", gracePeriodMinutes = 15),
            ClassDayScheduleEntity(className, Calendar.WEDNESDAY, "Wednesday", isStudyDay = true, startTime = "08:00", endTime = "14:00", gracePeriodMinutes = 15),
            ClassDayScheduleEntity(className, Calendar.THURSDAY, "Thursday", isStudyDay = false, startTime = "08:00", endTime = "15:00", gracePeriodMinutes = 15),
            ClassDayScheduleEntity(className, Calendar.FRIDAY, "Friday", isStudyDay = true, startTime = "08:00", endTime = "14:00", gracePeriodMinutes = 15),
            ClassDayScheduleEntity(className, Calendar.SATURDAY, "Saturday", isStudyDay = false, startTime = "08:00", endTime = "15:00", gracePeriodMinutes = 15),
            ClassDayScheduleEntity(className, Calendar.SUNDAY, "Sunday", isStudyDay = false, startTime = "08:00", endTime = "15:00", gracePeriodMinutes = 15)
        )

        repository.saveClassWeeklySchedule(className, schedules)

        val retrieved = repository.getClassWeeklySchedule(className)
        assertEquals(7, retrieved.size)

        val wednesday = retrieved.first { it.dayOfWeek == Calendar.WEDNESDAY }
        assertTrue(wednesday.isStudyDay)
        assertEquals("14:00", wednesday.endTime)

        val thursday = retrieved.first { it.dayOfWeek == Calendar.THURSDAY }
        assertFalse(thursday.isStudyDay)

        // Verify Thursday is guarded as weekend for Grade 10-A (e.g. 2026-10-01 was a Thursday)
        // 2026-10-01: Thursday
        val isThursdayWeekendForGrade10A = repository.isWeekendOrHolidayForClass("2026-10-01", className)
        assertTrue("Thursday should be guarded as weekend for Grade 10-A", isThursdayWeekendForGrade10A)

        // But for another class without Thursday weekend, it is not a weekend
        val isThursdayWeekendForGrade8 = repository.isWeekendOrHolidayForClass("2026-10-01", "Grade 8")
        assertFalse("Thursday should not be a weekend for standard Grade 8", isThursdayWeekendForGrade8)
    }
}
