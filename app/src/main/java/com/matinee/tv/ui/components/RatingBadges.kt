package com.matinee.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.matinee.tv.data.model.ExternalRatings
import com.matinee.tv.ui.theme.MatineeColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingBadgeRow(
    tmdbScore: Double?,
    externalRatings: ExternalRatings?,
    mattScore: Double?,
    userRating: Double?,
    isWatched: Boolean,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (tmdbScore != null && tmdbScore > 0.0) {
            RatingPill(
                text = String.format(Locale.US, "TMDB %.1f", tmdbScore),
                containerColor = MatineeColors.SlateCard,
                borderColor = MatineeColors.HairlineBorder,
                textColor = MatineeColors.TextPrimary
            )
        }
        externalRatings?.rtCritic?.let { critic ->
            RatingPill(
                text = "RT $critic%",
                containerColor = MatineeColors.SlateCard,
                borderColor = MatineeColors.HairlineBorder,
                textColor = MatineeColors.TextPrimary
            )
        }
        externalRatings?.rtAudience?.let { audience ->
            RatingPill(
                text = "Audience $audience%",
                containerColor = MatineeColors.SlateCard,
                borderColor = MatineeColors.HairlineBorder,
                textColor = MatineeColors.TextPrimary
            )
        }
        externalRatings?.letterboxdCommunity?.let { lb ->
            RatingPill(
                text = String.format(Locale.US, "Letterboxd %.1f / 5", lb),
                containerColor = MatineeColors.SlateCard,
                borderColor = MatineeColors.HairlineBorder,
                textColor = MatineeColors.TextPrimary
            )
        }
        if (mattScore != null) {
            RatingPill(
                text = String.format(Locale.US, "Matt’s Score: %.1f★", mattScore),
                containerColor = MatineeColors.AntiqueGold.copy(alpha = 0.14f),
                borderColor = MatineeColors.AntiqueGold,
                textColor = MatineeColors.AntiqueGoldBright
            )
        }
        if (userRating != null) {
            RatingPill(
                text = String.format(Locale.US, "You: %.1f★", userRating),
                containerColor = MatineeColors.SlateElevated,
                borderColor = MatineeColors.AntiqueGoldMuted,
                textColor = MatineeColors.AntiqueGoldBright
            )
        }
        if (isWatched) {
            RatingPill(
                text = "✓ Watched",
                containerColor = MatineeColors.StatusSuccessBg,
                borderColor = MatineeColors.StatusSuccess.copy(alpha = 0.5f),
                textColor = MatineeColors.StatusSuccess
            )
        }
    }
}

@Composable
fun RatingPill(
    text: String,
    containerColor: Color,
    borderColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        )
    }
}
