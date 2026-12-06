package com.example.model

import android.net.Uri

enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ARABIC("ar"),
    FRENCH("fr"),
    ENGLISH("en")
}

enum class VideoResolution(val label: String, val longSide: Int, val shortSide: Int) {
    FHD_1080P("1080p Full HD", 1920, 1080),
    HD_720P("720p HD", 1280, 720),
    SD_480P("480p SD", 854, 480)
}

enum class FrameRate(val fps: Int, val label: String) {
    FPS_60(60, "60 FPS"),
    FPS_30(30, "30 FPS"),
    FPS_24(24, "24 FPS")
}

enum class VideoBitrate(val bps: Int, val label: String) {
    HIGH_12M(12_000_000, "12 Mbps"),
    MEDIUM_8M(8_000_000, "8 Mbps"),
    LOW_4M(4_000_000, "4 Mbps")
}

enum class AudioSourceMode {
    NONE,
    MICROPHONE
}

enum class CountdownOption(val seconds: Int) {
    OFF(0),
    THREE(3),
    FIVE(5)
}

data class RecordingSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val resolution: VideoResolution = VideoResolution.FHD_1080P,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val bitrate: VideoBitrate = VideoBitrate.MEDIUM_8M,
    val audioMode: AudioSourceMode = AudioSourceMode.NONE,
    val countdown: CountdownOption = CountdownOption.THREE,
    val customTreeUri: String? = null,
    val customFolderName: String? = null
)

data class RecordedVideo(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val width: Int,
    val height: Int,
    val folderLabel: String,
    val isFromTreeUri: Boolean
)
