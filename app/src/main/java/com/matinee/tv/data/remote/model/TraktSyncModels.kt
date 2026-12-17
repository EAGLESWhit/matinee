package com.matinee.tv.data.remote.model

import com.google.gson.annotations.SerializedName

data class TraktIdsDto(
    @SerializedName("trakt") val trakt: Int? = null,
    @SerializedName("slug") val slug: String? = null,
    @SerializedName("imdb") val imdb: String? = null,
    @SerializedName("tmdb") val tmdb: Int? = null
)

data class TraktMovieDto(
    @SerializedName("title") val title: String? = null,
    @SerializedName("year") val year: Int? = null,
    @SerializedName("ids") val ids: TraktIdsDto? = null
)

data class TraktShowDto(
    @SerializedName("title") val title: String? = null,
    @SerializedName("year") val year: Int? = null,
    @SerializedName("ids") val ids: TraktIdsDto? = null
)

data class TraktEpisodeDto(
    @SerializedName("season") val season: Int? = null,
    @SerializedName("number") val number: Int? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("ids") val ids: TraktIdsDto? = null
)

data class TraktLastActivitiesDto(
    @SerializedName("all") val all: String? = null
)

data class TraktPlaybackDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("progress") val progress: Float = 0f,
    @SerializedName("paused_at") val pausedAt: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("movie") val movie: TraktMovieDto? = null,
    @SerializedName("episode") val episode: TraktEpisodeDto? = null,
    @SerializedName("show") val show: TraktShowDto? = null
)

data class TraktWatchedMovieDto(
    @SerializedName("last_watched_at") val lastWatchedAt: String? = null,
    @SerializedName("movie") val movie: TraktMovieDto? = null
)

data class TraktWatchedEpisodeDto(
    @SerializedName("number") val number: Int? = null,
    @SerializedName("last_watched_at") val lastWatchedAt: String? = null
)

data class TraktWatchedSeasonDto(
    @SerializedName("number") val number: Int? = null,
    @SerializedName("episodes") val episodes: List<TraktWatchedEpisodeDto>? = null
)

data class TraktWatchedShowDto(
    @SerializedName("last_watched_at") val lastWatchedAt: String? = null,
    @SerializedName("show") val show: TraktShowDto? = null,
    @SerializedName("seasons") val seasons: List<TraktWatchedSeasonDto>? = null
)

data class TraktRatedItemDto(
    @SerializedName("rated_at") val ratedAt: String? = null,
    @SerializedName("rating") val rating: Int? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("movie") val movie: TraktMovieDto? = null,
    @SerializedName("show") val show: TraktShowDto? = null
)

data class TraktWatchlistEntryDto(
    @SerializedName("listed_at") val listedAt: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("movie") val movie: TraktMovieDto? = null,
    @SerializedName("show") val show: TraktShowDto? = null
)

data class TraktSyncIdsObject(
    @SerializedName("ids") val ids: TraktTmdbOnlyIds
)

data class TraktTmdbOnlyIds(
    @SerializedName("tmdb") val tmdb: Int
)

data class TraktWatchlistMutationRequest(
    @SerializedName("movies") val movies: List<TraktSyncIdsObject>? = null,
    @SerializedName("shows") val shows: List<TraktSyncIdsObject>? = null
)

data class TraktRatedSyncEntry(
    @SerializedName("rating") val rating: Int? = null,
    @SerializedName("ids") val ids: TraktTmdbOnlyIds
)

data class TraktRatingsMutationRequest(
    @SerializedName("movies") val movies: List<TraktRatedSyncEntry>? = null,
    @SerializedName("shows") val shows: List<TraktRatedSyncEntry>? = null
)

data class TraktScrobbleEpisodeDto(
    @SerializedName("season") val season: Int,
    @SerializedName("number") val number: Int
)

data class TraktScrobbleRequest(
    @SerializedName("movie") val movie: TraktSyncIdsObject? = null,
    @SerializedName("show") val show: TraktSyncIdsObject? = null,
    @SerializedName("episode") val episode: TraktScrobbleEpisodeDto? = null,
    @SerializedName("progress") val progress: Float
)
