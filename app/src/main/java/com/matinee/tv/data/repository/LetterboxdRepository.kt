package com.matinee.tv.data.repository

import android.util.Xml
import com.matinee.tv.BuildConfig
import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.local.db.LetterboxdRatingDao
import com.matinee.tv.data.local.db.LetterboxdRatingEntity
import com.matinee.tv.data.remote.LetterboxdProfileResolver
import com.matinee.tv.data.remote.TmdbApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class LetterboxdRepository(
    private val okHttpClient: OkHttpClient,
    private val credentialManager: CredentialManager,
    private val profileResolver: LetterboxdProfileResolver,
    private val letterboxdRatingDao: LetterboxdRatingDao,
    private val tmdbApi: TmdbApi
) {
    private val refreshIntervalMs = TimeUnit.HOURS.toMillis(6)

    fun observeRecentReviews(): Flow<List<LetterboxdRatingEntity>> =
        letterboxdRatingDao.observeAllOrdered()

    fun observeMattScore(tmdbId: Int): Flow<Double?> =
        letterboxdRatingDao.observeByTmdbId(tmdbId).map { it?.memberRating }

    suspend fun refreshIfStale(force: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val lastSync = credentialManager.lastLetterboxdSyncMsFlow.first()
            if (!force && (now - lastSync) < refreshIntervalMs) {
                hydrateMissingPosters()
                return@withContext
            }

            val profileUrl = credentialManager.playbackPreferencesFlow.first().letterboxdProfileUrl
            val username = profileResolver.resolveUsername(profileUrl) ?: return@withContext
            val rssUrl = "https://letterboxd.com/$username/rss/"

            val request = Request.Builder()
                .url(rssUrl)
                .header("Accept", "application/rss+xml, application/xml, text/xml")
                .build()

            val xmlBody = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext
                response.body?.string()
            } ?: return@withContext

            val parsedItems = parseRssFeed(xmlBody)
            if (parsedItems.isNotEmpty()) {
                val merged = parsedItems.map { item ->
                    val existing = letterboxdRatingDao.getByTmdbId(item.tmdbId)
                    if (existing?.posterPath != null) {
                        item.copy(posterPath = existing.posterPath)
                    } else {
                        item
                    }
                }
                letterboxdRatingDao.upsertAll(merged)
                credentialManager.setLastLetterboxdSyncMs(now)
            }

            hydrateMissingPosters()
        } catch (_: Exception) {
            // Fail silently if offline or RSS temporarily unavailable
        }
    }

    private suspend fun hydrateMissingPosters() {
        if (credentialManager.getTmdbApiKey().isBlank()) return
        val missing = letterboxdRatingDao.getMissingPosters(limit = 25)
        if (missing.isEmpty()) return
        coroutineScope {
            missing.chunked(5).forEach { batch ->
                batch.map { entry ->
                    async {
                        try {
                            val detail = tmdbApi.getMovieDetail(entry.tmdbId)
                            val path = detail.posterPath
                            if (!path.isNullOrBlank()) {
                                letterboxdRatingDao.updatePosterPath(entry.tmdbId, path)
                            }
                        } catch (_: Exception) {
                            // Continue hydrating remaining items
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun parseRssFeed(xml: String): List<LetterboxdRatingEntity> {
        val entries = mutableListOf<LetterboxdRatingEntity>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xml))
        }

        var inItem = false
        var tmdbId: Int? = null
        var filmTitle: String? = null
        var filmYear: Int? = null
        var memberRating: Double? = null
        var pubDateRaw: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase()
                    if (tag == "item") {
                        inItem = true
                        tmdbId = null
                        filmTitle = null
                        filmYear = null
                        memberRating = null
                        pubDateRaw = null
                    } else if (inItem) {
                        when (tag) {
                            "tmdb:movieid" -> tmdbId = safeNextText(parser)?.trim()?.toIntOrNull()
                            "letterboxd:filmtitle" -> filmTitle = safeNextText(parser)?.trim()
                            "letterboxd:filmyear" -> filmYear = safeNextText(parser)?.trim()?.toIntOrNull()
                            "letterboxd:memberrating" -> memberRating = safeNextText(parser)?.trim()?.toDoubleOrNull()
                            "pubdate" -> pubDateRaw = safeNextText(parser)?.trim()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name?.equals("item", ignoreCase = true) == true && inItem) {
                        val validId = tmdbId
                        val validTitle = filmTitle
                        if (validId != null && !validTitle.isNullOrBlank()) {
                            entries.add(
                                LetterboxdRatingEntity(
                                    tmdbId = validId,
                                    filmTitle = validTitle,
                                    filmYear = filmYear,
                                    memberRating = memberRating?.coerceIn(0.5, 5.0),
                                    reviewedAt = parsePubDateMillis(pubDateRaw),
                                    posterPath = null
                                )
                            )
                        }
                        inItem = false
                    }
                }
            }
            eventType = parser.next()
        }
        return entries
    }

    private fun safeNextText(parser: XmlPullParser): String? {
        return try {
            parser.nextText()
        } catch (_: Exception) {
            null
        }
    }

    private fun parsePubDateMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        return try {
            ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant()
                .toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }
}
