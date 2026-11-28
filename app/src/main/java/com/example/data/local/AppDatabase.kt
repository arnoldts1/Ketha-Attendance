package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        StudentEntity::class,
        AttendanceEntity::class,
        SpecialDayEntity::class,
        ClassScheduleEntity::class,
        SettingsEntity::class,
        SmsNotificationEntity::class,
        ClassDayScheduleEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun studentDao(): StudentDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun specialDayDao(): SpecialDayDao
    abstract fun classScheduleDao(): ClassScheduleDao
    abstract fun settingsDao(): SettingsDao
    abstract fun smsNotificationDao(): SmsNotificationDao
    abstract fun classDayScheduleDao(): ClassDayScheduleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE students ADD COLUMN isSyncedToSheets INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE settings ADD COLUMN defaultExportMethod TEXT NOT NULL DEFAULT 'THERMAL_PRINTER'")
                database.execSQL("ALTER TABLE settings ADD COLUMN autoPrintOnManifest INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE settings ADD COLUMN schoolName TEXT NOT NULL DEFAULT 'Ketha Academy'")
                database.execSQL("ALTER TABLE settings ADD COLUMN posPaperWidthMm INTEGER NOT NULL DEFAULT 48")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE students ADD COLUMN parentPhone TEXT NOT NULL DEFAULT ''")
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS sms_notifications (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        date TEXT NOT NULL,
                        rfid TEXT NOT NULL,
                        studentName TEXT NOT NULL,
                        studentClass TEXT NOT NULL,
                        parentPhone TEXT NOT NULL,
                        eventType TEXT NOT NULL,
                        messageBody TEXT NOT NULL,
                        status TEXT NOT NULL,
                        attempts INTEGER NOT NULL DEFAULT 1,
                        lastAttemptTime INTEGER NOT NULL,
                        errorMessage TEXT
                    )
                """.trimIndent())
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sms_notifications_rfid_date_eventType ON sms_notifications(rfid, date, eventType)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_sms_notifications_status ON sms_notifications(status)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS class_day_schedules (
                        className TEXT NOT NULL,
                        dayOfWeek INTEGER NOT NULL,
                        dayName TEXT NOT NULL,
                        isStudyDay INTEGER NOT NULL DEFAULT 1,
                        startTime TEXT NOT NULL DEFAULT '08:00',
                        endTime TEXT NOT NULL DEFAULT '15:00',
                        gracePeriodMinutes INTEGER NOT NULL DEFAULT 15,
                        PRIMARY KEY(className, dayOfWeek)
                    )
                """.trimIndent())
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nfc_attendance_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
