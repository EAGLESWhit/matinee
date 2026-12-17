package com.matinee.tv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.ui.components.EmptyStateView
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.MatineeTextField
import com.matinee.tv.ui.components.PosterCard
import com.matinee.tv.ui.components.SectionHeader
import com.matinee.tv.ui.theme.MatineeColors

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onOpenMedia: (MediaType, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MatineeColors.ObsidianBackground)
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            MatineeTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                label = "Search Movies & TV Shows",
                placeholder = "Type a movie or TV show title...",
                imeAction = ImeAction.Search,
                onImeAction = onSubmitSearch,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            if (uiState.query.isNotBlank()) {
                MatineeButton(
                    text = "Clear",
                    onClick = { onQueryChange("") },
                    isPrimary = false
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        when {
            uiState.query.isBlank() -> {
                EmptyStateView(
                    title = "Find Something to Watch",
                    message = "Search for any movie or TV series using your remote."
                )
            }
            uiState.isSearching -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MatineeColors.AntiqueGold,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            uiState.errorMessage != null -> {
                EmptyStateView(
                    title = "Search Unavailable",
                    message = uiState.errorMessage
                )
            }
            uiState.movieResults.isEmpty() && uiState.tvResults.isEmpty() -> {
                EmptyStateView(
                    title = "No Matches Found",
                    message = "No movies or TV shows matched “${uiState.query.trim()}”."
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    if (uiState.movieResults.isNotEmpty()) {
                        item(key = "movies_row") {
                            Column {
                                SectionHeader(
                                    title = "Movies (${uiState.movieResults.size})",
                                    modifier = Modifier.padding(horizontal = 48.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 48.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    items(
                                        items = uiState.movieResults,
                                        key = { "movie:${it.id}" }
                                    ) { movie ->
                                        PosterCard(
                                            item = movie,
                                            onClick = { onOpenMedia(MediaType.MOVIE, movie.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.tvResults.isNotEmpty()) {
                        item(key = "tv_row") {
                            Column {
                                SectionHeader(
                                    title = "TV Shows (${uiState.tvResults.size})",
                                    modifier = Modifier.padding(horizontal = 48.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 48.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    items(
                                        items = uiState.tvResults,
                                        key = { "tv:${it.id}" }
                                    ) { show ->
                                        PosterCard(
                                            item = show,
                                            onClick = { onOpenMedia(MediaType.TV, show.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
