package com.example.config

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.modelConfigDataStore by preferencesDataStore(name = "model_config_overrides")

data class ModelConfig(
    val cloudStoryModel: String = DEFAULT_CLOUD_STORY_MODEL,
    val cloudStoryModelSource: String = "build default",
    val ttsModel: String = DEFAULT_TTS_MODEL,
    val ttsModelSource: String = "build default",
    val mapsGroundingEnabled: Boolean = DEFAULT_MAPS_GROUNDING,
    val mapsGroundingSource: String = "build default"
) {
    companion object {
        const val DEFAULT_CLOUD_STORY_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-tts"
        const val DEFAULT_MAPS_GROUNDING = false

        val FREE_TIER_STORY_MODELS = listOf(
            "gemini-3.5-flash-lite"
        )
        val FREE_TIER_TTS_MODELS = listOf(
            "gemini-3.8-flash-tts",
            "gemini-3.8-flash-lite-tts"
        )
    }
}

class ModelConfigStore(private val context: Context) {

    private val storyModelKey = stringPreferencesKey("override_cloud_story_model")
    private val ttsModelKey = stringPreferencesKey("override_tts_model")
    private val mapsGroundingKey = booleanPreferencesKey("override_maps_grounding")

    val configFlow: Flow<ModelConfig> = context.modelConfigDataStore.data.map { prefs ->
        val storyOverride = prefs[storyModelKey]
            ?.takeIf { it.isNotBlank() && it != "gemini-3.8-flash" }
        val ttsOverride = prefs[ttsModelKey]?.takeIf { it.isNotBlank() }
        val mapsOverride = prefs[mapsGroundingKey]
        ModelConfig(
            cloudStoryModel = storyOverride ?: ModelConfig.DEFAULT_CLOUD_STORY_MODEL,
            cloudStoryModelSource = if (storyOverride != null) "custom" else "build default",
            ttsModel = ttsOverride ?: ModelConfig.DEFAULT_TTS_MODEL,
            ttsModelSource = if (ttsOverride != null) "custom" else "build default",
            mapsGroundingEnabled = mapsOverride ?: ModelConfig.DEFAULT_MAPS_GROUNDING,
            mapsGroundingSource = if (mapsOverride != null) "custom" else "build default"
        )
    }

    suspend fun currentConfig(): ModelConfig = configFlow.first()

    suspend fun setDebugOverrides(
        cloudStoryModel: String?,
        ttsModel: String?,
        mapsGroundingEnabled: Boolean?
    ) {
        context.modelConfigDataStore.edit { prefs ->
            if (cloudStoryModel.isNullOrBlank()) prefs.remove(storyModelKey)
            else prefs[storyModelKey] = cloudStoryModel
            if (ttsModel.isNullOrBlank()) prefs.remove(ttsModelKey)
            else prefs[ttsModelKey] = ttsModel
            if (mapsGroundingEnabled == null) prefs.remove(mapsGroundingKey)
            else prefs[mapsGroundingKey] = mapsGroundingEnabled
        }
    }

    suspend fun resetDebugOverrides() {
        context.modelConfigDataStore.edit { it.clear() }
    }
}

class PromptLoader(private val context: Context) {

    private val overrideDir: File
        get() = File(context.filesDir, "prompt_overrides").apply { mkdirs() }

    fun loadTemplate(fileName: String): String {
        val overrideFile = File(overrideDir, fileName)
        if (overrideFile.exists()) {
            val text = overrideFile.readText()
            if (text.isNotBlank()) return text
        }
        return context.assets.open("prompts/$fileName").bufferedReader().use { it.readText() }
    }

    fun saveDebugOverride(fileName: String, content: String) {
        File(overrideDir, fileName).writeText(content)
    }

    fun clearDebugOverride(fileName: String) {
        File(overrideDir, fileName).delete()
    }

    fun hasDebugOverride(fileName: String): Boolean {
        return File(overrideDir, fileName).exists()
    }
}
