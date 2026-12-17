package com.matinee.tv.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.matinee.tv.R
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.RatingPill
import com.matinee.tv.ui.theme.MatineeColors
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.concurrent.atomic.AtomicBoolean

private enum class PlayerModal {
    SUBTITLES,
    AUDIO
}

@Composable
fun VideoPlayerScreen(
    viewModel: VideoPlayerViewModel,
    onExit: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnExit by rememberUpdatedState(onExit)

    val released = remember { AtomicBoolean(false) }
    val libVLC = remember {
        LibVLC(
            context.applicationContext,
            arrayListOf(
                "--network-caching=2500",
                "--file-caching=1500",
                "--aout=android_audiotrack",
                "--http-reconnect",
                "--no-video-title-show",
                "--no-stats"
            )
        )
    }
    val mediaPlayer = remember(libVLC) { MediaPlayer(libVLC) }
    var attachedLayout by remember { mutableStateOf<VLCVideoLayout?>(null) }

    var hudVisible by remember { mutableStateOf(true) }
    var activeModal by remember { mutableStateOf<PlayerModal?>(null) }
    var hudTriggerNonce by remember { mutableIntStateOf(0) }
    var hasUserPickedAudio by remember(uiState.playbackGeneration) { mutableStateOf(false) }
    var hasUserPickedSubtitle by remember(uiState.playbackGeneration) { mutableStateOf(false) }
    var focusControlBarOnShow by remember { mutableStateOf(false) }

    val rootFocusRequester = remember { FocusRequester() }
    val seekBarFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }

    fun safeCurrentTimeMs(): Long = runCatching {
        if (released.get()) uiState.currentTimeMs else mediaPlayer.time.takeIf { it >= 0L } ?: uiState.currentTimeMs
    }.getOrDefault(uiState.currentTimeMs)

    fun safeDurationMs(): Long = runCatching {
        if (released.get()) uiState.durationMs else mediaPlayer.length.takeIf { it > 0L } ?: uiState.durationMs
    }.getOrDefault(uiState.durationMs)

    fun releasePlayerSafely() {
        if (released.compareAndSet(false, true)) {
            updateKeepScreenOn(activity, false)
            attachedLayout?.keepScreenOn = false
            runCatching {
                mediaPlayer.setEventListener(null)
                mediaPlayer.stop()
                mediaPlayer.detachViews()
                mediaPlayer.release()
                libVLC.release()
            }
        }
    }

    fun exitPlayer() {
        viewModel.finalizeStop(safeCurrentTimeMs(), safeDurationMs())
        releasePlayerSafely()
        currentOnExit()
    }

    fun wakeHud(focusControls: Boolean = false) {
        focusControlBarOnShow = focusControls
        hudVisible = true
        hudTriggerNonce++
    }

    fun togglePlayPause() {
        if (released.get() || uiState.isPreparingStream || uiState.errorMessage != null) return
        if (mediaPlayer.isPlaying) {
            mediaPlayer.pause()
        } else {
            mediaPlayer.play()
        }
        wakeHud(focusControls = false)
    }

    fun seekByDelta(deltaMs: Long) {
        if (released.get() || uiState.isPreparingStream || uiState.errorMessage != null) return
        val duration = safeDurationMs()
        if (duration <= 0L) return
        val current = safeCurrentTimeMs()
        val target = (current + deltaMs).coerceIn(0L, duration)
        mediaPlayer.setTime(target, false)
        viewModel.showSeekFeedback(deltaMs, target)
        wakeHud(focusControls = false)
    }

    fun readAudioTrackOptions(): List<PlayerTrackOption> {
        return runCatching {
            mediaPlayer.audioTracks
                ?.filter { it.id != -1 }
                ?.mapIndexed { index, track ->
                    PlayerTrackOption(
                        id = track.id,
                        name = track.name?.takeIf { it.isNotBlank() } ?: "Audio Track ${index + 1}"
                    )
                }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun readSubtitleTrackOptions(): List<PlayerTrackOption> {
        return runCatching {
            mediaPlayer.spuTracks
                ?.filter { it.id != -1 }
                ?.mapIndexed { index, track ->
                    PlayerTrackOption(
                        id = track.id,
                        name = track.name?.takeIf { it.isNotBlank() } ?: "Subtitle ${index + 1}"
                    )
                }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun applyDefaultTrackPreferencesIfNeeded() {
        if (released.get()) return
        val prefs = uiState.preferences
        val audioOptions = readAudioTrackOptions()
        val subtitleOptions = readSubtitleTrackOptions()

        if (prefs.autoSelectEnglishAudio && !hasUserPickedAudio && viewModel.shouldApplyInitialAudio() && audioOptions.isNotEmpty()) {
            viewModel.markInitialAudioApplied()
            val englishId = VideoPlayerViewModel.findPreferredEnglishAudioTrackId(audioOptions)
            if (englishId != null && mediaPlayer.audioTrack != englishId) {
                mediaPlayer.setAudioTrack(englishId)
            }
        }

        if (prefs.subtitlesOffByDefault && !hasUserPickedSubtitle) {
            if (viewModel.shouldApplyInitialSubtitles() || mediaPlayer.spuTrack != -1) {
                viewModel.markInitialSubtitlesApplied()
                if (mediaPlayer.spuTrack != -1) {
                    mediaPlayer.setSpuTrack(-1)
                }
            }
        }

        viewModel.onTracksUpdated(
            audioTracks = audioOptions,
            currentAudioId = runCatching { mediaPlayer.audioTrack }.getOrDefault(-1),
            subtitleTracks = subtitleOptions,
            currentSubtitleId = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
        )
    }

    // Register LibVLC MediaPlayer event listener
    DisposableEffect(mediaPlayer) {
        val listener = MediaPlayer.EventListener { event ->
            if (released.get()) return@EventListener
            when (event.type) {
                MediaPlayer.Event.Opening -> {
                    viewModel.onMediaOpening()
                }

                MediaPlayer.Event.Buffering -> {
                    viewModel.onBuffering(event.buffering)
                }

                MediaPlayer.Event.LengthChanged -> {
                    val length = event.lengthChanged
                    viewModel.onLengthChanged(length)
                    viewModel.consumePendingResumeTargetMs(length)?.let { resumeMs ->
                        mediaPlayer.setTime(resumeMs, false)
                        viewModel.onTimeChanged(resumeMs)
                    }
                }

                MediaPlayer.Event.Playing -> {
                    updateKeepScreenOn(activity, true)
                    attachedLayout?.keepScreenOn = true
                    applyDefaultTrackPreferencesIfNeeded()

                    val length = runCatching { mediaPlayer.length }.getOrDefault(0L)
                    viewModel.consumePendingResumeTargetMs(length)?.let { resumeMs ->
                        mediaPlayer.setTime(resumeMs, false)
                        viewModel.onTimeChanged(resumeMs)
                    }

                    val currentTime = runCatching { mediaPlayer.time }.getOrDefault(0L)
                    val audioOpts = readAudioTrackOptions()
                    val subOpts = readSubtitleTrackOptions()
                    viewModel.onPlaybackPlaying(
                        durationMs = length,
                        currentTimeMs = currentTime,
                        audioTracks = audioOpts,
                        currentAudioId = runCatching { mediaPlayer.audioTrack }.getOrDefault(-1),
                        subtitleTracks = subOpts,
                        currentSubtitleId = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
                    )
                }

                MediaPlayer.Event.Paused -> {
                    updateKeepScreenOn(activity, false)
                    attachedLayout?.keepScreenOn = false
                    viewModel.onPlaybackPaused(
                        currentTimeMs = runCatching { mediaPlayer.time }.getOrDefault(-1L),
                        durationMs = runCatching { mediaPlayer.length }.getOrDefault(0L)
                    )
                }

                MediaPlayer.Event.TimeChanged -> {
                    viewModel.onTimeChanged(event.timeChanged)
                }

                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESDeleted,
                MediaPlayer.Event.ESSelected -> {
                    applyDefaultTrackPreferencesIfNeeded()
                }

                MediaPlayer.Event.EndReached -> {
                    updateKeepScreenOn(activity, false)
                    attachedLayout?.keepScreenOn = false
                    val advancingToNext = viewModel.onEndReached()
                    if (!advancingToNext) {
                        releasePlayerSafely()
                        currentOnExit()
                    }
                }

                MediaPlayer.Event.EncounteredError -> {
                    updateKeepScreenOn(activity, false)
                    attachedLayout?.keepScreenOn = false
                    viewModel.onPlayerError()
                }
            }
        }
        mediaPlayer.setEventListener(listener)
        onDispose {
            mediaPlayer.setEventListener(null)
        }
    }

    // Strict lifecycle cleanup (Fire TV Home / Sleep / App Background)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!released.get() && mediaPlayer.isPlaying) {
                        mediaPlayer.pause()
                    }
                    updateKeepScreenOn(activity, false)
                }

                Lifecycle.Event.ON_STOP -> {
                    exitPlayer()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.finalizeStop(safeCurrentTimeMs(), safeDurationMs())
            releasePlayerSafely()
        }
    }

    // Stop playback cleanly if switching to next episode
    LaunchedEffect(uiState.isLoadingNextEpisode) {
        if (uiState.isLoadingNextEpisode && !released.get()) {
            runCatching { mediaPlayer.stop() }
        }
    }

    // Start LibVLC playback when stream URL is resolved
    LaunchedEffect(uiState.playbackGeneration, uiState.streamUrl, attachedLayout) {
        val streamUrl = uiState.streamUrl ?: return@LaunchedEffect
        val layout = attachedLayout ?: return@LaunchedEffect
        if (released.get()) return@LaunchedEffect

        runCatching {
            mediaPlayer.stop()
            val media = Media(libVLC, Uri.parse(streamUrl))
            media.setHWDecoderEnabled(true, false)
            mediaPlayer.media = media
            media.release()
            mediaPlayer.play()
        }.onFailure {
            viewModel.onPlayerError()
        }
        layout.keepScreenOn = true
    }

    // Auto-hide HUD after 4 seconds of inactivity while playing
    LaunchedEffect(hudVisible, uiState.isPlaying, activeModal, uiState.errorMessage, hudTriggerNonce) {
        if (hudVisible && uiState.isPlaying && activeModal == null && uiState.errorMessage == null) {
            delay(4_000L)
            hudVisible = false
        }
    }

    // Manage focus cleanly between hidden root, timeline seek bar, and control bar
    LaunchedEffect(hudVisible, activeModal, uiState.errorMessage, focusControlBarOnShow) {
        if (activeModal != null || uiState.errorMessage != null) return@LaunchedEffect
        if (hudVisible) {
            runCatching {
                if (focusControlBarOnShow) {
                    playPauseFocusRequester.requestFocus()
                } else {
                    seekBarFocusRequester.requestFocus()
                }
            }
        } else {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    BackHandler {
        if (activeModal != null) {
            activeModal = null
            wakeHud(focusControls = true)
        } else {
            exitPlayer()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (activeModal != null || uiState.errorMessage != null) return@onPreviewKeyEvent false

                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        togglePlayPause()
                        true
                    }

                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (!released.get() && !mediaPlayer.isPlaying) {
                            mediaPlayer.play()
                        }
                        wakeHud(focusControls = false)
                        true
                    }

                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (!released.get() && mediaPlayer.isPlaying) {
                            mediaPlayer.pause()
                        }
                        wakeHud(focusControls = false)
                        true
                    }

                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekByDelta(-SEEK_STEP_MS)
                        true
                    }

                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekByDelta(SEEK_STEP_MS)
                        true
                    }

                    KeyEvent.KEYCODE_MEDIA_STOP -> {
                        exitPlayer()
                        true
                    }

                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER -> {
                        if (!hudVisible) {
                            togglePlayPause()
                            true
                        } else {
                            hudTriggerNonce++
                            false
                        }
                    }

                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!hudVisible) {
                            seekByDelta(-SEEK_STEP_MS)
                            true
                        } else {
                            hudTriggerNonce++
                            false
                        }
                    }

                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!hudVisible) {
                            seekByDelta(SEEK_STEP_MS)
                            true
                        } else {
                            hudTriggerNonce++
                            false
                        }
                    }

                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_MENU -> {
                        if (!hudVisible) {
                            wakeHud(focusControls = true)
                            true
                        } else {
                            hudTriggerNonce++
                            false
                        }
                    }

                    else -> false
                }
            }
    ) {
        // LibVLC video + native subtitle surface
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).apply {
                    keepScreenOn = true
                    mediaPlayer.attachViews(this, null, true, false)
                    attachedLayout = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Buffering / Preparing status pill
        if (uiState.isPreparingStream || uiState.isLoadingNextEpisode || uiState.isBuffering) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MatineeColors.ObsidianBackground.copy(alpha = 0.88f))
                    .border(1.dp, MatineeColors.HairlineBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.matinee_projector),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        contentScale = ContentScale.Fit
                    )
                    CircularProgressIndicator(
                        color = MatineeColors.AntiqueGold,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                    val loadingLabel = when {
                        uiState.isLoadingNextEpisode -> "Loading next episode..."
                        uiState.isPreparingStream -> "Connecting to Easynews stream..."
                        uiState.bufferingPercent > 1f -> "Buffering (${uiState.bufferingPercent.toInt()}%)..."
                        else -> "Buffering..."
                    }
                    Text(
                        text = loadingLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MatineeColors.TextPrimary
                    )
                }
            }
        }

        // Visual seek indicator (-10s / +10s)
        uiState.seekIndicatorText?.let { indicator ->
            val isForward = indicator.startsWith("+")
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 110.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MatineeColors.ObsidianBackground.copy(alpha = 0.88f))
                    .border(1.5.dp, MatineeColors.AntiqueGold, RoundedCornerShape(50))
                    .padding(horizontal = 22.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = MatineeColors.AntiqueGoldBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = indicator,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MatineeColors.AntiqueGoldBright
                        )
                    )
                }
            }
        }

        // HUD Overlay (Top info bar + Bottom timeline & controls)
        AnimatedVisibility(
            visible = hudVisible && uiState.errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient scrim & title metadata
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.92f),
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.55f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 48.dp, vertical = 32.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.displayTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MatineeColors.TextPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subParts = listOfNotNull(
                                uiState.displaySubtitle?.takeIf { it.isNotBlank() },
                                uiState.streamSummary.takeIf { it.isNotBlank() }
                            )
                            if (subParts.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = subParts.joinToString(" • "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MatineeColors.AntiqueGoldBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(24.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.matinee_projector),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                contentScale = ContentScale.Fit
                            )
                            RatingPill(
                                text = if (uiState.isPlaying) "Playing" else "Paused",
                                containerColor = MatineeColors.SlateCard.copy(alpha = 0.85f),
                                borderColor = if (uiState.isPlaying) {
                                    MatineeColors.AntiqueGoldMuted
                                } else {
                                    MatineeColors.AntiqueGold
                                },
                                textColor = MatineeColors.AntiqueGoldBright
                            )
                        }
                    }
                }

                // Bottom gradient scrim + Timeline + On-Screen Control Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.78f),
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.95f)
                                )
                            )
                        )
                        .padding(horizontal = 48.dp, vertical = 30.dp)
                ) {
                    PlayerTimelineBar(
                        currentTimeMs = uiState.currentTimeMs,
                        durationMs = uiState.durationMs,
                        progressFraction = uiState.progressFraction,
                        focusRequester = seekBarFocusRequester,
                        onTogglePlayPause = ::togglePlayPause,
                        onSeekBackward = { seekByDelta(-SEEK_STEP_MS) },
                        onSeekForward = { seekByDelta(SEEK_STEP_MS) },
                        onMoveDownToControls = {
                            focusControlBarOnShow = true
                            hudTriggerNonce++
                            runCatching { playPauseFocusRequester.requestFocus() }
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerControlButton(
                            label = if (uiState.isPlaying) "Pause" else "Play",
                            icon = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            isPrimary = true,
                            modifier = Modifier.focusRequester(playPauseFocusRequester),
                            onClick = ::togglePlayPause
                        )

                        PlayerControlButton(
                            label = "Stop",
                            icon = Icons.Rounded.Stop,
                            onClick = ::exitPlayer
                        )

                        val activeSubName = if (uiState.selectedSubtitleTrackId == -1) {
                            "Subtitles: Off"
                        } else {
                            "Subtitles"
                        }
                        PlayerControlButton(
                            label = activeSubName,
                            icon = Icons.Rounded.Subtitles,
                            onClick = {
                                val updatedSubs = readSubtitleTrackOptions()
                                val updatedAudio = readAudioTrackOptions()
                                viewModel.onTracksUpdated(
                                    audioTracks = updatedAudio,
                                    currentAudioId = runCatching { mediaPlayer.audioTrack }.getOrDefault(-1),
                                    subtitleTracks = updatedSubs,
                                    currentSubtitleId = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
                                )
                                activeModal = PlayerModal.SUBTITLES
                            }
                        )

                        PlayerControlButton(
                            label = "Audio",
                            icon = Icons.Rounded.Audiotrack,
                            onClick = {
                                val updatedSubs = readSubtitleTrackOptions()
                                val updatedAudio = readAudioTrackOptions()
                                viewModel.onTracksUpdated(
                                    audioTracks = updatedAudio,
                                    currentAudioId = runCatching { mediaPlayer.audioTrack }.getOrDefault(-1),
                                    subtitleTracks = updatedSubs,
                                    currentSubtitleId = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
                                )
                                activeModal = PlayerModal.AUDIO
                            }
                        )

                        if (uiState.hasNextEpisode) {
                            Spacer(modifier = Modifier.weight(1f))
                            PlayerControlButton(
                                label = "Next Episode",
                                icon = Icons.Rounded.SkipNext,
                                isAccentOutline = true,
                                onClick = {
                                    wakeHud(focusControls = false)
                                    viewModel.playNextEpisode()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Subtitles / Audio Track D-pad Modals
        when (activeModal) {
            PlayerModal.SUBTITLES -> {
                val options = listOf(PlayerTrackOption(id = -1, name = "Off")) + uiState.subtitleTracks
                TrackSelectionDialog(
                    title = "Subtitles",
                    subtitle = if (uiState.subtitleTracks.isEmpty()) {
                        "No embedded subtitle tracks found in this stream"
                    } else {
                        "Select an embedded subtitle track"
                    },
                    options = options,
                    selectedId = uiState.selectedSubtitleTrackId,
                    onSelect = { track ->
                        hasUserPickedSubtitle = true
                        if (!released.get()) {
                            mediaPlayer.setSpuTrack(track.id)
                        }
                        viewModel.onSubtitleTrackSelected(track.id)
                        activeModal = null
                        wakeHud(focusControls = true)
                    },
                    onDismiss = {
                        activeModal = null
                        wakeHud(focusControls = true)
                    }
                )
            }

            PlayerModal.AUDIO -> {
                TrackSelectionDialog(
                    title = "Audio Track",
                    subtitle = if (uiState.audioTracks.isEmpty()) {
                        "No selectable audio tracks reported for this stream"
                    } else {
                        "Select an audio language or channel mix"
                    },
                    options = uiState.audioTracks,
                    selectedId = uiState.selectedAudioTrackId,
                    onSelect = { track ->
                        hasUserPickedAudio = true
                        if (!released.get()) {
                            mediaPlayer.setAudioTrack(track.id)
                        }
                        viewModel.onAudioTrackSelected(track.id)
                        activeModal = null
                        wakeHud(focusControls = true)
                    },
                    onDismiss = {
                        activeModal = null
                        wakeHud(focusControls = true)
                    }
                )
            }

            null -> Unit
        }

        // Playback Error Dialog
        uiState.errorMessage?.let { errorMsg ->
            Dialog(onDismissRequest = ::exitPlayer) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MatineeColors.SlateCard)
                        .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(28.dp)
                ) {
                    Column {
                        Text(
                            text = "Playback Unavailable",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MatineeColors.AntiqueGoldBright
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MatineeColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                        ) {
                            MatineeButton(
                                text = "Try Again",
                                onClick = {
                                    wakeHud(focusControls = false)
                                    viewModel.retryCurrentStream()
                                },
                                isPrimary = true
                            )
                            MatineeButton(
                                text = "Back",
                                onClick = ::exitPlayer,
                                isPrimary = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerTimelineBar(
    currentTimeMs: Long,
    durationMs: Long,
    progressFraction: Float,
    focusRequester: FocusRequester,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onMoveDownToControls: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isFocused) {
                    MatineeColors.SlateElevated.copy(alpha = 0.65f)
                } else {
                    Color.Transparent
                }
            )
            .border(
                width = if (isFocused) 1.5.dp else 0.dp,
                color = if (isFocused) MatineeColors.AntiqueGold else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onSeekBackward()
                        true
                    }

                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onSeekForward()
                        true
                    }

                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER -> {
                        onTogglePlayPause()
                        true
                    }

                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        onMoveDownToControls()
                        true
                    }

                    else -> false
                }
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = VideoPlayerViewModel.formatDurationMs(currentTimeMs),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MatineeColors.TextPrimary
                )
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MatineeColors.HairlineBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isFocused) MatineeColors.AntiqueGoldBright else MatineeColors.AntiqueGold
                        )
                )
            }

            Text(
                text = VideoPlayerViewModel.formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MatineeColors.TextSecondary
                )
            )
        }

        if (isFocused) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Left / Right: Seek 10s  •  Center: Play / Pause  •  Down: Controls",
                style = MaterialTheme.typography.labelMedium,
                color = MatineeColors.TextSecondary
            )
        }
    }
}

