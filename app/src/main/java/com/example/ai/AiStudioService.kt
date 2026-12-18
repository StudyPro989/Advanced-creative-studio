package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.model.ColorGradeSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class AiColorSuggestion(
    val title: String,
    val rationale: String,
    val grade: ColorGradeSettings
)

data class ExternalVideoProviderStatus(
    val configured: Boolean = false,
    val providerName: String = "External Video Diffusion Adapter",
    val statusMessage: String = "Text-to-Video and Image-to-Video require an external cloud video generation backend endpoint. Use Gemini AI Studio below to generate keyframes, storyboards, and scripts now."
)

/**
 * Provider-independent AI service interface backing the AI Creative Studio.
 */
interface AiStudioService {
    suspend fun streamAssistantReply(
        history: List<Content>,
        userPrompt: String,
        projectContextSummary: String,
        attachedImage: Bitmap?,
        onChunk: (String) -> Unit
    ): Result<String>

    suspend fun generateStructuredSubtitles(
        topicOrTranscript: String,
        durationMs: Long
    ): Result<List<SubtitleCue>>

    suspend fun suggestColorGrade(
        moodPrompt: String,
        referenceBitmap: Bitmap?
    ): Result<AiColorSuggestion>

    suspend fun generateImage(prompt: String): Result<Bitmap>

    suspend fun editImage(
        inputBitmap: Bitmap,
        instruction: String
    ): Result<Bitmap>

    suspend fun synthesizeSpeechToWav(
        context: Context,
        text: String,
        outFile: File
    ): Result<File>

    fun getVideoProviderStatus(): ExternalVideoProviderStatus
}

class FirebaseAiStudioService : AiStudioService {

    companion object {
        private const val TAG = "FirebaseAiStudio"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val IMAGE_TIMEOUT_MS = 60_000L
    }

