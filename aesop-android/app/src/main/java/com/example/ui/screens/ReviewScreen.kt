package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AgeBand
import com.example.model.NarratorVoice
import com.example.model.PhotoDraft
import com.example.model.RoutingStage
import com.example.model.StoryAccent
import com.example.model.StoryLength
import com.example.model.StorySettings
import com.example.model.StoryTone
import com.example.ui.components.RoutingBadge
import com.example.ui.components.StepProgressPill
import com.example.viewmodel.StoryCreationState
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(
    state: StoryCreationState,
    onMovePhoto: (Int, Int) -> Unit,
    onToggleExpand: (String) -> Unit,
    onExpandAll: (Boolean) -> Unit,
    onUpdatePhotoFields: (
        photoId: String,
        what: String?,
        who: String?,
        setting: String?,
        mood: String?,
        visibleText: String?,
        placeName: String?,
        placeNote: String?
    ) -> Unit,
    onUpdateSettings: (StorySettings) -> Unit,
    onApproveAndMakeStory: () -> Unit,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val fromIdx = state.photos.indexOfFirst { it.id == from.key }
        val toIdx = state.photos.indexOfFirst { it.id == to.key }
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
            onMovePhoto(fromIdx, toIdx)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header_nav") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back"
                    )
                }
                StepProgressPill(step = 4, title = "Review & Approve")
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("review_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        }

        item(key = "header_title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Parent Approval Gate",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                RoutingBadge(stage = RoutingStage.READY_FOR_REVIEW)
            }
        }

        item(key = "collapse_controls") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Drag ≡ to reorder scenes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { onExpandAll(false) },
                        modifier = Modifier.testTag("collapse_all_button")
                    ) {
                        Text("Collapse All")
                    }
                    TextButton(
                        onClick = { onExpandAll(true) },
                        modifier = Modifier.testTag("expand_all_button")
                    ) {
                        Text("Expand All")
                    }
                }
            }
        }

        itemsIndexed(state.photos, key = { _, p -> p.id }) { index, photo ->
            ReorderableItem(reorderableState, key = photo.id) { isDragging ->
                ReviewPhotoCard(
                    index = index,
                    photo = photo,
                    isDragging = isDragging,
                    dragHandleModifier = Modifier.draggableHandle(),
                    onToggleExpand = { onToggleExpand(photo.id) },
                    onUpdate = { what, who, setting, mood, visibleText, placeName, placeNote ->
                        onUpdatePhotoFields(
                            photo.id,
                            what,
                            who,
                            setting,
                            mood,
                            visibleText,
                            placeName,
                            placeNote
                        )
                    }
                )
            }
        }

        item(key = "settings_section") {
            StorySettingsCard(
                settings = state.settings,
                onUpdateSettings = onUpdateSettings
            )
        }

        item(key = "what_will_be_sent") {
            WhatWillBeSentCard(
                photos = state.photos,
                settings = state.settings
            )
        }

        if (!state.generationError.isNullOrBlank()) {
            item(key = "gen_error") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.generationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }
        }

        item(key = "approve_cta") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(0.38f)
                        .height(54.dp),
                    shape = MaterialTheme.shapes.large
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onApproveAndMakeStory,
                    enabled = state.allPhotosReadyForApproval,
                    modifier = Modifier
                        .weight(0.62f)
                        .height(54.dp)
                        .testTag("approve_make_story_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Make My Story",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewPhotoCard(
    index: Int,
    photo: PhotoDraft,
    isDragging: Boolean,
    dragHandleModifier: Modifier,
    onToggleExpand: () -> Unit,
    onUpdate: (
        what: String?,
        who: String?,
        setting: String?,
        mood: String?,
        visibleText: String?,
        placeName: String?,
        placeNote: String?
    ) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = if (isDragging) 6.dp else 1.dp,
        shadowElevation = if (isDragging) 8.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = {},
                    modifier = dragHandleModifier.testTag("drag_handle_${photo.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragHandle,
                        contentDescription = "Reorder scene ${index + 1}"
                    )
                }

                AsyncImage(
                    model = photo.localUri,
                    contentDescription = "Scene ${index + 1}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MaterialTheme.shapes.small)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scene ${index + 1} • ${photo.placeName.ifBlank { "unknown" }}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = photo.summaryLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (photo.isExpanded) 2 else 1
                    )
                }

                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag("toggle_expand_${photo.id}")
                ) {
                    Icon(
                        imageVector = if (photo.isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (photo.isExpanded) "Collapse scene" else "Expand scene"
                    )
                }
            }

            AnimatedVisibility(visible = photo.isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider()
                    OutlinedTextField(
                        value = photo.what,
                        onValueChange = { onUpdate(it, null, null, null, null, null, null) },
                        label = { Text("What happened") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = photo.who,
                        onValueChange = { onUpdate(null, it, null, null, null, null, null) },
                        label = { Text("People (generic roles)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = photo.setting,
                            onValueChange = { onUpdate(null, null, it, null, null, null, null) },
                            label = { Text("Setting") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = photo.mood,
                            onValueChange = { onUpdate(null, null, null, it, null, null, null) },
                            label = { Text("Mood") },
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                    OutlinedTextField(
                        value = photo.visibleText,
                        onValueChange = { onUpdate(null, null, null, null, it, null, null) },
                        label = { Text("Visible text (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = photo.placeName,
                        onValueChange = { onUpdate(null, null, null, null, null, it, null) },
                        label = { Text("Place name (defaults to \"unknown\")") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = photo.placeNote,
                        onValueChange = { onUpdate(null, null, null, null, null, null, it) },
                        label = { Text("Extra place detail (optional)") },
                        placeholder = { Text("e.g., Grandma's sunny porch") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (photo.coarseLatLng != null) {
                        Text(
                            text = "Coarse EXIF coordinates (~110m): ${photo.coarseLatLng.formatted()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorySettingsCard(
    settings: StorySettings,
    onUpdateSettings: (StorySettings) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Story & Voice Settings",
                style = MaterialTheme.typography.titleMedium
            )

            Text("Child's Age Band", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AgeBand.entries.forEach { band ->
                    FilterChip(
                        selected = settings.ageBand == band,
                        onClick = { onUpdateSettings(settings.copy(ageBand = band)) },
                        label = { Text(band.label) },
                        modifier = Modifier.testTag("age_chip_${band.wireValue}")
                    )
                }
            }

            Text("Story Tone", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryTone.entries.forEach { tone ->
                    FilterChip(
                        selected = settings.tone == tone,
                        onClick = { onUpdateSettings(settings.copy(tone = tone)) },
                        label = { Text(tone.label) },
                        modifier = Modifier.testTag("tone_chip_${tone.name.lowercase()}")
                    )
                }
            }

            Text("Story Length", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryLength.entries.forEach { length ->
                    FilterChip(
                        selected = settings.length == length,
                        onClick = { onUpdateSettings(settings.copy(length = length)) },
                        label = { Text(length.label) }
                    )
                }
            }

            Text("Narrator Voice", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NarratorVoice.entries.forEach { voice ->
                    FilterChip(
                        selected = settings.voice == voice,
                        onClick = { onUpdateSettings(settings.copy(voice = voice)) },
                        label = { Text("${voice.apiName} • ${voice.label}") }
                    )
                }
            }

            Text("Narrator Accent", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryAccent.entries.forEach { accent ->
                    FilterChip(
                        selected = settings.accent == accent,
                        onClick = { onUpdateSettings(settings.copy(accent = accent)) },
                        label = { Text(accent.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Include Month & Year", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Optional month-level cue only (exact date & time never leave your phone).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.includeMonthYear,
                    onCheckedChange = { onUpdateSettings(settings.copy(includeMonthYear = it)) },
                    modifier = Modifier.testTag("include_month_year_switch")
                )
            }
        }
    }
}

@Composable
private fun WhatWillBeSentCard(
    photos: List<PhotoDraft>,
    settings: StorySettings
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "What Will Be Sent (Only When You Approve)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "• ${photos.size} edited scene descriptions & parent place names\n" +
                    "• Coarse location (~110m) only if EXIF GPS was present and grounding succeeds\n" +
                    "• ${if (settings.includeMonthYear) "Month & year only (parent enabled)" else "No dates or timestamps"}\n" +
                    "• Age band (${settings.ageBand.label}), ${settings.tone.label}, ${settings.length.label}, ${settings.voice.apiName} (${settings.accent.label})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Never sent: original photo pixels, exact GPS coordinates, exact capture timestamps, or scrubbed personal details.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
