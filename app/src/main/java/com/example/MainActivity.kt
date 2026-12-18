package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.firebase.attemptAutoSignIn
import com.example.core.firebase.configureAppCheck
import com.example.core.model.ProjectType
import com.example.ui.StudioViewModel
import com.example.ui.components.ExportProgressDialog
import com.example.ui.navigation.StudioDestination
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AssetsScreen
import com.example.ui.screens.AudioStudioScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PhotoStudioScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.theme.CreativeStudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check before Firebase.ai / Firestore are accessed.
        configureAppCheck(this, intent)

        setContent {
            val viewModel: StudioViewModel = viewModel(factory = StudioViewModel.Factory)
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            CreativeStudioTheme(darkTheme = settings.darkTheme) {
                CreativeStudioShell(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreativeStudioShell(viewModel: StudioViewModel) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {},
            onUnauthenticated = {},
            scope = this
        )
    }

    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val assets by viewModel.assets.collectAsStateWithLifecycle()
    val exports by viewModel.exports.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val activeDocument by viewModel.activeDocument.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val selectedPhotoLayerId by viewModel.selectedPhotoLayerId.collectAsStateWithLifecycle()
    val selectedAudioTrackId by viewModel.selectedAudioTrackId.collectAsStateWithLifecycle()
    val photoPreviewBitmap by viewModel.photoPreviewBitmap.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val isRecordingAudio by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
    val micAmplitude by viewModel.micAmplitude.collectAsStateWithLifecycle()
    val isPlayingAudioMix by viewModel.isPlayingAudioMix.collectAsStateWithLifecycle()
    val audioPlaybackProgress by viewModel.audioPlaybackProgress.collectAsStateWithLifecycle()
    val aiTaskState by viewModel.aiTaskState.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val generatedAiBitmap by viewModel.generatedAiBitmap.collectAsStateWithLifecycle()
    val aiColorSuggestion by viewModel.aiColorSuggestion.collectAsStateWithLifecycle()
    val generatedSubtitles by viewModel.generatedSubtitles.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: StudioDestination.HOME.route

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    fun navigateTo(dest: StudioDestination) {
        navController.navigate(dest.route) {
            launchSingleTop = true
        }
    }

    fun destinationForProjectType(type: ProjectType): StudioDestination = when (type) {
        ProjectType.VIDEO -> StudioDestination.VIDEO
        ProjectType.PHOTO -> StudioDestination.PHOTO
        ProjectType.AUDIO -> StudioDestination.AUDIO
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 600.dp

        if (isCompact) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    val showCompactTopBar = currentRoute in listOf(
                        StudioDestination.HOME.route,
                        StudioDestination.ASSETS.route,
                        StudioDestination.PROJECTS.route,
                        StudioDestination.SETTINGS.route
                    )
                    if (showCompactTopBar) {
                        val currentDest = StudioDestination.entries.firstOrNull { it.route == currentRoute }
                            ?: StudioDestination.HOME
                        TopAppBar(
                            title = {
                                Text(
                                    text = if (currentDest == StudioDestination.HOME) "Creative Studio" else currentDest.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            actions = {
                                listOf(
                                    StudioDestination.ASSETS,
                                    StudioDestination.PROJECTS,
                                    StudioDestination.SETTINGS
                                ).forEach { utilDest ->
                                    IconButton(
                                        onClick = { navigateTo(utilDest) },
                                        modifier = Modifier.testTag("nav_${utilDest.route}_top")
                                    ) {
                                        Icon(
                                            imageVector = if (currentRoute == utilDest.route) utilDest.selectedIcon else utilDest.unselectedIcon,
                                            contentDescription = utilDest.label,
                                            tint = if (currentRoute == utilDest.route) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        StudioDestination.entries.filter { it.primaryPhoneBar }.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                StudioNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    isCompact = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    projects = projects,
                    assets = assets,
                    exports = exports,
                    presets = presets,
                    settings = settings,
                    currentUser = currentUser,
                    activeProject = activeProject,
                    activeDocument = activeDocument,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    selectedClipId = selectedClipId,
                    selectedPhotoLayerId = selectedPhotoLayerId,
                    selectedAudioTrackId = selectedAudioTrackId,
                    photoPreviewBitmap = photoPreviewBitmap,
                    storageStats = storageStats,
                    cloudSyncStatus = cloudSyncStatus,
                    isRecordingAudio = isRecordingAudio,
                    micAmplitude = micAmplitude,
                    isPlayingAudioMix = isPlayingAudioMix,
                    audioPlaybackProgress = audioPlaybackProgress,
                    aiTaskState = aiTaskState,
                    aiMessages = aiMessages,
                    generatedAiBitmap = generatedAiBitmap,
                    aiColorSuggestion = aiColorSuggestion,
                    generatedSubtitles = generatedSubtitles,
                    onNavigate = ::navigateTo,
                    onNavigateProjectType = { navigateTo(destinationForProjectType(it)) }
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                ) {
                    StudioDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label, maxLines = 1) },
                            modifier = Modifier.testTag("rail_${dest.route}")
                        )
                    }
                }
                Scaffold(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    StudioNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        isCompact = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        projects = projects,
                        assets = assets,
                        exports = exports,
                        presets = presets,
                        settings = settings,
                        currentUser = currentUser,
                        activeProject = activeProject,
                        activeDocument = activeDocument,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        selectedClipId = selectedClipId,
                        selectedPhotoLayerId = selectedPhotoLayerId,
                        selectedAudioTrackId = selectedAudioTrackId,
                        photoPreviewBitmap = photoPreviewBitmap,
                        storageStats = storageStats,
                        cloudSyncStatus = cloudSyncStatus,
                        isRecordingAudio = isRecordingAudio,
                        micAmplitude = micAmplitude,
                        isPlayingAudioMix = isPlayingAudioMix,
                        audioPlaybackProgress = audioPlaybackProgress,
                        aiTaskState = aiTaskState,
                        aiMessages = aiMessages,
                        generatedAiBitmap = generatedAiBitmap,
                        aiColorSuggestion = aiColorSuggestion,
                        generatedSubtitles = generatedSubtitles,
                        onNavigate = ::navigateTo,
                        onNavigateProjectType = { navigateTo(destinationForProjectType(it)) }
                    )
                }
            }
        }
    }

    ExportProgressDialog(
        state = exportState,
        onCancel = viewModel::cancelExport,
        onDismiss = viewModel::dismissExportState
    )
}

