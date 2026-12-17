package com.matinee.tv

import android.content.Context
import com.matinee.tv.data.easynews.DeviceCodecCapabilities
import com.matinee.tv.data.easynews.EasynewsRepository
import com.matinee.tv.data.easynews.StreamFilter
import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.local.db.MatineeDatabase
import com.matinee.tv.data.remote.EasynewsAuthTester
import com.matinee.tv.data.remote.LetterboxdProfileResolver
import com.matinee.tv.data.remote.MdbListApi
import com.matinee.tv.data.remote.TmdbApi
import com.matinee.tv.data.remote.TraktApi
import com.matinee.tv.data.remote.TraktAuthApi
import com.matinee.tv.data.repository.LetterboxdRepository
import com.matinee.tv.data.repository.RatingsRepository
import com.matinee.tv.data.repository.TmdbRepository
import com.matinee.tv.data.repository.TraktSyncRepository
import com.matinee.tv.data.updater.AppUpdater
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .apply {
                if (BuildConfig.DEBUG) {
                    val safeLogger = HttpLoggingInterceptor.Logger { message ->
                        val sanitized = message
                            .replace(Regex("(https?://)[^/@\\s]+:[^/@\\s]+@"), "$1[REDACTED]@")
                            .replace(Regex("(?i)(Basic|Bearer)\\s+[A-Za-z0-9+/=._-]+"), "$1 [REDACTED]")
                        okhttp3.internal.platform.Platform.get().log(sanitized)
                    }
                    val logger = HttpLoggingInterceptor(safeLogger).apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("Authorization")
                        redactHeader("Cookie")
                        redactHeader("Set-Cookie")
                    }
                    addInterceptor(logger)
                }
            }
            .build()
    }

    private val tmdbOkHttpClient: OkHttpClient by lazy {
        val tmdbInterceptor = Interceptor { chain ->
            val original = chain.request()
            val urlBuilder = original.url.newBuilder()
                .setQueryParameter("include_adult", "false")

            val apiKey = credentialManager.getTmdbApiKeySync().trim()
            val reqBuilder = original.newBuilder()
            if (apiKey.contains(".")) {
                reqBuilder.header("Authorization", "Bearer $apiKey")
            } else if (apiKey.isNotBlank()) {
                urlBuilder.setQueryParameter("api_key", apiKey)
            }
            reqBuilder.url(urlBuilder.build())
            chain.proceed(reqBuilder.build())
        }

        okHttpClient.newBuilder()
            .addInterceptor(tmdbInterceptor)
            .build()
    }

    private val traktOkHttpClient: OkHttpClient by lazy {
        val traktInterceptor = Interceptor { chain ->
            val original = chain.request()
            val clientId = credentialManager.getTraktClientIdSync().trim()
            val reqBuilder = original.newBuilder()
            if (clientId.isNotBlank()) {
                reqBuilder.header("trakt-api-key", clientId)
            }
            chain.proceed(reqBuilder.build())
        }

        okHttpClient.newBuilder()
            .addInterceptor(traktInterceptor)
            .build()
    }

    val database: MatineeDatabase by lazy {
        MatineeDatabase.create(appContext)
    }

    val traktAuthApi: TraktAuthApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://auth.trakt.tv/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TraktAuthApi::class.java)
    }

    val traktApi: TraktApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.trakt.tv/")
            .client(traktOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TraktApi::class.java)
    }

    val tmdbApi: TmdbApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/3/")
            .client(tmdbOkHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }

    val mdbListApi: MdbListApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mdblist.com/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MdbListApi::class.java)
    }

    val credentialManager: CredentialManager by lazy {
        CredentialManager(appContext)
    }

    val easynewsAuthTester: EasynewsAuthTester by lazy {
        EasynewsAuthTester(okHttpClient)
    }

    val deviceCodecCapabilities: DeviceCodecCapabilities by lazy {
        DeviceCodecCapabilities()
    }

    val streamFilter: StreamFilter by lazy {
        StreamFilter(deviceCodecCapabilities)
    }

    val easynewsRepository: EasynewsRepository by lazy {
        EasynewsRepository(
            okHttpClient = okHttpClient,
            credentialManager = credentialManager,
            streamFilter = streamFilter
        )
    }

    val letterboxdProfileResolver: LetterboxdProfileResolver by lazy {
        LetterboxdProfileResolver(okHttpClient)
    }

    val tmdbRepository: TmdbRepository by lazy {
        TmdbRepository(
            tmdbApi = tmdbApi,
            credentialManager = credentialManager
        )
    }

    val ratingsRepository: RatingsRepository by lazy {
        RatingsRepository(
            mdbListApi = mdbListApi,
            ratingsCacheDao = database.ratingsCacheDao(),
            credentialManager = credentialManager
        )
    }

    val letterboxdRepository: LetterboxdRepository by lazy {
        LetterboxdRepository(
            okHttpClient = okHttpClient,
            credentialManager = credentialManager,
            profileResolver = letterboxdProfileResolver,
            letterboxdRatingDao = database.letterboxdRatingDao(),
            tmdbApi = tmdbApi
        )
    }

    val traktSyncRepository: TraktSyncRepository by lazy {
        TraktSyncRepository(
            credentialManager = credentialManager,
            traktAuthApi = traktAuthApi,
            traktApi = traktApi,
            tmdbApi = tmdbApi,
            watchlistDao = database.watchlistDao(),
            playbackProgressDao = database.playbackProgressDao(),
            watchedItemDao = database.watchedItemDao(),
            userRatingDao = database.userRatingDao()
        )
    }

    val appUpdater: AppUpdater by lazy {
        AppUpdater(
            appContext = appContext,
            baseOkHttpClient = okHttpClient
        )
    }
}
