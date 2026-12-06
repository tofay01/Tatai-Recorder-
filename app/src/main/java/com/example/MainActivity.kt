package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.recorder.RecorderStatus
import com.example.recorder.RecordingStateHolder
import com.example.recorder.ScreenRecordService
import com.example.ui.TvRecorderApp
import com.example.ui.theme.TvScreenRecorderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TvScreenRecorderTheme {
                TvRecorderApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RecordingStateHolder.isAppForeground = true
        notifyServiceVisibility(ScreenRecordService.ACTION_APP_FOREGROUND)
    }

    override fun onPause() {
        super.onPause()
        RecordingStateHolder.isAppForeground = false
        notifyServiceVisibility(ScreenRecordService.ACTION_APP_BACKGROUND)
    }

    private fun notifyServiceVisibility(action: String) {
        val status = RecordingStateHolder.state.value.status
        if (status == RecorderStatus.RECORDING || status == RecorderStatus.PAUSED) {
            try {
                startService(Intent(this, ScreenRecordService::class.java).apply {
                    this.action = action
                })
            } catch (_: Exception) {
            }
        }
    }
}
