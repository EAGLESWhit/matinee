package com.matinee.tv.ui.components

import com.matinee.tv.data.easynews.EasynewsRepository
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StreamSearchUiState(
    val isVisible: Boolean = false,
    val isAutoPlayMode: Boolean = false,
    val target: EasynewsSearchTarget? = null,
    val displayTitle: String = "",
    val subtitle: String? = null,
    val isResume: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val streams: List<EasynewsStream> = emptyList(),
    val selectedStream: EasynewsStream? = null
)

/**
 * Shared coordinator for 1-click Play/Resume and Choose Source flows across Home, Movie Detail,
 * and TV Detail ViewModels without duplicating Easynews search state handling.
 */
class StreamSearchController(
    private val scope: CoroutineScope,
    private val easynewsRepository: EasynewsRepository
) {

    private val _state = MutableStateFlow(StreamSearchUiState())
    val state: StateFlow<StreamSearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var lastTargetResolver: (suspend () -> Result<EasynewsSearchTarget>)? = null

    fun openSourcePicker(target: EasynewsSearchTarget, isResume: Boolean = false) {
        startSearch(
            displayTitle = target.displayTitle,
            subtitle = target.subtitle,
            isAutoPlayMode = false,
            isResume = isResume,
            target = target,
            resolveTarget = { Result.success(target) }
        )
    }

    fun quickPlay(target: EasynewsSearchTarget, isResume: Boolean = false) {
        startSearch(
            displayTitle = target.displayTitle,
            subtitle = target.subtitle,
            isAutoPlayMode = true,
            isResume = isResume,
            target = target,
            resolveTarget = { Result.success(target) }
        )
    }

    fun openSourcePickerWithResolver(
        displayTitle: String,
        subtitle: String?,
        isResume: Boolean = false,
        resolveTarget: suspend () -> Result<EasynewsSearchTarget>
    ) {
        startSearch(
            displayTitle = displayTitle,
            subtitle = subtitle,
            isAutoPlayMode = false,
            isResume = isResume,
            target = null,
            resolveTarget = resolveTarget
        )
    }

    fun quickPlayWithResolver(
        displayTitle: String,
        subtitle: String?,
        isResume: Boolean = false,
        resolveTarget: suspend () -> Result<EasynewsSearchTarget>
    ) {
        startSearch(
            displayTitle = displayTitle,
            subtitle = subtitle,
            isAutoPlayMode = true,
            isResume = isResume,
            target = null,
            resolveTarget = resolveTarget
        )
    }

    fun selectStream(stream: EasynewsStream) {
        _state.value = _state.value.copy(selectedStream = stream)
    }

    fun switchToSourcePicker() {
        val current = _state.value
        _state.value = current.copy(
            isAutoPlayMode = false,
            selectedStream = null
        )
    }

    fun retry() {
        val current = _state.value
        val resolver = lastTargetResolver ?: return
        startSearch(
            displayTitle = current.displayTitle,
            subtitle = current.subtitle,
            isAutoPlayMode = current.isAutoPlayMode,
            isResume = current.isResume,
            target = current.target,
            resolveTarget = resolver
        )
    }

    fun dismiss() {
        searchJob?.cancel()
        searchJob = null
        _state.value = StreamSearchUiState()
    }

    private fun startSearch(
        displayTitle: String,
        subtitle: String?,
        isAutoPlayMode: Boolean,
        isResume: Boolean,
        target: EasynewsSearchTarget?,
        resolveTarget: suspend () -> Result<EasynewsSearchTarget>
    ) {
        searchJob?.cancel()
        lastTargetResolver = resolveTarget

        _state.value = StreamSearchUiState(
            isVisible = true,
            isAutoPlayMode = isAutoPlayMode,
            target = target,
            displayTitle = displayTitle,
            subtitle = subtitle,
            isResume = isResume,
            isLoading = true,
            errorMessage = null,
            streams = emptyList(),
            selectedStream = null
        )

        searchJob = scope.launch {
            val resolvedTargetResult = resolveTarget()
            val resolvedTarget = resolvedTargetResult.getOrElse { err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to prepare stream search."
                )
                return@launch
            }

            _state.value = _state.value.copy(
                target = resolvedTarget,
                displayTitle = resolvedTarget.displayTitle,
                subtitle = resolvedTarget.subtitle
            )

            easynewsRepository.searchStreams(resolvedTarget)
                .onSuccess { streams ->
                    if (isAutoPlayMode) {
                        val best = easynewsRepository.pickBestStream(streams)
                        _state.value = _state.value.copy(
                            isLoading = false,
                            streams = streams,
                            selectedStream = best,
                            errorMessage = if (best == null) {
                                "No compatible streams were found on Easynews for this title."
                            } else {
                                null
                            }
                        )
                    } else {
                        _state.value = _state.value.copy(
                            isLoading = false,
                            streams = streams,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { err ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        streams = emptyList(),
                        errorMessage = err.message ?: "Unable to search Easynews right now."
                    )
                }
        }
    }
}
