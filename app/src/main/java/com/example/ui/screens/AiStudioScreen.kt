package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiColorSuggestion
import com.example.ai.ExternalVideoProviderStatus
import com.example.ai.SubtitleCue
import com.example.core.model.AssetCategory
import com.example.data.local.AssetEntity
import com.example.ui.AiChatMessage
import com.example.ui.AiTaskUiState
import com.example.ui.components.StudioCard
import com.example.ui.components.formatDurationMs

@Composable
fun AiStudioScreen(
    activeProjectSummary: String,
    hasPhotoPreview: Boolean,
    aiTaskState: AiTaskUiState,
    messages: List<AiChatMessage>,
    generatedBitmap: Bitmap?,
    aiColorSuggestion: AiColorSuggestion?,
    generatedSubtitles: List<SubtitleCue>,
    assets: List<AssetEntity>,
    videoProviderStatus: ExternalVideoProviderStatus,
    onSendAssistantMessage: (String, Boolean) -> Unit,
    onGenerateImage: (String) -> Unit,
    onEditImage: (AssetEntity?, String) -> Unit,
    onGenerateSubtitles: (String) -> Unit,
    onInsertSubtitlesIntoVideo: () -> Unit,
    onRequestColorGrade: (String) -> Unit,
    onApplyColorGrade: () -> Unit,
    onGenerateVoiceover: (String) -> Unit,
    onSendGeneratedImageToPhoto: () -> Unit,
    onSendGeneratedImageToVideo: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("AI Creative Studio", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    activeProjectSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Global AI Task Banner
        when (aiTaskState) {
            is AiTaskUiState.Loading -> {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(aiTaskState.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            is AiTaskUiState.Error -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = aiTaskState.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            is AiTaskUiState.Success -> {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = aiTaskState.message,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            else -> {}
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Assistant") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Image AI") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Subtitles") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Color & Voice") })
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> AiAssistantTab(
                    hasPhotoPreview = hasPhotoPreview,
                    aiTaskState = aiTaskState,
                    messages = messages,
                    onSend = onSendAssistantMessage
                )
                1 -> AiImageStudioTab(
                    generatedBitmap = generatedBitmap,
                    imageAssets = assets.filter {
                        val c = AssetCategory.fromRaw(it.category)
                        c == AssetCategory.IMAGE || c == AssetCategory.STICKER
                    },
                    isBusy = aiTaskState is AiTaskUiState.Loading,
                    onGenerateImage = onGenerateImage,
                    onEditImage = onEditImage,
                    onSendToPhoto = onSendGeneratedImageToPhoto,
                    onSendToVideo = onSendGeneratedImageToVideo
                )
                2 -> AiSubtitlesTab(
                    generatedSubtitles = generatedSubtitles,
                    isBusy = aiTaskState is AiTaskUiState.Loading,
                    onGenerateSubtitles = onGenerateSubtitles,
                    onInsertIntoVideo = onInsertSubtitlesIntoVideo
                )
                else -> AiColorVoiceVideoTab(
                    aiColorSuggestion = aiColorSuggestion,
                    videoProviderStatus = videoProviderStatus,
                    isBusy = aiTaskState is AiTaskUiState.Loading,
                    onRequestColorGrade = onRequestColorGrade,
                    onApplyColorGrade = onApplyColorGrade,
                    onGenerateVoiceover = onGenerateVoiceover
                )
            }
        }
    }
}

