package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.firebase.GoogleSignInButton
import com.example.core.firebase.signOutGoogle
import com.example.data.local.StudioSettingsState
import com.example.data.repository.StorageStats
import com.example.media.DeviceVideoCapabilities
import com.example.ui.components.StudioCard
import com.example.ui.components.formatBytesHuman
import com.google.firebase.auth.FirebaseUser

@Composable
fun SettingsScreen(
    currentUser: FirebaseUser?,
    settings: StudioSettingsState,
    cloudSyncStatus: String,
    storageStats: StorageStats,
    videoCapabilities: DeviceVideoCapabilities,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleAutosave: (Boolean) -> Unit,
    onToggleProxy: (Boolean) -> Unit,
    onToggleAutoCloudBackup: (Boolean) -> Unit,
    onSelectExportQuality: (String) -> Unit,
    onSyncNow: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var authError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Studio Settings", style = MaterialTheme.typography.headlineMedium)
        }

        // Account & Cloud Sync
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Account & Cloud Sync", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = cloudSyncStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (currentUser == null) {
                        Text(
                            "Local offline editing works without an account. Sign in with Google to back up projects and presets to Firestore.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        GoogleSignInButton(
                            onAuthSuccess = { authError = null },
                            onAuthError = { authError = it }
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(currentUser.displayName ?: "Creator", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    currentUser.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSyncNow,
                                modifier = Modifier.testTag("settings_sync_now_button")
                            ) {
                                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync Projects")
                            }
                            OutlinedButton(
                                onClick = {
                                    signOutGoogle(credentialManager, scope)
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sign Out")
                            }
                        }
                    }
                    if (!authError.isNullOrBlank()) {
                        Text(
                            text = authError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Workspace Preferences
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Workspace & Performance", style = MaterialTheme.typography.titleMedium)

                    SettingSwitchRow(
                        title = "Dark Charcoal Theme",
                        subtitle = "Recommended for accurate color grading",
                        checked = settings.darkTheme,
                        onCheckedChange = onToggleDarkTheme
                    )
                    SettingSwitchRow(
                        title = "Autosave & Crash Recovery",
                        subtitle = "Automatically persist every timeline and layer edit",
                        checked = settings.autosaveEnabled,
                        onCheckedChange = onToggleAutosave
                    )
                    SettingSwitchRow(
                        title = "Proxy Preview Optimization",
                        subtitle = "Prefer 720p GL preview scaling for smoother scrubbing",
                        checked = settings.proxyPlaybackEnabled,
                        onCheckedChange = onToggleProxy
                    )
                    SettingSwitchRow(
                        title = "Auto Cloud Backup",
                        subtitle = "Upload saved projects to Firestore when signed in",
                        checked = settings.autoCloudBackupEnabled,
                        onCheckedChange = onToggleAutoCloudBackup
                    )

                    Text("Default Export Quality", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("MEDIUM", "HIGH", "MAX").forEach { q ->
                            FilterChip(
                                selected = settings.defaultExportQuality == q,
                                onClick = { onSelectExportQuality(q) },
                                label = { Text(q) }
                            )
                        }
                    }
                }
            }
        }

        // Device Diagnostics & Storage
        item {
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Hardware & Storage Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Video Encoder: ${videoCapabilities.encoderName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Max Hardware Resolution: ${videoCapabilities.maxWidth}x${videoCapabilities.maxHeight} @ ${videoCapabilities.maxFps}fps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Imported Media Cache: ${formatBytesHuman(storageStats.mediaBytes)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Project Database: ${formatBytesHuman(storageStats.databaseBytes)} • Free Device Space: ${formatBytesHuman(storageStats.availableBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
