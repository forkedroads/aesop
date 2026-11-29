package com.example.model

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgeBand(val wireValue: String, val label: String) {
    AGE_3_5("3-5", "Ages 3–5"),
    AGE_6_7("6-7", "Ages 6–7"),
    AGE_8_10("8-10", "Ages 8–10");

    companion object {
        fun fromWire(value: String?): AgeBand =
            entries.firstOrNull { it.wireValue == value || it.name == value } ?: AGE_6_7
    }
}

enum class StoryTone(val label: String, val subtitle: String) {
    EXCITING("Exciting / Adventure", "Upbeat, curious, and vivid"),
    BEDTIME("Bedtime / Mellow", "Soft, cozy, and sleepy"),
    SILLY("Silly / Funny", "Playful giggles and whimsy"),
    BRAVE("Brave / Heroic", "Encouraging and confident"),
    CALM("Calm / Gentle", "Warm, peaceful pacing"),
    LIGHT_SPOOKY("Light Spooky", "Mild mystery, always kid-safe");

    companion object {
        fun fromWire(value: String?): StoryTone =
            entries.firstOrNull { it.name == value } ?: EXCITING
    }
}

enum class StoryLength(val label: String, val minutes: Int, val targetWords: Int) {
    SHORT_2_MIN("Short (2 min)", 2, 280),
    STANDARD_3_MIN("Standard (3 min)", 3, 420),
    BEDTIME_5_MIN("Bedtime (5 min)", 5, 700);

    companion object {
        fun fromWire(value: String?): StoryLength =
            entries.firstOrNull { it.name == value } ?: SHORT_2_MIN
    }
}

enum class NarratorVoice(val apiName: String, val label: String) {
    SULAFAT("Sulafat", "Warm (Default)"),
    AOEDE("Aoede", "Gentle & Breezy"),
    ZEPHYR("Zephyr", "Bright & Cheerful"),
    FENRIR("Fenrir", "Calm Storyteller");

    companion object {
        fun fromWire(value: String?): NarratorVoice =
            entries.firstOrNull { it.apiName == value || it.name == value } ?: SULAFAT
    }
}

enum class StoryAccent(val bcp47: String, val label: String) {
    EN_US("en-US", "English (US)"),
    EN_GB("en-GB", "English (UK)"),
    EN_IN("en-IN", "English (India)");

    companion object {
        fun fromWire(value: String?): StoryAccent =
            entries.firstOrNull { it.name == value || it.bcp47 == value } ?: EN_US
    }
}

enum class PlaybackSpeed(val rate: Float, val label: String) {
    NORMAL(1.0f, "Normal (1.0x)"),
    SLOW(0.82f, "Slow (0.82x)");

    companion object {
        fun fromWire(value: String?): PlaybackSpeed =
            entries.firstOrNull { it.name == value } ?: NORMAL
    }
}

enum class StoryStatus(val wireValue: String, val badgeLabel: String) {
    GENERATING("generating", "Generating"),
    TEXT_READY("text_ready", "Narrating"),
    READY("ready", "Ready Offline"),
    FAILED("failed", "Needs Narration");

    companion object {
        fun fromWire(value: String?): StoryStatus =
            entries.firstOrNull { it.wireValue == value } ?: TEXT_READY
    }
}

enum class RoutingStage(val label: String, val isCloud: Boolean) {
    IDLE("On-device ready", false),
    DESCRIBING_ON_DEVICE("Describing on-device", false),
    READY_FOR_REVIEW("Reviewed on-device", false),
    WRITING_IN_CLOUD("Writing in the cloud (parent approved)", true),
    STORY_SAVED("Story saved", false),
    NARRATING("Narrating", true),
    NARRATION_READY("Narration ready", false),
    PLAYING_LOCAL("Playing from local file", false)
}

enum class DescriptionStatus {
    QUEUED,
    DESCRIBING,
    COMPLETED,
    UNAVAILABLE,
    REFUSED,
    MANUAL
}

data class CoarseLatLng(
    val latRounded: Double,
    val lngRounded: Double
) {
    fun formatted(): String = "${"%.3f".format(latRounded)}, ${"%.3f".format(lngRounded)}"
}

