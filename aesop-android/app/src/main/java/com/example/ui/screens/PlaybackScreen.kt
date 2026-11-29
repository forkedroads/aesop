package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AgeBand
import com.example.model.LocalStoryEntry
import com.example.model.PlaybackSpeed
import com.example.model.RoutingStage
import com.example.model.StoryAccent
import com.example.model.StoryStatus
import com.example.model.StoryTone
import com.example.playback.AudioPlaybackState
import com.example.ui.components.RoutingBadge
import com.example.ui.components.StepProgressPill
import com.example.ui.components.formatMillis

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackScreen(
    entry: LocalStoryEntry?,
    audioState: AudioPlaybackState,
    routingStage: RoutingStage,
    sessionPhotoUris: List<Uri>,
    statusMessage: String?,
    onDismissStatusMessage: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onReplay: () -> Unit,
    onStop: () -> Unit,
    onSeekTo: (Int) -> Unit,
    onSkipBy: (Int) -> Unit,
    onChangeSpeed: (PlaybackSpeed) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onNarrateAgain: () -> Unit,
    onDeleteStory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPrivacyReceipt by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (entry == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val record = entry.record
    val status = StoryStatus.fromWire(record.status)
    val chapters = record.chapters.ifEmpty {
        record.body.split("\n\n").filter { it.isNotBlank() }.take(5)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("playback_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to library"
                        )
                    }
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("playback_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = "Back to Home"
                        )
                    }
                }
                StepProgressPill(step = 6, title = "Dream Room")
                IconButton(
                    onClick = { showPrivacyReceipt = true },
                    modifier = Modifier.testTag("privacy_receipt_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = stringResource(R.string.privacy_receipt),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoutingBadge(stage = routingStage)
                    Text(
                        text = "${AgeBand.fromWire(record.ageBand).label} • ${StoryTone.fromWire(record.tone).label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (record.summary.isNotBlank()) {
                    Text(
                        text = record.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissStatusMessage) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        if (chapters.isNotEmpty()) {
            item {
                val pagerState = rememberPagerState(pageCount = { chapters.size })
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(end = 24.dp),
                        pageSpacing = 12.dp
                    ) { page ->
                        val localPhoto = sessionPhotoUris.getOrNull(page)
                        ChapterCarouselCard(
                            chapterNumber = page + 1,
                            totalChapters = chapters.size,
                            excerpt = chapters[page],
                            placeLabel = record.placeNames.getOrNull(page),
                            localPhotoUri = localPhoto
                        )
                    }
                    Text(
                        text = "Chapter ${pagerState.currentPage + 1} of ${chapters.size} • Swipe to browse",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bedtime Audio",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${record.voice} • ${StoryAccent.fromWire(record.accent).label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (entry.hasLocalAudio && audioState.isReady) {
                        val duration = audioState.durationMs.coerceAtLeast(1)
                        Slider(
                            value = audioState.positionMs.toFloat().coerceIn(0f, duration.toFloat()),
                            onValueChange = { onSeekTo(it.toInt()) },
                            valueRange = 0f..duration.toFloat(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("audio_scrubber")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatMillis(audioState.positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatMillis(audioState.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onReplay,
                                modifier = Modifier.testTag("audio_replay_button")
                            ) {
                                Icon(Icons.Filled.Replay, contentDescription = "Replay")
                            }

                            IconButton(
                                onClick = { onSkipBy(-15_000) },
                                modifier = Modifier.testTag("audio_rewind_15s_button")
                            ) {
                                Icon(Icons.Filled.Replay10, contentDescription = "Back 15 seconds")
                            }

                            FilledIconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag("audio_play_pause_button"),
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = if (audioState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (audioState.isPlaying) "Pause" else "Play",
                                    modifier = Modifier.size(34.dp)
                                )
                            }

                            IconButton(
                                onClick = { onSkipBy(15_000) },
                                modifier = Modifier.testTag("audio_forward_15s_button")
                            ) {
                                Icon(Icons.Filled.Forward10, contentDescription = "Forward 15 seconds")
                            }

                            IconButton(
                                onClick = onStop,
                                modifier = Modifier.testTag("audio_stop_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = "Stop")
                            }
                        }

                        HorizontalDivider()

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PlaybackSpeed.entries.forEach { speed ->
                                FilterChip(
                                    selected = audioState.speed == speed,
                                    onClick = { onChangeSpeed(speed) },
                                    label = { Text(speed.label) },
                                    modifier = Modifier.testTag("speed_${speed.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bedtime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (audioState.sleepTimerMinutesRemaining != null) {
                                    "Sleep timer: ${audioState.sleepTimerMinutesRemaining} min remaining"
                                } else {
                                    "Sleep timer"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf<Int?>(null, 10, 15, 30).forEach { mins ->
                                FilterChip(
                                    selected = (mins == null && audioState.sleepTimerMinutesRemaining == null) ||
                                        (mins != null && audioState.sleepTimerMinutesRemaining == mins),
                                    onClick = { onSetSleepTimer(mins) },
                                    label = { Text(if (mins == null) "Off" else "${mins}m") },
                                    modifier = Modifier.testTag("sleep_timer_${mins ?: "off"}")
                                )
                            }
                        }
                    } else if (status == StoryStatus.FAILED) {
                        Text(
                            text = "Audio narration did not finish. You can read the story below or narrate again.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = onNarrateAgain,
                            modifier = Modifier.testTag("retry_failed_narration_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.narrate_again))
                        }
                    } else {
                        LaunchedEffect(entry.hasLocalAudio, status) {
                            if (!entry.hasLocalAudio && status == StoryStatus.TEXT_READY) {
                                onNarrateAgain()
                            }
                        }
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Syncing or generating narration audio...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNarrateAgain,
                            modifier = Modifier.testTag("generate_audio_now_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate Audio Now")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Read-Along Story",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = record.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("back_to_home_button")
                ) {
                    Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Back to Home")
                }

                FilledTonalButton(
                    onClick = { showPrivacyReceipt = true },
                    modifier = Modifier.testTag("privacy_receipt_button")
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.privacy_receipt))
                }

                OutlinedButton(
                    onClick = onNarrateAgain,
                    modifier = Modifier.testTag("narrate_again_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.narrate_again))
                }

                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.testTag("playback_delete_button")
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.delete_story),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (showPrivacyReceipt) {
        AlertDialog(
            onDismissRequest = { showPrivacyReceipt = false },
            title = { Text("Privacy Receipt") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Google Maps Place Grounding: " +
                            if (record.mapsGroundingUsed) "Used for coarse place context" else "Not used (place names only)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    HorizontalDivider()
                    Text("Sent to cloud (Parent Approved):", style = MaterialTheme.typography.titleSmall)
                    val sent = record.sentItems.ifEmpty {
                        record.approvedDescriptions.mapIndexed { i, d -> "Scene ${i + 1}: $d" }
                    }
                    sent.forEach { item ->
                        Text("• $item", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    Text(
                        text = "Never Left Your Phone:",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    val neverSent = record.neverSentItems.ifEmpty {
                        listOf("Original photos", "Exact GPS coordinates", "Exact timestamps", "Scrubbed personal info")
                    }
                    neverSent.forEach { item ->
                        Text("• $item", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyReceipt = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Story?") },
            text = { Text("Delete \"${record.title}\" and its saved narration audio?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteStory()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ChapterCarouselCard(
    chapterNumber: Int,
    totalChapters: Int,
    excerpt: String,
    placeLabel: String?,
    localPhotoUri: Uri?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (localPhotoUri != null) 220.dp else 160.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (localPhotoUri != null) {
                AsyncImage(
                    model = localPhotoUri,
                    contentDescription = "Chapter $chapterNumber photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(118.dp)
                        .clip(MaterialTheme.shapes.large)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                        )
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val suffix = if (!placeLabel.isNullOrBlank() && !placeLabel.equals("unknown", true)) {
                        " • $placeLabel"
                    } else {
                        ""
                    }
                    Text(
                        text = "Chapter $chapterNumber of $totalChapters$suffix",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = excerpt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
