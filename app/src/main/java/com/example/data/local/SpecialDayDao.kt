package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SpecialDayDao {
    @Query("SELECT * FROM special_days ORDER BY date DESC")
    fun getAllSpecialDays(): Flow<List<SpecialDayEntity>>

    @Query("SELECT * FROM special_days WHERE date = :date LIMIT 1")
    suspend fun getSpecialDayByDate(date: String): SpecialDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpecialDay(day: SpecialDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpecialDays(days: List<SpecialDayEntity>)

    @Query("DELETE FROM special_days WHERE date = :date")
    suspend fun deleteSpecialDay(date: String)

    @Query("DELETE FROM special_days WHERE date IN (:dates)")
    suspend fun deleteSpecialDays(dates: List<String>)
}
