package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.example.core.model.BlendModeOption
import com.example.core.model.ColorGradeSettings
import com.example.core.model.PhotoLayer
import com.example.core.model.PhotoLayerType
import com.example.core.model.PhotoShapeType
import com.example.core.model.ProjectDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class PhotoExportOutcome(
    val outputFile: File,
    val mediaStoreUri: Uri?,
    val fileSizeBytes: Long
)

object PhotoEngine {

    suspend fun renderComposite(
        context: Context,
        doc: ProjectDocument,
        maxDimension: Int = 1080
    ): Bitmap = withContext(Dispatchers.Default) {
        val aspect = doc.photoWidth.toFloat().coerceAtLeast(1f) / doc.photoHeight.toFloat().coerceAtLeast(1f)
        val outW: Int
        val outH: Int
        if (aspect >= 1f) {
            outW = maxDimension.coerceAtMost(doc.photoWidth.coerceAtLeast(256))
            outH = (outW / aspect).roundToInt().coerceAtLeast(64)
        } else {
            outH = maxDimension.coerceAtMost(doc.photoHeight.coerceAtLeast(256))
            outW = (outH * aspect).roundToInt().coerceAtLeast(64)
        }

        val composite = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composite)
        // Checkerboard subtle dark canvas background
        canvas.drawColor(Color.rgb(18, 21, 28))

