package com.matinee.tv.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.easynews.EasynewsRepository
import com.matinee.tv.data.local.CredentialManager
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.ExternalRatings
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.model.MovieDetail
import com.matinee.tv.data.repository.LetterboxdRepository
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

data class MovieDetailUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val movie: MovieDetail? = null,
    val externalRatings: ExternalRatings? = null,
    val mattScore: Double? = null,
    val userRating: Double? = null,
    val isInWatchlist: Boolean = false,
    val isWatched: Boolean = false,
    val resumeProgressPercent: Float? = null,
    val isTraktConnected: Boolean = false
)

class MovieDetailViewModel(
    private val movieId: Int,
    private val tmdbRepository: TmdbRepository,
    private val ratingsRepository: RatingsRepository,
    private val letterboxdRepository: LetterboxdRepository,
    private val traktSyncRepository: TraktSyncRepository,
    private val credentialManager: CredentialManager,
    easynewsRepository: EasynewsRepository
) : ViewModel() {

    private val streamSearchController = StreamSearchController(viewModelScope, easynewsRepository)
    val streamSearchState: StateFlow<StreamSearchUiState> = streamSearchController.state

    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val movieDetail = MutableStateFlow<MovieDetail?>(null)
    private val externalRatings = MutableStateFlow<ExternalRatings?>(null)

    val uiState: StateFlow<MovieDetailUiState> = combine(
        isLoading,
        errorMessage,
        movieDetail,
        externalRatings,
        letterboxdRepository.observeMattScore(movieId),
        traktSyncRepository.observeUserRating(MediaType.MOVIE, movieId),
        traktSyncRepository.observeIsInWatchlist(MediaType.MOVIE, movieId),
        traktSyncRepository.observeMovieWatched(movieId),
        traktSyncRepository.observeMovieProgress(movieId),
        credentialManager.hasTraktTokensFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val progress = values[8] as com.matinee.tv.data.local.db.PlaybackProgressEntity?
        val resumePercent = progress?.progressPercent?.takeIf { it in 2f..85f }
        MovieDetailUiState(
            isLoading = values[0] as Boolean,
            errorMessage = values[1] as String?,
            movie = values[2] as MovieDetail?,
            externalRatings = values[3] as ExternalRatings?,
            mattScore = values[4] as Double?,
            userRating = values[5] as Double?,
            isInWatchlist = values[6] as Boolean,
            isWatched = values[7] as Boolean,
            resumeProgressPercent = resumePercent,
            isTraktConnected = values[9] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MovieDetailUiState()
    )

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            isLoading.value = true
            errorMessage.value = null
            tmdbRepository.getMovieDetail(movieId)
                .onSuccess { detail ->
                    movieDetail.value = detail
                    isLoading.value = false
                    externalRatings.value = ratingsRepository.getExternalRatings(MediaType.MOVIE, movieId)
                }
                .onFailure { err ->
                    isLoading.value = false
                    errorMessage.value = err.message ?: "Unable to load movie details."
                }
        }
    }

    fun toggleWatchlist() {
        val detail = movieDetail.value ?: return
        viewModelScope.launch {
            traktSyncRepository.toggleWatchlist(
                MediaItem(
                    id = detail.id,
                    mediaType = MediaType.MOVIE,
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
            traktSyncRepository.setUserRating(MediaType.MOVIE, movieId, stars)
        }
    }

    fun clearUserRating() {
        viewModelScope.launch {
            traktSyncRepository.clearUserRating(MediaType.MOVIE, movieId)
        }
    }

    fun playBestStream() {
        val target = currentSearchTarget() ?: return
        streamSearchController.quickPlay(
            target = target,
            isResume = uiState.value.resumeProgressPercent != null
        )
    }

    fun openChooseSource() {
        val target = currentSearchTarget() ?: return
        streamSearchController.openSourcePicker(
            target = target,
            isResume = uiState.value.resumeProgressPercent != null
        )
    }

    fun selectStream(stream: EasynewsStream) = streamSearchController.selectStream(stream)

    fun switchToSourcePicker() = streamSearchController.switchToSourcePicker()

    fun retryStreamSearch() = streamSearchController.retry()

    fun dismissStreamSearch() = streamSearchController.dismiss()

    private fun currentSearchTarget(): EasynewsSearchTarget.Movie? {
        val detail = movieDetail.value ?: return null
        return EasynewsSearchTarget.Movie(
            tmdbId = detail.id,
            title = detail.title,
            releaseYear = detail.releaseYear?.take(4)?.toIntOrNull(),
            runtimeMinutes = detail.runtimeMinutes,
            posterPath = detail.posterPath,
            backdropPath = detail.backdropPath
        )
    }

    class Factory(
        private val movieId: Int,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MovieDetailViewModel(
                movieId = movieId,
                tmdbRepository = container.tmdbRepository,
                ratingsRepository = container.ratingsRepository,
                letterboxdRepository = container.letterboxdRepository,
                traktSyncRepository = container.traktSyncRepository,
                credentialManager = container.credentialManager,
                easynewsRepository = container.easynewsRepository
            ) as T
        }
    }
}
