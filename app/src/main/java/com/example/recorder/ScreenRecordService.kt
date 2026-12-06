package com.example.recorder

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import androidx.core.app.NotificationCompat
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

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA_INTENT = "extra_data_intent"
        const val EXTRA_RESOLUTION = "extra_resolution"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_BITRATE = "extra_bitrate"
        const val EXTRA_AUDIO_MODE = "extra_audio_mode"
        const val EXTRA_TREE_URI = "extra_tree_uri"
        const val EXTRA_LANGUAGE = "extra_language"

        private const val CHANNEL_ID = "tv_screen_record_channel"
        private const val SAVED_CHANNEL_ID = "tv_screen_saved_channel"
        private const val NOTIFICATION_ID = 4101
        private const val SAVED_NOTIFICATION_ID = 4102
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
    private var elapsedSeconds: Long = 0L
    private var isPaused: Boolean = false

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
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        if (mediaRecorder != null) return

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

        // Start foreground immediately BEFORE calling getMediaProjection (required on Android 14+)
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
            RecordingStateHolder.setRecordingStarted(target.displayName)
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
            notificationManager.notify(
                NOTIFICATION_ID,
                buildRecordingNotification(paused = false, elapsedSec = elapsedSeconds)
            )
        } catch (_: Exception) {
        }
    }

    private fun stopRecordingInternal(fromSystemStop: Boolean) {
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
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupOnFailure() {
        timerJob?.cancel()
        timerJob = null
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
                    notificationManager.notify(
                        NOTIFICATION_ID,
                        buildRecordingNotification(paused = false, elapsedSec = elapsedSeconds)
                    )
                }
            }
        }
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
        serviceScope.cancel()
    }
}
