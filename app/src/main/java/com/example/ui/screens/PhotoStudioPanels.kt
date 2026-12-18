package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.AssetCategory
import com.example.core.model.BlendModeOption
import com.example.core.model.ColorGradeSettings
import com.example.core.model.PhotoLayer
import com.example.core.model.PhotoLayerType
import com.example.core.model.PhotoShapeType
import com.example.core.model.ProjectDocument
import com.example.data.local.AssetEntity
import com.example.data.local.PresetEntity
import com.example.ui.components.LabeledParameterSlider
import com.example.ui.components.StudioCard
import kotlin.math.roundToInt

@Composable
fun PhotoLayersInspector(
    layers: List<PhotoLayer>,
    selectedLayer: PhotoLayer?,
    onImportImage: () -> Unit,
    onPickFromAssets: () -> Unit,
    onAddTextLayer: (String) -> Unit,
    onAddShapeLayer: (PhotoShapeType) -> Unit,
    onAddGradientLayer: () -> Unit,
    onAddBrushLayer: () -> Unit,
    onSelectLayer: (String?) -> Unit,
    onUpdateLayer: (String, (PhotoLayer) -> PhotoLayer) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onMoveLayer: (String, Int) -> Unit
) {
    val scroll = rememberScrollState()
    var textPrompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Button(
                    onClick = onImportImage,
                    modifier = Modifier.testTag("photo_import_image_button")
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import")
                }
            }
            item {
                OutlinedButton(onClick = onPickFromAssets) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Assets")
                }
            }
            item {
                OutlinedButton(onClick = { onAddShapeLayer(PhotoShapeType.ROUNDED_RECT) }) {
                    Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Shape")
                }
            }
            item {
                OutlinedButton(onClick = onAddGradientLayer) {
                    Icon(Icons.Default.Gradient, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Gradient")
                }
            }
            item {
                OutlinedButton(onClick = onAddBrushLayer) {
                    Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Paint Layer")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = textPrompt,
                onValueChange = { textPrompt = it },
                label = { Text("New text layer") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                onAddTextLayer(textPrompt.ifBlank { "STUDIO" })
                textPrompt = ""
            }) {
                Icon(Icons.Default.Title, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add")
            }
        }

        Text("Layer Stack (${layers.size})", style = MaterialTheme.typography.labelLarge)
        layers.reversed().forEach { layer ->
            val selected = layer.id == selectedLayer?.id
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectLayer(layer.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onUpdateLayer(layer.id) { it.copy(visible = !it.visible) } }) {
                        Icon(
                            if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle Visibility",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(layer.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(
                            "${layer.type.name} • ${(layer.opacity * 100).roundToInt()}% • ${layer.blendMode.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onUpdateLayer(layer.id) { it.copy(locked = !it.locked) } }) {
                        Icon(
                            if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "Toggle Lock",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { onMoveLayer(layer.id, 1) }) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onMoveLayer(layer.id, -1) }) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDuplicateLayer(layer.id) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDeleteLayer(layer.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (selectedLayer != null) {
            Text(
                "Selected Layer Properties",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            LabeledParameterSlider(
                label = "Opacity",
                value = selectedLayer.opacity,
                valueRange = 0f..1f,
                onValueChange = { o -> onUpdateLayer(selectedLayer.id) { it.copy(opacity = o) } },
                formatValue = { "${(it * 100).roundToInt()}%" }
            )
            LabeledParameterSlider(
                label = "Scale",
                value = selectedLayer.scale,
                valueRange = 0.25f..2.5f,
                onValueChange = { s -> onUpdateLayer(selectedLayer.id) { it.copy(scale = s) } }
            )
            LabeledParameterSlider(
                label = "Rotation",
                value = selectedLayer.rotationDeg,
                valueRange = -180f..180f,
                onValueChange = { r -> onUpdateLayer(selectedLayer.id) { it.copy(rotationDeg = r) } },
                formatValue = { "${it.roundToInt()}°" }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedLayer.flipHorizontal,
                    onClick = { onUpdateLayer(selectedLayer.id) { it.copy(flipHorizontal = !it.flipHorizontal) } },
                    label = { Text("Flip H") },
                    leadingIcon = { Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
                FilterChip(
                    selected = selectedLayer.flipVertical,
                    onClick = { onUpdateLayer(selectedLayer.id) { it.copy(flipVertical = !it.flipVertical) } },
                    label = { Text("Flip V") }
                )
                FilterChip(
                    selected = selectedLayer.hasMask,
                    onClick = { onUpdateLayer(selectedLayer.id) { it.copy(hasMask = !it.hasMask) } },
                    label = { Text("Circular Mask") }
                )
            }
            Text("Blend Mode", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BlendModeOption.entries) { bm ->
                    FilterChip(
                        selected = selectedLayer.blendMode == bm,
                        onClick = { onUpdateLayer(selectedLayer.id) { it.copy(blendMode = bm) } },
                        label = { Text(bm.label) }
                    )
                }
            }
            if (selectedLayer.type == PhotoLayerType.TEXT) {
                OutlinedTextField(
                    value = selectedLayer.text,
                    onValueChange = { t -> onUpdateLayer(selectedLayer.id) { it.copy(text = t) } },
                    label = { Text("Layer Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun PhotoAdjustmentsInspector(
    selectedLayer: PhotoLayer?,
    presets: List<PresetEntity>,
    onUpdateLayer: (String, (PhotoLayer) -> PhotoLayer) -> Unit,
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
        Text("Color & Look Presets", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(colorPresets, key = { it.id }) { preset ->
                FilterChip(
                    selected = selectedLayer?.adjustments?.lutName == preset.name,
                    onClick = { onApplyPreset(preset) },
                    label = { Text(preset.name) },
                    leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
            }
        }

        if (selectedLayer == null) {
            Text(
                "Add or select an image or shape layer to adjust exposure, curves, sharpen, blur, vignette, and noise reduction.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        val g = selectedLayer.adjustments
        fun setAdj(fn: (ColorGradeSettings) -> ColorGradeSettings) {
            onUpdateLayer(selectedLayer.id) { it.copy(adjustments = fn(it.adjustments)) }
        }

        LabeledParameterSlider("Exposure", g.exposure, -0.8f..0.8f, { v -> setAdj { it.copy(exposure = v) } })
        LabeledParameterSlider("Brightness", g.brightness, -0.5f..0.5f, { v -> setAdj { it.copy(brightness = v) } })
        LabeledParameterSlider("Contrast", g.contrast, 0.3f..1.8f, { v -> setAdj { it.copy(contrast = v) } })
        LabeledParameterSlider("Saturation", g.saturation, 0f..2.0f, { v -> setAdj { it.copy(saturation = v) } })
        LabeledParameterSlider("Temperature", g.temperature, -0.8f..0.8f, { v -> setAdj { it.copy(temperature = v) } })
        LabeledParameterSlider("Tint", g.tint, -0.5f..0.5f, { v -> setAdj { it.copy(tint = v) } })
        LabeledParameterSlider("Curves: Shadow", g.curveShadow, -0.4f..0.4f, { v -> setAdj { it.copy(curveShadow = v) } })
        LabeledParameterSlider("Curves: Midtones", g.curveMid, -0.4f..0.4f, { v -> setAdj { it.copy(curveMid = v) } })
        LabeledParameterSlider("Curves: Highlights", g.curveHighlight, -0.4f..0.4f, { v -> setAdj { it.copy(curveHighlight = v) } })
        LabeledParameterSlider("Sharpen", g.sharpen, 0f..1f, { v -> setAdj { it.copy(sharpen = v) } })
        LabeledParameterSlider("Gaussian / Box Blur", g.blurRadius, 0f..16f, { v -> setAdj { it.copy(blurRadius = v) } })
        LabeledParameterSlider("Vignette", g.vignette, 0f..1f, { v -> setAdj { it.copy(vignette = v) } })
        LabeledParameterSlider("Noise Reduction", g.noiseReduction, 0f..1f, { v -> setAdj { it.copy(noiseReduction = v) } })
    }
}

@Composable
fun PhotoCropPerspectiveInspector(
    document: ProjectDocument,
    onUpdateCropAndPerspective: (Float, Float, Float, Float, Float, Float) -> Unit
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Canvas Crop & Perspective Warp", style = MaterialTheme.typography.titleSmall)
        LabeledParameterSlider(
            label = "Crop Left",
            value = document.photoCropLeft,
            valueRange = 0f..0.45f,
            onValueChange = { v ->
                onUpdateCropAndPerspective(v, document.photoCropTop, document.photoCropRight, document.photoCropBottom, document.photoPerspectiveX, document.photoPerspectiveY)
            },
            formatValue = { "${(it * 100).roundToInt()}%" }
        )
        LabeledParameterSlider(
            label = "Crop Top",
            value = document.photoCropTop,
            valueRange = 0f..0.45f,
            onValueChange = { v ->
                onUpdateCropAndPerspective(document.photoCropLeft, v, document.photoCropRight, document.photoCropBottom, document.photoPerspectiveX, document.photoPerspectiveY)
            },
            formatValue = { "${(it * 100).roundToInt()}%" }
        )
        LabeledParameterSlider(
            label = "Crop Right",
            value = document.photoCropRight,
            valueRange = 0.55f..1f,
            onValueChange = { v ->
                onUpdateCropAndPerspective(document.photoCropLeft, document.photoCropTop, v, document.photoCropBottom, document.photoPerspectiveX, document.photoPerspectiveY)
            },
            formatValue = { "${(it * 100).roundToInt()}%" }
        )
        LabeledParameterSlider(
            label = "Crop Bottom",
            value = document.photoCropBottom,
            valueRange = 0.55f..1f,
            onValueChange = { v ->
                onUpdateCropAndPerspective(document.photoCropLeft, document.photoCropTop, document.photoCropRight, v, document.photoPerspectiveX, document.photoPerspectiveY)
            },
            formatValue = { "${(it * 100).roundToInt()}%" }
        )
        LabeledParameterSlider(
            label = "Perspective Horizontal",
            value = document.photoPerspectiveX,
            valueRange = -0.25f..0.25f,
            onValueChange = { v ->
                onUpdateCropAndPerspective(document.photoCropLeft, document.photoCropTop, document.photoCropRight, document.photoCropBottom, v, document.photoPerspectiveY)
            }
        )
        LabeledParameterSlider(
            label = "Perspective Vertical",
            value = document.photoPerspectiveY,
            valueRange = -0.25f..0.25f,
            onValueChange = { v ->
                onUpdateCropAndPerspective(document.photoCropLeft, document.photoCropTop, document.photoCropRight, document.photoCropBottom, document.photoPerspectiveX, v)
            }
        )
        OutlinedButton(onClick = { onUpdateCropAndPerspective(0f, 0f, 1f, 1f, 0f, 0f) }) {
            Text("Reset Crop & Perspective")
        }
    }
}

@Composable
fun PhotoAssetPickerDialog(
    assets: List<AssetEntity>,
    onDismiss: () -> Unit,
    onSelectAsset: (AssetEntity) -> Unit
) {
    val images = remember(assets) {
        assets.filter {
            val cat = AssetCategory.fromRaw(it.category)
            cat == AssetCategory.IMAGE || cat == AssetCategory.STICKER
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Image Asset to Canvas") },
        text = {
            if (images.isEmpty()) {
                Text("No image assets imported yet. Tap Import or generate artwork in AI Studio.")
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(images, key = { it.id }) { asset ->
                        StudioCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(asset.name, modifier = Modifier.weight(1f), maxLines = 1)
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
fun PhotoExportConfigDialog(
    onDismiss: () -> Unit,
    onConfirmExport: (String, Int) -> Unit
) {
    var format by remember { mutableStateOf("PNG") }
    var quality by remember { mutableFloatStateOf(95f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Composite Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Output Format", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("PNG", "JPEG", "WEBP").forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt) }
                        )
                    }
                }
                if (format != "PNG") {
                    LabeledParameterSlider(
                        label = "Compression Quality",
                        value = quality,
                        valueRange = 50f..100f,
                        onValueChange = { quality = it },
                        formatValue = { "${it.roundToInt()}%" }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmExport(format, quality.roundToInt()) },
                modifier = Modifier.testTag("confirm_photo_export_button")
            ) {
                Text("Export $format")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