    private val transientHttpRegex = Regex("\\b(?:429|503|504)\\b")
    private val nonTransientHttpRegex = Regex("\\b(?:400|401|403)\\b")
    private val transientPhrases = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val assistantInstruction = content {
        text(
            "You are the embedded Creative Director and technical editing assistant inside Ultimate Creative Studio on Android. " +
                "Provide crisp, practical guidance for Video editing (timelines, color grading, keyframes, transitions), " +
                "Photo editing (layers, blend modes, curves, masking), and Audio production (EQ, compression, voice cleanup). " +
                "When project context is provided, tailor your advice directly to the user's active timeline, layers, or tracks."
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = assistantInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val subtitleSchema = Schema.obj(
        properties = mapOf(
            "cues" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start timestamp in milliseconds"),
                        "endMs" to Schema.integer(description = "End timestamp in milliseconds"),
                        "text" to Schema.string(description = "Concise subtitle line")
                    )
                ),
                description = "Chronological subtitle cues"
            )
        )
    )

    private fun createSubtitleModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = subtitleSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primarySubtitleModel by lazy {
        createSubtitleModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackSubtitleModel by lazy {
        createSubtitleModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val colorGradeSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short name of the look"),
            "rationale" to Schema.string(description = "Why these adjustments fit"),
            "brightness" to Schema.double(description = "Range -0.4 to 0.4"),
            "contrast" to Schema.double(description = "Range 0.6 to 1.6"),
            "saturation" to Schema.double(description = "Range 0.2 to 1.6"),
            "exposure" to Schema.double(description = "Range -0.5 to 0.5"),
            "temperature" to Schema.double(description = "Range -0.5 to 0.5"),
            "tint" to Schema.double(description = "Range -0.3 to 0.3"),
            "highlights" to Schema.double(description = "Range -0.4 to 0.4"),
            "shadows" to Schema.double(description = "Range -0.4 to 0.4"),
            "vignette" to Schema.double(description = "Range 0.0 to 0.6")
        )
    )

    private fun createColorModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = colorGradeSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryColorModel by lazy {
        createColorModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackColorModel by lazy {
        createColorModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || nonTransientHttpRegex.containsMatchIn(msg)) return false
            return transientHttpRegex.containsMatchIn(msg) || transientPhrases.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to Flash-Lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary AI model transient failure; failing over to Flash-Lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun streamAssistantReply(
        history: List<Content>,
        userPrompt: String,
        projectContextSummary: String,
        attachedImage: Bitmap?,
        onChunk: (String) -> Unit
    ): Result<String> {
        return try {
            val fullPrompt = content("user") {
                if (projectContextSummary.isNotBlank()) {
                    text("Active Project Context:\n$projectContextSummary\n\n")
                }
                if (attachedImage != null) {
                    image(attachedImage)
                }
                text(userPrompt)
            }
            val resultText = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
                val chat = model.startChat(history = history)
                val acc = StringBuilder()
                chat.sendMessageStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onChunk(acc.toString())
                    }
                }
                acc.toString()
            }
            if (resultText.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty response."))
            } else {
                Result.success(resultText)
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("AI assistant timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Assistant stream failed", e)
            Result.failure(e)
        }
    }

    override suspend fun generateStructuredSubtitles(
        topicOrTranscript: String,
        durationMs: Long
    ): Result<List<SubtitleCue>> {
        return try {
            val safeDuration = durationMs.coerceAtLeast(6_000L)
            val prompt = "Create clean, punchy timed video subtitle cues covering 0ms to ${safeDuration}ms for this video script/topic:\n$topicOrTranscript"
            val jsonStr = runWithFallback(primarySubtitleModel, fallbackSubtitleModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            val root = JSONObject(jsonStr)
            val arr = root.getJSONArray("cues")
            val cues = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val s = o.optLong("startMs", i * 2500L).coerceIn(0L, safeDuration)
                val e = o.optLong("endMs", s + 2200L).coerceIn(s + 500L, safeDuration + 2000L)
                SubtitleCue(s, e, o.optString("text", ""))
            }.filter { it.text.isNotBlank() }
            Result.success(cues)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Subtitle generation timed out.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Subtitle generation failed", e)
            Result.failure(e)
        }
    }

    override suspend fun suggestColorGrade(
        moodPrompt: String,
        referenceBitmap: Bitmap?
    ): Result<AiColorSuggestion> {
        return try {
            val prompt = content {
                if (referenceBitmap != null) image(referenceBitmap)
                text("Suggest a professional color grade matching this creative direction: $moodPrompt")
            }
            val jsonStr = runWithFallback(primaryColorModel, fallbackColorModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            val o = JSONObject(jsonStr)
            val grade = ColorGradeSettings(
                brightness = o.optDouble("brightness", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                contrast = o.optDouble("contrast", 1.0).toFloat().coerceIn(0.4f, 1.8f),
                saturation = o.optDouble("saturation", 1.0).toFloat().coerceIn(0f, 1.8f),
                exposure = o.optDouble("exposure", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                temperature = o.optDouble("temperature", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                tint = o.optDouble("tint", 0.0).toFloat().coerceIn(-0.4f, 0.4f),
                highlights = o.optDouble("highlights", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                shadows = o.optDouble("shadows", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                vignette = o.optDouble("vignette", 0.15).toFloat().coerceIn(0f, 0.8f),
                lutName = o.optString("title", "AI Custom Grade")
            )
            Result.success(
                AiColorSuggestion(
                    title = o.optString("title", "AI Color Look"),
                    rationale = o.optString("rationale", ""),
                    grade = grade
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Color grade suggestion timed out.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Color grade suggestion failed", e)
            Result.failure(e)
        }
    }

    override suspend fun generateImage(prompt: String): Result<Bitmap> {
        return try {
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = imageModel.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("No image was returned by Gemini Nano Banana."))
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Image generation timed out after 60 seconds.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            Result.failure(e)
        }
    }

    override suspend fun editImage(inputBitmap: Bitmap, instruction: String): Result<Bitmap> {
        return try {
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = imageModel.generateContent(
                    content {
                        image(inputBitmap)
                        text(instruction)
                    }
                )
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("No edited image was returned by Gemini Nano Banana."))
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Image editing timed out after 60 seconds.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image edit failed", e)
            Result.failure(e)
        }
    }

    override suspend fun synthesizeSpeechToWav(
        context: Context,
        text: String,
        outFile: File
    ): Result<File> = suspendCancellableCoroutine { cont ->
        var tts: TextToSpeech? = null
        val utteranceId = "studio_tts_${System.currentTimeMillis()}"
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                if (cont.isActive) cont.resume(Result.failure(IllegalStateException("Android TextToSpeech engine unavailable.")))
                runCatching { tts?.shutdown() }
                return@TextToSpeech
            }
            tts?.language = Locale.US
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    runCatching { tts?.shutdown() }
                    if (cont.isActive) cont.resume(Result.success(outFile))
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    runCatching { tts?.shutdown() }
                    if (cont.isActive) cont.resume(Result.failure(IllegalStateException("Voice synthesis failed.")))
                }
            })
            outFile.parentFile?.mkdirs()
            val params = Bundle()
            val code = tts?.synthesizeToFile(text, params, outFile, utteranceId)
            if (code != TextToSpeech.SUCCESS) {
                runCatching { tts?.shutdown() }
                if (cont.isActive) cont.resume(Result.failure(IllegalStateException("Failed to queue voice synthesis.")))
            }
        }
        cont.invokeOnCancellation {
            runCatching { tts?.stop(); tts?.shutdown() }
        }
    }

    override fun getVideoProviderStatus(): ExternalVideoProviderStatus = ExternalVideoProviderStatus()
}
