package com.matinee.tv.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.matinee.tv.R
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.SourceResolutionFilter
import com.matinee.tv.ui.theme.MatineeColors
import java.util.Locale

private val STAR_STEPS = listOf(0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0, 4.5, 5.0)

@Composable
fun StarRatingDialog(
    title: String,
    currentRating: Double?,
    onSaveRating: (Double) -> Unit,
    onClearRating: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStars by remember(currentRating) {
        mutableDoubleStateOf(currentRating ?: 4.0)
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MatineeColors.SlateCard)
                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                .padding(28.dp)
        ) {
            Column {
                Text(
                    text = "Rate “$title”",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MatineeColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = String.format(Locale.US, "Selected: %.1f ★ (syncs to Trakt)", selectedStars),
                    style = MaterialTheme.typography.titleMedium,
                    color = MatineeColors.AntiqueGoldBright
                )
                Spacer(modifier = Modifier.height(20.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(STAR_STEPS) { step ->
                        val isSelected = step == selectedStars
                        Surface(
                            onClick = { selectedStars = step },
                            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (isSelected) MatineeColors.AntiqueGold else MatineeColors.ObsidianSurface,
                                focusedContainerColor = if (isSelected) MatineeColors.AntiqueGoldBright else MatineeColors.SlateElevated
                            ),
                            border = ClickableSurfaceDefaults.border(
                                border = Border(
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MatineeColors.AntiqueGoldBright else MatineeColors.HairlineBorder
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ),
                                focusedBorder = Border(
                                    border = BorderStroke(2.dp, MatineeColors.AntiqueGoldBright),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            )
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f★", step),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MatineeColors.ObsidianBackground else MatineeColors.TextPrimary
                                ),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MatineeButton(
                        text = "Save Rating",
                        onClick = {
                            onSaveRating(selectedStars)
                            onDismiss()
                        },
                        isPrimary = true
                    )
                    if (currentRating != null) {
                        MatineeButton(
                            text = "Clear Rating",
                            onClick = {
                                onClearRating()
                                onDismiss()
                            },
                            isPrimary = false
                        )
                    }
                    MatineeButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        isPrimary = false
                    )
                }
            }
        }
    }
}

@Composable
fun StreamSearchDialogs(
    state: StreamSearchUiState,
    onSelectStream: (EasynewsStream) -> Unit,
    onStartPlayback: (EasynewsSearchTarget, EasynewsStream) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val selectedStream = state.selectedStream
    val target = state.target
    if (selectedStream != null && target != null) {
        LaunchedEffect(selectedStream, target) {
            onStartPlayback(target, selectedStream)
            onDismiss()
        }
        return
    }

    if (state.isAutoPlayMode) {
        QuickPlaySearchDialog(
            title = state.displayTitle,
            subtitle = state.subtitle,
            isLoading = state.isLoading,
            errorMessage = state.errorMessage,
            onRetry = onRetry,
            onDismiss = onDismiss
        )
        return
    }

    ChooseSourceDialog(
        title = state.displayTitle,
        subtitle = state.subtitle,
        isLoading = state.isLoading,
        errorMessage = state.errorMessage,
        streams = state.streams,
        onSelectStream = onSelectStream,
        onRetry = onRetry,
        onDismiss = onDismiss
    )
}

