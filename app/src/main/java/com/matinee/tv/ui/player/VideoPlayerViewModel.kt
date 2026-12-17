package com.matinee.tv.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.easynews.EasynewsRepository
import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.local.PlaybackPreferences
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.repository.ScrobbleAction
import com.matinee.tv.data.repository.TmdbRepository
import com.matinee.tv.data.repository.TraktSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class PlayerTrackOption(
    val id: Int,
    val name: String
)

data class PlayerLaunchRequest(
    val target: EasynewsSearchTarget,
    val stream: EasynewsStream
)

data class VideoPlayerUiState(
    val target: EasynewsSearchTarget,
    val stream: EasynewsStream,
    val streamUrl: String? = null,
    val isPreparingStream: Boolean = true,
    val isBuffering: Boolean = true,
    val bufferingPercent: Float = 0f,
    val isPlaying: Boolean = false,
    val currentTimeMs: Long = 0L,
    val durationMs: Long = 0L,
    val seekIndicatorText: String? = null,
    val errorMessage: String? = null,
    val audioTracks: List<PlayerTrackOption> = emptyList(),
    val selectedAudioTrackId: Int = -1,
    val subtitleTracks: List<PlayerTrackOption> = emptyList(),
    val selectedSubtitleTrackId: Int = -1,
    val hasNextEpisode: Boolean = false,
    val isLoadingNextEpisode: Boolean = false,
    val preferences: PlaybackPreferences = PlaybackPreferences(),
    val pendingResumePositionMs: Long = 0L,
    val pendingResumePercent: Float? = null,
    val playbackGeneration: Int = 0
) {
    val displayTitle: String
        get() = target.displayTitle

    val displaySubtitle: String?
        get() = target.subtitle

    val streamSummary: String
        get() = listOfNotNull(
            stream.resolutionLabel,
            stream.formattedSize.takeIf { it.isNotBlank() },
            stream.codecBadge,
            stream.audioBadge
        ).joinToString(" • ")

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (currentTimeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

class VideoPlayerViewModel(
    initialRequest: PlayerLaunchRequest,
    private val easynewsRepository: EasynewsRepository,
    private val tmdbRepository: TmdbRepository,
    private val traktSyncRepository: TraktSyncRepository,
    private val credentialManager: CredentialManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VideoPlayerUiState(
            target = initialRequest.target,
            stream = initialRequest.stream
        )
    )
    val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

    // Dedicated non-cancellable IO scope so final Room saves and Trakt /scrobble/stop finish
    // cleanly even after the player composable leaves composition.
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var nextEpisodeTarget: EasynewsSearchTarget.Episode? = null
    private var nextEpisodeCheckJob: Job? = null
    private var loadStreamJob: Job? = null
    private var seekDebounceJob: Job? = null
    private var seekIndicatorJob: Job? = null

    private var lastPersistedAtMs: Long = 0L
    private var lastScrobbleAction: ScrobbleAction? = null
    private var lastScrobbleAtMs: Long = 0L
    private var hasSentFinalStop: Boolean = false
    private var hasAppliedInitialAudio: Boolean = false
    private var hasAppliedInitialSubtitles: Boolean = false
    private var hasAppliedResumeSeek: Boolean = false

    init {
        preparePlayback(initialRequest.target, initialRequest.stream)
    }

    fun retryCurrentStream() {
        val current = _uiState.value
        preparePlayback(current.target, current.stream)
    }

    private fun preparePlayback(target: EasynewsSearchTarget, stream: EasynewsStream) {
        loadStreamJob?.cancel()
        nextEpisodeCheckJob?.cancel()
        seekDebounceJob?.cancel()

        nextEpisodeTarget = null
        hasSentFinalStop = false
        hasAppliedInitialAudio = false
        hasAppliedInitialSubtitles = false
        hasAppliedResumeSeek = false
        lastScrobbleAction = null
        lastScrobbleAtMs = 0L
        lastPersistedAtMs = 0L

        _uiState.update { prev ->
            VideoPlayerUiState(
                target = target,
                stream = stream,
                streamUrl = null,
                isPreparingStream = true,
                isBuffering = true,
                bufferingPercent = 0f,
                isPlaying = false,
                currentTimeMs = 0L,
                durationMs = 0L,
                errorMessage = null,
                hasNextEpisode = false,
                playbackGeneration = prev.playbackGeneration + 1
            )
        }

        loadStreamJob = viewModelScope.launch {
            val prefs = runCatching {
                credentialManager.playbackPreferencesFlow.first()
            }.getOrDefault(PlaybackPreferences())

            val savedProgress = runCatching {
                traktSyncRepository.getSavedPlaybackProgress(target)
            }.getOrNull()

            val resumePercent = savedProgress?.progressPercent?.takeIf { it in 2f..85f }
            val resumePosMs = if (resumePercent != null && savedProgress.positionMs > 0L) {
                savedProgress.positionMs
            } else {
                0L
            }

            val resolvedUrl = easynewsRepository.resolvePlayableStreamUrl(stream.streamUrl)
            if (resolvedUrl.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        isPreparingStream = false,
                        isBuffering = false,
                        errorMessage = "Unable to authenticate this Easynews stream. Please check your login in Settings."
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    streamUrl = resolvedUrl,
                    isPreparingStream = false,
                    isBuffering = true,
                    preferences = prefs,
                    pendingResumePositionMs = resumePosMs,
                    pendingResumePercent = resumePercent
                )
            }
        }

        if (target is EasynewsSearchTarget.Episode) {
            nextEpisodeCheckJob = viewModelScope.launch {
                val next = findNextEpisode(target)
                nextEpisodeTarget = next
                _uiState.update { it.copy(hasNextEpisode = next != null) }
            }
        }
    }

    fun onBuffering(percent: Float) {
        _uiState.update { state ->
            state.copy(
                isBuffering = percent < 99.5f && !state.isPlaying,
                bufferingPercent = percent
            )
        }
    }

    fun onMediaOpening() {
        _uiState.update {
            it.copy(isBuffering = true, errorMessage = null)
        }
    }

    fun onPlaybackPlaying(
        durationMs: Long,
        currentTimeMs: Long,
        audioTracks: List<PlayerTrackOption>,
        currentAudioId: Int,
        subtitleTracks: List<PlayerTrackOption>,
        currentSubtitleId: Int
    ) {
        val prev = _uiState.value
        val effectiveDuration = if (durationMs > 0L) durationMs else prev.durationMs
        val effectiveTime = if (currentTimeMs >= 0L) currentTimeMs else prev.currentTimeMs

        _uiState.update {
            it.copy(
                isBuffering = false,
                isPlaying = true,
                durationMs = effectiveDuration,
                currentTimeMs = effectiveTime,
                audioTracks = audioTracks,
                selectedAudioTrackId = currentAudioId,
                subtitleTracks = subtitleTracks,
                selectedSubtitleTrackId = currentSubtitleId,
                errorMessage = null
            )
        }

        sendScrobble(ScrobbleAction.START, computeProgress(effectiveTime, effectiveDuration))
    }

    fun onPlaybackPaused(currentTimeMs: Long, durationMs: Long) {
        val prev = _uiState.value
        val time = if (currentTimeMs >= 0L) currentTimeMs else prev.currentTimeMs
        val dur = if (durationMs > 0L) durationMs else prev.durationMs
        _uiState.update {
            it.copy(
                isBuffering = false,
                isPlaying = false,
                currentTimeMs = time,
                durationMs = dur
            )
        }
        persistProgressNow(time, dur)
        sendScrobble(ScrobbleAction.PAUSE, computeProgress(time, dur))
    }

    fun onTimeChanged(newTimeMs: Long) {
        if (newTimeMs < 0L) return
        val state = _uiState.value
        _uiState.update { it.copy(currentTimeMs = newTimeMs, isBuffering = false) }

        val now = System.currentTimeMillis()
        if (state.durationMs > 0L && now - lastPersistedAtMs >= PERIODIC_SAVE_INTERVAL_MS) {
            lastPersistedAtMs = now
            persistProgressNow(newTimeMs, state.durationMs)
        }
    }

    fun onLengthChanged(newLengthMs: Long) {
        if (newLengthMs <= 0L) return
        _uiState.update { it.copy(durationMs = newLengthMs) }
    }

    fun onTracksUpdated(
        audioTracks: List<PlayerTrackOption>,
        currentAudioId: Int,
        subtitleTracks: List<PlayerTrackOption>,
        currentSubtitleId: Int
    ) {
        _uiState.update {
            it.copy(
                audioTracks = audioTracks,
                selectedAudioTrackId = currentAudioId,
                subtitleTracks = subtitleTracks,
                selectedSubtitleTrackId = currentSubtitleId
            )
        }
    }

    fun shouldApplyInitialAudio(): Boolean = !hasAppliedInitialAudio

    fun markInitialAudioApplied() {
        hasAppliedInitialAudio = true
    }

    fun shouldApplyInitialSubtitles(): Boolean = !hasAppliedInitialSubtitles

    fun markInitialSubtitlesApplied() {
        hasAppliedInitialSubtitles = true
    }

    fun consumePendingResumeTargetMs(mediaDurationMs: Long): Long? {
        if (hasAppliedResumeSeek) return null
        val state = _uiState.value
        val directMs = state.pendingResumePositionMs
        if (directMs > 0L) {
            hasAppliedResumeSeek = true
            _uiState.update { it.copy(pendingResumePositionMs = 0L, pendingResumePercent = null) }
            return directMs
        }
        val percent = state.pendingResumePercent
        if (percent != null && mediaDurationMs > 0L) {
            hasAppliedResumeSeek = true
            _uiState.update { it.copy(pendingResumePositionMs = 0L, pendingResumePercent = null) }
            return (mediaDurationMs * (percent / 100f)).toLong().coerceAtLeast(0L)
        }
        return null
    }

    fun onAudioTrackSelected(trackId: Int) {
        hasAppliedInitialAudio = true
        _uiState.update { it.copy(selectedAudioTrackId = trackId) }
    }

    fun onSubtitleTrackSelected(trackId: Int) {
        hasAppliedInitialSubtitles = true
        _uiState.update { it.copy(selectedSubtitleTrackId = trackId) }
    }

    fun showSeekFeedback(deltaMs: Long, newTimeMs: Long) {
        val seconds = (deltaMs / 1000L).toInt()
        val label = if (seconds >= 0) "+${seconds}s" else "${seconds}s"
        _uiState.update {
            it.copy(
                currentTimeMs = newTimeMs,
                seekIndicatorText = label
            )
        }

        seekIndicatorJob?.cancel()
        seekIndicatorJob = viewModelScope.launch {
            delay(950L)
            _uiState.update { it.copy(seekIndicatorText = null) }
        }

        // Debounce seek scrobble updates so rapid Left/Right taps do not spam Trakt.
        seekDebounceJob?.cancel()
        seekDebounceJob = viewModelScope.launch {
            delay(SEEK_SCROBBLE_DEBOUNCE_MS)
            val snapshot = _uiState.value
            if (snapshot.durationMs > 0L) {
                persistProgressNow(snapshot.currentTimeMs, snapshot.durationMs)
                if (snapshot.isPlaying) {
                    sendScrobble(
                        ScrobbleAction.START,
                        computeProgress(snapshot.currentTimeMs, snapshot.durationMs),
                        bypassDuplicateWindow = true
                    )
                }
            }
        }
    }

    fun onPlayerError() {
        _uiState.update {
            it.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = "Playback failed for this stream. Try again or choose a different source."
            )
        }
    }

    /**
     * Persists final playback position and sends Trakt STOP scrobble once per playback session.
     * Returns true if EndReached auto-advanced to the next episode.
     */
    fun onEndReached(): Boolean {
        val state = _uiState.value
        val finalDuration = state.durationMs.takeIf { it > 0L }
            ?: state.currentTimeMs.takeIf { it > 0L }
            ?: 0L
        if (finalDuration > 0L) {
            finalizeStop(positionMs = finalDuration, durationMs = finalDuration)
        }
        val next = nextEpisodeTarget
        return if (next != null) {
            playNextEpisode()
            true
        } else {
            false
        }
    }

    fun finalizeStop(
        positionMs: Long = _uiState.value.currentTimeMs,
        durationMs: Long = _uiState.value.durationMs
    ) {
        if (hasSentFinalStop) return
        hasSentFinalStop = true
        seekDebounceJob?.cancel()

        val state = _uiState.value
        val effectiveDuration = if (durationMs > 0L) durationMs else state.durationMs
        val effectivePos = if (positionMs >= 0L) positionMs else state.currentTimeMs
        val progress = computeProgress(effectivePos, effectiveDuration)

        if (effectiveDuration > 0L) {
            persistenceScope.launch {
                traktSyncRepository.savePlaybackProgress(state.target, effectivePos, effectiveDuration)
                traktSyncRepository.scrobble(state.target, ScrobbleAction.STOP, progress)
            }
        }
    }

    fun playNextEpisode() {
        val next = nextEpisodeTarget ?: return
        if (_uiState.value.isLoadingNextEpisode) return

        finalizeStop()
        _uiState.update {
            it.copy(
                isLoadingNextEpisode = true,
                isBuffering = true,
                isPlaying = false,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            easynewsRepository.searchStreams(next)
                .onSuccess { streams ->
                    val best = easynewsRepository.pickBestStream(streams)
                    if (best == null) {
                        _uiState.update {
                            it.copy(
                                isLoadingNextEpisode = false,
                                isBuffering = false,
                                errorMessage = "No compatible streams found for ${next.displayTitle}."
                            )
                        }
                    } else {
                        preparePlayback(next, best)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingNextEpisode = false,
                            isBuffering = false,
                            errorMessage = err.message ?: "Unable to load ${next.displayTitle}."
                        )
                    }
                }
        }
    }

    private fun persistProgressNow(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val target = _uiState.value.target
        persistenceScope.launch {
            traktSyncRepository.savePlaybackProgress(target, positionMs, durationMs)
        }
    }

    private fun sendScrobble(
        action: ScrobbleAction,
        progressPercent: Float,
        bypassDuplicateWindow: Boolean = false
    ) {
        if (hasSentFinalStop && action != ScrobbleAction.STOP) return
        val now = System.currentTimeMillis()
        if (!bypassDuplicateWindow &&
            lastScrobbleAction == action &&
            now - lastScrobbleAtMs < DUPLICATE_SCROBBLE_COOLDOWN_MS
        ) {
            return
        }
        lastScrobbleAction = action
        lastScrobbleAtMs = now

        val target = _uiState.value.target
        persistenceScope.launch {
            traktSyncRepository.scrobble(target, action, progressPercent)
        }
    }

    private suspend fun findNextEpisode(
        current: EasynewsSearchTarget.Episode
    ): EasynewsSearchTarget.Episode? {
        val currentSeasonEpisodes = tmdbRepository.getSeasonEpisodes(current.showId, current.seasonNumber)
            .getOrNull()
            .orEmpty()
            .sortedBy { it.episodeNumber }

        val nextInSeason = currentSeasonEpisodes.firstOrNull { it.episodeNumber > current.episodeNumber }
        if (nextInSeason != null) {
            return EasynewsSearchTarget.Episode(
                showId = current.showId,
                showTitle = current.showTitle,
                seasonNumber = nextInSeason.seasonNumber,
                episodeNumber = nextInSeason.episodeNumber,
                episodeName = nextInSeason.name,
                runtimeMinutes = nextInSeason.runtimeMinutes,
                posterPath = current.posterPath,
                backdropPath = current.backdropPath,
                showReleaseYear = current.showReleaseYear
            )
        }

        val showDetail = tmdbRepository.getTvShowDetail(current.showId).getOrNull() ?: return null
        val nextSeason = showDetail.seasons
            .filter { it.seasonNumber > current.seasonNumber }
            .minByOrNull { it.seasonNumber }
            ?: return null

        val nextSeasonFirstEp = tmdbRepository.getSeasonEpisodes(current.showId, nextSeason.seasonNumber)
            .getOrNull()
            .orEmpty()
            .minByOrNull { it.episodeNumber }
            ?: return null

        return EasynewsSearchTarget.Episode(
            showId = current.showId,
            showTitle = current.showTitle,
            seasonNumber = nextSeasonFirstEp.seasonNumber,
            episodeNumber = nextSeasonFirstEp.episodeNumber,
            episodeName = nextSeasonFirstEp.name,
            runtimeMinutes = nextSeasonFirstEp.runtimeMinutes,
            posterPath = current.posterPath,
            backdropPath = current.backdropPath,
            showReleaseYear = current.showReleaseYear
        )
    }

    private fun computeProgress(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L || positionMs <= 0L) return 0f
        return ((positionMs.toFloat() / durationMs.toFloat()) * 100f).coerceIn(0f, 100f)
    }

    companion object {
        private const val PERIODIC_SAVE_INTERVAL_MS = 10_000L
        private const val DUPLICATE_SCROBBLE_COOLDOWN_MS = 3_000L
        private const val SEEK_SCROBBLE_DEBOUNCE_MS = 1_500L

        private val ENGLISH_TRACK_REGEX = Regex("(^|[^a-z])(english|eng|en)([^a-z]|$)")

        fun findPreferredEnglishAudioTrackId(tracks: List<PlayerTrackOption>): Int? {
            return tracks.firstOrNull { track ->
                track.id != -1 && ENGLISH_TRACK_REGEX.containsMatchIn(track.name.lowercase(Locale.US))
            }?.id
        }

        fun formatDurationMs(ms: Long): String {
            if (ms <= 0L) return "0:00"
            val totalSeconds = ms / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }
    }

    class Factory(
        private val request: PlayerLaunchRequest,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VideoPlayerViewModel(
                initialRequest = request,
                easynewsRepository = container.easynewsRepository,
                tmdbRepository = container.tmdbRepository,
                traktSyncRepository = container.traktSyncRepository,
                credentialManager = container.credentialManager
            ) as T
        }
    }
}
