package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.R
import com.example.core.model.ColorGradeSettings
import com.example.core.model.ExportSettings
import com.example.core.model.ProjectDocument
import com.example.core.model.VideoClip
import com.example.core.model.VideoTextOverlay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

data class VideoExportOutcome(
    val outputFile: File,
    val mediaStoreUri: Uri?,
    val fileSizeBytes: Long,
    val durationMs: Long
)

@OptIn(UnstableApi::class)
object VideoEngine {

    /**
     * Builds a 4x4 column-major RGB color matrix for Media3's GL pipeline so
     * Brightness, Contrast, Saturation, Exposure, Temperature, and Tint apply
     * identically in ExoPlayer preview and Media3 Transformer export.
     */
    fun buildColorMatrixEffect(grade: ColorGradeSettings): RgbMatrix {
        val m = build4x4ColorMatrix(grade)
        return object : RgbMatrix {
            override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = m
        }
    }

    private fun build4x4ColorMatrix(g: ColorGradeSettings): FloatArray {
        val contrast = g.contrast.coerceIn(0.2f, 2.5f)
        val sat = g.saturation.coerceIn(0f, 2.5f)
        val expGain = Math.pow(2.0, g.exposure.toDouble()).toFloat()
        val brightnessOffset = g.brightness * 0.5f + g.shadows * 0.08f + g.highlights * 0.08f

        // Warmth / Tint channel multipliers
        val rWarm = 1f + g.temperature * 0.25f - g.tint * 0.08f
        val gWarm = 1f + g.tint * 0.2f
        val bWarm = 1f - g.temperature * 0.25f - g.tint * 0.08f

        // Luminance weights for saturation
        val lr = 0.2126f
        val lg = 0.7152f
        val lb = 0.0722f
        val invSat = 1f - sat

        val sr = invSat * lr
        val sg = invSat * lg
        val sb = invSat * lb

        val r0 = (sr + sat) * contrast * expGain * rWarm
        val r1 = sg * contrast * expGain * rWarm
        val r2 = sb * contrast * expGain * rWarm

        val g0 = sr * contrast * expGain * gWarm
        val g1 = (sg + sat) * contrast * expGain * gWarm
        val g2 = sb * contrast * expGain * gWarm

        val b0 = sr * contrast * expGain * bWarm
        val b1 = sg * contrast * expGain * bWarm
        val b2 = (sb + sat) * contrast * expGain * bWarm

        val offset = (0.5f * (1f - contrast)) + brightnessOffset

        // OpenGL column-major 4x4 matrix
        return floatArrayOf(
            r0, g0, b0, 0f,
            r1, g1, b1, 0f,
            r2, g2, b2, 0f,
            offset, offset, offset, 1f
        )
    }

