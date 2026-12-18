package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredTheme: String = "DARK",
    val defaultExportQuality: String = "HIGH",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val safeName = displayName.trim().ifBlank { "Creator" }.take(80)
        return mapOf(
            "userId" to uid,
            "displayName" to safeName,
            "email" to email?.take(120),
            "photoUrl" to photoUrl?.take(500),
            "preferredTheme" to if (preferredTheme == "LIGHT") "LIGHT" else "DARK",
            "defaultExportQuality" to if (defaultExportQuality in listOf("MEDIUM", "HIGH", "MAX")) defaultExportQuality else "HIGH",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }.mapValues { it.value!! }
    }

    fun toUpdateMap(): Map<String, Any> {
        val safeName = displayName.trim().ifBlank { "Creator" }.take(80)
        return mapOf(
            "displayName" to safeName,
            "email" to email?.take(120),
            "photoUrl" to photoUrl?.take(500),
            "preferredTheme" to if (preferredTheme == "LIGHT") "LIGHT" else "DARK",
            "defaultExportQuality" to if (defaultExportQuality in listOf("MEDIUM", "HIGH", "MAX")) defaultExportQuality else "HIGH",
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }.mapValues { it.value!! }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val projectType: String = "VIDEO",
    val width: Long = 1920L,
    val height: Long = 1080L,
    val fps: Long = 30L,
    val aspectRatio: String = "16:9",
    val documentJson: String = "{}",
    val localUpdatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().ifBlank { "Untitled Project" }.take(100),
        "projectType" to if (projectType in listOf("VIDEO", "PHOTO", "AUDIO")) projectType else "VIDEO",
        "width" to width.coerceIn(1L, 7680L),
        "height" to height.coerceIn(1L, 4320L),
        "fps" to fps.coerceIn(1L, 120L),
        "aspectRatio" to aspectRatio.trim().ifBlank { "16:9" }.take(20),
        "documentJson" to documentJson.take(790_000),
        "localUpdatedAtMs" to localUpdatedAtMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifBlank { "Untitled Project" }.take(100),
        "projectType" to if (projectType in listOf("VIDEO", "PHOTO", "AUDIO")) projectType else "VIDEO",
        "width" to width.coerceIn(1L, 7680L),
        "height" to height.coerceIn(1L, 4320L),
        "fps" to fps.coerceIn(1L, 120L),
        "aspectRatio" to aspectRatio.trim().ifBlank { "16:9" }.take(20),
        "documentJson" to documentJson.take(790_000),
        "localUpdatedAtMs" to localUpdatedAtMs.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "COLOR_GRADE",
    val configJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().ifBlank { "Custom Preset" }.take(80),
        "category" to if (category in listOf("COLOR_GRADE", "AUDIO_CHAIN", "TEXT_STYLE")) category else "COLOR_GRADE",
        "configJson" to configJson.ifBlank { "{}" }.take(19_500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
