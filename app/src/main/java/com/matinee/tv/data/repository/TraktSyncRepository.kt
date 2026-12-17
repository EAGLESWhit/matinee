package com.matinee.tv.data.repository

import com.matinee.tv.BuildConfig
import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.local.db.PlaybackProgressDao
import com.matinee.tv.data.local.db.PlaybackProgressEntity
import com.matinee.tv.data.local.db.UserRatingDao
import com.matinee.tv.data.local.db.UserRatingEntity
import com.matinee.tv.data.local.db.WatchedItemDao
import com.matinee.tv.data.local.db.WatchedItemEntity
import com.matinee.tv.data.local.db.WatchlistDao
import com.matinee.tv.data.local.db.WatchlistItemEntity
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.remote.TmdbApi
import com.matinee.tv.data.remote.TraktApi
import com.matinee.tv.data.remote.TraktAuthApi
import com.matinee.tv.data.remote.model.TraktRatedSyncEntry
import com.matinee.tv.data.remote.model.TraktRatingsMutationRequest
import com.matinee.tv.data.remote.model.TraktScrobbleEpisodeDto
import com.matinee.tv.data.remote.model.TraktScrobbleRequest
import com.matinee.tv.data.remote.model.TraktSyncIdsObject
import com.matinee.tv.data.remote.model.TraktTmdbOnlyIds
import com.matinee.tv.data.remote.model.TraktWatchlistMutationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

enum class ScrobbleAction {
    START,
    PAUSE,
    STOP
}

