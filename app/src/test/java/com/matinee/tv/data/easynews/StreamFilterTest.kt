package com.matinee.tv.data.easynews

import com.matinee.tv.data.model.EasynewsRawItem
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.StreamResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamFilterTest {

    private fun filterWithAv1(allowAv1: Boolean): StreamFilter {
        return StreamFilter(object : CodecCapabilityProvider {
            override fun hasHardwareAv1Decoder(): Boolean = allowAv1
        })
    }

    private fun sampleRawItem(
        id: String = "hash1",
        filename: String = "The.Matrix.1999.1080p.BluRay.x264.AC3.mkv",
        subject: String = "The Matrix 1999",
        newsgroups: String = "alt.binaries.movies",
        sizeBytes: Long = 3_500_000_000L,
        durationSeconds: Int? = 136 * 60,
        width: Int? = 1920,
        height: Int? = 1080,
        vcodec: String? = "h264",
        acodec: String? = "ac3",
        alangs: List<String> = listOf("eng"),
        channels: Int? = 6,
        isVirus: Boolean = false,
        isPasswordProtected: Boolean = false
    ) = EasynewsRawItem(
        id = id,
        filename = filename,
        extension = "mkv",
        subject = subject,
        newsgroups = newsgroups,
        sizeBytes = sizeBytes,
        durationSeconds = durationSeconds,
        width = width,
        height = height,
        videoCodecRaw = vcodec,
        audioCodecRaw = acodec,
        audioLanguages = alangs,
        audioChannels = channels,
        isVirus = isVirus,
        isPasswordProtected = isPasswordProtected,
        streamUrl = "https://members.easynews.com/dl/$id.mkv"
    )

    @Test
    fun `rejects adult and junk keywords across filename subject and newsgroup`() {
        val filter = filterWithAv1(false)
        val movie = EasynewsSearchTarget.Movie(603, "The Matrix", 1999, 136)

        val items = listOf(
            sampleRawItem(id = "1", filename = "The.Matrix.1999.SAMPLE.1080p.mkv"),
            sampleRawItem(id = "2", filename = "The.Matrix.1999.Trailer.1080p.mkv"),
            sampleRawItem(id = "3", subject = "The Matrix 1999 XXX Parody"),
            sampleRawItem(id = "4", newsgroups = "alt.binaries.erotica"),
            sampleRawItem(id = "5", filename = "The.Matrix.1999.1080p.NSFW.mkv"),
            sampleRawItem(id = "6", filename = "The.Matrix.1999.1080p.x264.mkv")
        )

        val result = filter.filterAndRank(items, movie)
        assertEquals(1, result.size)
        assertEquals("6", result.first().id)
    }

    @Test
    fun `does not false positive block legitimate substrings like sussex or java`() {
        val filter = filterWithAv1(false)
        val movie = EasynewsSearchTarget.Movie(1, "Sussex Java", 2022, 100)

        val items = listOf(
            sampleRawItem(
                id = "ok",
                filename = "Sussex.Java.2022.1080p.WEB.x264.mkv",
                subject = "Sussex Java 2022",
                durationSeconds = 100 * 60
            )
        )
        val result = filter.filterAndRank(items, movie)
        assertEquals(1, result.size)
    }

    @Test
    fun `enforces movie title and plus or minus one year tolerance`() {
        val filter = filterWithAv1(false)
        val movie = EasynewsSearchTarget.Movie(10, "Dune: Part Two", 2024, 166)

        val items = listOf(
            sampleRawItem(id = "exact", filename = "Dune.Part.Two.2024.1080p.mkv", durationSeconds = 166 * 60),
            sampleRawItem(id = "minus1", filename = "Dune.Part.Two.2023.1080p.mkv", durationSeconds = 166 * 60),
            sampleRawItem(id = "plus1", filename = "Dune.Part.Two.2025.1080p.mkv", durationSeconds = 166 * 60),
            sampleRawItem(id = "wrongYear", filename = "Dune.Part.Two.2020.1080p.mkv", durationSeconds = 166 * 60),
            sampleRawItem(id = "wrongTitle", filename = "Dune.2024.1080p.mkv", durationSeconds = 166 * 60)
        )

        val result = filter.filterAndRank(items, movie)
        assertEquals(setOf("exact", "minus1", "plus1"), result.map { it.id }.toSet())
    }

    @Test
    fun `enforces tv show title and exact episode pattern`() {
        val filter = filterWithAv1(false)
        val ep = EasynewsSearchTarget.Episode(1396, "Breaking Bad", 1, 2, "Cat's in the Bag...", 48)

        val items = listOf(
            sampleRawItem(id = "s01e02", filename = "Breaking.Bad.S01E02.1080p.mkv", durationSeconds = 48 * 60),
            sampleRawItem(id = "1x02", filename = "Breaking.Bad.1x02.720p.mkv", durationSeconds = 48 * 60, width = null, height = null),
            sampleRawItem(id = "wrongEp", filename = "Breaking.Bad.S01E20.1080p.mkv", durationSeconds = 48 * 60),
            sampleRawItem(id = "wrongSeason", filename = "Breaking.Bad.S02E02.1080p.mkv", durationSeconds = 48 * 60)
        )

        val result = filter.filterAndRank(items, ep)
        assertEquals(setOf("s01e02", "1x02"), result.map { it.id }.toSet())
    }

    @Test
    fun `enforces runtime sanity check under 5 min and plus or minus 25 percent`() {
        val filter = filterWithAv1(false)
        val movie = EasynewsSearchTarget.Movie(1, "Inception", 2010, 148)

        val items = listOf(
            sampleRawItem(id = "short", filename = "Inception.2010.1080p.mkv", durationSeconds = 240, sizeBytes = 2_000_000_000L),
            sampleRawItem(id = "tooShort", filename = "Inception.2010.1080p.mkv", durationSeconds = 90 * 60, sizeBytes = 2_100_000_000L),
            sampleRawItem(id = "tooLong", filename = "Inception.2010.1080p.mkv", durationSeconds = 220 * 60, sizeBytes = 2_200_000_000L),
            sampleRawItem(id = "valid", filename = "Inception.2010.1080p.mkv", durationSeconds = 148 * 60, sizeBytes = 2_300_000_000L),
            sampleRawItem(id = "unknownDuration", filename = "Inception.2010.1080p.mkv", durationSeconds = null, sizeBytes = 2_400_000_000L)
        )

        val result = filter.filterAndRank(items, movie)
        assertEquals(setOf("valid", "unknownDuration"), result.map { it.id }.toSet())
    }

    @Test
    fun `filters out av1 streams when hardware av1 decoder is absent`() {
        val movie = EasynewsSearchTarget.Movie(1, "Alien", 1979, 117)
        val items = listOf(
            sampleRawItem(id = "av1", filename = "Alien.1979.1080p.AV1.mkv", vcodec = "av1", durationSeconds = 117 * 60),
            sampleRawItem(id = "hevc", filename = "Alien.1979.1080p.x265.mkv", vcodec = "hevc", durationSeconds = 117 * 60)
        )

        val withoutAv1 = filterWithAv1(false).filterAndRank(items, movie)
        assertEquals(listOf("hevc"), withoutAv1.map { it.id })

        val withAv1 = filterWithAv1(true).filterAndRank(items, movie)
        assertEquals(2, withAv1.size)
    }

    @Test
    fun `auto ranking prefers sensible 4k or 1080p english streams over bloated remuxes`() {
        val filter = filterWithAv1(false)
        val movie = EasynewsSearchTarget.Movie(1, "Blade Runner", 1982, 117)
        val gb = 1024L * 1024L * 1024L

        val items = listOf(
            sampleRawItem(
                id = "remux70gb",
                filename = "Blade.Runner.1982.2160p.HDR.HEVC.TrueHD.Atmos.mkv",
                sizeBytes = 70L * gb,
                durationSeconds = 117 * 60,
                width = 3840,
                height = 2160,
                vcodec = "hevc",
                acodec = "truehd",
                alangs = listOf("eng"),
                channels = 8
            ),
            sampleRawItem(
                id = "spanish1080",
                filename = "Blade.Runner.1982.1080p.x264.mkv",
                sizeBytes = 3L * gb,
                durationSeconds = 117 * 60,
                width = 1920,
                height = 1080,
                vcodec = "h264",
                acodec = "ac3",
                alangs = listOf("spa"),
                channels = 6
            ),
            sampleRawItem(
                id = "clean4k",
                filename = "Blade.Runner.1982.2160p.HDR.x265.Atmos.mkv",
                sizeBytes = 9L * gb,
                durationSeconds = 117 * 60,
                width = 3840,
                height = 2160,
                vcodec = "hevc",
                acodec = "eac3",
                alangs = listOf("eng"),
                channels = 6
            )
        )

        val ranked = filter.filterAndRank(items, movie)
        assertEquals(3, ranked.size)
        val best = filter.pickBestStream(ranked)
        assertNotNull(best)
        assertEquals("clean4k", best?.id)
        assertEquals(StreamResolution.UHD_4K, best?.resolutionTier)
        assertEquals("4K HDR • 9.0 GB • English", best?.primaryLabel)
        assertEquals("HEVC", best?.codecBadge)
        assertEquals("Atmos", best?.audioBadge)
        assertFalse(best?.primaryLabel?.contains("Blade.Runner") == true)
        assertEquals("spanish1080", ranked.last().id)
    }

    @Test
    fun `drops virus and password protected items`() {
        val filter = filterWithAv1(false)
        val movie = EasynewsSearchTarget.Movie(1, "Heat", 1995, 170)

        val items = listOf(
            sampleRawItem(id = "virus", filename = "Heat.1995.1080p.mkv", durationSeconds = 170 * 60, isVirus = true),
            sampleRawItem(id = "pwd", filename = "Heat.1995.1080p.mkv", durationSeconds = 170 * 60, isPasswordProtected = true)
        )

        val result = filter.filterAndRank(items, movie)
        assertTrue(result.isEmpty())
        assertNull(filter.pickBestStream(result))
    }
}
