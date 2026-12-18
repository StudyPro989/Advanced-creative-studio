package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Database(
    entities = [
        ProjectEntity::class,
        AssetEntity::class,
        ExportRecordEntity::class,
        PresetEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "creative_studio.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "creative_studio_prefs"
)

data class StudioSettingsState(
    val darkTheme: Boolean = true,
    val autosaveEnabled: Boolean = true,
    val proxyPlaybackEnabled: Boolean = false,
    val autoCloudBackupEnabled: Boolean = true,
    val defaultExportQuality: String = "HIGH",
    val activeProjectId: String = ""
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTOSAVE = booleanPreferencesKey("autosave_enabled")
        val PROXY_PLAYBACK = booleanPreferencesKey("proxy_playback_enabled")
        val AUTO_CLOUD_BACKUP = booleanPreferencesKey("auto_cloud_backup")
        val DEFAULT_EXPORT_QUALITY = stringPreferencesKey("default_export_quality")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
    }

    val settingsFlow: Flow<StudioSettingsState> = context.studioDataStore.data.map { prefs ->
        StudioSettingsState(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autosaveEnabled = prefs[Keys.AUTOSAVE] ?: true,
            proxyPlaybackEnabled = prefs[Keys.PROXY_PLAYBACK] ?: false,
            autoCloudBackupEnabled = prefs[Keys.AUTO_CLOUD_BACKUP] ?: true,
            defaultExportQuality = prefs[Keys.DEFAULT_EXPORT_QUALITY] ?: "HIGH",
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: ""
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutosaveEnabled(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTOSAVE] = enabled }
    }

    suspend fun setProxyPlaybackEnabled(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.PROXY_PLAYBACK] = enabled }
    }

    suspend fun setAutoCloudBackupEnabled(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_CLOUD_BACKUP] = enabled }
    }

    suspend fun setDefaultExportQuality(quality: String) {
        context.studioDataStore.edit { it[Keys.DEFAULT_EXPORT_QUALITY] = quality }
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.studioDataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    }
}
