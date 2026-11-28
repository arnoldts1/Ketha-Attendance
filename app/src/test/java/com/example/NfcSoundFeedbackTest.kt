package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.StudentEntity
import com.example.repository.AttendanceRepository
import com.example.repository.TapResult
import com.example.util.SoundFeedbackHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NfcSoundFeedbackTest {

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
    fun testToneDurationConstants() {
        // Tones must be 400ms in duration as specified
        assertEquals(400, SoundFeedbackHelper.TONE_DURATION_MS)
    }

    @Test
    fun testSoundFeedbackExecutionWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Verify high-frequency tone invocation
        SoundFeedbackHelper.playHighFrequencyTone(context, 400)
        // Verify error tone invocation
        SoundFeedbackHelper.playErrorTone(context, 400)
    }

    @Test
    fun testCardTapScenarios() = runBlocking {
        // 1. Unknown card
        val unknownResult = repository.processCardTap("UNKNOWN_CARD_TEST_123")
        assertTrue("Unknown card must yield TapResult.UnknownCard", unknownResult is TapResult.UnknownCard)

        // 2. Register student and tap
        val student = StudentEntity(
            rfid = "VALID_STUDENT_TAG_999",
            name = "John Doe",
            studentClass = "Class 10",
            parentEmail = "parent@example.com",
            parentPhone = "+1234567890",
            isSyncedToSheets = false
        )
        repository.registerStudent(student)

        // First tap for known student -> Success (high tone event)
        val firstTapResult = repository.processCardTap("VALID_STUDENT_TAG_999")
        assertTrue("Known student tap must yield TapResult.Success", firstTapResult is TapResult.Success)

        // Sub-second duplicate tap within 1.5s -> Should return cached result, not premature cooldown
        val duplicateTapResult = repository.processCardTap("VALID_STUDENT_TAG_999")
        assertTrue("Sub-second duplicate tap must return cached Success", duplicateTapResult is TapResult.Success)
    }

    @Test
    fun testPendingSmsIgnoreAndUnsend() = runBlocking {
        val smsDao = db.smsNotificationDao()
        val notif1 = com.example.data.local.SmsNotificationEntity(
            date = "2026-09-26",
            rfid = "CARD_SMS_1",
            studentName = "Alice Smith",
            studentClass = "Grade 9",
            parentPhone = "+15550001",
            eventType = "LATE",
            messageBody = "Alice Smith is late today",
            status = "PENDING_RETRY"
        )
        val notif2 = com.example.data.local.SmsNotificationEntity(
            date = "2026-09-26",
            rfid = "CARD_SMS_2",
            studentName = "Bob Brown",
            studentClass = "Grade 9",
            parentPhone = "+15550002",
            eventType = "ABSENT",
            messageBody = "Bob Brown is absent today",
            status = "PENDING_RETRY"
        )

        val id1 = smsDao.insertNotification(notif1)
        val id2 = smsDao.insertNotification(notif2)

        val pendingBefore = smsDao.getPendingNotifications()
        assertEquals(2, pendingBefore.size)

        // Delete / Ignore individual message
        repository.deleteSmsNotification(id1)
        val pendingAfterSingleDelete = smsDao.getPendingNotifications()
        assertEquals(1, pendingAfterSingleDelete.size)
        assertEquals("Bob Brown", pendingAfterSingleDelete.first().studentName)

        // Clear all pending messages
        repository.clearPendingSmsNotifications()
        val pendingAfterClearAll = smsDao.getPendingNotifications()
        assertTrue("All pending SMS messages should be cleared and deleted", pendingAfterClearAll.isEmpty())
    }
}
