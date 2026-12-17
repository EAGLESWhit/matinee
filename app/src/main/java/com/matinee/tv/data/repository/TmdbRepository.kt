package com.matinee.tv.data.repository

import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.model.EpisodeItem
import com.matinee.tv.data.model.GenreOption
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.model.MovieDetail
import com.matinee.tv.data.model.SeasonSummary
import com.matinee.tv.data.model.TvShowDetail
import com.matinee.tv.data.remote.TmdbApi
import com.matinee.tv.data.remote.model.TmdbMediaDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class HomeFeedData(
    val newOnDigital: List<MediaItem> = emptyList(),
    val trendingMovies: List<MediaItem> = emptyList(),
    val trendingTv: List<MediaItem> = emptyList(),
    val newEpisodesOnAir: List<MediaItem> = emptyList(),
    val popularMovies: List<MediaItem> = emptyList(),
    val popularTv: List<MediaItem> = emptyList(),
    val topRatedMovies: List<MediaItem> = emptyList(),
    val topRatedTv: List<MediaItem> = emptyList(),
    val netflixHighlights: List<MediaItem> = emptyList(),
    val primeVideoHighlights: List<MediaItem> = emptyList(),
    val appleTvHighlights: List<MediaItem> = emptyList()
)

class TmdbRepository(
    private val tmdbApi: TmdbApi,
    private val credentialManager: CredentialManager
) {

    val hasApiKey: Boolean
        get() = credentialManager.getTmdbApiKeySync().isNotBlank()

    suspend fun loadHomeFeed(): Result<HomeFeedData> = withContext(Dispatchers.IO) {
        if (!hasApiKey) {
            return@withContext Result.failure(
                IllegalStateException("TMDB API key is missing. Add it in Settings.")
            )
        }
        try {
            val today = LocalDate.now()
            val sixtyDaysAgo = today.minusDays(60)
            val formatter = DateTimeFormatter.ISO_LOCAL_DATE

            coroutineScope {
                val newDigitalDeferred = async {
                    safeCall {
                        tmdbApi.discoverMovies(
                            region = "US",
                            withReleaseType = "4",
                            releaseDateGte = sixtyDaysAgo.format(formatter),
                            releaseDateLte = today.format(formatter),
                            sortBy = "popularity.desc"
                        ).results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
                    }
                }
                val trendingMoviesDeferred = async {
                    safeCall {
                        tmdbApi.getTrendingMoviesWeek().results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
                    }
                }
                val trendingTvDeferred = async {
                    safeCall {
                        tmdbApi.getTrendingTvWeek().results.mapNotNull { it.toMediaItem(MediaType.TV) }
                    }
                }
                val onTheAirDeferred = async {
                    safeCall {
                        tmdbApi.getTvOnTheAir().results.mapNotNull { it.toMediaItem(MediaType.TV) }
                    }
                }
                val airingTodayDeferred = async {
                    safeCall {
                        tmdbApi.getTvAiringToday().results.mapNotNull { it.toMediaItem(MediaType.TV) }
                    }
                }
                val popularMoviesDeferred = async {
                    safeCall {
                        tmdbApi.getPopularMovies().results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
                    }
                }
                val popularTvDeferred = async {
                    safeCall {
                        tmdbApi.getPopularTv().results.mapNotNull { it.toMediaItem(MediaType.TV) }
                    }
                }
                val topRatedMoviesDeferred = async {
                    safeCall {
                        tmdbApi.getTopRatedMovies().results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
                    }
                }
                val topRatedTvDeferred = async {
                    safeCall {
                        tmdbApi.getTopRatedTv().results.mapNotNull { it.toMediaItem(MediaType.TV) }
                    }
                }
                val netflixDeferred = async { loadProviderHighlights("8") }
                val primeDeferred = async { loadProviderHighlights("9") }
                val appleDeferred = async { loadProviderHighlights("350") }

                val newDigital = newDigitalDeferred.await()
                val trendingMovies = trendingMoviesDeferred.await()
                val trendingTv = trendingTvDeferred.await()
                val mergedOnAir = (airingTodayDeferred.await() + onTheAirDeferred.await())
                    .distinctBy { it.id }
                    .sortedByDescending { it.originalLanguage == "en" }

                val feed = HomeFeedData(
                    newOnDigital = newDigital,
                    trendingMovies = trendingMovies,
                    trendingTv = trendingTv,
                    newEpisodesOnAir = mergedOnAir,
                    popularMovies = popularMoviesDeferred.await(),
                    popularTv = popularTvDeferred.await(),
                    topRatedMovies = topRatedMoviesDeferred.await(),
                    topRatedTv = topRatedTvDeferred.await(),
                    netflixHighlights = netflixDeferred.await(),
                    primeVideoHighlights = primeDeferred.await(),
                    appleTvHighlights = appleDeferred.await()
                )

                val hasAny = listOf(
                    feed.newOnDigital,
                    feed.trendingMovies,
                    feed.trendingTv,
                    feed.popularMovies,
                    feed.popularTv
                ).any { it.isNotEmpty() }

                if (hasAny) {
                    Result.success(feed)
                } else {
                    Result.failure(IllegalStateException("Unable to load catalog from TMDB right now."))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to load catalog. Check your internet connection."))
        }
    }

    private suspend fun loadProviderHighlights(providerId: String): List<MediaItem> = coroutineScope {
        val moviesDeferred = async {
            safeCall {
                tmdbApi.discoverMovies(
                    watchRegion = "US",
                    withWatchProviders = providerId,
                    sortBy = "popularity.desc"
                ).results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
            }
        }
        val tvDeferred = async {
            safeCall {
                tmdbApi.discoverTv(
                    watchRegion = "US",
                    withWatchProviders = providerId,
                    sortBy = "popularity.desc"
                ).results.mapNotNull { it.toMediaItem(MediaType.TV) }
            }
        }
        val movies = moviesDeferred.await()
        val tv = tvDeferred.await()
        val combined = mutableListOf<MediaItem>()
        val maxSize = maxOf(movies.size, tv.size)
        for (i in 0 until maxSize) {
            if (i < movies.size) combined.add(movies[i])
            if (i < tv.size) combined.add(tv[i])
        }
        combined.take(20)
    }

    suspend fun discoverByGenre(
        mediaType: MediaType,
        genreId: Int?,
        page: Int = 1
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        if (!hasApiKey) {
            return@withContext Result.failure(IllegalStateException("TMDB API key is missing."))
        }
        try {
            val genreParam = genreId?.toString()
            val items = when (mediaType) {
                MediaType.MOVIE -> {
                    if (genreParam == null) {
                        tmdbApi.getPopularMovies(page = page)
                    } else {
                        tmdbApi.discoverMovies(withGenres = genreParam, page = page)
                    }.results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
                }
                MediaType.TV -> {
                    if (genreParam == null) {
                        tmdbApi.getPopularTv(page = page)
                    } else {
                        tmdbApi.discoverTv(withGenres = genreParam, page = page)
                    }.results.mapNotNull { it.toMediaItem(MediaType.TV) }
                }
            }
            Result.success(items)
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to load titles right now."))
        }
    }

    suspend fun search(query: String): Result<Pair<List<MediaItem>, List<MediaItem>>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList<MediaItem>() to emptyList())
        if (!hasApiKey) {
            return@withContext Result.failure(IllegalStateException("TMDB API key is missing."))
        }
        try {
            coroutineScope {
                val moviesDeferred = async {
                    runCatching {
                        tmdbApi.searchMovies(query = trimmed).results.mapNotNull { it.toMediaItem(MediaType.MOVIE) }
                    }
                }
                val tvDeferred = async {
                    runCatching {
                        tmdbApi.searchTv(query = trimmed).results.mapNotNull { it.toMediaItem(MediaType.TV) }
                    }
                }
                val moviesResult = moviesDeferred.await()
                val tvResult = tvDeferred.await()
                if (moviesResult.isFailure && tvResult.isFailure) {
                    Result.failure(IllegalStateException("Search failed. Check your connection and try again."))
                } else {
                    Result.success(
                        moviesResult.getOrDefault(emptyList()) to tvResult.getOrDefault(emptyList())
                    )
                }
            }
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Search failed. Check your connection and try again."))
        }
    }

    suspend fun getMovieDetail(movieId: Int): Result<MovieDetail> = withContext(Dispatchers.IO) {
        try {
            val dto = tmdbApi.getMovieDetail(movieId)
            if (dto.adult == true) {
                return@withContext Result.failure(IllegalStateException("Title unavailable."))
            }
            Result.success(
                MovieDetail(
                    id = dto.id,
                    title = dto.title,
                    overview = dto.overview.orEmpty(),
                    posterPath = dto.posterPath,
                    backdropPath = dto.backdropPath,
                    releaseYear = dto.releaseDate?.take(4)?.takeIf { it.isNotBlank() },
                    runtimeMinutes = dto.runtime?.takeIf { it > 0 },
                    voteAverage = dto.voteAverage?.takeIf { it > 0.0 },
                    genres = dto.genres.map { it.name }
                )
            )
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to load movie details."))
        }
    }

    suspend fun getTvShowDetail(tvId: Int): Result<TvShowDetail> = withContext(Dispatchers.IO) {
        try {
            val dto = tmdbApi.getTvDetail(tvId)
            if (dto.adult == true) {
                return@withContext Result.failure(IllegalStateException("Title unavailable."))
            }
            val seasons = dto.seasons
                .filter { it.seasonNumber > 0 }
                .sortedBy { it.seasonNumber }
                .map {
                    SeasonSummary(
                        seasonNumber = it.seasonNumber,
                        name = it.name ?: "Season ${it.seasonNumber}",
                        episodeCount = it.episodeCount,
                        posterPath = it.posterPath
                    )
                }
            Result.success(
                TvShowDetail(
                    id = dto.id,
                    title = dto.name,
                    overview = dto.overview.orEmpty(),
                    posterPath = dto.posterPath,
                    backdropPath = dto.backdropPath,
                    releaseYear = dto.firstAirDate?.take(4)?.takeIf { it.isNotBlank() },
                    numberOfSeasons = dto.numberOfSeasons,
                    voteAverage = dto.voteAverage?.takeIf { it > 0.0 },
                    genres = dto.genres.map { it.name },
                    seasons = seasons
                )
            )
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to load TV show details."))
        }
    }

    suspend fun getSeasonEpisodes(tvId: Int, seasonNumber: Int): Result<List<EpisodeItem>> = withContext(Dispatchers.IO) {
        try {
            val dto = tmdbApi.getTvSeasonDetail(tvId, seasonNumber)
            val episodes = dto.episodes.map { ep ->
                EpisodeItem(
                    id = ep.id,
                    showId = tvId,
                    seasonNumber = ep.seasonNumber,
                    episodeNumber = ep.episodeNumber,
                    name = ep.name ?: "Episode ${ep.episodeNumber}",
                    overview = ep.overview.orEmpty(),
                    stillPath = ep.stillPath,
                    runtimeMinutes = ep.runtime?.takeIf { it > 0 },
                    airDate = ep.airDate?.takeIf { it.isNotBlank() },
                    voteAverage = ep.voteAverage?.takeIf { it > 0.0 }
                )
            }
            Result.success(episodes)
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to load season episodes."))
        }
    }

    fun genresFor(mediaType: MediaType): List<GenreOption> = when (mediaType) {
        MediaType.MOVIE -> listOf(
            GenreOption(null, "All Popular"),
            GenreOption(28, "Action"),
            GenreOption(35, "Comedy"),
            GenreOption(18, "Drama"),
            GenreOption(878, "Sci-Fi"),
            GenreOption(53, "Thriller"),
            GenreOption(27, "Horror"),
            GenreOption(10751, "Family"),
            GenreOption(16, "Animation"),
            GenreOption(99, "Documentary"),
            GenreOption(80, "Crime"),
            GenreOption(10749, "Romance")
        )
        MediaType.TV -> listOf(
            GenreOption(null, "All Popular"),
            GenreOption(10759, "Action & Adventure"),
            GenreOption(35, "Comedy"),
            GenreOption(18, "Drama"),
            GenreOption(10765, "Sci-Fi & Fantasy"),
            GenreOption(9648, "Mystery"),
            GenreOption(10751, "Family"),
            GenreOption(16, "Animation"),
            GenreOption(99, "Documentary"),
            GenreOption(80, "Crime"),
            GenreOption(10768, "War & Politics")
        )
    }

    private suspend fun safeCall(block: suspend () -> List<MediaItem>): List<MediaItem> {
        return try {
            block()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun TmdbMediaDto.toMediaItem(mediaType: MediaType): MediaItem? {
        if (adult == true) return null
        val displayTitle = (title ?: name)?.takeIf { it.isNotBlank() } ?: return null
        val year = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.isNotBlank() }
        return MediaItem(
            id = id,
            mediaType = mediaType,
            title = displayTitle,
            posterPath = posterPath,
            backdropPath = backdropPath,
            releaseYear = year,
            voteAverage = voteAverage?.takeIf { it > 0.0 },
            overview = overview.orEmpty(),
            originalLanguage = originalLanguage
        )
    }
}