@Composable
private fun StudioNavHost(
    navController: NavHostController,
    viewModel: StudioViewModel,
    isCompact: Boolean,
    modifier: Modifier,
    projects: List<com.example.data.local.ProjectEntity>,
    assets: List<com.example.data.local.AssetEntity>,
    exports: List<com.example.data.local.ExportRecordEntity>,
    presets: List<com.example.data.local.PresetEntity>,
    settings: com.example.data.local.StudioSettingsState,
    currentUser: com.google.firebase.auth.FirebaseUser?,
    activeProject: com.example.data.local.ProjectEntity?,
    activeDocument: com.example.core.model.ProjectDocument,
    canUndo: Boolean,
    canRedo: Boolean,
    selectedClipId: String?,
    selectedPhotoLayerId: String?,
    selectedAudioTrackId: String?,
    photoPreviewBitmap: android.graphics.Bitmap?,
    storageStats: com.example.data.repository.StorageStats,
    cloudSyncStatus: String,
    isRecordingAudio: Boolean,
    micAmplitude: Float,
    isPlayingAudioMix: Boolean,
    audioPlaybackProgress: Float,
    aiTaskState: com.example.ui.AiTaskUiState,
    aiMessages: List<com.example.ui.AiChatMessage>,
    generatedAiBitmap: android.graphics.Bitmap?,
    aiColorSuggestion: com.example.ai.AiColorSuggestion?,
    generatedSubtitles: List<com.example.ai.SubtitleCue>,
    onNavigate: (StudioDestination) -> Unit,
    onNavigateProjectType: (ProjectType) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = StudioDestination.HOME.route,
        modifier = modifier
    ) {
        composable(StudioDestination.HOME.route) {
            HomeDashboardScreen(
                projects = projects,
                assets = assets,
                exports = exports,
                presets = presets,
                templates = viewModel.templates,
                storageStats = storageStats,
                cloudSyncStatus = cloudSyncStatus,
                isSignedIn = currentUser != null,
                isCompact = isCompact,
                onCreateProject = { name, type, ratio, fps ->
                    viewModel.createNewProject(name, type, ratio, fps, onNavigateProjectType)
                },
                onUseTemplate = { tpl ->
                    viewModel.createFromTemplate(tpl, onNavigateProjectType)
                },
                onOpenProject = { proj ->
                    viewModel.openProject(proj.id, onNavigateProjectType)
                },
                onRenameProject = viewModel::renameProject,
                onDuplicateProject = viewModel::duplicateProject,
                onDeleteProject = viewModel::deleteProject,
                onNavigate = onNavigate
            )
        }

        composable(StudioDestination.VIDEO.route) {
            VideoStudioScreen(
                projectName = activeProject?.name ?: "Untitled Video",
                document = activeDocument,
                selectedClipId = selectedClipId,
                assets = assets,
                presets = presets,
                canUndo = canUndo,
                canRedo = canRedo,
                videoCapabilities = viewModel.videoCapabilities,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onSave = viewModel::saveActiveProjectNow,
                onImportUri = { uri -> viewModel.importMediaUri(uri, addToCurrentStudio = ProjectType.VIDEO) },
                onAddAssetToTimeline = { asset -> viewModel.addAssetToVideoTimeline(asset) },
                onSelectClip = viewModel::selectClip,
                onUpdateClip = viewModel::updateClip,
                onSplitClip = viewModel::splitClipAtPlayhead,
                onDuplicateClip = viewModel::duplicateClip,
                onDeleteClip = viewModel::deleteClip,
                onMoveClip = viewModel::moveClipOrder,
                onAddTextOverlay = viewModel::addTextOverlay,
                onUpdateTextOverlay = viewModel::updateTextOverlay,
                onDeleteTextOverlay = viewModel::deleteTextOverlay,
                onSetAspectRatio = viewModel::setVideoAspectRatio,
                onToggleStabilization = viewModel::toggleVideoStabilization,
                onApplyPreset = viewModel::applyColorPresetToActiveClip,
                onExportVideo = viewModel::exportVideo
            )
        }

        composable(StudioDestination.PHOTO.route) {
            PhotoStudioScreen(
                projectName = activeProject?.name ?: "Untitled Photo",
                document = activeDocument,
                previewBitmap = photoPreviewBitmap,
                selectedLayerId = selectedPhotoLayerId,
                assets = assets,
                presets = presets,
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onSave = viewModel::saveActiveProjectNow,
                onImportPhotoUri = { uri -> viewModel.importMediaUri(uri, addToCurrentStudio = ProjectType.PHOTO) },
                onAddAssetToCanvas = viewModel::addAssetToPhotoCanvas,
                onAddTextLayer = viewModel::addPhotoTextLayer,
                onAddShapeLayer = viewModel::addPhotoShapeLayer,
                onAddGradientLayer = viewModel::addPhotoGradientLayer,
                onAddBrushLayer = viewModel::addPhotoBrushLayer,
                onSelectLayer = viewModel::selectPhotoLayer,
                onUpdateLayer = viewModel::updatePhotoLayer,
                onAddBrushStroke = viewModel::addBrushStrokeToSelectedLayer,
                onDuplicateLayer = viewModel::duplicatePhotoLayer,
                onDeleteLayer = viewModel::deletePhotoLayer,
                onMoveLayer = viewModel::movePhotoLayer,
                onUpdateCropAndPerspective = viewModel::updatePhotoCropAndPerspective,
                onApplyPreset = viewModel::applyColorPresetToActiveClip,
                onExportPhoto = viewModel::exportPhoto
            )
        }

        composable(StudioDestination.AUDIO.route) {
            AudioStudioScreen(
                projectName = activeProject?.name ?: "Untitled Audio",
                document = activeDocument,
                selectedTrackId = selectedAudioTrackId,
                assets = assets,
                presets = presets,
                canUndo = canUndo,
                canRedo = canRedo,
                isRecording = isRecordingAudio,
                micAmplitude = micAmplitude,
                isPlayingMix = isPlayingAudioMix,
                playbackProgress = audioPlaybackProgress,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onSave = viewModel::saveActiveProjectNow,
                onImportAudioUri = { uri -> viewModel.importMediaUri(uri, addToCurrentStudio = ProjectType.AUDIO) },
                onAddAssetToAudio = viewModel::addAssetToAudioStudio,
                onStartRecording = viewModel::startMicRecording,
                onStopRecording = viewModel::stopMicRecording,
                onSelectTrack = viewModel::selectAudioTrack,
                onUpdateTrack = viewModel::updateAudioTrack,
                onSplitTrack = viewModel::splitAudioTrack,
                onDeleteTrack = viewModel::deleteAudioTrack,
                onApplyAudioPreset = viewModel::applyAudioPresetToSelectedTrack,
                onUpdateMaster = viewModel::updateMasterAudio,
                onTogglePlayback = viewModel::toggleAudioMixPlayback,
                onExportAudio = viewModel::exportAudio
            )
        }

        composable(StudioDestination.AI_STUDIO.route) {
            val summary = "Project: ${activeProject?.name ?: "Quick Workspace"} • " +
                "${activeDocument.videoClips.size} clips, ${activeDocument.photoLayers.size} layers, ${activeDocument.audioTracks.size} audio tracks"
            AiStudioScreen(
                activeProjectSummary = summary,
                hasPhotoPreview = photoPreviewBitmap != null,
                aiTaskState = aiTaskState,
                messages = aiMessages,
                generatedBitmap = generatedAiBitmap,
                aiColorSuggestion = aiColorSuggestion,
                generatedSubtitles = generatedSubtitles,
                assets = assets,
                videoProviderStatus = viewModel.videoProviderStatus,
                onSendAssistantMessage = viewModel::sendAiAssistantMessage,
                onGenerateImage = viewModel::generateAiImage,
                onEditImage = viewModel::editImageWithAi,
                onGenerateSubtitles = viewModel::generateAiSubtitles,
                onInsertSubtitlesIntoVideo = {
                    viewModel.insertGeneratedSubtitlesIntoVideo()
                    onNavigate(StudioDestination.VIDEO)
                },
                onRequestColorGrade = viewModel::requestAiColorGrade,
                onApplyColorGrade = viewModel::applyAiColorSuggestionToActiveTarget,
                onGenerateVoiceover = { script ->
                    viewModel.generateAiVoiceover(script)
                },
                onSendGeneratedImageToPhoto = {
                    viewModel.sendLatestAiImageToStudio(ProjectType.PHOTO)
                    onNavigate(StudioDestination.PHOTO)
                },
                onSendGeneratedImageToVideo = {
                    viewModel.sendLatestAiImageToStudio(ProjectType.VIDEO)
                    onNavigate(StudioDestination.VIDEO)
                }
            )
        }

        composable(StudioDestination.ASSETS.route) {
            AssetsScreen(
                assets = assets,
                onImportUri = { uri, cat -> viewModel.importMediaUri(uri, forcedCategory = cat) },
                onRenameAsset = viewModel::renameAsset,
                onToggleFavorite = viewModel::toggleAssetFavorite,
                onDeleteAsset = viewModel::deleteAsset,
                onSendToVideo = { asset ->
                    viewModel.addAssetToVideoTimeline(asset)
                    onNavigate(StudioDestination.VIDEO)
                },
                onSendToPhoto = { asset ->
                    viewModel.addAssetToPhotoCanvas(asset)
                    onNavigate(StudioDestination.PHOTO)
                },
                onSendToAudio = { asset ->
                    viewModel.addAssetToAudioStudio(asset)
                    onNavigate(StudioDestination.AUDIO)
                }
            )
        }

        composable(StudioDestination.PROJECTS.route) {
            ProjectsScreen(
                projects = projects,
                exports = exports,
                isSignedIn = currentUser != null,
                onCreateProject = { name, type, ratio, fps ->
                    viewModel.createNewProject(name, type, ratio, fps, onNavigateProjectType)
                },
                onOpenProject = { proj ->
                    viewModel.openProject(proj.id, onNavigateProjectType)
                },
                onRenameProject = viewModel::renameProject,
                onDuplicateProject = viewModel::duplicateProject,
                onDeleteProject = viewModel::deleteProject,
                onSyncAllToCloud = viewModel::syncAllDirtyProjectsToCloud
            )
        }

        composable(StudioDestination.SETTINGS.route) {
            SettingsScreen(
                currentUser = currentUser,
                settings = settings,
                cloudSyncStatus = cloudSyncStatus,
                storageStats = storageStats,
                videoCapabilities = viewModel.videoCapabilities,
                onToggleDarkTheme = viewModel::setDarkTheme,
                onToggleAutosave = viewModel::setAutosaveEnabled,
                onToggleProxy = viewModel::setProxyPlaybackEnabled,
                onToggleAutoCloudBackup = viewModel::setAutoCloudBackupEnabled,
                onSelectExportQuality = viewModel::setDefaultExportQuality,
                onSyncNow = viewModel::syncAllDirtyProjectsToCloud
            )
        }
    }
}
