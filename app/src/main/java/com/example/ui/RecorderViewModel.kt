package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.RecordingStorageRepository
import com.example.data.SettingsRepository
import com.example.model.AppLanguage
import com.example.model.AudioSourceMode
import com.example.model.CountdownOption
import com.example.model.FrameRate
import com.example.model.RecordedVideo
import com.example.model.RecordingSettings
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import com.example.recorder.RecorderStatus
import com.example.recorder.RecordingRuntimeState
import com.example.recorder.RecordingStateHolder
import com.example.recorder.ScreenRecordService
import com.example.util.withAppLanguage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TvDestination {
    STUDIO,
    LIBRARY,
    SETTINGS
}

class RecorderViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val storageRepository = RecordingStorageRepository(appContext)

    val settings: StateFlow<RecordingSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecordingSettings()
    )

    val runtimeState: StateFlow<RecordingRuntimeState> = RecordingStateHolder.state

    private val _videos = MutableStateFlow<List<RecordedVideo>>(emptyList())
    val videos: StateFlow<List<RecordedVideo>> = _videos.asStateFlow()

    private val _isLoadingVideos = MutableStateFlow(false)
    val isLoadingVideos: StateFlow<Boolean> = _isLoadingVideos.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingDeleteVideo = MutableStateFlow<RecordedVideo?>(null)
    val pendingDeleteVideo: StateFlow<RecordedVideo?> = _pendingDeleteVideo.asStateFlow()

    private val _playingVideo = MutableStateFlow<RecordedVideo?>(null)
    val playingVideo: StateFlow<RecordedVideo?> = _playingVideo.asStateFlow()

    private val _minimizeAppEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val minimizeAppEvents: SharedFlow<Unit> = _minimizeAppEvents.asSharedFlow()

    private var countdownJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collectLatest { currentSettings ->
                refreshVideos(currentSettings.customTreeUri)
            }
        }
        viewModelScope.launch {
            RecordingStateHolder.state.collectLatest { state ->
                val savedName = state.lastSavedFileName
                val errorMsg = state.lastErrorMessage
                if (savedName != null) {
                    _snackbarMessage.value = localizedContext().getString(R.string.msg_saved_success, savedName)
                    RecordingStateHolder.clearNotices()
                    refreshVideos(settings.value.customTreeUri)
                } else if (errorMsg != null) {
                    _snackbarMessage.value = errorMsg
                    RecordingStateHolder.clearNotices()
                }
            }
        }
    }

    private fun localizedContext() = appContext.withAppLanguage(settings.value.language)

    fun refreshVideos(customTreeUri: String? = settings.value.customTreeUri) {
        viewModelScope.launch {
            _isLoadingVideos.value = true
            try {
                _videos.value = storageRepository.loadRecordings(customTreeUri)
            } finally {
                _isLoadingVideos.value = false
            }
        }
    }

    suspend fun loadThumbnail(uri: Uri): Bitmap? = storageRepository.loadThumbnail(uri)

    fun onMediaProjectionGranted(resultCode: Int, data: Intent) {
        val currentSettings = settings.value
        val countdownSec = currentSettings.countdown.seconds
        countdownJob?.cancel()

        if (countdownSec <= 0) {
            startRecordingService(resultCode, data, currentSettings)
            return
        }

        countdownJob = viewModelScope.launch {
            for (remaining in countdownSec downTo 1) {
                RecordingStateHolder.setCountdown(remaining)
                delay(1000L)
            }
            startRecordingService(resultCode, data, settings.value)
        }
    }

    fun onMediaProjectionDenied() {
        _snackbarMessage.value = localizedContext().getString(R.string.msg_permission_denied)
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        if (runtimeState.value.status == RecorderStatus.COUNTDOWN) {
            RecordingStateHolder.setIdleWithError(null)
        }
    }

    private fun startRecordingService(
        resultCode: Int,
        data: Intent,
        config: RecordingSettings
    ) {
        val serviceIntent = Intent(appContext, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_START
            putExtra(ScreenRecordService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenRecordService.EXTRA_DATA_INTENT, data)
            putExtra(ScreenRecordService.EXTRA_RESOLUTION, config.resolution.name)
            putExtra(ScreenRecordService.EXTRA_FPS, config.frameRate.fps)
            putExtra(ScreenRecordService.EXTRA_BITRATE, config.bitrate.bps)
            putExtra(ScreenRecordService.EXTRA_AUDIO_MODE, config.audioMode.name)
            putExtra(ScreenRecordService.EXTRA_LANGUAGE, config.language.name)
            if (!config.customTreeUri.isNullOrBlank()) {
                putExtra(ScreenRecordService.EXTRA_TREE_URI, config.customTreeUri)
            }
        }
        ContextCompat.startForegroundService(appContext, serviceIntent)
        _minimizeAppEvents.tryEmit(Unit)
    }

    fun pauseOrResumeRecording() {
        val currentStatus = runtimeState.value.status
        val action = when (currentStatus) {
            RecorderStatus.RECORDING -> ScreenRecordService.ACTION_PAUSE
            RecorderStatus.PAUSED -> ScreenRecordService.ACTION_RESUME
            else -> return
        }
        val intent = Intent(appContext, ScreenRecordService::class.java).apply {
            this.action = action
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startService(intent)
        } else {
            appContext.startService(intent)
        }
    }

    fun stopRecording() {
        val intent = Intent(appContext, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_STOP
        }
        appContext.startService(intent)
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setResolution(resolution: VideoResolution) {
        viewModelScope.launch { settingsRepository.setResolution(resolution) }
    }

    fun setFrameRate(frameRate: FrameRate) {
        viewModelScope.launch { settingsRepository.setFrameRate(frameRate) }
    }

    fun setBitrate(bitrate: VideoBitrate) {
        viewModelScope.launch { settingsRepository.setBitrate(bitrate) }
    }

    fun setAudioMode(audioMode: AudioSourceMode) {
        viewModelScope.launch { settingsRepository.setAudioMode(audioMode) }
    }

    fun setCountdown(countdown: CountdownOption) {
        viewModelScope.launch { settingsRepository.setCountdown(countdown) }
    }

    fun onCustomFolderPicked(uri: Uri?) {
        if (uri == null) return
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
        }
        val folderName = storageRepository.resolveFolderDisplayName(uri)
        viewModelScope.launch {
            settingsRepository.setCustomFolder(uri.toString(), folderName)
            _snackbarMessage.value = localizedContext().getString(R.string.msg_folder_selected, folderName)
        }
    }

    fun resetToDefaultFolder() {
        viewModelScope.launch {
            settingsRepository.setCustomFolder(null, null)
            _snackbarMessage.value = localizedContext().getString(R.string.save_location_default)
        }
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun requestDelete(video: RecordedVideo) {
        _pendingDeleteVideo.value = video
    }

    fun cancelDelete() {
        _pendingDeleteVideo.value = null
    }

    fun confirmDelete() {
        val target = _pendingDeleteVideo.value ?: return
        _pendingDeleteVideo.value = null
        viewModelScope.launch {
            val deleted = storageRepository.deleteRecording(target)
            if (deleted) {
                _snackbarMessage.value = localizedContext().getString(R.string.msg_delete_success)
                refreshVideos()
            } else {
                _snackbarMessage.value = localizedContext().getString(R.string.msg_delete_failed)
            }
        }
    }

    fun openPlayer(video: RecordedVideo) {
        _playingVideo.value = video
    }

    fun closePlayer() {
        _playingVideo.value = null
    }
}
