package com.matinee.tv.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RatingsCacheEntity::class,
        LetterboxdRatingEntity::class,
        WatchlistItemEntity::class,
        PlaybackProgressEntity::class,
        WatchedItemEntity::class,
        UserRatingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MatineeDatabase : RoomDatabase() {
    abstract fun ratingsCacheDao(): RatingsCacheDao
    abstract fun letterboxdRatingDao(): LetterboxdRatingDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun watchedItemDao(): WatchedItemDao
    abstract fun userRatingDao(): UserRatingDao

    companion object {
        fun create(context: Context): MatineeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                MatineeDatabase::class.java,
                "matinee.db"
            ).build()
        }
    }
}
