package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AspectRatioOption
import com.example.core.model.ProjectType
import com.example.data.local.AssetEntity
import com.example.data.local.ExportRecordEntity
import com.example.data.local.PresetEntity
import com.example.data.local.ProjectEntity
import com.example.data.repository.StorageStats
import com.example.data.repository.StudioTemplate
import com.example.ui.components.StudioCard
import com.example.ui.components.formatBytesHuman
import com.example.ui.navigation.StudioDestination

@Composable
fun HomeDashboardScreen(
    projects: List<ProjectEntity>,
    assets: List<AssetEntity>,
    exports: List<ExportRecordEntity>,
    presets: List<PresetEntity>,
    templates: List<StudioTemplate>,
    storageStats: StorageStats,
    cloudSyncStatus: String,
    isSignedIn: Boolean,
    isCompact: Boolean,
    onCreateProject: (String, ProjectType, AspectRatioOption, Int) -> Unit,
    onUseTemplate: (StudioTemplate) -> Unit,
    onOpenProject: (ProjectEntity) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onNavigate: (StudioDestination) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ProjectType?>(null) }
    var showCreateDialog by remember { mutableStateOf<ProjectType?>(null) }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    val filteredProjects = remember(projects, searchQuery, selectedCategory) {
        projects.filter { p ->
            val matchesCat = selectedCategory == null || p.projectType == selectedCategory!!.name
            val matchesQuery = searchQuery.isBlank() || p.name.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ULTIMATE CREATIVE STUDIO",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Creative Workspace",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                Surface(
                    onClick = { onNavigate(StudioDestination.SETTINGS) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSignedIn) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = "Cloud Sync Status",
                            tint = if (isSignedIn) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSignedIn) "Cloud Ready" else "Local Mode",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Studio Launchers Grid
        item {
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioLaunchCard(
                            title = "New Video",
                            subtitle = "Timeline & FX",
                            icon = Icons.Default.Movie,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { showCreateDialog = ProjectType.VIDEO },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("new_video_button")
                        )
                        StudioLaunchCard(
                            title = "New Photo",
                            subtitle = "Layers & Grade",
                            icon = Icons.Default.Photo,
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = { showCreateDialog = ProjectType.PHOTO },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("new_photo_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioLaunchCard(
                            title = "New Audio",
                            subtitle = "DAW & Mixer",
                            icon = Icons.Default.GraphicEq,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { showCreateDialog = ProjectType.AUDIO },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("new_audio_button")
                        )
                        StudioLaunchCard(
                            title = "AI Studio",
                            subtitle = "Gemini & Gen",
                            icon = Icons.Default.AutoAwesome,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onNavigate(StudioDestination.AI_STUDIO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_ai_studio_button")
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioLaunchCard(
                        title = "New Video",
                        subtitle = "Timeline & FX",
                        icon = Icons.Default.Movie,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { showCreateDialog = ProjectType.VIDEO },
                        modifier = Modifier.weight(1f)
                    )
                    StudioLaunchCard(
                        title = "New Photo",
                        subtitle = "Layers & Grade",
                        icon = Icons.Default.Photo,
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = { showCreateDialog = ProjectType.PHOTO },
                        modifier = Modifier.weight(1f)
                    )
                    StudioLaunchCard(
                        title = "New Audio",
                        subtitle = "DAW & Mixer",
                        icon = Icons.Default.GraphicEq,
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = { showCreateDialog = ProjectType.AUDIO },
                        modifier = Modifier.weight(1f)
                    )
                    StudioLaunchCard(
                        title = "AI Studio",
                        subtitle = "Gemini & Gen",
                        icon = Icons.Default.AutoAwesome,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigate(StudioDestination.AI_STUDIO) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Search & Project Categories
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search projects...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${projects.size})") }
                    )
                    ProjectType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedCategory == type,
                            onClick = { selectedCategory = if (selectedCategory == type) null else type },
                            label = { Text(type.label) }
                        )
                    }
                }
            }
        }

        // Recent Projects
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Projects", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { onNavigate(StudioDestination.PROJECTS) }) {
                    Text("View All")
                }
            }
        }

        if (filteredProjects.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text("No projects yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create a Video, Photo, or Audio project above or start from a template below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredProjects.take(6), key = { it.id }) { proj ->
                ProjectRowCard(
                    project = proj,
                    onOpen = { onOpenProject(proj) },
                    onRename = { renameTarget = proj },
                    onDuplicate = { onDuplicateProject(proj.id) },
                    onDelete = { onDeleteProject(proj.id) }
                )
            }
        }

        // Templates
        item {
            Text("Starter Templates", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(templates, key = { it.id }) { tpl ->
                    StudioCard(
                        modifier = Modifier
                            .width(230.dp)
                            .clickable { onUseTemplate(tpl) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tpl.projectType.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = tpl.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tpl.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Media, Presets, Storage & Export Summary
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onNavigate(StudioDestination.ASSETS) }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Asset Library", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${assets.size} media files",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "${presets.size} LUT & DSP presets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StudioCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onNavigate(StudioDestination.PROJECTS) }
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Storage,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Storage & Exports", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            formatBytesHuman(storageStats.mediaBytes + storageStats.databaseBytes),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            "${exports.size} completed exports",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync & Recovery", style = MaterialTheme.typography.titleSmall)
                        Text(
                            cloudSyncStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { onNavigate(StudioDestination.SETTINGS) }) {
                        Text("Manage")
                    }
                }
            }
        }
    }

    showCreateDialog?.let { type ->
        CreateProjectDialog(
            initialType = type,
            onDismiss = { showCreateDialog = null },
            onConfirm = { name, chosenType, ratio, fps ->
                showCreateDialog = null
                onCreateProject(name, chosenType, ratio, fps)
            }
        )
    }

    renameTarget?.let { target ->
        var editedName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Project name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(target.id, editedName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StudioLaunchCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ProjectRowCard(
    project: ProjectEntity,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    StudioCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val type = ProjectType.fromRaw(project.projectType)
            val icon = when (type) {
                ProjectType.VIDEO -> Icons.Default.Movie
                ProjectType.PHOTO -> Icons.Default.Photo
                ProjectType.AUDIO -> Icons.Default.GraphicEq
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = type.label, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${type.label} • ${project.aspectRatio} • ${project.width}x${project.height}" +
                        if (project.cloudDirty) " • Local" else " • Synced",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDuplicate) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CreateProjectDialog(
    initialType: ProjectType,
    onDismiss: () -> Unit,
    onConfirm: (String, ProjectType, AspectRatioOption, Int) -> Unit
) {
    var name by remember { mutableStateOf("My ${initialType.label} Project") }
    var type by remember { mutableStateOf(initialType) }
    var aspect by remember { mutableStateOf(AspectRatioOption.RATIO_16_9) }
    var fps by remember { mutableStateOf(30) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Studio Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Studio Type", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProjectType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                if (type != ProjectType.AUDIO) {
                    Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AspectRatioOption.entries) { opt ->
                            FilterChip(
                                selected = aspect == opt,
                                onClick = { aspect = opt },
                                label = { Text(opt.label) }
                            )
                        }
                    }
                }
                if (type == ProjectType.VIDEO) {
                    Text("Frame Rate", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(24, 30, 60).forEach { f ->
                            FilterChip(
                                selected = fps == f,
                                onClick = { fps = f },
                                label = { Text("${f}fps") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, type, aspect, fps) },
                modifier = Modifier.testTag("confirm_create_project")
            ) {
                Text("Open Studio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
