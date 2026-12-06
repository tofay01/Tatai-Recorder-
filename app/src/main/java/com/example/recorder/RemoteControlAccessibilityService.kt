package com.example.recorder

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class RemoteControlAccessibilityService : AccessibilityService() {

    companion object {
        private const val LONG_PRESS_BACK_MS = 550L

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
    private var backPressedPending = false
    private var backLongPressTriggered = false

    private val longPressBackRunnable = Runnable {
        if (backPressedPending) {
            backPressedPending = false
            backLongPressTriggered = true
            ScreenRecordService.requestFocusOverlay(this)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo?.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        resetBackState()
    }

    override fun onDestroy() {
        super.onDestroy()
        resetBackState()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val status = RecordingStateHolder.state.value.status
        val isRecording = status == RecorderStatus.RECORDING || status == RecorderStatus.PAUSED
        if (!isRecording || RecordingStateHolder.isAppForeground || RecordingStateHolder.isOverlayFocusable) {
            resetBackState()
            return false
        }

        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_RECORD -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    val stopIntent = Intent(this, ScreenRecordService::class.java).apply {
                        action = ScreenRecordService.ACTION_STOP
                    }
                    try {
                        startService(stopIntent)
                    } catch (_: Exception) {
                    }
                }
                return true
            }

            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_PROG_RED,
            KeyEvent.KEYCODE_F1 -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    ScreenRecordService.requestFocusOverlay(this)
                }
                return true
            }

            KeyEvent.KEYCODE_BACK -> {
                return when (event.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (event.repeatCount == 0) {
                            backPressedPending = true
                            backLongPressTriggered = false
                            handler.removeCallbacks(longPressBackRunnable)
                            handler.postDelayed(longPressBackRunnable, LONG_PRESS_BACK_MS)
                        }
                        backPressedPending || backLongPressTriggered
                    }

                    KeyEvent.ACTION_UP -> {
                        handler.removeCallbacks(longPressBackRunnable)
                        when {
                            backLongPressTriggered -> {
                                backLongPressTriggered = false
                                backPressedPending = false
                                true
                            }
                            backPressedPending -> {
                                backPressedPending = false
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                true
                            }
                            else -> false
                        }
                    }

                    else -> false
                }
            }
        }

        return false
    }

    private fun resetBackState() {
        handler.removeCallbacks(longPressBackRunnable)
        backPressedPending = false
        backLongPressTriggered = false
    }
}
