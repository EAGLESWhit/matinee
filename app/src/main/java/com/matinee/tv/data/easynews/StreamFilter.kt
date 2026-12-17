package com.matinee.tv.data.easynews

import com.matinee.tv.data.model.EasynewsRawItem
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.StreamResolution
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Safety Filter Layer 3 & Layer 4:
 * Validates Easynews raw results against adult/junk blocklists, strict title+year/episode
 * matching, runtime sanity checks, and device hardware codec capabilities, then maps
 * accepted items into clean, ranked UI-safe [EasynewsStream] models.
 */
class StreamFilter(
    private val codecCapabilities: CodecCapabilityProvider
) {

    fun filterAndRank(
        rawItems: List<EasynewsRawItem>,
        target: EasynewsSearchTarget
    ): List<EasynewsStream> {
        val allowAv1 = codecCapabilities.hasHardwareAv1Decoder()
        return rawItems
            .mapNotNull { item -> validateAndMap(item, target, allowAv1) }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<EasynewsStream> { it.score }
                    .thenBy { it.sizeBytes }
            )
    }

    fun pickBestStream(streams: List<EasynewsStream>): EasynewsStream? {
        return streams.maxByOrNull { it.score }
    }

    private fun validateAndMap(
        item: EasynewsRawItem,
        target: EasynewsSearchTarget,
        allowAv1: Boolean
    ): EasynewsStream? {
        if (item.isVirus || item.isPasswordProtected) return null
        if (item.streamUrl.isBlank() || item.sizeBytes <= 0L) return null

        // 1. Adult / Junk Blocklist (filename, subject, newsgroups)
        if (containsBlockedKeyword(item.filename) ||
            containsBlockedKeyword(item.subject) ||
            containsBlockedKeyword(item.newsgroups)
        ) {
            return null
        }

        // 2. Strict Title + Year / Episode Match
        if (!matchesTarget(item.filename, target)) {
            return null
        }

        // 3. Runtime Sanity Check (reject < 5 minutes or > +/-25% vs TMDB runtime)
        if (!passesRuntimeCheck(item.durationSeconds, target.runtimeMinutes)) {
            return null
        }

        // 4. Device Codec Check (filter out AV1 on devices without hardware AV1 decoding)
        val codecBadge = detectVideoCodec(item.videoCodecRaw, item.filename)
        val isAv1 = codecBadge == "AV1"
        if (isAv1 && !allowAv1) {
            return null
        }

        // 5. Parse clean presentation metadata (Layer 4)
        val resolutionTier = detectResolution(item.width, item.height, item.filename)
        val isHdr = isHdrRelease(item.filename)
        val resolutionLabel = if (isHdr && resolutionTier != StreamResolution.SD) {
            "${resolutionTier.label} HDR"
        } else {
            resolutionTier.label
        }

        val formattedSize = formatFileSize(item.sizeBytes)
        val (languageLabel, languageType) = detectLanguage(item.audioLanguages, item.filename)
        val isEnglish = languageType == LanguageMatch.ENGLISH
        val audioBadge = detectAudioBadge(item.audioCodecRaw, item.audioChannels, item.filename)

        val primaryLabel = listOfNotNull(
            resolutionLabel,
            formattedSize,
            languageLabel
        ).joinToString(" • ")

        val score = computeRankScore(
            resolutionTier = resolutionTier,
            isHdr = isHdr,
            sizeBytes = item.sizeBytes,
            languageType = languageType,
            codecBadge = codecBadge,
            audioBadge = audioBadge,
            isEpisode = target is EasynewsSearchTarget.Episode
        )

        return EasynewsStream(
            id = item.id,
            streamUrl = item.streamUrl,
            resolutionTier = resolutionTier,
            resolutionLabel = resolutionLabel,
            sizeBytes = item.sizeBytes,
            formattedSize = formattedSize,
            languageLabel = languageLabel,
            isEnglish = isEnglish,
            primaryLabel = primaryLabel,
            audioBadge = audioBadge,
            codecBadge = codecBadge,
            isAv1 = isAv1,
            durationSeconds = item.durationSeconds,
            score = score
        )
    }

    internal fun containsBlockedKeyword(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.US)
        if (UNAMBIGUOUS_BLOCKLIST.any { lower.contains(it) }) {
            return true
        }
        return BOUNDARY_BLOCKLIST_REGEX.containsMatchIn(lower)
    }

    internal fun matchesTarget(filename: String, target: EasynewsSearchTarget): Boolean {
        val normalizedFile = normalizeText(filename)
        if (normalizedFile.isBlank()) return false

        return when (target) {
            is EasynewsSearchTarget.Movie -> {
                val normalizedTitle = normalizeText(target.title)
                if (normalizedTitle.isBlank()) return false
                if (!containsNormalizedTitle(normalizedFile, normalizedTitle)) return false

                val expectedYear = target.releaseYear
                if (expectedYear != null) {
                    val allowedYears = setOf(expectedYear - 1, expectedYear, expectedYear + 1)
                    val yearsInFilename = YEAR_REGEX.findAll(normalizedFile)
                        .mapNotNull { it.value.toIntOrNull() }
                        .toSet()
                    if (yearsInFilename.none { it in allowedYears }) {
                        return false
                    }
                }
                true
            }

            is EasynewsSearchTarget.Episode -> {
                val normalizedShow = normalizeText(target.showTitle)
                if (normalizedShow.isBlank()) return false
                if (!containsNormalizedTitle(normalizedFile, normalizedShow)) return false

                val rawLower = filename.lowercase(Locale.US)
                val episodePattern = buildEpisodeRegex(target.seasonNumber, target.episodeNumber)
                episodePattern.containsMatchIn(rawLower)
            }
        }
    }

    internal fun passesRuntimeCheck(durationSeconds: Int?, expectedRuntimeMinutes: Int?): Boolean {
        if (durationSeconds == null || durationSeconds <= 0) return true
        if (durationSeconds < MIN_DURATION_SECONDS) return false
        if (expectedRuntimeMinutes != null && expectedRuntimeMinutes > 0) {
            val expectedSeconds = expectedRuntimeMinutes * 60.0
            val minAllowed = expectedSeconds * 0.75
            val maxAllowed = expectedSeconds * 1.25
            if (durationSeconds < minAllowed || durationSeconds > maxAllowed) {
                return false
            }
        }
        return true
    }

    private fun containsNormalizedTitle(normalizedFilename: String, normalizedTitle: String): Boolean {
        val titlePattern = Regex("(?:^|\\s)${Regex.escape(normalizedTitle)}(?:\\s|$)")
        return titlePattern.containsMatchIn(normalizedFilename)
    }

    private fun buildEpisodeRegex(season: Int, episode: Int): Regex {
        return Regex(
            "(?:^|[^a-z0-9])(?:s0*${season}e0*${episode}|0*${season}x0*${episode})(?:$|[^0-9])"
        )
    }

    internal fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val ascii = COMBINING_MARKS_REGEX.replace(decomposed, "")
        return ascii
            .replace("'", "")
            .replace("’", "")
            .replace("&", " and ")
            .lowercase(Locale.US)
            .replace(NON_ALNUM_REGEX, " ")
            .trim()
            .replace(MULTI_SPACE_REGEX, " ")
    }

    private fun detectResolution(width: Int?, height: Int?, filename: String): StreamResolution {
        if (width != null && height != null && (width > 0 || height > 0)) {
            return when {
                width >= 3800 || height >= 2100 -> StreamResolution.UHD_4K
                width >= 1900 || height >= 1000 -> StreamResolution.FHD_1080P
                width >= 1200 || height >= 700 -> StreamResolution.HD_720P
                else -> StreamResolution.SD
            }
        }

        val lower = filename.lowercase(Locale.US)
        return when {
            REGEX_4K.containsMatchIn(lower) -> StreamResolution.UHD_4K
            REGEX_1080P.containsMatchIn(lower) -> StreamResolution.FHD_1080P
            REGEX_720P.containsMatchIn(lower) -> StreamResolution.HD_720P
            else -> StreamResolution.SD
        }
    }

    private fun isHdrRelease(filename: String): Boolean {
        return HDR_REGEX.containsMatchIn(filename.lowercase(Locale.US))
    }

    private fun detectVideoCodec(vcodecRaw: String?, filename: String): String? {
        val source = "${vcodecRaw.orEmpty()} $filename".lowercase(Locale.US)
        return when {
            AV1_REGEX.containsMatchIn(source) -> "AV1"
            HEVC_REGEX.containsMatchIn(source) -> "HEVC"
            H264_REGEX.containsMatchIn(source) -> "H.264"
            VP9_REGEX.containsMatchIn(source) -> "VP9"
            MPEG4_REGEX.containsMatchIn(source) -> "MPEG-4"
            else -> null
        }
    }

    private fun detectAudioBadge(
        acodecRaw: String?,
        channels: Int?,
        filename: String
    ): String? {
        val combined = "${acodecRaw.orEmpty()} $filename".lowercase(Locale.US)
        return when {
            combined.contains("atmos") -> "Atmos"
            combined.contains("truehd") -> "TrueHD"
            DTS_HD_REGEX.containsMatchIn(combined) -> "DTS-HD"
            DTS_REGEX.containsMatchIn(combined) -> "DTS"
            channels != null && channels >= 8 || combined.contains("7.1") -> "7.1 Audio"
            channels == 6 || SURROUND_51_REGEX.containsMatchIn(combined) -> "5.1 Audio"
            channels == 2 || STEREO_REGEX.containsMatchIn(combined) -> "Stereo"
            combined.contains("flac") -> "FLAC"
            else -> null
        }
    }

    private enum class LanguageMatch {
        ENGLISH,
        UNKNOWN,
        FOREIGN_ONLY
    }

    private fun detectLanguage(
        alangs: List<String>,
        filename: String
    ): Pair<String?, LanguageMatch> {
        val normalizedLangs = alangs
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() }

        if (normalizedLangs.isNotEmpty()) {
            val hasEnglish = normalizedLangs.any { it == "eng" || it == "en" || it == "english" }
            if (hasEnglish) {
                return "English" to LanguageMatch.ENGLISH
            }
            val firstReadable = LANGUAGE_NAMES[normalizedLangs.first()]
                ?: normalizedLangs.first().uppercase(Locale.US)
            return firstReadable to LanguageMatch.FOREIGN_ONLY
        }

        val lower = filename.lowercase(Locale.US)
        for ((pattern, label) in FOREIGN_TAG_LABELS) {
            if (pattern.containsMatchIn(lower)) {
                return label to LanguageMatch.FOREIGN_ONLY
            }
        }
        if (ENGLISH_TAG_REGEX.containsMatchIn(lower)) {
            return "English" to LanguageMatch.ENGLISH
        }
        if (MULTI_TAG_REGEX.containsMatchIn(lower)) {
            return "Multi-Audio" to LanguageMatch.UNKNOWN
        }
        return null to LanguageMatch.UNKNOWN
    }

    private fun computeRankScore(
        resolutionTier: StreamResolution,
        isHdr: Boolean,
        sizeBytes: Long,
        languageType: LanguageMatch,
        codecBadge: String?,
        audioBadge: String?,
        isEpisode: Boolean
    ): Int {
        var score = 0

        // 1. Language preference (English first)
        score += when (languageType) {
            LanguageMatch.ENGLISH -> 10_000
            LanguageMatch.UNKNOWN -> 5_000
            LanguageMatch.FOREIGN_ONLY -> 0
        }

        // 2. Codec compatibility (H.264 / HEVC preferred over AV1/legacy)
        score += when (codecBadge) {
            "H.264", "HEVC" -> 2_000
            "AV1" -> 1_200
            else -> 500
        }

        // 3. Resolution tier
        score += when (resolutionTier) {
            StreamResolution.UHD_4K -> 1_750
            StreamResolution.FHD_1080P -> 1_600
            StreamResolution.HD_720P -> 900
            StreamResolution.SD -> 300
        }

        if (isHdr && resolutionTier == StreamResolution.UHD_4K) {
            score += 60
        }

        // 4. Sensible streaming file-size weighting (avoid bloated 60GB+ remuxes unless needed)
        val sizeGb = sizeBytes / BYTES_PER_GB
        val bloatedCutoffGb = if (isEpisode) 15.0 else 60.0
        val heavyCutoffGb = if (isEpisode) 8.0 else 35.0
        val minReasonableGb = if (isEpisode) 0.15 else 0.5

        when {
            sizeGb >= bloatedCutoffGb -> score -= 3_500
            sizeGb >= heavyCutoffGb -> score -= 900
            sizeGb < minReasonableGb -> score -= 400
            else -> {
                val sweetSpotGb = when (resolutionTier) {
                    StreamResolution.UHD_4K -> if (isEpisode) 3.5 else 10.0
                    StreamResolution.FHD_1080P -> if (isEpisode) 1.5 else 3.5
                    StreamResolution.HD_720P -> if (isEpisode) 0.8 else 1.5
                    StreamResolution.SD -> 0.7
                }
                val distancePenalty = (abs(sizeGb - sweetSpotGb) * 15.0).toInt().coerceAtMost(350)
                score += (350 - distancePenalty)
            }
        }

        // 5. Audio quality bonus
        score += when (audioBadge) {
            "Atmos", "TrueHD", "DTS-HD", "7.1 Audio", "5.1 Audio" -> 120
            "DTS", "Stereo", "FLAC" -> 60
            else -> 0
        }

        return score
    }

    private fun formatFileSize(bytes: Long): String {
        val gb = bytes / BYTES_PER_GB
        if (gb >= 1.0) {
            return String.format(Locale.US, "%.1f GB", gb)
        }
        val mb = (bytes / BYTES_PER_MB).toInt().coerceAtLeast(1)
        return "$mb MB"
    }

    companion object {
        private const val MIN_DURATION_SECONDS = 5 * 60
        private const val BYTES_PER_MB = 1024.0 * 1024.0
        private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0

        private val UNAMBIGUOUS_BLOCKLIST = listOf(
            "xxx", "porn", "erotica", "nsfw", "onlyfans", "brazzers", "hentai", "camgirl"
        )

        private val BOUNDARY_BLOCKLIST_REGEX = Regex(
            "(?:^|[^a-z0-9])(xxx|porn|erotica|adult|nsfw|onlyfans|brazzers|naughty|hentai|jav|sex|camgirl|sample\\d*|trailer\\d*)(?:$|[^a-z0-9])"
        )

        private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
        private val YEAR_REGEX = Regex("\\b(19\\d{2}|20\\d{2})\\b")

        private val REGEX_4K = Regex("(?:^|[^a-z0-9])(2160p|4k|uhd)(?:$|[^a-z0-9])")
        private val REGEX_1080P = Regex("(?:^|[^a-z0-9])(1080p|1080i|fhd)(?:$|[^a-z0-9])")
        private val REGEX_720P = Regex("(?:^|[^a-z0-9])(720p)(?:$|[^a-z0-9])")
        private val HDR_REGEX = Regex("(?:^|[^a-z0-9])(hdr|hdr10|hdr10plus|dovi|dolby[.\\s_-]?vision|dv)(?:$|[^a-z0-9])")

        private val AV1_REGEX = Regex("(?:^|[^a-z0-9])(av1|av01)(?:$|[^a-z0-9])")
        private val HEVC_REGEX = Regex("(?:^|[^a-z0-9])(hevc|h\\.?265|x265)(?:$|[^a-z0-9])")
        private val H264_REGEX = Regex("(?:^|[^a-z0-9])(h\\.?264|x264|avc)(?:$|[^a-z0-9])")
        private val VP9_REGEX = Regex("(?:^|[^a-z0-9])(vp9)(?:$|[^a-z0-9])")
        private val MPEG4_REGEX = Regex("(?:^|[^a-z0-9])(xvid|divx|mpeg4)(?:$|[^a-z0-9])")

        private val DTS_HD_REGEX = Regex("(?:^|[^a-z0-9])(dts[.\\s_-]?hd|dts[.\\s_-]?ma|dtshd)(?:$|[^a-z0-9])")
        private val DTS_REGEX = Regex("(?:^|[^a-z0-9])dts(?:$|[^a-z0-9])")
        private val SURROUND_51_REGEX = Regex("(?:^|[^a-z0-9])(5\\.1|dd5\\.1|ddp5\\.1|eac3|ec3|ac3)(?:$|[^a-z0-9])")
        private val STEREO_REGEX = Regex("(?:^|[^a-z0-9])(2\\.0|stereo|aac)(?:$|[^a-z0-9])")

        private val ENGLISH_TAG_REGEX = Regex("(?:^|[^a-z0-9])(eng|english)(?:$|[^a-z0-9])")
        private val MULTI_TAG_REGEX = Regex("(?:^|[^a-z0-9])multi(?:$|[^a-z0-9])")

        private val FOREIGN_TAG_LABELS = listOf(
            Regex("(?:^|[^a-z0-9])(french|vff|truefrench|vfq)(?:$|[^a-z0-9])") to "French",
            Regex("(?:^|[^a-z0-9])(spanish|espanol|latino|castellano)(?:$|[^a-z0-9])") to "Spanish",
            Regex("(?:^|[^a-z0-9])(german|deutsch)(?:$|[^a-z0-9])") to "German",
            Regex("(?:^|[^a-z0-9])(italian|ita)(?:$|[^a-z0-9])") to "Italian",
            Regex("(?:^|[^a-z0-9])(russian|rus)(?:$|[^a-z0-9])") to "Russian",
            Regex("(?:^|[^a-z0-9])(hindi|hin)(?:$|[^a-z0-9])") to "Hindi"
        )

        private val LANGUAGE_NAMES = mapOf(
            "eng" to "English",
            "en" to "English",
            "english" to "English",
            "spa" to "Spanish",
            "es" to "Spanish",
            "fre" to "French",
            "fra" to "French",
            "fr" to "French",
            "ger" to "German",
            "deu" to "German",
            "de" to "German",
            "ita" to "Italian",
            "it" to "Italian",
            "jpn" to "Japanese",
            "ja" to "Japanese",
            "kor" to "Korean",
            "ko" to "Korean",
            "por" to "Portuguese",
            "pt" to "Portuguese",
            "rus" to "Russian",
            "ru" to "Russian",
            "hin" to "Hindi",
            "hi" to "Hindi",
            "chi" to "Chinese",
            "zho" to "Chinese",
            "zh" to "Chinese"
        )
    }
}
