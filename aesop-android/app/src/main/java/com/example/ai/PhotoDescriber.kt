package com.example.ai

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.privacy.LocalPiiScrubber
import com.google.firebase.Firebase
import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelOption
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.ondevice.FirebaseAIOnDevice
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

sealed interface NanoAvailability {
    data object Ready : NanoAvailability
    data object Downloadable : NanoAvailability
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long?) : NanoAvailability
    data class Unavailable(val reason: String) : NanoAvailability
}

data class NanoDiagnostics(
    val deviceLabel: String,
    val androidSdk: Int,
    val aicoreVersion: String,
    val stableStatus: String,
    val previewStatus: String,
    val previewFastStatus: String,
    val defaultStatus: String,
    val activeOptionLabel: String,
    val lastError: String?
) {
    fun formatReport(selfTestOutput: String? = null): String = buildString {
        appendLine("Device: $deviceLabel (Android SDK $androidSdk)")
        appendLine("AICore: $aicoreVersion")
        appendLine("OnDeviceModelOption.STABLE: $stableStatus")
        appendLine("OnDeviceModelOption.PREVIEW: $previewStatus")
        appendLine("OnDeviceModelOption.PREVIEW_FAST: $previewFastStatus")
        appendLine("FirebaseAIOnDevice.checkStatus(): $defaultStatus")
        appendLine("Selected tier: $activeOptionLabel")
        if (!lastError.isNullOrBlank()) {
            appendLine("Last error: $lastError")
        }
        if (!selfTestOutput.isNullOrBlank()) {
            appendLine("Self-test: $selfTestOutput")
        }
    }.trim()
}

sealed interface OnDeviceDescribeResult {
    data class Success(
        val what: String,
        val who: String,
        val setting: String,
        val mood: String,
        val visibleText: String,
        val keywords: List<String>,
        val scrubNotes: List<String>
    ) : OnDeviceDescribeResult

    data class Unavailable(val message: String) : OnDeviceDescribeResult
    data class Refused(val message: String) : OnDeviceDescribeResult
    data class Failed(val message: String) : OnDeviceDescribeResult
}

@OptIn(PublicPreviewAPI::class)
class PhotoDescriber(private val context: Context) {

    private val optionCandidates = listOf(
        "STABLE" to OnDeviceModelOption.STABLE,
        "PREVIEW" to OnDeviceModelOption.PREVIEW,
        "PREVIEW_FAST" to OnDeviceModelOption.PREVIEW_FAST
    )

