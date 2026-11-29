package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ai.NanoAvailability
import com.example.model.DescriptionStatus
import com.example.model.PhotoDraft
import com.example.model.RoutingStage
import com.example.ui.components.PrivacyPromiseCard
import com.example.ui.components.RoutingBadge
import com.example.ui.components.StepProgressPill
import com.example.viewmodel.StoryCreationState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DescribingScreen(
    state: StoryCreationState,
    nanoAvailability: NanoAvailability,
    isDownloadingNano: Boolean,
    onDownloadNano: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onRetryPhoto: (String) -> Unit,
    onSaveManualDescription: (
        photoId: String,
        what: String,
        who: String,
        setting: String,
        mood: String,
        visibleText: String
    ) -> Unit,
    onSkipPhoto: (String) -> Unit,
    onContinueToReview: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingManualPhoto by remember { mutableStateOf<PhotoDraft?>(null) }

    val completedCount = state.photos.count {
        it.status == DescriptionStatus.COMPLETED || it.status == DescriptionStatus.MANUAL
    }
    val totalCount = state.photos.size.coerceAtLeast(1)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("describing_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to picker"
                    )
                }
                StepProgressPill(step = 3, title = "Analyzing Photos")
                Spacer(Modifier.size(48.dp))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isDescribing) "Reading photos locally..." else "Scene check complete",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                RoutingBadge(stage = RoutingStage.DESCRIBING_ON_DEVICE)
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MaterialTheme.shapes.small)
                )
                Text(
                    text = "$completedCount of $totalCount photos ready • Running strictly on-device (no cloud upload)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            PrivacyPromiseCard()
        }

        val hasUnavailablePhoto = state.photos.any { it.status == DescriptionStatus.UNAVAILABLE }
        if (hasUnavailablePhoto || nanoAvailability !is NanoAvailability.Ready) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (nanoAvailability) {
                                is NanoAvailability.Downloadable -> "Gemini Nano model download needed"
                                is NanoAvailability.Downloading -> "Downloading Gemini Nano..."
                                is NanoAvailability.Unavailable -> "On-device model check"
                                is NanoAvailability.Ready -> "On-device diagnostics"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (nanoAvailability is NanoAvailability.Unavailable) {
                            Text(
                                text = nanoAvailability.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else if (isDownloadingNano || nanoAvailability is NanoAvailability.Downloading) {
                            val dl = nanoAvailability as? NanoAvailability.Downloading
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
                            if (nanoAvailability is NanoAvailability.Downloadable && !isDownloadingNano) {
                                Button(
                                    onClick = onDownloadNano,
                                    modifier = Modifier.testTag("describing_download_nano_button")
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Download Model")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenDiagnostics,
                                modifier = Modifier.testTag("describing_diagnostics_button")
                            ) {
                                Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Diagnostics")
                            }
                        }
                    }
                }
            }
        }

        if (!state.validationMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.validationMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }
        }

        itemsIndexed(state.photos, key = { _, p -> p.id }) { index, photo ->
            DescribingPhotoCard(
                index = index,
                photo = photo,
                canSkip = state.photos.size > 3,
                onRetry = { onRetryPhoto(photo.id) },
                onEnterManually = { editingManualPhoto = photo },
                onSkip = { onSkipPhoto(photo.id) }
            )
        }

        item {
            Button(
                onClick = onContinueToReview,
                enabled = state.allPhotosReadyForApproval && !state.isDescribing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("go_to_review_button"),
                shape = MaterialTheme.shapes.large
            ) {
                Text(
                    text = if (state.allPhotosReadyForApproval) {
                        "Review & Approve Story Inputs"
                    } else {
                        "Resolve All Scenes to Continue"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    editingManualPhoto?.let { target ->
        ManualSceneDialog(
            photo = target,
            onSave = { what, who, setting, mood, visibleText ->
                onSaveManualDescription(target.id, what, who, setting, mood, visibleText)
                editingManualPhoto = null
            },
            onDismiss = { editingManualPhoto = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DescribingPhotoCard(
    index: Int,
    photo: PhotoDraft,
    canSkip: Boolean,
    onRetry: () -> Unit,
    onEnterManually: () -> Unit,
    onSkip: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = photo.localUri,
                    contentDescription = "Photo ${index + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(MaterialTheme.shapes.small)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Photo ${index + 1}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = when (photo.status) {
                            DescriptionStatus.QUEUED -> "Waiting in on-device queue"
                            DescriptionStatus.DESCRIBING -> "Analyzing pixels on-device..."
                            DescriptionStatus.COMPLETED -> "Described by Gemini Nano"
                            DescriptionStatus.MANUAL -> "Entered manually by parent"
                            DescriptionStatus.UNAVAILABLE -> if (photo.errorDetail?.contains("DOWNLOADABLE", ignoreCase = true) == true) {
                                "Needs model download"
                            } else {
                                "Gemini Nano unavailable"
                            }
                            DescriptionStatus.REFUSED -> "Declined by on-device safety filter"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when (photo.status) {
                            DescriptionStatus.COMPLETED, DescriptionStatus.MANUAL -> MaterialTheme.colorScheme.tertiary
                            DescriptionStatus.UNAVAILABLE, DescriptionStatus.REFUSED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                when (photo.status) {
                    DescriptionStatus.DESCRIBING -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                    DescriptionStatus.COMPLETED, DescriptionStatus.MANUAL -> Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Ready",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    DescriptionStatus.UNAVAILABLE, DescriptionStatus.REFUSED -> Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Needs attention",
                        tint = MaterialTheme.colorScheme.error
                    )
                    DescriptionStatus.QUEUED -> Unit
                }
            }

            if (photo.status == DescriptionStatus.COMPLETED || photo.status == DescriptionStatus.MANUAL) {
                Text(
                    text = photo.summaryLine(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (photo.keywords.isNotEmpty() || photo.piiScrubNotes.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        photo.keywords.forEach { kw ->
                            AssistChip(
                                onClick = {},
                                label = { Text(kw, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        if (photo.piiScrubNotes.isNotEmpty()) {
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        "Scrubbed: ${photo.piiScrubNotes.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onEnterManually,
                    modifier = Modifier.testTag("edit_manual_${photo.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Quick Edit")
                }
            }

            if (photo.status == DescriptionStatus.UNAVAILABLE || photo.status == DescriptionStatus.REFUSED) {
                if (!photo.errorDetail.isNullOrBlank()) {
                    Text(
                        text = photo.errorDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("retry_describe_${photo.id}")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry")
                    }
                    Button(
                        onClick = onEnterManually,
                        modifier = Modifier.testTag("manual_describe_${photo.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Write Scene")
                    }
                    if (canSkip) {
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.testTag("skip_photo_${photo.id}")
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Skip")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualSceneDialog(
    photo: PhotoDraft,
    onSave: (what: String, who: String, setting: String, mood: String, visibleText: String) -> Unit,
    onDismiss: () -> Unit
) {
    var what by remember(photo.id) { mutableStateOf(photo.what) }
    var who by remember(photo.id) { mutableStateOf(photo.who.ifBlank { "a young child" }) }
    var setting by remember(photo.id) { mutableStateOf(photo.setting) }
    var mood by remember(photo.id) { mutableStateOf(photo.mood.ifBlank { "Warm" }) }
    var visibleText by remember(photo.id) { mutableStateOf(photo.visibleText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Describe This Moment") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Only these text words (never the photo) are used to write the story. Any names, phone numbers, or emails are scrubbed locally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = what,
                    onValueChange = { what = it },
                    label = { Text("What is happening?") },
                    placeholder = { Text("e.g., Collecting colorful autumn leaves") },
                    modifier = Modifier.fillMaxWidth().testTag("manual_what_input")
                )
                OutlinedTextField(
                    value = who,
                    onValueChange = { who = it },
                    label = { Text("Who is in the scene? (generic)") },
                    placeholder = { Text("e.g., a young child and a golden dog") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = setting,
                    onValueChange = { setting = it },
                    label = { Text("Setting") },
                    placeholder = { Text("e.g., Sunny park trail with tall trees") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mood,
                    onValueChange = { mood = it },
                    label = { Text("Mood") },
                    placeholder = { Text("e.g., Joyful, cozy") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = visibleText,
                    onValueChange = { visibleText = it },
                    label = { Text("Visible sign or text (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(what, who, setting, mood, visibleText) },
                enabled = what.isNotBlank(),
                modifier = Modifier.testTag("save_manual_scene_button")
            ) {
                Text("Save Scene")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
