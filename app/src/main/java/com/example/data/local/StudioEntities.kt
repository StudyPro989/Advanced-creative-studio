package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val projectType: String, // VIDEO, PHOTO, AUDIO
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Int = 30,
    val aspectRatio: String = "16:9",
    val thumbnailPath: String = "",
    val documentJson: String = "{}",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val lastSyncedAtMs: Long = 0L,
    val cloudDirty: Boolean = true
)

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String, // AssetCategory.name
    val localPath: String,
    val sourceUri: String,
    val mimeType: String,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val favorite: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastUsedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "export_records")
data class ExportRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val projectName: String,
    val mediaType: String, // VIDEO, PHOTO, AUDIO
    val format: String,
    val resolution: String,
    val outputUri: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String, // COLOR_GRADE, AUDIO_CHAIN, TEXT_STYLE
    val configJson: String,
    val builtIn: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)
