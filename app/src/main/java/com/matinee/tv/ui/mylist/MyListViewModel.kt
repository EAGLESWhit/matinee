package com.matinee.tv.ui.mylist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.matinee.tv.AppContainer
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.repository.TraktSyncRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

enum class MyListFilter(val label: String, val mediaType: MediaType?) {
    ALL("All", null),
    MOVIES("Movies", MediaType.MOVIE),
    TV_SHOWS("TV Shows", MediaType.TV)
}

data class MyListUiState(
    val selectedFilter: MyListFilter = MyListFilter.ALL,
    val items: List<MediaItem> = emptyList()
)

class MyListViewModel(
    private val traktSyncRepository: TraktSyncRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow(MyListFilter.ALL)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val itemsFlow = filterFlow.flatMapLatest { filter ->
        traktSyncRepository.observeWatchlist(filter.mediaType)
    }

    val uiState: StateFlow<MyListUiState> = combine(
        filterFlow,
        itemsFlow
    ) { filter, entities ->
        MyListUiState(
            selectedFilter = filter,
            items = entities.map { entity ->
                MediaItem(
                    id = entity.tmdbId,
                    mediaType = MediaType.fromString(entity.mediaType),
                    title = entity.title,
                    posterPath = entity.posterPath,
                    backdropPath = entity.backdropPath,
                    releaseYear = entity.releaseYear,
                    voteAverage = entity.voteAverage
                )
            }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MyListUiState()
    )

    fun selectFilter(filter: MyListFilter) {
        filterFlow.value = filter
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MyListViewModel(container.traktSyncRepository) as T
        }
    }
}
