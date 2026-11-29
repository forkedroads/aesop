package com.example.ai

import android.content.Context
import android.util.Log
import com.example.config.ModelConfig
import com.example.config.PromptLoader
import com.example.model.CoarseLatLng
import com.example.model.PhotoDraft
import com.example.model.StorySettings
import com.example.privacy.KidSafetyFilter
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class GeneratedStoryResult(
    val title: String,
    val summary: String,
    val chapters: List<String>,
    val body: String,
    val mapsGroundingUsed: Boolean,
    val groundingNote: String
)

class StoryGenerator(
    private val context: Context,
    private val promptLoader: PromptLoader
) {

    private val storySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short charming story title"),
            "summary" to Schema.string("One-line story summary for parents"),
            "chapters" to Schema.array(
                items = Schema.string("Short 1-2 sentence chapter excerpt matching each scene"),
                description = "Ordered chapter excerpts matching each approved photo scene"
            ),
            "body" to Schema.string("Full read-aloud story text with paragraph breaks")
        )
    )

    suspend fun generateStory(
        approvedPhotos: List<PhotoDraft>,
        settings: StorySettings,
        config: ModelConfig
    ): GeneratedStoryResult {
        val scenesText = buildScenesBlock(approvedPhotos, settings, config.mapsGroundingEnabled)
        val dateLine = if (settings.includeMonthYear) {
            val dates = approvedPhotos.mapNotNull { it.dayLevelDate }.distinct()
            if (dates.isNotEmpty()) "Timeframe (parent approved): ${dates.joinToString(", ")}" else ""
        } else {
            ""
        }

        val groundingNote = if (config.mapsGroundingEnabled) {
            "If coarse coordinates or named places are included above, you may use Google Maps place context for accurate place facts only—never invent specific real-world events."
        } else {
            "Keep place descriptions faithful to the parent-provided place names."
        }

        val targetWithBuffer = (settings.length.targetWords * 1.15).toInt()
        val template = promptLoader.loadTemplate("story_prompt.txt")
        val prompt = template
            .replace("{{AGE_BAND}}", settings.ageBand.wireValue)
            .replace("{{TONE}}", settings.tone.label)
            .replace("{{LENGTH_GUIDE}}", settings.length.label)
            .replace("{{TARGET_WORDS}}", targetWithBuffer.toString())
            .replace("{{ACCENT}}", settings.accent.label)
            .replace("{{DATE_LINE}}", dateLine)
            .replace("{{SCENES}}", scenesText)
            .replace("{{GROUNDING_NOTE}}", groundingNote)

        var usedGrounding = config.mapsGroundingEnabled
        var groundingStatusNote = if (config.mapsGroundingEnabled) {
            "Google Maps place grounding enabled"
        } else {
            "Google Maps grounding turned off in settings"
        }

        var draft = try {
            invokeCloudStoryWithAuthRecovery(
                modelName = config.cloudStoryModel,
                prompt = prompt,
                useMapsTool = config.mapsGroundingEnabled
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (config.mapsGroundingEnabled && !isAppCheckOrTokenExpiredError(e)) {
                Log.w(TAG, "Story generation with Maps grounding failed, retrying without grounding", e)
                usedGrounding = false
                groundingStatusNote = "grounding not used (free tier rejected tool)"
                invokeCloudStoryWithAuthRecovery(
                    modelName = config.cloudStoryModel,
                    prompt = prompt,
                    useMapsTool = false
                )
            } else {
                throw e
            }
        }

        // Length safety net: ask once for a longer version if under 85% of requested target words
        val minRequiredWords = (settings.length.targetWords * 0.85).toInt()
        if (countWords(draft.body) < minRequiredWords) {
            try {
                val expandTemplate = promptLoader.loadTemplate("story_expand_prompt.txt")
                val expandPrompt = expandTemplate
                    .replace("{{TARGET_WORDS}}", settings.length.targetWords.toString())
                    .replace("{{AGE_BAND}}", settings.ageBand.wireValue)
                    .replace("{{TONE}}", settings.tone.label)
                    .replace("{{CURRENT_BODY}}", draft.body)
                val expanded = invokeCloudStoryWithAuthRecovery(
                    modelName = config.cloudStoryModel,
                    prompt = expandPrompt,
                    useMapsTool = false
                )
                if (countWords(expanded.body) > countWords(draft.body)) {
                    draft = expanded
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Length expansion retry failed; keeping initial story", e)
            }
        }

        // Kid-safety check: regenerate once if flagged, never return unsafe text
        val safety = KidSafetyFilter.verify(draft.title, draft.body, draft.summary)
        if (!safety.isSafe) {
            Log.w(TAG, "KidSafetyFilter flagged initial draft: ${safety.reason}")
            val saferPrompt = "$prompt\n\nIMPORTANT SAFETY REMINDER: Keep every sentence gentle, warm, joyful, and completely suitable for ages ${settings.ageBand.wireValue}."
            val retried = invokeCloudStoryWithAuthRecovery(
                modelName = config.cloudStoryModel,
                prompt = saferPrompt,
                useMapsTool = false
            )
            val retrySafety = KidSafetyFilter.verify(retried.title, retried.body, retried.summary)
            if (!retrySafety.isSafe) {
                throw IllegalStateException(
                    retrySafety.reason ?: "Story failed child-safety verification. Please adjust descriptions and try again."
                )
            }
            draft = retried
        }

        return GeneratedStoryResult(
            title = draft.title,
            summary = draft.summary,
            chapters = draft.chapters,
            body = draft.body,
            mapsGroundingUsed = usedGrounding,
            groundingNote = groundingStatusNote
        )
    }

    private suspend fun invokeCloudStoryWithAuthRecovery(
        modelName: String,
        prompt: String,
        useMapsTool: Boolean
    ): ParsedStory {
        ensureFreshCloudAuthAndAppCheck(context, forceRefresh = false)
        return try {
            invokeCloudStory(modelName, prompt, useMapsTool)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isAppCheckOrTokenExpiredError(e)) {
                throw e
            }
            Log.w(TAG, "Cloud story request failed due to App Check/token expiry; forcing token refresh and retrying", e)
            ensureFreshCloudAuthAndAppCheck(context, forceRefresh = true)
            try {
                invokeCloudStory(modelName, prompt, useMapsTool)
            } catch (retryError: CancellationException) {
                throw retryError
            } catch (retryError: Exception) {
                if (isAppCheckOrTokenExpiredError(retryError)) {
                    throw buildHelpfulAppCheckException(retryError)
                }
                throw retryError
            }
        }
    }

    private suspend fun invokeCloudStory(
        modelName: String,
        prompt: String,
        useMapsTool: Boolean
    ): ParsedStory {
        val genConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = storySchema
        }
        val aiClient = Firebase.ai(backend = GenerativeBackend.googleAI())
        val model = if (useMapsTool) {
            aiClient.generativeModel(
                modelName = modelName,
                tools = listOf(Tool.googleMaps()),
                generationConfig = genConfig
            )
        } else {
            aiClient.generativeModel(
                modelName = modelName,
                generationConfig = genConfig
            )
        }

        val response = withTimeout(60_000L) {
            model.generateContent(prompt)
        }
        val jsonText = response.text
            ?: throw IllegalStateException("Cloud model returned an empty story.")

        val obj = JSONObject(jsonText)
        val title = obj.optString("title", "Our Cozy Photo Story").trim()
            .ifBlank { "Our Cozy Photo Story" }
        val summary = obj.optString("summary", "A personalized story woven from today's moments.").trim()
        val body = obj.optString("body", "").trim()
        val chaptersArr = obj.optJSONArray("chapters")
        val chapters = buildList {
            if (chaptersArr != null) {
                for (i in 0 until chaptersArr.length()) {
                    val item = chaptersArr.optString(i).trim()
                    if (item.isNotBlank()) add(item)
                }
            }
        }.ifEmpty {
            body.split("\n\n").filter { it.isNotBlank() }.take(5).map { it.take(140) }
        }

        if (body.isBlank()) {
            throw IllegalStateException("Generated story body was empty.")
        }

        return ParsedStory(title = title, summary = summary, chapters = chapters, body = body)
    }

    private fun buildScenesBlock(
        photos: List<PhotoDraft>,
        settings: StorySettings,
        includeCoarseCoords: Boolean
    ): String {
        return photos.mapIndexed { index, photo ->
            val coarseLine = if (includeCoarseCoords && photo.coarseLatLng != null) {
                "Coarse coordinates (~110m): ${photo.coarseLatLng.formatted()}"
            } else {
                null
            }
            buildString {
                appendLine("Scene ${index + 1}:")
                appendLine(photo.formattedApprovalText(settings.includeMonthYear))
                if (coarseLine != null) appendLine(coarseLine)
            }.trimEnd()
        }.joinToString("\n\n")
    }

    private fun countWords(text: String): Int =
        text.trim().split(Regex("""\s+""")).count { it.isNotBlank() }

    private data class ParsedStory(
        val title: String,
        val summary: String,
        val chapters: List<String>,
        val body: String
    )

    companion object {
        private const val TAG = "StoryGenerator"
    }
}
