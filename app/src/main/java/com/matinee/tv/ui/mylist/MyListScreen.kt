package com.matinee.tv.ui.mylist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import com.matinee.tv.ui.components.PosterCard
import com.matinee.tv.ui.theme.MatineeColors

@Composable
fun MyListScreen(
    uiState: MyListUiState,
    onSelectFilter: (MyListFilter) -> Unit,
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
            text = "My List",
            style = MaterialTheme.typography.headlineLarge,
            color = MatineeColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 48.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.padding(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MyListFilter.entries.forEach { filter ->
                val isSelected = filter == uiState.selectedFilter
                Surface(
                    onClick = { onSelectFilter(filter) },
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
                        text = filter.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MatineeColors.ObsidianBackground else MatineeColors.TextPrimary
                        ),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (uiState.items.isEmpty()) {
            val emptyMessage = when (uiState.selectedFilter) {
                MyListFilter.ALL ->
                    "Your list is empty. Add movies or TV shows from any title page to watch later."
                MyListFilter.MOVIES ->
                    "No movies saved yet. Add a movie from its title page to see it here."
                MyListFilter.TV_SHOWS ->
                    "No TV shows saved yet. Add a series from its title page to see it here."
            }
            EmptyStateView(
                message = emptyMessage,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 154.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 8.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                items(
                    items = uiState.items,
                    key = { "${it.mediaType.apiValue}:${it.id}" }
                ) { item ->
                    PosterCard(
                        item = item,
                        onClick = { onOpenMedia(item.mediaType, item.id) }
                    )
                }
            }
        }
    }
}
