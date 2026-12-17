package com.matinee.tv.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "ratings_cache",
    primaryKeys = ["mediaType", "tmdbId"]
)
data class RatingsCacheEntity(
    val mediaType: String,
    val tmdbId: Int,
    val rtCriticScore: Int?,
    val rtAudienceScore: Int?,
    val letterboxdScore: Double?,
    val fetchedAt: Long
)

@Dao
interface RatingsCacheDao {
    @Query("SELECT * FROM ratings_cache WHERE mediaType = :mediaType AND tmdbId = :tmdbId LIMIT 1")
    suspend fun getRating(mediaType: String, tmdbId: Int): RatingsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RatingsCacheEntity)
}

@Entity(tableName = "letterboxd_profile_ratings")
data class LetterboxdRatingEntity(
    @androidx.room.PrimaryKey
    val tmdbId: Int,
    val filmTitle: String,
    val filmYear: Int?,
    val memberRating: Double?,
    val reviewedAt: Long,
    val posterPath: String?
)

@Dao
interface LetterboxdRatingDao {
    @Query("SELECT * FROM letterboxd_profile_ratings ORDER BY reviewedAt DESC")
    fun observeAllOrdered(): Flow<List<LetterboxdRatingEntity>>

    @Query("SELECT * FROM letterboxd_profile_ratings WHERE tmdbId = :tmdbId LIMIT 1")
    fun observeByTmdbId(tmdbId: Int): Flow<LetterboxdRatingEntity?>

    @Query("SELECT * FROM letterboxd_profile_ratings WHERE tmdbId = :tmdbId LIMIT 1")
    suspend fun getByTmdbId(tmdbId: Int): LetterboxdRatingEntity?

    @Query("SELECT * FROM letterboxd_profile_ratings WHERE posterPath IS NULL ORDER BY reviewedAt DESC LIMIT :limit")
    suspend fun getMissingPosters(limit: Int): List<LetterboxdRatingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LetterboxdRatingEntity>)

    @Query("UPDATE letterboxd_profile_ratings SET posterPath = :posterPath WHERE tmdbId = :tmdbId")
    suspend fun updatePosterPath(tmdbId: Int, posterPath: String)
}

@Entity(
    tableName = "watchlist_items",
    primaryKeys = ["mediaType", "tmdbId"]
)
data class WatchlistItemEntity(
    val mediaType: String,
    val tmdbId: Int,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseYear: String?,
    val voteAverage: Double?,
    val addedAt: Long
)

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist_items ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistItemEntity>>

    @Query("SELECT * FROM watchlist_items WHERE mediaType = :mediaType ORDER BY addedAt DESC")
    fun observeByType(mediaType: String): Flow<List<WatchlistItemEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist_items WHERE mediaType = :mediaType AND tmdbId = :tmdbId)")
    fun observeIsInWatchlist(mediaType: String, tmdbId: Int): Flow<Boolean>

    @Query("SELECT * FROM watchlist_items WHERE mediaType = :mediaType AND tmdbId = :tmdbId LIMIT 1")
    suspend fun getItem(mediaType: String, tmdbId: Int): WatchlistItemEntity?

    @Query("SELECT * FROM watchlist_items WHERE posterPath IS NULL")
    suspend fun getMissingPosters(): List<WatchlistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchlistItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WatchlistItemEntity>)

    @Query("DELETE FROM watchlist_items WHERE mediaType = :mediaType AND tmdbId = :tmdbId")
    suspend fun delete(mediaType: String, tmdbId: Int)
}

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
    @androidx.room.PrimaryKey
    val id: String,
    val mediaType: String,
    val tmdbId: Int,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val title: String,
    val episodeTitle: String?,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseYear: String?,
    val progressPercent: Float,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long
)

@Dao
interface PlaybackProgressDao {
    @Query("SELECT * FROM playback_progress WHERE progressPercent >= 2.0 AND progressPercent < 85.0 ORDER BY updatedAt DESC")
    fun observeContinueWatching(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE mediaType = 'movie' AND tmdbId = :tmdbId LIMIT 1")
    fun observeForMovie(tmdbId: Int): Flow<PlaybackProgressEntity?>

    @Query("SELECT * FROM playback_progress WHERE mediaType = 'tv' AND tmdbId = :tmdbId")
    fun observeForShow(tmdbId: Int): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaybackProgressEntity?

    @Query("SELECT * FROM playback_progress WHERE posterPath IS NULL")
    suspend fun getMissingPosters(): List<PlaybackProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaybackProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PlaybackProgressEntity>)

    @Query("DELETE FROM playback_progress WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Entity(tableName = "watched_items")
data class WatchedItemEntity(
    @androidx.room.PrimaryKey
    val id: String,
    val mediaType: String,
    val tmdbId: Int,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val watchedAt: Long
)

@Dao
interface WatchedItemDao {
    @Query("SELECT EXISTS(SELECT 1 FROM watched_items WHERE id = 'movie:' || :tmdbId)")
    fun observeIsMovieWatched(tmdbId: Int): Flow<Boolean>

    @Query("SELECT * FROM watched_items WHERE mediaType = 'tv' AND tmdbId = :tmdbId")
    fun observeWatchedEpisodes(tmdbId: Int): Flow<List<WatchedItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WatchedItemEntity>)
}

@Entity(
    tableName = "user_ratings",
    primaryKeys = ["mediaType", "tmdbId"]
)
data class UserRatingEntity(
    val mediaType: String,
    val tmdbId: Int,
    val stars: Double,
    val ratedAt: Long
)

@Dao
interface UserRatingDao {
    @Query("SELECT * FROM user_ratings WHERE mediaType = :mediaType AND tmdbId = :tmdbId LIMIT 1")
    fun observeRating(mediaType: String, tmdbId: Int): Flow<UserRatingEntity?>

    @Query("SELECT * FROM user_ratings WHERE mediaType = :mediaType AND tmdbId = :tmdbId LIMIT 1")
    suspend fun getRating(mediaType: String, tmdbId: Int): UserRatingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserRatingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<UserRatingEntity>)

    @Query("DELETE FROM user_ratings WHERE mediaType = :mediaType AND tmdbId = :tmdbId")
    suspend fun delete(mediaType: String, tmdbId: Int)
}
