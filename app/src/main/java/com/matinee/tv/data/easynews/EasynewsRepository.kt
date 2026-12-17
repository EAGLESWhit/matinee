package com.matinee.tv.data.easynews

import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.model.EasynewsRawItem
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

class EasynewsRepository(
    private val okHttpClient: OkHttpClient,
    private val credentialManager: CredentialManager,
    private val streamFilter: StreamFilter
) {

    suspend fun searchStreams(target: EasynewsSearchTarget): Result<List<EasynewsStream>> =
        withContext(Dispatchers.IO) {
            val credentials = credentialManager.getEasynewsCredentials()
                ?: return@withContext Result.failure(
                    SecurityException("Easynews login is missing. Please sign in from Settings.")
                )

            val queryString = buildSafeQueryString(target)
            val url = SEARCH_ENDPOINT.toHttpUrl().newBuilder()
                .addQueryParameter("fly", "2")
                .addQueryParameter("safeO", "1")
                .addQueryParameter("pno", "1")
                .addQueryParameter("pby", "100")
                .addQueryParameter("u", "1")
                .addQueryParameter("s1", "relevance")
                .addQueryParameter("s1d", "-")
                .addQueryParameter("fex", VIDEO_EXTENSIONS)
                .addQueryParameter("fty[]", "VIDEO")
                .addQueryParameter("gps", queryString)
                .build()

            // Build Basic Auth header in memory only; never log or persist
            val authHeader = Credentials.basic(credentials.username, credentials.password)
            val request = Request.Builder()
                .url(url)
                .header("Authorization", authHeader)
                .get()
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 || response.code == 403 -> {
                            Result.failure(
                                SecurityException("Easynews declined your login. Please check your username and password in Settings.")
                            )
                        }
                        !response.isSuccessful -> {
                            Result.failure(
                                IOException("Easynews search is temporarily unavailable (${response.code}). Please try again.")
                            )
                        }
                        else -> {
                            val body = response.body?.string().orEmpty()
                            if (body.isBlank()) {
                                return@withContext Result.success(emptyList())
                            }
                            val rawItems = parseSolrResponse(body)
                            val filtered = streamFilter.filterAndRank(rawItems, target)
                            Result.success(filtered)
                        }
                    }
                }
            } catch (_: IOException) {
                Result.failure(
                    IOException("Unable to reach Easynews. Please check your internet connection and try again.")
                )
            } catch (_: Exception) {
                Result.failure(
                    IOException("Could not load streams right now. Please try again.")
                )
            }
        }

    fun pickBestStream(streams: List<EasynewsStream>): EasynewsStream? =
        streamFilter.pickBestStream(streams)

    /**
     * Resolves any Easynews download redirect in memory using HTTP Basic Auth, returning an
     * authenticated HTTPS URI for LibVLC streaming/seeking without logging or persisting credentials.
     */
    suspend fun resolvePlayableStreamUrl(streamUrl: String): String? = withContext(Dispatchers.IO) {
        val creds = credentialManager.getEasynewsCredentials() ?: return@withContext null
        val authHeader = Credentials.basic(creds.username, creds.password)
        val resolvedUrl = runCatching {
            val request = Request.Builder()
                .url(streamUrl)
                .header("Authorization", authHeader)
                .header("Range", "bytes=0-0")
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val finalHttpUrl = response.request.url
                if (response.isSuccessful) {
                    val host = finalHttpUrl.host.lowercase(Locale.US)
                    if (host.endsWith("easynews.com")) {
                        buildAuthenticatedStreamUrl(finalHttpUrl.toString())
                    } else {
                        finalHttpUrl.toString()
                    }
                } else {
                    null
                }
            }
        }.getOrNull()

        resolvedUrl ?: buildAuthenticatedStreamUrl(streamUrl)
    }

    /**
     * Builds an in-memory authenticated HTTPS stream URL for LibVLC playback without logging
     * or persisting credentials.
     */
    suspend fun buildAuthenticatedStreamUrl(streamUrl: String): String? {
        val creds = credentialManager.getEasynewsCredentials() ?: return null
        val encodedUser = URLEncoder.encode(creds.username, "UTF-8").replace("+", "%20")
        val encodedPass = URLEncoder.encode(creds.password, "UTF-8").replace("+", "%20")
        return when {
            streamUrl.startsWith("https://") ->
                "https://$encodedUser:$encodedPass@${streamUrl.removePrefix("https://")}"
            streamUrl.startsWith("http://") ->
                "http://$encodedUser:$encodedPass@${streamUrl.removePrefix("http://")}"
            else -> null
        }
    }

    internal fun buildSafeQueryString(target: EasynewsSearchTarget): String {
        val baseTitle = when (target) {
            is EasynewsSearchTarget.Movie -> {
                val cleanTitle = sanitizeQueryTitle(target.title)
                if (target.releaseYear != null) "$cleanTitle ${target.releaseYear}" else cleanTitle
            }
            is EasynewsSearchTarget.Episode -> {
                val cleanShow = sanitizeQueryTitle(target.showTitle)
                "$cleanShow ${"S%02dE%02d".format(Locale.US, target.seasonNumber, target.episodeNumber)}"
            }
        }
        return "$baseTitle $SERVER_SAFETY_EXCLUSIONS".trim()
    }

    internal fun parseSolrResponse(jsonText: String): List<EasynewsRawItem> {
        val root = JSONObject(jsonText)
        val downUrl = root.optString("downURL", "https://members.easynews.com/dl").trimEnd('/')
        val dlFarm = root.optString("dlFarm", "").trim()
        val dlPort = root.opt("dlPort")?.toString()?.trim().orEmpty()
        val dataArray = root.optJSONArray("data") ?: return emptyList()

        val results = ArrayList<EasynewsRawItem>(dataArray.length())
        for (i in 0 until dataArray.length()) {
            val obj = dataArray.optJSONObject(i) ?: continue
            parseItem(obj, downUrl, dlFarm, dlPort)?.let { results.add(it) }
        }
        return results
    }

    private fun parseItem(
        obj: JSONObject,
        downUrl: String,
        dlFarm: String,
        dlPort: String
    ): EasynewsRawItem? {
        val id = obj.firstNonBlank("0", "hash", "id") ?: return null
        val rawName = obj.firstNonBlank("10", "fn", "filename") ?: return null
        val rawExt = obj.firstNonBlank("11", "ext") ?: ""
        val normalizedExt = normalizeExtension(rawExt, rawName)
        if (normalizedExt.isBlank()) return null

        val fullFilename = if (rawName.lowercase(Locale.US).endsWith(".$normalizedExt")) {
            rawName
        } else {
            "$rawName.$normalizedExt"
        }

        val subject = obj.firstNonBlank("12", "subject") ?: ""
        val newsgroups = parseNewsgroups(obj)
        val sizeBytes = parseSizeBytes(obj)
        val durationSeconds = parseDurationSeconds(obj)

        val width = obj.optIntOrNull("width")
        val height = obj.optIntOrNull("height")
        val videoCodecRaw = obj.firstNonBlank("vcodec")
        val audioCodecRaw = obj.firstNonBlank("acodec")
        val audioLanguages = parseStringList(obj.opt("alangs"))
        val audioChannels = obj.optIntOrNull("channels")

        val isVirus = obj.optTruth("virus")
        val isPassword = obj.optTruth("passwd")
        val sig = obj.firstNonBlank("sig")

        val streamUrl = buildStreamUrl(
            downUrl = downUrl,
            dlFarm = dlFarm,
            dlPort = dlPort,
            hash = id,
            rawName = rawName,
            normalizedExt = normalizedExt,
            sig = sig
        )

        return EasynewsRawItem(
            id = id,
            filename = fullFilename,
            extension = normalizedExt,
            subject = subject,
            newsgroups = newsgroups,
            sizeBytes = sizeBytes,
            durationSeconds = durationSeconds,
            width = width,
            height = height,
            videoCodecRaw = videoCodecRaw,
            audioCodecRaw = audioCodecRaw,
            audioLanguages = audioLanguages,
            audioChannels = audioChannels,
            isVirus = isVirus,
            isPasswordProtected = isPassword,
            streamUrl = streamUrl
        )
    }

    private fun buildStreamUrl(
        downUrl: String,
        dlFarm: String,
        dlPort: String,
        hash: String,
        rawName: String,
        normalizedExt: String,
        sig: String?
    ): String {
        val cleanBase = downUrl.ifBlank { "https://members.easynews.com/dl" }.trimEnd('/')
        val farmSegment = if (dlFarm.isNotBlank() && dlPort.isNotBlank()) {
            "/$dlFarm/$dlPort"
        } else {
            ""
        }
        val baseName = if (rawName.lowercase(Locale.US).endsWith(".$normalizedExt")) {
            rawName
        } else {
            "$rawName.$normalizedExt"
        }
        val encodedHashExt = encodeUrlSegment("$hash.$normalizedExt")
        val encodedFileName = encodeUrlSegment(baseName)
        val sigQuery = sig?.takeIf { it.isNotBlank() }?.let {
            "?sig=${URLEncoder.encode(it, "UTF-8")}"
        }.orEmpty()

        return "$cleanBase$farmSegment/$encodedHashExt/$encodedFileName$sigQuery"
    }

    private fun encodeUrlSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    private fun sanitizeQueryTitle(title: String): String {
        return title
            .replace(SOLR_SPECIAL_CHARS_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun normalizeExtension(rawExt: String, rawName: String): String {
        val extCandidate = rawExt.trim().removePrefix(".").lowercase(Locale.US)
        if (extCandidate.isNotBlank()) return extCandidate
        val dotIndex = rawName.lastIndexOf('.')
        return if (dotIndex in 1 until rawName.length - 1) {
            rawName.substring(dotIndex + 1).lowercase(Locale.US)
        } else {
            ""
        }
    }

    private fun parseNewsgroups(obj: JSONObject): String {
        val raw = obj.opt("newsgroups") ?: obj.opt("9") ?: obj.opt("group") ?: return ""
        return when (raw) {
            is JSONArray -> (0 until raw.length())
                .mapNotNull { raw.optString(it).takeIf(String::isNotBlank) }
                .joinToString(" ")
            else -> raw.toString()
        }
    }

    private fun parseSizeBytes(obj: JSONObject): Long {
        val rawSize = obj.optLong("rawSize", -1L)
        if (rawSize > 0L) return rawSize

        val field4 = obj.opt("4")
        if (field4 is Number && field4.toLong() > 0L) return field4.toLong()
        if (field4 is String) {
            field4.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
            parseHumanSize(field4)?.let { return it }
        }

        val sizeVal = obj.opt("size") ?: obj.opt("1")
        if (sizeVal is Number && sizeVal.toLong() > 0L) return sizeVal.toLong()
        if (sizeVal is String) {
            sizeVal.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
            parseHumanSize(sizeVal)?.let { return it }
        }
        return 0L
    }

    private fun parseHumanSize(text: String): Long? {
        val match = HUMAN_SIZE_REGEX.find(text.trim().uppercase(Locale.US)) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2]
        val multiplier = when (unit) {
            "TB", "TIB" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
            "GB", "GIB" -> 1024.0 * 1024.0 * 1024.0
            "MB", "MIB" -> 1024.0 * 1024.0
            "KB", "KIB" -> 1024.0
            else -> 1.0
        }
        return (number * multiplier).toLong().takeIf { it > 0L }
    }

    private fun parseDurationSeconds(obj: JSONObject): Int? {
        val raw = obj.opt("runtime") ?: obj.opt("14") ?: return null
        if (raw is Number) {
            val sec = raw.toInt()
            return sec.takeIf { it > 0 }
        }
        val str = raw.toString().trim()
        if (str.isBlank() || str.equals("null", ignoreCase = true)) return null
        str.toIntOrNull()?.let { return it.takeIf { s -> s > 0 } }

        val parts = str.split(':').mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).takeIf { it > 0 }
            2 -> (parts[0] * 60 + parts[1]).takeIf { it > 0 }
            else -> null
        }
    }

    private fun parseStringList(raw: Any?): List<String> {
        return when (raw) {
            is JSONArray -> (0 until raw.length())
                .mapNotNull { raw.optString(it).takeIf(String::isNotBlank) }
            is String -> raw.split(',', ' ').map { it.trim() }.filter { it.isNotBlank() }
            else -> emptyList()
        }
    }

    private fun JSONObject.firstNonBlank(vararg keys: String): String? {
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            val value = optString(key, "").trim()
            if (value.isNotBlank()) return value
        }
        return null
    }

    private fun JSONObject.optIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        return when (value) {
            is Number -> value.toInt().takeIf { it > 0 }
            is String -> value.trim().toIntOrNull()?.takeIf { it > 0 }
            else -> null
        }
    }

    private fun JSONObject.optTruth(key: String): Boolean {
        if (!has(key) || isNull(key)) return false
        return when (val v = opt(key)) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            is String -> v.equals("true", ignoreCase = true) || v == "1"
            else -> false
        }
    }

    companion object {
        private const val SEARCH_ENDPOINT = "https://members.easynews.com/2.0/search/solr-search/"
        private const val VIDEO_EXTENSIONS = "mp4,mkv,avi,webm,m4v,mov,ts"
        private const val SERVER_SAFETY_EXCLUSIONS = "!xxx !porn !erotica !nsfw"

        private val SOLR_SPECIAL_CHARS_REGEX = Regex("[:/\"()\\[\\]{}!+]")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val HUMAN_SIZE_REGEX = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(TB|TIB|GB|GIB|MB|MIB|KB|KIB|B)")
    }
}
