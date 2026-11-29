package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.NanoAvailability
import com.example.model.LocalStoryEntry
import com.example.model.SessionMode
import com.example.model.StoryStatus
import com.example.model.StoryTone
import com.example.model.UiState
import com.example.ui.components.formatDurationSeconds

@Composable
fun HomeLibraryScreen(
    session: SessionMode,
    storiesState: UiState<List<LocalStoryEntry>>,
    nanoAvailability: NanoAvailability,
    isDownloadingNano: Boolean,
    migrationMessage: String?,
    onDismissMigrationMessage: () -> Unit,
    onMakeStory: () -> Unit,
    onOpenStory: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onRetryNarration: (String) -> Unit,
    onDownloadNano: () -> Unit,
    onRefreshNano: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onSignInFromGuest: () -> Unit,
    onSignOut: () -> Unit,
    onOpenDebugSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTitle by remember { mutableStateOf("") }

    val entries = (storiesState as? UiState.Success)?.data.orEmpty()
    val totalPhotos = entries.sumOf { it.record.photoCount }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val greetingName = when (session) {
                        is SessionMode.GoogleSignedIn ->
                            session.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() } ?: "Storyteller"
                        is SessionMode.Guest -> "Guest"
                        is SessionMode.Unauthenticated -> "Parent"
                    }
                    Text(
                        text = "Good evening, $greetingName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when (session) {
                            is SessionMode.GoogleSignedIn -> "Synced with ${session.email ?: "Google"}"
                            is SessionMode.Guest -> "Guest mode • Saved locally on this phone"
                            is SessionMode.Unauthenticated -> ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDebugSettings,
                        modifier = Modifier.testTag("debug_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Model and prompt settings"
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = if (session is SessionMode.Guest) "Switch account" else "Sign out"
                        )
                    }
                }
            }
        }

        if (!migrationMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = migrationMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissMigrationMessage) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        if (session is SessionMode.Guest) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync across devices",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Sign in with Google to pull cloud stories & audio onto this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        FilledTonalButton(
                            onClick = onSignInFromGuest,
                            modifier = Modifier.testTag("guest_upgrade_google_button")
                        ) {
                            Text("Sign In")
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Create Tonight's Tale",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.make_a_story_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Button(
                        onClick = onMakeStory,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("make_story_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.make_a_story),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatChipCard(
                    label = "Stories Created",
                    value = entries.size.toString(),
                    modifier = Modifier.weight(1f)
                )
                StatChipCard(
                    label = "Photos Treasured",
                    value = totalPhotos.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            NanoStatusCard(
                availability = nanoAvailability,
                isDownloading = isDownloadingNano,
                onDownload = onDownloadNano,
                onRefresh = onRefreshNano,
                onOpenDiagnostics = onOpenDiagnostics
            )
        }

        item {
            Text(
                text = "Saved Bedtime Stories",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (storiesState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = storiesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (storiesState.data.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "No stories yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap Make a Story above to pick 3–5 photos and create your first narrated bedtime story.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(storiesState.data, key = { it.record.id }) { entry ->
                        StoryLibraryCard(
                            entry = entry,
                            onListen = { onOpenStory(entry.record.id) },
                            onRetryNarration = { onRetryNarration(entry.record.id) },
                            onDelete = {
                                pendingDeleteId = entry.record.id
                                pendingDeleteTitle = entry.record.title
                            }
                        )
                    }
                }
            }
        }
    }

    if (pendingDeleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Delete Story?") },
            text = {
                Text("Remove \"$pendingDeleteTitle\" and its audio file from this device${if (session is SessionMode.GoogleSignedIn) " and your cloud account" else ""}?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId?.let(onDeleteStory)
                        pendingDeleteId = null
                    },
                    modifier = Modifier.testTag("confirm_delete_story_button")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StatChipCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NanoStatusCard(
    availability: NanoAvailability,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val (icon, tint, title, subtitle) = when (availability) {
                    is NanoAvailability.Ready -> Quad(
                        Icons.Filled.CheckCircle,
                        MaterialTheme.colorScheme.tertiary,
                        "Gemini Nano ready on-device",
                        "Photo understanding runs strictly offline on this phone."
                    )
                    is NanoAvailability.Downloadable -> Quad(
                        Icons.Filled.CloudDownload,
                        MaterialTheme.colorScheme.primary,
                        "Gemini Nano available to download",
                        "Download the on-device vision model so photos stay 100% local."
                    )
                    is NanoAvailability.Downloading -> Quad(
                        Icons.Filled.CloudDownload,
                        MaterialTheme.colorScheme.primary,
                        "Downloading Gemini Nano...",
                        if (availability.totalBytes != null && availability.totalBytes > 0L) {
                            "${(availability.bytesDownloaded * 100 / availability.totalBytes)}% complete"
                        } else {
                            "Preparing on-device model via AICore"
                        }
                    )
                    is NanoAvailability.Unavailable -> Quad(
                        Icons.Filled.Warning,
                        MaterialTheme.colorScheme.secondary,
                        "On-device Gemini Nano unavailable",
                        "${availability.reason} You can still type scene descriptions manually."
                    )
                }

                Icon(imageVector = icon, contentDescription = null, tint = tint)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh Gemini Nano status"
                    )
                }
            }

            if (isDownloading || availability is NanoAvailability.Downloading) {
                val dl = availability as? NanoAvailability.Downloading
                if (dl?.totalBytes != null && dl.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { (dl.bytesDownloaded.toFloat() / dl.totalBytes.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (availability is NanoAvailability.Downloadable && !isDownloading) {
                    OutlinedButton(
                        onClick = onDownload,
                        modifier = Modifier.testTag("download_nano_button")
                    ) {
                        Text("Download On-Device Model")
                    }
                }
                TextButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.testTag("home_nano_diagnostics_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.BugReport,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Diagnostics")
                }
            }
        }
    }
}

@Composable
private fun StoryLibraryCard(
    entry: LocalStoryEntry,
    onListen: () -> Unit,
    onRetryNarration: () -> Unit,
    onDelete: () -> Unit
) {
    val record = entry.record
    val status = StoryStatus.fromWire(record.status)
    val toneLabel = StoryTone.fromWire(record.tone).label

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onListen)
            .testTag("story_card_${record.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = record.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (record.summary.isNotBlank()) {
                        Text(
                            text = record.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_story_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete story",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = when (status) {
                        StoryStatus.READY -> MaterialTheme.colorScheme.tertiaryContainer
                        StoryStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = if (entry.hasLocalAudio) {
                            "Ready Offline • ${formatDurationSeconds(record.durationSeconds)}"
                        } else {
                            status.badgeLabel
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (status) {
                            StoryStatus.READY -> MaterialTheme.colorScheme.onTertiaryContainer
                            StoryStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "${record.photoCount} photos • $toneLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onListen,
                    modifier = Modifier.testTag("listen_story_${record.id}")
                ) {
                    Icon(
                        imageVector = if (entry.hasLocalAudio) Icons.Filled.PlayArrow else Icons.Filled.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (entry.hasLocalAudio) "Listen" else "Read / Open")
                }

                if (!entry.hasLocalAudio) {
                    OutlinedButton(
                        onClick = onRetryNarration,
                        modifier = Modifier.testTag("retry_narration_${record.id}")
                    ) {
                        Text(if (status == StoryStatus.FAILED) "Retry Audio" else "Refresh Audio")
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
