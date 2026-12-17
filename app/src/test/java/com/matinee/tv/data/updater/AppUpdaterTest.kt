package com.matinee.tv.data.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun parseManifest_validJson_returnsManifestAndFormatsDisplayVersion() {
        val json = """
            {
              "versionCode": 2,
              "versionName": "1.1.0",
              "apkUrl": "https://github.com/example/matinee-releases/releases/latest/download/matinee.apk",
              "releaseNotes": "Faster Easynews search and improved subtitle support."
            }
        """.trimIndent()

        val manifest = AppUpdater.parseManifest(json)
        assertNotNull(manifest)
        assertEquals(2, manifest!!.versionCode)
        assertEquals("1.1.0", manifest.versionName)
        assertEquals("v1.1.0", manifest.displayVersion)
        assertEquals(
            "https://github.com/example/matinee-releases/releases/latest/download/matinee.apk",
            manifest.apkUrl
        )
        assertEquals("Faster Easynews search and improved subtitle support.", manifest.releaseNotes)
    }

    @Test
    fun parseManifest_invalidOrMissingFields_returnsNull() {
        assertNull(AppUpdater.parseManifest("not json"))
        assertNull(AppUpdater.parseManifest("""{"versionCode": 0, "versionName": "1.0.0", "apkUrl": "https://example.com/app.apk"}"""))
        assertNull(AppUpdater.parseManifest("""{"versionCode": 2, "versionName": "1.1.0", "apkUrl": "ftp://example.com/app.apk"}"""))
    }

    @Test
    fun isUpdateAvailable_comparesVersionCodes() {
        val manifest = UpdateManifest(
            versionCode = 2,
            versionName = "v1.1.0",
            apkUrl = "https://example.com/matinee.apk"
        )
        assertEquals("v1.1.0", manifest.displayVersion)
        assertTrue(AppUpdater.isUpdateAvailable(manifest, currentVersionCode = 1))
        assertFalse(AppUpdater.isUpdateAvailable(manifest, currentVersionCode = 2))
        assertFalse(AppUpdater.isUpdateAvailable(manifest, currentVersionCode = 3))
    }
}
