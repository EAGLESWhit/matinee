package com.matinee.tv.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Resolves a short Letterboxd URL (e.g., https://boxd.it/16UQT) to its canonical
 * https://letterboxd.com/<username>/ profile URL and extracts the username.
 */
class LetterboxdProfileResolver(private val okHttpClient: OkHttpClient) {

    suspend fun resolveUsername(profileUrl: String): String? = withContext(Dispatchers.IO) {
        if (profileUrl.isBlank()) return@withContext null
        try {
            val request = Request.Builder()
                .url(profileUrl)
                .head()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val finalUrl = response.request.url
                val host = finalUrl.host.lowercase()
                if (host.contains("letterboxd.com")) {
                    finalUrl.pathSegments.firstOrNull { it.isNotBlank() }
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
