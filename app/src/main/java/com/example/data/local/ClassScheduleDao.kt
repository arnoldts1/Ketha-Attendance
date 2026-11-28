package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassScheduleDao {
    @Query("SELECT * FROM class_schedules ORDER BY className ASC")
    fun getAllClassSchedules(): Flow<List<ClassScheduleEntity>>

    @Query("SELECT * FROM class_schedules WHERE className = :className LIMIT 1")
    suspend fun getClassSchedule(className: String): ClassScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassSchedule(schedule: ClassScheduleEntity)

    @Query("DELETE FROM class_schedules WHERE className = :className")
    suspend fun deleteClassSchedule(className: String)
}