    // Strictly ONLY_ON_DEVICE — never PREFER_ON_DEVICE, so photos can NEVER be routed to the cloud.
    private fun createOnDeviceModel(option: OnDeviceModelOption): GenerativeModel {
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.5-flash-lite",
            onDeviceConfig = OnDeviceConfig(
                mode = InferenceMode.ONLY_ON_DEVICE,
                modelOption = option
            )
        )
    }

    suspend fun collectDiagnostics(): NanoDiagnostics = withContext(Dispatchers.IO) {
        val aicoreVer = readAicoreVersion()
        val stable = safeCheckOption(OnDeviceModelOption.STABLE)
        val preview = safeCheckOption(OnDeviceModelOption.PREVIEW)
        val previewFast = safeCheckOption(OnDeviceModelOption.PREVIEW_FAST)
        val defaultCheck = try {
            FirebaseAIOnDevice.checkStatus().toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "ERR(${e.javaClass.simpleName}: ${e.localizedMessage ?: e.message})"
        }

        val active = when {
            stable.first == OnDeviceModelStatus.AVAILABLE -> "STABLE (AVAILABLE)"
            preview.first == OnDeviceModelStatus.AVAILABLE -> "PREVIEW (AVAILABLE)"
            previewFast.first == OnDeviceModelStatus.AVAILABLE -> "PREVIEW_FAST (AVAILABLE)"
            stable.first == OnDeviceModelStatus.DOWNLOADABLE -> "STABLE (DOWNLOADABLE)"
            preview.first == OnDeviceModelStatus.DOWNLOADABLE -> "PREVIEW (DOWNLOADABLE)"
            previewFast.first == OnDeviceModelStatus.DOWNLOADABLE -> "PREVIEW_FAST (DOWNLOADABLE)"
            else -> "None available"
        }

        val diag = NanoDiagnostics(
            deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidSdk = Build.VERSION.SDK_INT,
            aicoreVersion = aicoreVer,
            stableStatus = stable.second,
            previewStatus = preview.second,
            previewFastStatus = previewFast.second,
            defaultStatus = defaultCheck,
            activeOptionLabel = active,
            lastError = lastErrorDetail
        )
        Log.i(TAG, "Diagnostics:\n${diag.formatReport()}")
        diag
    }

    suspend fun checkAvailability(): NanoAvailability = withContext(Dispatchers.IO) {
        try {
            val statuses = optionCandidates.map { (label, option) ->
                val result = safeCheckOption(option)
                Triple(label, option, result)
            }
            val summary = statuses.joinToString(", ") { "${it.first}=${it.third.second}" }
            Log.i(TAG, "On-device checkStatus summary: $summary")

            val available = statuses.firstOrNull { it.third.first == OnDeviceModelStatus.AVAILABLE }
            if (available != null) {
                return@withContext NanoAvailability.Ready
            }

            val downloading = statuses.firstOrNull { it.third.first == OnDeviceModelStatus.DOWNLOADING }
            if (downloading != null) {
                return@withContext NanoAvailability.Downloading(0L, null)
            }

            val downloadable = statuses.firstOrNull { it.third.first == OnDeviceModelStatus.DOWNLOADABLE }
            if (downloadable != null) {
                return@withContext NanoAvailability.Downloadable
            }

            val aicore = readAicoreVersion()
            val detail = "Gemini Nano reported UNAVAILABLE ($summary; AICore=$aicore)."
            lastErrorDetail = detail
            NanoAvailability.Unavailable(detail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = "${e.javaClass.simpleName}: ${e.localizedMessage ?: e.message ?: "unknown error"}"
            lastErrorDetail = detail
            Log.w(TAG, "Failed to check AICore status: $detail", e)
            NanoAvailability.Unavailable(detail)
        }
    }

    fun downloadModel(): Flow<NanoAvailability> = flow {
        val targetOption = pickBestOptionForDownload()
        val ext = createOnDeviceModel(targetOption).onDeviceExtension
        if (ext == null) {
            emit(NanoAvailability.Unavailable("onDeviceExtension is null (firebase-ai-ondevice not registered)."))
            return@flow
        }

        var totalBytes: Long? = null
        ext.download().collect { status ->
            when (status) {
                is DownloadStatus.DownloadStarted -> {
                    totalBytes = status.bytesToDownload
                    emit(NanoAvailability.Downloading(0L, totalBytes))
                }
                is DownloadStatus.DownloadInProgress -> {
                    emit(NanoAvailability.Downloading(status.totalBytesDownloaded, totalBytes))
                }
                is DownloadStatus.DownloadCompleted -> {
                    emit(NanoAvailability.Ready)
                }
                is DownloadStatus.DownloadFailed -> {
                    val msg = "${status.exception.javaClass.simpleName}: ${status.exception.localizedMessage ?: status.exception.message ?: "download failed"}"
                    lastErrorDetail = msg
                    Log.e(TAG, "DownloadFailed: $msg", status.exception)
                    emit(NanoAvailability.Unavailable(msg))
                }
            }
        }
    }.catch { error ->
        if (error is CancellationException) throw error
        val msg = "${error.javaClass.simpleName}: ${error.localizedMessage ?: error.message ?: "Download failed."}"
        lastErrorDetail = msg
        Log.e(TAG, "Download flow error: $msg", error)
        emit(NanoAvailability.Unavailable(msg))
    }

    suspend fun runTextSelfTest(): String = withContext(Dispatchers.IO) {
        val option = pickBestAvailableOption()
        val model = createOnDeviceModel(option)
        try {
            val status = model.onDeviceExtension?.checkStatus()
            if (status != OnDeviceModelStatus.AVAILABLE) {
                return@withContext "Tier $option status is $status (not AVAILABLE)."
            }
            val response = withTimeout(20_000L) {
                model.generateContent("Reply with two words: Nano ready.")
            }
            val src = response.inferenceSource
            val txt = response.text?.trim().orEmpty()
            "OK ($option, source=$src): \"$txt\""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = formatExceptionChain(e)
            lastErrorDetail = "SelfTest($option): $msg"
            Log.e(TAG, "SelfTest failed: $msg", e)
            "FAILED ($option): $msg"
        }
    }

    suspend fun describeOne(uri: Uri): OnDeviceDescribeResult = withContext(Dispatchers.IO) {
        val status = checkAvailability()
        if (status !is NanoAvailability.Ready) {
            val msg = when (status) {
                is NanoAvailability.Downloadable ->
                    "Gemini Nano model weights are marked DOWNLOADABLE for this app's prompt feature. Tap Download Model on Home or enter this scene manually."
                is NanoAvailability.Downloading ->
                    "Gemini Nano is still downloading. Retry in a moment or enter this scene manually."
                is NanoAvailability.Unavailable -> status.reason
                is NanoAvailability.Ready -> ""
            }
            return@withContext OnDeviceDescribeResult.Unavailable(msg)
        }

        val activeOption = pickBestAvailableOption()
        val model = createOnDeviceModel(activeOption)

        val bitmap = loadScaledBitmap(uri)
            ?: return@withContext OnDeviceDescribeResult.Failed("Could not open selected photo locally.")

        try {
            val prompt = content {
                image(bitmap)
                text(
                    """
                    Describe this photo for a parent creating a children's story.
                    Return valid JSON ONLY with keys:
                    "what" (short phrase of what is happening),
                    "who" (generic roles only like "a young child", "an adult", never invent names),
                    "setting" (place type and objects),
                    "mood" (one or two mood words),
                    "visibleText" (short readable text if any, else empty string).
                    Never include names, addresses, or license plates.
                    """.trimIndent()
                )
            }

            val response = withTimeout(45_000L) {
                model.generateContent(prompt)
            }

            // Hard privacy invariant: discard any response not strictly produced on-device.
            val source = response.inferenceSource
            if (source != null && source != InferenceSource.ON_DEVICE) {
                Log.e(TAG, "Discarding response with non-on-device source: $source")
                lastErrorDetail = "Blocked non-on-device inferenceSource=$source"
                return@withContext OnDeviceDescribeResult.Unavailable(
                    "Blocked: inference did not run on-device (source=$source)."
                )
            }

            val rawText = response.text?.trim().orEmpty()
            if (rawText.isBlank()) {
                return@withContext OnDeviceDescribeResult.Refused(
                    "On-device model returned an empty description. You can retry, skip, or write it yourself."
                )
            }

            parseAndScrub(rawText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val chain = formatExceptionChain(e)
            lastErrorDetail = "Inference($activeOption): $chain"
            Log.w(TAG, "On-device description error ($activeOption): $chain", e)
            val lower = chain.lowercase()
            when {
                "policy" in lower || "safety" in lower || "errorcode 11" in lower || "refused" in lower ->
                    OnDeviceDescribeResult.Refused(
                        "On-device safety check declined this photo ($chain). You can retry, type it yourself, or skip it."
                    )
                "unavailable" in lower || "aicore" in lower || "not downloaded" in lower || "606" in lower ->
                    OnDeviceDescribeResult.Unavailable("[$activeOption] $chain")
                else ->
                    OnDeviceDescribeResult.Failed("[$activeOption] $chain")
            }
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private suspend fun pickBestAvailableOption(): OnDeviceModelOption {
        for ((_, opt) in optionCandidates) {
            val (status, _) = safeCheckOption(opt)
            if (status == OnDeviceModelStatus.AVAILABLE) return opt
        }
        return OnDeviceModelOption.STABLE
    }

    private suspend fun pickBestOptionForDownload(): OnDeviceModelOption {
        val checked = optionCandidates.map { (_, opt) -> opt to safeCheckOption(opt).first }
        return checked.firstOrNull { it.second == OnDeviceModelStatus.DOWNLOADABLE }?.first
            ?: checked.firstOrNull { it.second == OnDeviceModelStatus.DOWNLOADING }?.first
            ?: checked.firstOrNull { it.second == OnDeviceModelStatus.AVAILABLE }?.first
            ?: OnDeviceModelOption.STABLE
    }

    private suspend fun safeCheckOption(option: OnDeviceModelOption): Pair<OnDeviceModelStatus?, String> {
        return try {
            val ext = createOnDeviceModel(option).onDeviceExtension
                ?: return null to "NO_EXTENSION"
            val st = ext.checkStatus()
            st to st.toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = formatExceptionChain(e)
            Log.w(TAG, "checkStatus($option) threw $msg", e)
            null to "ERR($msg)"
        }
    }

    private fun readAicoreVersion(): String {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo("com.google.android.aicore", PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo("com.google.android.aicore", 0)
            }
            "${info.versionName ?: "?"} (${info.longVersionCode})"
        } catch (e: Exception) {
            "Not visible (${e.javaClass.simpleName})"
        }
    }

    private fun formatExceptionChain(e: Throwable): String {
        return generateSequence(e) { it.cause }
            .take(4)
            .joinToString(" -> ") { err ->
                "${err.javaClass.simpleName}: ${err.localizedMessage ?: err.message ?: "no message"}"
            }
    }

    private fun parseAndScrub(raw: String): OnDeviceDescribeResult {
        val cleanedJson = raw
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        var what = ""
        var who = ""
        var setting = ""
        var mood = ""
        var visibleText = ""

        try {
            val start = cleanedJson.indexOf('{')
            val end = cleanedJson.lastIndexOf('}')
            if (start >= 0 && end > start) {
                val obj = JSONObject(cleanedJson.substring(start, end + 1))
                what = obj.optString("what", "").trim()
                who = obj.optString("who", "").trim()
                setting = obj.optString("setting", "").trim()
                mood = obj.optString("mood", "").trim()
                visibleText = obj.optString("visibleText", "").trim()
            }
        } catch (_: Exception) {
            what = cleanedJson.take(180)
        }

        if (what.isBlank() && setting.isBlank()) {
            what = raw.take(180)
        }

        val scrubWhat = LocalPiiScrubber.scrub(what)
        val scrubWho = LocalPiiScrubber.scrubGenericWho(who)
        val scrubSetting = LocalPiiScrubber.scrub(setting)
        val scrubMood = LocalPiiScrubber.scrub(mood)
        val scrubVisible = LocalPiiScrubber.scrub(visibleText)

        val allScrubbed = (
            scrubWhat.removedTags +
                scrubWho.removedTags +
                scrubSetting.removedTags +
                scrubMood.removedTags +
                scrubVisible.removedTags
            ).distinct()

        val keywords = buildList {
            scrubWhat.cleanedText.split(" ").filter { it.length > 3 }.take(2).forEach { add(it.trim(',', '.')) }
            scrubMood.cleanedText.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            scrubSetting.cleanedText.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinct().take(4)

        return OnDeviceDescribeResult.Success(
            what = scrubWhat.cleanedText.ifBlank { "A family moment captured together" },
            who = scrubWho.cleanedText,
            setting = scrubSetting.cleanedText.ifBlank { "A cozy everyday scene" },
            mood = scrubMood.cleanedText.ifBlank { "Warm" },
            visibleText = scrubVisible.cleanedText,
            keywords = keywords,
            scrubNotes = allScrubbed
        )
    }

    private fun loadScaledBitmap(uri: Uri): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1024) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bitmap from $uri", e)
            null
        }
    }

    companion object {
        private const val TAG = "PhotoDescriber"

        @Volatile
        private var lastErrorDetail: String? = null
    }
}