        val visibleLayers = doc.photoLayers.filter { it.visible }
        for (layer in visibleLayers) {
            val layerBmp = renderSingleLayer(context, layer, outW, outH) ?: continue
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt()
                xfermode = PorterDuffXfermode(toPorterDuff(layer.blendMode))
            }
            canvas.save()
            val cx = layer.posX * outW
            val cy = layer.posY * outH
            canvas.translate(cx, cy)
            canvas.rotate(layer.rotationDeg)
            val sx = layer.scale * if (layer.flipHorizontal) -1f else 1f
            val sy = layer.scale * if (layer.flipVertical) -1f else 1f
            canvas.scale(sx, sy)
            canvas.drawBitmap(layerBmp, -outW / 2f, -outH / 2f, paint)
            canvas.restore()
            if (layerBmp !== composite) layerBmp.recycle()
        }

        // Apply global crop & perspective if customized
        val cLeft = (doc.photoCropLeft.coerceIn(0f, 0.9f) * outW).roundToInt()
        val cTop = (doc.photoCropTop.coerceIn(0f, 0.9f) * outH).roundToInt()
        val cRight = (doc.photoCropRight.coerceIn(doc.photoCropLeft + 0.1f, 1f) * outW).roundToInt()
        val cBottom = (doc.photoCropBottom.coerceIn(doc.photoCropTop + 0.1f, 1f) * outH).roundToInt()

        var finalBmp = if (cLeft > 0 || cTop > 0 || cRight < outW || cBottom < outH) {
            val cropped = Bitmap.createBitmap(
                composite,
                cLeft,
                cTop,
                (cRight - cLeft).coerceAtLeast(16),
                (cBottom - cTop).coerceAtLeast(16)
            )
            composite.recycle()
            cropped
        } else {
            composite
        }

        if (abs(doc.photoPerspectiveX) > 0.01f || abs(doc.photoPerspectiveY) > 0.01f) {
            finalBmp = applyPerspective(finalBmp, doc.photoPerspectiveX, doc.photoPerspectiveY)
        }

        finalBmp
    }

    private fun renderSingleLayer(
        context: Context,
        layer: PhotoLayer,
        width: Int,
        height: Int
    ): Bitmap? {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        when (layer.type) {
            PhotoLayerType.IMAGE -> {
                val src = loadScaledBitmap(context, layer.imageUri, width, height)
                if (src != null) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = ColorMatrixColorFilter(buildColorMatrix(layer.adjustments))
                    }
                    val scale = minOf(width.toFloat() / src.width, height.toFloat() / src.height)
                    val dw = src.width * scale
                    val dh = src.height * scale
                    val dst = RectF(
                        (width - dw) / 2f,
                        (height - dh) / 2f,
                        (width + dw) / 2f,
                        (height + dh) / 2f
                    )
                    canvas.drawBitmap(src, null, dst, paint)
                    src.recycle()
                }
            }

            PhotoLayerType.GRADIENT -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        layer.gradientStartHex.toInt(),
                        layer.gradientEndHex.toInt(),
                        Shader.TileMode.CLAMP
                    )
                    colorFilter = ColorMatrixColorFilter(buildColorMatrix(layer.adjustments))
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            }

            PhotoLayerType.SHAPE -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = layer.colorHex.toInt()
                    style = Paint.Style.FILL
                    colorFilter = ColorMatrixColorFilter(buildColorMatrix(layer.adjustments))
                }
                val padX = width * 0.25f
                val padY = height * 0.25f
                val rect = RectF(padX, padY, width - padX, height - padY)
                when (layer.shapeType) {
                    PhotoShapeType.RECTANGLE -> canvas.drawRect(rect, paint)
                    PhotoShapeType.ELLIPSE -> canvas.drawOval(rect, paint)
                    PhotoShapeType.ROUNDED_RECT -> canvas.drawRoundRect(rect, 32f, 32f, paint)
                    PhotoShapeType.LINE -> {
                        paint.strokeWidth = 14f
                        canvas.drawLine(padX, height / 2f, width - padX, height / 2f, paint)
                    }
                }
            }

            PhotoLayerType.TEXT -> {
                val text = layer.text.ifBlank { "Studio Text" }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = layer.colorHex.toInt()
                    textSize = (layer.fontSize * (width / 420f)).coerceAtLeast(24f)
                    typeface = VideoEngine.resolveTypeface(context, layer.fontChoice)
                    textAlign = Paint.Align.CENTER
                    colorFilter = ColorMatrixColorFilter(buildColorMatrix(layer.adjustments))
                }
                canvas.drawText(text, width / 2f, height / 2f, paint)
            }

            PhotoLayerType.BRUSH -> {
                // Strokes drawn below
            }
        }

        // Draw any brush / eraser strokes attached to this layer
        if (layer.strokes.isNotEmpty()) {
            for (stroke in layer.strokes) {
                if (stroke.points.size < 2) continue
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.first * width, first.second * height)
                for (i in 1 until stroke.points.size) {
                    val p = stroke.points[i]
                    path.lineTo(p.first * width, p.second * height)
                }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = (stroke.strokeWidthNorm * width).coerceAtLeast(4f)
                    if (stroke.isEraser) {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    } else {
                        color = stroke.colorHex.toInt()
                    }
                }
                canvas.drawPath(path, strokePaint)
            }
        }

        var processed = out
        val adj = layer.adjustments
        if (adj.blurRadius > 0.5f) {
            processed = fastBoxBlur(processed, adj.blurRadius.roundToInt().coerceIn(1, 18))
        }
        if (adj.noiseReduction > 0.15f) {
            processed = fastBoxBlur(processed, 1)
        }
        if (adj.sharpen > 0.08f) {
            processed = applySharpen(processed, adj.sharpen)
        }
        if (adj.vignette > 0.02f) {
            applyVignette(processed, adj.vignette)
        }
        if (layer.hasMask) {
            applyCircularMask(processed)
        }
        return processed
    }

    fun buildColorMatrix(g: ColorGradeSettings): ColorMatrix {
        val result = ColorMatrix()

        // Saturation
        val satMatrix = ColorMatrix().apply { setSaturation(g.saturation.coerceIn(0f, 2.5f)) }
        result.postConcat(satMatrix)

        // Contrast + Brightness + Exposure + Curves Mid + Temp + Tint
        val contrast = g.contrast.coerceIn(0.2f, 2.5f)
        val expGain = 2.0.pow(g.exposure.toDouble()).toFloat()
        val c = contrast * expGain
        val t = (0.5f * (1f - c) + g.brightness * 0.45f + g.curveMid * 0.35f) * 255f

        val rGain = (1f + g.temperature * 0.25f - g.tint * 0.08f) * c
        val gGain = (1f + g.tint * 0.2f) * c
        val bGain = (1f - g.temperature * 0.25f - g.tint * 0.08f) * c

        val shift = (g.highlights - g.shadows + g.curveHighlight - g.curveShadow) * 18f

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                rGain, 0f, 0f, 0f, t + shift,
                0f, gGain, 0f, 0f, t + shift,
                0f, 0f, bGain, 0f, t + shift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(toneMatrix)
        return result
    }

    private fun applyVignette(bmp: Bitmap, strength: Float) {
        val canvas = Canvas(bmp)
        val radius = maxOf(bmp.width, bmp.height) * 0.72f
        val alpha = (strength.coerceIn(0f, 1f) * 220).roundToInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                bmp.width / 2f,
                bmp.height / 2f,
                radius.coerceAtLeast(1f),
                intArrayOf(Color.TRANSPARENT, Color.argb(alpha / 3, 0, 0, 0), Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0.45f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), paint)
    }

    private fun applyCircularMask(bmp: Bitmap) {
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawOval(RectF(bmp.width * 0.08f, bmp.height * 0.08f, bmp.width * 0.92f, bmp.height * 0.92f), maskPaint)
        val xferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(bmp, 0f, 0f, xferPaint)
        val copyCanvas = Canvas(bmp)
        copyCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        copyCanvas.drawBitmap(out, 0f, 0f, null)
        out.recycle()
    }

    private fun applyPerspective(bmp: Bitmap, px: Float, py: Float): Bitmap {
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        val dx = px.coerceIn(-0.25f, 0.25f) * w
        val dy = py.coerceIn(-0.25f, 0.25f) * h
        val matrix = Matrix()
        val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        val dst = floatArrayOf(
            dx.coerceAtLeast(0f), dy.coerceAtLeast(0f),
            w - (-dx).coerceAtLeast(0f), (-dy).coerceAtLeast(0f),
            w - dx.coerceAtLeast(0f), h - (-dy).coerceAtLeast(0f),
            (-dx).coerceAtLeast(0f), h - dy.coerceAtLeast(0f)
        )
        matrix.setPolyToPoly(src, 0, dst, 0, 4)
        canvas.drawBitmap(bmp, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        bmp.recycle()
        return out
    }

    private fun fastBoxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        val div = (2 * radius + 1)

        // Horizontal pass
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0; var a = 0
                for (kx in -radius..radius) {
                    val sx = (x + kx).coerceIn(0, w - 1)
                    val c = pix[rowOffset + sx]
                    a += (c ushr 24) and 0xFF
                    r += (c ushr 16) and 0xFF
                    g += (c ushr 8) and 0xFF
                    b += c and 0xFF
                }
                out[rowOffset + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0; var g = 0; var b = 0; var a = 0
                for (ky in -radius..radius) {
                    val sy = (y + ky).coerceIn(0, h - 1)
                    val c = out[sy * w + x]
                    a += (c ushr 24) and 0xFF
                    r += (c ushr 16) and 0xFF
                    g += (c ushr 8) and 0xFF
                    b += c and 0xFF
                }
                pix[y * w + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pix, 0, w, 0, 0, w, h)
        src.recycle()
        return result
    }

    private fun applySharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val out = pix.copyOf()
        val k = amount.coerceIn(0f, 1f) * 1.2f

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val c = pix[idx]
                val up = pix[idx - w]
                val dn = pix[idx + w]
                val lf = pix[idx - 1]
                val rt = pix[idx + 1]

                val a = (c ushr 24) and 0xFF
                val r = (((c ushr 16) and 0xFF) * (1f + 4f * k) -
                    (((up ushr 16) and 0xFF) + ((dn ushr 16) and 0xFF) + ((lf ushr 16) and 0xFF) + ((rt ushr 16) and 0xFF)) * k)
                    .roundToInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * (1f + 4f * k) -
                    (((up ushr 8) and 0xFF) + ((dn ushr 8) and 0xFF) + ((lf ushr 8) and 0xFF) + ((rt ushr 8) and 0xFF)) * k)
                    .roundToInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * (1f + 4f * k) -
                    ((up and 0xFF) + (dn and 0xFF) + (lf and 0xFF) + (rt and 0xFF)) * k)
                    .roundToInt().coerceIn(0, 255)

                out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        src.recycle()
        return result
    }

    private fun loadScaledBitmap(context: Context, uriString: String, reqW: Int, reqH: Int): Bitmap? {
        if (uriString.isBlank()) return null
        return try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > reqW * 2 || bounds.outHeight / sample > reqH * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Exception) {
            null
        }
    }

    private fun toPorterDuff(mode: BlendModeOption): PorterDuff.Mode = when (mode) {
        BlendModeOption.NORMAL -> PorterDuff.Mode.SRC_OVER
        BlendModeOption.MULTIPLY -> PorterDuff.Mode.MULTIPLY
        BlendModeOption.SCREEN -> PorterDuff.Mode.SCREEN
        BlendModeOption.OVERLAY -> PorterDuff.Mode.OVERLAY
        BlendModeOption.DARKEN -> PorterDuff.Mode.DARKEN
        BlendModeOption.LIGHTEN -> PorterDuff.Mode.LIGHTEN
    }

    suspend fun exportPhotoProject(
        context: Context,
        projectName: String,
        doc: ProjectDocument,
        format: String, // PNG, JPEG, WEBP
        quality: Int
    ): Result<PhotoExportOutcome> = withContext(Dispatchers.IO) {
        try {
            val bmp = renderComposite(context, doc, maxDimension = maxOf(doc.photoWidth, doc.photoHeight).coerceAtMost(2160))
            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = projectName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "StudioPhoto" }
            val (ext, mime, compressFmt) = when (format.uppercase()) {
                "PNG" -> Triple("png", "image/png", Bitmap.CompressFormat.PNG)
                "WEBP" -> Triple("webp", "image/webp", Bitmap.CompressFormat.WEBP_LOSSY)
                else -> Triple("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
            }
            val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.$ext")
            FileOutputStream(outFile).use { stream ->
                bmp.compress(compressFmt, quality.coerceIn(10, 100), stream)
            }
            bmp.recycle()

            val uri = MediaStoreHelper.saveFileToMediaStore(
                context = context,
                sourceFile = outFile,
                displayName = "${safeName}_${System.currentTimeMillis()}.$ext",
                mimeType = mime,
                collectionType = "PHOTO"
            ).getOrNull()

            Result.success(PhotoExportOutcome(outFile, uri, outFile.length()))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
