package com.dct.gps1.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// OPRAVA: Pridaná nová entita a zvýšená verzia na 4
@Database(entities = [Track::class, TrackPoint::class, CalibratedPoint::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun trackDao(): TrackDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gps_database"
                )
                .fallbackToDestructiveMigration() // Pri zmene verzie zmaže a vytvorí novú DB
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}