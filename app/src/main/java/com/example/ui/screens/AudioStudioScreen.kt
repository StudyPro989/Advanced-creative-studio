package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.model.AssetCategory
import com.example.core.model.AudioDspChain
import com.example.core.model.AudioTrackState
import com.example.core.model.ProjectDocument
import com.example.data.local.AssetEntity
import com.example.data.local.PresetEntity
import com.example.ui.components.LabeledParameterSlider
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEditorTopBar
import com.example.ui.components.formatDurationMs
import kotlin.math.roundToInt

@Composable
fun AudioStudioScreen(
    projectName: String,
    document: ProjectDocument,
    selectedTrackId: String?,
    assets: List<AssetEntity>,
    presets: List<PresetEntity>,
    canUndo: Boolean,
    canRedo: Boolean,
    isRecording: Boolean,
    micAmplitude: Float,
    isPlayingMix: Boolean,
    playbackProgress: Float,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onImportAudioUri: (Uri) -> Unit,
    onAddAssetToAudio: (AssetEntity) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onSelectTrack: (String?) -> Unit,
    onUpdateTrack: (String, (AudioTrackState) -> AudioTrackState) -> Unit,
    onSplitTrack: (String, Long) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onApplyAudioPreset: (PresetEntity) -> Unit,
    onUpdateMaster: (Float, Boolean) -> Unit,
    onTogglePlayback: () -> Unit,
    onExportAudio: (String) -> Unit
) {
    val context = LocalContext.current
    var inspectorTab by remember { mutableIntStateOf(0) }
    var showAssetPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var micPermissionError by remember { mutableStateOf<String?>(null) }

    val recordPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            onStartRecording()
        } else {
            micPermissionError = "Microphone permission denied. Grant RECORD_AUDIO in system settings to record voiceovers."
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportAudioUri(uri)
    }

    val selectedTrack = remember(document.audioTracks, selectedTrackId) {
        document.audioTracks.firstOrNull { it.id == selectedTrackId } ?: document.audioTracks.firstOrNull()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioEditorTopBar(
            title = projectName.ifBlank { "Audio Studio" },
            subtitle = "${document.audioTracks.size} tracks • 44.1kHz Stereo",
            canUndo = canUndo,
            canRedo = canRedo,
            onUndo = onUndo,
            onRedo = onRedo,
            onSave = onSave,
            onExport = { showExportDialog = true }
        )

        // Transport + Record Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Button(
                            onClick = onTogglePlayback,
                            modifier = Modifier.testTag("audio_play_mix_button")
                        ) {
                            Icon(
                                if (isPlayingMix) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isPlayingMix) "Stop Mix" else "Play Mix")
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                if (isRecording) {
                                    onStopRecording()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        micPermissionError = null
                                        onStartRecording()
                                    } else {
                                        recordPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            colors = if (isRecording) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                            },
                            modifier = Modifier.testTag("audio_record_mic_button")
                        ) {
                            Icon(
                                if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isRecording) "Stop Rec" else "Record Mic")
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.testTag("audio_import_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import")
                        }
                    }
                    item {
                        OutlinedButton(onClick = { showAssetPicker = true }) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Assets")
                        }
                    }
                }

                if (isRecording) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("REC", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                        LinearProgressIndicator(
                            progress = { micAmplitude.coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else if (isPlayingMix) {
                    LinearProgressIndicator(
                        progress = { playbackProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!micPermissionError.isNullOrBlank()) {
                    Text(
                        text = micPermissionError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 700.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AudioTrackListPane(
                        tracks = document.audioTracks,
                        selectedTrack = selectedTrack,
                        onSelectTrack = onSelectTrack,
                        onUpdateTrack = onUpdateTrack,
                        onSplitTrack = onSplitTrack,
                        onDeleteTrack = onDeleteTrack,
                        modifier = Modifier.weight(1.25f).fillMaxHeight()
                    )
                    AudioInspectorPane(
                        tab = inspectorTab,
                        onTabChange = { inspectorTab = it },
                        document = document,
                        selectedTrack = selectedTrack,
                        presets = presets,
                        onUpdateTrack = onUpdateTrack,
                        onApplyAudioPreset = onApplyAudioPreset,
                        onUpdateMaster = onUpdateMaster,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .border(1.dp, MaterialTheme.colorScheme.outline)
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    AudioTrackListPane(
                        tracks = document.audioTracks,
                        selectedTrack = selectedTrack,
                        onSelectTrack = onSelectTrack,
                        onUpdateTrack = onUpdateTrack,
                        onSplitTrack = onSplitTrack,
                        onDeleteTrack = onDeleteTrack,
                        modifier = Modifier.weight(0.95f).fillMaxWidth()
                    )
                    AudioInspectorPane(
                        tab = inspectorTab,
                        onTabChange = { inspectorTab = it },
                        document = document,
                        selectedTrack = selectedTrack,
                        presets = presets,
                        onUpdateTrack = onUpdateTrack,
                        onApplyAudioPreset = onApplyAudioPreset,
                        onUpdateMaster = onUpdateMaster,
                        modifier = Modifier.weight(1.1f).fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showAssetPicker) {
        val audioAssets = remember(assets) {
            assets.filter { AssetCategory.fromRaw(it.category) == AssetCategory.AUDIO }
        }
        AlertDialog(
            onDismissRequest = { showAssetPicker = false },
            title = { Text("Add Audio Asset") },
            text = {
                if (audioAssets.isEmpty()) {
                    Text("No audio assets yet. Import an audio file, record via microphone, or synthesize an AI voiceover.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(audioAssets, key = { it.id }) { asset ->
                            StudioCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(asset.name, modifier = Modifier.weight(1f), maxLines = 1)
                                    TextButton(onClick = {
                                        onAddAssetToAudio(asset)
                                        showAssetPicker = false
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
                TextButton(onClick = { showAssetPicker = false }) { Text("Close") }
            }
        )
    }

    if (showExportDialog) {
        var format by remember { mutableStateOf("WAV") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export Audio Mix") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Choose export container:", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("WAV", "M4A").forEach { fmt ->
                            FilterChip(
                                selected = format == fmt,
                                onClick = { format = fmt },
                                label = { Text(if (fmt == "WAV") "WAV (Lossless)" else "M4A (AAC 192k)") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        onExportAudio(format)
                    },
                    modifier = Modifier.testTag("confirm_audio_export_button")
                ) {
                    Text("Export $format")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AudioTrackListPane(
    tracks: List<AudioTrackState>,
    selectedTrack: AudioTrackState?,
    onSelectTrack: (String?) -> Unit,
    onUpdateTrack: (String, (AudioTrackState) -> AudioTrackState) -> Unit,
    onSplitTrack: (String, Long) -> Unit,
    onDeleteTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .background(Color(0xFF0A0C10))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (tracks.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Equalizer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Text("No Audio Tracks", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Record from your microphone, import a track, or generate an AI voiceover.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(tracks, key = { it.id }) { track ->
                val isSel = track.id == selectedTrack?.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (isSel) 2.dp else 1.dp,
                        if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrack(track.id) }
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "${formatDurationMs(track.trimEndMs - track.trimStartMs)} • Vol ${(track.volume * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilterChip(
                                selected = track.muted,
                                onClick = { onUpdateTrack(track.id) { it.copy(muted = !it.muted) } },
                                label = { Text("M") }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            FilterChip(
                                selected = track.solo,
                                onClick = { onUpdateTrack(track.id) { it.copy(solo = !it.solo) } },
                                label = { Text("S") }
                            )
                            IconButton(onClick = {
                                val mid = (track.trimStartMs + track.trimEndMs) / 2L
                                onSplitTrack(track.id, mid)
                            }) {
                                Icon(Icons.Default.ContentCut, contentDescription = "Split Track", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteTrack(track.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Track", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }

                        // Real waveform visualization
                        val waveColor = if (track.muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .background(Color(0xFF0E1014), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            val peaks = track.waveformPeaks.ifEmpty { List(48) { 0.12f } }
                            val step = size.width / peaks.size.coerceAtLeast(1)
                            val midY = size.height / 2f
                            peaks.forEachIndexed { idx, amp ->
                                val x = idx * step + step / 2f
                                val halfH = (amp.coerceIn(0.05f, 1f) * midY * 0.9f)
                                drawLine(
                                    color = waveColor,
                                    start = Offset(x, midY - halfH),
                                    end = Offset(x, midY + halfH),
                                    strokeWidth = (step * 0.6f).coerceIn(2f, 6f),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioInspectorPane(
    tab: Int,
    onTabChange: (Int) -> Unit,
    document: ProjectDocument,
    selectedTrack: AudioTrackState?,
    presets: List<PresetEntity>,
    onUpdateTrack: (String, (AudioTrackState) -> AudioTrackState) -> Unit,
    onApplyAudioPreset: (PresetEntity) -> Unit,
    onUpdateMaster: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { onTabChange(0) }, text = { Text("Track & Trim") })
                Tab(selected = tab == 1, onClick = { onTabChange(1) }, text = { Text("DSP & EQ") })
                Tab(selected = tab == 2, onClick = { onTabChange(2) }, text = { Text("Master Bus") })
            }

            val scroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scroll)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    0 -> {
                        if (selectedTrack == null) {
                            Text("Select an audio track to edit volume, pan, fades, and trim.")
                        } else {
                            Text(selectedTrack.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            LabeledParameterSlider("Volume", selectedTrack.volume, 0f..1.5f, { v ->
                                onUpdateTrack(selectedTrack.id) { it.copy(volume = v) }
                            }, formatValue = { "${(it * 100).roundToInt()}%" })
                            LabeledParameterSlider("Stereo Pan", selectedTrack.pan, -1f..1f, { p ->
                                onUpdateTrack(selectedTrack.id) { it.copy(pan = p) }
                            })
                            LabeledParameterSlider("Fade In", selectedTrack.fadeInMs.toFloat(), 0f..4000f, { f ->
                                onUpdateTrack(selectedTrack.id) { it.copy(fadeInMs = f.toLong()) }
                            }, formatValue = { "${it.roundToInt()}ms" })
                            LabeledParameterSlider("Fade Out", selectedTrack.fadeOutMs.toFloat(), 0f..4000f, { f ->
                                onUpdateTrack(selectedTrack.id) { it.copy(fadeOutMs = f.toLong()) }
                            }, formatValue = { "${it.roundToInt()}ms" })
                            if (selectedTrack.durationMs > 600L) {
                                LabeledParameterSlider(
                                    "Trim Start",
                                    selectedTrack.trimStartMs.toFloat(),
                                    0f..(selectedTrack.trimEndMs - 300L).coerceAtLeast(300L).toFloat(),
                                    { v -> onUpdateTrack(selectedTrack.id) { it.copy(trimStartMs = v.toLong()) } },
                                    formatValue = { formatDurationMs(it.toLong()) }
                                )
                                LabeledParameterSlider(
                                    "Trim End",
                                    selectedTrack.trimEndMs.toFloat(),
                                    (selectedTrack.trimStartMs + 300L).toFloat()..selectedTrack.durationMs.toFloat(),
                                    { v -> onUpdateTrack(selectedTrack.id) { it.copy(trimEndMs = v.toLong()) } },
                                    formatValue = { formatDurationMs(it.toLong()) }
                                )
                            }
                        }
                    }

                    1 -> {
                        val audioPresets = remember(presets) { presets.filter { it.category.startsWith("AUDIO") } }
                        Text("Audio DSP Presets", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(audioPresets, key = { it.id }) { p ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onApplyAudioPreset(p) },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                        if (selectedTrack == null) {
                            Text("Select a track to configure EQ, Compressor, Reverb, Delay, Pitch, and Noise Gate.")
                        } else {
                            val d = selectedTrack.dsp
                            fun setDsp(fn: (AudioDspChain) -> AudioDspChain) {
                                onUpdateTrack(selectedTrack.id) { it.copy(dsp = fn(it.dsp)) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = d.voiceEnhance, onClick = { setDsp { it.copy(voiceEnhance = !it.voiceEnhance) } }, label = { Text("Voice Clarity") })
                                FilterChip(selected = d.normalizePeak, onClick = { setDsp { it.copy(normalizePeak = !it.normalizePeak) } }, label = { Text("Normalize") })
                                FilterChip(selected = d.limiterEnabled, onClick = { setDsp { it.copy(limiterEnabled = !it.limiterEnabled) } }, label = { Text("Limiter") })
                            }
                            LabeledParameterSlider("EQ Low (250Hz)", d.eqLowDb, -12f..12f, { v -> setDsp { it.copy(eqLowDb = v) } }, { "${it.roundToInt()} dB" })
                            LabeledParameterSlider("EQ Mid", d.eqMidDb, -12f..12f, { v -> setDsp { it.copy(eqMidDb = v) } }, { "${it.roundToInt()} dB" })
                            LabeledParameterSlider("EQ High (3.5kHz)", d.eqHighDb, -12f..12f, { v -> setDsp { it.copy(eqHighDb = v) } }, { "${it.roundToInt()} dB" })
                            LabeledParameterSlider("Compressor Ratio", d.compressorRatio, 1f..8f, { v -> setDsp { it.copy(compressorRatio = v) } }, { "${String.format("%.1f", it)}:1" })
                            LabeledParameterSlider("Noise Gate", d.noiseReduction, 0f..1f, { v -> setDsp { it.copy(noiseReduction = v) } })
                            LabeledParameterSlider("Reverb Mix", d.reverbMix, 0f..1f, { v -> setDsp { it.copy(reverbMix = v) } })
                            LabeledParameterSlider("Echo / Delay", d.delayMs.toFloat(), 0f..500f, { v -> setDsp { it.copy(delayMs = v.roundToInt()) } }, { "${it.roundToInt()} ms" })
                            LabeledParameterSlider("Pitch Shift", d.pitchSemitones, -6f..6f, { v -> setDsp { it.copy(pitchSemitones = v) } }, { "${String.format("%.1f", it)} st" })
                        }
                    }

                    else -> {
                        Text("Master Output Bus", style = MaterialTheme.typography.titleSmall)
                        LabeledParameterSlider(
                            label = "Master Gain",
                            value = document.masterVolume,
                            valueRange = 0f..1.5f,
                            onValueChange = { v -> onUpdateMaster(v, document.masterLimiterEnabled) },
                            formatValue = { "${(it * 100).roundToInt()}%" }
                        )
                        FilterChip(
                            selected = document.masterLimiterEnabled,
                            onClick = { onUpdateMaster(document.masterVolume, !document.masterLimiterEnabled) },
                            label = { Text(if (document.masterLimiterEnabled) "Master Soft Limiter: ON" else "Master Limiter: OFF") }
                        )
                    }
                }
            }
        }
    }
}
