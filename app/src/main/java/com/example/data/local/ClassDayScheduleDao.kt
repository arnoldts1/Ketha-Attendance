package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassDayScheduleDao {
    @Query("SELECT * FROM class_day_schedules ORDER BY className ASC, dayOfWeek ASC")
    fun getAllClassDaySchedules(): Flow<List<ClassDayScheduleEntity>>

    @Query("SELECT * FROM class_day_schedules WHERE className = :className ORDER BY dayOfWeek ASC")
    fun getSchedulesForClassFlow(className: String): Flow<List<ClassDayScheduleEntity>>

    @Query("SELECT * FROM class_day_schedules WHERE className = :className ORDER BY dayOfWeek ASC")
    suspend fun getSchedulesForClass(className: String): List<ClassDayScheduleEntity>

    @Query("SELECT * FROM class_day_schedules WHERE className = :className AND dayOfWeek = :dayOfWeek LIMIT 1")
    suspend fun getScheduleForClassAndDay(className: String, dayOfWeek: Int): ClassDayScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassDaySchedules(schedules: List<ClassDayScheduleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassDaySchedule(schedule: ClassDayScheduleEntity)

    @Query("DELETE FROM class_day_schedules WHERE className = :className")
    suspend fun deleteSchedulesForClass(className: String)
}
