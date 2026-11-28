package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val webAppUrl: String = "",
    val appPin: String = "",
    val autoLockMinutes: Int = 5,
    val backgroundServiceEnabled: Boolean = false,
    val tapCooldownMinutes: Int = 10,
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 587,
    val smtpEmail: String = "",
    val smtpPassword: String = "",
    val defaultStartTime: String = "08:00",
    val defaultEndTime: String = "15:00",
    val isSetupCompleted: Boolean = false,
    val defaultExportMethod: String = "THERMAL_PRINTER",
    val autoPrintOnManifest: Boolean = false,
    val schoolName: String = "Ketha Academy",
    val posPaperWidthMm: Int = 48
)
