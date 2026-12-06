package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AudioSourceMode
import com.example.model.CountdownOption
import com.example.model.FrameRate
import com.example.model.RecordingSettings
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tv_recorder_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val RESOLUTION = stringPreferencesKey("resolution")
        val FRAME_RATE = stringPreferencesKey("frame_rate")
        val BITRATE = stringPreferencesKey("bitrate")
        val AUDIO_MODE = stringPreferencesKey("audio_mode")
        val COUNTDOWN = stringPreferencesKey("countdown")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_tree_uri")
        val CUSTOM_FOLDER_NAME = stringPreferencesKey("custom_folder_name")
    }

    val settingsFlow: Flow<RecordingSettings> = context.dataStore.data.map { prefs ->
        RecordingSettings(
            language = prefs[Keys.APP_LANGUAGE]?.let { name ->
                AppLanguage.entries.find { it.name == name }
            } ?: AppLanguage.SYSTEM,
            resolution = prefs[Keys.RESOLUTION]?.let { name ->
                VideoResolution.entries.find { it.name == name }
            } ?: VideoResolution.FHD_1080P,
            frameRate = prefs[Keys.FRAME_RATE]?.let { name ->
                FrameRate.entries.find { it.name == name }
            } ?: FrameRate.FPS_30,
            bitrate = prefs[Keys.BITRATE]?.let { name ->
                VideoBitrate.entries.find { it.name == name }
            } ?: VideoBitrate.MEDIUM_8M,
            audioMode = prefs[Keys.AUDIO_MODE]?.let { name ->
                AudioSourceMode.entries.find { it.name == name }
            } ?: AudioSourceMode.NONE,
            countdown = prefs[Keys.COUNTDOWN]?.let { name ->
                CountdownOption.entries.find { it.name == name }
            } ?: CountdownOption.THREE,
            customTreeUri = prefs[Keys.CUSTOM_TREE_URI],
            customFolderName = prefs[Keys.CUSTOM_FOLDER_NAME]
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setResolution(resolution: VideoResolution) {
        context.dataStore.edit { it[Keys.RESOLUTION] = resolution.name }
    }

    suspend fun setFrameRate(frameRate: FrameRate) {
        context.dataStore.edit { it[Keys.FRAME_RATE] = frameRate.name }
    }

    suspend fun setBitrate(bitrate: VideoBitrate) {
        context.dataStore.edit { it[Keys.BITRATE] = bitrate.name }
    }

    suspend fun setAudioMode(audioMode: AudioSourceMode) {
        context.dataStore.edit { it[Keys.AUDIO_MODE] = audioMode.name }
    }

    suspend fun setCountdown(countdown: CountdownOption) {
        context.dataStore.edit { it[Keys.COUNTDOWN] = countdown.name }
    }

    suspend fun setCustomFolder(treeUri: String?, folderName: String?) {
        context.dataStore.edit { prefs ->
            if (treeUri != null) {
                prefs[Keys.CUSTOM_TREE_URI] = treeUri
                if (folderName != null) {
                    prefs[Keys.CUSTOM_FOLDER_NAME] = folderName
                } else {
                    prefs.remove(Keys.CUSTOM_FOLDER_NAME)
                }
            } else {
                prefs.remove(Keys.CUSTOM_TREE_URI)
                prefs.remove(Keys.CUSTOM_FOLDER_NAME)
            }
        }
    }
}
