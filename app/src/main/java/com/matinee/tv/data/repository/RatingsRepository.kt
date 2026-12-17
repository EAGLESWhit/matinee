package com.matinee.tv.data.repository

import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.local.db.RatingsCacheDao
import com.matinee.tv.data.local.db.RatingsCacheEntity
import com.matinee.tv.data.model.ExternalRatings
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.remote.MdbListApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class RatingsRepository(
    private val mdbListApi: MdbListApi,
    private val ratingsCacheDao: RatingsCacheDao,
    private val credentialManager: CredentialManager
) {
    private val cacheTtlMs = TimeUnit.DAYS.toMillis(7)

    suspend fun getExternalRatings(mediaType: MediaType, tmdbId: Int): ExternalRatings? =
        withContext(Dispatchers.IO) {
            val typeKey = mediaType.apiValue
            val cached = ratingsCacheDao.getRating(typeKey, tmdbId)
            val now = System.currentTimeMillis()
            if (cached != null && (now - cached.fetchedAt) < cacheTtlMs) {
                return@withContext cached.toDomain()
            }

            val apiKey = credentialManager.getMdbListApiKey()
            if (apiKey.isBlank()) {
                return@withContext cached?.toDomain()
            }

            try {
                val mdbMediaType = if (mediaType == MediaType.MOVIE) "movie" else "show"
                val response = mdbListApi.getRatings(
                    mediaType = mdbMediaType,
                    tmdbId = tmdbId,
                    apiKey = apiKey
                )

                var rtCritic: Int? = null
                var rtAudience: Int? = null
                var letterboxd: Double? = null

                response.ratings.orEmpty().forEach { rating ->
                    val source = rating.source?.lowercase()?.trim() ?: return@forEach
                    when (source) {
                        "tomatoes" -> {
                            rtCritic = (rating.value ?: rating.score)?.roundToInt()?.coerceIn(0, 100)
                        }
                        "popcorn" -> {
                            rtAudience = (rating.value ?: rating.score)?.roundToInt()?.coerceIn(0, 100)
                        }
                        "letterboxd" -> {
                            val raw = rating.value ?: rating.score
                            if (raw != null && raw > 0.0) {
                                letterboxd = when {
                                    raw > 10.0 -> (raw / 20.0).coerceIn(0.0, 5.0)
                                    raw > 5.0 -> (raw / 2.0).coerceIn(0.0, 5.0)
                                    else -> raw.coerceIn(0.0, 5.0)
                                }
                            }
                        }
                    }
                }

                val entity = RatingsCacheEntity(
                    mediaType = typeKey,
                    tmdbId = tmdbId,
                    rtCriticScore = rtCritic,
                    rtAudienceScore = rtAudience,
                    letterboxdScore = letterboxd,
                    fetchedAt = now
                )
                ratingsCacheDao.upsert(entity)
                entity.toDomain()
            } catch (_: Exception) {
                cached?.toDomain()
            }
        }

    private fun RatingsCacheEntity.toDomain(): ExternalRatings? {
        if (rtCriticScore == null && rtAudienceScore == null && letterboxdScore == null) {
            return null
        }
        return ExternalRatings(
            rtCritic = rtCriticScore,
            rtAudience = rtAudienceScore,
            letterboxdCommunity = letterboxdScore
        )
    }
}
