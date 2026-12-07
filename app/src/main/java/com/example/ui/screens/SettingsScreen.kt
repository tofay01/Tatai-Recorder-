package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.AudioSourceMode
import com.example.model.CountdownOption
import com.example.model.FrameRate
import com.example.model.RecordingSettings
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import com.example.ui.components.TvFocusableSurface
import com.example.ui.components.TvOptionChip
import com.example.ui.theme.BrightGoldFocus
import com.example.ui.theme.GoldOuterHalo
import com.example.ui.theme.LuxuryGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: RecordingSettings,
    isRemoteAccessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFrameRate: (FrameRate) -> Unit,
    onSelectBitrate: (VideoBitrate) -> Unit,
    onSelectAudioMode: (AudioSourceMode) -> Unit,
    onSelectCountdown: (CountdownOption) -> Unit,
    onChooseFolder: () -> Unit,
    onResetFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        // TV Remote Stop Shortcut (Accessibility)
        SettingGroupCard(
            title = stringResource(R.string.remote_shortcut_title),
            icon = Icons.Filled.SettingsRemote
        ) {
            Text(
                text = if (isRemoteAccessibilityEnabled) {
                    stringResource(R.string.remote_shortcut_enabled)
                } else {
                    stringResource(R.string.a11y_dialog_message)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TvFocusableSurface(
                    onClick = onOpenAccessibilitySettings,
                    shape = RoundedCornerShape(14.dp),
                    selected = isRemoteAccessibilityEnabled,
                    modifier = Modifier.testTag("settings_accessibility_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SettingsRemote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.remote_shortcut_enable_btn),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                TvFocusableSurface(
                    onClick = onOpenAppInfo,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("settings_app_info_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.remote_app_info_btn),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Language Section
        SettingGroupCard(
            title = stringResource(R.string.label_language),
            icon = Icons.Filled.Language
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val options = listOf(
                    AppLanguage.ARABIC to stringResource(R.string.lang_arabic),
                    AppLanguage.FRENCH to stringResource(R.string.lang_french),
                    AppLanguage.ENGLISH to stringResource(R.string.lang_english),
                    AppLanguage.SYSTEM to stringResource(R.string.lang_system)
                )
                options.forEach { (lang, label) ->
                    TvOptionChip(
                        label = label,
                        selected = settings.language == lang,
                        onClick = { onSelectLanguage(lang) },
                        modifier = Modifier.testTag("lang_${lang.name}")
                    )
                }
            }
        }

        // Save Location Section
        SettingGroupCard(
            title = stringResource(R.string.label_save_location),
            icon = Icons.Filled.FolderOpen
        ) {
            val currentPath = settings.customFolderName
                ?: stringResource(R.string.save_location_default)
            Text(
                text = stringResource(R.string.label_current_folder, currentPath),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TvFocusableSurface(
                    onClick = onChooseFolder,
                    shape = RoundedCornerShape(14.dp),
                    selected = settings.customTreeUri != null,
                    modifier = Modifier.testTag("settings_choose_folder_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_choose_folder),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (settings.customTreeUri != null) {
                    TvFocusableSurface(
                        onClick = onResetFolder,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("settings_reset_folder_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_reset_folder),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Video Resolution
        SettingGroupCard(
            title = stringResource(R.string.label_resolution),
            icon = Icons.Filled.Hd
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VideoResolution.entries.forEach { res ->
                    TvOptionChip(
                        label = res.label,
                        selected = settings.resolution == res,
                        onClick = { onSelectResolution(res) },
                        modifier = Modifier.testTag("res_${res.name}")
                    )
                }
            }
        }

        // Frame Rate
        SettingGroupCard(
            title = stringResource(R.string.label_fps),
            icon = Icons.Filled.Speed
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FrameRate.entries.forEach { fps ->
                    TvOptionChip(
                        label = fps.label,
                        selected = settings.frameRate == fps,
                        onClick = { onSelectFrameRate(fps) },
                        modifier = Modifier.testTag("fps_${fps.name}")
                    )
                }
            }
        }

        // Video Bitrate
        SettingGroupCard(
            title = stringResource(R.string.label_bitrate),
            icon = Icons.Filled.Tune
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VideoBitrate.entries.forEach { br ->
                    TvOptionChip(
                        label = br.label,
                        selected = settings.bitrate == br,
                        onClick = { onSelectBitrate(br) },
                        modifier = Modifier.testTag("bitrate_${br.name}")
                    )
                }
            }
        }

        // Audio Source
        SettingGroupCard(
            title = stringResource(R.string.label_audio),
            icon = Icons.Filled.Mic
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TvOptionChip(
                    label = stringResource(R.string.audio_none),
                    selected = settings.audioMode == AudioSourceMode.NONE,
                    leadingIcon = Icons.Filled.MicOff,
                    onClick = { onSelectAudioMode(AudioSourceMode.NONE) },
                    modifier = Modifier.testTag("audio_none_chip")
                )
                TvOptionChip(
                    label = stringResource(R.string.audio_mic),
                    selected = settings.audioMode == AudioSourceMode.MICROPHONE,
                    leadingIcon = Icons.Filled.Mic,
                    onClick = { onSelectAudioMode(AudioSourceMode.MICROPHONE) },
                    modifier = Modifier.testTag("audio_mic_chip")
                )
            }
        }

        // Countdown
        SettingGroupCard(
            title = stringResource(R.string.label_countdown),
            icon = Icons.Filled.Timer
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CountdownOption.entries.forEach { option ->
                    val label = when (option) {
                        CountdownOption.OFF -> stringResource(R.string.countdown_off)
                        CountdownOption.THREE -> stringResource(R.string.countdown_3s)
                        CountdownOption.FIVE -> stringResource(R.string.countdown_5s)
                    }
                    TvOptionChip(
                        label = label,
                        selected = settings.countdown == option,
                        onClick = { onSelectCountdown(option) },
                        modifier = Modifier.testTag("countdown_${option.name}")
                    )
                }
            }
        }

        // About & How to Use (TV D-pad focusable so remote scrolls smoothly)
        FocusableSettingGroupCard(
            title = stringResource(R.string.about_app_title),
            icon = Icons.Filled.MenuBook,
            modifier = Modifier.testTag("settings_about_card")
        ) {
            Text(
                text = stringResource(R.string.about_app_description),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = LuxuryGold.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.how_to_use_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = BrightGoldFocus
            )
            Spacer(modifier = Modifier.height(8.dp))
            val steps = listOf(
                stringResource(R.string.how_to_use_step_1),
                stringResource(R.string.how_to_use_step_2),
                stringResource(R.string.how_to_use_step_3),
                stringResource(R.string.how_to_use_step_4)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEach { step ->
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Developer & Edition 2027
        FocusableSettingGroupCard(
            title = stringResource(R.string.developer_section_title),
            icon = Icons.Filled.Person,
            modifier = Modifier.testTag("settings_developer_card")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, LuxuryGold.copy(alpha = 0.8f)),
                    modifier = Modifier.size(56.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.tatai_logo_icon),
                        contentDescription = stringResource(R.string.cd_app_logo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = BrightGoldFocus
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.developer_label)}:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.developer_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = LuxuryGold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, LuxuryGold.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = stringResource(R.string.copyright_version_text),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = GoldOuterHalo,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun FocusableSettingGroupCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val border = if (isFocused) {
        BorderStroke(
            width = 3.dp,
            brush = Brush.linearGradient(listOf(GoldOuterHalo, BrightGoldFocus, LuxuryGold))
        )
    } else {
        BorderStroke(1.dp, LuxuryGold.copy(alpha = 0.3f))
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (isFocused) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = border,
        tonalElevation = if (isFocused) 8.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .focusable(interactionSource = interactionSource)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isFocused) GoldOuterHalo else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isFocused) GoldOuterHalo else MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}
