package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AgeBand
import com.example.model.LocalStoryEntry
import com.example.model.NarratorVoice
import com.example.model.PlaybackSpeed
import com.example.model.StoryAccent
import com.example.model.StoryLength
import com.example.model.StoryRecord
import com.example.model.StorySettings
import com.example.model.StoryStatus
import com.example.model.StoryTone
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date

private val Context.localPrefsDataStore by preferencesDataStore(name = "photo_story_local_prefs")

class LocalStoryStore(private val context: Context) {

    private val guestModeKey = booleanPreferencesKey("guest_mode_enabled")
    private val ageBandKey = stringPreferencesKey("pref_age_band")
    private val toneKey = stringPreferencesKey("pref_tone")
    private val lengthKey = stringPreferencesKey("pref_length")
    private val voiceKey = stringPreferencesKey("pref_voice")
    private val accentKey = stringPreferencesKey("pref_accent")
    private val speedKey = stringPreferencesKey("pref_speed")
    private val includeDateKey = booleanPreferencesKey("pref_include_month_year")

    private val storiesRoot: File
        get() = File(context.filesDir, "stories").apply { mkdirs() }

    val localVersion: Flow<Long> = sharedLocalVersion.asStateFlow()

    val isGuestModeFlow: Flow<Boolean> = context.localPrefsDataStore.data.map { prefs ->
        prefs[guestModeKey] ?: false
    }

    val localSettingsFlow: Flow<StorySettings> = context.localPrefsDataStore.data.map { prefs ->
        StorySettings(
            ageBand = AgeBand.fromWire(prefs[ageBandKey]),
            tone = StoryTone.fromWire(prefs[toneKey]),
            length = StoryLength.fromWire(prefs[lengthKey]),
            voice = NarratorVoice.fromWire(prefs[voiceKey]),
            accent = StoryAccent.fromWire(prefs[accentKey]),
            playbackSpeed = PlaybackSpeed.fromWire(prefs[speedKey]),
            includeMonthYear = prefs[includeDateKey] ?: false
        )
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.localPrefsDataStore.edit { it[guestModeKey] = enabled }
    }

    suspend fun saveLocalSettings(settings: StorySettings) {
        context.localPrefsDataStore.edit { prefs ->
            prefs[ageBandKey] = settings.ageBand.wireValue
            prefs[toneKey] = settings.tone.name
            prefs[lengthKey] = settings.length.name
            prefs[voiceKey] = settings.voice.apiName
            prefs[accentKey] = settings.accent.name
            prefs[speedKey] = settings.playbackSpeed.name
            prefs[includeDateKey] = settings.includeMonthYear
        }
    }

    suspend fun currentLocalSettings(): StorySettings = localSettingsFlow.first()

    fun storyDir(storyId: String): File = File(storiesRoot, storyId)

    fun scriptFile(storyId: String): File = File(storyDir(storyId), "script.json")

    fun audioFile(storyId: String): File = File(storyDir(storyId), "narration.wav")

    fun hasValidAudio(storyId: String): Boolean {
        val file = audioFile(storyId)
        return file.exists() && file.length() > 44L
    }

    suspend fun saveScript(
        record: StoryRecord,
        ownerScope: String,
        localTimestampMillis: Long = System.currentTimeMillis(),
        notify: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val dir = storyDir(record.id).apply { mkdirs() }
        val json = JSONObject().apply {
            put("id", record.id)
            put("ownerScope", ownerScope)
            put("userId", record.userId)
            put("title", record.title)
            put("body", record.body)
            put("summary", record.summary)
            put("chapters", JSONArray(record.chapters))
            put("approvedDescriptions", JSONArray(record.approvedDescriptions))
            put("placeNames", JSONArray(record.placeNames))
            put("ageBand", record.ageBand)
            put("tone", record.tone)
            put("length", record.length)
            put("voice", record.voice)
            put("accent", record.accent)
            put("status", record.status)
            put("sentItems", JSONArray(record.sentItems))
            put("neverSentItems", JSONArray(record.neverSentItems))
            put("mapsGroundingUsed", record.mapsGroundingUsed)
            put("photoCount", record.photoCount)
            put("durationSeconds", record.durationSeconds)
            put("createdAtMillis", record.createdAt?.toDate()?.time ?: localTimestampMillis)
            put("updatedAtMillis", record.updatedAt?.toDate()?.time ?: localTimestampMillis)
        }
        File(dir, "script.json").writeText(json.toString())
        if (notify) {
            notifyChanged()
        }
    }