@Composable
private fun PlayerControlButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isAccentOutline: Boolean = false,
    onClick: () -> Unit
) {
    val containerColor = if (isPrimary) {
        MatineeColors.AntiqueGold
    } else {
        MatineeColors.SlateCard.copy(alpha = 0.9f)
    }
    val contentColor = if (isPrimary) {
        MatineeColors.ObsidianBackground
    } else {
        MatineeColors.TextPrimary
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            focusedContainerColor = if (isPrimary) MatineeColors.AntiqueGoldBright else MatineeColors.SlateElevated
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(
                    1.dp,
                    when {
                        isPrimary -> MatineeColors.AntiqueGoldBright
                        isAccentOutline -> MatineeColors.AntiqueGoldMuted
                        else -> MatineeColors.HairlineBorder
                    }
                ),
                shape = RoundedCornerShape(8.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, MatineeColors.AntiqueGoldBright),
                shape = RoundedCornerShape(8.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            )
        }
    }
}

@Composable
private fun TrackSelectionDialog(
    title: String,
    subtitle: String,
    options: List<PlayerTrackOption>,
    selectedId: Int,
    onSelect: (PlayerTrackOption) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp)
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MatineeColors.SlateCard)
                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                .padding(28.dp)
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MatineeColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MatineeColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (options.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MatineeColors.ObsidianSurface)
                            .border(1.dp, MatineeColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "No tracks available.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MatineeColors.TextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(options, key = { it.id }) { option ->
                            val isSelected = option.id == selectedId
                            Surface(
                                onClick = { onSelect(option) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isSelected) {
                                        MatineeColors.SlateElevated
                                    } else {
                                        MatineeColors.ObsidianSurface
                                    },
                                    focusedContainerColor = MatineeColors.SlateElevated
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) MatineeColors.AntiqueGoldMuted else MatineeColors.HairlineBorder
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                    focusedBorder = Border(
                                        border = BorderStroke(2.dp, MatineeColors.AntiqueGoldBright),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = option.name,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 15.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MatineeColors.AntiqueGoldBright
                                            } else {
                                                MatineeColors.TextPrimary
                                            }
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(MatineeColors.AntiqueGold.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = MatineeColors.AntiqueGoldBright,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    MatineeButton(
                        text = "Close",
                        onClick = onDismiss,
                        isPrimary = false
                    )
                }
            }
        }
    }
}

private const val SEEK_STEP_MS = 10_000L

private fun updateKeepScreenOn(activity: Activity?, keepOn: Boolean) {
    val window = activity?.window ?: return
    if (keepOn) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
