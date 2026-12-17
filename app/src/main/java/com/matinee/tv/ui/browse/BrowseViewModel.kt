package com.matinee.tv.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.model.GenreOption
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.repository.TmdbRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
    val mediaType: MediaType = MediaType.MOVIE,
    val genres: List<GenreOption> = emptyList(),
    val selectedGenreId: Int? = null,
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val currentPage: Int = 1,
    val canLoadMore: Boolean = true
)

class BrowseViewModel(
    private val mediaType: MediaType,
    private val tmdbRepository: TmdbRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BrowseUiState(
            mediaType = mediaType,
            genres = tmdbRepository.genresFor(mediaType),
            selectedGenreId = null
        )
    )
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    init {
        selectGenre(null)
    }

    fun selectGenre(genreId: Int?) {
        _uiState.update {
            it.copy(
                selectedGenreId = genreId,
                items = emptyList(),
                isLoading = true,
                errorMessage = null,
                currentPage = 1,
                canLoadMore = true
            )
        }
        viewModelScope.launch {
            tmdbRepository.discoverByGenre(mediaType, genreId, page = 1)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            items = list,
                            isLoading = false,
                            currentPage = 1,
                            canLoadMore = list.isNotEmpty()
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Unable to load titles."
                        )
                    }
                }
        }
    }

    fun loadMore() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.canLoadMore) return

        val nextPage = current.currentPage + 1
        _uiState.update { it.copy(isLoadingMore = true) }

        viewModelScope.launch {
            tmdbRepository.discoverByGenre(mediaType, current.selectedGenreId, page = nextPage)
                .onSuccess { more ->
                    _uiState.update { state ->
                        val merged = (state.items + more).distinctBy { it.id }
                        state.copy(
                            items = merged,
                            isLoadingMore = false,
                            currentPage = nextPage,
                            canLoadMore = more.isNotEmpty() && nextPage < 10
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingMore = false, canLoadMore = false) }
                }
        }
    }

    class Factory(
        private val mediaType: MediaType,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowseViewModel(mediaType, container.tmdbRepository) as T
        }
    }
}
