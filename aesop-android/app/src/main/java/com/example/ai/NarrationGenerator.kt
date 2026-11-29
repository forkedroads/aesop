package com.example.ai

import android.content.Context
import android.util.Log
import com.example.config.ModelConfig
import com.example.config.PromptLoader
import com.example.model.StoryAccent
import com.example.model.StoryTone
import com.example.model.AgeBand
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class NarrationFileResult(
    val wavFile: File,
    val durationSeconds: Int
)

@OptIn(PublicPreviewAPI::class)
class NarrationGenerator(
    private val context: Context,
    private val promptLoader: PromptLoader
) {

    suspend fun generateWavToFile(
        storyTitle: String,
        storyBody: String,
        ageBand: AgeBand,
        tone: StoryTone,
        voiceName: String,
        accent: StoryAccent,
        config: ModelConfig,
        outputFile: File
    ): NarrationFileResult {
        val fullText = "$storyTitle.\n\n$storyBody"
        val chunks = splitIntoParagraphChunks(fullText, maxWordsPerChunk = 1350)
        val styleTemplate = promptLoader.loadTemplate("narration_style.txt")

        val pcmBuffer = ByteArrayOutputStream()
        var sampleRate = 24_000
        var channels = 1
        var bitsPerSample = 16

        for ((idx, chunk) in chunks.withIndex()) {
            val prompt = styleTemplate
                .replace("{{AGE_BAND}}", ageBand.wireValue)
                .replace("{{TONE}}", tone.label)
                .replace("{{ACCENT}}", "${accent.label} (${accent.bcp47})")
                .replace("{{VOICE}}", voiceName)
                .replace("{{STORY_TEXT}}", chunk)

            val wordCount = chunk.split(Regex("""\s+""")).count { it.isNotBlank() }
            val timeoutMs = ((wordCount * 450L) + 45_000L).coerceIn(60_000L, 180_000L)

            val audioPayload = invokeTtsWithRetry(
                ttsModelName = config.ttsModel,
                voiceName = voiceName,
                prompt = prompt,
                timeoutMs = timeoutMs,
                chunkIndex = idx
            )

            val parsed = extractPcmFromAudioPart(audioPayload.bytes, audioPayload.mimeType)
            sampleRate = parsed.sampleRate
            channels = parsed.channels
            bitsPerSample = parsed.bitsPerSample
            pcmBuffer.write(parsed.pcmBytes)
        }

        val combinedPcm = pcmBuffer.toByteArray()
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val durationSec = if (byteRate > 0) (combinedPcm.size / byteRate) else 0

        if (combinedPcm.size < 4096 || durationSec < 2) {
            throw IllegalStateException("Generated narration audio was unexpectedly short or empty.")
        }

        outputFile.parentFile?.mkdirs()
        val wavBytes = wrapPcmInWavHeader(
            pcmData = combinedPcm,
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample
        )
        outputFile.writeBytes(wavBytes)

        if (!isValidWavFile(outputFile)) {
            outputFile.delete()
            throw IllegalStateException("Saved audio file failed WAV integrity validation.")
        }

        return NarrationFileResult(
            wavFile = outputFile,
            durationSeconds = durationSec
        )
    }

    private suspend fun invokeTtsWithRetry(
        ttsModelName: String,
        voiceName: String,
        prompt: String,
        timeoutMs: Long,
        chunkIndex: Int
    ): AudioChunk {
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = ttsModelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(voiceName))
            }
        )

        ensureFreshCloudAuthAndAppCheck(context, forceRefresh = false)
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                val response = withTimeout(timeoutMs) {
                    model.generateContent(prompt)
                }
                val part = response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull()
                if (part != null && part.inlineData.isNotEmpty()) {
                    return AudioChunk(part.inlineData, part.mimeType)
                }
                lastError = IllegalStateException("TTS returned no audio data (chunk $chunkIndex).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: QuotaExceededException) {
                Log.w(TAG, "TTS quota exceeded for chunk $chunkIndex; not retrying", e)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "TTS attempt ${attempt + 1} failed for chunk $chunkIndex", e)
                lastError = e
                if (isAppCheckOrTokenExpiredError(e) && attempt < 2) {
                    try {
                        ensureFreshCloudAuthAndAppCheck(context, forceRefresh = true)
                    } catch (refreshError: CancellationException) {
                        throw refreshError
                    } catch (refreshError: Exception) {
                        lastError = refreshError
                    }
                }
            }
            if (attempt < 2) {
                delay(1500L * (attempt + 1))
            }
        }
        val finalError = lastError ?: IllegalStateException("TTS narration failed.")
        if (isAppCheckOrTokenExpiredError(finalError)) {
            throw buildHelpfulAppCheckException(finalError)
        }
        throw finalError
    }

    private fun splitIntoParagraphChunks(text: String, maxWordsPerChunk: Int): List<String> {
        val paragraphs = text.split(Regex("""\n\s*\n""")).map { it.trim() }.filter { it.isNotBlank() }
        if (paragraphs.isEmpty()) return listOf(text)

        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        var currentWords = 0

        for (para in paragraphs) {
            val words = para.split(Regex("""\s+""")).count { it.isNotBlank() }
            if (currentWords > 0 && currentWords + words > maxWordsPerChunk) {
                chunks.add(current.toString().trim())
                current.clear()
                currentWords = 0
            }
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(para)
            currentWords += words
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    private fun extractPcmFromAudioPart(bytes: ByteArray, mimeType: String): ParsedPcm {
        val rateMatch = Regex("""rate=(\d+)""").find(mimeType)
        val parsedRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24_000

        // Check if already a RIFF/WAVE container
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            val headerBuf = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
            val channels = headerBuf.getShort(22).toInt().coerceAtLeast(1)
            val sampleRate = headerBuf.getInt(24).coerceAtLeast(8000)
            val bits = headerBuf.getShort(34).toInt().coerceAtLeast(8)
            val dataOffset = findWavDataOffset(bytes)
            val pcm = bytes.copyOfRange(dataOffset, bytes.size)
            return ParsedPcm(pcm, sampleRate, channels, bits)
        }

        // Raw L16 PCM
        return ParsedPcm(bytes, parsedRate, 1, 16)
    }

    private fun findWavDataOffset(wav: ByteArray): Int {
        var idx = 12
        while (idx + 8 < wav.size) {
            val id = String(wav, idx, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(wav, idx + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (id == "data") {
                return (idx + 8).coerceAtMost(wav.size)
            }
            idx += 8 + chunkSize.coerceAtLeast(0)
        }
        return 44.coerceAtMost(wav.size)
    }

    private fun wrapPcmInWavHeader(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val totalDataLen = pcmData.size + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort()) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return header + pcmData
    }

    private fun isValidWavFile(file: File): Boolean {
        if (!file.exists() || file.length() <= 44L) return false
        val header = ByteArray(12)
        file.inputStream().use { stream ->
            if (stream.read(header) < 12) return false
        }
        val riff = String(header, 0, 4, Charsets.US_ASCII)
        val wave = String(header, 8, 4, Charsets.US_ASCII)
        return riff == "RIFF" && wave == "WAVE"
    }

    private data class AudioChunk(val bytes: ByteArray, val mimeType: String)
    private data class ParsedPcm(
        val pcmBytes: ByteArray,
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int
    )

    companion object {
        private const val TAG = "NarrationGenerator"
    }
}
