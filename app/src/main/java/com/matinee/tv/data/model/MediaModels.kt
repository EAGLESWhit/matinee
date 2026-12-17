package com.matinee.tv.data.model

enum class MediaType(val apiValue: String) {
    MOVIE("movie"),
    TV("tv");

    companion object {
        fun fromString(value: String): MediaType =
            if (value.equals("tv", ignoreCase = true) || value.equals("show", ignoreCase = true)) TV else MOVIE
    }
}

data class MediaItem(
    val id: Int,
    val mediaType: MediaType,
    val title: String,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val releaseYear: String? = null,
    val voteAverage: Double? = null,
    val overview: String = "",
    val originalLanguage: String? = null,
    val mattRating: Double? = null,
    val progressPercent: Float? = null,
    val subtitle: String? = null
)

data class MovieDetail(
    val id: Int,
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseYear: String?,
    val runtimeMinutes: Int?,
    val voteAverage: Double?,
    val genres: List<String>
)

data class TvShowDetail(
    val id: Int,
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseYear: String?,
    val numberOfSeasons: Int,
    val voteAverage: Double?,
    val genres: List<String>,
    val seasons: List<SeasonSummary>
)

data class SeasonSummary(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val posterPath: String?
)

data class EpisodeItem(
    val id: Int,
    val showId: Int,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val name: String,
    val overview: String,
    val stillPath: String?,
    val runtimeMinutes: Int?,
    val airDate: String?,
    val voteAverage: Double?
)

data class ExternalRatings(
    val rtCritic: Int? = null,
    val rtAudience: Int? = null,
    val letterboxdCommunity: Double? = null
)

data class GenreOption(
    val id: Int?,
    val name: String
)

object TmdbImageUtils {
    private const val IMAGE_BASE = "https://image.tmdb.org/t/p/"

    fun posterUrl(path: String?, size: String = "w342"): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }

    fun backdropUrl(path: String?, size: String = "w1280"): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }

    fun stillUrl(path: String?, size: String = "w500"): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE$size$it" }
}
