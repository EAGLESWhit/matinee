package com.matinee.tv.ui.home

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.matinee.tv.R
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.MediaItem
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.data.model.TmdbImageUtils
import com.matinee.tv.ui.components.EmptyStateView
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.PosterCard
import com.matinee.tv.ui.components.RatingPill
import com.matinee.tv.ui.components.SectionHeader
import com.matinee.tv.ui.components.StreamSearchDialogs
import com.matinee.tv.ui.components.StreamSearchUiState
import com.matinee.tv.ui.theme.MatineeColors
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    streamSearchState: StreamSearchUiState,
    onRetry: () -> Unit,
    onToggleHeroWatchlist: () -> Unit,
    onPlayHeroClick: () -> Unit,
    onChooseHeroSourceClick: () -> Unit,
    onSelectStream: (EasynewsStream) -> Unit,
    onStartPlayback: (EasynewsSearchTarget, EasynewsStream) -> Unit,
    onRetryStreamSearch: () -> Unit,
    onDismissStreamSearch: () -> Unit,
    onOpenMedia: (MediaType, Int) -> Unit,
    modifier: Modifier = Modifier
) {

    if (uiState.isLoading && uiState.heroItem == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MatineeColors.ObsidianBackground),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(id = R.drawable.matinee_projector),
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator(
                    color = MatineeColors.AntiqueGold,
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Loading tonight's picks...",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MatineeColors.TextSecondary
                )
            }
        }
        return
    }

    if (uiState.errorMessage != null && uiState.heroItem == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MatineeColors.ObsidianBackground),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            EmptyStateView(
                title = "Catalog Unavailable",
                message = uiState.errorMessage
            )
            MatineeButton(
                text = "Try Again",
                onClick = onRetry,
                isPrimary = true
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MatineeColors.ObsidianBackground),
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        uiState.heroItem?.let { hero ->
            item(key = "hero") {
                HomeHeroBanner(
                    item = hero,
                    isInWatchlist = uiState.isHeroInWatchlist,
                    onPlay = onPlayHeroClick,
                    onChooseSource = onChooseHeroSourceClick,
                    onToggleWatchlist = onToggleHeroWatchlist,
                    onDetails = { onOpenMedia(hero.mediaType, hero.id) }
                )
            }
        }

        if (uiState.continueWatching.isNotEmpty()) {
            item(key = "continue_watching") {
                MediaCarouselRow(
                    title = "Continue Watching",
                    items = uiState.continueWatching,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.newOnDigital.isNotEmpty()) {
            item(key = "new_on_digital") {
                MediaCarouselRow(
                    title = "New on Digital",
                    items = uiState.feed.newOnDigital,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.mattRecentReviews.isNotEmpty()) {
            item(key = "matts_reviews") {
                MediaCarouselRow(
                    title = "Matt’s Most Recently Reviewed",
                    items = uiState.mattRecentReviews,
                    showProjectorIcon = true,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.trendingMovies.isNotEmpty()) {
            item(key = "trending_movies") {
                MediaCarouselRow(
                    title = "Trending Movies This Week",
                    items = uiState.feed.trendingMovies,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.trendingTv.isNotEmpty()) {
            item(key = "trending_tv") {
                MediaCarouselRow(
                    title = "Trending TV Shows This Week",
                    items = uiState.feed.trendingTv,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.newEpisodesOnAir.isNotEmpty()) {
            item(key = "new_episodes") {
                MediaCarouselRow(
                    title = "New Episodes / On The Air",
                    items = uiState.feed.newEpisodesOnAir,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.popularMovies.isNotEmpty()) {
            item(key = "popular_movies") {
                MediaCarouselRow(
                    title = "Most Popular Movies",
                    items = uiState.feed.popularMovies,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.popularTv.isNotEmpty()) {
            item(key = "popular_tv") {
                MediaCarouselRow(
                    title = "Most Popular TV Shows",
                    items = uiState.feed.popularTv,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.topRatedMovies.isNotEmpty()) {
            item(key = "top_rated_movies") {
                MediaCarouselRow(
                    title = "Top Rated Movies",
                    items = uiState.feed.topRatedMovies,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.topRatedTv.isNotEmpty()) {
            item(key = "top_rated_tv") {
                MediaCarouselRow(
                    title = "Top Rated TV Shows",
                    items = uiState.feed.topRatedTv,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.netflixHighlights.isNotEmpty()) {
            item(key = "netflix") {
                MediaCarouselRow(
                    title = "Top on Netflix",
                    items = uiState.feed.netflixHighlights,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.primeVideoHighlights.isNotEmpty()) {
            item(key = "prime") {
                MediaCarouselRow(
                    title = "Popular on Prime Video",
                    items = uiState.feed.primeVideoHighlights,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
            }
        }

        if (uiState.feed.appleTvHighlights.isNotEmpty()) {
            item(key = "apple_tv") {
                MediaCarouselRow(
                    title = "Top on Apple TV+",
                    items = uiState.feed.appleTvHighlights,
                    onItemClick = { onOpenMedia(it.mediaType, it.id) }
                )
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
}

@Composable
private fun HomeHeroBanner(
    item: MediaItem,
    isInWatchlist: Boolean,
    onPlay: () -> Unit,
    onChooseSource: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDetails: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp)
            .height(360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MatineeColors.SlateCard)
    ) {
        val backdropUrl = TmdbImageUtils.backdropUrl(item.backdropPath ?: item.posterPath)
        if (backdropUrl != null) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        // Left & bottom midnight obsidian gradient scrims
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MatineeColors.ObsidianBackground.copy(alpha = 0.96f),
                            MatineeColors.ObsidianBackground.copy(alpha = 0.72f),
                            Color.Transparent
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
                            Color.Transparent,
                            MatineeColors.ObsidianBackground.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.62f)
                .padding(32.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RatingPill(
                    text = "FEATURED PICK",
                    containerColor = MatineeColors.AntiqueGold.copy(alpha = 0.16f),
                    borderColor = MatineeColors.AntiqueGold,
                    textColor = MatineeColors.AntiqueGoldBright
                )
                item.releaseYear?.let { year ->
                    Text(
                        text = year,
                        style = MaterialTheme.typography.labelLarge,
                        color = MatineeColors.TextSecondary
                    )
                }
                item.voteAverage?.let { score ->
                    Text(
                        text = String.format(Locale.US, "★ %.1f", score),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MatineeColors.AntiqueGoldBright
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.displayLarge,
                color = MatineeColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.overview.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = item.overview,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MatineeColors.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MatineeButton(
                    text = "Play",
                    onClick = onPlay,
                    isPrimary = true
                )
                MatineeButton(
                    text = "Choose Source",
                    onClick = onChooseSource,
                    isPrimary = false
                )
                MatineeButton(
                    text = if (isInWatchlist) "✓ In My List" else "+ My List",
                    onClick = onToggleWatchlist,
                    isPrimary = false
                )
                MatineeButton(
                    text = "Details",
                    onClick = onDetails,
                    isPrimary = false
                )
            }
        }
    }
}

@Composable
private fun MediaCarouselRow(
    title: String,
    items: List<MediaItem>,
    showProjectorIcon: Boolean = false,
    onItemClick: (MediaItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            showProjectorIcon = showProjectorIcon,
            modifier = Modifier.padding(horizontal = 48.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(
                items = items,
                key = { "${it.mediaType.apiValue}:${it.id}" }
            ) { mediaItem ->
                PosterCard(
                    item = mediaItem,
                    onClick = { onItemClick(mediaItem) }
                )
            }
        }
    }
}
