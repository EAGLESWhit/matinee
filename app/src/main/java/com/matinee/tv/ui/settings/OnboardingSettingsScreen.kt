package com.matinee.tv.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.matinee.tv.BuildConfig
import com.matinee.tv.R
import com.matinee.tv.ui.components.MatineeButton
import com.matinee.tv.ui.components.MatineeTextField
import com.matinee.tv.ui.components.MatineeToggleRow
import com.matinee.tv.ui.theme.MatineeColors

@Composable
fun OnboardingSettingsScreen(
    uiState: SettingsUiState,
    isOnboardingMode: Boolean,
    onTestAndSaveEasynews: (username: String, password: String) -> Unit,
    onDisconnectEasynews: () -> Unit,
    onStartTraktFlow: () -> Unit,
    onCancelTraktFlow: () -> Unit,
    onDisconnectTrakt: () -> Unit,
    onToggleAutoEnglishAudio: (Boolean) -> Unit,
    onToggleSubtitlesOff: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MatineeColors.ObsidianBackground)
            .verticalScroll(scrollState)
            .padding(horizontal = 48.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Branded Matinee Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.matinee_logo_full),
                    contentDescription = "Matinee Logo",
                    modifier = Modifier.size(if (isOnboardingMode) 92.dp else 68.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(modifier = Modifier.width(20.dp))
                Column {
                    Text(
                        text = if (isOnboardingMode) "Welcome to Matinee" else "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MatineeColors.TextPrimary
                    )
                    Text(
                        text = if (isOnboardingMode) {
                            "Sign in with your Easynews account to start streaming."
                        } else {
                            "Manage your Easynews account, Trakt sync, and playback defaults."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MatineeColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // Section 1: Easynews Account
        SettingsCard(
            title = "Easynews Account",
            subtitle = "Required for streaming movies and TV shows from members.easynews.com"
        ) {
            if (uiState.isEasynewsConnected && !isOnboardingMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Connected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MatineeColors.StatusSuccess
                        )
                        if (!uiState.easynewsUsername.isNullOrBlank()) {
                            Text(
                                text = "Signed in as ${uiState.easynewsUsername}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MatineeColors.TextSecondary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    MatineeButton(
                        text = "Log Out",
                        onClick = onDisconnectEasynews,
                        isPrimary = false
                    )
                }
            } else {
                var username by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    MatineeTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "Easynews Username",
                        placeholder = "Enter username",
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(1f)
                    )
                    MatineeTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Easynews Password",
                        placeholder = "Enter password",
                        isPassword = true,
                        imeAction = ImeAction.Done,
                        onImeAction = { onTestAndSaveEasynews(username, password) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    MatineeButton(
                        text = if (uiState.isTestingEasynews) "Verifying…" else "Test & Save Login",
                        onClick = { onTestAndSaveEasynews(username, password) },
                        isPrimary = true,
                        enabled = !uiState.isTestingEasynews
                    )

                    uiState.easynewsMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.isEasynewsError) {
                                MatineeColors.StatusError
                            } else {
                                MatineeColors.StatusSuccess
                            }
                        )
                    }
                }
            }
        }

        // Section 2: Optional Trakt.tv Sync
        SettingsCard(
            title = "Sync Watch History, My List & Ratings Across TVs",
            subtitle = "Optional — Connect your Trakt.tv account so progress and lists stay synced on all your TVs."
        ) {
            if (uiState.isTraktConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Trakt.tv Connected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MatineeColors.StatusSuccess
                        )
                        Text(
                            text = "Watch history, watchlist, and ratings sync automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MatineeColors.TextSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    MatineeButton(
                        text = if (uiState.isDisconnectingTrakt) "Disconnecting…" else "Disconnect Trakt",
                        onClick = onDisconnectTrakt,
                        isPrimary = false,
                        enabled = !uiState.isDisconnectingTrakt
                    )
                }
            } else {
                when (val flowState = uiState.traktFlowState) {
                    TraktDeviceFlowState.Idle -> {
                        MatineeButton(
                            text = "Connect Trakt.tv",
                            onClick = onStartTraktFlow,
                            isPrimary = false
                        )
                    }

                    TraktDeviceFlowState.RequestingCode -> {
                        Text(
                            text = "Requesting activation code from Trakt…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MatineeColors.AntiqueGoldBright
                        )
                    }

                    is TraktDeviceFlowState.WaitingForUser -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MatineeColors.ObsidianBackground)
                                .border(
                                    1.dp,
                                    MatineeColors.AntiqueGoldMuted,
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "On your phone or computer, visit:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MatineeColors.TextSecondary
                            )
                            Text(
                                text = flowState.verificationUrl,
                                style = MaterialTheme.typography.titleLarge,
                                color = MatineeColors.TextPrimary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Enter this code:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MatineeColors.TextSecondary
                            )
                            Text(
                                text = flowState.userCode,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 6.sp
                                ),
                                color = MatineeColors.AntiqueGoldBright,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                            Text(
                                text = "Waiting for approval… (${flowState.secondsRemaining}s remaining)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MatineeColors.TextMuted
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            MatineeButton(
                                text = "Cancel",
                                onClick = onCancelTraktFlow,
                                isPrimary = false
                            )
                        }
                    }

                    is TraktDeviceFlowState.Error -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = flowState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MatineeColors.StatusError
                            )
                            MatineeButton(
                                text = "Try Again",
                                onClick = onStartTraktFlow,
                                isPrimary = false
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Playback Preferences
        SettingsCard(
            title = "Playback Preferences",
            subtitle = "Defaults applied automatically when starting a movie or episode."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MatineeToggleRow(
                    title = "Auto-Select English Audio",
                    subtitle = "Automatically choose the English audio track when multiple languages are available.",
                    checked = uiState.preferences.autoSelectEnglishAudio,
                    onToggle = onToggleAutoEnglishAudio
                )
                MatineeToggleRow(
                    title = "Subtitles Off by Default",
                    subtitle = "Keep embedded subtitles turned off at playback start (you can toggle them anytime in the player).",
                    checked = uiState.preferences.subtitlesOffByDefault,
                    onToggle = onToggleSubtitlesOff
                )
            }
        }

        // Section 4: App Info
        SettingsCard(
            title = "About Matinee",
            subtitle = "Version, updates, and curated Letterboxd profile integration."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MatineeColors.TextPrimary
                    )
                    val letterboxdText = when {
                        uiState.isResolvingLetterboxd -> "Resolving Letterboxd profile…"
                        !uiState.resolvedLetterboxdUsername.isNullOrBlank() ->
                            "Letterboxd Profile: @${uiState.resolvedLetterboxdUsername}"
                        else -> "Letterboxd Profile: ${uiState.preferences.letterboxdProfileUrl}"
                    }
                    Text(
                        text = letterboxdText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MatineeColors.AntiqueGold
                    )
                    uiState.updateStatusMessage?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MatineeColors.TextSecondary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                MatineeButton(
                    text = "Check for Updates",
                    onClick = onCheckForUpdates,
                    isPrimary = false
                )
            }
        }

        // Attribution Footer (TMDB)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_tmdb_badge),
                contentDescription = "TMDB Logo",
                modifier = Modifier.height(28.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = stringResource(id = R.string.tmdb_attribution),
                style = MaterialTheme.typography.bodyMedium,
                color = MatineeColors.TextMuted
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MatineeColors.SlateCard)
            .border(BorderStroke(1.dp, MatineeColors.HairlineBorder), RoundedCornerShape(12.dp))
            .padding(24.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MatineeColors.TextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MatineeColors.TextSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}
