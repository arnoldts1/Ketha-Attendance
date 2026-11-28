package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance_records WHERE date = :date ORDER BY timestamp DESC")
    fun getAttendanceByDate(date: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance_records ORDER BY timestamp DESC LIMIT 100")
    fun getAllRecentLogs(): Flow<List<AttendanceEntity>>

    @Query("""
        SELECT * FROM attendance_records 
        WHERE (rfid = :rfid OR UPPER(REPLACE(rfid, ':', '')) = UPPER(REPLACE(:rfid, ':', ''))) 
          AND date = :date 
        ORDER BY timestamp DESC LIMIT 1
    """)
    suspend fun getTodayRecordForStudent(rfid: String, date: String): AttendanceEntity?

    @Query("""
        SELECT * FROM attendance_records 
        WHERE rfid = :rfid OR UPPER(REPLACE(rfid, ':', '')) = UPPER(REPLACE(:rfid, ':', '')) 
        ORDER BY timestamp DESC LIMIT 1
    """)
    suspend fun getLastTapForStudent(rfid: String): AttendanceEntity?

    @Query("SELECT * FROM attendance_records WHERE isSyncedToSheets = 0")
    suspend fun getUnsyncedRecords(): List<AttendanceEntity>

    @Query("SELECT COUNT(*) FROM attendance_records WHERE isSyncedToSheets = 0")
    suspend fun getUnsyncedRecordCount(): Int

    @Query("SELECT COUNT(*) FROM attendance_records WHERE isSyncedToSheets = 0")
    fun getUnsyncedRecordCountFlow(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendance(record: AttendanceEntity): Long

    @Update
    suspend fun updateAttendance(record: AttendanceEntity)

    @Query("UPDATE attendance_records SET isSyncedToSheets = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("UPDATE attendance_records SET lateEmailSent = 1 WHERE id = :id")
    suspend fun markLateEmailSent(id: Long)

    @Query("DELETE FROM attendance_records WHERE id = :id")
    suspend fun deleteRecord(id: Long)

    @Query("SELECT DISTINCT date FROM attendance_records ORDER BY date DESC")
    fun getAllRecordedDatesFlow(): Flow<List<String>>

    @Query("SELECT DISTINCT date FROM attendance_records ORDER BY date DESC")
    suspend fun getAllRecordedDates(): List<String>

    @Query("SELECT * FROM attendance_records WHERE date = :date ORDER BY timestamp DESC")
    suspend fun getAttendanceListByDate(date: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendance_records WHERE rfid = :rfid ORDER BY date DESC, timestamp DESC")
    fun getAttendanceForStudentFlow(rfid: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance_records WHERE rfid = :rfid ORDER BY date DESC, timestamp DESC")
    suspend fun getAttendanceForStudent(rfid: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendance_records WHERE date = :date AND (rfid = :rfid OR (studentName = :studentName AND studentClass = :studentClass)) LIMIT 1")
    suspend fun findRecord(date: String, rfid: String, studentName: String, studentClass: String): AttendanceEntity?
}