    fun buildPreviewEffectsForClip(clip: VideoClip, targetHeight: Int = 720): List<Effect> {
        val effects = mutableListOf<Effect>()
        if (clip.scale != 1f || clip.rotationDeg != 0f) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(clip.scale.coerceIn(0.2f, 3f), clip.scale.coerceIn(0.2f, 3f))
                    .setRotationDegrees(clip.rotationDeg)
                    .build()
            )
        }
        effects.add(buildColorMatrixEffect(clip.colorGrade))
        if (targetHeight > 0) {
            effects.add(Presentation.createForHeight(targetHeight))
        }
        return effects
    }

    fun renderTextOverlaysBitmap(
        context: Context,
        overlays: List<VideoTextOverlay>,
        width: Int,
        height: Int
    ): Bitmap? {
        if (overlays.isEmpty()) return null
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (overlay in overlays) {
            val typeface = resolveTypeface(context, overlay.fontChoice)
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = overlay.colorHex.toInt()
                textSize = (overlay.fontSizeSp * (width / 420f)).coerceAtLeast(18f)
                this.typeface = typeface
                letterSpacing = overlay.letterSpacing * 0.05f
                if (overlay.shadowEnabled) {
                    setShadowLayer(6f, 2f, 2f, Color.BLACK)
                }
            }
            val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(
                overlay.text, 0, overlay.text.length, textPaint, maxTextWidth
            ).build()
            val cx = overlay.posX * width
            val cy = overlay.posY * height
            val left = (cx - layout.width / 2f).coerceIn(16f, (width - layout.width - 16f).coerceAtLeast(16f))
            val top = (cy - layout.height / 2f).coerceIn(16f, (height - layout.height - 16f).coerceAtLeast(16f))

            canvas.save()
            canvas.translate(left, top)
            if ((overlay.backgroundHex ushr 24) > 0) {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = overlay.backgroundHex.toInt()
                }
                canvas.drawRoundRect(
                    -16f, -10f,
                    layout.width + 16f, layout.height + 10f,
                    12f, 12f, bgPaint
                )
            }
            layout.draw(canvas)
            canvas.restore()
        }
        return bmp
    }

    fun resolveTypeface(context: Context, fontChoice: String): Typeface {
        val fontRes = when (fontChoice) {
            "INTER" -> R.font.inter
            "JETBRAINS_MONO" -> R.font.jetbrains_mono
            "PLAYFAIR_DISPLAY" -> R.font.playfair_display
            "PACIFICO" -> R.font.pacifico
            else -> R.font.space_grotesk
        }
        return runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    suspend fun exportVideoProject(
        context: Context,
        projectName: String,
        doc: ProjectDocument,
        exportSettings: ExportSettings,
        onProgress: (Float) -> Unit,
        onCancelHandle: (() -> Unit) -> Unit
    ): Result<VideoExportOutcome> {
        val clips = doc.videoClips
            .filter { it.uri.isNotBlank() }
            .sortedBy { it.timelineStartMs }

        if (clips.isEmpty()) {
            return Result.failure(IllegalStateException("Add at least one video or image clip to export."))
        }

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = projectName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "StudioExport" }
        val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        val editedItems = clips.map { clip ->
            val uri = Uri.parse(clip.uri)
            val itemBuilder = MediaItem.Builder().setUri(uri)
            if (clip.isImage) {
                itemBuilder.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(1000L))
            } else {
                itemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 250L))
                        .build()
                )
            }
            val videoEffects = buildPreviewEffectsForClip(clip, exportSettings.height).toMutableList()
            if (!clip.isImage && kotlin.math.abs(clip.speed - 1f) > 0.05f) {
                videoEffects.add(SpeedChangeEffect(clip.speed.coerceIn(0.25f, 4f)))
            }
            if (doc.textOverlays.isNotEmpty()) {
                val overlayBmp = renderTextOverlaysBitmap(
                    context,
                    doc.textOverlays,
                    exportSettings.width,
                    exportSettings.height
                )
                if (overlayBmp != null) {
                    videoEffects.add(
                        OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBmp)))
                    )
                }
            }
            EditedMediaItem.Builder(itemBuilder.build())
                .setFrameRate(exportSettings.fps)
                .setRemoveAudio(clip.volume <= 0.01f)
                .setEffects(Effects(emptyList<AudioProcessor>(), videoEffects))
                .build()
        }

        val sequence = EditedMediaItemSequence.Builder(editedItems).build()
        val composition = Composition.Builder(listOf(sequence)).build()

        val exportResult = runTransformerOnMain(
            context = context,
            composition = composition,
            outputPath = outFile.absolutePath,
            onProgress = onProgress,
            onCancelHandle = onCancelHandle
        )

        return exportResult.fold(
            onSuccess = { res ->
                val savedUri = MediaStoreHelper.saveFileToMediaStore(
                    context = context,
                    sourceFile = outFile,
                    displayName = "${safeName}_${System.currentTimeMillis()}.mp4",
                    mimeType = "video/mp4",
                    collectionType = "VIDEO"
                ).getOrNull()
                Result.success(
                    VideoExportOutcome(
                        outputFile = outFile,
                        mediaStoreUri = savedUri,
                        fileSizeBytes = outFile.length(),
                        durationMs = res.durationMs
                    )
                )
            },
            onFailure = { err -> Result.failure(err) }
        )
    }

    private suspend fun runTransformerOnMain(
        context: Context,
        composition: Composition,
        outputPath: String,
        onProgress: (Float) -> Unit,
        onCancelHandle: (() -> Unit) -> Unit
    ): Result<ExportResult> = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            var transformer: Transformer? = null
            var polling = true
            val progressHolder = ProgressHolder()

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    polling = false
                    onProgress(1f)
                    if (cont.isActive) cont.resume(Result.success(exportResult))
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    polling = false
                    if (cont.isActive) cont.resume(Result.failure(exportException))
                }
            }

            try {
                transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(listener)
                    .build()

                onCancelHandle {
                    mainHandler.post {
                        polling = false
                        transformer?.cancel()
                    }
                }

                cont.invokeOnCancellation {
                    mainHandler.post {
                        polling = false
                        transformer?.cancel()
                    }
                }

                transformer.start(composition, outputPath)

                val pollRunnable = object : Runnable {
                    override fun run() {
                        if (!polling) return
                        val state = transformer?.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED && polling) {
                            mainHandler.postDelayed(this, 250L)
                        }
                    }
                }
                mainHandler.postDelayed(pollRunnable, 250L)
            } catch (e: Exception) {
                polling = false
                if (cont.isActive) cont.resume(Result.failure(e))
            }
        }
    }
}
