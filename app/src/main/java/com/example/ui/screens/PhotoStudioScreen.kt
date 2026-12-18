package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.BrushStroke
import com.example.core.model.PhotoLayer
import com.example.core.model.PhotoSelectionTool
import com.example.core.model.PhotoShapeType
import com.example.core.model.ProjectDocument
import com.example.data.local.AssetEntity
import com.example.data.local.PresetEntity
import com.example.ui.components.StudioEditorTopBar
import kotlin.math.abs
import kotlin.math.min

@Composable
fun PhotoStudioScreen(
    projectName: String,
    document: ProjectDocument,
    previewBitmap: Bitmap?,
    selectedLayerId: String?,
    assets: List<AssetEntity>,
    presets: List<PresetEntity>,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onImportPhotoUri: (Uri) -> Unit,
    onAddAssetToCanvas: (AssetEntity) -> Unit,
    onAddTextLayer: (String) -> Unit,
    onAddShapeLayer: (PhotoShapeType) -> Unit,
    onAddGradientLayer: () -> Unit,
    onAddBrushLayer: () -> Unit,
    onSelectLayer: (String?) -> Unit,
    onUpdateLayer: (String, (PhotoLayer) -> PhotoLayer) -> Unit,
    onAddBrushStroke: (BrushStroke) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onMoveLayer: (String, Int) -> Unit,
    onUpdateCropAndPerspective: (Float, Float, Float, Float, Float, Float) -> Unit,
    onApplyPreset: (PresetEntity) -> Unit,
    onExportPhoto: (String, Int) -> Unit
) {
    var inspectorTab by remember { mutableIntStateOf(0) }
    var activeTool by remember { mutableStateOf(PhotoSelectionTool.NONE) }
    var brushColorHex by remember { mutableStateOf(0xFF00E5FFL) }
    var brushSizeNorm by remember { mutableFloatStateOf(0.018f) }
    var showAssetPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportPhotoUri(uri)
    }

    val selectedLayer = remember(document.photoLayers, selectedLayerId) {
        document.photoLayers.firstOrNull { it.id == selectedLayerId } ?: document.photoLayers.lastOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioEditorTopBar(
            title = projectName.ifBlank { "Photo Studio" },
            subtitle = "${document.photoLayers.size} layers • ${document.photoWidth}x${document.photoHeight}",
            canUndo = canUndo,
            canRedo = canRedo,
            onUndo = onUndo,
            onRedo = onRedo,
            onSave = onSave,
            onExport = { showExportDialog = true }
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 700.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    PhotoCanvasArea(
                        previewBitmap = previewBitmap,
                        activeTool = activeTool,
                        brushColorHex = brushColorHex,
                        brushSizeNorm = brushSizeNorm,
                        onSelectTool = { activeTool = it },
                        onPickBrushColor = { brushColorHex = it },
                        onPickBrushSize = { brushSizeNorm = it },
                        onAddBrushStroke = onAddBrushStroke,
                        onImportClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1.3f).fillMaxHeight()
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PhotoInspectorTabs(inspectorTab) { inspectorTab = it }
                            Box(modifier = Modifier.weight(1f)) {
                                PhotoInspectorBody(
                                    tab = inspectorTab,
                                    document = document,
                                    selectedLayer = selectedLayer,
                                    presets = presets,
                                    onImportImage = {
                                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onPickFromAssets = { showAssetPicker = true },
                                    onAddTextLayer = onAddTextLayer,
                                    onAddShapeLayer = onAddShapeLayer,
                                    onAddGradientLayer = onAddGradientLayer,
                                    onAddBrushLayer = onAddBrushLayer,
                                    onSelectLayer = onSelectLayer,
                                    onUpdateLayer = onUpdateLayer,
                                    onDuplicateLayer = onDuplicateLayer,
                                    onDeleteLayer = onDeleteLayer,
                                    onMoveLayer = onMoveLayer,
                                    onUpdateCropAndPerspective = onUpdateCropAndPerspective,
                                    onApplyPreset = onApplyPreset
                                )
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    PhotoCanvasArea(
                        previewBitmap = previewBitmap,
                        activeTool = activeTool,
                        brushColorHex = brushColorHex,
                        brushSizeNorm = brushSizeNorm,
                        onSelectTool = { activeTool = it },
                        onPickBrushColor = { brushColorHex = it },
                        onPickBrushSize = { brushSizeNorm = it },
                        onAddBrushStroke = onAddBrushStroke,
                        onImportClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(275.dp)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PhotoInspectorTabs(inspectorTab) { inspectorTab = it }
                            Box(modifier = Modifier.weight(1f)) {
                                PhotoInspectorBody(
                                    tab = inspectorTab,
                                    document = document,
                                    selectedLayer = selectedLayer,
                                    presets = presets,
                                    onImportImage = {
                                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onPickFromAssets = { showAssetPicker = true },
                                    onAddTextLayer = onAddTextLayer,
                                    onAddShapeLayer = onAddShapeLayer,
                                    onAddGradientLayer = onAddGradientLayer,
                                    onAddBrushLayer = onAddBrushLayer,
                                    onSelectLayer = onSelectLayer,
                                    onUpdateLayer = onUpdateLayer,
                                    onDuplicateLayer = onDuplicateLayer,
                                    onDeleteLayer = onDeleteLayer,
                                    onMoveLayer = onMoveLayer,
                                    onUpdateCropAndPerspective = onUpdateCropAndPerspective,
                                    onApplyPreset = onApplyPreset
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAssetPicker) {
        PhotoAssetPickerDialog(
            assets = assets,
            onDismiss = { showAssetPicker = false },
            onSelectAsset = onAddAssetToCanvas
        )
    }

    if (showExportDialog) {
        PhotoExportConfigDialog(
            onDismiss = { showExportDialog = false },
            onConfirmExport = { fmt, q ->
                showExportDialog = false
                onExportPhoto(fmt, q)
            }
        )
    }
}

@Composable
private fun PhotoInspectorTabs(selected: Int, onSelect: (Int) -> Unit) {
    TabRow(selectedTabIndex = selected) {
        Tab(selected = selected == 0, onClick = { onSelect(0) }, text = { Text("Layers") })
        Tab(selected = selected == 1, onClick = { onSelect(1) }, text = { Text("Adjust") })
        Tab(selected = selected == 2, onClick = { onSelect(2) }, text = { Text("Crop & Warp") })
    }
}

@Composable
private fun PhotoInspectorBody(
    tab: Int,
    document: ProjectDocument,
    selectedLayer: PhotoLayer?,
    presets: List<PresetEntity>,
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
    onMoveLayer: (String, Int) -> Unit,
    onUpdateCropAndPerspective: (Float, Float, Float, Float, Float, Float) -> Unit,
    onApplyPreset: (PresetEntity) -> Unit
) {
    when (tab) {
        0 -> PhotoLayersInspector(
            layers = document.photoLayers,
            selectedLayer = selectedLayer,
            onImportImage = onImportImage,
            onPickFromAssets = onPickFromAssets,
            onAddTextLayer = onAddTextLayer,
            onAddShapeLayer = onAddShapeLayer,
            onAddGradientLayer = onAddGradientLayer,
            onAddBrushLayer = onAddBrushLayer,
            onSelectLayer = onSelectLayer,
            onUpdateLayer = onUpdateLayer,
            onDuplicateLayer = onDuplicateLayer,
            onDeleteLayer = onDeleteLayer,
            onMoveLayer = onMoveLayer
        )
        1 -> PhotoAdjustmentsInspector(
            selectedLayer = selectedLayer,
            presets = presets,
            onUpdateLayer = onUpdateLayer,
            onApplyPreset = onApplyPreset
        )
        else -> PhotoCropPerspectiveInspector(
            document = document,
            onUpdateCropAndPerspective = onUpdateCropAndPerspective
        )
    }
}

@Composable
private fun PhotoCanvasArea(
    previewBitmap: Bitmap?,
    activeTool: PhotoSelectionTool,
    brushColorHex: Long,
    brushSizeNorm: Float,
    onSelectTool: (PhotoSelectionTool) -> Unit,
    onPickBrushColor: (Long) -> Unit,
    onPickBrushSize: (Float) -> Unit,
    onAddBrushStroke: (BrushStroke) -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val activeDragPoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var selectionStart by remember { mutableStateOf<Offset?>(null) }
    var selectionEnd by remember { mutableStateOf<Offset?>(null) }

    val isPaintTool = activeTool in listOf(
        PhotoSelectionTool.DRAW_BRUSH,
        PhotoSelectionTool.ERASER,
        PhotoSelectionTool.HEAL,
        PhotoSelectionTool.CLONE,
        PhotoSelectionTool.BRUSH_SELECT
    )
    val isSelectionMarquee = activeTool in listOf(
        PhotoSelectionTool.RECTANGLE,
        PhotoSelectionTool.ELLIPSE,
        PhotoSelectionTool.FREEHAND
    )

    Column(
        modifier = modifier
            .background(Color(0xFF0A0C10))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF12151C))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Empty Photo Canvas",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(
                        onClick = onImportClick,
                        modifier = Modifier.testTag("photo_empty_import_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Photo")
                    }
                }
            } else {
                val imageBmp = remember(previewBitmap) { previewBitmap.asImageBitmap() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        }
                        .pointerInput(activeTool, brushColorHex, brushSizeNorm) {
                            if (activeTool == PhotoSelectionTool.NONE) {
                                detectTransformGestures { _, panChange, zoomChange, _ ->
                                    zoom = (zoom * zoomChange).coerceIn(0.6f, 4f)
                                    pan += panChange
                                }
                            } else {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        if (isPaintTool) {
                                            activeDragPoints.clear()
                                            activeDragPoints.add((start.x / w).coerceIn(0f, 1f) to (start.y / h).coerceIn(0f, 1f))
                                        } else if (isSelectionMarquee) {
                                            selectionStart = start
                                            selectionEnd = start
                                            if (activeTool == PhotoSelectionTool.FREEHAND) {
                                                activeDragPoints.clear()
                                                activeDragPoints.add((start.x / w) to (start.y / h))
                                            }
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pos = change.position
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        if (isPaintTool) {
                                            activeDragPoints.add((pos.x / w).coerceIn(0f, 1f) to (pos.y / h).coerceIn(0f, 1f))
                                        } else if (isSelectionMarquee) {
                                            selectionEnd = pos
                                            if (activeTool == PhotoSelectionTool.FREEHAND) {
                                                activeDragPoints.add((pos.x / w) to (pos.y / h))
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (isPaintTool && activeDragPoints.size >= 2) {
                                            onAddBrushStroke(
                                                BrushStroke(
                                                    points = activeDragPoints.toList(),
                                                    colorHex = brushColorHex,
                                                    strokeWidthNorm = brushSizeNorm,
                                                    isEraser = activeTool == PhotoSelectionTool.ERASER
                                                )
                                            )
                                            activeDragPoints.clear()
                                        }
                                    }
                                )
                            }
                        }
                ) {
                    Image(
                        bitmap = imageBmp,
                        contentDescription = "Photo Studio Composite Canvas",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Live stroke preview
                        if (isPaintTool && activeDragPoints.size >= 2) {
                            val p = Path()
                            p.moveTo(activeDragPoints.first().first * size.width, activeDragPoints.first().second * size.height)
                            for (i in 1 until activeDragPoints.size) {
                                val pt = activeDragPoints[i]
                                p.lineTo(pt.first * size.width, pt.second * size.height)
                            }
                            drawPath(
                                path = p,
                                color = if (activeTool == PhotoSelectionTool.ERASER) Color.White else Color(brushColorHex.toInt()),
                                style = Stroke(width = brushSizeNorm * size.width, cap = StrokeCap.Round)
                            )
                        }

                        // Selection marquee overlay
                        val s = selectionStart
                        val e = selectionEnd
                        if (isSelectionMarquee && s != null && e != null) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            val topLeft = Offset(min(s.x, e.x), min(s.y, e.y))
                            val rectSize = Size(abs(e.x - s.x), abs(e.y - s.y))
                            when (activeTool) {
                                PhotoSelectionTool.RECTANGLE -> drawRect(
                                    color = Color(0xFF00E5FF),
                                    topLeft = topLeft,
                                    size = rectSize,
                                    style = Stroke(width = 3f, pathEffect = dash)
                                )
                                PhotoSelectionTool.ELLIPSE -> drawOval(
                                    color = Color(0xFF00E5FF),
                                    topLeft = topLeft,
                                    size = rectSize,
                                    style = Stroke(width = 3f, pathEffect = dash)
                                )
                                PhotoSelectionTool.FREEHAND -> if (activeDragPoints.size >= 2) {
                                    val lp = Path()
                                    lp.moveTo(activeDragPoints.first().first * size.width, activeDragPoints.first().second * size.height)
                                    for (i in 1 until activeDragPoints.size) {
                                        lp.lineTo(activeDragPoints[i].first * size.width, activeDragPoints[i].second * size.height)
                                    }
                                    drawPath(lp, color = Color(0xFF00E5FF), style = Stroke(width = 3f, pathEffect = dash))
                                }
                                else -> {}
                            }
                        }
                    }
                }
            }

            if (zoom != 1f || pan != Offset.Zero) {
                IconButton(
                    onClick = {
                        zoom = 1f
                        pan = Offset.Zero
                    },
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset Canvas View", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Tool Switcher Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(PhotoSelectionTool.entries) { tool ->
                FilterChip(
                    selected = activeTool == tool,
                    onClick = { onSelectTool(tool) },
                    label = { Text(tool.label) }
                )
            }
        }

        if (isPaintTool) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val swatches = listOf(0xFF00E5FFL, 0xFFF2F4F8L, 0xFFFFB300L, 0xFFFF5252L, 0xFF00E676L)
                swatches.forEach { hex ->
                    Surface(
                        onClick = { onPickBrushColor(hex) },
                        shape = CircleShape,
                        color = Color(hex.toInt()),
                        border = BorderStroke(
                            width = if (brushColorHex == hex) 3.dp else 1.dp,
                            color = if (brushColorHex == hex) Color.White else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Box(modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                listOf("S" to 0.01f, "M" to 0.02f, "L" to 0.04f).forEach { (lbl, sz) ->
                    FilterChip(
                        selected = abs(brushSizeNorm - sz) < 0.005f,
                        onClick = { onPickBrushSize(sz) },
                        label = { Text(lbl) }
                    )
                }
            }
        }
    }
}
