package com.matinee.tv.data.remote

import com.matinee.tv.BuildConfig
import com.matinee.tv.data.remote.model.TraktLastActivitiesDto
import com.matinee.tv.data.remote.model.TraktPlaybackDto
import com.matinee.tv.data.remote.model.TraktRatedItemDto
import com.matinee.tv.data.remote.model.TraktRatingsMutationRequest
import com.matinee.tv.data.remote.model.TraktScrobbleRequest
import com.matinee.tv.data.remote.model.TraktWatchedMovieDto
import com.matinee.tv.data.remote.model.TraktWatchedShowDto
import com.matinee.tv.data.remote.model.TraktWatchlistEntryDto
import com.matinee.tv.data.remote.model.TraktWatchlistMutationRequest
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST

interface TraktApi {

    @Headers("trakt-api-version: 2")
    @GET("sync/last_activities")
    suspend fun getLastActivities(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<TraktLastActivitiesDto>

    @Headers("trakt-api-version: 2")
    @GET("sync/playback")
    suspend fun getPlayback(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktPlaybackDto>>

    @Headers("trakt-api-version: 2")
    @GET("sync/watched/movies")
    suspend fun getWatchedMovies(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktWatchedMovieDto>>

    @Headers("trakt-api-version: 2")
    @GET("sync/watched/shows")
    suspend fun getWatchedShows(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktWatchedShowDto>>

    @Headers("trakt-api-version: 2")
    @GET("sync/ratings/movies")
    suspend fun getMovieRatings(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktRatedItemDto>>

    @Headers("trakt-api-version: 2")
    @GET("sync/ratings/shows")
    suspend fun getShowRatings(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktRatedItemDto>>

    @Headers("trakt-api-version: 2")
    @GET("sync/watchlist/movies")
    suspend fun getMovieWatchlist(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktWatchlistEntryDto>>

    @Headers("trakt-api-version: 2")
    @GET("sync/watchlist/shows")
    suspend fun getShowWatchlist(
        @Header("Authorization") authHeader: String,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<List<TraktWatchlistEntryDto>>

    @Headers("trakt-api-version: 2")
    @POST("sync/watchlist")
    suspend fun addToWatchlist(
        @Header("Authorization") authHeader: String,
        @Body request: TraktWatchlistMutationRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>

    @Headers("trakt-api-version: 2")
    @POST("sync/watchlist/remove")
    suspend fun removeFromWatchlist(
        @Header("Authorization") authHeader: String,
        @Body request: TraktWatchlistMutationRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>

    @Headers("trakt-api-version: 2")
    @POST("sync/ratings")
    suspend fun addRatings(
        @Header("Authorization") authHeader: String,
        @Body request: TraktRatingsMutationRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>

    @Headers("trakt-api-version: 2")
    @POST("sync/ratings/remove")
    suspend fun removeRatings(
        @Header("Authorization") authHeader: String,
        @Body request: TraktRatingsMutationRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>

    @Headers("trakt-api-version: 2")
    @POST("scrobble/start")
    suspend fun scrobbleStart(
        @Header("Authorization") authHeader: String,
        @Body request: TraktScrobbleRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>

    @Headers("trakt-api-version: 2")
    @POST("scrobble/pause")
    suspend fun scrobblePause(
        @Header("Authorization") authHeader: String,
        @Body request: TraktScrobbleRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>

    @Headers("trakt-api-version: 2")
    @POST("scrobble/stop")
    suspend fun scrobbleStop(
        @Header("Authorization") authHeader: String,
        @Body request: TraktScrobbleRequest,
        @Header("trakt-api-key") clientId: String = BuildConfig.TRAKT_CLIENT_ID
    ): Response<ResponseBody>
}
