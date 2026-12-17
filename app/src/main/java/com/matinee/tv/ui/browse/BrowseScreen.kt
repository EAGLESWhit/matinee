package com.matinee.tv.ui.browse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.ui.components.EmptyStateView
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.PosterCard
import com.matinee.tv.ui.theme.MatineeColors

@Composable
fun BrowseScreen(
    uiState: BrowseUiState,
    onSelectGenre: (Int?) -> Unit,
    onLoadMore: () -> Unit,
    onOpenMedia: (MediaType, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MatineeColors.ObsidianBackground)
            .padding(top = 12.dp)
    ) {
        Text(
            text = if (uiState.mediaType == MediaType.MOVIE) "Browse Movies" else "Browse TV Shows",
            style = MaterialTheme.typography.headlineLarge,
            color = MatineeColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 48.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.genres, key = { it.name }) { genre ->
                val isSelected = genre.id == uiState.selectedGenreId
                Surface(
                    onClick = { onSelectGenre(genre.id) },
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (isSelected) MatineeColors.AntiqueGold else MatineeColors.SlateCard,
                        focusedContainerColor = if (isSelected) MatineeColors.AntiqueGoldBright else MatineeColors.SlateElevated
                    ),
                    border = ClickableSurfaceDefaults.border(
                        border = Border(
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MatineeColors.AntiqueGold else MatineeColors.HairlineBorder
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
                    Text(
                        text = genre.name,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MatineeColors.ObsidianBackground else MatineeColors.TextPrimary
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        when {
            uiState.isLoading -> {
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
            uiState.errorMessage != null && uiState.items.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyStateView(
                        title = "Unable to Load",
                        message = uiState.errorMessage
                    )
                    MatineeButton(
                        text = "Try Again",
                        onClick = { onSelectGenre(uiState.selectedGenreId) }
                    )
                }
            }
            uiState.items.isEmpty() -> {
                EmptyStateView(
                    message = "No titles found in this genre right now."
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 154.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 8.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    itemsIndexed(
                        items = uiState.items,
                        key = { _, item -> "${item.mediaType.apiValue}:${item.id}" }
                    ) { index, item ->
                        if (index >= uiState.items.size - 10) {
                            LaunchedEffect(index) {
                                onLoadMore()
                            }
                        }
                        PosterCard(
                            item = item,
                            onClick = { onOpenMedia(item.mediaType, item.id) }
                        )
                    }
                }
            }
        }
    }
}
