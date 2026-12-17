package com.matinee.tv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.matinee.tv.BuildConfig
import com.matinee.tv.data.remote.TraktAuthApi
import com.matinee.tv.data.remote.model.TraktRefreshTokenRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

private val Context.matineeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "matinee_secure_store"
)

data class EasynewsCredentials(
    val username: String,
    val password: String
)

data class TraktTokens(
    val accessToken: String,
    val refreshToken: String,
    val createdAt: Long,
    val expiresIn: Long
)

data class PlaybackPreferences(
    val autoSelectEnglishAudio: Boolean = true,
    val subtitlesOffByDefault: Boolean = true,
    val letterboxdProfileUrl: String = BuildConfig.LETTERBOXD_PROFILE_URL
)

data class ApiKeysStatus(
    val hasTmdbKey: Boolean = false,
    val hasTraktKeys: Boolean = false,
    val hasMdbListKey: Boolean = false
)

/**
 * Manages encrypted Easynews credentials, encrypted Trakt OAuth tokens,
 * and playback/ratings preferences using Jetpack DataStore + Google Tink.
 */
class CredentialManager(private val context: Context) {

    private val tink = TinkAeadProvider(context.applicationContext)
    private val dataStore = context.applicationContext.matineeDataStore
    private val traktRefreshMutex = Mutex()
    private val cachedTmdbKey = AtomicReference<String?>(null)
    private val cachedTraktClientId = AtomicReference<String?>(null)

    private object Keys {
        val EASYNEWS_USER = stringPreferencesKey("enc_easynews_user")
        val EASYNEWS_PASS = stringPreferencesKey("enc_easynews_pass")

        val TMDB_API_KEY = stringPreferencesKey("enc_tmdb_api_key")
        val TRAKT_CLIENT_ID = stringPreferencesKey("enc_trakt_client_id")
        val TRAKT_CLIENT_SECRET = stringPreferencesKey("enc_trakt_client_secret")
        val MDBLIST_API_KEY = stringPreferencesKey("enc_mdblist_api_key")

        val TRAKT_ACCESS_TOKEN = stringPreferencesKey("enc_trakt_access_token")
        val TRAKT_REFRESH_TOKEN = stringPreferencesKey("enc_trakt_refresh_token")
        val TRAKT_CREATED_AT = longPreferencesKey("trakt_created_at")
        val TRAKT_EXPIRES_IN = longPreferencesKey("trakt_expires_in")

        val AUTO_SELECT_ENGLISH_AUDIO = booleanPreferencesKey("pref_auto_english_audio")
        val SUBTITLES_OFF_BY_DEFAULT = booleanPreferencesKey("pref_subtitles_off_default")
        val LETTERBOXD_PROFILE_URL = stringPreferencesKey("pref_letterboxd_profile_url")
        val LAST_LETTERBOXD_SYNC_MS = longPreferencesKey("last_letterboxd_sync_ms")
        val LAST_TRAKT_SYNC_MS = longPreferencesKey("last_trakt_sync_ms")
    }

    private val safeData: Flow<Preferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val hasEasynewsCredentialsFlow: Flow<Boolean> = safeData.map { prefs ->
        !prefs[Keys.EASYNEWS_USER].isNullOrBlank() && !prefs[Keys.EASYNEWS_PASS].isNullOrBlank()
    }

    val easynewsUsernameFlow: Flow<String?> = safeData.map { prefs ->
        prefs[Keys.EASYNEWS_USER]?.let { tink.decrypt(it) }
    }

    val hasTraktTokensFlow: Flow<Boolean> = safeData.map { prefs ->
        !prefs[Keys.TRAKT_ACCESS_TOKEN].isNullOrBlank() &&
            !prefs[Keys.TRAKT_REFRESH_TOKEN].isNullOrBlank()
    }

    val apiKeysStatusFlow: Flow<ApiKeysStatus> = safeData.map { prefs ->
        val hasTmdb = !prefs[Keys.TMDB_API_KEY].isNullOrBlank() || BuildConfig.TMDB_API_KEY.isNotBlank()
        val hasTrakt = !prefs[Keys.TRAKT_CLIENT_ID].isNullOrBlank() || BuildConfig.TRAKT_CLIENT_ID.isNotBlank()
        val hasMdbList = !prefs[Keys.MDBLIST_API_KEY].isNullOrBlank() || BuildConfig.MDBLIST_API_KEY.isNotBlank()
        ApiKeysStatus(
            hasTmdbKey = hasTmdb,
            hasTraktKeys = hasTrakt,
            hasMdbListKey = hasMdbList
        )
    }

