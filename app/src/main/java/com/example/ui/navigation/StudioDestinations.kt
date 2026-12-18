package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class StudioDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val primaryPhoneBar: Boolean
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, true),
    VIDEO("video", "Video", Icons.Filled.Movie, Icons.Outlined.Movie, true),
    PHOTO("photo", "Photo", Icons.Filled.Photo, Icons.Outlined.Photo, true),
    AUDIO("audio", "Audio", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, true),
    AI_STUDIO("ai_studio", "AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, true),
    ASSETS("assets", "Assets", Icons.Filled.PermMedia, Icons.Outlined.PermMedia, false),
    PROJECTS("projects", "Projects", Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen, false),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, false)
}
