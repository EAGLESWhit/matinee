package com.matinee.tv.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.easynews.EasynewsRepository
import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.local.db.PlaybackProgressEntity
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.EpisodeItem
import com.matinee.tv.data.model.ExternalRatings
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.model.TvShowDetail
import com.matinee.tv.data.repository.RatingsRepository
import com.matinee.tv.data.repository.TmdbRepository
import com.matinee.tv.data.repository.TraktSyncRepository
import com.matinee.tv.ui.components.StreamSearchController
import com.matinee.tv.ui.components.StreamSearchUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TvDetailUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val show: TvShowDetail? = null,
    val selectedSeason: Int = 1,
    val isLoadingEpisodes: Boolean = false,
    val episodes: List<EpisodeItem> = emptyList(),
    val externalRatings: ExternalRatings? = null,
    val userRating: Double? = null,
    val isInWatchlist: Boolean = false,
    val watchedEpisodes: Set<Pair<Int, Int>> = emptySet(),
    val episodeProgress: Map<Pair<Int, Int>, PlaybackProgressEntity> = emptyMap(),
    val isTraktConnected: Boolean = false
)

class TvDetailViewModel(
    private val showId: Int,
    private val tmdbRepository: TmdbRepository,
    private val ratingsRepository: RatingsRepository,
    private val traktSyncRepository: TraktSyncRepository,
    private val credentialManager: CredentialManager,
    easynewsRepository: EasynewsRepository
) : ViewModel() {

    private val streamSearchController = StreamSearchController(viewModelScope, easynewsRepository)
    val streamSearchState: StateFlow<StreamSearchUiState> = streamSearchController.state

    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val showDetail = MutableStateFlow<TvShowDetail?>(null)
    private val selectedSeason = MutableStateFlow(1)
    private val isLoadingEpisodes = MutableStateFlow(false)
    private val episodes = MutableStateFlow<List<EpisodeItem>>(emptyList())
    private val externalRatings = MutableStateFlow<ExternalRatings?>(null)

    val uiState: StateFlow<TvDetailUiState> = combine(
        isLoading,
        errorMessage,
        showDetail,
        selectedSeason,
        isLoadingEpisodes,
        episodes,
        externalRatings,
        traktSyncRepository.observeUserRating(MediaType.TV, showId),
        traktSyncRepository.observeIsInWatchlist(MediaType.TV, showId),
        traktSyncRepository.observeWatchedEpisodes(showId),
        traktSyncRepository.observeShowProgress(showId),
        credentialManager.hasTraktTokensFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        TvDetailUiState(
            isLoading = values[0] as Boolean,
            errorMessage = values[1] as String?,
            show = values[2] as TvShowDetail?,
            selectedSeason = values[3] as Int,
            isLoadingEpisodes = values[4] as Boolean,
            episodes = values[5] as List<EpisodeItem>,
            externalRatings = values[6] as ExternalRatings?,
            userRating = values[7] as Double?,
            isInWatchlist = values[8] as Boolean,
            watchedEpisodes = values[9] as Set<Pair<Int, Int>>,
            episodeProgress = values[10] as Map<Pair<Int, Int>, PlaybackProgressEntity>,
            isTraktConnected = values[11] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TvDetailUiState()
    )

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            isLoading.value = true
            errorMessage.value = null
            tmdbRepository.getTvShowDetail(showId)
                .onSuccess { detail ->
                    showDetail.value = detail
                    isLoading.value = false
                    val initialSeason = detail.seasons.firstOrNull()?.seasonNumber ?: 1
                    selectSeason(initialSeason)
                    externalRatings.value = ratingsRepository.getExternalRatings(MediaType.TV, showId)
                }
                .onFailure { err ->
                    isLoading.value = false
                    errorMessage.value = err.message ?: "Unable to load TV show details."
                }
        }
    }

    fun selectSeason(seasonNumber: Int) {
        selectedSeason.value = seasonNumber
        viewModelScope.launch {
            isLoadingEpisodes.value = true
            tmdbRepository.getSeasonEpisodes(showId, seasonNumber)
                .onSuccess { eps ->
                    episodes.value = eps
                }
                .onFailure {
                    episodes.value = emptyList()
                }
            isLoadingEpisodes.value = false
        }
    }

    fun toggleWatchlist() {
        val detail = showDetail.value ?: return
        viewModelScope.launch {
            traktSyncRepository.toggleWatchlist(
                MediaItem(
                    id = detail.id,
                    mediaType = MediaType.TV,
                    title = detail.title,
                    posterPath = detail.posterPath,
                    backdropPath = detail.backdropPath,
                    releaseYear = detail.releaseYear,
                    voteAverage = detail.voteAverage
                )
            )
        }
    }

    fun setUserRating(stars: Double) {
        viewModelScope.launch {
            traktSyncRepository.setUserRating(MediaType.TV, showId, stars)
        }
    }

    fun clearUserRating() {
        viewModelScope.launch {
            traktSyncRepository.clearUserRating(MediaType.TV, showId)
        }
    }

    fun playEpisodeBestStream(episode: EpisodeItem) {
        val target = episodeSearchTarget(episode) ?: return
        val progress = uiState.value.episodeProgress[episode.seasonNumber to episode.episodeNumber]
            ?.progressPercent?.takeIf { it in 2f..85f }
        streamSearchController.quickPlay(target = target, isResume = progress != null)
    }

    fun openEpisodeChooseSource(episode: EpisodeItem) {
        val target = episodeSearchTarget(episode) ?: return
        val progress = uiState.value.episodeProgress[episode.seasonNumber to episode.episodeNumber]
            ?.progressPercent?.takeIf { it in 2f..85f }
        streamSearchController.openSourcePicker(target = target, isResume = progress != null)
    }

    fun selectStream(stream: EasynewsStream) = streamSearchController.selectStream(stream)

    fun switchToSourcePicker() = streamSearchController.switchToSourcePicker()

    fun retryStreamSearch() = streamSearchController.retry()

    fun dismissStreamSearch() = streamSearchController.dismiss()

    private fun episodeSearchTarget(episode: EpisodeItem): EasynewsSearchTarget.Episode? {
        val show = showDetail.value ?: return null
        return EasynewsSearchTarget.Episode(
            showId = show.id,
            showTitle = show.title,
            seasonNumber = episode.seasonNumber,
            episodeNumber = episode.episodeNumber,
            episodeName = episode.name,
            runtimeMinutes = episode.runtimeMinutes,
            posterPath = show.posterPath,
            backdropPath = show.backdropPath,
            showReleaseYear = show.releaseYear
        )
    }

    class Factory(
        private val showId: Int,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TvDetailViewModel(
                showId = showId,
                tmdbRepository = container.tmdbRepository,
                ratingsRepository = container.ratingsRepository,
                traktSyncRepository = container.traktSyncRepository,
                credentialManager = container.credentialManager,
                easynewsRepository = container.easynewsRepository
            ) as T
        }
    }
}
