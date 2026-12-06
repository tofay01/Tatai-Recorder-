package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.AudioSourceMode
import com.example.model.RecordedVideo
import com.example.model.RecordingSettings
import com.example.recorder.RecorderStatus
import com.example.recorder.RecordingRuntimeState
import com.example.ui.components.SpecPill
import com.example.ui.components.TvActionButton
import com.example.ui.components.TvFocusableSurface
import com.example.ui.components.TvOptionChip
import com.example.ui.components.formatDurationMillis
import com.example.ui.components.formatDurationSeconds
import com.example.ui.components.formatFileSize
import com.example.ui.theme.AmberPaused
import com.example.ui.theme.BrightGoldFocus
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.LuxuryGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    settings: RecordingSettings,
    runtimeState: RecordingRuntimeState,
    recentVideos: List<RecordedVideo>,
    isRemoteAccessibilityEnabled: Boolean,
    onStartRecordingClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onStopClick: () -> Unit,
    onCancelCountdownClick: () -> Unit,
    onChooseFolderClick: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onPlayVideoClick: (RecordedVideo) -> Unit,
    onOpenLibraryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val statusDotColor by animateColorAsState(
        targetValue = when (runtimeState.status) {
            RecorderStatus.IDLE -> EmeraldReady
            RecorderStatus.COUNTDOWN -> MaterialTheme.colorScheme.secondary
            RecorderStatus.RECORDING -> MaterialTheme.colorScheme.primary
            RecorderStatus.PAUSED -> AmberPaused
        },
        label = "status_dot"
    )

    val primaryActionFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { primaryActionFocus.requestFocus() }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableHeight = maxHeight
        val isCompactTv = availableHeight < 620.dp
        val outerPadding = if (isCompactTv) 8.dp else 18.dp
        val sectionSpacing = if (isCompactTv) 10.dp else 16.dp
        val heroPaddingH = if (isCompactTv) 18.dp else 24.dp
        val heroPaddingV = if (isCompactTv) 14.dp else 22.dp
        val heroSpacing = if (isCompactTv) 10.dp else 16.dp

        Column(
            verticalArrangement = Arrangement.spacedBy(sectionSpacing, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = availableHeight)
                .verticalScroll(scrollState)
                .padding(horizontal = outerPadding, vertical = outerPadding)
        ) {
            // Hero Broadcast Studio Card
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, LuxuryGold.copy(alpha = 0.4f)),
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1796570754459),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.24f)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                        LuxuryGold.copy(alpha = 0.12f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(heroSpacing),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = heroPaddingH, vertical = heroPaddingV)
                    ) {
                        // Status Badge + App Logo & Title Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, LuxuryGold.copy(alpha = 0.8f)),
                                modifier = Modifier.size(if (isCompactTv) 44.dp else 52.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.tatai_logo_icon),
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = if (isCompactTv) {
                                        MaterialTheme.typography.headlineMedium
                                    } else {
                                        MaterialTheme.typography.headlineLarge
                                    },
                                    color = BrightGoldFocus,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.app_subtitle),
                                    style = if (isCompactTv) {
                                        MaterialTheme.typography.bodyMedium
                                    } else {
                                        MaterialTheme.typography.bodyLarge
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusDotColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusDotColor.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(
                                        horizontal = if (isCompactTv) 12.dp else 14.dp,
                                        vertical = if (isCompactTv) 6.dp else 8.dp
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(statusDotColor)
                                            .alpha(
                                                if (runtimeState.status == RecorderStatus.RECORDING) pulseAlpha else 1f
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val statusText = when (runtimeState.status) {
                                        RecorderStatus.IDLE -> stringResource(R.string.status_ready)
                                        RecorderStatus.COUNTDOWN -> stringResource(
                                            R.string.status_countdown,
                                            runtimeState.countdownRemaining
                                        )
                                        RecorderStatus.RECORDING -> stringResource(R.string.status_recording)
                                        RecorderStatus.PAUSED -> stringResource(R.string.status_paused)
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Quick Language Switcher (AR / FR / EN)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val quickLangs = listOf(
                                AppLanguage.ARABIC to stringResource(R.string.lang_arabic),
                                AppLanguage.FRENCH to stringResource(R.string.lang_french),
                                AppLanguage.ENGLISH to stringResource(R.string.lang_english)
                            )
                            quickLangs.forEach { (lang, label) ->
                                TvOptionChip(
                                    label = label,
                                    selected = settings.language == lang,
                                    onClick = { onSelectLanguage(lang) },
                                    modifier = Modifier.testTag("studio_lang_${lang.name}")
                                )
                            }
                        }

                        // Timer + Main Controls Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isCompactTv) 16.dp else 22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Digital Broadcast Clock
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (runtimeState.status == RecorderStatus.RECORDING) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    }
                                )
                            ) {
                                val displayTime = when (runtimeState.status) {
                                    RecorderStatus.COUNTDOWN -> "00:0${runtimeState.countdownRemaining}"
                                    else -> formatDurationSeconds(runtimeState.elapsedSeconds)
                                }
                                Text(
                                    text = displayTime,
                                    style = if (isCompactTv) {
                                        MaterialTheme.typography.displayLarge.copy(
                                            fontSize = 34.sp,
                                            lineHeight = 40.sp
                                        )
                                    } else {
                                        MaterialTheme.typography.displayLarge
                                    },
                                    color = if (runtimeState.status == RecorderStatus.RECORDING) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.padding(
                                        horizontal = if (isCompactTv) 18.dp else 24.dp,
                                        vertical = if (isCompactTv) 10.dp else 14.dp
                                    )
                                )
                            }

                            // Primary TV Action Buttons
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                when (runtimeState.status) {
                                    RecorderStatus.IDLE -> {
                                        TvActionButton(
                                            text = stringResource(R.string.action_start_recording),
                                            icon = Icons.Filled.FiberManualRecord,
                                            onClick = onStartRecordingClick,
                                            containerColor = LuxuryGold,
                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier
                                                .focusRequester(primaryActionFocus)
                                                .testTag("start_recording_button")
                                        )
                                    }

                                    RecorderStatus.COUNTDOWN -> {
                                        TvActionButton(
                                            text = stringResource(R.string.action_cancel_countdown),
                                            icon = Icons.Filled.Cancel,
                                            onClick = onCancelCountdownClick,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .focusRequester(primaryActionFocus)
                                                .testTag("cancel_countdown_button")
                                        )
                                    }

                                    RecorderStatus.RECORDING, RecorderStatus.PAUSED -> {
                                        TvActionButton(
                                            text = stringResource(R.string.action_stop_recording),
                                            icon = Icons.Filled.Stop,
                                            onClick = onStopClick,
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier
                                                .focusRequester(primaryActionFocus)
                                                .testTag("stop_recording_button")
                                        )
                                        val isPaused = runtimeState.status == RecorderStatus.PAUSED
                                        TvActionButton(
                                            text = if (isPaused) {
                                                stringResource(R.string.action_resume_recording)
                                            } else {
                                                stringResource(R.string.action_pause_recording)
                                            },
                                            icon = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                            onClick = onPauseResumeClick,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.testTag("pause_resume_button")
                                        )
                                    }
                                }
                            }
                        }

                        // Active Spec Pills
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpecPill(
                                label = stringResource(R.string.label_resolution),
                                value = settings.resolution.label,
                                icon = Icons.Filled.Hd
                            )
                            SpecPill(
                                label = stringResource(R.string.label_fps),
                                value = settings.frameRate.label,
                                icon = Icons.Filled.Speed
                            )
                            SpecPill(
                                label = stringResource(R.string.label_audio),
                                value = if (settings.audioMode == AudioSourceMode.MICROPHONE) {
                                    stringResource(R.string.audio_mic)
                                } else {
                                    stringResource(R.string.audio_none)
                                },
                                icon = if (settings.audioMode == AudioSourceMode.MICROPHONE) {
                                    Icons.Filled.Mic
                                } else {
                                    Icons.Filled.MicOff
                                }
                            )
                            SpecPill(
                                label = stringResource(R.string.label_countdown),
                                value = "${settings.countdown.seconds}s",
                                icon = Icons.Filled.Timer
                            )
                        }

                        // TV Remote Tip
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
                                .padding(
                                    horizontal = 12.dp,
                                    vertical = if (isCompactTv) 7.dp else 10.dp
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.hint_remote_tip),
                                style = if (isCompactTv) {
                                    MaterialTheme.typography.labelSmall
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Save Location Quick Selector
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvFocusableSurface(
                    onClick = onChooseFolderClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("choose_folder_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(if (isCompactTv) 12.dp else 16.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = stringResource(R.string.cd_folder_icon),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(if (isCompactTv) 9.dp else 12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_save_location),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            val folderText = settings.customFolderName
                                ?: stringResource(R.string.save_location_default)
                            Text(
                                text = folderText,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.action_choose_folder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                TvFocusableSurface(
                    onClick = onOpenAccessibilitySettings,
                    selected = isRemoteAccessibilityEnabled,
                    modifier = Modifier.testTag("studio_remote_shortcut")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(
                            horizontal = if (isCompactTv) 14.dp else 18.dp,
                            vertical = if (isCompactTv) 12.dp else 16.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SettingsRemote,
                            contentDescription = null,
                            tint = if (isRemoteAccessibilityEnabled) {
                                EmeraldReady
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.remote_shortcut_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = if (isRemoteAccessibilityEnabled) {
                                stringResource(R.string.remote_shortcut_enabled)
                            } else {
                                stringResource(R.string.remote_shortcut_disabled)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRemoteAccessibilityEnabled) EmeraldReady else LuxuryGold,
                            maxLines = 1
                        )
                    }
                }

                TvFocusableSurface(
                    onClick = onOpenSettingsClick,
                    modifier = Modifier.testTag("studio_settings_shortcut")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(
                            horizontal = if (isCompactTv) 18.dp else 24.dp,
                            vertical = if (isCompactTv) 12.dp else 16.dp
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Hd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.nav_settings),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

        // Recent Recordings Section
        if (recentVideos.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TvFocusableSurface(
                    onClick = onOpenLibraryClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("view_all_library_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.library_count, recentVideos.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                recentVideos.take(3).forEach { video ->
                    TvFocusableSurface(
                        onClick = { onPlayVideoClick(video) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recent_video_card_${video.displayName}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_icon),
                                    tint = LuxuryGold,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = video.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${formatDurationMillis(video.durationMs)} • ${formatFileSize(video.sizeBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
