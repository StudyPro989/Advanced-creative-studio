package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

data class DeviceVideoCapabilities(
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int,
    val supports1440p: Boolean,
    val supports4K: Boolean,
    val supports60Fps: Boolean,
    val encoderName: String
)

object MediaStoreHelper {

    fun probeVideoEncoderCapabilities(): DeviceVideoCapabilities {
        var maxW = 1920
        var maxH = 1080
        var maxFps = 30
        var encoderName = "Software / Default AVC"
        try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val avcEncoders = codecList.codecInfos.filter {
                it.isEncoder && it.supportedTypes.any { t -> t.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            }
            for (info in avcEncoders) {
                val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val videoCaps = caps.videoCapabilities ?: continue
                val wRange = videoCaps.supportedWidths
                val hRange = videoCaps.supportedHeights
                if (wRange.upper >= maxW && hRange.upper >= maxH) {
                    maxW = wRange.upper
                    maxH = hRange.upper
                    encoderName = info.name
                }
                val fps1080 = runCatching {
                    videoCaps.getSupportedFrameRatesFor(1920, 1080).upper.toInt()
                }.getOrDefault(30)
                if (fps1080 > maxFps) maxFps = fps1080
            }
        } catch (_: Exception) {
        }
        return DeviceVideoCapabilities(
            maxWidth = maxW,
            maxHeight = maxH,
            maxFps = maxFps,
            supports1440p = maxW >= 2560 && maxH >= 1440,
            supports4K = maxW >= 3840 && maxH >= 2160,
            supports60Fps = maxFps >= 60,
            encoderName = encoderName
        )
    }

    suspend fun saveFileToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        collectionType: String // VIDEO, PHOTO, AUDIO
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val (collection, relativeDir) = when (collectionType) {
                "VIDEO" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/CreativeStudio"
                "PHOTO" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/CreativeStudio"
                else -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/CreativeStudio"
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(collection, values)
                ?: return@withContext Result.failure(IllegalStateException("Failed to create MediaStore entry."))

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Failed to open MediaStore output stream."))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