@Composable
fun ChooseSourceDialog(
    title: String,
    subtitle: String? = null,
    isLoading: Boolean,
    errorMessage: String?,
    streams: List<EasynewsStream>,
    onSelectStream: (EasynewsStream) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val availableFilters = remember(streams) {
        SourceResolutionFilter.entries.filter { filter ->
            filter == SourceResolutionFilter.ALL || streams.any { filter.matches(it.resolutionTier) }
        }
    }
    var selectedFilter by remember(streams) { mutableStateOf(SourceResolutionFilter.ALL) }
    val activeFilter = if (selectedFilter in availableFilters) {
        selectedFilter
    } else {
        SourceResolutionFilter.ALL
    }
    val filteredStreams = remember(streams, activeFilter) {
        streams.filter { activeFilter.matches(it.resolutionTier) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 20.dp)
                .widthIn(max = 760.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MatineeColors.SlateCard)
                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                .padding(24.dp)
        ) {
            Column {
                Text(
                    text = "Choose Source",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MatineeColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(title.takeIf { it.isNotBlank() }, subtitle).joinToString(" • "),
                    style = MaterialTheme.typography.titleMedium,
                    color = MatineeColors.AntiqueGoldBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                when {
                    isLoading -> {
                        Spacer(modifier = Modifier.height(24.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MatineeColors.ObsidianSurface)
                                .border(1.dp, MatineeColors.HairlineBorder, RoundedCornerShape(10.dp))
                                .padding(vertical = 36.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(
                                    painter = painterResource(id = R.drawable.matinee_projector),
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                CircularProgressIndicator(
                                    color = MatineeColors.AntiqueGold,
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Searching Easynews for compatible streams...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MatineeColors.TextSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            MatineeButton(
                                text = "Cancel",
                                onClick = onDismiss,
                                isPrimary = false
                            )
                        }
                    }

                    errorMessage != null -> {
                        Spacer(modifier = Modifier.height(20.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MatineeColors.ObsidianSurface)
                                .border(1.dp, MatineeColors.HairlineBorder, RoundedCornerShape(10.dp))
                                .padding(20.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MatineeColors.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                        ) {
                            MatineeButton(text = "Try Again", onClick = onRetry, isPrimary = true)
                            MatineeButton(text = "Close", onClick = onDismiss, isPrimary = false)
                        }
                    }

                    streams.isEmpty() -> {
                        Spacer(modifier = Modifier.height(20.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MatineeColors.ObsidianSurface)
                                .border(1.dp, MatineeColors.HairlineBorder, RoundedCornerShape(10.dp))
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(
                                    painter = painterResource(id = R.drawable.matinee_projector),
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No compatible streams were found for this title.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MatineeColors.TextSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                        ) {
                            MatineeButton(text = "Try Again", onClick = onRetry, isPrimary = true)
                            MatineeButton(text = "Close", onClick = onDismiss, isPrimary = false)
                        }
                    }

                    else -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(availableFilters, key = { it.name }) { filter ->
                                val active = activeFilter == filter
                                Surface(
                                    onClick = { selectedFilter = filter },
                                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = if (active) MatineeColors.AntiqueGold else MatineeColors.ObsidianSurface,
                                        focusedContainerColor = if (active) MatineeColors.AntiqueGoldBright else MatineeColors.SlateElevated
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        border = Border(
                                            border = BorderStroke(
                                                1.dp,
                                                if (active) MatineeColors.AntiqueGoldBright else MatineeColors.HairlineBorder
                                            ),
                                            shape = RoundedCornerShape(8.dp)
                                        ),
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, MatineeColors.AntiqueGoldBright),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    )
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) MatineeColors.ObsidianBackground else MatineeColors.TextPrimary
                                        ),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 260.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = filteredStreams,
                                key = { _, stream -> stream.id }
                            ) { index, stream ->
                                StreamSourceRow(
                                    stream = stream,
                                    isBestMatch = index == 0 && activeFilter == SourceResolutionFilter.ALL,
                                    onClick = { onSelectStream(stream) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val countLabel = if (filteredStreams.size == 1) {
                                "1 compatible stream"
                            } else {
                                "${filteredStreams.size} compatible streams"
                            }
                            Text(
                                text = countLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MatineeColors.TextMuted
                            )
                            MatineeButton(
                                text = "Close",
                                onClick = onDismiss,
                                isPrimary = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamSourceRow(
    stream: EasynewsStream,
    isBestMatch: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MatineeColors.ObsidianSurface,
            focusedContainerColor = MatineeColors.SlateElevated
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(
                    1.dp,
                    if (isBestMatch) MatineeColors.AntiqueGoldMuted else MatineeColors.HairlineBorder
                ),
                shape = RoundedCornerShape(10.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, MatineeColors.AntiqueGold),
                shape = RoundedCornerShape(10.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stream.primaryLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MatineeColors.TextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isBestMatch) {
                    RatingPill(
                        text = "Best Match",
                        containerColor = MatineeColors.AntiqueGold.copy(alpha = 0.14f),
                        borderColor = MatineeColors.AntiqueGold,
                        textColor = MatineeColors.AntiqueGoldBright
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp)
            ) {
                stream.audioBadge?.let { audio ->
                    RatingPill(
                        text = audio,
                        containerColor = MatineeColors.SlateCard,
                        borderColor = MatineeColors.HairlineBorder,
                        textColor = MatineeColors.TextSecondary
                    )
                }
                stream.codecBadge?.let { codec ->
                    RatingPill(
                        text = codec,
                        containerColor = MatineeColors.SlateCard,
                        borderColor = MatineeColors.HairlineBorder,
                        textColor = MatineeColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPlaySearchDialog(
    title: String,
    subtitle: String?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MatineeColors.SlateCard)
                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                .padding(28.dp)
        ) {
            Column {
                Text(
                    text = if (isLoading) "Preparing Stream" else "No Stream Found",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MatineeColors.AntiqueGoldBright
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = listOfNotNull(title.takeIf { it.isNotBlank() }, subtitle).joinToString(" • "),
                    style = MaterialTheme.typography.titleMedium,
                    color = MatineeColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(18.dp))

                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MatineeColors.AntiqueGold,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "Finding the best compatible stream for this TV...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MatineeColors.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        MatineeButton(text = "Cancel", onClick = onDismiss, isPrimary = false)
                    }
                } else {
                    Text(
                        text = errorMessage ?: "No compatible streams were found on Easynews for this title.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MatineeColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                    ) {
                        MatineeButton(text = "Try Again", onClick = onRetry, isPrimary = true)
                        MatineeButton(text = "Close", onClick = onDismiss, isPrimary = false)
                    }
                }
            }
        }
    }
}
