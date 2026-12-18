package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.core.model.AspectRatioOption
import com.example.core.model.ExportSettings
import com.example.core.model.ProjectDocument
import com.example.core.model.VideoClip
import com.example.core.model.VideoTextOverlay
import com.example.data.local.AssetEntity
import com.example.data.local.PresetEntity
import com.example.media.DeviceVideoCapabilities
import com.example.media.VideoEngine
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEditorTopBar
import com.example.ui.components.formatDurationMs
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoStudioScreen(
    projectName: String,
    document: ProjectDocument,
    selectedClipId: String?,
    assets: List<AssetEntity>,
    presets: List<PresetEntity>,
    canUndo: Boolean,
    canRedo: Boolean,
    videoCapabilities: DeviceVideoCapabilities,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onImportUri: (Uri) -> Unit,
    onAddAssetToTimeline: (AssetEntity) -> Unit,
    onSelectClip: (String?) -> Unit,
    onUpdateClip: (String, (VideoClip) -> VideoClip) -> Unit,
    onSplitClip: (String, Long) -> Unit,
    onDuplicateClip: (String) -> Unit,
    onDeleteClip: (String) -> Unit,
    onMoveClip: (String, Int) -> Unit,
    onAddTextOverlay: (String, Boolean) -> Unit,
    onUpdateTextOverlay: (String, (VideoTextOverlay) -> VideoTextOverlay) -> Unit,
    onDeleteTextOverlay: (String) -> Unit,
    onSetAspectRatio: (AspectRatioOption) -> Unit,
    onToggleStabilization: () -> Unit,
    onApplyPreset: (PresetEntity) -> Unit,
    onExportVideo: (ExportSettings) -> Unit
) {
    val context = LocalContext.current
    var inspectorTab by remember { mutableIntStateOf(0) }
    var showAssetPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var fullscreenPreview by remember { mutableStateOf(false) }
    var timelineZoom by remember { mutableFloatStateOf(1f) }
    var snapEnabled by remember { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var isPlaying by remember { mutableStateOf(false) }
    var playheadMs by remember { mutableLongStateOf(0L) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportUri(uri)
    }

    val sortedClips = remember(document.videoClips) {
        document.videoClips.sortedBy { it.timelineStartMs }
    }
    val selectedClip = remember(sortedClips, selectedClipId) {
        sortedClips.firstOrNull { it.id == selectedClipId } ?: sortedClips.firstOrNull()
    }
    val totalDurationMs = remember(sortedClips) {
        sortedClips.sumOf { it.effectiveDurationMs }.coerceAtLeast(1_000L)
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(sortedClips, selectedClip?.colorGrade, selectedClip?.scale, selectedClip?.rotationDeg) {
        val playable = sortedClips.filter { it.uri.isNotBlank() }
        if (playable.isEmpty()) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        } else {
            val items = playable.map { clip ->
                val b = MediaItem.Builder().setUri(Uri.parse(clip.uri))
                if (clip.isImage) {
                    b.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(1000L))
                } else {
                    b.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                            .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 250L))
                            .build()
                    )
                }
                b.build()
            }
            val activeGradeClip = selectedClip ?: playable.first()
            val fx = VideoEngine.buildPreviewEffectsForClip(activeGradeClip, targetHeight = 720)
            exoPlayer.setVideoEffects(fx)
            exoPlayer.setMediaItems(items)
            exoPlayer.prepare()
            exoPlayer.setPlaybackSpeed(playbackSpeed)
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            playheadMs = exoPlayer.currentPosition.coerceIn(0L, totalDurationMs)
            delay(100L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioEditorTopBar(
            title = projectName.ifBlank { "Video Studio" },
            subtitle = "${sortedClips.size} clips • ${document.aspectRatio.label} • ${document.fps}fps",
            canUndo = canUndo,
            canRedo = canRedo,
            onUndo = onUndo,
            onRedo = onRedo,
            onSave = onSave,
            onExport = { showExportDialog = true }
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 700.dp && !fullscreenPreview

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.weight(1.35f).fillMaxHeight()) {
                        VideoPreviewViewport(
                            exoPlayer = exoPlayer,
                            document = document,
                            hasClips = sortedClips.isNotEmpty(),
                            playheadMs = playheadMs,
                            isPlaying = isPlaying,
                            playbackSpeed = playbackSpeed,
                            fullscreen = fullscreenPreview,
                            onTogglePlay = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            onStepFrame = { deltaMs ->
                                val next = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                                exoPlayer.seekTo(next)
                                playheadMs = next
                            },
                            onCycleSpeed = {
                                playbackSpeed = when (playbackSpeed) {
                                    0.5f -> 1f
                                    1f -> 1.5f
                                    1.5f -> 2f
                                    else -> 0.5f
                                }
                                exoPlayer.setPlaybackSpeed(playbackSpeed)
                            },
                            onSetAspect = onSetAspectRatio,
                            onToggleFullscreen = { fullscreenPreview = !fullscreenPreview },
                            modifier = Modifier.weight(1f)
                        )
                        VideoTimelineStrip(
                            clips = sortedClips,
                            overlays = document.textOverlays,
                            selectedClip = selectedClip,
                            totalDurationMs = totalDurationMs,
                            playheadMs = playheadMs,
                            zoom = timelineZoom,
                            snapEnabled = snapEnabled,
                            onZoomChange = { timelineZoom = it },
                            onToggleSnap = { snapEnabled = !snapEnabled },
                            onScrub = { ms ->
                                playheadMs = ms
                                exoPlayer.seekTo(ms)
                            },
                            onSelectClip = onSelectClip,
                            onImportMedia = {
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickFromAssets = { showAssetPicker = true },
                            onSplit = {
                                selectedClip?.let { c ->
                                    val offset = (playheadMs - c.timelineStartMs).coerceAtLeast(c.effectiveDurationMs / 2)
                                    onSplitClip(c.id, offset)
                                }
                            },
                            onDuplicate = { selectedClip?.let { onDuplicateClip(it.id) } },
                            onDelete = { selectedClip?.let { onDeleteClip(it.id) } },
                            onMoveLeft = { selectedClip?.let { onMoveClip(it.id, -1) } },
                            onMoveRight = { selectedClip?.let { onMoveClip(it.id, 1) } }
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            InspectorTabsRow(inspectorTab) { inspectorTab = it }
                            Box(modifier = Modifier.weight(1f)) {
                                when (inspectorTab) {
                                    0 -> VideoTransformInspector(selectedClip, document, playheadMs, onUpdateClip, onToggleStabilization)
                                    1 -> VideoColorInspector(selectedClip, presets, onUpdateClip, onApplyPreset)
                                    else -> VideoTextInspector(document.textOverlays, onAddTextOverlay, onUpdateTextOverlay, onDeleteTextOverlay)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    VideoPreviewViewport(
                        exoPlayer = exoPlayer,
                        document = document,
                        hasClips = sortedClips.isNotEmpty(),
                        playheadMs = playheadMs,
                        isPlaying = isPlaying,
                        playbackSpeed = playbackSpeed,
                        fullscreen = fullscreenPreview,
                        onTogglePlay = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        onStepFrame = { deltaMs ->
                            val next = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                            exoPlayer.seekTo(next)
                            playheadMs = next
                        },
                        onCycleSpeed = {
                            playbackSpeed = when (playbackSpeed) {
                                0.5f -> 1f
                                1f -> 1.5f
                                1.5f -> 2f
                                else -> 0.5f
                            }
                            exoPlayer.setPlaybackSpeed(playbackSpeed)
                        },
                        onSetAspect = onSetAspectRatio,
                        onToggleFullscreen = { fullscreenPreview = !fullscreenPreview },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (fullscreenPreview) 360.dp else 210.dp)
                    )
                    if (!fullscreenPreview) {
                        VideoTimelineStrip(
                            clips = sortedClips,
                            overlays = document.textOverlays,
                            selectedClip = selectedClip,
                            totalDurationMs = totalDurationMs,
                            playheadMs = playheadMs,
                            zoom = timelineZoom,
                            snapEnabled = snapEnabled,
                            onZoomChange = { timelineZoom = it },
                            onToggleSnap = { snapEnabled = !snapEnabled },
                            onScrub = { ms ->
                                playheadMs = ms
                                exoPlayer.seekTo(ms)
                            },
                            onSelectClip = onSelectClip,
                            onImportMedia = {
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            onPickFromAssets = { showAssetPicker = true },
                            onSplit = {
                                selectedClip?.let { c ->
                                    val offset = (playheadMs - c.timelineStartMs).coerceAtLeast(c.effectiveDurationMs / 2)
                                    onSplitClip(c.id, offset)
                                }
                            },
                            onDuplicate = { selectedClip?.let { onDuplicateClip(it.id) } },
                            onDelete = { selectedClip?.let { onDeleteClip(it.id) } },
                            onMoveLeft = { selectedClip?.let { onMoveClip(it.id, -1) } },
                            onMoveRight = { selectedClip?.let { onMoveClip(it.id, 1) } }
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                InspectorTabsRow(inspectorTab) { inspectorTab = it }
                                Box(modifier = Modifier.weight(1f)) {
                                    when (inspectorTab) {
                                        0 -> VideoTransformInspector(selectedClip, document, playheadMs, onUpdateClip, onToggleStabilization)
                                        1 -> VideoColorInspector(selectedClip, presets, onUpdateClip, onApplyPreset)
                                        else -> VideoTextInspector(document.textOverlays, onAddTextOverlay, onUpdateTextOverlay, onDeleteTextOverlay)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAssetPicker) {
        VideoAssetPickerDialog(
            assets = assets,
            onDismiss = { showAssetPicker = false },
            onSelectAsset = onAddAssetToTimeline
        )
    }

    if (showExportDialog) {
        VideoExportConfigDialog(
            aspectRatio = document.aspectRatio,
            initialSettings = document.exportSettings,
            capabilities = videoCapabilities,
            onDismiss = { showExportDialog = false },
            onConfirmExport = { cfg ->
                showExportDialog = false
                onExportVideo(cfg)
            }
        )
    }
}

@Composable
private fun InspectorTabsRow(selectedTab: Int, onSelect: (Int) -> Unit) {
    TabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { onSelect(0) }, text = { Text("Transform") })
        Tab(selected = selectedTab == 1, onClick = { onSelect(1) }, text = { Text("Color & LUT") })
        Tab(selected = selectedTab == 2, onClick = { onSelect(2) }, text = { Text("Text & Subs") })
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPreviewViewport(
    exoPlayer: ExoPlayer,
    document: ProjectDocument,
    hasClips: Boolean,
    playheadMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    fullscreen: Boolean,
    onTogglePlay: () -> Unit,
    onStepFrame: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onSetAspect: (AspectRatioOption) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color(0xFF090B0E))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val ratio = (document.aspectRatio.width.toFloat() / document.aspectRatio.height.toFloat()).coerceIn(0.4f, 2.5f)
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (hasClips) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                player = exoPlayer
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) view.player = exoPlayer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        "Import Video or Image to Preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Live Text & Subtitle Overlay preview synced to playhead
                val visibleOverlays = document.textOverlays.filter {
                    playheadMs in it.startMs..it.endMs || (!isPlaying && document.textOverlays.isNotEmpty())
                }
                visibleOverlays.forEach { ov ->
                    val align = if (ov.posY > 0.65f) Alignment.BottomCenter else Alignment.Center
                    Box(
                        modifier = Modifier
                            .align(align)
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .background(Color(ov.backgroundHex.toInt()), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = ov.text,
                            color = Color(ov.colorHex.toInt()),
                            fontSize = (ov.fontSizeSp * 0.55f).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Transport + Aspect Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onStepFrame(-33L) }) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Frame", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("video_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(onClick = { onStepFrame(33L) }) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next Frame", modifier = Modifier.size(20.dp))
                }
                Text(
                    text = formatDurationMs(playheadMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    FilterChip(
                        selected = playbackSpeed != 1f,
                        onClick = onCycleSpeed,
                        label = { Text("${playbackSpeed}x") }
                    )
                }
                items(AspectRatioOption.entries) { opt ->
                    FilterChip(
                        selected = document.aspectRatio == opt,
                        onClick = { onSetAspect(opt) },
                        label = { Text(opt.label) }
                    )
                }
            }

            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = "Toggle Fullscreen",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoTimelineStrip(
    clips: List<VideoClip>,
    overlays: List<VideoTextOverlay>,
    selectedClip: VideoClip?,
    totalDurationMs: Long,
    playheadMs: Long,
    zoom: Float,
    snapEnabled: Boolean,
    onZoomChange: (Float) -> Unit,
    onToggleSnap: () -> Unit,
    onScrub: (Long) -> Unit,
    onSelectClip: (String?) -> Unit,
    onImportMedia: () -> Unit,
    onPickFromAssets: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onImportMedia,
                    modifier = Modifier.testTag("video_import_media_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import")
                }
                OutlinedButton(onClick = onPickFromAssets) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Assets")
                }
                IconButton(onClick = onSplit, enabled = selectedClip != null) {
                    Icon(Icons.Default.ContentCut, contentDescription = "Split Clip", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDuplicate, enabled = selectedClip != null) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate Clip", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveLeft, enabled = selectedClip != null) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move Earlier", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveRight, enabled = selectedClip != null) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move Later", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, enabled = selectedClip != null) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Clip", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }

            // Playhead Scrubber + Zoom/Snap
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Slider(
                    value = playheadMs.toFloat().coerceIn(0f, totalDurationMs.toFloat()),
                    onValueChange = { onScrub(it.toLong()) },
                    valueRange = 0f..totalDurationMs.toFloat(),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = snapEnabled,
                    onClick = onToggleSnap,
                    label = { Text("Snap") }
                )
                FilterChip(
                    selected = zoom > 1.2f,
                    onClick = { onZoomChange(if (zoom > 1.2f) 1f else 1.6f) },
                    label = { Text("${zoom}x") }
                )
            }

            // Clips Track Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (clips.isEmpty()) {
                    item {
                        StudioCard(modifier = Modifier.width(220.dp)) {
                            Text(
                                "Timeline Empty • Tap Import or Assets",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                } else {
                    items(clips, key = { it.id }) { clip ->
                        val isSel = clip.id == selectedClip?.id
                        val widthDp = ((clip.effectiveDurationMs / 1000f) * 32f * zoom).coerceIn(92f, 260f).dp
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .width(widthDp)
                                .clickable { onSelectClip(clip.id) }
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = clip.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatDurationMs(clip.effectiveDurationMs)} • ${clip.speed}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (overlays.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(overlays, key = { it.id }) { ov ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                        ) {
                            Text(
                                text = "T: ${ov.text}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
