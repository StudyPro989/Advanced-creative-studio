package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiColorSuggestion
import com.example.ai.AiStudioService
import com.example.ai.FirebaseAiStudioService
import com.example.ai.SubtitleCue
import com.example.core.firebase.authStateFlow
import com.example.core.model.AspectRatioOption
import com.example.core.model.AssetCategory
import com.example.core.model.AudioTrackState
import com.example.core.model.BrushStroke
import com.example.core.model.ColorGradeSettings
import com.example.core.model.ExportSettings
import com.example.core.model.PhotoLayer
import com.example.core.model.PhotoLayerType
import com.example.core.model.PhotoShapeType
import com.example.core.model.ProjectDocument
import com.example.core.model.ProjectJsonSerializer
import com.example.core.model.ProjectType
import com.example.core.model.VideoClip
import com.example.core.model.VideoTextOverlay
import com.example.data.local.AssetEntity
import com.example.data.local.ExportRecordEntity
import com.example.data.local.PresetEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.StudioPreferences
import com.example.data.local.StudioSettingsState
import com.example.data.repository.StorageStats
import com.example.data.repository.StudioRepository
import com.example.data.repository.StudioTemplate
import com.example.media.AudioEngine
import com.example.media.DeviceVideoCapabilities
import com.example.media.MediaStoreHelper
import com.example.media.PhotoEngine
import com.example.media.VideoEngine
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val label: String) : ExportUiState
    data class Success(val message: String, val outputUri: String) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

sealed interface AiTaskUiState {
    data object Idle : AiTaskUiState
    data class Loading(val label: String) : AiTaskUiState
    data class Streaming(val text: String) : AiTaskUiState
    data class Success(val message: String) : AiTaskUiState
    data class Error(val message: String) : AiTaskUiState
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String
)

