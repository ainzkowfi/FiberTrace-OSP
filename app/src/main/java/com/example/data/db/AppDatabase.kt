package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FiberRouteEntity::class,
        FiberVertexEntity::class,
        AssetPinEntity::class,
        RepairLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun fiberDao(): FiberDao
}

object DatabaseProvider {
    @Volatile
    private var instance: AppDatabase? = null

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE asset_pins ADD COLUMN loopMeters REAL NOT NULL DEFAULT 0.0")
        }
    }

    fun get(context: Context): AppDatabase {
        return instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "fiber_trace_plant.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
