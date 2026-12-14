package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlaybackHistoryEntity::class,
        PlaylistEntity::class,
        PlaylistVideoCrossRef::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PrismPlayDatabase : RoomDatabase() {
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var instance: PrismPlayDatabase? = null

        fun getInstance(context: Context): PrismPlayDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PrismPlayDatabase::class.java,
                    "prismplay_database"
                ).build().also { instance = it }
            }
        }
    }
}
