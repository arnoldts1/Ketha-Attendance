package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsNotificationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: SmsNotificationEntity): Long

    @Update
    suspend fun updateNotification(notification: SmsNotificationEntity)

    @Query("SELECT * FROM sms_notifications WHERE rfid = :rfid AND date = :date AND eventType = :eventType LIMIT 1")
    suspend fun getNotification(rfid: String, date: String, eventType: String): SmsNotificationEntity?

    @Query("SELECT * FROM sms_notifications WHERE status = 'PENDING_RETRY' ORDER BY lastAttemptTime ASC")
    suspend fun getPendingNotifications(): List<SmsNotificationEntity>

    @Query("SELECT * FROM sms_notifications WHERE status = 'PENDING_RETRY' ORDER BY lastAttemptTime ASC")
    fun getPendingNotificationsFlow(): Flow<List<SmsNotificationEntity>>

    @Query("SELECT COUNT(*) FROM sms_notifications WHERE status = 'PENDING_RETRY'")
    fun getPendingCountFlow(): Flow<Int>

    @Query("SELECT * FROM sms_notifications ORDER BY lastAttemptTime DESC LIMIT 100")
    fun getAllNotificationsFlow(): Flow<List<SmsNotificationEntity>>

    @Query("DELETE FROM sms_notifications WHERE id = :id")
    suspend fun deleteNotification(id: Long)

    @Query("DELETE FROM sms_notifications WHERE status = 'PENDING_RETRY'")
    suspend fun clearPendingNotifications()

    @Query("DELETE FROM sms_notifications")
    suspend fun clearAll()
}
