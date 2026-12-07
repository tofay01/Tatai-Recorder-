package com.example.recorder

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RecorderStatus {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED
}

data class RecordingRuntimeState(
    val status: RecorderStatus = RecorderStatus.IDLE,
    val elapsedSeconds: Long = 0L,
    val countdownRemaining: Int = 0,
    val activeFileName: String? = null,
    val lastSavedFileName: String? = null,
    val lastErrorMessage: String? = null
)

object RecordingStateHolder {
    private val _state = MutableStateFlow(RecordingRuntimeState())
    val state: StateFlow<RecordingRuntimeState> = _state.asStateFlow()

    @Volatile
    var isOverlayFocusable: Boolean = false

    @Volatile
    var isAppForeground: Boolean = true

    @Volatile
    var onRemoteStopRequested: (() -> Unit)? = null

    fun setCountdown(seconds: Int) {
        _state.update {
            it.copy(
                status = RecorderStatus.COUNTDOWN,
                countdownRemaining = seconds,
                lastErrorMessage = null
            )
        }
    }

    fun setRecordingStarted(fileName: String) {
        _state.update {
            it.copy(
                status = RecorderStatus.RECORDING,
                elapsedSeconds = 0L,
                countdownRemaining = 0,
                activeFileName = fileName,
                lastErrorMessage = null
            )
        }
    }

    fun updateElapsed(seconds: Long) {
        _state.update { it.copy(elapsedSeconds = seconds) }
    }

    fun setPaused(paused: Boolean) {
        _state.update {
            it.copy(status = if (paused) RecorderStatus.PAUSED else RecorderStatus.RECORDING)
        }
    }

    fun setStoppedSuccess(savedFileName: String) {
        _state.update {
            it.copy(
                status = RecorderStatus.IDLE,
                elapsedSeconds = 0L,
                countdownRemaining = 0,
                activeFileName = null,
                lastSavedFileName = savedFileName,
                lastErrorMessage = null
            )
        }
    }

    fun setIdleWithError(errorMessage: String?) {
        _state.update {
            it.copy(
                status = RecorderStatus.IDLE,
                elapsedSeconds = 0L,
                countdownRemaining = 0,
                activeFileName = null,
                lastErrorMessage = errorMessage
            )
        }
    }

    fun clearNotices() {
        _state.update {
            it.copy(lastSavedFileName = null, lastErrorMessage = null)
        }
    }
}
