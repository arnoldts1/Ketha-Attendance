package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "special_days")
data class SpecialDayEntity(
    @PrimaryKey val date: String, // Format YYYY-MM-DD
    val title: String,
    val type: String // "HOLIDAY" or "VACANCY"
)
