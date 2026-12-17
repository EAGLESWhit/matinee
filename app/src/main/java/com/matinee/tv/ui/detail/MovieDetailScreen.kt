package com.matinee.tv.ui.detail

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.TmdbImageUtils
import com.matinee.tv.ui.components.EmptyStateView
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.RatingBadgeRow
import com.matinee.tv.ui.components.StarRatingDialog
import com.matinee.tv.ui.components.StreamSearchDialogs
import com.matinee.tv.ui.components.StreamSearchUiState
import com.matinee.tv.ui.theme.MatineeColors

@Composable
fun MovieDetailScreen(
    uiState: MovieDetailUiState,
    streamSearchState: StreamSearchUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onSaveRating: (Double) -> Unit,
    onClearRating: () -> Unit,
    onPlayClick: () -> Unit,
    onChooseSourceClick: () -> Unit,
    onSelectStream: (EasynewsStream) -> Unit,
    onStartPlayback: (EasynewsSearchTarget, EasynewsStream) -> Unit,
    onRetryStreamSearch: () -> Unit,
    onDismissStreamSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            uiState.movie == null -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmptyStateView(
                        title = "Movie Unavailable",
                        message = uiState.errorMessage ?: "Could not load movie details."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MatineeButton(text = "Try Again", onClick = onRetry, isPrimary = true)
                        MatineeButton(text = "Back", onClick = onBack, isPrimary = false)
                    }
                }
            }
            else -> {
                val movie = uiState.movie
                val backdropUrl = TmdbImageUtils.backdropUrl(movie.backdropPath ?: movie.posterPath)
                if (backdropUrl != null) {
                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = movie.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                // Cinematic dark obsidian scrims
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.97f),
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.82f),
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    MatineeColors.ObsidianBackground.copy(alpha = 0.95f)
                                )
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 48.dp, vertical = 36.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center
                    ) {
                        MatineeButton(
                            text = "Back",
                            leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                            onClick = onBack,
                            isPrimary = false
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Text(
                            text = movie.title,
                            style = MaterialTheme.typography.displayLarge,
                            color = MatineeColors.TextPrimary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val metaParts = buildList {
                            movie.releaseYear?.let { add(it) }
                            movie.runtimeMinutes?.let { mins ->
                                val h = mins / 60
                                val m = mins % 60
                                add(if (h > 0) "${h}h ${m}m" else "${m}m")
                            }
                            if (movie.genres.isNotEmpty()) {
                                add(movie.genres.take(3).joinToString(" • "))
                            }
                        }
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString("   •   "),
                                style = MaterialTheme.typography.titleMedium,
                                color = MatineeColors.TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        RatingBadgeRow(
                            tmdbScore = movie.voteAverage,
                            externalRatings = uiState.externalRatings,
                            mattScore = uiState.mattScore,
                            userRating = uiState.userRating,
                            isWatched = uiState.isWatched
                        )

                        if (movie.overview.isNotBlank()) {
                            Spacer(modifier = Modifier.height(18.dp))
                            Text(
                                text = movie.overview,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MatineeColors.TextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(26.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val playLabel = if (uiState.resumeProgressPercent != null) {
                                "Resume (${uiState.resumeProgressPercent.toInt()}%)"
                            } else {
                                "Play"
                            }
                            MatineeButton(
                                text = playLabel,
                                onClick = onPlayClick,
                                isPrimary = true
                            )
                            MatineeButton(
                                text = "Choose Source",
                                onClick = onChooseSourceClick,
                                isPrimary = false
                            )
                            MatineeButton(
                                text = if (uiState.isInWatchlist) "✓ In My List" else "+ My List",
                                onClick = onToggleWatchlist,
                                isPrimary = false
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

                    Spacer(modifier = Modifier.width(36.dp))

                    val posterUrl = TmdbImageUtils.posterUrl(movie.posterPath, size = "w500")
                    if (posterUrl != null) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = movie.title,
                            modifier = Modifier
                                .width(240.dp)
                                .height(360.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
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
                        title = movie.title,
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
