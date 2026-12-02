package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [WidgetEntity::class], version = 5, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun widgetDao(): WidgetDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE widgets ADD COLUMN refreshIntervalMinutes INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE widgets ADD COLUMN refreshIntervalSeconds INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE widgets SET refreshIntervalSeconds = refreshIntervalMinutes * 60 WHERE refreshIntervalMinutes > 0"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE widgets ADD COLUMN refreshIntervalMillis INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    UPDATE widgets SET refreshIntervalMillis = CASE
                        WHEN refreshIntervalSeconds > 0 THEN refreshIntervalSeconds * 1000
                        WHEN refreshIntervalMinutes > 0 THEN refreshIntervalMinutes * 60000
                        ELSE 0
                    END
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE widgets ADD COLUMN phpCode TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "widgetcraft.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
