package com.matinee.tv.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.repository.TmdbRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val movieResults: List<MediaItem> = emptyList(),
    val tvResults: List<MediaItem> = emptyList(),
    val errorMessage: String? = null
)

@OptIn(FlowPreview::class)
class SearchViewModel(
    private val tmdbRepository: TmdbRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val queryFlow = MutableStateFlow("")

    init {
        viewModelScope.launch {
            queryFlow
                .debounce(400L)
                .distinctUntilChanged()
                .collectLatest { q ->
                    executeSearch(q)
                }
        }
    }

    fun onQueryChanged(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, errorMessage = null) }
        queryFlow.value = newQuery
    }

    fun submitSearchNow() {
        viewModelScope.launch {
            executeSearch(_uiState.value.query)
        }
    }

    private suspend fun executeSearch(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    movieResults = emptyList(),
                    tvResults = emptyList(),
                    errorMessage = null
                )
            }
            return
        }

        _uiState.update { it.copy(isSearching = true, errorMessage = null) }
        tmdbRepository.search(trimmed)
            .onSuccess { (movies, tv) ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        movieResults = movies,
                        tvResults = tv,
                        errorMessage = null
                    )
                }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = err.message ?: "Search failed."
                    )
                }
            }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(container.tmdbRepository) as T
        }
    }
}