    suspend fun saveTmdbApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            clearTmdbApiKey()
            return
        }
        val enc = tink.encrypt(trimmed)
        dataStore.edit { prefs -> prefs[Keys.TMDB_API_KEY] = enc }
        cachedTmdbKey.set(trimmed)
    }

    suspend fun clearTmdbApiKey() {
        dataStore.edit { prefs -> prefs.remove(Keys.TMDB_API_KEY) }
        cachedTmdbKey.set(BuildConfig.TMDB_API_KEY.trim())
    }

    suspend fun getTmdbApiKey(): String {
        val prefs = safeData.first()
        val decrypted = prefs[Keys.TMDB_API_KEY]?.let { tink.decrypt(it) }?.trim()
        val resolved = decrypted?.takeIf { it.isNotBlank() } ?: BuildConfig.TMDB_API_KEY.trim()
        cachedTmdbKey.set(resolved)
        return resolved
    }

    fun getTmdbApiKeySync(): String {
        cachedTmdbKey.get()?.let { return it }
        return runBlocking { getTmdbApiKey() }
    }

    suspend fun saveTraktApiKeys(clientId: String, clientSecret: String = "") {
        val trimmedId = clientId.trim()
        val trimmedSecret = clientSecret.trim()
        if (trimmedId.isBlank()) {
            clearTraktApiKeys()
            return
        }
        val encId = tink.encrypt(trimmedId)
        val encSecret = trimmedSecret.takeIf { it.isNotBlank() }?.let { tink.encrypt(it) }
        dataStore.edit { prefs ->
            prefs[Keys.TRAKT_CLIENT_ID] = encId
            if (encSecret != null) {
                prefs[Keys.TRAKT_CLIENT_SECRET] = encSecret
            } else {
                prefs.remove(Keys.TRAKT_CLIENT_SECRET)
            }
        }
        cachedTraktClientId.set(trimmedId)
    }

    suspend fun clearTraktApiKeys() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.TRAKT_CLIENT_ID)
            prefs.remove(Keys.TRAKT_CLIENT_SECRET)
        }
        cachedTraktClientId.set(BuildConfig.TRAKT_CLIENT_ID.trim())
    }

    suspend fun getTraktClientId(): String {
        val prefs = safeData.first()
        val decrypted = prefs[Keys.TRAKT_CLIENT_ID]?.let { tink.decrypt(it) }?.trim()
        val resolved = decrypted?.takeIf { it.isNotBlank() } ?: BuildConfig.TRAKT_CLIENT_ID.trim()
        cachedTraktClientId.set(resolved)
        return resolved
    }

    fun getTraktClientIdSync(): String {
        cachedTraktClientId.get()?.let { return it }
        return runBlocking { getTraktClientId() }
    }

    suspend fun getTraktClientSecret(): String {
        val prefs = safeData.first()
        val decrypted = prefs[Keys.TRAKT_CLIENT_SECRET]?.let { tink.decrypt(it) }?.trim()
        return decrypted?.takeIf { it.isNotBlank() } ?: BuildConfig.TRAKT_CLIENT_SECRET.trim()
    }

    suspend fun saveMdbListApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            clearMdbListApiKey()
            return
        }
        val enc = tink.encrypt(trimmed)
        dataStore.edit { prefs -> prefs[Keys.MDBLIST_API_KEY] = enc }
    }

    suspend fun clearMdbListApiKey() {
        dataStore.edit { prefs -> prefs.remove(Keys.MDBLIST_API_KEY) }
    }

    suspend fun getMdbListApiKey(): String {
        val prefs = safeData.first()
        val decrypted = prefs[Keys.MDBLIST_API_KEY]?.let { tink.decrypt(it) }?.trim()
        return decrypted?.takeIf { it.isNotBlank() } ?: BuildConfig.MDBLIST_API_KEY.trim()
    }

    val playbackPreferencesFlow: Flow<PlaybackPreferences> = safeData.map { prefs ->
        PlaybackPreferences(
            autoSelectEnglishAudio = prefs[Keys.AUTO_SELECT_ENGLISH_AUDIO] ?: true,
            subtitlesOffByDefault = prefs[Keys.SUBTITLES_OFF_BY_DEFAULT] ?: true,
            letterboxdProfileUrl = prefs[Keys.LETTERBOXD_PROFILE_URL]
                ?.takeIf { it.isNotBlank() }
                ?: BuildConfig.LETTERBOXD_PROFILE_URL
        )
    }

    suspend fun saveEasynewsCredentials(username: String, password: String) {
        val encUser = tink.encrypt(username.trim())
        val encPass = tink.encrypt(password)
        dataStore.edit { prefs ->
            prefs[Keys.EASYNEWS_USER] = encUser
            prefs[Keys.EASYNEWS_PASS] = encPass
        }
    }

    suspend fun getEasynewsCredentials(): EasynewsCredentials? {
        val prefs = safeData.first()
        val encUser = prefs[Keys.EASYNEWS_USER] ?: return null
        val encPass = prefs[Keys.EASYNEWS_PASS] ?: return null
        val user = tink.decrypt(encUser) ?: return null
        val pass = tink.decrypt(encPass) ?: return null
        return EasynewsCredentials(username = user, password = pass)
    }

    suspend fun clearEasynewsCredentials() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.EASYNEWS_USER)
            prefs.remove(Keys.EASYNEWS_PASS)
        }
    }

    suspend fun saveTraktTokens(
        accessToken: String,
        refreshToken: String,
        createdAt: Long,
        expiresIn: Long
    ) {
        val encAccess = tink.encrypt(accessToken)
        val encRefresh = tink.encrypt(refreshToken)
        dataStore.edit { prefs ->
            prefs[Keys.TRAKT_ACCESS_TOKEN] = encAccess
            prefs[Keys.TRAKT_REFRESH_TOKEN] = encRefresh
            prefs[Keys.TRAKT_CREATED_AT] = createdAt
            prefs[Keys.TRAKT_EXPIRES_IN] = expiresIn
        }
    }

    suspend fun getTraktTokens(): TraktTokens? {
        val prefs = safeData.first()
        val encAccess = prefs[Keys.TRAKT_ACCESS_TOKEN] ?: return null
        val encRefresh = prefs[Keys.TRAKT_REFRESH_TOKEN] ?: return null
        val access = tink.decrypt(encAccess) ?: return null
        val refresh = tink.decrypt(encRefresh) ?: return null
        val createdAt = prefs[Keys.TRAKT_CREATED_AT] ?: 0L
        val expiresIn = prefs[Keys.TRAKT_EXPIRES_IN] ?: 0L
        return TraktTokens(
            accessToken = access,
            refreshToken = refresh,
            createdAt = createdAt,
            expiresIn = expiresIn
        )
    }

    suspend fun clearTraktTokens() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.TRAKT_ACCESS_TOKEN)
            prefs.remove(Keys.TRAKT_REFRESH_TOKEN)
            prefs.remove(Keys.TRAKT_CREATED_AT)
            prefs.remove(Keys.TRAKT_EXPIRES_IN)
        }
    }

    /**
     * Returns a valid Trakt access token, refreshing atomically if expired or within 5 minutes of expiry.
     * Single-use refresh tokens are protected by [traktRefreshMutex].
     */
    suspend fun getValidTraktAccessToken(traktAuthApi: TraktAuthApi): String? {
        val current = getTraktTokens() ?: return null
        val nowSeconds = System.currentTimeMillis() / 1000L
        val expiryBufferSeconds = 300L
        if (nowSeconds < (current.createdAt + current.expiresIn - expiryBufferSeconds)) {
            return current.accessToken
        }

        return traktRefreshMutex.withLock {
            val latest = getTraktTokens() ?: return@withLock null
            val checkNow = System.currentTimeMillis() / 1000L
            if (checkNow < (latest.createdAt + latest.expiresIn - expiryBufferSeconds)) {
                return@withLock latest.accessToken
            }

            val clientId = getTraktClientId()
            val clientSecret = getTraktClientSecret().ifBlank { null }
            if (clientId.isBlank()) {
                return@withLock null
            }

            try {
                val response = traktAuthApi.refreshToken(
                    TraktRefreshTokenRequest(
                        refreshToken = latest.refreshToken,
                        clientId = clientId,
                        clientSecret = clientSecret
                    )
                )
                if (response.isSuccessful) {
                    val body = response.body() ?: return@withLock null
                    saveTraktTokens(
                        accessToken = body.accessToken,
                        refreshToken = body.refreshToken,
                        createdAt = body.createdAt,
                        expiresIn = body.expiresIn
                    )
                    body.accessToken
                } else {
                    if (response.code() == 400 || response.code() == 401) {
                        clearTraktTokens()
                    }
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun setAutoSelectEnglishAudio(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_SELECT_ENGLISH_AUDIO] = enabled
        }
    }

    suspend fun setSubtitlesOffByDefault(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.SUBTITLES_OFF_BY_DEFAULT] = enabled
        }
    }

    suspend fun setLetterboxdProfileUrl(url: String) {
        dataStore.edit { prefs ->
            prefs[Keys.LETTERBOXD_PROFILE_URL] = url.trim()
        }
    }

    val lastLetterboxdSyncMsFlow: Flow<Long> = safeData.map { prefs ->
        prefs[Keys.LAST_LETTERBOXD_SYNC_MS] ?: 0L
    }

    suspend fun setLastLetterboxdSyncMs(timestampMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_LETTERBOXD_SYNC_MS] = timestampMs
        }
    }

    val lastTraktSyncMsFlow: Flow<Long> = safeData.map { prefs ->
        prefs[Keys.LAST_TRAKT_SYNC_MS] ?: 0L
    }

    suspend fun setLastTraktSyncMs(timestampMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_TRAKT_SYNC_MS] = timestampMs
        }
    }
}
