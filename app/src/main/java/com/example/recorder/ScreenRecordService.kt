package com.example.recorder

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.OutputRecordingTarget
import com.example.data.RecordingStorageRepository
import com.example.model.AppLanguage
import com.example.model.AudioSourceMode
import com.example.model.FrameRate
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import com.example.util.withAppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ScreenRecordService : Service() {

    companion object {
        const val ACTION_START = "com.example.recorder.ACTION_START"
        const val ACTION_PAUSE = "com.example.recorder.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.recorder.ACTION_RESUME"
        const val ACTION_STOP = "com.example.recorder.ACTION_STOP"
        const val ACTION_CANCEL_COUNTDOWN = "com.example.recorder.ACTION_CANCEL_COUNTDOWN"
        const val ACTION_FOCUS_OVERLAY = "com.example.recorder.ACTION_FOCUS_OVERLAY"
        const val ACTION_APP_FOREGROUND = "com.example.recorder.ACTION_APP_FOREGROUND"
        const val ACTION_APP_BACKGROUND = "com.example.recorder.ACTION_APP_BACKGROUND"

        fun requestFocusOverlay(context: Context) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                action = ACTION_FOCUS_OVERLAY
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA_INTENT = "extra_data_intent"
        const val EXTRA_RESOLUTION = "extra_resolution"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_BITRATE = "extra_bitrate"
        const val EXTRA_AUDIO_MODE = "extra_audio_mode"
        const val EXTRA_TREE_URI = "extra_tree_uri"
        const val EXTRA_LANGUAGE = "extra_language"
        const val EXTRA_COUNTDOWN_SECONDS = "extra_countdown_seconds"

        private const val CHANNEL_ID = "tv_screen_record_channel"
        private const val SAVED_CHANNEL_ID = "tv_screen_saved_channel"
        private const val NOTIFICATION_ID = 4101
        private const val SAVED_NOTIFICATION_ID = 4102
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        private const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
        private const val VOLUME_COMBO_WINDOW_MS = 1200L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var storageRepository: RecordingStorageRepository
    private lateinit var notificationManager: NotificationManager
    private var localizedContext: Context = this

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var currentTarget: OutputRecordingTarget? = null
    private var timerJob: Job? = null
    private var countdownJob: Job? = null
    private var elapsedSeconds: Long = 0L
    private var isPaused: Boolean = false

    private var windowManager: WindowManager? = null
    private var overlayRootView: LinearLayout? = null
    private var overlayDotView: View? = null
    private var overlayLabelView: TextView? = null
    private var overlayTimerView: TextView? = null
    private var overlayStopButton: TextView? = null
    private var overlayLayoutParams: WindowManager.LayoutParams? = null
    private var overlayDotBright: Boolean = true
    private var mediaSession: MediaSession? = null
    private var isStopping: Boolean = false
    private var isReceiverRegistered: Boolean = false
    private var lastVolumeDirection: Int = 0
    private var lastVolumeStreamType: Int = -1
    private var lastVolumeChangeTimeMs: Long = 0L

    private val remoteStopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (mediaRecorder != null && !isStopping) {
                        stopRecordingInternal(fromSystemStop = false)
                    }
                }

                ACTION_VOLUME_CHANGED -> {
                    if (mediaRecorder == null || isStopping) return
                    val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    if (streamType != AudioManager.STREAM_MUSIC &&
                        streamType != AudioManager.STREAM_RING &&
                        streamType != AudioManager.STREAM_SYSTEM
                    ) {
                        return
                    }
                    val newVol = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                    val prevVol = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, -1)
                    if (newVol < 0 || prevVol < 0 || newVol == prevVol) return

                    val direction = if (newVol > prevVol) 1 else -1
                    val now = SystemClock.uptimeMillis()
                    if (lastVolumeDirection != 0 &&
                        lastVolumeStreamType == streamType &&
                        direction != lastVolumeDirection &&
                        now - lastVolumeChangeTimeMs <= VOLUME_COMBO_WINDOW_MS
                    ) {
                        lastVolumeDirection = 0
                        lastVolumeStreamType = -1
                        lastVolumeChangeTimeMs = 0L
                        Toast.makeText(
                            localizedContext,
                            localizedContext.getString(R.string.msg_stopping_recording),
                            Toast.LENGTH_SHORT
                        ).show()
                        stopRecordingInternal(fromSystemStop = false)
                    } else {
                        lastVolumeDirection = direction
                        lastVolumeStreamType = streamType
                        lastVolumeChangeTimeMs = now
                    }
                }
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Handler(Looper.getMainLooper()).post {
                if (mediaRecorder != null || mediaProjection != null) {
                    stopRecordingInternal(fromSystemStop = true)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        localizedContext = this
        storageRepository = RecordingStorageRepository(localizedContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> stopRecordingInternal(fromSystemStop = false)
            ACTION_CANCEL_COUNTDOWN -> cancelCountdownInternal()
            ACTION_FOCUS_OVERLAY -> {
                if (mediaRecorder != null && !RecordingStateHolder.isAppForeground) {
                    if (overlayRootView == null) {
                        showFloatingOverlay()
                    } else {
                        overlayRootView?.visibility = View.VISIBLE
                    }
                }
            }
            ACTION_APP_FOREGROUND -> {
                RecordingStateHolder.isAppForeground = true
                if (mediaRecorder != null && overlayRootView != null) {
                    overlayRootView?.visibility = View.GONE
                }
            }
            ACTION_APP_BACKGROUND -> {
                RecordingStateHolder.isAppForeground = false
                if (mediaRecorder != null) {
                    if (overlayRootView == null) {
                        showFloatingOverlay()
                    } else {
                        overlayRootView?.visibility = View.VISIBLE
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun cancelCountdownInternal() {
        countdownJob?.cancel()
        countdownJob = null
        removeFloatingOverlay()
        RecordingStateHolder.setIdleWithError(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleStart(intent: Intent) {
        if (mediaRecorder != null || countdownJob != null) return

        val langName = intent.getStringExtra(EXTRA_LANGUAGE) ?: AppLanguage.SYSTEM.name
        val appLanguage = AppLanguage.entries.find { it.name == langName } ?: AppLanguage.SYSTEM
        localizedContext = this.withAppLanguage(appLanguage)
        storageRepository = RecordingStorageRepository(localizedContext)
        createNotificationChannels()

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_DATA_INTENT)
        }

        if (resultCode != Activity.RESULT_OK || dataIntent == null) {
            RecordingStateHolder.setIdleWithError(localizedContext.getString(R.string.msg_permission_denied))
            stopSelf()
            return
        }

        // Start foreground immediately BEFORE countdown or getMediaProjection (required on Android 14+)
        val initialNotification = buildRecordingNotification(paused = false, elapsedSec = 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        val resolutionName = intent.getStringExtra(EXTRA_RESOLUTION) ?: VideoResolution.FHD_1080P.name
        val resolution = VideoResolution.entries.find { it.name == resolutionName } ?: VideoResolution.FHD_1080P
        val fps = intent.getIntExtra(EXTRA_FPS, FrameRate.FPS_30.fps)
        val bitrate = intent.getIntExtra(EXTRA_BITRATE, VideoBitrate.MEDIUM_8M.bps)
        val audioModeName = intent.getStringExtra(EXTRA_AUDIO_MODE) ?: AudioSourceMode.NONE.name
        val audioMode = AudioSourceMode.entries.find { it.name == audioModeName } ?: AudioSourceMode.NONE
        val treeUri = intent.getStringExtra(EXTRA_TREE_URI)
        val countdownSeconds = intent.getIntExtra(EXTRA_COUNTDOWN_SECONDS, 0).coerceAtLeast(0)

        if (countdownSeconds > 0) {
            countdownJob = serviceScope.launch {
                showCountdownOverlay(countdownSeconds)
                for (remaining in countdownSeconds downTo 1) {
                    RecordingStateHolder.setCountdown(remaining)
                    updateCountdownOverlay(remaining)
                    delay(1000L)
                }
                countdownJob = null
                beginCapture(
                    resultCode = resultCode,
                    dataIntent = dataIntent,
                    resolution = resolution,
                    fps = fps,
                    bitrate = bitrate,
                    audioMode = audioMode,
                    treeUri = treeUri
                )
            }
        } else {
            beginCapture(
                resultCode = resultCode,
                dataIntent = dataIntent,
                resolution = resolution,
                fps = fps,
                bitrate = bitrate,
                audioMode = audioMode,
                treeUri = treeUri
            )
        }
    }

    private fun beginCapture(
        resultCode: Int,
        dataIntent: Intent,
        resolution: VideoResolution,
        fps: Int,
        bitrate: Int,
        audioMode: AudioSourceMode,
        treeUri: String?
    ) {
        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, dataIntent)
                ?: throw IllegalStateException("MediaProjection unavailable")
            mediaProjection = projection
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

            val (displayWidth, displayHeight, densityDpi) = resolveDisplayDimensions()
            val (videoWidth, videoHeight) = computeTargetSize(displayWidth, displayHeight, resolution)

            val target = storageRepository.createOutputTarget(treeUri)
            currentTarget = target

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            if (audioMode == AudioSourceMode.MICROPHONE) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(target.pfd.fileDescriptor)
            recorder.setVideoSize(videoWidth, videoHeight)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (audioMode == AudioSourceMode.MICROPHONE) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(128_000)
                recorder.setAudioSamplingRate(44_100)
            }
            recorder.setVideoEncodingBitRate(bitrate)
            recorder.setVideoFrameRate(fps)
            recorder.prepare()

            mediaRecorder = recorder

            virtualDisplay = projection.createVirtualDisplay(
                "TVScreenRecorderDisplay",
                videoWidth,
                videoHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )

            recorder.start()
            elapsedSeconds = 0L
            isPaused = false
            isStopping = false
            RecordingStateHolder.onRemoteStopRequested = {
                stopRecordingInternal(fromSystemStop = false)
            }
            RecordingStateHolder.setRecordingStarted(target.displayName)
            registerRemoteStopReceiver()
            setupMediaSession()
            showFloatingOverlay()
            startTimerLoop()
        } catch (e: Exception) {
            cleanupOnFailure()
            RecordingStateHolder.setIdleWithError(
                localizedContext.getString(R.string.msg_recording_error, e.localizedMessage ?: "Unknown")
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun handlePause() {
        val recorder = mediaRecorder ?: return
        if (isPaused) return
        try {
            recorder.pause()
            isPaused = true
            RecordingStateHolder.setPaused(true)
            updateFloatingOverlay(paused = true)
            notificationManager.notify(
                NOTIFICATION_ID,
                buildRecordingNotification(paused = true, elapsedSec = elapsedSeconds)
            )
        } catch (_: Exception) {
        }
    }

    private fun handleResume() {
        val recorder = mediaRecorder ?: return
        if (!isPaused) return
        try {
            recorder.resume()
            isPaused = false
            RecordingStateHolder.setPaused(false)
            updateFloatingOverlay(paused = false)
            notificationManager.notify(
                NOTIFICATION_ID,
                buildRecordingNotification(paused = false, elapsedSec = elapsedSeconds)
            )
        } catch (_: Exception) {
        }
    }

    private fun stopRecordingInternal(fromSystemStop: Boolean) {
        if (isStopping) return
        isStopping = true
        RecordingStateHolder.onRemoteStopRequested = null
        unregisterRemoteStopReceiver()
        countdownJob?.cancel()
        countdownJob = null
        timerJob?.cancel()
        timerJob = null

        val savedTarget = currentTarget
        var recordSucceeded = false

        try {
            mediaRecorder?.apply {
                try {
                    stop()
                    recordSucceeded = true
                } catch (_: Exception) {
                    recordSucceeded = false
                }
                reset()
                release()
            }
        } catch (_: Exception) {
        }
        mediaRecorder = null

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            if (!fromSystemStop) {
                mediaProjection?.stop()
            }
        } catch (_: Exception) {
        }
        mediaProjection = null

        if (savedTarget != null) {
            storageRepository.finalizeOutputTarget(savedTarget, deleteIfFailed = !recordSucceeded)
            if (recordSucceeded) {
                RecordingStateHolder.setStoppedSuccess(savedTarget.displayName)
                showSavedNotification(savedTarget.displayName)
            } else {
                RecordingStateHolder.setIdleWithError(
                    localizedContext.getString(
                        R.string.msg_recording_error,
                        localizedContext.getString(R.string.err_finalize_video)
                    )
                )
            }
        } else {
            RecordingStateHolder.setIdleWithError(null)
        }

        currentTarget = null
        isPaused = false
        releaseMediaSession()
        removeFloatingOverlay()
        isStopping = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupOnFailure() {
        RecordingStateHolder.onRemoteStopRequested = null
        unregisterRemoteStopReceiver()
        countdownJob?.cancel()
        countdownJob = null
        timerJob?.cancel()
        timerJob = null
        releaseMediaSession()
        removeFloatingOverlay()
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
        currentTarget?.let {
            storageRepository.finalizeOutputTarget(it, deleteIfFailed = true)
        }
        currentTarget = null
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                if (!isPaused) {
                    elapsedSeconds += 1L
                    RecordingStateHolder.updateElapsed(elapsedSeconds)
                    updateFloatingOverlay(paused = false)
                    notificationManager.notify(
                        NOTIFICATION_ID,
                        buildRecordingNotification(paused = false, elapsedSec = elapsedSeconds)
                    )
                }
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun buildOverlayContainer(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            isFocusable = false
            setPadding(dp(10), dp(5), dp(8), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                // Ultra-transparent background so underlying TV content remains clearly visible
                setColor(Color.parseColor("#12000000"))
                setStroke(dp(1), Color.parseColor("#26FFFFFF"))
            }
        }
    }

    private fun showCountdownOverlay(seconds: Int) {
        if (!Settings.canDrawOverlays(this)) return
        removeFloatingOverlay()
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager = wm

            val container = buildOverlayContainer()
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CCF2B938"))
                }
            }
            container.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
            overlayDotView = dot

            val timerView = TextView(this).apply {
                text = localizedContext.getString(R.string.status_countdown, seconds)
                setTextColor(Color.parseColor("#D9FFFBF0"))
                textSize = 12f
                setTypeface(Typeface.DEFAULT_BOLD)
            }
            container.addView(timerView)
            overlayTimerView = timerView

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                // Non-focusable during 5s countdown so user can navigate TV content first
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                x = dp(18)
                y = dp(18)
            }

            wm.addView(container, params)
            overlayRootView = container
            overlayLayoutParams = params
        } catch (_: Exception) {
            overlayRootView = null
        }
    }

    private fun updateCountdownOverlay(seconds: Int) {
        overlayTimerView?.text = localizedContext.getString(R.string.status_countdown, seconds)
    }

    private fun showFloatingOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        removeFloatingOverlay()
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager = wm

            val container = buildOverlayContainer()

            val redCircle = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#E6FF3B4E"))
                }
            }
            val dotParams = LinearLayout.LayoutParams(dp(11), dp(11)).apply {
                marginEnd = dp(7)
            }
            container.addView(redCircle, dotParams)
            overlayDotView = redCircle

            val recLabel = TextView(this).apply {
                text = localizedContext.getString(R.string.hud_recording_label)
                setTextColor(Color.parseColor("#BFFFFFFF"))
                textSize = 12f
                setTypeface(Typeface.DEFAULT_BOLD)
            }
            val recParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            container.addView(recLabel, recParams)
            overlayLabelView = recLabel

            val timerView = TextView(this).apply {
                text = formatElapsed(elapsedSeconds)
                setTextColor(Color.parseColor("#BFFFE17D"))
                textSize = 11f
                setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val timerParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(10)
            }
            container.addView(timerView, timerParams)
            overlayTimerView = timerView

            fun stopBtnBackground(focused: Boolean): GradientDrawable {
                return GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(
                        if (focused) Color.parseColor("#99E5394D")
                        else Color.parseColor("#26E5394D")
                    )
                    setStroke(
                        dp(if (focused) 2 else 1),
                        if (focused) Color.parseColor("#FFFFE17D")
                        else Color.parseColor("#33FFFFFF")
                    )
                }
            }

            val stopButton = TextView(this).apply {
                text = "■ ${localizedContext.getString(R.string.hud_stop_label)}"
                setTextColor(Color.parseColor("#D9FFFFFF"))
                textSize = 12f
                setTypeface(Typeface.DEFAULT_BOLD)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                isClickable = true
                background = stopBtnBackground(focused = false)
                setOnClickListener {
                    stopRecordingInternal(fromSystemStop = false)
                }
            }
            container.addView(stopButton)
            overlayStopButton = stopButton

            // Always non-focusable so TV D-pad controls underlying apps freely;
            // long-press OK (via AccessibilityService) or mouse/touch stops recording.
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                x = dp(18)
                y = dp(18)
            }

            if (RecordingStateHolder.isAppForeground) {
                container.visibility = View.GONE
            }

            wm.addView(container, params)
            overlayRootView = container
            overlayLayoutParams = params
            RecordingStateHolder.isOverlayFocusable = false
        } catch (_: Exception) {
            overlayRootView = null
            RecordingStateHolder.isOverlayFocusable = false
        }
    }

    private fun updateFloatingOverlay(paused: Boolean) {
        overlayTimerView?.text = formatElapsed(elapsedSeconds)
        overlayDotBright = if (paused) true else !overlayDotBright
        overlayDotView?.alpha = if (paused) 0.4f else if (overlayDotBright) 0.95f else 0.3f
    }

    private fun removeFloatingOverlay() {
        RecordingStateHolder.isOverlayFocusable = false
        val view = overlayRootView ?: return
        try {
            windowManager?.removeView(view)
        } catch (_: Exception) {
        }
        overlayRootView = null
        overlayDotView = null
        overlayLabelView = null
        overlayTimerView = null
        overlayStopButton = null
        overlayLayoutParams = null
    }

    private fun setupMediaSession() {
        releaseMediaSession()
        try {
            val session = MediaSession(this, "TataiRecorderSession").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onStop() {
                        stopRecordingInternal(fromSystemStop = false)
                    }

                    override fun onPause() {
                        handlePause()
                    }

                    override fun onPlay() {
                        handleResume()
                    }

                    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                        val event = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                        }
                        if (event?.action == KeyEvent.ACTION_DOWN) {
                            when (event.keyCode) {
                                KeyEvent.KEYCODE_MEDIA_STOP,
                                KeyEvent.KEYCODE_MEDIA_RECORD -> {
                                    stopRecordingInternal(fromSystemStop = false)
                                    return true
                                }
                            }
                        }
                        return super.onMediaButtonEvent(mediaButtonIntent)
                    }
                })
                setPlaybackState(
                    PlaybackState.Builder()
                        .setActions(
                            PlaybackState.ACTION_STOP or
                                PlaybackState.ACTION_PAUSE or
                                PlaybackState.ACTION_PLAY
                        )
                        .setState(PlaybackState.STATE_PLAYING, 0L, 1f)
                        .build()
                )
                isActive = true
            }
            mediaSession = session
        } catch (_: Exception) {
        }
    }

    private fun releaseMediaSession() {
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Exception) {
        }
        mediaSession = null
    }

    private fun registerRemoteStopReceiver() {
        if (isReceiverRegistered) return
        lastVolumeDirection = 0
        lastVolumeStreamType = -1
        lastVolumeChangeTimeMs = 0L
        val filter = IntentFilter().apply {
            addAction(ACTION_VOLUME_CHANGED)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        try {
            ContextCompat.registerReceiver(
                this,
                remoteStopReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
        } catch (_: Exception) {
            isReceiverRegistered = false
        }
    }

    private fun unregisterRemoteStopReceiver() {
        if (!isReceiverRegistered) return
        try {
            unregisterReceiver(remoteStopReceiver)
        } catch (_: Exception) {
        }
        isReceiverRegistered = false
        lastVolumeDirection = 0
        lastVolumeStreamType = -1
        lastVolumeChangeTimeMs = 0L
    }

    private fun resolveDisplayDimensions(): Triple<Int, Int, Int> {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val densityDpi = resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            Triple(bounds.width(), bounds.height(), densityDpi)
        } else {
            val metrics = resources.displayMetrics
            Triple(metrics.widthPixels, metrics.heightPixels, densityDpi)
        }
    }

    private fun computeTargetSize(
        displayW: Int,
        displayH: Int,
        resolution: VideoResolution
    ): Pair<Int, Int> {
        val isLandscape = displayW >= displayH
        val rawW = if (isLandscape) resolution.longSide else resolution.shortSide
        val rawH = if (isLandscape) resolution.shortSide else resolution.longSide
        // Ensure dimensions are even (required by H.264 MediaCodec encoders)
        val evenW = (rawW / 2) * 2
        val evenH = (rawH / 2) * 2
        return evenW to evenH
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val recordChannel = NotificationChannel(
                CHANNEL_ID,
                localizedContext.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = localizedContext.getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val savedChannel = NotificationChannel(
                SAVED_CHANNEL_ID,
                localizedContext.getString(R.string.notif_saved_title),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(recordChannel)
            notificationManager.createNotificationChannel(savedChannel)
        }
    }

    private fun buildRecordingNotification(paused: Boolean, elapsedSec: Long): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenRecordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ScreenRecordService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (paused) {
            localizedContext.getString(R.string.notif_paused_title)
        } else {
            localizedContext.getString(R.string.notif_recording_title)
        }

        val toggleLabel = if (paused) {
            localizedContext.getString(R.string.action_resume_recording)
        } else {
            localizedContext.getString(R.string.action_pause_recording)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle(title)
            .setContentText(
                localizedContext.getString(R.string.notif_recording_text, formatElapsed(elapsedSec))
            )
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, localizedContext.getString(R.string.action_stop_recording), stopIntent)
            .build()
    }

    private fun showSavedNotification(fileName: String) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, SAVED_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(localizedContext.getString(R.string.notif_saved_title))
            .setContentText(localizedContext.getString(R.string.notif_saved_text, fileName))
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        notificationManager.notify(SAVED_NOTIFICATION_ID, notification)
    }

    private fun formatElapsed(totalSeconds: Long): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) {
            String.format("%02d:%02d:%02d", h, m, s)
        } else {
            String.format("%02d:%02d", m, s)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        RecordingStateHolder.onRemoteStopRequested = null
        unregisterRemoteStopReceiver()
        releaseMediaSession()
        removeFloatingOverlay()
        serviceScope.cancel()
    }
}
