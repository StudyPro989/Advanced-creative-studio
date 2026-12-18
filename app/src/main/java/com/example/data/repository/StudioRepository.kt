package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.model.AspectRatioOption
import com.example.core.model.AssetCategory
import com.example.core.model.AudioDspChain
import com.example.core.model.ColorGradeSettings
import com.example.core.model.ExportSettings
import com.example.core.model.ProjectDocument
import com.example.core.model.ProjectJsonSerializer
import com.example.core.model.ProjectType
import com.example.data.cloud.CloudPreset
import com.example.data.cloud.CloudProject
import com.example.data.cloud.CloudSyncRepository
import com.example.data.cloud.CloudUserProfile
import com.example.data.local.AssetEntity
import com.example.data.local.ExportRecordEntity
import com.example.data.local.PresetEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.StudioDao
import com.example.data.local.StudioDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class StorageStats(
    val mediaBytes: Long,
    val databaseBytes: Long,
    val availableBytes: Long
)

data class StudioTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val projectType: ProjectType,
    val aspectRatio: AspectRatioOption,
    val fps: Int
)

class StudioRepository(
    private val context: Context,
    private val dao: StudioDao = StudioDatabase.getInstance(context).studioDao(),
    val cloudSync: CloudSyncRepository = CloudSyncRepository(context)
) {
    private val mediaDir: File by lazy {
        File(context.filesDir, "studio_media").apply { mkdirs() }
    }

    val projectsFlow: Flow<List<ProjectEntity>> = dao.observeProjects()
    val assetsFlow: Flow<List<AssetEntity>> = dao.observeAssets()
    val exportsFlow: Flow<List<ExportRecordEntity>> = dao.observeExports()
    val presetsFlow: Flow<List<PresetEntity>> = dao.observePresets()

    val builtInTemplates: List<StudioTemplate> = listOf(
        StudioTemplate(
            id = "tpl_cinema_16_9",
            title = "Cinema Widescreen Reel",
            subtitle = "1920x1080 • 24 FPS • Film Grade Ready",
            projectType = ProjectType.VIDEO,
            aspectRatio = AspectRatioOption.RATIO_16_9,
            fps = 24
        ),
        StudioTemplate(
            id = "tpl_short_9_16",
            title = "Vertical Short / Story",
            subtitle = "1080x1920 • 30 FPS • Social Cut",
            projectType = ProjectType.VIDEO,
            aspectRatio = AspectRatioOption.RATIO_9_16,
            fps = 30
        ),
        StudioTemplate(
            id = "tpl_photo_editorial",
            title = "Square Editorial Poster",
            subtitle = "1080x1080 • Multi-Layer Canvas",
            projectType = ProjectType.PHOTO,
            aspectRatio = AspectRatioOption.RATIO_1_1,
            fps = 30
        ),
        StudioTemplate(
            id = "tpl_podcast_daw",
            title = "Podcast & Voice Master",
            subtitle = "Multi-Track WAV • EQ + Compressor",
            projectType = ProjectType.AUDIO,
            aspectRatio = AspectRatioOption.RATIO_16_9,
            fps = 30
        )
    )

    suspend fun ensureBuiltInPresetsSeeded() = withContext(Dispatchers.IO) {
        if (dao.getPresetCount() > 0) return@withContext

        val colorPresets = listOf(
            "Neutral Studio" to ColorGradeSettings(lutName = "Neutral Studio"),
            "Teal & Orange Cinema" to ColorGradeSettings(
                contrast = 1.18f,
                saturation = 1.15f,
                temperature = 0.14f,
                tint = -0.06f,
                shadows = -0.12f,
                highlights = 0.08f,
                vignette = 0.25f,
                lutName = "Teal & Orange Cinema"
            ),
            "Cyber Cyan Noir" to ColorGradeSettings(
                contrast = 1.28f,
                saturation = 0.85f,
                temperature = -0.24f,
                tint = -0.08f,
                sharpen = 0.2f,
                vignette = 0.35f,
                lutName = "Cyber Cyan Noir"
            ),
            "Warm Analog 35mm" to ColorGradeSettings(
                exposure = 0.06f,
                contrast = 1.08f,
                saturation = 1.1f,
                temperature = 0.22f,
                shadows = 0.1f,
                vignette = 0.2f,
                lutName = "Warm Analog 35mm"
            ),
            "High-Key Editorial" to ColorGradeSettings(
                brightness = 0.08f,
                contrast = 1.12f,
                saturation = 0.92f,
                highlights = 0.15f,
                sharpen = 0.25f,
                lutName = "High-Key Editorial"
            )
        )

        colorPresets.forEachIndexed { idx, (name, grade) ->
            dao.upsertPreset(
                PresetEntity(
                    id = "builtin_color_$idx",
                    name = name,
                    category = "COLOR_GRADE",
                    configJson = ProjectJsonSerializer.colorGradeToJson(grade).toString(),
                    builtIn = true
                )
            )
        }

        val audioPresets = listOf(
            "Broadcast Voice" to AudioDspChain(
                eqLowDb = -2f,
                eqMidDb = 3.5f,
                eqHighDb = 2.5f,
                compressorRatio = 3.5f,
                compressorThresholdDb = -16f,
                limiterEnabled = true,
                noiseReduction = 0.35f,
                normalizePeak = true,
                voiceEnhance = true
            ),
            "Warm Studio Hall" to AudioDspChain(
                eqLowDb = 2f,
                eqMidDb = 0.5f,
                eqHighDb = -1f,
                reverbMix = 0.32f,
                delayMs = 120,
                delayFeedback = 0.2f,
                limiterEnabled = true
            ),
            "Crisp Podcast" to AudioDspChain(
                eqLowDb = -4f,
                eqMidDb = 2.5f,
                eqHighDb = 3f,
                compressorRatio = 4f,
                compressorThresholdDb = -18f,
                noiseReduction = 0.45f,
                normalizePeak = true,
                voiceEnhance = true
            )
        )

        audioPresets.forEachIndexed { idx, (name, dsp) ->
            dao.upsertPreset(
                PresetEntity(
                    id = "builtin_audio_$idx",
                    name = name,
                    category = "AUDIO_CHAIN",
                    configJson = ProjectJsonSerializer.dspToJson(dsp).toString(),
                    builtIn = true
                )
            )
        }
    }

    suspend fun createProject(
        name: String,
        type: ProjectType,
        aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
        fps: Int = 30
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val doc = ProjectDocument(
            aspectRatio = aspectRatio,
            fps = fps,
            photoWidth = aspectRatio.width,
            photoHeight = aspectRatio.height,
            exportSettings = ExportSettings(
                resolutionLabel = if (aspectRatio.height >= 1080) "1080p" else "720p",
                width = aspectRatio.width,
                height = aspectRatio.height,
                fps = fps
            )
        )
        val now = System.currentTimeMillis()
        val entity = ProjectEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Untitled ${type.label}" }.take(100),
            projectType = type.name,
            width = aspectRatio.width,
            height = aspectRatio.height,
            fps = fps,
            aspectRatio = aspectRatio.label,
            documentJson = ProjectJsonSerializer.toJson(doc),
            createdAtMs = now,
            updatedAtMs = now,
            cloudDirty = true
        )
        dao.upsertProject(entity)
        entity
    }

    suspend fun getProject(id: String): ProjectEntity? = withContext(Dispatchers.IO) {
        dao.getProjectById(id)
    }

    suspend fun saveProjectDocument(project: ProjectEntity, doc: ProjectDocument): ProjectEntity =
        withContext(Dispatchers.IO) {
            val updated = project.copy(
                width = doc.aspectRatio.width,
                height = doc.aspectRatio.height,
                fps = doc.fps,
                aspectRatio = doc.aspectRatio.label,
                documentJson = ProjectJsonSerializer.toJson(doc),
                updatedAtMs = System.currentTimeMillis(),
                cloudDirty = true
            )
            dao.upsertProject(updated)
            updated
        }

    suspend fun renameProject(projectId: String, newName: String) = withContext(Dispatchers.IO) {
        val existing = dao.getProjectById(projectId) ?: return@withContext
        val clean = newName.trim().ifBlank { return@withContext }.take(100)
        dao.upsertProject(
            existing.copy(
                name = clean,
                updatedAtMs = System.currentTimeMillis(),
                cloudDirty = true
            )
        )
    }

    suspend fun duplicateProject(projectId: String): ProjectEntity? = withContext(Dispatchers.IO) {
        val existing = dao.getProjectById(projectId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = existing.copy(
            id = UUID.randomUUID().toString(),
            name = "${existing.name} Copy".take(100),
            createdAtMs = now,
            updatedAtMs = now,
            lastSyncedAtMs = 0L,
            cloudDirty = true
        )
        dao.upsertProject(copy)
        copy
    }

    suspend fun deleteProject(projectId: String, deleteFromCloudIfSignedIn: Boolean = true) =
        withContext(Dispatchers.IO) {
            dao.deleteProjectById(projectId)
            if (deleteFromCloudIfSignedIn) {
                cloudSync.deleteCloudProject(projectId)
            }
        }

    suspend fun syncProjectToCloud(project: ProjectEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            val result = cloudSync.syncProject(
                projectId = project.id,
                project = CloudProject(
                    id = project.id,
                    name = project.name,
                    projectType = project.projectType,
                    width = project.width.toLong(),
                    height = project.height.toLong(),
                    fps = project.fps.toLong(),
                    aspectRatio = project.aspectRatio,
                    documentJson = project.documentJson,
                    localUpdatedAtMs = project.updatedAtMs
                )
            )
            if (result.isSuccess) {
                dao.upsertProject(
                    project.copy(
                        lastSyncedAtMs = System.currentTimeMillis(),
                        cloudDirty = false
                    )
                )
            }
            result
        }

    suspend fun restoreProjectsFromCloud(cloudProjects: List<CloudProject>) =
        withContext(Dispatchers.IO) {
            for (cloud in cloudProjects) {
                if (cloud.id.isBlank()) continue
                val local = dao.getProjectById(cloud.id)
                if (local == null || cloud.localUpdatedAtMs > local.updatedAtMs) {
                    dao.upsertProject(
                        ProjectEntity(
                            id = cloud.id,
                            name = cloud.name,
                            projectType = cloud.projectType,
                            width = cloud.width.toInt().coerceAtLeast(1),
                            height = cloud.height.toInt().coerceAtLeast(1),
                            fps = cloud.fps.toInt().coerceAtLeast(1),
                            aspectRatio = cloud.aspectRatio,
                            documentJson = cloud.documentJson,
                            createdAtMs = cloud.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            updatedAtMs = cloud.localUpdatedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis(),
                            lastSyncedAtMs = System.currentTimeMillis(),
                            cloudDirty = false
                        )
                    )
                }
            }
        }

    suspend fun syncUserProfile(
        uid: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
        darkTheme: Boolean,
        defaultQuality: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        cloudSync.upsertUserProfile(
            CloudUserProfile(
                id = uid,
                userId = uid,
                displayName = displayName,
                email = email,
                photoUrl = photoUrl,
                preferredTheme = if (darkTheme) "DARK" else "LIGHT",
                defaultExportQuality = defaultQuality
            )
        )
    }

    suspend fun importMediaFromUri(
        uri: Uri,
        forcedCategory: AssetCategory? = null
    ): Result<AssetEntity> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: guessMimeFromUri(uri)
            val displayName = queryDisplayName(uri) ?: "Asset_${System.currentTimeMillis().toString().takeLast(5)}"
            val category = forcedCategory ?: classifyMimeType(mimeType, displayName)
            val ext = extensionFromMimeOrName(mimeType, displayName)
            val assetId = UUID.randomUUID().toString()
            val outFile = File(mediaDir, "$assetId.$ext")

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))

            val sizeBytes = outFile.length()
            var durationMs = 0L
            var width = 0
            var height = 0

            if (category == AssetCategory.IMAGE || category == AssetCategory.STICKER) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(outFile.absolutePath, opts)
                width = opts.outWidth.coerceAtLeast(0)
                height = opts.outHeight.coerceAtLeast(0)
            } else if (category == AssetCategory.VIDEO || category == AssetCategory.AUDIO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(outFile.absolutePath)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                } catch (_: Exception) {
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            }

            val asset = AssetEntity(
                id = assetId,
                name = displayName,
                category = category.name,
                localPath = outFile.absolutePath,
                sourceUri = Uri.fromFile(outFile).toString(),
                mimeType = mimeType,
                durationMs = durationMs,
                width = width,
                height = height,
                sizeBytes = sizeBytes
            )
            dao.upsertAsset(asset)
            Result.success(asset)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveBitmapAsAsset(
        bitmap: Bitmap,
        name: String,
        category: AssetCategory = AssetCategory.IMAGE
    ): AssetEntity = withContext(Dispatchers.IO) {
        val assetId = UUID.randomUUID().toString()
        val outFile = File(mediaDir, "$assetId.png")
        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val asset = AssetEntity(
            id = assetId,
            name = name,
            category = category.name,
            localPath = outFile.absolutePath,
            sourceUri = Uri.fromFile(outFile).toString(),
            mimeType = "image/png",
            width = bitmap.width,
            height = bitmap.height,
            sizeBytes = outFile.length()
        )
        dao.upsertAsset(asset)
        asset
    }

    suspend fun saveFileAsAsset(
        file: File,
        name: String,
        category: AssetCategory,
        mimeType: String,
        durationMs: Long = 0L,
        width: Int = 0,
        height: Int = 0
    ): AssetEntity = withContext(Dispatchers.IO) {
        val assetId = UUID.randomUUID().toString()
        val asset = AssetEntity(
            id = assetId,
            name = name,
            category = category.name,
            localPath = file.absolutePath,
            sourceUri = Uri.fromFile(file).toString(),
            mimeType = mimeType,
            durationMs = durationMs,
            width = width,
            height = height,
            sizeBytes = file.length()
        )
        dao.upsertAsset(asset)
        asset
    }

    suspend fun renameAsset(assetId: String, newName: String) = withContext(Dispatchers.IO) {
        val existing = dao.getAssetById(assetId) ?: return@withContext
        val clean = newName.trim().ifBlank { return@withContext }.take(80)
        dao.upsertAsset(existing.copy(name = clean))
    }

    suspend fun toggleAssetFavorite(assetId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getAssetById(assetId) ?: return@withContext
        dao.upsertAsset(existing.copy(favorite = !existing.favorite))
    }

    suspend fun deleteAsset(assetId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getAssetById(assetId)
        if (existing != null && existing.localPath.isNotBlank()) {
            runCatching { File(existing.localPath).delete() }
        }
        dao.deleteAssetById(assetId)
    }

    suspend fun recordExport(
        projectId: String,
        projectName: String,
        mediaType: ProjectType,
        format: String,
        resolution: String,
        outputUri: String,
        sizeBytes: Long,
        durationMs: Long = 0L
    ) = withContext(Dispatchers.IO) {
        dao.insertExport(
            ExportRecordEntity(
                projectId = projectId,
                projectName = projectName,
                mediaType = mediaType.name,
                format = format,
                resolution = resolution,
                outputUri = outputUri,
                sizeBytes = sizeBytes,
                durationMs = durationMs
            )
        )
    }

    suspend fun saveCustomPreset(
        name: String,
        category: String,
        configJson: String,
        syncCloud: Boolean = true
    ): PresetEntity = withContext(Dispatchers.IO) {
        val preset = PresetEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Custom Preset" }.take(80),
            category = category,
            configJson = configJson,
            builtIn = false
        )
        dao.upsertPreset(preset)
        if (syncCloud) {
            cloudSync.syncPreset(
                preset.id,
                CloudPreset(
                    id = preset.id,
                    name = preset.name,
                    category = preset.category,
                    configJson = preset.configJson
                )
            )
        }
        preset
    }

    suspend fun computeStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val mediaBytes = mediaDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val dbFile = context.getDatabasePath("creative_studio.db")
        val dbBytes = if (dbFile.exists()) dbFile.length() else 0L
        val available = context.filesDir.usableSpace
        StorageStats(
            mediaBytes = mediaBytes,
            databaseBytes = dbBytes,
            availableBytes = available
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun guessMimeFromUri(uri: Uri): String {
        val str = uri.toString().lowercase()
        return when {
            str.endsWith(".mp4") || str.endsWith(".mov") || str.endsWith(".webm") -> "video/mp4"
            str.endsWith(".mp3") -> "audio/mpeg"
            str.endsWith(".wav") -> "audio/wav"
            str.endsWith(".m4a") || str.endsWith(".aac") -> "audio/mp4"
            str.endsWith(".ogg") -> "audio/ogg"
            str.endsWith(".png") -> "image/png"
            str.endsWith(".webp") -> "image/webp"
            str.endsWith(".gif") -> "image/gif"
            else -> "application/octet-stream"
        }
    }

    private fun classifyMimeType(mime: String, name: String): AssetCategory {
        val m = mime.lowercase()
        val n = name.lowercase()
        return when {
            m.startsWith("video/") -> AssetCategory.VIDEO
            m.startsWith("audio/") -> AssetCategory.AUDIO
            m.startsWith("image/") -> AssetCategory.IMAGE
            n.endsWith(".ttf") || n.endsWith(".otf") -> AssetCategory.FONT
            n.endsWith(".cube") -> AssetCategory.LUT
            else -> AssetCategory.IMAGE
        }
    }

    private fun extensionFromMimeOrName(mime: String, name: String): String {
        val dotExt = name.substringAfterLast('.', "").lowercase()
        if (dotExt.length in 2..5 && dotExt.all { it.isLetterOrDigit() }) return dotExt
        return when {
            mime.contains("mp4") -> "mp4"
            mime.contains("quicktime") -> "mov"
            mime.contains("webm") -> "webm"
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            mime.contains("gif") -> "gif"
            mime.contains("wav") -> "wav"
            mime.contains("mpeg") -> "mp3"
            mime.contains("ogg") -> "ogg"
            else -> "dat"
        }
    }
}
