package com.matinee.tv.data.model

enum class StreamResolution(val label: String, val filterRank: Int) {
    UHD_4K("4K", 4),
    FHD_1080P("1080p", 3),
    HD_720P("720p", 2),
    SD("SD", 1)
}

enum class SourceResolutionFilter(val label: String) {
    ALL("All"),
    UHD_4K("4K"),
    FHD_1080P("1080p"),
    HD_720P("720p");

    fun matches(resolution: StreamResolution): Boolean = when (this) {
        ALL -> true
        UHD_4K -> resolution == StreamResolution.UHD_4K
        FHD_1080P -> resolution == StreamResolution.FHD_1080P
        HD_720P -> resolution == StreamResolution.HD_720P
    }
}

sealed interface EasynewsSearchTarget {
    val displayTitle: String
    val subtitle: String?
    val runtimeMinutes: Int?
    val posterPath: String?
    val backdropPath: String?

    data class Movie(
        val tmdbId: Int,
        val title: String,
        val releaseYear: Int?,
        override val runtimeMinutes: Int?,
        override val posterPath: String? = null,
        override val backdropPath: String? = null
    ) : EasynewsSearchTarget {
        override val displayTitle: String = title
        override val subtitle: String? = releaseYear?.toString()
    }

    data class Episode(
        val showId: Int,
        val showTitle: String,
        val seasonNumber: Int,
        val episodeNumber: Int,
        val episodeName: String,
        override val runtimeMinutes: Int?,
        override val posterPath: String? = null,
        override val backdropPath: String? = null,
        val showReleaseYear: String? = null
    ) : EasynewsSearchTarget {
        override val displayTitle: String =
            "$showTitle ${"S%02dE%02d".format(seasonNumber, episodeNumber)}"
        override val subtitle: String = episodeName
    }
}

/**
 * Raw parsed item from Easynews solr-search before client-side Safety Filter Layer 3.
 * Never exposed to the UI.
 */
data class EasynewsRawItem(
    val id: String,
    val filename: String,
    val extension: String,
    val subject: String,
    val newsgroups: String,
    val sizeBytes: Long,
    val durationSeconds: Int?,
    val width: Int?,
    val height: Int?,
    val videoCodecRaw: String?,
    val audioCodecRaw: String?,
    val audioLanguages: List<String>,
    val audioChannels: Int?,
    val isVirus: Boolean,
    val isPasswordProtected: Boolean,
    val streamUrl: String
)

/**
 * UI-safe, validated, and ranked Easynews stream ready for display in Choose Source
 * or 1-click Play. Raw Usenet filenames, subjects, and newsgroups are omitted by design.
 */
data class EasynewsStream(
    val id: String,
    val streamUrl: String,
    val resolutionTier: StreamResolution,
    val resolutionLabel: String,
    val sizeBytes: Long,
    val formattedSize: String,
    val languageLabel: String?,
    val isEnglish: Boolean,
    val primaryLabel: String,
    val audioBadge: String?,
    val codecBadge: String?,
    val isAv1: Boolean,
    val durationSeconds: Int?,
    val score: Int
)
