package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AudioSourceMode
import com.example.model.RecordedVideo
import com.example.recorder.RecorderStatus
import com.example.recorder.RemoteControlAccessibilityService
import com.example.ui.components.TvFocusableSurface
import com.example.ui.components.formatDurationSeconds
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VideoPlayerOverlay
import com.example.ui.theme.BrightGoldFocus
import com.example.ui.theme.GoldOuterHalo
import com.example.ui.theme.LuxuryGold
import com.example.ui.theme.RecordCrimson
import com.example.util.resolveLayoutDirection
import com.example.util.withAppLanguage

@Composable
fun TvRecorderApp(
    viewModel: RecorderViewModel = viewModel()
) {
    val activityContext = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val localizedContext = remember(activityContext, settings.language) {
        activityContext.withAppLanguage(settings.language)
    }
    val layoutDirection = remember(activityContext, settings.language) {
        resolveLayoutDirection(activityContext, settings.language)
    }
    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val isLoadingVideos by viewModel.isLoadingVideos.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingDeleteVideo by viewModel.pendingDeleteVideo.collectAsStateWithLifecycle()
    val playingVideo by viewModel.playingVideo.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(TvDestination.STUDIO) }
    var showOverlayDialog by remember { mutableStateOf(false) }
    var overlayPromptSkipped by rememberSaveable { mutableStateOf(false) }
    var showA11yDialog by remember { mutableStateOf(false) }
    var a11yPromptSkipped by rememberSaveable { mutableStateOf(false) }
    var isRemoteAccessibilityEnabled by remember {
        mutableStateOf(RemoteControlAccessibilityService.isEnabled(activityContext))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activityContext) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isRemoteAccessibilityEnabled = RemoteControlAccessibilityService.isEnabled(activityContext)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    LaunchedEffect(Unit) {
        viewModel.minimizeAppEvents.collect {
            (activityContext as? Activity)?.moveTaskToBack(true)
        }
    }

    // Back button returns from secondary screens to Studio
    BackHandler(enabled = currentDestination != TvDestination.STUDIO && playingVideo == null) {
        currentDestination = TvDestination.STUDIO
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.onMediaProjectionGranted(result.resultCode, data)
        } else {
            viewModel.onMediaProjectionDenied()
        }
    }

    fun launchMediaProjectionPrompt() {
        val manager = activityContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    fun proceedAfterOverlayCheck() {
        val enabled = RemoteControlAccessibilityService.isEnabled(activityContext)
        isRemoteAccessibilityEnabled = enabled
        if (!enabled && !a11yPromptSkipped) {
            showA11yDialog = true
        } else {
            launchMediaProjectionPrompt()
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        overlayPromptSkipped = true
        proceedAfterOverlayCheck()
    }

    val a11ySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isRemoteAccessibilityEnabled = RemoteControlAccessibilityService.isEnabled(activityContext)
        a11yPromptSkipped = true
        launchMediaProjectionPrompt()
    }

    fun openAccessibilitySettingsOnly() {
        runCatching {
            activityContext.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    fun openAppInfoSettings() {
        runCatching {
            activityContext.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${activityContext.packageName}")
                )
            )
        }
    }

    val micPermissionForRecordingLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!Settings.canDrawOverlays(activityContext) && !overlayPromptSkipped) {
                showOverlayDialog = true
            } else {
                proceedAfterOverlayCheck()
            }
        } else {
            viewModel.showMessage(localizedContext.getString(R.string.msg_mic_permission_needed))
            viewModel.setAudioMode(AudioSourceMode.NONE)
            if (!Settings.canDrawOverlays(activityContext) && !overlayPromptSkipped) {
                showOverlayDialog = true
            } else {
                proceedAfterOverlayCheck()
            }
        }
    }

    val micPermissionForSettingLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setAudioMode(AudioSourceMode.MICROPHONE)
        } else {
            viewModel.showMessage(localizedContext.getString(R.string.msg_mic_permission_needed))
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        if (settings.audioMode == AudioSourceMode.MICROPHONE &&
            ContextCompat.checkSelfPermission(activityContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            micPermissionForRecordingLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (!Settings.canDrawOverlays(activityContext) && !overlayPromptSkipped) {
            showOverlayDialog = true
        } else {
            proceedAfterOverlayCheck()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.onCustomFolderPicked(treeUri)
    }

    fun startRecordingFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activityContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (settings.audioMode == AudioSourceMode.MICROPHONE &&
            ContextCompat.checkSelfPermission(activityContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            micPermissionForRecordingLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!Settings.canDrawOverlays(activityContext) && !overlayPromptSkipped) {
            showOverlayDialog = true
            return
        }
        proceedAfterOverlayCheck()
    }

    fun selectAudioModeFlow(mode: AudioSourceMode) {
        if (mode == AudioSourceMode.MICROPHONE &&
            ContextCompat.checkSelfPermission(activityContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            micPermissionForSettingLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.setAudioMode(mode)
        }
    }

    fun shareVideo(video: RecordedVideo) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, video.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activityContext.startActivity(Intent.createChooser(shareIntent, video.displayName))
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalLayoutDirection provides layoutDirection
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp
            val overscanHorizontal = if (maxWidth >= 720.dp) {
                (maxWidth * 0.035f).coerceIn(20.dp, 40.dp)
            } else {
                12.dp
            }
            val overscanVertical = if (maxWidth >= 720.dp) {
                (maxHeight * 0.04f).coerceIn(14.dp, 28.dp)
            } else {
                8.dp
            }
            val isRecordingActive = runtimeState.status == RecorderStatus.RECORDING ||
                runtimeState.status == RecorderStatus.PAUSED

            if (useNavigationRail) {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = overscanHorizontal, vertical = overscanVertical)
                    ) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(84.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            header = {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.5.dp, LuxuryGold.copy(alpha = 0.7f)),
                                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.tatai_logo_icon),
                                        contentDescription = stringResource(R.string.cd_app_logo),
                                        modifier = Modifier.size(46.dp)
                                    )
                                }
                            }
                        ) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TvNavRailItem(
                                selected = currentDestination == TvDestination.STUDIO,
                                onClick = { currentDestination = TvDestination.STUDIO },
                                label = stringResource(R.string.nav_studio),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (isRecordingActive) {
                                                Badge(containerColor = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (currentDestination == TvDestination.STUDIO) {
                                                Icons.Filled.FiberManualRecord
                                            } else {
                                                Icons.Outlined.FiberManualRecord
                                            },
                                            contentDescription = stringResource(R.string.nav_studio)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("nav_studio")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            TvNavRailItem(
                                selected = currentDestination == TvDestination.LIBRARY,
                                onClick = {
                                    currentDestination = TvDestination.LIBRARY
                                    viewModel.refreshVideos()
                                },
                                label = stringResource(R.string.nav_library),
                                icon = {
                                    Icon(
                                        imageVector = if (currentDestination == TvDestination.LIBRARY) {
                                            Icons.Filled.VideoLibrary
                                        } else {
                                            Icons.Outlined.VideoLibrary
                                        },
                                        contentDescription = stringResource(R.string.nav_library)
                                    )
                                },
                                modifier = Modifier.testTag("nav_library")
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            TvNavRailItem(
                                selected = currentDestination == TvDestination.SETTINGS,
                                onClick = { currentDestination = TvDestination.SETTINGS },
                                label = stringResource(R.string.nav_settings),
                                icon = {
                                    Icon(
                                        imageVector = if (currentDestination == TvDestination.SETTINGS) {
                                            Icons.Filled.Settings
                                        } else {
                                            Icons.Outlined.Settings
                                        },
                                        contentDescription = stringResource(R.string.nav_settings)
                                    )
                                },
                                modifier = Modifier.testTag("nav_settings")
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .widthIn(max = 940.dp)
                                    .fillMaxSize()
                            ) {
                                DestinationContent(
                                    destination = currentDestination,
                                    viewModel = viewModel,
                                    settings = settings,
                                    runtimeState = runtimeState,
                                    videos = videos,
                                    isLoadingVideos = isLoadingVideos,
                                    pendingDeleteVideo = pendingDeleteVideo,
                                    isRemoteAccessibilityEnabled = isRemoteAccessibilityEnabled,
                                    onStartRecordingClick = { startRecordingFlow() },
                                    onChooseFolderClick = { folderPickerLauncher.launch(null) },
                                    onOpenAccessibilitySettings = { openAccessibilitySettingsOnly() },
                                    onOpenAppInfo = { openAppInfoSettings() },
                                    onSelectAudioMode = { selectAudioModeFlow(it) },
                                    onNavigate = { currentDestination = it },
                                    onShareVideo = { shareVideo(it) }
                                )
                            }
                        }
                    }
                }
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            NavigationBarItem(
                                selected = currentDestination == TvDestination.STUDIO,
                                onClick = { currentDestination = TvDestination.STUDIO },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (isRecordingActive) {
                                                Badge(containerColor = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (currentDestination == TvDestination.STUDIO) {
                                                Icons.Filled.FiberManualRecord
                                            } else {
                                                Icons.Outlined.FiberManualRecord
                                            },
                                            contentDescription = stringResource(R.string.nav_studio)
                                        )
                                    }
                                },
                                label = { Text(stringResource(R.string.nav_studio)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier.testTag("nav_studio_bottom")
                            )
                            NavigationBarItem(
                                selected = currentDestination == TvDestination.LIBRARY,
                                onClick = {
                                    currentDestination = TvDestination.LIBRARY
                                    viewModel.refreshVideos()
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (currentDestination == TvDestination.LIBRARY) {
                                            Icons.Filled.VideoLibrary
                                        } else {
                                            Icons.Outlined.VideoLibrary
                                        },
                                        contentDescription = stringResource(R.string.nav_library)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_library)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier.testTag("nav_library_bottom")
                            )
                            NavigationBarItem(
                                selected = currentDestination == TvDestination.SETTINGS,
                                onClick = { currentDestination = TvDestination.SETTINGS },
                                icon = {
                                    Icon(
                                        imageVector = if (currentDestination == TvDestination.SETTINGS) {
                                            Icons.Filled.Settings
                                        } else {
                                            Icons.Outlined.Settings
                                        },
                                        contentDescription = stringResource(R.string.nav_settings)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_settings)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier.testTag("nav_settings_bottom")
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        DestinationContent(
                            destination = currentDestination,
                            viewModel = viewModel,
                            settings = settings,
                            runtimeState = runtimeState,
                            videos = videos,
                            isLoadingVideos = isLoadingVideos,
                            pendingDeleteVideo = pendingDeleteVideo,
                            isRemoteAccessibilityEnabled = isRemoteAccessibilityEnabled,
                            onStartRecordingClick = { startRecordingFlow() },
                            onChooseFolderClick = { folderPickerLauncher.launch(null) },
                            onOpenAccessibilitySettings = { openAccessibilitySettingsOnly() },
                            onOpenAppInfo = { openAppInfoSettings() },
                            onSelectAudioMode = { selectAudioModeFlow(it) },
                            onNavigate = { currentDestination = it },
                            onShareVideo = { shareVideo(it) }
                        )
                    }
                }
            }
        }

        val activeVideo = playingVideo
        if (activeVideo != null) {
            VideoPlayerOverlay(
                video = activeVideo,
                onClose = { viewModel.closePlayer() }
            )
        }

        // Physical Top-Left Ultra-Transparent Floating HUD inside the app while recording/paused
        if (runtimeState.status == RecorderStatus.RECORDING ||
            runtimeState.status == RecorderStatus.PAUSED
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    contentAlignment = Alignment.TopStart,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 14.dp, start = 16.dp)
                ) {
                    TopLeftRecordingHud(
                        elapsedSeconds = runtimeState.elapsedSeconds,
                        isPaused = runtimeState.status == RecorderStatus.PAUSED,
                        onStopClick = { viewModel.stopRecording() }
                    )
                }
            }
        }

        if (showOverlayDialog) {
            AlertDialog(
                onDismissRequest = {
                    showOverlayDialog = false
                    overlayPromptSkipped = true
                    proceedAfterOverlayCheck()
                },
                title = {
                    Text(
                        text = stringResource(R.string.overlay_dialog_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.overlay_dialog_message),
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                confirmButton = {
                    TvFocusableSurface(
                        onClick = {
                            showOverlayDialog = false
                            val opened = runCatching {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${activityContext.packageName}")
                                )
                                overlayPermissionLauncher.launch(intent)
                            }.isSuccess
                            if (!opened) {
                                overlayPromptSkipped = true
                                proceedAfterOverlayCheck()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = LuxuryGold,
                        focusedContainerColor = BrightGoldFocus,
                        modifier = Modifier.testTag("grant_overlay_button")
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_dialog_grant),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                },
                dismissButton = {
                    TvFocusableSurface(
                        onClick = {
                            showOverlayDialog = false
                            overlayPromptSkipped = true
                            proceedAfterOverlayCheck()
                        },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.testTag("skip_overlay_button")
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_dialog_skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            )
        }

        if (showA11yDialog) {
            AlertDialog(
                onDismissRequest = {
                    showA11yDialog = false
                    a11yPromptSkipped = true
                    launchMediaProjectionPrompt()
                },
                title = {
                    Text(
                        text = stringResource(R.string.a11y_dialog_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.a11y_dialog_message),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        TvFocusableSurface(
                            onClick = { openAppInfoSettings() },
                            shape = RoundedCornerShape(10.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.testTag("a11y_app_info_button")
                        ) {
                            Text(
                                text = stringResource(R.string.remote_app_info_btn),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TvFocusableSurface(
                        onClick = {
                            showA11yDialog = false
                            val opened = runCatching {
                                a11ySettingsLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }.isSuccess
                            if (!opened) {
                                a11yPromptSkipped = true
                                launchMediaProjectionPrompt()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = LuxuryGold,
                        focusedContainerColor = BrightGoldFocus,
                        modifier = Modifier.testTag("grant_a11y_button")
                    ) {
                        Text(
                            text = stringResource(R.string.a11y_dialog_grant),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                },
                dismissButton = {
                    TvFocusableSurface(
                        onClick = {
                            showA11yDialog = false
                            a11yPromptSkipped = true
                            launchMediaProjectionPrompt()
                        },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.testTag("skip_a11y_button")
                    ) {
                        Text(
                            text = stringResource(R.string.a11y_dialog_skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            )
        }
    }
    }
}

@Composable
private fun TopLeftRecordingHud(
    elapsedSeconds: Long,
    isPaused: Boolean,
    onStopClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hud_pulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hud_dot_alpha"
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        tonalElevation = 0.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(RecordCrimson.copy(alpha = 0.85f))
                    .alpha(if (isPaused) 0.35f else dotAlpha)
            )
            Text(
                text = stringResource(R.string.hud_recording_label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.72f)
            )
            Text(
                text = formatDurationSeconds(elapsedSeconds),
                style = MaterialTheme.typography.labelSmall,
                color = BrightGoldFocus.copy(alpha = 0.75f)
            )
            TvFocusableSurface(
                onClick = onStopClick,
                shape = RoundedCornerShape(50),
                containerColor = RecordCrimson.copy(alpha = 0.18f),
                focusedContainerColor = RecordCrimson.copy(alpha = 0.65f),
                modifier = Modifier.testTag("top_left_stop_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.cd_stop_icon),
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.hud_stop_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvNavRailItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    TvFocusableSurface(
        onClick = onClick,
        selected = selected,
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .padding(horizontal = 6.dp)
            .width(72.dp)
    ) { isFocused ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides when {
                        isFocused -> GoldOuterHalo
                        selected -> BrightGoldFocus
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ) {
                    icon()
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    isFocused -> GoldOuterHalo
                    selected -> LuxuryGold
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DestinationContent(
    destination: TvDestination,
    viewModel: RecorderViewModel,
    settings: com.example.model.RecordingSettings,
    runtimeState: com.example.recorder.RecordingRuntimeState,
    videos: List<RecordedVideo>,
    isLoadingVideos: Boolean,
    pendingDeleteVideo: RecordedVideo?,
    isRemoteAccessibilityEnabled: Boolean,
    onStartRecordingClick: () -> Unit,
    onChooseFolderClick: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onSelectAudioMode: (AudioSourceMode) -> Unit,
    onNavigate: (TvDestination) -> Unit,
    onShareVideo: (RecordedVideo) -> Unit
) {
    when (destination) {
        TvDestination.STUDIO -> StudioScreen(
            settings = settings,
            runtimeState = runtimeState,
            recentVideos = videos,
            isRemoteAccessibilityEnabled = isRemoteAccessibilityEnabled,
            onStartRecordingClick = onStartRecordingClick,
            onPauseResumeClick = { viewModel.pauseOrResumeRecording() },
            onStopClick = { viewModel.stopRecording() },
            onCancelCountdownClick = { viewModel.cancelCountdown() },
            onChooseFolderClick = onChooseFolderClick,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenSettingsClick = { onNavigate(TvDestination.SETTINGS) },
            onSelectLanguage = { viewModel.setLanguage(it) },
            onPlayVideoClick = { viewModel.openPlayer(it) },
            onOpenLibraryClick = {
                onNavigate(TvDestination.LIBRARY)
                viewModel.refreshVideos()
            }
        )

        TvDestination.LIBRARY -> LibraryScreen(
            videos = videos,
            isLoading = isLoadingVideos,
            pendingDeleteVideo = pendingDeleteVideo,
            loadThumbnail = { uri -> viewModel.loadThumbnail(uri) },
            onRefresh = { viewModel.refreshVideos() },
            onPlay = { viewModel.openPlayer(it) },
            onShare = onShareVideo,
            onRequestDelete = { viewModel.requestDelete(it) },
            onConfirmDelete = { viewModel.confirmDelete() },
            onCancelDelete = { viewModel.cancelDelete() }
        )

        TvDestination.SETTINGS -> SettingsScreen(
            settings = settings,
            isRemoteAccessibilityEnabled = isRemoteAccessibilityEnabled,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenAppInfo = onOpenAppInfo,
            onSelectLanguage = { viewModel.setLanguage(it) },
            onSelectResolution = { viewModel.setResolution(it) },
            onSelectFrameRate = { viewModel.setFrameRate(it) },
            onSelectBitrate = { viewModel.setBitrate(it) },
            onSelectAudioMode = onSelectAudioMode,
            onSelectCountdown = { viewModel.setCountdown(it) },
            onChooseFolder = onChooseFolderClick,
            onResetFolder = { viewModel.resetToDefaultFolder() }
        )
    }
}