class TraktSyncRepository(
    private val credentialManager: CredentialManager,
    private val traktAuthApi: TraktAuthApi,
    private val traktApi: TraktApi,
    private val tmdbApi: TmdbApi,
    private val watchlistDao: WatchlistDao,
    private val playbackProgressDao: PlaybackProgressDao,
    private val watchedItemDao: WatchedItemDao,
    private val userRatingDao: UserRatingDao
) {
    private val syncMutex = Mutex()

    fun observeContinueWatching(): Flow<List<PlaybackProgressEntity>> =
        playbackProgressDao.observeContinueWatching()

    fun observeWatchlist(filterType: MediaType?): Flow<List<WatchlistItemEntity>> =
        if (filterType == null) {
            watchlistDao.observeAll()
        } else {
            watchlistDao.observeByType(filterType.apiValue)
        }

    fun observeIsInWatchlist(mediaType: MediaType, tmdbId: Int): Flow<Boolean> =
        watchlistDao.observeIsInWatchlist(mediaType.apiValue, tmdbId)

    fun observeMovieWatched(tmdbId: Int): Flow<Boolean> =
        watchedItemDao.observeIsMovieWatched(tmdbId)

    fun observeWatchedEpisodes(tmdbId: Int): Flow<Set<Pair<Int, Int>>> =
        watchedItemDao.observeWatchedEpisodes(tmdbId).map { list ->
            list.mapNotNull { item ->
                val s = item.seasonNumber
                val e = item.episodeNumber
                if (s != null && e != null) s to e else null
            }.toSet()
        }

    fun observeMovieProgress(tmdbId: Int): Flow<PlaybackProgressEntity?> =
        playbackProgressDao.observeForMovie(tmdbId)

    fun observeShowProgress(tmdbId: Int): Flow<Map<Pair<Int, Int>, PlaybackProgressEntity>> =
        playbackProgressDao.observeForShow(tmdbId).map { list ->
            list.mapNotNull { item ->
                val s = item.seasonNumber
                val e = item.episodeNumber
                if (s != null && e != null) (s to e) to item else null
            }.toMap()
        }

    fun observeUserRating(mediaType: MediaType, tmdbId: Int): Flow<Double?> =
        userRatingDao.observeRating(mediaType.apiValue, tmdbId).map { it?.stars }

    suspend fun syncFromTraktIfConnected() = withContext(Dispatchers.IO) {
        if (credentialManager.getTraktClientId().isBlank()) return@withContext
        val accessToken = credentialManager.getValidTraktAccessToken(traktAuthApi) ?: return@withContext
        val authHeader = "Bearer $accessToken"

        syncMutex.withLock {
            try {
                // Lightweight check on last_activities first
                val activitiesResp = traktApi.getLastActivities(authHeader)
                if (!activitiesResp.isSuccessful) return@withLock

                coroutineScope {
                    val playbackDef = async { runCatching { traktApi.getPlayback(authHeader) }.getOrNull() }
                    val watchedMoviesDef = async { runCatching { traktApi.getWatchedMovies(authHeader) }.getOrNull() }
                    val watchedShowsDef = async { runCatching { traktApi.getWatchedShows(authHeader) }.getOrNull() }
                    val ratedMoviesDef = async { runCatching { traktApi.getMovieRatings(authHeader) }.getOrNull() }
                    val ratedShowsDef = async { runCatching { traktApi.getShowRatings(authHeader) }.getOrNull() }
                    val watchlistMoviesDef = async { runCatching { traktApi.getMovieWatchlist(authHeader) }.getOrNull() }
                    val watchlistShowsDef = async { runCatching { traktApi.getShowWatchlist(authHeader) }.getOrNull() }

                    playbackDef.await()?.body()?.let { mergePlayback(it) }

                    val watchedEntities = mutableListOf<WatchedItemEntity>()
                    watchedMoviesDef.await()?.body()?.forEach { wm ->
                        val tmdbId = wm.movie?.ids?.tmdb ?: return@forEach
                        watchedEntities.add(
                            WatchedItemEntity(
                                id = "movie:$tmdbId",
                                mediaType = MediaType.MOVIE.apiValue,
                                tmdbId = tmdbId,
                                seasonNumber = null,
                                episodeNumber = null,
                                watchedAt = parseIsoMillis(wm.lastWatchedAt)
                            )
                        )
                    }
                    watchedShowsDef.await()?.body()?.forEach { ws ->
                        val showTmdbId = ws.show?.ids?.tmdb ?: return@forEach
                        ws.seasons.orEmpty().forEach { season ->
                            val sNum = season.number ?: return@forEach
                            season.episodes.orEmpty().forEach { ep ->
                                val eNum = ep.number ?: return@forEach
                                watchedEntities.add(
                                    WatchedItemEntity(
                                        id = "tv:$showTmdbId:S${sNum}E${eNum}",
                                        mediaType = MediaType.TV.apiValue,
                                        tmdbId = showTmdbId,
                                        seasonNumber = sNum,
                                        episodeNumber = eNum,
                                        watchedAt = parseIsoMillis(ep.lastWatchedAt ?: ws.lastWatchedAt)
                                    )
                                )
                            }
                        }
                    }
                    if (watchedEntities.isNotEmpty()) {
                        watchedItemDao.upsertAll(watchedEntities)
                    }

                    val ratingEntities = mutableListOf<UserRatingEntity>()
                    ratedMoviesDef.await()?.body()?.forEach { rm ->
                        val tmdbId = rm.movie?.ids?.tmdb ?: return@forEach
                        val score = rm.rating ?: return@forEach
                        val remoteTs = parseIsoMillis(rm.ratedAt)
                        val existing = userRatingDao.getRating(MediaType.MOVIE.apiValue, tmdbId)
                        if (existing == null || remoteTs >= existing.ratedAt) {
                            ratingEntities.add(
                                UserRatingEntity(
                                    mediaType = MediaType.MOVIE.apiValue,
                                    tmdbId = tmdbId,
                                    stars = (score / 2.0).coerceIn(0.5, 5.0),
                                    ratedAt = remoteTs
                                )
                            )
                        }
                    }
                    ratedShowsDef.await()?.body()?.forEach { rs ->
                        val tmdbId = rs.show?.ids?.tmdb ?: return@forEach
                        val score = rs.rating ?: return@forEach
                        val remoteTs = parseIsoMillis(rs.ratedAt)
                        val existing = userRatingDao.getRating(MediaType.TV.apiValue, tmdbId)
                        if (existing == null || remoteTs >= existing.ratedAt) {
                            ratingEntities.add(
                                UserRatingEntity(
                                    mediaType = MediaType.TV.apiValue,
                                    tmdbId = tmdbId,
                                    stars = (score / 2.0).coerceIn(0.5, 5.0),
                                    ratedAt = remoteTs
                                )
                            )
                        }
                    }
                    if (ratingEntities.isNotEmpty()) {
                        userRatingDao.upsertAll(ratingEntities)
                    }

                    val watchlistEntities = mutableListOf<WatchlistItemEntity>()
                    watchlistMoviesDef.await()?.body()?.forEach { wm ->
                        val movie = wm.movie ?: return@forEach
                        val tmdbId = movie.ids?.tmdb ?: return@forEach
                        val existing = watchlistDao.getItem(MediaType.MOVIE.apiValue, tmdbId)
                        val remoteTs = parseIsoMillis(wm.listedAt)
                        if (existing == null || remoteTs >= existing.addedAt) {
                            watchlistEntities.add(
                                WatchlistItemEntity(
                                    mediaType = MediaType.MOVIE.apiValue,
                                    tmdbId = tmdbId,
                                    title = movie.title ?: existing?.title ?: "Untitled",
                                    posterPath = existing?.posterPath,
                                    backdropPath = existing?.backdropPath,
                                    releaseYear = movie.year?.toString() ?: existing?.releaseYear,
                                    voteAverage = existing?.voteAverage,
                                    addedAt = remoteTs
                                )
                            )
                        }
                    }
                    watchlistShowsDef.await()?.body()?.forEach { ws ->
                        val show = ws.show ?: return@forEach
                        val tmdbId = show.ids?.tmdb ?: return@forEach
                        val existing = watchlistDao.getItem(MediaType.TV.apiValue, tmdbId)
                        val remoteTs = parseIsoMillis(ws.listedAt)
                        if (existing == null || remoteTs >= existing.addedAt) {
                            watchlistEntities.add(
                                WatchlistItemEntity(
                                    mediaType = MediaType.TV.apiValue,
                                    tmdbId = tmdbId,
                                    title = show.title ?: existing?.title ?: "Untitled",
                                    posterPath = existing?.posterPath,
                                    backdropPath = existing?.backdropPath,
                                    releaseYear = show.year?.toString() ?: existing?.releaseYear,
                                    voteAverage = existing?.voteAverage,
                                    addedAt = remoteTs
                                )
                            )
                        }
                    }
                    if (watchlistEntities.isNotEmpty()) {
                        watchlistDao.upsertAll(watchlistEntities)
                    }

                    hydrateMissingMetadata()
                    credentialManager.setLastTraktSyncMs(System.currentTimeMillis())
                }
            } catch (_: Exception) {
                // Best-effort sync; keep local Room state intact
            }
        }
    }

    private suspend fun mergePlayback(remotePlayback: List<com.matinee.tv.data.remote.model.TraktPlaybackDto>) {
        val entities = mutableListOf<PlaybackProgressEntity>()
        for (item in remotePlayback) {
            val remoteTs = parseIsoMillis(item.pausedAt)
            if (item.type == "movie" && item.movie?.ids?.tmdb != null) {
                val tmdbId = item.movie.ids.tmdb
                val id = "movie:$tmdbId"
                val existing = playbackProgressDao.getById(id)
                if (existing == null || remoteTs >= existing.updatedAt) {
                    entities.add(
                        PlaybackProgressEntity(
                            id = id,
                            mediaType = MediaType.MOVIE.apiValue,
                            tmdbId = tmdbId,
                            seasonNumber = null,
                            episodeNumber = null,
                            title = item.movie.title ?: existing?.title ?: "Movie",
                            episodeTitle = null,
                            posterPath = existing?.posterPath,
                            backdropPath = existing?.backdropPath,
                            releaseYear = item.movie.year?.toString() ?: existing?.releaseYear,
                            progressPercent = item.progress,
                            positionMs = existing?.positionMs ?: 0L,
                            durationMs = existing?.durationMs ?: 0L,
                            updatedAt = remoteTs
                        )
                    )
                }
            } else if (item.type == "episode" && item.show?.ids?.tmdb != null && item.episode != null) {
                val showTmdbId = item.show.ids.tmdb
                val season = item.episode.season ?: continue
                val episode = item.episode.number ?: continue
                val id = "tv:$showTmdbId:S${season}E${episode}"
                val existing = playbackProgressDao.getById(id)
                if (existing == null || remoteTs >= existing.updatedAt) {
                    entities.add(
                        PlaybackProgressEntity(
                            id = id,
                            mediaType = MediaType.TV.apiValue,
                            tmdbId = showTmdbId,
                            seasonNumber = season,
                            episodeNumber = episode,
                            title = item.show.title ?: existing?.title ?: "TV Show",
                            episodeTitle = item.episode.title ?: existing?.episodeTitle,
                            posterPath = existing?.posterPath,
                            backdropPath = existing?.backdropPath,
                            releaseYear = item.show.year?.toString() ?: existing?.releaseYear,
                            progressPercent = item.progress,
                            positionMs = existing?.positionMs ?: 0L,
                            durationMs = existing?.durationMs ?: 0L,
                            updatedAt = remoteTs
                        )
                    )
                }
            }
        }
        if (entities.isNotEmpty()) {
            playbackProgressDao.upsertAll(entities)
        }
    }

    private suspend fun hydrateMissingMetadata() {
        if (credentialManager.getTmdbApiKey().isBlank()) return
        for (item in watchlistDao.getMissingPosters().take(20)) {
            runCatching {
                if (item.mediaType == MediaType.MOVIE.apiValue) {
                    val detail = tmdbApi.getMovieDetail(item.tmdbId)
                    watchlistDao.upsert(
                        item.copy(
                            title = detail.title,
                            posterPath = detail.posterPath,
                            backdropPath = detail.backdropPath,
                            releaseYear = detail.releaseDate?.take(4),
                            voteAverage = detail.voteAverage
                        )
                    )
                } else {
                    val detail = tmdbApi.getTvDetail(item.tmdbId)
                    watchlistDao.upsert(
                        item.copy(
                            title = detail.name,
                            posterPath = detail.posterPath,
                            backdropPath = detail.backdropPath,
                            releaseYear = detail.firstAirDate?.take(4),
                            voteAverage = detail.voteAverage
                        )
                    )
                }
            }
        }
        for (item in playbackProgressDao.getMissingPosters().take(15)) {
            runCatching {
                if (item.mediaType == MediaType.MOVIE.apiValue) {
                    val detail = tmdbApi.getMovieDetail(item.tmdbId)
                    playbackProgressDao.upsert(
                        item.copy(
                            title = detail.title,
                            posterPath = detail.posterPath,
                            backdropPath = detail.backdropPath,
                            releaseYear = detail.releaseDate?.take(4)
                        )
                    )
                } else {
                    val detail = tmdbApi.getTvDetail(item.tmdbId)
                    playbackProgressDao.upsert(
                        item.copy(
                            title = detail.name,
                            posterPath = detail.posterPath,
                            backdropPath = detail.backdropPath,
                            releaseYear = detail.firstAirDate?.take(4)
                        )
                    )
                }
            }
        }
    }

    suspend fun toggleWatchlist(item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        val typeKey = item.mediaType.apiValue
        val existing = watchlistDao.getItem(typeKey, item.id)
        val nowAdded: Boolean
        if (existing != null) {
            watchlistDao.delete(typeKey, item.id)
            nowAdded = false
        } else {
            watchlistDao.upsert(
                WatchlistItemEntity(
                    mediaType = typeKey,
                    tmdbId = item.id,
                    title = item.title,
                    posterPath = item.posterPath,
                    backdropPath = item.backdropPath,
                    releaseYear = item.releaseYear,
                    voteAverage = item.voteAverage,
                    addedAt = System.currentTimeMillis()
                )
            )
            nowAdded = true
        }

        if (credentialManager.getTraktClientId().isNotBlank()) {
            val token = credentialManager.getValidTraktAccessToken(traktAuthApi)
            if (token != null) {
                val payload = if (item.mediaType == MediaType.MOVIE) {
                    TraktWatchlistMutationRequest(movies = listOf(TraktSyncIdsObject(TraktTmdbOnlyIds(item.id))))
                } else {
                    TraktWatchlistMutationRequest(shows = listOf(TraktSyncIdsObject(TraktTmdbOnlyIds(item.id))))
                }
                runCatching {
                    if (nowAdded) {
                        traktApi.addToWatchlist("Bearer $token", payload)
                    } else {
                        traktApi.removeFromWatchlist("Bearer $token", payload)
                    }
                }
            }
        }

        nowAdded
    }

    suspend fun setUserRating(mediaType: MediaType, tmdbId: Int, stars: Double) = withContext(Dispatchers.IO) {
        val clampedStars = stars.coerceIn(0.5, 5.0)
        val now = System.currentTimeMillis()
        userRatingDao.upsert(
            UserRatingEntity(
                mediaType = mediaType.apiValue,
                tmdbId = tmdbId,
                stars = clampedStars,
                ratedAt = now
            )
        )

        if (credentialManager.getTraktClientId().isNotBlank()) {
            val token = credentialManager.getValidTraktAccessToken(traktAuthApi)
            if (token != null) {
                val traktScore = (clampedStars * 2).toInt().coerceIn(1, 10)
                val entry = TraktRatedSyncEntry(rating = traktScore, ids = TraktTmdbOnlyIds(tmdbId))
                val payload = if (mediaType == MediaType.MOVIE) {
                    TraktRatingsMutationRequest(movies = listOf(entry))
                } else {
                    TraktRatingsMutationRequest(shows = listOf(entry))
                }
                runCatching { traktApi.addRatings("Bearer $token", payload) }
            }
        }
    }

    suspend fun clearUserRating(mediaType: MediaType, tmdbId: Int) = withContext(Dispatchers.IO) {
        userRatingDao.delete(mediaType.apiValue, tmdbId)

        if (credentialManager.getTraktClientId().isNotBlank()) {
            val token = credentialManager.getValidTraktAccessToken(traktAuthApi)
            if (token != null) {
                val entry = TraktRatedSyncEntry(ids = TraktTmdbOnlyIds(tmdbId))
                val payload = if (mediaType == MediaType.MOVIE) {
                    TraktRatingsMutationRequest(movies = listOf(entry))
                } else {
                    TraktRatingsMutationRequest(shows = listOf(entry))
                }
                runCatching { traktApi.removeRatings("Bearer $token", payload) }
            }
        }
    }

    suspend fun getSavedPlaybackProgress(target: EasynewsSearchTarget): PlaybackProgressEntity? =
        withContext(Dispatchers.IO) {
            playbackProgressDao.getById(progressKey(target))
        }

    suspend fun savePlaybackProgress(
        target: EasynewsSearchTarget,
        positionMs: Long,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || positionMs < 0L) return@withContext
        val progressPercent = ((positionMs.toFloat() / durationMs.toFloat()) * 100f).coerceIn(0f, 100f)
        val key = progressKey(target)
        val existing = playbackProgressDao.getById(key)
        val now = System.currentTimeMillis()

        val entity = when (target) {
            is EasynewsSearchTarget.Movie -> PlaybackProgressEntity(
                id = key,
                mediaType = MediaType.MOVIE.apiValue,
                tmdbId = target.tmdbId,
                seasonNumber = null,
                episodeNumber = null,
                title = target.title,
                episodeTitle = null,
                posterPath = target.posterPath ?: existing?.posterPath,
                backdropPath = target.backdropPath ?: existing?.backdropPath,
                releaseYear = target.releaseYear?.toString() ?: existing?.releaseYear,
                progressPercent = progressPercent,
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAt = now
            )

            is EasynewsSearchTarget.Episode -> PlaybackProgressEntity(
                id = key,
                mediaType = MediaType.TV.apiValue,
                tmdbId = target.showId,
                seasonNumber = target.seasonNumber,
                episodeNumber = target.episodeNumber,
                title = target.showTitle,
                episodeTitle = target.episodeName,
                posterPath = target.posterPath ?: existing?.posterPath,
                backdropPath = target.backdropPath ?: existing?.backdropPath,
                releaseYear = target.showReleaseYear ?: existing?.releaseYear,
                progressPercent = progressPercent,
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAt = now
            )
        }

        playbackProgressDao.upsert(entity)

        if (progressPercent >= 80f) {
            val watchedEntity = when (target) {
                is EasynewsSearchTarget.Movie -> WatchedItemEntity(
                    id = "movie:${target.tmdbId}",
                    mediaType = MediaType.MOVIE.apiValue,
                    tmdbId = target.tmdbId,
                    seasonNumber = null,
                    episodeNumber = null,
                    watchedAt = now
                )

                is EasynewsSearchTarget.Episode -> WatchedItemEntity(
                    id = "tv:${target.showId}:S${target.seasonNumber}E${target.episodeNumber}",
                    mediaType = MediaType.TV.apiValue,
                    tmdbId = target.showId,
                    seasonNumber = target.seasonNumber,
                    episodeNumber = target.episodeNumber,
                    watchedAt = now
                )
            }
            watchedItemDao.upsertAll(listOf(watchedEntity))
        }
    }

    suspend fun scrobble(
        target: EasynewsSearchTarget,
        action: ScrobbleAction,
        progressPercent: Float
    ) = withContext(Dispatchers.IO) {
        val clamped = progressPercent.coerceIn(0f, 100f)
        if (action == ScrobbleAction.STOP && clamped < 1f) return@withContext
        if (credentialManager.getTraktClientId().isBlank()) return@withContext

        val token = credentialManager.getValidTraktAccessToken(traktAuthApi) ?: return@withContext
        val authHeader = "Bearer $token"
        val request = when (target) {
            is EasynewsSearchTarget.Movie -> TraktScrobbleRequest(
                movie = TraktSyncIdsObject(TraktTmdbOnlyIds(target.tmdbId)),
                progress = clamped
            )

            is EasynewsSearchTarget.Episode -> TraktScrobbleRequest(
                show = TraktSyncIdsObject(TraktTmdbOnlyIds(target.showId)),
                episode = TraktScrobbleEpisodeDto(
                    season = target.seasonNumber,
                    number = target.episodeNumber
                ),
                progress = clamped
            )
        }

        runCatching {
            when (action) {
                ScrobbleAction.START -> traktApi.scrobbleStart(authHeader, request)
                ScrobbleAction.PAUSE -> traktApi.scrobblePause(authHeader, request)
                ScrobbleAction.STOP -> traktApi.scrobbleStop(authHeader, request)
            }
        }
    }

    private fun progressKey(target: EasynewsSearchTarget): String = when (target) {
        is EasynewsSearchTarget.Movie -> "movie:${target.tmdbId}"
        is EasynewsSearchTarget.Episode -> "tv:${target.showId}:S${target.seasonNumber}E${target.episodeNumber}"
    }

    private fun parseIsoMillis(iso: String?): Long {
        if (iso.isNullOrBlank()) return System.currentTimeMillis()
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }
}