data class PhotoDraft(
    val id: String,
    val localUri: Uri,
    val pickedIndex: Int,
    val captureTimeMillis: Long? = null,
    val dayLevelDate: String? = null,
    val coarseLatLng: CoarseLatLng? = null,
    val what: String = "",
    val who: String = "",
    val setting: String = "",
    val mood: String = "",
    val visibleText: String = "",
    val placeName: String = "unknown",
    val placeNote: String = "",
    val keywords: List<String> = emptyList(),
    val piiScrubNotes: List<String> = emptyList(),
    val status: DescriptionStatus = DescriptionStatus.QUEUED,
    val errorDetail: String? = null,
    val isExpanded: Boolean = true
) {
    fun summaryLine(): String {
        val parts = listOf(what, setting).filter { it.isNotBlank() }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else "Tap to add scene description"
    }

    fun formattedApprovalText(includeMonthYear: Boolean): String {
        val lines = buildList {
            if (what.isNotBlank()) add("Action: ${what.trim()}")
            if (who.isNotBlank()) add("People: ${who.trim()}")
            if (setting.isNotBlank()) add("Setting: ${setting.trim()}")
            if (mood.isNotBlank()) add("Mood: ${mood.trim()}")
            if (visibleText.isNotBlank()) add("Visible text: ${visibleText.trim()}")
            add("Place: ${placeName.trim().ifBlank { "unknown" }}")
            if (placeNote.isNotBlank()) add("Parent note: ${placeNote.trim()}")
            if (includeMonthYear && !dayLevelDate.isNullOrBlank()) add("Month: $dayLevelDate")
        }
        return lines.joinToString("\n")
    }
}

data class StorySettings(
    val ageBand: AgeBand = AgeBand.AGE_6_7,
    val tone: StoryTone = StoryTone.EXCITING,
    val length: StoryLength = StoryLength.SHORT_2_MIN,
    val voice: NarratorVoice = NarratorVoice.SULAFAT,
    val accent: StoryAccent = StoryAccent.EN_US,
    val playbackSpeed: PlaybackSpeed = PlaybackSpeed.NORMAL,
    val includeMonthYear: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class StoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val summary: String = "",
    val chapters: List<String> = emptyList(),
    val approvedDescriptions: List<String> = emptyList(),
    val placeNames: List<String> = emptyList(),
    val ageBand: String = AgeBand.AGE_6_7.wireValue,
    val tone: String = StoryTone.EXCITING.name,
    val length: String = StoryLength.SHORT_2_MIN.name,
    val voice: String = NarratorVoice.SULAFAT.apiName,
    val accent: String = StoryAccent.EN_US.name,
    val status: String = StoryStatus.GENERATING.wireValue,
    val sentItems: List<String> = emptyList(),
    val neverSentItems: List<String> = emptyList(),
    val mapsGroundingUsed: Boolean = false,
    val photoCount: Long = 3L,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ParentPreferences(
    @DocumentId val id: String = "default",
    val userId: String = "",
    val ageBand: String = AgeBand.AGE_6_7.wireValue,
    val tone: String = StoryTone.EXCITING.name,
    val length: String = StoryLength.SHORT_2_MIN.name,
    val voice: String = NarratorVoice.SULAFAT.apiName,
    val accent: String = StoryAccent.EN_US.name,
    val playbackSpeed: String = PlaybackSpeed.NORMAL.name,
    val includeMonthYear: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toStorySettings(): StorySettings = StorySettings(
        ageBand = AgeBand.fromWire(ageBand),
        tone = StoryTone.fromWire(tone),
        length = StoryLength.fromWire(length),
        voice = NarratorVoice.fromWire(voice),
        accent = StoryAccent.fromWire(accent),
        playbackSpeed = PlaybackSpeed.fromWire(playbackSpeed),
        includeMonthYear = includeMonthYear
    )
}

data class LocalStoryEntry(
    val record: StoryRecord,
    val hasLocalAudio: Boolean,
    val isSyncedToCloud: Boolean,
    val localUpdatedAtMillis: Long
)

sealed interface SessionMode {
    data object Unauthenticated : SessionMode
    data object Guest : SessionMode
    data class GoogleSignedIn(
        val uid: String,
        val displayName: String?,
        val email: String?
    ) : SessionMode
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
