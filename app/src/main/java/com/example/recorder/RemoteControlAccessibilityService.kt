package com.example.recorder

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.example.R

class RemoteControlAccessibilityService : AccessibilityService() {

    companion object {
        private const val LONG_PRESS_OK_MS = 450L
        private const val VOLUME_COMBO_WINDOW_MS = 1200L

        fun isEnabled(context: Context): Boolean {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val component = ComponentName(context, RemoteControlAccessibilityService::class.java)
            val full = component.flattenToString()
            val short = component.flattenToShortString()
            return enabledServices.split(':').any { entry ->
                entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var okDownActive = false
    private var okLongPressTriggered = false
    private var okDownKeyCode = KeyEvent.KEYCODE_UNKNOWN
    private var okDownTimestamp = 0L

    private var lastVolumeKeyCode = KeyEvent.KEYCODE_UNKNOWN
    private var lastVolumeKeyTimestamp = 0L

    private val longPressOkRunnable = Runnable {
        if (okDownActive && !okLongPressTriggered) {
            triggerStopRecording()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            flags = flags or
                AccessibilityServiceInfo.DEFAULT or
                AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        resetState()
    }

    override fun onDestroy() {
        super.onDestroy()
        resetState()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val status = RecordingStateHolder.state.value.status
        val isRecording = status == RecorderStatus.RECORDING || status == RecorderStatus.PAUSED
        if (!isRecording) {
            resetState()
            return false
        }

        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_RECORD,
            KeyEvent.KEYCODE_PROG_RED -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    stopRecordingService()
                }
                return true
            }

            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                handleVolumeComboKey(event)
                // Always return false so TV volume keys continue working normally
                return false
            }

            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                return handleOkKey(event)
            }
        }

        return false
    }

    private fun handleVolumeComboKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return
        val now = SystemClock.uptimeMillis()
        val oppositeKey = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            KeyEvent.KEYCODE_VOLUME_DOWN
        } else {
            KeyEvent.KEYCODE_VOLUME_UP
        }
        if (lastVolumeKeyCode == oppositeKey && now - lastVolumeKeyTimestamp <= VOLUME_COMBO_WINDOW_MS) {
            lastVolumeKeyCode = KeyEvent.KEYCODE_UNKNOWN
            lastVolumeKeyTimestamp = 0L
            stopRecordingService()
        } else {
            lastVolumeKeyCode = event.keyCode
            lastVolumeKeyTimestamp = now
        }
    }

    private fun handleOkKey(event: KeyEvent): Boolean {
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    okDownActive = true
                    okLongPressTriggered = false
                    okDownKeyCode = event.keyCode
                    okDownTimestamp = SystemClock.uptimeMillis()
                    handler.removeCallbacks(longPressOkRunnable)
                    if ((event.flags and KeyEvent.FLAG_LONG_PRESS) != 0) {
                        triggerStopRecording()
                        true
                    } else {
                        handler.postDelayed(longPressOkRunnable, LONG_PRESS_OK_MS)
                        // Return false so short OK taps still reach the TV app normally
                        false
                    }
                } else {
                    if (okLongPressTriggered && event.keyCode == okDownKeyCode) {
                        true
                    } else if (
                        (event.flags and KeyEvent.FLAG_LONG_PRESS) != 0 ||
                        (okDownActive &&
                            event.keyCode == okDownKeyCode &&
                            SystemClock.uptimeMillis() - okDownTimestamp >= LONG_PRESS_OK_MS)
                    ) {
                        triggerStopRecording()
                        true
                    } else {
                        false
                    }
                }
            }

            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressOkRunnable)
                val wasTriggered = okLongPressTriggered && event.keyCode == okDownKeyCode
                okDownActive = false
                okLongPressTriggered = false
                okDownKeyCode = KeyEvent.KEYCODE_UNKNOWN
                // Consume ACTION_UP only when long-press stop was triggered
                wasTriggered
            }

            else -> false
        }
    }

    private fun triggerStopRecording() {
        okDownActive = false
        okLongPressTriggered = true
        handler.removeCallbacks(longPressOkRunnable)
        stopRecordingService()
    }

    private fun stopRecordingService() {
        handler.post {
            val directStop = RecordingStateHolder.onRemoteStopRequested
            if (directStop != null) {
                try {
                    directStop.invoke()
                } catch (_: Exception) {
                    sendStopIntentFallback()
                }
            } else {
                sendStopIntentFallback()
            }
            try {
                Toast.makeText(
                    applicationContext,
                    getString(R.string.msg_stopping_recording),
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Exception) {
            }
        }
    }

    private fun sendStopIntentFallback() {
        try {
            val stopIntent = Intent(this, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_STOP
            }
            startService(stopIntent)
        } catch (_: Exception) {
        }
    }

    private fun resetState() {
        handler.removeCallbacks(longPressOkRunnable)
        okDownActive = false
        okLongPressTriggered = false
        okDownKeyCode = KeyEvent.KEYCODE_UNKNOWN
        lastVolumeKeyCode = KeyEvent.KEYCODE_UNKNOWN
        lastVolumeKeyTimestamp = 0L
    }
}
