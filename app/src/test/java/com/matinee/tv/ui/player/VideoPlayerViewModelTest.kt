package com.matinee.tv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoPlayerViewModelTest {

    @Test
    fun `findPreferredEnglishAudioTrackId matches English variants without false positives`() {
        val tracks = listOf(
            PlayerTrackOption(id = -1, name = "Disable"),
            PlayerTrackOption(id = 1, name = "Track 1 - [French]"),
            PlayerTrackOption(id = 2, name = "Track 2 - [Japanese]"),
            PlayerTrackOption(id = 3, name = "Track 3 - [English] (AC3 5.1)")
        )
        assertEquals(3, VideoPlayerViewModel.findPreferredEnglishAudioTrackId(tracks))

        val isoCodeTracks = listOf(
            PlayerTrackOption(id = 4, name = "Audio 1 [spa]"),
            PlayerTrackOption(id = 5, name = "Audio 2 [eng]")
        )
        assertEquals(5, VideoPlayerViewModel.findPreferredEnglishAudioTrackId(isoCodeTracks))

        val shortCodeTracks = listOf(
            PlayerTrackOption(id = 6, name = "Track 1 - en"),
            PlayerTrackOption(id = 7, name = "Track 2 - de")
        )
        assertEquals(6, VideoPlayerViewModel.findPreferredEnglishAudioTrackId(shortCodeTracks))

        val noEnglishTracks = listOf(
            PlayerTrackOption(id = 8, name = "French"),
            PlayerTrackOption(id = 9, name = "Svenska")
        )
        assertNull(VideoPlayerViewModel.findPreferredEnglishAudioTrackId(noEnglishTracks))
    }

    @Test
    fun `formatDurationMs formats minutes and hours cleanly`() {
        assertEquals("0:00", VideoPlayerViewModel.formatDurationMs(0L))
        assertEquals("1:05", VideoPlayerViewModel.formatDurationMs(65_000L))
        assertEquals("1:02:03", VideoPlayerViewModel.formatDurationMs((3600 + 120 + 3) * 1000L))
    }
}
