package com.matinee.tv.data.remote

import com.matinee.tv.data.remote.model.TraktDeviceCodeRequest
import com.matinee.tv.data.remote.model.TraktDeviceCodeResponse
import com.matinee.tv.data.remote.model.TraktDeviceTokenRequest
import com.matinee.tv.data.remote.model.TraktRefreshTokenRequest
import com.matinee.tv.data.remote.model.TraktRevokeRequest
import com.matinee.tv.data.remote.model.TraktTokenResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface TraktAuthApi {

    @POST("oauth/device/code")
    suspend fun requestDeviceCode(
        @Body body: TraktDeviceCodeRequest
    ): Response<TraktDeviceCodeResponse>

    @POST("oauth/device/token")
    suspend fun pollDeviceToken(
        @Body body: TraktDeviceTokenRequest
    ): Response<TraktTokenResponse>

    @POST("oauth/token")
    suspend fun refreshToken(
        @Body body: TraktRefreshTokenRequest
    ): Response<TraktTokenResponse>

    @POST("oauth/revoke")
    suspend fun revokeToken(
        @Body body: TraktRevokeRequest
    ): Response<Unit>
}