    suspend fun updateLocalStatus(
        storyId: String,
        status: StoryStatus,
        durationSeconds: Long? = null
    ) = withContext(Dispatchers.IO) {
        val existing = readStory(storyId) ?: return@withContext
        val updated = existing.record.copy(
            status = status.wireValue,
            durationSeconds = durationSeconds ?: existing.record.durationSeconds
        )
        val ownerScope = readOwnerScope(storyId) ?: "guest"
        saveScript(updated, ownerScope, System.currentTimeMillis())
    }

    suspend fun readStory(storyId: String): LocalStoryEntry? = withContext(Dispatchers.IO) {
        val file = scriptFile(storyId)
        if (!file.exists()) return@withContext null
        parseScriptFile(file)
    }

    suspend fun listStoriesForScope(ownerScope: String): List<LocalStoryEntry> =
        withContext(Dispatchers.IO) {
            val dirs = storiesRoot.listFiles()?.filter { it.isDirectory } ?: return@withContext emptyList()
            dirs.mapNotNull { dir ->
                val script = File(dir, "script.json")
                if (!script.exists()) return@mapNotNull null
                val scope = readOwnerScope(dir.name)
                if (scope != ownerScope) return@mapNotNull null
                parseScriptFile(script)
            }.sortedByDescending { it.localUpdatedAtMillis }
        }

    suspend fun deleteStory(storyId: String) = withContext(Dispatchers.IO) {
        val dir = storyDir(storyId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        notifyChanged()
    }

    private fun readOwnerScope(storyId: String): String? {
        val file = scriptFile(storyId)
        if (!file.exists()) return null
        return try {
            JSONObject(file.readText()).optString("ownerScope", "guest")
        } catch (_: Exception) {
            null
        }
    }

    private fun parseScriptFile(file: File): LocalStoryEntry? {
        return try {
            val json = JSONObject(file.readText())
            val id = json.getString("id")
            val createdMillis = json.optLong("createdAtMillis", file.lastModified())
            val updatedMillis = json.optLong("updatedAtMillis", file.lastModified())
            val hasAudio = hasValidAudio(id)
            val rawStatus = json.optString("status", StoryStatus.TEXT_READY.wireValue)
            val effectiveStatus = if (hasAudio && rawStatus != StoryStatus.READY.wireValue) {
                StoryStatus.READY.wireValue
            } else if (!hasAudio && rawStatus == StoryStatus.READY.wireValue) {
                StoryStatus.TEXT_READY.wireValue
            } else {
                rawStatus
            }

            val record = StoryRecord(
                id = id,
                userId = json.optString("userId", ""),
                title = json.optString("title", "Untitled Story"),
                body = json.optString("body", ""),
                summary = json.optString("summary", ""),
                chapters = json.optJSONArray("chapters").toStringList(),
                approvedDescriptions = json.optJSONArray("approvedDescriptions").toStringList(),
                placeNames = json.optJSONArray("placeNames").toStringList(),
                ageBand = json.optString("ageBand", AgeBand.AGE_6_7.wireValue),
                tone = json.optString("tone", StoryTone.EXCITING.name),
                length = json.optString("length", StoryLength.SHORT_2_MIN.name),
                voice = json.optString("voice", NarratorVoice.SULAFAT.apiName),
                accent = json.optString("accent", StoryAccent.EN_US.name),
                status = effectiveStatus,
                sentItems = json.optJSONArray("sentItems").toStringList(),
                neverSentItems = json.optJSONArray("neverSentItems").toStringList(),
                mapsGroundingUsed = json.optBoolean("mapsGroundingUsed", false),
                photoCount = json.optLong("photoCount", 3L),
                durationSeconds = json.optLong("durationSeconds", 0L),
                createdAt = Timestamp(Date(createdMillis)),
                updatedAt = Timestamp(Date(updatedMillis))
            )
            LocalStoryEntry(
                record = record,
                hasLocalAudio = hasAudio,
                isSyncedToCloud = json.optString("userId", "").isNotBlank(),
                localUpdatedAtMillis = createdMillis
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                add(optString(i, ""))
            }
        }.filter { it.isNotBlank() }
    }

    private fun notifyChanged() {
        sharedLocalVersion.value = sharedLocalVersion.value + 1L
    }

    companion object {
        private val sharedLocalVersion = MutableStateFlow(0L)
    }
}
