package com.matinee.tv.data.remote

import com.matinee.tv.data.remote.model.MdbListResponseDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface MdbListApi {
    @GET("tmdb/{media_type}/{tmdb_id}")
    suspend fun getRatings(
        @Path("media_type") mediaType: String,
        @Path("tmdb_id") tmdbId: Int,
        @Query("apikey") apiKey: String
    ): MdbListResponseDto
}
