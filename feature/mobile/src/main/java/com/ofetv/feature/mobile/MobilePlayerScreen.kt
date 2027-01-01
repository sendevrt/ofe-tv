package com.ofetv.feature.mobile

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.preferences.VideoQualityCap
import com.ofetv.core.player.AspectRatioMode
import com.ofetv.core.player.ChannelFilterMode
import com.ofetv.core.player.ChannelNavigator
import com.ofetv.core.player.ExternalPlayerLauncher
import com.ofetv.core.player.LocalInPictureInPictureMode
import com.ofetv.core.player.LocalPipHostController
import com.ofetv.core.player.OfeDesignTokens
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.PlayerOverlayMode
import com.ofetv.core.player.TrackOption
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val ACTION_PIP_PREV = "com.ofetv.pip.PREV"
private const val ACTION_PIP_PLAY_PAUSE = "com.ofetv.pip.PLAY_PAUSE"
private const val ACTION_PIP_NEXT = "com.ofetv.pip.NEXT"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobilePlayerScreen(
    channel: Channel,
    allChannels: List<Channel>,
    zapFilterMode: ChannelFilterMode,
    hasPreviousChannel: Boolean,
    epgByChannel: Map<String, List<EpgProgram>>,
    playbackState: PlaybackUiState,
    epgPrograms: List<EpgProgram>,
    isRecording: Boolean,
    videoSurface: @Composable (Modifier) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onChangeZapFilter: (ChannelFilterMode) -> Unit,
    onRecallLastChannel: () -> Unit,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRetry: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onToggleRecord: () -> Unit,
    onCastChannel: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onSetAspectRatioMode: (AspectRatioMode) -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToWatchlist: () -> Unit = {},
    onSelectVideoQualityCap: (VideoQualityCap) -> Unit = {},
    onSelectVideoTrack: (TrackOption?) -> Unit = {},
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onMinimizeToMiniPlayer: () -> Unit,
    onStopAndClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val inPipMode = LocalInPictureInPictureMode.current
    val pipHostController = LocalPipHostController.current

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isMultiWindow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
        (activity?.isInMultiWindowMode == true)
    val isCompactHeight = configuration.screenHeightDp < 500
    val isExpandedWidth = configuration.screenWidthDp >= 600

    // YouTube-style fullscreen orientation state machine:
    // - Fullscreen button forces SENSOR_LANDSCAPE.
    // - Exit button / Back in landscape forces USER_PORTRAIT so manual rotation exits cleanly!
    // - OrientationEventListener releases orientation lock back to UNSPECIFIED once physical orientation matches.
    var isFullscreenLocked by rememberSaveable { mutableStateOf(false) }
    var isPortraitExitForced by remember { mutableStateOf(false) }

    val isImmersive = !inPipMode && (
        isFullscreenLocked ||
            (isLandscape && isCompactHeight && !isMultiWindow && !isPortraitExitForced)
        )

    var overlayMode by remember { mutableStateOf(PlayerOverlayMode.CONTROLS) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isTouchLocked by rememberSaveable { mutableStateOf(false) }
    var drawerSearch by rememberSaveable { mutableStateOf("") }
    var trackDialogMode by remember { mutableStateOf<String?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    fun bumpInteraction() {
        interactionTick++
    }

    fun showTransientHud(text: String) {
        gestureHudText = text
    }

    fun enterFullscreen() {
        isPortraitExitForced = false
        isFullscreenLocked = true
        overlayMode = PlayerOverlayMode.CONTROLS
        bumpInteraction()
        if (!isExpandedWidth && !inPipMode) {
            runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
        }
    }

    fun exitFullscreen() {
        isFullscreenLocked = false
        overlayMode = PlayerOverlayMode.CONTROLS
        if (inPipMode) return
        if (!isExpandedWidth && isLandscape) {
            isPortraitExitForced = true
            runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT }
        } else {
            isPortraitExitForced = false
            runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
    }

    // Release forced orientation lock automatically once the user physically rotates to match
    // Disabled while in Picture-in-Picture to avoid changing orientation mid-PiP transition.
    DisposableEffect(activity, isFullscreenLocked, isPortraitExitForced, inPipMode) {
        if (inPipMode) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val physicallyPortrait = orientation < 35 || orientation > 325 || (orientation in 145..215)
                val physicallyLandscape = (orientation in 60..120) || (orientation in 240..300)
                if (isPortraitExitForced && physicallyPortrait) {
                    isPortraitExitForced = false
                    if (activity?.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                        runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
                    }
                } else if (isFullscreenLocked && physicallyLandscape && !isExpandedWidth) {
                    // User physically held landscape while locked -> allow natural reverse-landscape & portrait exit
                    if (activity?.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_FULL_USER) {
                        runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER }
                    }
                }
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose { listener.disable() }
    }

    // Build PiP Params with real video aspect ratio + RemoteActions (Prev / Play-Pause / Next)
    fun buildPipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val ratio = computeSafePipAspectRatio(playbackState.videoWidth, playbackState.videoHeight)
        val actions = listOf(
            createPipAction(context, ACTION_PIP_PREV, android.R.drawable.ic_media_previous, "Previous", 101),
            createPipAction(
                context,
                ACTION_PIP_PLAY_PAUSE,
                if (playbackState.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playbackState.isPlaying) "Pause" else "Play",
                102,
            ),
            createPipAction(context, ACTION_PIP_NEXT, android.R.drawable.ic_media_next, "Next", 103),
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(playbackState.isPlaying)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    // Keep system PiP params synced (enables auto-enter on Android 12+ and live play/pause icon)
    LaunchedEffect(playbackState.isPlaying, playbackState.videoWidth, playbackState.videoHeight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            buildPipParams()?.let { params ->
                runCatching { activity?.setPictureInPictureParams(params) }
            }
        }
    }

    // Auto-enter PiP on Home press for Android 8-11
    val latestPlaying by rememberUpdatedState(playbackState.isPlaying)
    DisposableEffect(pipHostController, activity) {
        pipHostController?.onUserLeaveHintAction = {
            if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S && latestPlaying) {
                buildPipParams()?.let { params ->
                    runCatching { activity?.enterPictureInPictureMode(params) }
                }
            }
        }
        onDispose {
            pipHostController?.onUserLeaveHintAction = null
        }
    }

    // Receive PiP RemoteAction clicks
    val latestZapPrev by rememberUpdatedState(onZapPrevious)
    val latestTogglePlay by rememberUpdatedState(onTogglePlayPause)
    val latestZapNext by rememberUpdatedState(onZapNext)
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    ACTION_PIP_PREV -> latestZapPrev()
                    ACTION_PIP_PLAY_PAUSE -> latestTogglePlay()
                    ACTION_PIP_NEXT -> latestZapNext()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PREV)
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Manage system bars (immersive sticky mode only when truly immersive & not in PiP)
    LaunchedEffect(isImmersive, inPipMode, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        runCatching {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isImmersive && !inPipMode) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Always restore orientation, system bars, PiP auto-enter, and brightness override when leaving the player
    DisposableEffect(activity) {
        onDispose {
            runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    activity?.setPictureInPictureParams(
                        PictureInPictureParams.Builder().setAutoEnterEnabled(false).build(),
                    )
                }
            }
            activity?.window?.let { win ->
                runCatching {
                    val attrs = win.attributes
                    attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    win.attributes = attrs
                    WindowCompat.getInsetsController(win, win.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    // Back button: closes dialog -> closes drawer/guide -> exits fullscreen -> minimizes to mini-player (never drops stream!)
    BackHandler(enabled = !inPipMode) {
        when {
            trackDialogMode != null -> trackDialogMode = null
            isTouchLocked -> {
                isTouchLocked = false
                overlayMode = PlayerOverlayMode.CONTROLS
                bumpInteraction()
            }
            overlayMode == PlayerOverlayMode.CHANNEL_DRAWER || overlayMode == PlayerOverlayMode.MINI_GUIDE -> {
                overlayMode = PlayerOverlayMode.CONTROLS
                bumpInteraction()
            }
            isImmersive -> exitFullscreen()
            else -> onMinimizeToMiniPlayer()
        }
    }

    // Auto-hide HUD in immersive mode; resets on every tap/button interaction
    LaunchedEffect(overlayMode, isImmersive, trackDialogMode, channel.id, interactionTick) {
        if (isImmersive && overlayMode == PlayerOverlayMode.CONTROLS && trackDialogMode == null) {
            delay(OfeDesignTokens.AUTO_HIDE_MOBILE_MS)
            overlayMode = PlayerOverlayMode.CLEAN
        }
    }

    // Auto-clear transient gesture HUD toast
    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(1_400)
            gestureHudText = null
        }
    }

    // In Picture-in-Picture: render ONLY pure edge-to-edge video — zero UI chrome!
    if (inPipMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            videoSurface(Modifier.fillMaxSize())
        }
        return
    }

    val now = System.currentTimeMillis()
    val currentProgram = epgPrograms.firstOrNull { now in it.startEpochMs..it.endEpochMs }
    val nextProgram = epgPrograms.firstOrNull { it.startEpochMs >= (currentProgram?.endEpochMs ?: now) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val channelContext = remember(allChannels, zapFilterMode, channel.groupTitle) {
        ChannelNavigator.filterChannels(
            channels = allChannels,
            filterMode = zapFilterMode,
            currentGroup = channel.groupTitle,
            isFavorite = { it.isFavorite },
            groupOf = { it.groupTitle },
            nameOf = { it.name },
            numberOf = { it.channelNumber },
        ).ifEmpty { allChannels }
    }

    // Gesture surface: tap, 3-zone double-tap (seek -10s / play-pause / seek +10s),
    // accumulated brightness/volume drag, center swipe zap, and pinch-to-zoom FIT↔ZOOM.
    val videoGestureModifier = Modifier
        .pointerInput(isTouchLocked, isImmersive) {
            detectTapGestures(
                onTap = {
                    if (isTouchLocked) {
                        overlayMode = if (overlayMode == PlayerOverlayMode.CLEAN) {
                            PlayerOverlayMode.CONTROLS
                        } else {
                            PlayerOverlayMode.CLEAN
                        }
                        bumpInteraction()
                    } else {
                        overlayMode = if (overlayMode == PlayerOverlayMode.CLEAN) {
                            PlayerOverlayMode.CONTROLS
                        } else {
                            PlayerOverlayMode.CLEAN
                        }
                        bumpInteraction()
                    }
                },
                onDoubleTap = { offset ->
                    if (isTouchLocked) return@detectTapGestures
                    val third = size.width / 3f
                    when {
                        offset.x < third -> {
                            onSeekBackward()
                            showTransientHud("↺ -10s")
                        }
                        offset.x > third * 2f -> {
                            onSeekForward()
                            showTransientHud("↻ +10s")
                        }
                        else -> {
                            onTogglePlayPause()
                            showTransientHud(if (playbackState.isPlaying) "Paused" else "Playing")
                        }
                    }
                    bumpInteraction()
                },
            )
        }
        .pointerInput(isTouchLocked, isImmersive) {
            if (!isImmersive || isTouchLocked) return@pointerInput
            var cumulativeScale = 1f
            detectTransformGestures { _, _, zoom, _ ->
                if (zoom != 1f) {
                    cumulativeScale *= zoom
                    if (cumulativeScale > 1.18f) {
                        onSetAspectRatioMode(AspectRatioMode.ZOOM)
                        showTransientHud("Zoom to Fill")
                        cumulativeScale = 1f
                    } else if (cumulativeScale < 0.85f) {
                        onSetAspectRatioMode(AspectRatioMode.FIT)
                        showTransientHud("Original Fit")
                        cumulativeScale = 1f
                    }
                }
            }
        }
        .pointerInput(isTouchLocked, isImmersive) {
            if (isTouchLocked) return@pointerInput
            var zone = 0 // -1 = left (brightness), 0 = center (zap), 1 = right (volume)
            var accumulatedVolumeSteps = 0f
            var accumulatedCenterDrag = 0f
            detectVerticalDragGestures(
                onDragStart = { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    zone = when {
                        offset.x < w * 0.30f -> -1
                        offset.x > w * 0.70f -> 1
                        else -> 0
                    }
                    accumulatedVolumeSteps = 0f
                    accumulatedCenterDrag = 0f
                },
                onDragEnd = {
                    if (zone == 0 && isImmersive && abs(accumulatedCenterDrag) > 110f) {
                        if (accumulatedCenterDrag < 0f) {
                            onZapNext()
                            showTransientHud("Next Channel")
                        } else {
                            onZapPrevious()
                            showTransientHud("Previous Channel")
                        }
                        bumpInteraction()
                    }
                },
                onVerticalDrag = { _, dragAmount ->
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val delta = -dragAmount / h
                    when (zone) {
                        -1 -> {
                            val window = activity?.window ?: return@detectVerticalDragGestures
                            runCatching {
                                val attrs = window.attributes
                                val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                val next = (current + delta * 1.4f).coerceIn(0.05f, 1f)
                                attrs.screenBrightness = next
                                window.attributes = attrs
                                gestureHudText = "Brightness ${(next * 100).toInt()}%"
                            }
                        }
                        1 -> {
                            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                ?: return@detectVerticalDragGestures
                            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            accumulatedVolumeSteps += delta * max * 1.3f
                            val step = accumulatedVolumeSteps.toInt()
                            if (step != 0) {
                                accumulatedVolumeSteps -= step
                                val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val next = (cur + step).coerceIn(0, max)
                                runCatching {
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                    gestureHudText = "Volume ${(next * 100) / max}%"
                                }
                            }
                        }
                        else -> {
                            accumulatedCenterDrag += dragAmount
                        }
                    }
                },
            )
        }

    if (isImmersive) {
        // True edge-to-edge widescreen / fullscreen player with safeDrawing HUD, channel carousel, drawer & mini-guide
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(videoGestureModifier),
        ) {
            videoSurface(Modifier.fillMaxSize())

            if (playbackState.isBuffering) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // Gesture / Aspect / Seek feedback pill
            gestureHudText?.let { hud ->
                Text(
                    text = hud,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 18.dp)
                        .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            // Stream error recovery overlay
            playbackState.errorMessage?.let { error ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(14.dp))
                        .border(1.dp, OfeDesignTokens.BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Stream Unavailable", fontWeight = FontWeight.Bold, color = OfeDesignTokens.DangerSoft)
                    Text(error, color = OfeDesignTokens.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) { Text("Retry") }
                        Button(onClick = onZapNext) { Text("Next") }
                        Button(onClick = { overlayMode = PlayerOverlayMode.CHANNEL_DRAWER }) { Text("Channels") }
                    }
                }
            }

            // Touch-lock unlock pill when screen is locked
            if (isTouchLocked && overlayMode != PlayerOverlayMode.CLEAN) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                        .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(24.dp))
                        .clickable {
                            isTouchLocked = false
                            overlayMode = PlayerOverlayMode.CONTROLS
                            bumpInteraction()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = "Unlock", tint = MaterialTheme.colorScheme.primary)
                    Text("Tap to Unlock", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }

            // Fullscreen floating HUD (safeDrawing padded so notches never cover buttons!)
            AnimatedVisibility(
                visible = !isTouchLocked && overlayMode == PlayerOverlayMode.CONTROLS,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top gradient bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(OfeDesignTokens.ScrimGradientTop, Color.Transparent)))
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            IconButton(onClick = { exitFullscreen() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit Fullscreen", tint = Color.White)
                            }
                            MobileChannelAvatar(channel = channel, accent = MaterialTheme.colorScheme.primary, sizeDp = 36)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${channel.channelNumber}. ${channel.name}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = currentProgram?.let {
                                        "Now: ${it.title} (${timeFormat.format(Date(it.startEpochMs))})"
                                    } ?: channel.groupTitle,
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hasPreviousChannel) {
                                IconButton(onClick = { bumpInteraction(); onRecallLastChannel() }) {
                                    Icon(Icons.Default.History, contentDescription = "Last Channel", tint = Color.White)
                                }
                            }
                            IconButton(onClick = { bumpInteraction(); overlayMode = PlayerOverlayMode.CHANNEL_DRAWER }) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Channels", tint = Color.White)
                            }
                            IconButton(onClick = { bumpInteraction(); overlayMode = PlayerOverlayMode.MINI_GUIDE }) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = "Mini Guide", tint = Color.White)
                            }
                            IconButton(onClick = { bumpInteraction(); onToggleFavorite() }) {
                                Icon(
                                    if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (channel.isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                                )
                            }
                            IconButton(onClick = { bumpInteraction(); onAddToWatchlist() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = "Add to Watchlist",
                                    tint = Color.White,
                                )
                            }
                            IconButton(onClick = { bumpInteraction(); onCastChannel() }) {
                                Icon(Icons.Default.Cast, contentDescription = "Cast", tint = Color.White)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                IconButton(
                                    onClick = {
                                        buildPipParams()?.let { params ->
                                            runCatching { activity?.enterPictureInPictureMode(params) }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                                }
                            }
                            IconButton(onClick = { isTouchLocked = true; overlayMode = PlayerOverlayMode.CLEAN }) {
                                Icon(Icons.Default.LockOpen, contentDescription = "Lock Controls", tint = Color.White)
                            }
                        }
                    }

                    // Center floating transport controls
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { bumpInteraction(); onZapPrevious() },
                            modifier = Modifier.background(OfeDesignTokens.ScrimPill, CircleShape),
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                        }
                        IconButton(
                            onClick = { bumpInteraction(); onSeekBackward(); showTransientHud("↺ -10s") },
                            modifier = Modifier.background(OfeDesignTokens.ScrimPill, CircleShape),
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White)
                        }
                        IconButton(
                            onClick = { bumpInteraction(); onTogglePlayPause() },
                            modifier = Modifier
                                .size(58.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f), CircleShape),
                        ) {
                            Icon(
                                if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = OfeDesignTokens.BgCanvas,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        IconButton(
                            onClick = { bumpInteraction(); onSeekForward(); showTransientHud("↻ +10s") },
                            modifier = Modifier.background(OfeDesignTokens.ScrimPill, CircleShape),
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                        }
                        IconButton(
                            onClick = { bumpInteraction(); onZapNext() },
                            modifier = Modifier.background(OfeDesignTokens.ScrimPill, CircleShape),
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                        }
                    }

                    // Bottom gradient bar: quick neighbour channel strip + controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, OfeDesignTokens.ScrimGradientBottom)))
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (currentProgram != null) {
                            val progress = ((now - currentProgram.startEpochMs).toFloat() /
                                (currentProgram.endEpochMs - currentProgram.startEpochMs).coerceAtLeast(1L))
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = OfeDesignTokens.BgElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                            )
                        }

                        // Quick channel strip for effortless 1-tap switching in widescreen!
                        if (channelContext.size > 1) {
                            val stripState = rememberLazyListState()
                            val activeIdx = channelContext.indexOfFirst { it.id == channel.id }.coerceAtLeast(0)
                            LaunchedEffect(channel.id, overlayMode) {
                                stripState.scrollToItem((activeIdx - 1).coerceAtLeast(0))
                            }
                            LazyRow(
                                state = stripState,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(channelContext, key = { it.id }) { ch ->
                                    val isCurrent = ch.id == channel.id
                                    Row(
                                        modifier = Modifier
                                            .background(
                                                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else OfeDesignTokens.ScrimPill,
                                                RoundedCornerShape(10.dp),
                                            )
                                            .border(
                                                width = if (isCurrent) 1.dp else 0.5.dp,
                                                color = if (isCurrent) MaterialTheme.colorScheme.primary else OfeDesignTokens.BorderSubtle,
                                                shape = RoundedCornerShape(10.dp),
                                            )
                                            .clickable {
                                                bumpInteraction()
                                                onSelectChannel(ch)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        MobileChannelAvatar(channel = ch, accent = MaterialTheme.colorScheme.primary, sizeDp = 22)
                                        Text(
                                            text = "${ch.channelNumber}. ${ch.name}",
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = buildString {
                                    if (playbackState.videoWidth > 0) append("${playbackState.videoWidth}x${playbackState.videoHeight} • ")
                                    if (playbackState.videoFrameRate > 0f) append("${playbackState.videoFrameRate.toInt()}fps • ")
                                    append(playbackState.aspectRatioMode.label)
                                    nextProgram?.let { append(" • Next: ${it.title}") }
                                },
                                color = OfeDesignTokens.TextSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { bumpInteraction(); onToggleRecord() }) {
                                    Icon(
                                        Icons.Default.FiberManualRecord,
                                        contentDescription = "Record",
                                        tint = if (isRecording) OfeDesignTokens.Danger else Color.White,
                                    )
                                }
                                IconButton(onClick = { bumpInteraction(); onCycleSleepTimer() }) {
                                    Icon(
                                        Icons.Default.Bedtime,
                                        contentDescription = "Sleep Timer",
                                        tint = if (playbackState.sleepTimerMinutes != null) MaterialTheme.colorScheme.primary else Color.White,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        bumpInteraction()
                                        onCycleAspectRatio()
                                        showTransientHud("Aspect: ${AspectRatioMode.entries[(playbackState.aspectRatioMode.ordinal + 1) % AspectRatioMode.entries.size].label}")
                                    },
                                ) {
                                    Icon(Icons.Default.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White)
                                }
                                IconButton(onClick = { bumpInteraction(); trackDialogMode = "quality" }) {
                                    Icon(Icons.Default.HighQuality, contentDescription = "Video Quality", tint = Color.White)
                                }
                                IconButton(onClick = { bumpInteraction(); trackDialogMode = "audio" }) {
                                    Icon(Icons.Default.Audiotrack, contentDescription = "Audio", tint = Color.White)
                                }
                                IconButton(onClick = { bumpInteraction(); trackDialogMode = "sub" }) {
                                    Icon(Icons.Default.Subtitles, contentDescription = "Subtitles", tint = Color.White)
                                }
                                IconButton(onClick = { ExternalPlayerLauncher.launch(context, channel) }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External", tint = Color.White)
                                }
                                IconButton(onClick = { exitFullscreen() }) {
                                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Fullscreen", tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Slide-over Channel Drawer (with safeDrawing + imePadding + click-blocking backdrop)
            AnimatedVisibility(
                visible = overlayMode == PlayerOverlayMode.CHANNEL_DRAWER,
                enter = slideInHorizontally { -it } + fadeIn(),
                exit = slideOutHorizontally { -it } + fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Dismiss backdrop
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x66000000))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                overlayMode = PlayerOverlayMode.CONTROLS
                                bumpInteraction()
                            },
                    )
                    MobileQuickChannelDrawer(
                        channels = allChannels,
                        activeChannelId = channel.id,
                        currentGroup = channel.groupTitle,
                        epgByChannel = epgByChannel,
                        filterMode = zapFilterMode,
                        searchQuery = drawerSearch,
                        onFilterChange = onChangeZapFilter,
                        onSearchChange = { drawerSearch = it },
                        onSelectChannel = { selected ->
                            onSelectChannel(selected)
                            overlayMode = PlayerOverlayMode.CONTROLS
                            bumpInteraction()
                        },
                        onClose = {
                            overlayMode = PlayerOverlayMode.CONTROLS
                            bumpInteraction()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .width(340.dp)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .imePadding(),
                    )
                }
            }

            // Slide-up Mini EPG Guide over fullscreen video
            AnimatedVisibility(
                visible = overlayMode == PlayerOverlayMode.MINI_GUIDE,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x66000000))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                overlayMode = PlayerOverlayMode.CONTROLS
                                bumpInteraction()
                            },
                    )
                    MobileMiniGuideSheet(
                        channels = channelContext,
                        activeChannelId = channel.id,
                        epgByChannel = epgByChannel,
                        onSelectChannel = { selected ->
                            onSelectChannel(selected)
                            overlayMode = PlayerOverlayMode.CONTROLS
                            bumpInteraction()
                        },
                        onClose = {
                            overlayMode = PlayerOverlayMode.CONTROLS
                            bumpInteraction()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.68f)
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    )
                }
            }
        }
    } else {
        // Non-immersive Portrait (phone) OR Adaptive Side-by-Side 2-Pane (tablet / foldable / split-screen)
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onMinimizeToMiniPlayer) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minimize Player")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = channel.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = currentProgram?.title ?: channel.groupTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (channel.isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                        IconButton(onClick = onAddToWatchlist) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to Watchlist",
                            )
                        }
                        IconButton(onClick = onCastChannel) {
                            Icon(Icons.Default.Cast, contentDescription = "Cast")
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            IconButton(
                                onClick = {
                                    buildPipParams()?.let { params ->
                                        runCatching { activity?.enterPictureInPictureMode(params) }
                                    }
                                },
                            ) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP")
                            }
                        }
                        IconButton(onClick = onStopAndClose) {
                            Icon(Icons.Default.Close, contentDescription = "Stop Playback")
                        }
                    },
                )
            },
        ) { innerPadding ->
            val videoAndTransport: @Composable (Modifier) -> Unit = { containerMod ->
                Column(modifier = containerMod) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(Color.Black)
                            .then(videoGestureModifier),
                    ) {
                        videoSurface(Modifier.fillMaxSize())

                        if (playbackState.isBuffering) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }

                        gestureHudText?.let { hud ->
                            Text(
                                text = hud,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 12.dp)
                                    .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }

                        playbackState.errorMessage?.let { error ->
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(error, color = OfeDesignTokens.DangerSoft, style = MaterialTheme.typography.bodySmall)
                                Button(onClick = onRetry) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }

                        // Always-accessible one-tap Fullscreen button on the video corner!
                        IconButton(
                            onClick = { enterFullscreen() },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .background(OfeDesignTokens.ScrimPill, CircleShape),
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", tint = Color.White)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(OfeDesignTokens.BgSurface)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onZapPrevious) { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous") }
                        IconButton(onClick = onSeekBackward) { Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s") }
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                            )
                        }
                        IconButton(onClick = onSeekForward) { Icon(Icons.Default.Forward10, contentDescription = "Forward 10s") }
                        IconButton(onClick = onZapNext) { Icon(Icons.Default.SkipNext, contentDescription = "Next") }
                        IconButton(onClick = onToggleRecord) {
                            Icon(
                                Icons.Default.FiberManualRecord,
                                contentDescription = "Record",
                                tint = if (isRecording) OfeDesignTokens.Danger else Color.White,
                            )
                        }
                        IconButton(onClick = onCycleAspectRatio) { Icon(Icons.Default.AspectRatio, contentDescription = "Aspect") }
                        IconButton(onClick = { trackDialogMode = "quality" }) { Icon(Icons.Default.HighQuality, contentDescription = "Video Quality") }
                        IconButton(onClick = { trackDialogMode = "audio" }) { Icon(Icons.Default.Audiotrack, contentDescription = "Audio") }
                        IconButton(onClick = { trackDialogMode = "sub" }) { Icon(Icons.Default.Subtitles, contentDescription = "Subtitles") }
                    }
                }
            }

            val detailsAndChannels: @Composable (Modifier) -> Unit = { containerMod ->
                Column(
                    modifier = containerMod.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MobileChannelAvatar(channel = channel, accent = MaterialTheme.colorScheme.primary, sizeDp = 40)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${channel.channelNumber}. ${channel.name}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(channel.groupTitle)
                                    if (playbackState.videoWidth > 0 && playbackState.videoHeight > 0) {
                                        append(" • ${playbackState.videoWidth}x${playbackState.videoHeight}")
                                    }
                                    if (playbackState.videoFrameRate > 0f) {
                                        append(" • ${playbackState.videoFrameRate.toInt()} fps")
                                    }
                                    append(" • ${playbackState.aspectRatioMode.label}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = { ExternalPlayerLauncher.launch(context, channel) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External Player")
                        }
                    }

                    currentProgram?.let { program ->
                        val progress = ((now - program.startEpochMs).toFloat() /
                            (program.endEpochMs - program.startEpochMs).coerceAtLeast(1L))
                            .coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Now: ${program.title} (${timeFormat.format(Date(program.startEpochMs))} - ${timeFormat.format(Date(program.endEpochMs))})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = OfeDesignTokens.BgElevated,
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                            )
                            nextProgram?.let { next ->
                                Text(
                                    text = "Next: ${next.title} (${timeFormat.format(Date(next.startEpochMs))})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OfeDesignTokens.TextMuted,
                                )
                            }
                        }
                    }

                    // Filter chips + Searchable Quick Switch (no 40-channel cap!)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChannelFilterMode.entries.forEach { mode ->
                            FilterChip(
                                selected = zapFilterMode == mode,
                                onClick = { onChangeZapFilter(mode) },
                                label = {
                                    Text(if (mode == ChannelFilterMode.GROUP) channel.groupTitle.take(12) else mode.label)
                                },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = drawerSearch,
                        onValueChange = { drawerSearch = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Quick search channels...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val quickList = remember(allChannels, zapFilterMode, channel.groupTitle, drawerSearch) {
                        ChannelNavigator.filterChannels(
                            channels = allChannels,
                            filterMode = zapFilterMode,
                            currentGroup = channel.groupTitle,
                            query = drawerSearch,
                            isFavorite = { it.isFavorite },
                            groupOf = { it.groupTitle },
                            nameOf = { it.name },
                            numberOf = { it.channelNumber },
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(quickList, key = { it.id }) { ch ->
                            val isCurrent = ch.id == channel.id
                            val chProg = ch.epgChannelId
                                ?.let { epgByChannel[it] }
                                ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else OfeDesignTokens.BgSurface,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { onSelectChannel(ch) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MobileChannelAvatar(channel = ch, accent = MaterialTheme.colorScheme.primary, sizeDp = 30)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${ch.channelNumber}. ${ch.name}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else OfeDesignTokens.TextPrimary,
                                    )
                                    Text(
                                        text = chProg?.title ?: ch.groupTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OfeDesignTokens.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (ch.isFavorite) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isExpandedWidth) {
                // Tablet / Foldable / Landscape Wide: Side-by-side 2-pane player & channel browser!
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    videoAndTransport(
                        Modifier
                            .weight(0.62f)
                            .fillMaxHeight(),
                    )
                    detailsAndChannels(
                        Modifier
                            .weight(0.38f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                // Phone Portrait
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    videoAndTransport(Modifier.fillMaxWidth())
                    detailsAndChannels(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    if (trackDialogMode != null) {
        AlertDialog(
            onDismissRequest = { trackDialogMode = null },
            title = {
                Text(
                    when (trackDialogMode) {
                        "quality" -> "Video Quality & Data Saver"
                        "audio" -> "Audio Tracks"
                        else -> "Subtitles"
                    },
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (trackDialogMode) {
                        "quality" -> {
                            Text(
                                text = "Max Quality (applies to all channels)",
                                style = MaterialTheme.typography.labelMedium,
                                color = OfeDesignTokens.TextMuted,
                            )
                            VideoQualityCap.entries.forEach { cap ->
                                val isSelected = !playbackState.isManualVideoQuality && playbackState.videoQualityCap == cap
                                Text(
                                    text = if (isSelected) "✓ ${cap.label}" else cap.label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else OfeDesignTokens.TextPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectVideoQualityCap(cap)
                                            trackDialogMode = null
                                        }
                                        .padding(vertical = 6.dp),
                                )
                            }
                            if (playbackState.videoTracks.size > 1) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Available Stream Qualities",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OfeDesignTokens.TextMuted,
                                )
                                playbackState.videoTracks.forEach { track ->
                                    val isSelected = playbackState.isManualVideoQuality && track.isSelected
                                    Text(
                                        text = if (isSelected) "✓ ${track.label}" else track.label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectVideoTrack(track)
                                                trackDialogMode = null
                                            }
                                            .padding(vertical = 6.dp),
                                    )
                                }
                            } else {
                                Text(
                                    text = "This channel provides a single fixed video quality. Use Anti-Stutter buffer in Settings for slow connections.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OfeDesignTokens.TextMuted,
                                )
                            }
                        }
                        "audio" -> {
                            if (playbackState.audioTracks.isEmpty()) {
                                Text("No alternate audio tracks detected.")
                            } else {
                                playbackState.audioTracks.forEach { track ->
                                    Text(
                                        text = if (track.isSelected) "✓ ${track.label}" else track.label,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectAudio(track)
                                                trackDialogMode = null
                                            }
                                            .padding(vertical = 8.dp),
                                    )
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = "Off",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectSubtitle(null)
                                        trackDialogMode = null
                                    }
                                    .padding(vertical = 8.dp),
                            )
                            playbackState.subtitleTracks.forEach { track ->
                                Text(
                                    text = if (track.isSelected) "✓ ${track.label}" else track.label,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectSubtitle(track)
                                            trackDialogMode = null
                                        }
                                        .padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackDialogMode = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun MobileQuickChannelDrawer(
    channels: List<Channel>,
    activeChannelId: Long,
    currentGroup: String,
    epgByChannel: Map<String, List<EpgProgram>>,
    filterMode: ChannelFilterMode,
    searchQuery: String,
    onFilterChange: (ChannelFilterMode) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = System.currentTimeMillis()
    val filtered = remember(channels, filterMode, currentGroup, searchQuery) {
        ChannelNavigator.filterChannels(
            channels = channels,
            filterMode = filterMode,
            currentGroup = currentGroup,
            query = searchQuery,
            isFavorite = { it.isFavorite },
            groupOf = { it.groupTitle },
            nameOf = { it.name },
            numberOf = { it.channelNumber },
        )
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeChannelId, filterMode) {
        val idx = filtered.indexOfFirst { it.id == activeChannelId }
        if (idx >= 0) {
            listState.scrollToItem((idx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .background(OfeDesignTokens.ScrimHeavy)
            .border(1.dp, OfeDesignTokens.BorderSubtle)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { /* absorb clicks so video behind does not toggle HUD */ }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Channels (${filtered.size})", fontWeight = FontWeight.Bold, color = Color.White)
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search station...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChannelFilterMode.entries.forEach { mode ->
                FilterChip(
                    selected = filterMode == mode,
                    onClick = { onFilterChange(mode) },
                    label = { Text(if (mode == ChannelFilterMode.GROUP) currentGroup.take(10) else mode.label) },
                )
            }
        }
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(filtered, key = { it.id }) { ch ->
                val isCurrent = ch.id == activeChannelId
                val prog = ch.epgChannelId
                    ?.let { epgByChannel[it] }
                    ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else OfeDesignTokens.BgSurface,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelectChannel(ch) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MobileChannelAvatar(channel = ch, accent = MaterialTheme.colorScheme.primary, sizeDp = 28)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${ch.channelNumber}. ${ch.name}",
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = prog?.title ?: ch.groupTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = OfeDesignTokens.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (ch.isFavorite) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileMiniGuideSheet(
    channels: List<Channel>,
    activeChannelId: Long,
    epgByChannel: Map<String, List<EpgProgram>>,
    onSelectChannel: (Channel) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = System.currentTimeMillis()
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(
        modifier = modifier
            .background(OfeDesignTokens.ScrimHeavy, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .border(1.dp, OfeDesignTokens.BorderSubtle, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Now & Next Guide", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Guide", tint = Color.White)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(channels, key = { it.id }) { ch ->
                val progs = ch.epgChannelId?.let { epgByChannel[it] }.orEmpty()
                val current = progs.firstOrNull { now in it.startEpochMs..it.endEpochMs }
                val next = progs.firstOrNull { it.startEpochMs >= (current?.endEpochMs ?: now) }
                val isCurrent = ch.id == activeChannelId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else OfeDesignTokens.BgSurface,
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectChannel(ch) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MobileChannelAvatar(channel = ch, accent = MaterialTheme.colorScheme.primary, sizeDp = 34)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${ch.channelNumber}. ${ch.name}",
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = current?.let { "Now: ${it.title} (${timeFormat.format(Date(it.startEpochMs))})" }
                                ?: ch.groupTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = OfeDesignTokens.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        next?.let {
                            Text(
                                text = "Next: ${it.title} (${timeFormat.format(Date(it.startEpochMs))})",
                                style = MaterialTheme.typography.labelSmall,
                                color = OfeDesignTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MobileChannelAvatar(channel: Channel, accent: Color, sizeDp: Int) {
    if (!channel.logoUrl.isNullOrBlank()) {
        AsyncImage(
            model = channel.logoUrl,
            contentDescription = channel.name,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(OfeDesignTokens.BgElevated),
        )
    } else {
        val initials = channel.name
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "TV" }
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                color = accent,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun computeSafePipAspectRatio(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) return Rational(16, 9)
    val ratio = width.toFloat() / height.toFloat()
    // Android enforces PiP aspect ratio within [0.41841, 2.39]
    return when {
        ratio < 0.42f -> Rational(42, 100)
        ratio > 2.39f -> Rational(239, 100)
        else -> Rational(width, height)
    }
}

private fun createPipAction(
    context: Context,
    action: String,
    iconRes: Int,
    title: String,
    requestCode: Int,
): RemoteAction {
    val intent = Intent(action).setPackage(context.packageName)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return RemoteAction(
        AndroidIcon.createWithResource(context, iconRes),
        title,
        title,
        pendingIntent,
    )
}
