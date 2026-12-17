package com.matinee.tv.ui.detail

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.matinee.tv.R
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.EpisodeItem
import com.matinee.tv.data.model.TmdbImageUtils
import com.matinee.tv.ui.components.EmptyStateView
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.RatingBadgeRow
import com.matinee.tv.ui.components.RatingPill
import com.matinee.tv.ui.components.StarRatingDialog
import com.matinee.tv.ui.components.StreamSearchDialogs
import com.matinee.tv.ui.components.StreamSearchUiState
import com.matinee.tv.ui.theme.MatineeColors

@Composable
fun TvDetailScreen(
    uiState: TvDetailUiState,
    streamSearchState: StreamSearchUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onToggleWatchlist: () -> Unit,
    onSaveRating: (Double) -> Unit,
    onClearRating: () -> Unit,
    onPlayEpisodeClick: (EpisodeItem) -> Unit,
    onChooseEpisodeSourceClick: (EpisodeItem) -> Unit,
    onSelectStream: (EasynewsStream) -> Unit,
    onStartPlayback: (EasynewsSearchTarget, EasynewsStream) -> Unit,
    onRetryStreamSearch: () -> Unit,
    onDismissStreamSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedEpisodeForActions by remember { mutableStateOf<EpisodeItem?>(null) }
    var showRateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MatineeColors.ObsidianBackground)
    ) {
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = MatineeColors.AntiqueGold,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            uiState.show == null -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyStateView(
                        title = "Series Unavailable",
                        message = uiState.errorMessage ?: "Could not load TV show details."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MatineeButton(text = "Try Again", onClick = onRetry, isPrimary = true)
                        MatineeButton(text = "Back", onClick = onBack, isPrimary = false)
                    }
                }
            }
            else -> {
                val show = uiState.show
                val backdropUrl = TmdbImageUtils.backdropUrl(show.backdropPath ?: show.posterPath)
                if (backdropUrl != null) {
                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = show.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.85f),
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.94f),
                                    MatineeColors.ObsidianBackground
                                )
                            )
                        )
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "header") {
                        Column {
                            MatineeButton(
                                text = "Back",
                                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                                onClick = onBack,
                                isPrimary = false
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            Text(
                                text = show.title,
                                style = MaterialTheme.typography.displayLarge,
                                color = MatineeColors.TextPrimary
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            val metaParts = buildList {
                                show.releaseYear?.let { add(it) }
                                val seasonLabel = if (show.numberOfSeasons == 1) "1 Season" else "${show.numberOfSeasons} Seasons"
                                add(seasonLabel)
                                if (show.genres.isNotEmpty()) {
                                    add(show.genres.take(3).joinToString(" • "))
                                }
                            }
                            Text(
                                text = metaParts.joinToString("   •   "),
                                style = MaterialTheme.typography.titleMedium,
                                color = MatineeColors.TextSecondary
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            RatingBadgeRow(
                                tmdbScore = show.voteAverage,
                                externalRatings = uiState.externalRatings,
                                mattScore = null,
                                userRating = uiState.userRating,
                                isWatched = false
                            )

                            if (show.overview.isNotBlank()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = show.overview,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MatineeColors.TextSecondary,
                                    modifier = Modifier.fillMaxWidth(0.75f)
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MatineeButton(
                                    text = if (uiState.isInWatchlist) "✓ In My List" else "+ My List",
                                    onClick = onToggleWatchlist,
                                    isPrimary = true
                                )
                                if (uiState.isTraktConnected) {
                                    MatineeButton(
                                        text = if (uiState.userRating != null) "Update Rating" else "Rate",
                                        onClick = { showRateDialog = true },
                                        isPrimary = false
                                    )
                                }
                            }
                        }
                    }

                    if (show.seasons.isNotEmpty()) {
                        item(key = "seasons") {
                            Column {
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(show.seasons, key = { it.seasonNumber }) { season ->
                                        val isSelected = season.seasonNumber == uiState.selectedSeason
                                        Surface(
                                            onClick = { onSelectSeason(season.seasonNumber) },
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
                                                text = season.name,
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
                            }
                        }
                    }

                    if (uiState.isLoadingEpisodes) {
                        item(key = "ep_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = MatineeColors.AntiqueGold,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    } else if (uiState.episodes.isEmpty()) {
                        item(key = "ep_empty") {
                            EmptyStateView(message = "No episode details available for this season.")
                        }
                    } else {
                        items(
                            items = uiState.episodes,
                            key = { "ep:${it.seasonNumber}:${it.episodeNumber}" }
                        ) { episode ->
                            val key = episode.seasonNumber to episode.episodeNumber
                            val isWatched = uiState.watchedEpisodes.contains(key)
                            val progress = uiState.episodeProgress[key]?.progressPercent?.takeIf { it in 2f..85f }
                            EpisodeRowCard(
                                episode = episode,
                                isWatched = isWatched,
                                progressPercent = progress,
                                onClick = { selectedEpisodeForActions = episode }
                            )
                        }
                    }
                }

                selectedEpisodeForActions?.let { ep ->
                    val epCode = "S%02dE%02d".format(ep.seasonNumber, ep.episodeNumber)
                    val epProgress = uiState.episodeProgress[ep.seasonNumber to ep.episodeNumber]
                        ?.progressPercent?.takeIf { it in 2f..85f }
                    Dialog(
                        onDismissRequest = { selectedEpisodeForActions = null },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 48.dp)
                                .widthIn(max = 600.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MatineeColors.SlateCard)
                                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                                .padding(28.dp)
                        ) {
                            Column {
                                Text(
                                    text = "$epCode • ${ep.name}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MatineeColors.TextPrimary
                                )
                                if (ep.overview.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = ep.overview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MatineeColors.TextSecondary,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(22.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    MatineeButton(
                                        text = if (epProgress != null) "Resume (${epProgress.toInt()}%)" else "Play",
                                        onClick = {
                                            selectedEpisodeForActions = null
                                            onPlayEpisodeClick(ep)
                                        },
                                        isPrimary = true
                                    )
                                    MatineeButton(
                                        text = "Choose Source",
                                        onClick = {
                                            selectedEpisodeForActions = null
                                            onChooseEpisodeSourceClick(ep)
                                        },
                                        isPrimary = false
                                    )
                                    MatineeButton(
                                        text = "Cancel",
                                        onClick = { selectedEpisodeForActions = null },
                                        isPrimary = false
                                    )
                                }
                            }
                        }
                    }
                }

                StreamSearchDialogs(
                    state = streamSearchState,
                    onSelectStream = onSelectStream,
                    onStartPlayback = onStartPlayback,
                    onRetry = onRetryStreamSearch,
                    onDismiss = onDismissStreamSearch
                )

                if (showRateDialog) {
                    StarRatingDialog(
                        title = show.title,
                        currentRating = uiState.userRating,
                        onSaveRating = onSaveRating,
                        onClearRating = onClearRating,
                        onDismiss = { showRateDialog = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeRowCard(
    episode: EpisodeItem,
    isWatched: Boolean,
    progressPercent: Float?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MatineeColors.SlateCard,
            focusedContainerColor = MatineeColors.SlateElevated
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, MatineeColors.HairlineBorder),
                shape = RoundedCornerShape(12.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, MatineeColors.AntiqueGold),
                shape = RoundedCornerShape(12.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .height(118.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MatineeColors.ObsidianSurface)
            ) {
                val stillUrl = TmdbImageUtils.stillUrl(episode.stillPath)
                if (stillUrl != null) {
                    AsyncImage(
                        model = stillUrl,
                        contentDescription = episode.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.matinee_projector),
                        contentDescription = null,
                        modifier = Modifier
                            .size(34.dp)
                            .align(Alignment.Center)
                            .alpha(0.4f)
                    )
                }

                if (progressPercent != null && progressPercent > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(MatineeColors.ObsidianBackground.copy(alpha = 0.8f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((progressPercent / 100f).coerceIn(0.02f, 1f))
                                .height(4.dp)
                                .background(MatineeColors.AntiqueGold)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(18.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${episode.episodeNumber}. ${episode.name}",
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                        color = MatineeColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isWatched) {
                        RatingPill(
                            text = "✓ Watched",
                            containerColor = MatineeColors.StatusSuccessBg,
                            borderColor = MatineeColors.StatusSuccess.copy(alpha = 0.45f),
                            textColor = MatineeColors.StatusSuccess
                        )
                    }
                }

                val meta = buildList {
                    episode.runtimeMinutes?.let { add("${it}m") }
                    episode.airDate?.let { add(it) }
                }.joinToString(" • ")

                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MatineeColors.AntiqueGoldBright
                    )
                }

                if (episode.overview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = episode.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MatineeColors.TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
