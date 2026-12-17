package com.matinee.tv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.matinee.tv.R
import com.matinee.tv.data.updater.UpdateDialogState
import com.matinee.tv.data.updater.UpdateManifest
import com.matinee.tv.ui.theme.MatineeColors
import java.util.Locale

@Composable
fun AppUpdateDialog(
    state: UpdateDialogState,
    onUpdateNow: (UpdateManifest) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is UpdateDialogState.Hidden) return

    val isDownloading = state is UpdateDialogState.Downloading

    Dialog(
        onDismissRequest = {
            if (isDownloading) onCancelDownload() else onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 480.dp, max = 600.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MatineeColors.SlateCard)
                .border(1.5.dp, MatineeColors.HairlineBorder, RoundedCornerShape(16.dp))
                .padding(28.dp)
        ) {
            when (state) {
                is UpdateDialogState.Available -> {
                    val primaryFocus = remember { FocusRequester() }
                    LaunchedEffect(state.manifest.versionCode) {
                        primaryFocus.requestFocus()
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.matinee_projector),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = "Update Available (${state.manifest.displayVersion})",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MatineeColors.TextPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (state.manifest.releaseNotes.isNotBlank()) {
                            Text(
                                text = state.manifest.releaseNotes.trim(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MatineeColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Text(
                            text = "Press OK to Update",
                            style = MaterialTheme.typography.titleMedium,
                            color = MatineeColors.AntiqueGoldBright
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MatineeButton(
                                text = "Update Now",
                                onClick = { onUpdateNow(state.manifest) },
                                isPrimary = true,
                                modifier = Modifier.focusRequester(primaryFocus)
                            )
                            MatineeButton(
                                text = "Later",
                                onClick = onDismiss,
                                isPrimary = false
                            )
                        }
                    }
                }

                is UpdateDialogState.Downloading -> {
                    val cancelFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        cancelFocus.requestFocus()
                    }

                    Column {
                        Text(
                            text = "Downloading Matinee ${state.manifest.displayVersion}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MatineeColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = formatDownloadProgress(state.downloadedBytes, state.totalBytes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MatineeColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(18.dp))

                        // High-contrast antique-gold progress bar
                        val fraction = state.progress ?: 0.25f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MatineeColors.ObsidianSurface)
                                .border(1.dp, MatineeColors.HairlineBorder, RoundedCornerShape(5.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(MatineeColors.AntiqueGold)
                            )
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        MatineeButton(
                            text = "Cancel",
                            onClick = onCancelDownload,
                            isPrimary = false,
                            modifier = Modifier.focusRequester(cancelFocus)
                        )
                    }
                }

                is UpdateDialogState.Error -> {
                    val retryFocus = remember { FocusRequester() }
                    LaunchedEffect(state.message) {
                        retryFocus.requestFocus()
                    }

                    Column {
                        Text(
                            text = "Update Couldn't Complete",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MatineeColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MatineeColors.StatusError
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MatineeButton(
                                text = "Try Again",
                                onClick = { onUpdateNow(state.manifest) },
                                isPrimary = true,
                                modifier = Modifier.focusRequester(retryFocus)
                            )
                            MatineeButton(
                                text = "Later",
                                onClick = onDismiss,
                                isPrimary = false
                            )
                        }
                    }
                }

                UpdateDialogState.Hidden -> Unit
            }
        }
    }
}

private fun formatDownloadProgress(downloadedBytes: Long, totalBytes: Long): String {
    val downloadedMb = downloadedBytes / (1024.0 * 1024.0)
    return if (totalBytes > 0L) {
        val totalMb = totalBytes / (1024.0 * 1024.0)
        val percent = ((downloadedBytes * 100L) / totalBytes).coerceIn(0L, 100L)
        String.format(Locale.US, "%.1f MB / %.1f MB (%d%%)", downloadedMb, totalMb, percent)
    } else if (downloadedBytes > 0L) {
        String.format(Locale.US, "%.1f MB downloaded…", downloadedMb)
    } else {
        "Starting download…"
    }
}