class StudioViewModel(
    private val appContext: Context,
    private val repository: StudioRepository,
    private val preferences: StudioPreferences,
    private val aiService: AiStudioService
) : ViewModel() {

    val projects: StateFlow<List<ProjectEntity>> = repository.projectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val assets: StateFlow<List<AssetEntity>> = repository.assetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val exports: StateFlow<List<ExportRecordEntity>> = repository.exportsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val presets: StateFlow<List<PresetEntity>> = repository.presetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val settings: StateFlow<StudioSettingsState> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StudioSettingsState())

    private val firebaseInitialized: Boolean = FirebaseApp.getApps(appContext).isNotEmpty()

    val currentUser: StateFlow<FirebaseUser?> = if (firebaseInitialized) {
        runCatching {
            Firebase.auth.authStateFlow()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), Firebase.auth.currentUser)
        }.getOrElse {
            MutableStateFlow<FirebaseUser?>(null).asStateFlow()
        }
    } else {
        MutableStateFlow<FirebaseUser?>(null).asStateFlow()
    }

    val templates: List<StudioTemplate> = repository.builtInTemplates

    val videoCapabilities: DeviceVideoCapabilities by lazy {
        MediaStoreHelper.probeVideoEncoderCapabilities()
    }

    private val _activeProject = MutableStateFlow<ProjectEntity?>(null)
    val activeProject: StateFlow<ProjectEntity?> = _activeProject.asStateFlow()

    private val _activeDocument = MutableStateFlow(ProjectDocument())
    val activeDocument: StateFlow<ProjectDocument> = _activeDocument.asStateFlow()

    private val undoStack = ArrayDeque<ProjectDocument>()
    private val redoStack = ArrayDeque<ProjectDocument>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _selectedPhotoLayerId = MutableStateFlow<String?>(null)
    val selectedPhotoLayerId: StateFlow<String?> = _selectedPhotoLayerId.asStateFlow()

    private val _selectedAudioTrackId = MutableStateFlow<String?>(null)
    val selectedAudioTrackId: StateFlow<String?> = _selectedAudioTrackId.asStateFlow()

    private val _photoPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val photoPreviewBitmap: StateFlow<Bitmap?> = _photoPreviewBitmap.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats(0L, 0L, 0L))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow<String>("Local mode")
    val cloudSyncStatus: StateFlow<String> = _cloudSyncStatus.asStateFlow()

    // Audio playback / recording state
    private val audioPlayback = AudioEngine.AudioPlaybackController()
    private var activeRecorder: AudioEngine.MicRecorderSession? = null
    private var activeRecordingFile: File? = null

    private val _isRecordingAudio = MutableStateFlow(false)
    val isRecordingAudio: StateFlow<Boolean> = _isRecordingAudio.asStateFlow()

    private val _micAmplitude = MutableStateFlow(0f)
    val micAmplitude: StateFlow<Float> = _micAmplitude.asStateFlow()

    private val _isPlayingAudioMix = MutableStateFlow(false)
    val isPlayingAudioMix: StateFlow<Boolean> = _isPlayingAudioMix.asStateFlow()

    private val _audioPlaybackProgress = MutableStateFlow(0f)
    val audioPlaybackProgress: StateFlow<Float> = _audioPlaybackProgress.asStateFlow()

    // AI Studio state
    private val _aiTaskState = MutableStateFlow<AiTaskUiState>(AiTaskUiState.Idle)
    val aiTaskState: StateFlow<AiTaskUiState> = _aiTaskState.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(
        listOf(
            AiChatMessage(
                isUser = false,
                text = "Welcome to AI Creative Studio. Ask me for color grading recipes, short-form scripts, subtitle generation, or studio tool guidance."
            )
        )
    )
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _generatedAiBitmap = MutableStateFlow<Bitmap?>(null)
    val generatedAiBitmap: StateFlow<Bitmap?> = _generatedAiBitmap.asStateFlow()

    private val _aiColorSuggestion = MutableStateFlow<AiColorSuggestion?>(null)
    val aiColorSuggestion: StateFlow<AiColorSuggestion?> = _aiColorSuggestion.asStateFlow()

    private val _generatedSubtitles = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val generatedSubtitles: StateFlow<List<SubtitleCue>> = _generatedSubtitles.asStateFlow()

    val videoProviderStatus = aiService.getVideoProviderStatus()

    private var autosaveJob: Job? = null
    private var photoRenderJob: Job? = null
    private var exportCancelHandle: (() -> Unit)? = null
    private var cloudProjectsListenerJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureBuiltInPresetsSeeded()
            refreshStorageStats()
        }
        // Crash recovery: reopen last active project if available
        viewModelScope.launch {
            preferences.settingsFlow.collectLatest { st ->
                if (_activeProject.value == null && st.activeProjectId.isNotBlank()) {
                    val recovered = repository.getProject(st.activeProjectId)
                    if (recovered != null) {
                        loadProjectIntoWorkspace(recovered)
                    }
                }
            }
        }
        // Cloud sync listener when signed in
        viewModelScope.launch {
            currentUser.collectLatest { user ->
                cloudProjectsListenerJob?.cancel()
                if (user == null) {
                    _cloudSyncStatus.value = if (firebaseInitialized) {
                        "Offline-first (Sign in for Cloud Sync)"
                    } else {
                        "Offline-first (Local storage mode)"
                    }
                } else {
                    _cloudSyncStatus.value = "Signed in as ${user.displayName ?: user.email ?: "Creator"}"
                    repository.syncUserProfile(
                        uid = user.uid,
                        displayName = user.displayName ?: "Creator",
                        email = user.email,
                        photoUrl = user.photoUrl?.toString(),
                        darkTheme = settings.value.darkTheme,
                        defaultQuality = settings.value.defaultExportQuality
                    )
                    cloudProjectsListenerJob = launch {
                        repository.cloudSync.observeCloudProjects(user.uid)
                            .catch { err ->
                                val fsErr = generateSequence(err) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (fsErr == null && err is CancellationException) throw err
                                _cloudSyncStatus.value = "Cloud error: ${(fsErr ?: err).localizedMessage ?: "Sync unavailable"}"
                            }
                            .collect { cloudList ->
                                repository.restoreProjectsFromCloud(cloudList)
                                _cloudSyncStatus.value = "Synced (${cloudList.size} cloud projects)"
                            }
                    }
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = repository.computeStorageStats()
        }
    }

    private fun loadProjectIntoWorkspace(project: ProjectEntity) {
        val doc = ProjectJsonSerializer.fromJson(project.documentJson)
        undoStack.clear()
        redoStack.clear()
        _canUndo.value = false
        _canRedo.value = false
        _activeProject.value = project
        _activeDocument.value = doc
        _selectedClipId.value = doc.videoClips.firstOrNull()?.id
        _selectedPhotoLayerId.value = doc.photoLayers.lastOrNull()?.id
        _selectedAudioTrackId.value = doc.audioTracks.firstOrNull()?.id
        triggerPhotoCompositeRender(doc)
    }

    fun openProject(projectId: String, onOpened: (ProjectType) -> Unit = {}) {
        viewModelScope.launch {
            val proj = repository.getProject(projectId) ?: return@launch
            loadProjectIntoWorkspace(proj)
            preferences.setActiveProjectId(proj.id)
            onOpened(ProjectType.fromRaw(proj.projectType))
        }
    }

    fun createNewProject(
        name: String,
        type: ProjectType,
        aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
        fps: Int = 30,
        onCreated: (ProjectType) -> Unit = {}
    ) {
        viewModelScope.launch {
            val proj = repository.createProject(name, type, aspectRatio, fps)
            loadProjectIntoWorkspace(proj)
            preferences.setActiveProjectId(proj.id)
            if (currentUser.value != null && settings.value.autoCloudBackupEnabled) {
                repository.syncProjectToCloud(proj)
            }
            onCreated(type)
        }
    }

    fun createFromTemplate(template: StudioTemplate, onCreated: (ProjectType) -> Unit) {
        createNewProject(
            name = template.title,
            type = template.projectType,
            aspectRatio = template.aspectRatio,
            fps = template.fps,
            onCreated = onCreated
        )
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newName)
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = repository.getProject(projectId)
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            repository.duplicateProject(projectId)
            _statusMessage.value = "Project duplicated."
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId, deleteFromCloudIfSignedIn = currentUser.value != null)
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = null
                _activeDocument.value = ProjectDocument()
                preferences.setActiveProjectId("")
            }
            _statusMessage.value = "Project deleted."
        }
    }

    fun syncAllDirtyProjectsToCloud() {
        viewModelScope.launch {
            if (currentUser.value == null) {
                _statusMessage.value = "Sign in with Google first to sync projects."
                return@launch
            }
            _cloudSyncStatus.value = "Syncing..."
            var synced = 0
            var failed = 0
            for (proj in projects.value) {
                val res = repository.syncProjectToCloud(proj)
                if (res.isSuccess) synced++ else failed++
            }
            _cloudSyncStatus.value = if (failed == 0) {
                "Synced $synced projects to cloud"
            } else {
                "Synced $synced projects ($failed failed)"
            }
        }
    }

    private fun updateDocument(mutate: (ProjectDocument) -> ProjectDocument) {
        val current = _activeDocument.value
        val next = mutate(current)
        if (next == current) return
        undoStack.addLast(current)
        if (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = false
        _activeDocument.value = next
        triggerPhotoCompositeRender(next)
        scheduleAutosave(next)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(_activeDocument.value)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        _activeDocument.value = prev
        triggerPhotoCompositeRender(prev)
        scheduleAutosave(prev)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_activeDocument.value)
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        _activeDocument.value = next
        triggerPhotoCompositeRender(next)
        scheduleAutosave(next)
    }

    private fun scheduleAutosave(doc: ProjectDocument) {
        if (!settings.value.autosaveEnabled) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(500L)
            persistNow(doc)
        }
    }

    fun saveActiveProjectNow() {
        viewModelScope.launch {
            persistNow(_activeDocument.value)
            _statusMessage.value = "Project saved."
        }
    }

    private suspend fun persistNow(doc: ProjectDocument) {
        var proj = _activeProject.value
        if (proj == null) {
            proj = repository.createProject("Quick Studio Project", ProjectType.VIDEO)
            preferences.setActiveProjectId(proj.id)
        }
        val saved = repository.saveProjectDocument(proj, doc)
        _activeProject.value = saved
        if (currentUser.value != null && settings.value.autoCloudBackupEnabled) {
            repository.syncProjectToCloud(saved)
        }
    }

    // --- MEDIA IMPORT & ASSETS ---

    fun importMediaUri(
        uri: Uri,
        forcedCategory: AssetCategory? = null,
        addToCurrentStudio: ProjectType? = null
    ) {
        viewModelScope.launch {
            val res = repository.importMediaFromUri(uri, forcedCategory)
            res.onSuccess { asset ->
                refreshStorageStats()
                _statusMessage.value = "Imported ${asset.name}"
                when (addToCurrentStudio) {
                    ProjectType.VIDEO -> addAssetToVideoTimeline(asset)
                    ProjectType.PHOTO -> addAssetToPhotoCanvas(asset)
                    ProjectType.AUDIO -> addAssetToAudioStudio(asset)
                    null -> {}
                }
            }.onFailure { err ->
                _statusMessage.value = "Import failed: ${err.localizedMessage ?: "Unsupported file"}"
            }
        }
    }

    fun renameAsset(assetId: String, newName: String) {
        viewModelScope.launch { repository.renameAsset(assetId, newName) }
    }

    fun toggleAssetFavorite(assetId: String) {
        viewModelScope.launch { repository.toggleAssetFavorite(assetId) }
    }

    fun deleteAsset(assetId: String) {
        viewModelScope.launch {
            repository.deleteAsset(assetId)
            refreshStorageStats()
        }
    }

    // --- VIDEO STUDIO ACTIONS ---

    fun ensureActiveProjectForStudio(type: ProjectType) {
        if (_activeProject.value == null) {
            createNewProject("Untitled ${type.label}", type)
        }
    }

    fun addAssetToVideoTimeline(asset: AssetEntity, trackId: String = "v1") {
        ensureActiveProjectForStudio(ProjectType.VIDEO)
        val cat = AssetCategory.fromRaw(asset.category)
        if (cat == AssetCategory.AUDIO) {
            addAssetToAudioStudio(asset)
            return
        }
        val isImage = cat == AssetCategory.IMAGE || cat == AssetCategory.STICKER
        val dur = if (isImage) 5_000L else asset.durationMs.coerceAtLeast(1_500L)
        val nextStart = _activeDocument.value.videoClips
            .filter { it.trackId == trackId }
            .maxOfOrNull { it.timelineStartMs + it.effectiveDurationMs } ?: 0L

        val clip = VideoClip(
            trackId = trackId,
            assetId = asset.id,
            uri = asset.sourceUri,
            title = asset.name,
            isImage = isImage,
            sourceDurationMs = dur,
            trimStartMs = 0L,
            trimEndMs = dur,
            timelineStartMs = nextStart
        )
        updateDocument { doc ->
            doc.copy(videoClips = doc.videoClips + clip)
        }
        _selectedClipId.value = clip.id
    }

    fun selectClip(clipId: String?) {
        _selectedClipId.value = clipId
    }

    fun updateClip(clipId: String, transform: (VideoClip) -> VideoClip) {
        updateDocument { doc ->
            doc.copy(
                videoClips = doc.videoClips.map { c ->
                    if (c.id == clipId) transform(c) else c
                }
            )
        }
    }

    fun splitClipAtPlayhead(clipId: String, playheadOffsetWithinClipMs: Long) {
        val doc = _activeDocument.value
        val clip = doc.videoClips.firstOrNull { it.id == clipId } ?: return
        val sourceSplit = clip.trimStartMs + (playheadOffsetWithinClipMs * clip.speed).toLong()
        if (sourceSplit <= clip.trimStartMs + 300L || sourceSplit >= clip.trimEndMs - 300L) {
            _statusMessage.value = "Move playhead away from clip edges to split."
            return
        }
        val firstHalf = clip.copy(trimEndMs = sourceSplit)
        val secondHalf = clip.copy(
            id = UUID.randomUUID().toString(),
            title = "${clip.title} (2)",
            trimStartMs = sourceSplit,
            timelineStartMs = clip.timelineStartMs + firstHalf.effectiveDurationMs
        )
        updateDocument { d ->
            val updated = d.videoClips.flatMap { c ->
                if (c.id == clipId) listOf(firstHalf, secondHalf) else listOf(c)
            }
            d.copy(videoClips = updated)
        }
        _selectedClipId.value = secondHalf.id
    }

    fun duplicateClip(clipId: String) {
        val doc = _activeDocument.value
        val clip = doc.videoClips.firstOrNull { it.id == clipId } ?: return
        val endTime = doc.videoClips.filter { it.trackId == clip.trackId }
            .maxOfOrNull { it.timelineStartMs + it.effectiveDurationMs } ?: 0L
        val copy = clip.copy(
            id = UUID.randomUUID().toString(),
            title = "${clip.title} Copy",
            timelineStartMs = endTime
        )
        updateDocument { d -> d.copy(videoClips = d.videoClips + copy) }
        _selectedClipId.value = copy.id
    }

    fun deleteClip(clipId: String) {
        updateDocument { doc ->
            val remaining = doc.videoClips.filterNot { it.id == clipId }
            doc.copy(videoClips = remaining)
        }
        if (_selectedClipId.value == clipId) {
            _selectedClipId.value = _activeDocument.value.videoClips.firstOrNull()?.id
        }
    }

    fun moveClipOrder(clipId: String, direction: Int) {
        val list = _activeDocument.value.videoClips.toMutableList()
        val idx = list.indexOfFirst { it.id == clipId }
        val target = idx + direction
        if (idx < 0 || target !in list.indices) return
        val item = list.removeAt(idx)
        list.add(target, item)
        // Recalculate sequential timeline starts on the track
        var cursor = 0L
        val reflowed = list.map { c ->
            if (c.trackId == item.trackId) {
                val updated = c.copy(timelineStartMs = cursor)
                cursor += updated.effectiveDurationMs
                updated
            } else c
        }
        updateDocument { it.copy(videoClips = reflowed) }
    }

    fun addTextOverlay(text: String, isSubtitle: Boolean = false) {
        ensureActiveProjectForStudio(ProjectType.VIDEO)
        val overlay = VideoTextOverlay(
            text = text.ifBlank { "Studio Title" },
            isSubtitle = isSubtitle,
            posY = if (isSubtitle) 0.86f else 0.5f,
            fontSizeSp = if (isSubtitle) 20f else 30f,
            backgroundHex = if (isSubtitle) 0x99000000 else 0x00000000
        )
        updateDocument { it.copy(textOverlays = it.textOverlays + overlay) }
    }

    fun updateTextOverlay(overlayId: String, transform: (VideoTextOverlay) -> VideoTextOverlay) {
        updateDocument { doc ->
            doc.copy(textOverlays = doc.textOverlays.map { if (it.id == overlayId) transform(it) else it })
        }
    }

    fun deleteTextOverlay(overlayId: String) {
        updateDocument { doc -> doc.copy(textOverlays = doc.textOverlays.filterNot { it.id == overlayId }) }
    }

    fun setVideoAspectRatio(option: AspectRatioOption) {
        updateDocument { doc ->
            doc.copy(
                aspectRatio = option,
                exportSettings = doc.exportSettings.copy(width = option.width, height = option.height)
            )
        }
    }

    fun toggleVideoStabilization() {
        updateDocument { it.copy(stabilizationEnabled = !it.stabilizationEnabled) }
    }

    fun applyColorPresetToActiveClip(preset: PresetEntity) {
        val grade = runCatching {
            ProjectJsonSerializer.jsonToColorGrade(org.json.JSONObject(preset.configJson))
        }.getOrNull() ?: return

        val clipId = _selectedClipId.value
        if (clipId != null && _activeDocument.value.videoClips.any { it.id == clipId }) {
            updateClip(clipId) { it.copy(colorGrade = grade) }
        }
        val layerId = _selectedPhotoLayerId.value
        if (layerId != null && _activeDocument.value.photoLayers.any { it.id == layerId }) {
            updatePhotoLayer(layerId) { it.copy(adjustments = grade) }
        }
        _statusMessage.value = "Applied ${preset.name}"
    }

    // --- PHOTO STUDIO ACTIONS ---

    private fun triggerPhotoCompositeRender(doc: ProjectDocument) {
        if (doc.photoLayers.isEmpty()) {
            _photoPreviewBitmap.value = null
            return
        }
        photoRenderJob?.cancel()
        photoRenderJob = viewModelScope.launch {
            val bmp = PhotoEngine.renderComposite(appContext, doc, maxDimension = 960)
            _photoPreviewBitmap.value = bmp
        }
    }

    fun addAssetToPhotoCanvas(asset: AssetEntity) {
        ensureActiveProjectForStudio(ProjectType.PHOTO)
        val layer = PhotoLayer(
            name = asset.name,
            type = PhotoLayerType.IMAGE,
            imageUri = asset.sourceUri
        )
        updateDocument { doc ->
            val w = if (doc.photoLayers.isEmpty() && asset.width > 0) asset.width else doc.photoWidth
            val h = if (doc.photoLayers.isEmpty() && asset.height > 0) asset.height else doc.photoHeight
            doc.copy(photoWidth = w, photoHeight = h, photoLayers = doc.photoLayers + layer)
        }
        _selectedPhotoLayerId.value = layer.id
    }

    fun addPhotoTextLayer(text: String) {
        ensureActiveProjectForStudio(ProjectType.PHOTO)
        val layer = PhotoLayer(
            name = "Text: ${text.take(16)}",
            type = PhotoLayerType.TEXT,
            text = text.ifBlank { "CREATIVE STUDIO" },
            colorHex = 0xFF00E5FF
        )
        updateDocument { it.copy(photoLayers = it.photoLayers + layer) }
        _selectedPhotoLayerId.value = layer.id
    }

    fun addPhotoShapeLayer(shape: PhotoShapeType) {
        ensureActiveProjectForStudio(ProjectType.PHOTO)
        val layer = PhotoLayer(
            name = shape.label,
            type = PhotoLayerType.SHAPE,
            shapeType = shape,
            colorHex = 0xFF00E5FF,
            opacity = 0.85f
        )
        updateDocument { it.copy(photoLayers = it.photoLayers + layer) }
        _selectedPhotoLayerId.value = layer.id
    }

    fun addPhotoGradientLayer() {
        ensureActiveProjectForStudio(ProjectType.PHOTO)
        val layer = PhotoLayer(
            name = "Cyan Gradient",
            type = PhotoLayerType.GRADIENT,
            gradientStartHex = 0xFF00E5FF,
            gradientEndHex = 0xFF0E1014,
            opacity = 0.45f
        )
        updateDocument { it.copy(photoLayers = it.photoLayers + layer) }
        _selectedPhotoLayerId.value = layer.id
    }

    fun addPhotoBrushLayer() {
        ensureActiveProjectForStudio(ProjectType.PHOTO)
        val layer = PhotoLayer(
            name = "Paint Layer",
            type = PhotoLayerType.BRUSH
        )
        updateDocument { it.copy(photoLayers = it.photoLayers + layer) }
        _selectedPhotoLayerId.value = layer.id
    }

    fun selectPhotoLayer(layerId: String?) {
        _selectedPhotoLayerId.value = layerId
    }

    fun updatePhotoLayer(layerId: String, transform: (PhotoLayer) -> PhotoLayer) {
        updateDocument { doc ->
            doc.copy(photoLayers = doc.photoLayers.map { if (it.id == layerId) transform(it) else it })
        }
    }

    fun addBrushStrokeToSelectedLayer(stroke: BrushStroke) {
        var targetId = _selectedPhotoLayerId.value
        if (targetId == null || _activeDocument.value.photoLayers.none { it.id == targetId }) {
            addPhotoBrushLayer()
            targetId = _selectedPhotoLayerId.value
        }
        val id = targetId ?: return
        val layer = _activeDocument.value.photoLayers.firstOrNull { it.id == id } ?: return
        if (layer.locked) {
            _statusMessage.value = "Layer is locked."
            return
        }
        updatePhotoLayer(id) { it.copy(strokes = it.strokes + stroke) }
    }

    fun duplicatePhotoLayer(layerId: String) {
        val layer = _activeDocument.value.photoLayers.firstOrNull { it.id == layerId } ?: return
        val copy = layer.copy(
            id = UUID.randomUUID().toString(),
            name = "${layer.name} Copy"
        )
        updateDocument { it.copy(photoLayers = it.photoLayers + copy) }
        _selectedPhotoLayerId.value = copy.id
    }

    fun deletePhotoLayer(layerId: String) {
        updateDocument { it.copy(photoLayers = it.photoLayers.filterNot { l -> l.id == layerId }) }
        if (_selectedPhotoLayerId.value == layerId) {
            _selectedPhotoLayerId.value = _activeDocument.value.photoLayers.lastOrNull()?.id
        }
    }

    fun movePhotoLayer(layerId: String, delta: Int) {
        val list = _activeDocument.value.photoLayers.toMutableList()
        val idx = list.indexOfFirst { it.id == layerId }
        val target = idx + delta
        if (idx < 0 || target !in list.indices) return
        val item = list.removeAt(idx)
        list.add(target, item)
        updateDocument { it.copy(photoLayers = list) }
    }

    fun updatePhotoCropAndPerspective(
        cropLeft: Float,
        cropTop: Float,
        cropRight: Float,
        cropBottom: Float,
        perspectiveX: Float,
        perspectiveY: Float
    ) {
        updateDocument {
            it.copy(
                photoCropLeft = cropLeft.coerceIn(0f, 0.8f),
                photoCropTop = cropTop.coerceIn(0f, 0.8f),
                photoCropRight = cropRight.coerceIn(cropLeft + 0.2f, 1f),
                photoCropBottom = cropBottom.coerceIn(cropTop + 0.2f, 1f),
                photoPerspectiveX = perspectiveX.coerceIn(-0.25f, 0.25f),
                photoPerspectiveY = perspectiveY.coerceIn(-0.25f, 0.25f)
            )
        }
    }

    // --- AUDIO STUDIO ACTIONS ---

    fun addAssetToAudioStudio(asset: AssetEntity) {
        ensureActiveProjectForStudio(ProjectType.AUDIO)
        viewModelScope.launch {
            val (durMs, peaks) = AudioEngine.extractWaveformPeaks(appContext, asset.sourceUri)
            val finalDur = durMs.coerceAtLeast(asset.durationMs).coerceAtLeast(1000L)
            val track = AudioTrackState(
                name = asset.name,
                assetId = asset.id,
                uri = asset.sourceUri,
                durationMs = finalDur,
                trimStartMs = 0L,
                trimEndMs = finalDur,
                waveformPeaks = peaks
            )
            updateDocument { it.copy(audioTracks = it.audioTracks + track) }
            _selectedAudioTrackId.value = track.id
        }
    }

    fun startMicRecording() {
        if (_isRecordingAudio.value) return
        ensureActiveProjectForStudio(ProjectType.AUDIO)
        val recFile = File(appContext.filesDir, "studio_media/rec_${System.currentTimeMillis()}.wav")
        val session = AudioEngine.MicRecorderSession(recFile) { amp ->
            _micAmplitude.value = amp
        }
        val res = session.start(viewModelScope)
        res.onSuccess {
            activeRecorder = session
            activeRecordingFile = recFile
            _isRecordingAudio.value = true
        }.onFailure { err ->
            _statusMessage.value = err.localizedMessage ?: "Failed to start recording."
        }
    }

    fun stopMicRecording() {
        val session = activeRecorder ?: return
        viewModelScope.launch {
            val file = session.stop()
            activeRecorder = null
            _isRecordingAudio.value = false
            _micAmplitude.value = 0f
            val name = "Mic Recording ${System.currentTimeMillis().toString().takeLast(4)}.wav"
            val asset = repository.saveFileAsAsset(
                file = file,
                name = name,
                category = AssetCategory.AUDIO,
                mimeType = "audio/wav"
            )
            addAssetToAudioStudio(asset)
            refreshStorageStats()
        }
    }

    fun selectAudioTrack(trackId: String?) {
        _selectedAudioTrackId.value = trackId
    }

    fun updateAudioTrack(trackId: String, transform: (AudioTrackState) -> AudioTrackState) {
        updateDocument { doc ->
            doc.copy(audioTracks = doc.audioTracks.map { if (it.id == trackId) transform(it) else it })
        }
    }

    fun splitAudioTrack(trackId: String, splitMs: Long) {
        val track = _activeDocument.value.audioTracks.firstOrNull { it.id == trackId } ?: return
        if (splitMs <= track.trimStartMs + 300L || splitMs >= track.trimEndMs - 300L) {
            _statusMessage.value = "Cannot split too close to track edge."
            return
        }
        val first = track.copy(trimEndMs = splitMs)
        val second = track.copy(
            id = UUID.randomUUID().toString(),
            name = "${track.name} (Part 2)",
            trimStartMs = splitMs,
            offsetMs = track.offsetMs + (splitMs - track.trimStartMs)
        )
        updateDocument { doc ->
            doc.copy(audioTracks = doc.audioTracks.flatMap { if (it.id == trackId) listOf(first, second) else listOf(it) })
        }
        _selectedAudioTrackId.value = second.id
    }

    fun deleteAudioTrack(trackId: String) {
        updateDocument { it.copy(audioTracks = it.audioTracks.filterNot { t -> t.id == trackId }) }
        if (_selectedAudioTrackId.value == trackId) {
            _selectedAudioTrackId.value = _activeDocument.value.audioTracks.firstOrNull()?.id
        }
    }

    fun applyAudioPresetToSelectedTrack(preset: PresetEntity) {
        val trackId = _selectedAudioTrackId.value ?: return
        val dsp = runCatching {
            ProjectJsonSerializer.jsonToDsp(org.json.JSONObject(preset.configJson))
        }.getOrNull() ?: return
        updateAudioTrack(trackId) { it.copy(dsp = dsp) }
        _statusMessage.value = "Applied ${preset.name}"
    }

    fun updateMasterAudio(volume: Float, limiterEnabled: Boolean) {
        updateDocument { it.copy(masterVolume = volume.coerceIn(0f, 1.5f), masterLimiterEnabled = limiterEnabled) }
    }

    fun toggleAudioMixPlayback() {
        if (_isPlayingAudioMix.value) {
            audioPlayback.stop()
            _isPlayingAudioMix.value = false
            _audioPlaybackProgress.value = 0f
            return
        }
        val doc = _activeDocument.value
        if (doc.audioTracks.isEmpty()) {
            _statusMessage.value = "Add or record an audio track first."
            return
        }
        viewModelScope.launch {
            _isPlayingAudioMix.value = true
            val decoded = withContext(Dispatchers.IO) {
                doc.audioTracks.associate { t ->
                    t.id to AudioEngine.decodeToMonoPcm(appContext, t.uri)
                }
            }
            val mix = withContext(Dispatchers.Default) {
                AudioEngine.mixProjectToStereoPcm(appContext, doc, decoded)
            }
            if (mix.isEmpty()) {
                _isPlayingAudioMix.value = false
                _statusMessage.value = "No audible audio samples in active tracks."
                return@launch
            }
            audioPlayback.playStereoPcm(
                scope = viewModelScope,
                stereoPcm = mix,
                onProgress = { _audioPlaybackProgress.value = it },
                onFinished = {
                    _isPlayingAudioMix.value = false
                    _audioPlaybackProgress.value = 0f
                }
            )
        }
    }

    // --- AI CREATIVE STUDIO ---

    fun sendAiAssistantMessage(userPrompt: String, attachActivePhotoPreview: Boolean = false) {
        val clean = userPrompt.trim()
        if (clean.isEmpty()) return
        _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = true, text = clean)

        val doc = _activeDocument.value
        val contextSummary = buildString {
            append("Project: ${_activeProject.value?.name ?: "None"} (${_activeProject.value?.projectType ?: "VIDEO"}), ")
            append("Video clips: ${doc.videoClips.size}, Text overlays: ${doc.textOverlays.size}, ")
            append("Photo layers: ${doc.photoLayers.size}, Audio tracks: ${doc.audioTracks.size}")
        }
        val imageCtx = if (attachActivePhotoPreview) _photoPreviewBitmap.value else null

        viewModelScope.launch {
            _aiTaskState.value = AiTaskUiState.Loading("Thinking...")
            val historyContent = _aiMessages.value.dropLast(1).takeLast(8).map { msg ->
                com.google.firebase.ai.type.content(if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }
            val reply = aiService.streamAssistantReply(
                history = historyContent,
                userPrompt = clean,
                projectContextSummary = contextSummary,
                attachedImage = imageCtx,
                onChunk = { partial ->
                    _aiTaskState.value = AiTaskUiState.Streaming(partial)
                }
            )
            reply.onSuccess { fullText ->
                _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = false, text = fullText)
                _aiTaskState.value = AiTaskUiState.Success("Reply complete")
            }.onFailure { err ->
                _aiTaskState.value = AiTaskUiState.Error(err.localizedMessage ?: "AI assistant request failed.")
            }
        }
    }

    fun generateAiSubtitles(scriptOrTopic: String) {
        if (scriptOrTopic.isBlank()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskUiState.Loading("Generating timed subtitles...")
            val totalDuration = _activeDocument.value.videoClips
                .sumOf { it.effectiveDurationMs }
                .coerceAtLeast(10_000L)
            val res = aiService.generateStructuredSubtitles(scriptOrTopic, totalDuration)
            res.onSuccess { cues ->
                _generatedSubtitles.value = cues
                _aiTaskState.value = AiTaskUiState.Success("Generated ${cues.size} subtitle cues.")
            }.onFailure { err ->
                _aiTaskState.value = AiTaskUiState.Error(err.localizedMessage ?: "Subtitle generation failed.")
            }
        }
    }

    fun insertGeneratedSubtitlesIntoVideo() {
        val cues = _generatedSubtitles.value
        if (cues.isEmpty()) return
        ensureActiveProjectForStudio(ProjectType.VIDEO)
        val overlays = cues.map { cue ->
            VideoTextOverlay(
                text = cue.text,
                startMs = cue.startMs,
                endMs = cue.endMs,
                posY = 0.86f,
                fontSizeSp = 20f,
                backgroundHex = 0xAA0E1014,
                isSubtitle = true
            )
        }
        updateDocument { it.copy(textOverlays = it.textOverlays + overlays) }
        _statusMessage.value = "Inserted ${overlays.size} subtitles into Video timeline."
    }

    fun requestAiColorGrade(moodPrompt: String) {
        if (moodPrompt.isBlank()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskUiState.Loading("Designing cinematic color grade...")
            val res = aiService.suggestColorGrade(moodPrompt, _photoPreviewBitmap.value)
            res.onSuccess { suggestion ->
                _aiColorSuggestion.value = suggestion
                _aiTaskState.value = AiTaskUiState.Success("Created look: ${suggestion.title}")
            }.onFailure { err ->
                _aiTaskState.value = AiTaskUiState.Error(err.localizedMessage ?: "Color advisor failed.")
            }
        }
    }

    fun applyAiColorSuggestionToActiveTarget() {
        val suggestion = _aiColorSuggestion.value ?: return
        var applied = false
        val clipId = _selectedClipId.value
        if (clipId != null && _activeDocument.value.videoClips.any { it.id == clipId }) {
            updateClip(clipId) { it.copy(colorGrade = suggestion.grade) }
            applied = true
        }
        val layerId = _selectedPhotoLayerId.value
        if (layerId != null && _activeDocument.value.photoLayers.any { it.id == layerId }) {
            updatePhotoLayer(layerId) { it.copy(adjustments = suggestion.grade) }
            applied = true
        }
        _statusMessage.value = if (applied) {
            "Applied ${suggestion.title} to active media."
        } else {
            "Open a Video clip or Photo layer first to apply this color grade."
        }
    }

    private var lastGeneratedAiAsset: AssetEntity? = null

    fun generateAiImage(prompt: String) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskUiState.Loading("Synthesizing image with Gemini Nano Banana (30-60s)...")
            val res = aiService.generateImage(prompt)
            res.onSuccess { bmp ->
                _generatedAiBitmap.value = bmp
                val asset = repository.saveBitmapAsAsset(bmp, "AI_${prompt.take(18)}.png", AssetCategory.IMAGE)
                lastGeneratedAiAsset = asset
                refreshStorageStats()
                _aiTaskState.value = AiTaskUiState.Success("Image generated and saved to Asset Library.")
            }.onFailure { err ->
                _aiTaskState.value = AiTaskUiState.Error(err.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun editImageWithAi(sourceAsset: AssetEntity?, instruction: String) {
        val bmp = if (sourceAsset != null) {
            BitmapFactory.decodeFile(sourceAsset.localPath)
        } else {
            _generatedAiBitmap.value ?: _photoPreviewBitmap.value
        }
        if (bmp == null) {
            _aiTaskState.value = AiTaskUiState.Error("Select an image asset or open a photo layer first.")
            return
        }
        viewModelScope.launch {
            _aiTaskState.value = AiTaskUiState.Loading("Processing image with Gemini Nano Banana (30-60s)...")
            val res = aiService.editImage(bmp, instruction)
            res.onSuccess { edited ->
                _generatedAiBitmap.value = edited
                val asset = repository.saveBitmapAsAsset(edited, "AI_Edit_${System.currentTimeMillis().toString().takeLast(4)}.png", AssetCategory.IMAGE)
                lastGeneratedAiAsset = asset
                refreshStorageStats()
                _aiTaskState.value = AiTaskUiState.Success("Edited image saved to Asset Library.")
            }.onFailure { err ->
                _aiTaskState.value = AiTaskUiState.Error(err.localizedMessage ?: "AI image editing failed.")
            }
        }
    }

    fun sendLatestAiImageToStudio(target: ProjectType) {
        val asset = lastGeneratedAiAsset ?: assets.value.firstOrNull {
            val c = AssetCategory.fromRaw(it.category)
            c == AssetCategory.IMAGE || c == AssetCategory.STICKER
        }
        if (asset == null) {
            _statusMessage.value = "Generate or import an image first."
            return
        }
        when (target) {
            ProjectType.PHOTO -> addAssetToPhotoCanvas(asset)
            ProjectType.VIDEO -> addAssetToVideoTimeline(asset)
            ProjectType.AUDIO -> {}
        }
    }

    fun generateAiVoiceover(scriptText: String) {
        if (scriptText.isBlank()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskUiState.Loading("Synthesizing voiceover WAV...")
            val outFile = File(appContext.filesDir, "studio_media/ai_voice_${System.currentTimeMillis()}.wav")
            val res = aiService.synthesizeSpeechToWav(appContext, scriptText, outFile)
            res.onSuccess { file ->
                val asset = repository.saveFileAsAsset(
                    file = file,
                    name = "AI_Voice_${scriptText.take(14)}.wav",
                    category = AssetCategory.AUDIO,
                    mimeType = "audio/wav"
                )
                refreshStorageStats()
                addAssetToAudioStudio(asset)
                _aiTaskState.value = AiTaskUiState.Success("Voiceover saved to Assets & Audio Studio.")
            }.onFailure { err ->
                _aiTaskState.value = AiTaskUiState.Error(err.localizedMessage ?: "Voiceover synthesis failed.")
            }
        }
    }

    // --- UNIFIED EXPORT CENTER ---

    fun exportVideo(customSettings: ExportSettings? = null) {
        val proj = _activeProject.value ?: return
        val doc = _activeDocument.value
        val settingsToUse = customSettings ?: doc.exportSettings
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.02f, "Encoding MP4 (${settingsToUse.resolutionLabel} @ ${settingsToUse.fps}fps)...")
            val res = VideoEngine.exportVideoProject(
                context = appContext,
                projectName = proj.name,
                doc = doc,
                exportSettings = settingsToUse,
                onProgress = { p ->
                    _exportState.value = ExportUiState.Exporting(p, "Exporting Video (${(p * 100).toInt()}%)")
                },
                onCancelHandle = { handle -> exportCancelHandle = handle }
            )
            exportCancelHandle = null
            res.onSuccess { outcome ->
                val uriStr = outcome.mediaStoreUri?.toString() ?: Uri.fromFile(outcome.outputFile).toString()
                repository.recordExport(
                    projectId = proj.id,
                    projectName = proj.name,
                    mediaType = ProjectType.VIDEO,
                    format = "MP4",
                    resolution = "${settingsToUse.width}x${settingsToUse.height} ${settingsToUse.fps}fps",
                    outputUri = uriStr,
                    sizeBytes = outcome.fileSizeBytes,
                    durationMs = outcome.durationMs
                )
                _exportState.value = ExportUiState.Success("Saved MP4 to Movies/CreativeStudio", uriStr)
            }.onFailure { err ->
                _exportState.value = ExportUiState.Error(err.localizedMessage ?: "Video export failed.")
            }
        }
    }

    fun exportPhoto(format: String = "PNG", quality: Int = 95) {
        val proj = _activeProject.value ?: return
        val doc = _activeDocument.value
        if (doc.photoLayers.isEmpty()) {
            _exportState.value = ExportUiState.Error("Add at least one photo layer before exporting.")
            return
        }
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.4f, "Compositing layers to $format...")
            val res = PhotoEngine.exportPhotoProject(appContext, proj.name, doc, format, quality)
            res.onSuccess { outcome ->
                val uriStr = outcome.mediaStoreUri?.toString() ?: Uri.fromFile(outcome.outputFile).toString()
                repository.recordExport(
                    projectId = proj.id,
                    projectName = proj.name,
                    mediaType = ProjectType.PHOTO,
                    format = format,
                    resolution = "${doc.photoWidth}x${doc.photoHeight}",
                    outputUri = uriStr,
                    sizeBytes = outcome.fileSizeBytes
                )
                _exportState.value = ExportUiState.Success("Saved $format to Pictures/CreativeStudio", uriStr)
            }.onFailure { err ->
                _exportState.value = ExportUiState.Error(err.localizedMessage ?: "Photo export failed.")
            }
        }
    }

    fun exportAudio(format: String = "WAV") {
        val proj = _activeProject.value ?: return
        val doc = _activeDocument.value
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.25f, "Mixing tracks & DSP to $format...")
            val decoded = withContext(Dispatchers.IO) {
                doc.audioTracks.associate { it.id to AudioEngine.decodeToMonoPcm(appContext, it.uri) }
            }
            val mix = withContext(Dispatchers.Default) {
                AudioEngine.mixProjectToStereoPcm(appContext, doc, decoded)
            }
            _exportState.value = ExportUiState.Exporting(0.75f, "Encoding $format...")
            val res = AudioEngine.exportAudioProject(appContext, proj.name, mix, format)
            res.onSuccess { outcome ->
                val uriStr = outcome.mediaStoreUri?.toString() ?: Uri.fromFile(outcome.outputFile).toString()
                repository.recordExport(
                    projectId = proj.id,
                    projectName = proj.name,
                    mediaType = ProjectType.AUDIO,
                    format = format,
                    resolution = "44.1kHz Stereo",
                    outputUri = uriStr,
                    sizeBytes = outcome.fileSizeBytes,
                    durationMs = outcome.durationMs
                )
                _exportState.value = ExportUiState.Success("Saved $format to Music/CreativeStudio", uriStr)
            }.onFailure { err ->
                _exportState.value = ExportUiState.Error(err.localizedMessage ?: "Audio export failed.")
            }
        }
    }

    fun cancelExport() {
        exportCancelHandle?.invoke()
        exportCancelHandle = null
        _exportState.value = ExportUiState.Idle
    }

    fun dismissExportState() {
        _exportState.value = ExportUiState.Idle
    }

    // --- SETTINGS ---

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferences.setDarkTheme(enabled) }
    }

    fun setAutosaveEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutosaveEnabled(enabled) }
    }

    fun setProxyPlaybackEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setProxyPlaybackEnabled(enabled) }
    }

    fun setAutoCloudBackupEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCloudBackupEnabled(enabled) }
    }

    fun setDefaultExportQuality(quality: String) {
        viewModelScope.launch { preferences.setDefaultExportQuality(quality) }
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayback.stop()
        exportCancelHandle?.invoke()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                StudioViewModel(
                    appContext = app.applicationContext,
                    repository = StudioRepository(app.applicationContext),
                    preferences = StudioPreferences(app.applicationContext),
                    aiService = FirebaseAiStudioService()
                )
            }
        }
    }
}
