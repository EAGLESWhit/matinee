package com.matinee.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.easynews.EasynewsRepository
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.repository.HomeFeedData
import com.matinee.tv.data.repository.LetterboxdRepository
import com.matinee.tv.data.repository.TmdbRepository
import com.matinee.tv.data.repository.TraktSyncRepository
import com.matinee.tv.ui.components.StreamSearchController
import com.matinee.tv.ui.components.StreamSearchUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val heroItem: MediaItem? = null,
    val isHeroInWatchlist: Boolean = false,
    val continueWatching: List<MediaItem> = emptyList(),
    val mattRecentReviews: List<MediaItem> = emptyList(),
    val feed: HomeFeedData = HomeFeedData()
)

class HomeViewModel(
    private val tmdbRepository: TmdbRepository,
    private val letterboxdRepository: LetterboxdRepository,
    private val traktSyncRepository: TraktSyncRepository,
    easynewsRepository: EasynewsRepository
) : ViewModel() {

    private val streamSearchController = StreamSearchController(viewModelScope, easynewsRepository)
    val streamSearchState: StateFlow<StreamSearchUiState> = streamSearchController.state

    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val feedFlow = MutableStateFlow(HomeFeedData())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val heroInWatchlistFlow = feedFlow.flatMapLatest { feed ->
        val hero = feed.newOnDigital.firstOrNull() ?: feed.trendingMovies.firstOrNull()
        if (hero != null) {
            traktSyncRepository.observeIsInWatchlist(hero.mediaType, hero.id)
        } else {
            flowOf(false)
        }
    }

    private val continueWatchingFlow = traktSyncRepository.observeContinueWatching()
    private val mattReviewsFlow = letterboxdRepository.observeRecentReviews()

    val uiState: StateFlow<HomeUiState> = combine(
        isLoading,
        errorMessage,
        feedFlow,
        heroInWatchlistFlow,
        continueWatchingFlow,
        mattReviewsFlow
    ) { values ->
        val loading = values[0] as Boolean
        val error = values[1] as String?
        val feed = values[2] as HomeFeedData
        val heroInList = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val continueList = (values[4] as List<com.matinee.tv.data.local.db.PlaybackProgressEntity>).map { p ->
            val type = MediaType.fromString(p.mediaType)
            val sub = if (type == MediaType.TV && p.seasonNumber != null && p.episodeNumber != null) {
                "S%02dE%02d".format(p.seasonNumber, p.episodeNumber)
            } else {
                p.releaseYear
            }
            MediaItem(
                id = p.tmdbId,
                mediaType = type,
                title = p.title,
                posterPath = p.posterPath,
                backdropPath = p.backdropPath,
                releaseYear = p.releaseYear,
                progressPercent = p.progressPercent,
                subtitle = sub
            )
        }
        @Suppress("UNCHECKED_CAST")
        val mattList = (values[5] as List<com.matinee.tv.data.local.db.LetterboxdRatingEntity>).map { r ->
            MediaItem(
                id = r.tmdbId,
                mediaType = MediaType.MOVIE,
                title = r.filmTitle,
                posterPath = r.posterPath,
                releaseYear = r.filmYear?.toString(),
                mattRating = r.memberRating
            )
        }

        val hero = feed.newOnDigital.firstOrNull() ?: feed.trendingMovies.firstOrNull()
        HomeUiState(
            isLoading = loading,
            errorMessage = error,
            heroItem = hero,
            isHeroInWatchlist = heroInList,
            continueWatching = continueList,
            mattRecentReviews = mattList,
            feed = feed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

    init {
        loadHome()
    }

    fun loadHome() {
        viewModelScope.launch {
            letterboxdRepository.refreshIfStale()
        }
        viewModelScope.launch {
            isLoading.value = true
            errorMessage.value = null
            tmdbRepository.loadHomeFeed()
                .onSuccess { feed ->
                    feedFlow.value = feed
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Unable to load catalog."
                }
            isLoading.value = false
        }
    }

    fun toggleHeroWatchlist() {
        val hero = uiState.value.heroItem ?: return
        viewModelScope.launch {
            traktSyncRepository.toggleWatchlist(hero)
        }
    }

    fun playHeroBestStream() {
        val hero = uiState.value.heroItem ?: return
        streamSearchController.quickPlayWithResolver(
            displayTitle = hero.title,
            subtitle = hero.releaseYear,
            isResume = hero.progressPercent != null && hero.progressPercent in 2f..85f
        ) {
            resolveHeroTarget(hero)
        }
    }

    fun openHeroChooseSource() {
        val hero = uiState.value.heroItem ?: return
        streamSearchController.openSourcePickerWithResolver(
            displayTitle = hero.title,
            subtitle = hero.releaseYear,
            isResume = hero.progressPercent != null && hero.progressPercent in 2f..85f
        ) {
            resolveHeroTarget(hero)
        }
    }

    fun selectStream(stream: EasynewsStream) = streamSearchController.selectStream(stream)

    fun switchToSourcePicker() = streamSearchController.switchToSourcePicker()

    fun retryStreamSearch() = streamSearchController.retry()

    fun dismissStreamSearch() = streamSearchController.dismiss()

    private suspend fun resolveHeroTarget(hero: MediaItem): Result<EasynewsSearchTarget> {
        return when (hero.mediaType) {
            MediaType.MOVIE -> {
                val detail = tmdbRepository.getMovieDetail(hero.id).getOrNull()
                Result.success(
                    EasynewsSearchTarget.Movie(
                        tmdbId = hero.id,
                        title = detail?.title ?: hero.title,
                        releaseYear = (detail?.releaseYear ?: hero.releaseYear)?.take(4)?.toIntOrNull(),
                        runtimeMinutes = detail?.runtimeMinutes,
                        posterPath = detail?.posterPath ?: hero.posterPath,
                        backdropPath = detail?.backdropPath ?: hero.backdropPath
                    )
                )
            }
            MediaType.TV -> {
                val detail = tmdbRepository.getTvShowDetail(hero.id).getOrNull()
                val episode = tmdbRepository.getSeasonEpisodes(hero.id, 1).getOrNull()?.firstOrNull()
                Result.success(
                    EasynewsSearchTarget.Episode(
                        showId = hero.id,
                        showTitle = detail?.title ?: hero.title,
                        seasonNumber = episode?.seasonNumber ?: 1,
                        episodeNumber = episode?.episodeNumber ?: 1,
                        episodeName = episode?.name ?: "Episode 1",
                        runtimeMinutes = episode?.runtimeMinutes,
                        posterPath = detail?.posterPath ?: hero.posterPath,
                        backdropPath = detail?.backdropPath ?: hero.backdropPath,
                        showReleaseYear = detail?.releaseYear ?: hero.releaseYear
                    )
                )
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                tmdbRepository = container.tmdbRepository,
                letterboxdRepository = container.letterboxdRepository,
                traktSyncRepository = container.traktSyncRepository,
                easynewsRepository = container.easynewsRepository
            ) as T
        }
    }
}
