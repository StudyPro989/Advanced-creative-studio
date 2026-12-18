package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.AspectRatioOption
import com.example.core.model.AssetCategory
import com.example.core.model.BlendModeOption
import com.example.core.model.ColorGradeSettings
import com.example.core.model.ExportSettings
import com.example.core.model.KeyframePoint
import com.example.core.model.ProjectDocument
import com.example.core.model.TextAnimationType
import com.example.core.model.TransitionType
import com.example.core.model.VideoClip
import com.example.core.model.VideoTextOverlay
import com.example.data.local.AssetEntity
import com.example.data.local.PresetEntity
import com.example.media.DeviceVideoCapabilities
import com.example.ui.components.LabeledParameterSlider
import com.example.ui.components.StudioCard
import com.example.ui.components.formatDurationMs
import kotlin.math.roundToInt

@Composable
fun VideoTransformInspector(
    clip: VideoClip?,
    document: ProjectDocument,
    playheadMs: Long,
    onUpdateClip: (String, (VideoClip) -> VideoClip) -> Unit,
    onToggleStabilization: () -> Unit
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Optical Stabilization", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Applies crop-compensated stabilization flag on export",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = document.stabilizationEnabled,
                onCheckedChange = { onToggleStabilization() }
            )
        }

        if (clip == null) {
            Text(
                "Select a video or image clip on the timeline to edit trim, speed, transform, chroma key, transitions, and keyframes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        Text("Selected: ${clip.title}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

        if (!clip.isImage && clip.sourceDurationMs > 600L) {
            LabeledParameterSlider(
                label = "Trim In",
                value = clip.trimStartMs.toFloat(),
                valueRange = 0f..(clip.trimEndMs - 300L).coerceAtLeast(300L).toFloat(),
                onValueChange = { v ->
                    onUpdateClip(clip.id) { it.copy(trimStartMs = v.toLong()) }
                },
                formatValue = { formatDurationMs(it.toLong()) }
            )
            LabeledParameterSlider(
                label = "Trim Out",
                value = clip.trimEndMs.toFloat(),
                valueRange = (clip.trimStartMs + 300L).toFloat()..clip.sourceDurationMs.coerceAtLeast(600L).toFloat(),
                onValueChange = { v ->
                    onUpdateClip(clip.id) { it.copy(trimEndMs = v.toLong()) }
                },
                formatValue = { formatDurationMs(it.toLong()) }
            )
        }

        LabeledParameterSlider(
            label = "Clip Speed",
            value = clip.speed,
            valueRange = 0.25f..3.0f,
            onValueChange = { spd -> onUpdateClip(clip.id) { it.copy(speed = spd) } },
            formatValue = { "${String.format("%.2f", it)}x" }
        )

        LabeledParameterSlider(
            label = "Scale",
            value = clip.scale,
            valueRange = 0.4f..2.5f,
            onValueChange = { s -> onUpdateClip(clip.id) { it.copy(scale = s) } }
        )

        LabeledParameterSlider(
            label = "Rotation",
            value = clip.rotationDeg,
            valueRange = -180f..180f,
            onValueChange = { r -> onUpdateClip(clip.id) { it.copy(rotationDeg = r) } },
            formatValue = { "${it.roundToInt()}°" }
        )

        LabeledParameterSlider(
            label = "Opacity",
            value = clip.opacity,
            valueRange = 0.1f..1f,
            onValueChange = { o -> onUpdateClip(clip.id) { it.copy(opacity = o) } },
            formatValue = { "${(it * 100).roundToInt()}%" }
        )

        LabeledParameterSlider(
            label = "Clip Audio Volume",
            value = clip.volume,
            valueRange = 0f..1.5f,
            onValueChange = { v -> onUpdateClip(clip.id) { it.copy(volume = v) } },
            formatValue = { "${(it * 100).roundToInt()}%" }
        )

        Text("Transition", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(TransitionType.entries) { tr ->
                FilterChip(
                    selected = clip.transition == tr,
                    onClick = { onUpdateClip(clip.id) { it.copy(transition = tr) } },
                    label = { Text(tr.label) }
                )
            }
        }

        Text("Blend Mode", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BlendModeOption.entries) { bm ->
                FilterChip(
                    selected = clip.blendMode == bm,
                    onClick = { onUpdateClip(clip.id) { it.copy(blendMode = bm) } },
                    label = { Text(bm.label) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = clip.chromaKeyEnabled,
                onClick = { onUpdateClip(clip.id) { it.copy(chromaKeyEnabled = !it.chromaKeyEnabled) } },
                label = { Text("Chroma Key") }
            )
            FilterChip(
                selected = clip.maskEnabled,
                onClick = { onUpdateClip(clip.id) { it.copy(maskEnabled = !it.maskEnabled) } },
                label = { Text("Shape Mask") }
            )
            FilterChip(
                selected = clip.reversed,
                onClick = { onUpdateClip(clip.id) { it.copy(reversed = !it.reversed) } },
                label = { Text("Reverse") }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Keyframes (${clip.keyframes.size})",
                style = MaterialTheme.typography.labelLarge
            )
            OutlinedButton(
                onClick = {
                    val localMs = (playheadMs - clip.timelineStartMs).coerceAtLeast(0L)
                    val kf = KeyframePoint(
                        timeMs = localMs,
                        posX = clip.posX,
                        posY = clip.posY,
                        scale = clip.scale,
                        rotationDeg = clip.rotationDeg,
                        opacity = clip.opacity
                    )
                    onUpdateClip(clip.id) { it.copy(keyframes = it.keyframes + kf) }
                }
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Keyframe")
            }
        }
    }
}

@Composable
fun VideoColorInspector(
    clip: VideoClip?,
    presets: List<PresetEntity>,
    onUpdateClip: (String, (VideoClip) -> VideoClip) -> Unit,
    onApplyPreset: (PresetEntity) -> Unit
) {
    val scroll = rememberScrollState()
    val colorPresets = remember(presets) { presets.filter { it.category.startsWith("COLOR") } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Built-in LUTs & Color Presets", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(colorPresets, key = { it.id }) { preset ->
                FilterChip(
                    selected = clip?.colorGrade?.lutName == preset.name,
                    onClick = { onApplyPreset(preset) },
                    label = { Text(preset.name) },
                    leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
            }
        }

        if (clip == null) {
            Text(
                "Select a clip on the timeline to adjust its GL color matrix.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        val g = clip.colorGrade
        fun setGrade(fn: (ColorGradeSettings) -> ColorGradeSettings) {
            onUpdateClip(clip.id) { it.copy(colorGrade = fn(it.colorGrade)) }
        }

        LabeledParameterSlider("Brightness", g.brightness, -0.5f..0.5f, { v -> setGrade { it.copy(brightness = v) } })
        LabeledParameterSlider("Contrast", g.contrast, 0.3f..1.8f, { v -> setGrade { it.copy(contrast = v) } })
        LabeledParameterSlider("Saturation", g.saturation, 0f..2.0f, { v -> setGrade { it.copy(saturation = v) } })
        LabeledParameterSlider("Exposure", g.exposure, -0.8f..0.8f, { v -> setGrade { it.copy(exposure = v) } })
        LabeledParameterSlider("Temperature", g.temperature, -0.8f..0.8f, { v -> setGrade { it.copy(temperature = v) } })
        LabeledParameterSlider("Tint", g.tint, -0.5f..0.5f, { v -> setGrade { it.copy(tint = v) } })
        LabeledParameterSlider("Highlights", g.highlights, -0.5f..0.5f, { v -> setGrade { it.copy(highlights = v) } })
        LabeledParameterSlider("Shadows", g.shadows, -0.5f..0.5f, { v -> setGrade { it.copy(shadows = v) } })
        LabeledParameterSlider("Vignette", g.vignette, 0f..0.9f, { v -> setGrade { it.copy(vignette = v) } })
    }
}

@Composable
fun VideoTextInspector(
    overlays: List<VideoTextOverlay>,
    onAddTextOverlay: (String, Boolean) -> Unit,
    onUpdateTextOverlay: (String, (VideoTextOverlay) -> VideoTextOverlay) -> Unit,
    onDeleteTextOverlay: (String) -> Unit
) {
    val scroll = rememberScrollState()
    var newText by remember { mutableStateOf("") }
    val fontChoices = listOf(
        "SPACE_GROTESK" to "Grotesk",
        "INTER" to "Inter",
        "JETBRAINS_MONO" to "Mono",
        "PLAYFAIR_DISPLAY" to "Serif",
        "PACIFICO" to "Script"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = newText,
            onValueChange = { newText = it },
            label = { Text("Title or subtitle text") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onAddTextOverlay(newText.ifBlank { "CREATIVE STUDIO" }, false)
                    newText = ""
                },
                modifier = Modifier.testTag("add_video_title_button")
            ) {
                Icon(Icons.Default.Title, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Title")
            }
            OutlinedButton(
                onClick = {
                    onAddTextOverlay(newText.ifBlank { "Subtitled caption line" }, true)
                    newText = ""
                },
                modifier = Modifier.testTag("add_video_subtitle_button")
            ) {
                Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Subtitle")
            }
        }

        overlays.forEach { ov ->
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (ov.isSubtitle) "Subtitle Overlay" else "Title Overlay",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(onClick = { onDeleteTextOverlay(ov.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Overlay", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    OutlinedTextField(
                        value = ov.text,
                        onValueChange = { txt -> onUpdateTextOverlay(ov.id) { it.copy(text = txt) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(fontChoices) { (key, label) ->
                            FilterChip(
                                selected = ov.fontChoice == key,
                                onClick = { onUpdateTextOverlay(ov.id) { it.copy(fontChoice = key) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TextAnimationType.entries) { anim ->
                            FilterChip(
                                selected = ov.animation == anim,
                                onClick = { onUpdateTextOverlay(ov.id) { it.copy(animation = anim) } },
                                label = { Text(anim.label) }
                            )
                        }
                    }
                    LabeledParameterSlider(
                        label = "Font Size",
                        value = ov.fontSizeSp,
                        valueRange = 14f..54f,
                        onValueChange = { sz -> onUpdateTextOverlay(ov.id) { it.copy(fontSizeSp = sz) } },
                        formatValue = { "${it.roundToInt()}sp" }
                    )
                    LabeledParameterSlider(
                        label = "Vertical Position",
                        value = ov.posY,
                        valueRange = 0.1f..0.92f,
                        onValueChange = { y -> onUpdateTextOverlay(ov.id) { it.copy(posY = y) } },
                        formatValue = { "${(it * 100).roundToInt()}%" }
                    )
                    LabeledParameterSlider(
                        label = "End Time",
                        value = ov.endMs.toFloat(),
                        valueRange = (ov.startMs + 500L).toFloat()..30_000f,
                        onValueChange = { e -> onUpdateTextOverlay(ov.id) { it.copy(endMs = e.toLong()) } },
                        formatValue = { formatDurationMs(it.toLong()) }
                    )
                }
            }
        }
    }
}

@Composable
fun VideoAssetPickerDialog(
    assets: List<AssetEntity>,
    onDismiss: () -> Unit,
    onSelectAsset: (AssetEntity) -> Unit
) {
    val usable = remember(assets) {
        assets.filter {
            val cat = AssetCategory.fromRaw(it.category)
            cat == AssetCategory.VIDEO || cat == AssetCategory.IMAGE || cat == AssetCategory.STICKER
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Asset to Timeline") },
        text = {
            if (usable.isEmpty()) {
                Text("No imported video or image assets yet. Use the Import Media button or AI Image Generator.")
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(usable, key = { it.id }) { asset ->
                        StudioCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(asset.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(asset.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = {
                                    onSelectAsset(asset)
                                    onDismiss()
                                }) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Add")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun VideoExportConfigDialog(
    aspectRatio: AspectRatioOption,
    initialSettings: ExportSettings,
    capabilities: DeviceVideoCapabilities,
    onDismiss: () -> Unit,
    onConfirmExport: (ExportSettings) -> Unit
) {
    var selectedRes by remember { mutableStateOf("1080p") }
    var selectedFps by remember { mutableIntStateOf(initialSettings.fps.coerceAtMost(capabilities.maxFps)) }
    var bitrateMbps by remember { mutableFloatStateOf(initialSettings.videoBitrateMbps.toFloat()) }

    val resOptions = listOf(
        Triple("720p", 720, true),
        Triple("1080p", 1080, true),
        Triple("1440p", 1440, capabilities.supports1440p),
        Triple("4K", 2160, capabilities.supports4K)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export MP4 Video") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Encoder: ${capabilities.encoderName} • Aspect ${aspectRatio.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Resolution", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(resOptions) { (label, _, supported) ->
                        FilterChip(
                            selected = selectedRes == label,
                            enabled = supported,
                            onClick = { selectedRes = label },
                            label = { Text(if (supported) label else "$label (N/A)") }
                        )
                    }
                }
                Text("Frame Rate", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(24, 30, 60).forEach { fps ->
                        val ok = fps <= 30 || capabilities.supports60Fps
                        FilterChip(
                            selected = selectedFps == fps,
                            enabled = ok,
                            onClick = { selectedFps = fps },
                            label = { Text(if (ok) "${fps}fps" else "${fps}fps (N/A)") }
                        )
                    }
                }
                LabeledParameterSlider(
                    label = "Target Bitrate",
                    value = bitrateMbps,
                    valueRange = 4f..32f,
                    onValueChange = { bitrateMbps = it },
                    formatValue = { "${it.roundToInt()} Mbps" }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val baseShort = resOptions.first { it.first == selectedRes }.second
                    val ratio = aspectRatio.width.toFloat() / aspectRatio.height.toFloat()
                    val (w, h) = if (ratio >= 1f) {
                        ((baseShort * ratio).roundToInt() and 0xFFFE) to baseShort
                    } else {
                        baseShort to ((baseShort / ratio).roundToInt() and 0xFFFE)
                    }
                    onConfirmExport(
                        initialSettings.copy(
                            resolutionLabel = selectedRes,
                            width = w,
                            height = h,
                            fps = selectedFps,
                            videoBitrateMbps = bitrateMbps.roundToInt(),
                            format = "MP4"
                        )
                    )
                },
                modifier = Modifier.testTag("confirm_video_export_button")
            ) {
                Text("Render MP4")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
