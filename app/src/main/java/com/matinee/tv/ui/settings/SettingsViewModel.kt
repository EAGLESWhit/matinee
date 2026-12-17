package com.matinee.tv.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.BuildConfig
import com.matinee.tv.data.local.ApiKeysStatus
import com.matinee.tv.data.local.PlaybackPreferences
import com.matinee.tv.data.remote.model.TraktDeviceCodeRequest
import com.matinee.tv.data.remote.model.TraktDeviceTokenRequest
import com.matinee.tv.data.remote.model.TraktRevokeRequest
import com.matinee.tv.data.updater.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface TraktDeviceFlowState {
    data object Idle : TraktDeviceFlowState
    data object RequestingCode : TraktDeviceFlowState
    data class WaitingForUser(
        val userCode: String,
        val verificationUrl: String,
        val secondsRemaining: Int
    ) : TraktDeviceFlowState
    data class Error(val message: String) : TraktDeviceFlowState
}

data class SettingsUiState(
    val isEasynewsConnected: Boolean = false,
    val easynewsUsername: String? = null,
    val isTestingEasynews: Boolean = false,
    val easynewsMessage: String? = null,
    val isEasynewsError: Boolean = false,
    val isTraktConnected: Boolean = false,
    val traktFlowState: TraktDeviceFlowState = TraktDeviceFlowState.Idle,
    val isDisconnectingTrakt: Boolean = false,
    val preferences: PlaybackPreferences = PlaybackPreferences(),
    val apiKeysStatus: ApiKeysStatus = ApiKeysStatus(),
    val apiKeysMessage: String? = null,
    val resolvedLetterboxdUsername: String? = null,
    val isResolvingLetterboxd: Boolean = false,
    val updateStatusMessage: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val credentialManager = container.credentialManager
    private val traktAuthApi = container.traktAuthApi
    private val easynewsAuthTester = container.easynewsAuthTester
    private val letterboxdResolver = container.letterboxdProfileResolver
    private val appUpdater = container.appUpdater

    private val isTestingEasynews = MutableStateFlow(false)
    private val easynewsMessage = MutableStateFlow<Pair<String, Boolean>?>(null)
    private val traktFlowState = MutableStateFlow<TraktDeviceFlowState>(TraktDeviceFlowState.Idle)
    private val isDisconnectingTrakt = MutableStateFlow(false)
    private val resolvedLetterboxdUsername = MutableStateFlow<String?>(null)
    private val isResolvingLetterboxd = MutableStateFlow(false)
    private val updateStatusMessage = MutableStateFlow<String?>(null)
    private val apiKeysMessage = MutableStateFlow<String?>(null)

    private var traktPollJob: Job? = null

    private data class TransientState(
        val isTestingEasynews: Boolean,
        val easynewsMessage: Pair<String, Boolean>?,
        val traktFlowState: TraktDeviceFlowState,
        val isDisconnectingTrakt: Boolean,
        val resolvedLetterboxdUsername: String?,
        val isResolvingLetterboxd: Boolean,
        val updateStatusMessage: String?,
        val apiKeysStatus: ApiKeysStatus = ApiKeysStatus(),
        val apiKeysMessage: String? = null
    )

    private val transientFlow = combine(
        isTestingEasynews,
        easynewsMessage,
        traktFlowState,
        isDisconnectingTrakt,
        resolvedLetterboxdUsername
    ) { testing, msg, traktState, disconnecting, lbUser ->
        TransientState(
            isTestingEasynews = testing,
            easynewsMessage = msg,
            traktFlowState = traktState,
            isDisconnectingTrakt = disconnecting,
            resolvedLetterboxdUsername = lbUser,
            isResolvingLetterboxd = isResolvingLetterboxd.value,
            updateStatusMessage = updateStatusMessage.value
        )
    }.combine(
        combine(
            isResolvingLetterboxd,
            updateStatusMessage,
            credentialManager.apiKeysStatusFlow,
            apiKeysMessage
        ) { resolving, updateMsg, keysStatus, keysMsg ->
            Quad(resolving, updateMsg, keysStatus, keysMsg)
        }
    ) { base, extra ->
        base.copy(
            isResolvingLetterboxd = extra.first,
            updateStatusMessage = extra.second,
            apiKeysStatus = extra.third,
            apiKeysMessage = extra.fourth
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    val uiState: StateFlow<SettingsUiState> = combine(
        credentialManager.hasEasynewsCredentialsFlow,
        credentialManager.easynewsUsernameFlow,
        credentialManager.hasTraktTokensFlow,
        credentialManager.playbackPreferencesFlow,
        transientFlow
    ) { hasEasynews, easynewsUser, hasTrakt, prefs, transient ->
        SettingsUiState(
            isEasynewsConnected = hasEasynews,
            easynewsUsername = easynewsUser,
            isTestingEasynews = transient.isTestingEasynews,
            easynewsMessage = transient.easynewsMessage?.first,
            isEasynewsError = transient.easynewsMessage?.second ?: false,
            isTraktConnected = hasTrakt,
            traktFlowState = transient.traktFlowState,
            isDisconnectingTrakt = transient.isDisconnectingTrakt,
            preferences = prefs,
            apiKeysStatus = transient.apiKeysStatus,
            apiKeysMessage = transient.apiKeysMessage,
            resolvedLetterboxdUsername = transient.resolvedLetterboxdUsername,
            isResolvingLetterboxd = transient.isResolvingLetterboxd,
            updateStatusMessage = transient.updateStatusMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    init {
        resolveLetterboxdProfile()
    }

    fun resolveLetterboxdProfile() {
        viewModelScope.launch {
            isResolvingLetterboxd.value = true
            val url = uiState.value.preferences.letterboxdProfileUrl
                .ifBlank { BuildConfig.LETTERBOXD_PROFILE_URL }
            resolvedLetterboxdUsername.value = letterboxdResolver.resolveUsername(url)
            isResolvingLetterboxd.value = false
        }
    }

    fun testAndSaveEasynews(
        username: String,
        password: String,
        onSuccess: () -> Unit = {}
    ) {
        if (isTestingEasynews.value) return
        viewModelScope.launch {
            isTestingEasynews.value = true
            easynewsMessage.value = null
            val result = easynewsAuthTester.verifyCredentials(username, password)
            result.fold(
                onSuccess = {
                    credentialManager.saveEasynewsCredentials(username, password)
                    easynewsMessage.value = "Easynews login verified and saved." to false
                    isTestingEasynews.value = false
                    onSuccess()
                },
                onFailure = { error ->
                    easynewsMessage.value =
                        (error.message ?: "Unable to verify Easynews login.") to true
                    isTestingEasynews.value = false
                }
            )
        }
    }

    fun disconnectEasynews() {
        viewModelScope.launch {
            credentialManager.clearEasynewsCredentials()
            easynewsMessage.value = "Easynews account disconnected." to false
        }
    }

    fun startTraktDeviceFlow() {
        traktPollJob?.cancel()
        traktPollJob = viewModelScope.launch {
            val clientId = credentialManager.getTraktClientId()
            val clientSecret = credentialManager.getTraktClientSecret()
            if (clientId.isBlank() || clientSecret.isBlank()) {
                traktFlowState.value = TraktDeviceFlowState.Error(
                    "Enter your Trakt Client ID and Client Secret in the API Keys section below first."
                )
                return@launch
            }

            traktFlowState.value = TraktDeviceFlowState.RequestingCode
            try {
                val codeResponse = traktAuthApi.requestDeviceCode(
                    TraktDeviceCodeRequest(clientId = clientId)
                )
                if (!codeResponse.isSuccessful) {
                    traktFlowState.value = TraktDeviceFlowState.Error(
                        "Unable to start Trakt sign-in. Please try again."
                    )
                    return@launch
                }

                val codeBody = codeResponse.body() ?: run {
                    traktFlowState.value = TraktDeviceFlowState.Error(
                        "Unexpected response from Trakt."
                    )
                    return@launch
                }

                var pollIntervalSec = codeBody.interval.coerceAtLeast(1)
                val expiresAtMs = System.currentTimeMillis() + (codeBody.expiresIn * 1000L)

                while (System.currentTimeMillis() < expiresAtMs) {
                    val remaining = ((expiresAtMs - System.currentTimeMillis()) / 1000L)
                        .toInt()
                        .coerceAtLeast(0)
                    traktFlowState.value = TraktDeviceFlowState.WaitingForUser(
                        userCode = codeBody.userCode,
                        verificationUrl = codeBody.verificationUrl,
                        secondsRemaining = remaining
                    )

                    delay(pollIntervalSec * 1000L)

                    val tokenResponse = try {
                        traktAuthApi.pollDeviceToken(
                            TraktDeviceTokenRequest(
                                code = codeBody.deviceCode,
                                clientId = clientId,
                                clientSecret = clientSecret
                            )
                        )
                    } catch (_: Exception) {
                        continue
                    }

                    when (tokenResponse.code()) {
                        200 -> {
                            val tokenBody = tokenResponse.body()
                            if (tokenBody != null) {
                                credentialManager.saveTraktTokens(
                                    accessToken = tokenBody.accessToken,
                                    refreshToken = tokenBody.refreshToken,
                                    createdAt = tokenBody.createdAt,
                                    expiresIn = tokenBody.expiresIn
                                )
                                traktFlowState.value = TraktDeviceFlowState.Idle
                                return@launch
                            }
                        }
                        400 -> {
                            // Pending user authorization; keep polling at interval
                        }
                        404, 410 -> {
                            traktFlowState.value = TraktDeviceFlowState.Error(
                                "The activation code expired. Please try again."
                            )
                            return@launch
                        }
                        418 -> {
                            traktFlowState.value = TraktDeviceFlowState.Error(
                                "Trakt sign-in was cancelled."
                            )
                            return@launch
                        }
                        429 -> {
                            pollIntervalSec += 5
                        }
                        else -> {
                            traktFlowState.value = TraktDeviceFlowState.Error(
                                "Trakt sign-in failed (${tokenResponse.code()}). Please try again."
                            )
                            return@launch
                        }
                    }
                }

                traktFlowState.value = TraktDeviceFlowState.Error(
                    "The activation code expired. Please try again."
                )
            } catch (_: Exception) {
                traktFlowState.value = TraktDeviceFlowState.Error(
                    "Unable to reach Trakt. Please check your internet connection."
                )
            }
        }
    }

    fun cancelTraktDeviceFlow() {
        traktPollJob?.cancel()
        traktPollJob = null
        traktFlowState.value = TraktDeviceFlowState.Idle
    }

    fun disconnectTrakt() {
        if (isDisconnectingTrakt.value) return
        viewModelScope.launch {
            isDisconnectingTrakt.value = true
            try {
                val tokens = credentialManager.getTraktTokens()
                val clientId = credentialManager.getTraktClientId()
                val clientSecret = credentialManager.getTraktClientSecret()
                if (tokens != null &&
                    clientId.isNotBlank() &&
                    clientSecret.isNotBlank()
                ) {
                    traktAuthApi.revokeToken(
                        TraktRevokeRequest(
                            token = tokens.accessToken,
                            clientId = clientId,
                            clientSecret = clientSecret
                        )
                    )
                }
            } catch (_: Exception) {
                // Best-effort remote revocation; always clear local tokens
            } finally {
                credentialManager.clearTraktTokens()
                traktFlowState.value = TraktDeviceFlowState.Idle
                isDisconnectingTrakt.value = false
            }
        }
    }

    fun setAutoSelectEnglishAudio(enabled: Boolean) {
        viewModelScope.launch {
            credentialManager.setAutoSelectEnglishAudio(enabled)
        }
    }

    fun setSubtitlesOffByDefault(enabled: Boolean) {
        viewModelScope.launch {
            credentialManager.setSubtitlesOffByDefault(enabled)
        }
    }

    fun saveTmdbApiKey(apiKey: String) {
        viewModelScope.launch {
            credentialManager.saveTmdbApiKey(apiKey)
            apiKeysMessage.value = if (apiKey.isBlank()) "TMDB API key cleared." else "TMDB API key saved."
        }
    }

    fun clearTmdbApiKey() {
        viewModelScope.launch {
            credentialManager.clearTmdbApiKey()
            apiKeysMessage.value = "TMDB API key cleared."
        }
    }

    fun saveTraktApiKeys(clientId: String, clientSecret: String) {
        viewModelScope.launch {
            if (clientId.isBlank() || clientSecret.isBlank()) {
                apiKeysMessage.value = "Enter both Trakt Client ID and Client Secret."
                return@launch
            }
            credentialManager.saveTraktApiKeys(clientId, clientSecret)
            apiKeysMessage.value = "Trakt API keys saved."
        }
    }

    fun clearTraktApiKeys() {
        viewModelScope.launch {
            credentialManager.clearTraktApiKeys()
            apiKeysMessage.value = "Trakt API keys cleared."
        }
    }

    fun saveMdbListApiKey(apiKey: String) {
        viewModelScope.launch {
            credentialManager.saveMdbListApiKey(apiKey)
            apiKeysMessage.value = if (apiKey.isBlank()) "MDBList API key cleared." else "MDBList API key saved."
        }
    }

    fun clearMdbListApiKey() {
        viewModelScope.launch {
            credentialManager.clearMdbListApiKey()
            apiKeysMessage.value = "MDBList API key cleared."
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            updateStatusMessage.value = "Checking for updates…"
            when (val result = appUpdater.checkForUpdate()) {
                UpdateCheckResult.NotConfigured -> {
                    updateStatusMessage.value =
                        "You are running Matinee v${BuildConfig.VERSION_NAME}."
                }
                UpdateCheckResult.UpToDate -> {
                    updateStatusMessage.value =
                        "Matinee v${BuildConfig.VERSION_NAME} is up to date."
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    updateStatusMessage.value =
                        "Update available: ${result.manifest.displayVersion}."
                    appUpdater.showUpdateAvailable(result.manifest)
                }
                is UpdateCheckResult.Error -> {
                    updateStatusMessage.value = result.message
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        traktPollJob?.cancel()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(container) as T
        }
    }
}
