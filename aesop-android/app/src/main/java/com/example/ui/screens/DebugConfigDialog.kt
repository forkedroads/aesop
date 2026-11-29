package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.config.ModelConfig

private val PROMPT_FILES = listOf(
    "story_prompt.txt",
    "story_expand_prompt.txt",
    "narration_style.txt"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugConfigDialog(
    currentConfig: ModelConfig,
    loadPrompt: (String) -> String,
    hasPromptOverride: (String) -> Boolean,
    onSaveModels: (cloudStoryModel: String?, ttsModel: String?, mapsGrounding: Boolean?) -> Unit,
    onResetModels: () -> Unit,
    onSavePrompt: (String, String) -> Unit,
    onResetPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStoryModel by remember(currentConfig) { mutableStateOf(currentConfig.cloudStoryModel) }
    var selectedTtsModel by remember(currentConfig) { mutableStateOf(currentConfig.ttsModel) }
    var mapsGrounding by remember(currentConfig) { mutableStateOf(currentConfig.mapsGroundingEnabled) }

    var selectedPromptFile by remember { mutableStateOf(PROMPT_FILES.first()) }
    var promptText by remember(selectedPromptFile) { mutableStateOf(loadPrompt(selectedPromptFile)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Models & Prompts") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Cloud Story Model (${currentConfig.cloudStoryModelSource})",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModelConfig.FREE_TIER_STORY_MODELS.forEach { model ->
                        FilterChip(
                            selected = selectedStoryModel == model,
                            onClick = { selectedStoryModel = model },
                            label = { Text(model) }
                        )
                    }
                }

                Text(
                    text = "Cloud TTS Model (${currentConfig.ttsModelSource})",
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModelConfig.FREE_TIER_TTS_MODELS.forEach { model ->
                        FilterChip(
                            selected = selectedTtsModel == model,
                            onClick = { selectedTtsModel = model },
                            label = { Text(model) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Maps Grounding", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Source: ${currentConfig.mapsGroundingSource}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = mapsGrounding,
                        onCheckedChange = { mapsGrounding = it }
                    )
                }

                Text("Prompt Files (assets/prompts)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PROMPT_FILES.forEach { file ->
                        FilterChip(
                            selected = selectedPromptFile == file,
                            onClick = {
                                selectedPromptFile = file
                                promptText = loadPrompt(file)
                            },
                            label = {
                                Text(if (hasPromptOverride(file)) "$file*" else file)
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 220.dp),
                    label = { Text(selectedPromptFile) },
                    textStyle = MaterialTheme.typography.bodySmall
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSavePrompt(selectedPromptFile, promptText) }) {
                        Text("Save Prompt")
                    }
                    TextButton(onClick = {
                        onResetPrompt(selectedPromptFile)
                        promptText = loadPrompt(selectedPromptFile)
                    }) {
                        Text("Reset Prompt")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSaveModels(selectedStoryModel, selectedTtsModel, mapsGrounding)
                onDismiss()
            }) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onResetModels()
                    onDismiss()
                }) {
                    Text("Defaults")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}