@Composable
private fun AiAssistantTab(
    hasPhotoPreview: Boolean,
    aiTaskState: AiTaskUiState,
    messages: List<AiChatMessage>,
    onSend: (String, Boolean) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var attachPhoto by remember { mutableStateOf(false) }

    val quickPrompts = listOf(
        "Suggest cinematic color grade",
        "Create short-form video structure",
        "Improve audio quality",
        "Explain current studio tools"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (msg.isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (msg.isUser) "You" else "Creative Director AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (aiTaskState is AiTaskUiState.Streaming) {
                item {
                    StudioCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.primary) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Streaming...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(aiTaskState.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickPrompts) { qp ->
                    FilterChip(
                        selected = false,
                        onClick = { onSend(qp, attachPhoto) },
                        label = { Text(qp) }
                    )
                }
            }
            if (hasPhotoPreview) {
                FilterChip(
                    selected = attachPhoto,
                    onClick = { attachPhoto = !attachPhoto },
                    label = { Text("Attach Active Photo Canvas") }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask for editing tips, color grades, or scripts...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val txt = input
                        input = ""
                        onSend(txt, attachPhoto)
                    },
                    enabled = input.isNotBlank() && aiTaskState !is AiTaskUiState.Loading,
                    modifier = Modifier.testTag("ai_send_chat_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Prompt", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun AiImageStudioTab(
    generatedBitmap: Bitmap?,
    imageAssets: List<AssetEntity>,
    isBusy: Boolean,
    onGenerateImage: (String) -> Unit,
    onEditImage: (AssetEntity?, String) -> Unit,
    onSendToPhoto: () -> Unit,
    onSendToVideo: () -> Unit
) {
    val scroll = rememberScrollState()
    var prompt by remember { mutableStateOf("") }
    var objectToRemove by remember { mutableStateOf("") }
    var selectedAsset by remember { mutableStateOf<AssetEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Gemini Nano Banana Image Studio", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Describe artwork to generate or edit instruction") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onGenerateImage(prompt) },
                enabled = prompt.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("ai_generate_image_button")
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Generate Image")
            }
            OutlinedButton(
                onClick = { onEditImage(selectedAsset, prompt.ifBlank { "Restyle with dramatic studio lighting" }) },
                enabled = !isBusy
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Edit Image")
            }
        }

        if (imageAssets.isNotEmpty()) {
            Text("Source Image for Editing (optional)", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = selectedAsset == null,
                        onClick = { selectedAsset = null },
                        label = { Text("Active Canvas / Last AI") }
                    )
                }
                items(imageAssets, key = { it.id }) { a ->
                    FilterChip(
                        selected = selectedAsset?.id == a.id,
                        onClick = { selectedAsset = a },
                        label = { Text(a.name) }
                    )
                }
            }
        }

        Text("1-Tap Smart Retouch", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onEditImage(selectedAsset, "Remove the background cleanly and place the subject on a clean dark studio backdrop.") },
                enabled = !isBusy
            ) {
                Text("Remove BG")
            }
            OutlinedButton(
                onClick = { onEditImage(selectedAsset, "Enhance clarity, sharpness, exposure balance, and rich studio color.") },
                enabled = !isBusy
            ) {
                Text("Enhance Photo")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = objectToRemove,
                onValueChange = { objectToRemove = it },
                label = { Text("Object to remove (e.g. microphone stand)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val obj = objectToRemove.ifBlank { "unwanted background object" }
                    onEditImage(selectedAsset, "Remove $obj seamlessly and inpaint the surrounding scene naturally.")
                },
                enabled = !isBusy
            ) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Erase")
            }
        }

        if (generatedBitmap != null) {
            val img = remember(generatedBitmap) { generatedBitmap.asImageBitmap() }
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        bitmap = img,
                        contentDescription = "AI Generated Image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSendToPhoto) {
                            Icon(Icons.Default.Photo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("To Photo Studio")
                        }
                        OutlinedButton(onClick = onSendToVideo) {
                            Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("To Video Timeline")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSubtitlesTab(
    generatedSubtitles: List<SubtitleCue>,
    isBusy: Boolean,
    onGenerateSubtitles: (String) -> Unit,
    onInsertIntoVideo: () -> Unit
) {
    val scroll = rememberScrollState()
    var scriptInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Structured AI Subtitle Generator", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = scriptInput,
            onValueChange = { scriptInput = it },
            label = { Text("Paste transcript or describe your video topic") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onGenerateSubtitles(scriptInput) },
                enabled = scriptInput.isNotBlank() && !isBusy,
                modifier = Modifier.testTag("ai_generate_subtitles_button")
            ) {
                Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Generate Cues")
            }
            if (generatedSubtitles.isNotEmpty()) {
                OutlinedButton(
                    onClick = onInsertIntoVideo,
                    modifier = Modifier.testTag("insert_subtitles_video_button")
                ) {
                    Text("Insert into Video")
                }
            }
        }

        generatedSubtitles.forEach { cue ->
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        "${formatDurationMs(cue.startMs)} → ${formatDurationMs(cue.endMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(cue.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun AiColorVoiceVideoTab(
    aiColorSuggestion: AiColorSuggestion?,
    videoProviderStatus: ExternalVideoProviderStatus,
    isBusy: Boolean,
    onRequestColorGrade: (String) -> Unit,
    onApplyColorGrade: () -> Unit,
    onGenerateVoiceover: (String) -> Unit
) {
    val scroll = rememberScrollState()
    var moodPrompt by remember { mutableStateOf("") }
    var voiceScript by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("AI Color Grade Advisor", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = moodPrompt,
                    onValueChange = { moodPrompt = it },
                    label = { Text("Describe visual mood (e.g. Moody cyberpunk cyan & amber)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRequestColorGrade(moodPrompt) },
                        enabled = moodPrompt.isNotBlank() && !isBusy
                    ) {
                        Icon(Icons.Default.ColorLens, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generate Look")
                    }
                    if (aiColorSuggestion != null) {
                        OutlinedButton(onClick = onApplyColorGrade) {
                            Text("Apply to Active Media")
                        }
                    }
                }
                if (aiColorSuggestion != null) {
                    Text(aiColorSuggestion.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(aiColorSuggestion.rationale, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("AI Voiceover Synthesis (WAV)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = voiceScript,
                    onValueChange = { voiceScript = it },
                    label = { Text("Enter narration script to synthesize to Audio Studio") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onGenerateVoiceover(voiceScript) },
                    enabled = voiceScript.isNotBlank() && !isBusy,
                    modifier = Modifier.testTag("ai_synthesize_voice_button")
                ) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Synthesize Voiceover WAV")
                }
            }
        }

        StudioCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.secondary) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Text-to-Video & Image-to-Video", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    videoProviderStatus.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
