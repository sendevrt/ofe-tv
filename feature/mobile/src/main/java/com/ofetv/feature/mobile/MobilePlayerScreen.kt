package com.ofetv.feature.mobile

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.player.ExternalPlayerLauncher
import com.ofetv.core.player.OfeVideoSurface
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.TrackOption
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobilePlayerScreen(
    channel: Channel,
    allChannels: List<Channel>,
    exoPlayer: ExoPlayer?,
    playbackState: PlaybackUiState,
    epgPrograms: List<EpgProgram>,
    isRecording: Boolean,
    onSelectChannel: (Channel) -> Unit,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onToggleRecord: () -> Unit,
    onCastChannel: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var isFullscreenLocked by remember { mutableStateOf(false) }
    val isImmersive = isFullscreenLocked || isLandscape

    var showControls by remember { mutableStateOf(true) }
    var showChannelDrawer by remember { mutableStateOf(false) }
    var drawerFilter by remember { mutableStateOf("All") }
    var drawerSearch by remember { mutableStateOf("") }
    var trackDialogMode by remember { mutableStateOf<String?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    val now = System.currentTimeMillis()
    val currentProgram = epgPrograms.firstOrNull { now in it.startEpochMs..it.endEpochMs }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun setFullscreen(enable: Boolean) {
        isFullscreenLocked = enable
        activity?.requestedOrientation = if (enable) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler(enabled = true) {
        when {
            trackDialogMode != null -> trackDialogMode = null
            showChannelDrawer -> showChannelDrawer = false
            isFullscreenLocked -> setFullscreen(false)
            else -> onClose()
        }
    }

    // Manage system bars (immersive sticky mode in fullscreen/landscape)
    LaunchedEffect(isImmersive, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isImmersive) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Always restore orientation and system bars when exiting the player
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, win.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Auto-hide controls after 4.5s in immersive mode
    LaunchedEffect(showControls, isImmersive, showChannelDrawer, trackDialogMode, channel.id) {
        if (isImmersive && showControls && !showChannelDrawer && trackDialogMode == null) {
            delay(4_500)
            showControls = false
        }
    }

    val videoGestureModifier = Modifier
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { showControls = !showControls },
                onDoubleTap = { onTogglePlayPause() },
            )
        }
        .pointerInput(Unit) {
            var isLeftSide = true
            detectVerticalDragGestures(
                onDragStart = { offset -> isLeftSide = offset.x < size.width / 2f },
                onDragEnd = { gestureHudText = null },
                onDragCancel = { gestureHudText = null },
                onVerticalDrag = { _, dragAmount ->
                    val delta = -dragAmount / size.height.coerceAtLeast(1)
                    if (isLeftSide) {
                        val window = activity?.window
                        if (window != null) {
                            val attrs = window.attributes
                            val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                            val next = (current + delta).coerceIn(0.05f, 1f)
                            attrs.screenBrightness = next
                            window.attributes = attrs
                            gestureHudText = "Brightness ${(next * 100).toInt()}%"
                        }
                    } else {
                        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        if (audio != null) {
                            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                            val step = if (delta > 0.03f) 1 else if (delta < -0.03f) -1 else 0
                            if (step != 0) {
                                val next = (cur + step).coerceIn(0, max)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                gestureHudText = "Volume ${(next * 100) / max}%"
                            }
                        }
                    }
                },
            )
        }

    if (isImmersive) {
        // True edge-to-edge widescreen / fullscreen player with floating HUD & slide-over channel drawer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(videoGestureModifier),
        ) {
            OfeVideoSurface(
                player = exoPlayer,
                aspectRatioMode = playbackState.aspectRatioMode,
                modifier = Modifier.fillMaxSize(),
            )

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
                        .padding(top = 20.dp)
                        .background(Color(0xCC0F172A), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            playbackState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = Color(0xFFF87171),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color(0xCC0F172A), RoundedCornerShape(8.dp))
                        .padding(14.dp),
                )
            }

            if (showControls) {
                // Top floating gradient bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xE6020617), Color.Transparent)))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = {
                            if (isFullscreenLocked) setFullscreen(false) else onClose()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column(modifier = Modifier.padding(start = 4.dp)) {
                            Text(
                                text = "${channel.channelNumber}. ${channel.name}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = currentProgram?.title ?: channel.groupTitle,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showChannelDrawer = !showChannelDrawer }) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Channels", tint = Color.White)
                        }
                        IconButton(onClick = onCastChannel) {
                            Icon(Icons.Default.Cast, contentDescription = "Cast", tint = Color.White)
                        }
                        IconButton(onClick = { ExternalPlayerLauncher.launch(context, channel) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External", tint = Color.White)
                        }
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (channel.isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            IconButton(
                                onClick = {
                                    activity?.enterPictureInPictureMode(
                                        PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build(),
                                    )
                                },
                            ) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                            }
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
                        onClick = onZapPrevious,
                        modifier = Modifier.background(Color(0x880B1120), CircleShape),
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                    }
                    IconButton(
                        onClick = onSeekBackward,
                        modifier = Modifier.background(Color(0x880B1120), CircleShape),
                    ) {
                        Icon(Icons.Default.Replay10, contentDescription = "Rewind", tint = Color.White)
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f), CircleShape),
                    ) {
                        Icon(
                            if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color(0xFF0B1120),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        onClick = onSeekForward,
                        modifier = Modifier.background(Color(0x880B1120), CircleShape),
                    ) {
                        Icon(Icons.Default.Forward10, contentDescription = "Forward", tint = Color.White)
                    }
                    IconButton(
                        onClick = onZapNext,
                        modifier = Modifier.background(Color(0x880B1120), CircleShape),
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                    }
                }

                // Bottom floating gradient bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6020617))))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = buildString {
                            if (playbackState.videoWidth > 0) append("${playbackState.videoWidth}x${playbackState.videoHeight} • ")
                            if (playbackState.videoFrameRate > 0f) append("${playbackState.videoFrameRate.toInt()}fps • ")
                            append(playbackState.aspectRatioMode.label)
                        },
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.labelMedium,
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleRecord) {
                            Icon(
                                Icons.Default.FiberManualRecord,
                                contentDescription = "Record",
                                tint = if (isRecording) Color(0xFFEF4444) else Color.White,
                            )
                        }
                        IconButton(onClick = onCycleSleepTimer) {
                            Icon(
                                Icons.Default.Bedtime,
                                contentDescription = "Sleep Timer",
                                tint = if (playbackState.sleepTimerMinutes != null) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                        IconButton(onClick = onCycleAspectRatio) {
                            Icon(Icons.Default.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White)
                        }
                        IconButton(onClick = { trackDialogMode = "audio" }) {
                            Icon(Icons.Default.Audiotrack, contentDescription = "Audio", tint = Color.White)
                        }
                        IconButton(onClick = { trackDialogMode = "sub" }) {
                            Icon(Icons.Default.Subtitles, contentDescription = "Subtitles", tint = Color.White)
                        }
                        IconButton(onClick = { setFullscreen(false) }) {
                            Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Fullscreen", tint = Color.White)
                        }
                    }
                }
            }

            // Slide-over quick channel / favorites / search drawer over fullscreen video
            if (showChannelDrawer) {
                MobileQuickChannelDrawer(
                    channels = allChannels,
                    activeChannelId = channel.id,
                    currentGroup = channel.groupTitle,
                    filterMode = drawerFilter,
                    searchQuery = drawerSearch,
                    onFilterChange = { drawerFilter = it },
                    onSearchChange = { drawerSearch = it },
                    onSelectChannel = { selected ->
                        onSelectChannel(selected)
                        showChannelDrawer = false
                    },
                    onClose = { showChannelDrawer = false },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(320.dp),
                )
            }
        }
    } else {
        // Clean Portrait Mode with one-tap Fullscreen button right on the video
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Text(text = channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    actions = {
                        IconButton(onClick = onCastChannel) {
                            Icon(Icons.Default.Cast, contentDescription = "Cast")
                        }
                        IconButton(onClick = { ExternalPlayerLauncher.launch(context, channel) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External")
                        }
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (channel.isFavorite) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            IconButton(
                                onClick = {
                                    activity?.enterPictureInPictureMode(
                                        PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build(),
                                    )
                                },
                            ) {
                                Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP")
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                        .then(videoGestureModifier),
                ) {
                    OfeVideoSurface(
                        player = exoPlayer,
                        aspectRatioMode = playbackState.aspectRatioMode,
                        modifier = Modifier.fillMaxSize(),
                    )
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
                                .background(Color(0xCC0F172A), RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    // One-tap Fullscreen button always accessible on bottom-right of portrait player
                    IconButton(
                        onClick = { setFullscreen(true) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color(0xAA0B1120), CircleShape),
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", tint = Color.White)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onZapPrevious) { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous") }
                    IconButton(onClick = onSeekBackward) { Icon(Icons.Default.Replay10, contentDescription = "Rewind") }
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                        )
                    }
                    IconButton(onClick = onSeekForward) { Icon(Icons.Default.Forward10, contentDescription = "Forward") }
                    IconButton(onClick = onZapNext) { Icon(Icons.Default.SkipNext, contentDescription = "Next") }
                    IconButton(onClick = onToggleRecord) {
                        Icon(
                            Icons.Default.FiberManualRecord,
                            contentDescription = "Record",
                            tint = if (isRecording) Color(0xFFEF4444) else Color.White,
                        )
                    }
                    IconButton(onClick = onCycleAspectRatio) { Icon(Icons.Default.AspectRatio, contentDescription = "Aspect") }
                    IconButton(onClick = { trackDialogMode = "audio" }) { Icon(Icons.Default.Audiotrack, contentDescription = "Audio") }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${channel.channelNumber}. ${channel.name}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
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

                    currentProgram?.let { program ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Now: ${program.title} (${timeFormat.format(Date(program.startEpochMs))} - ${timeFormat.format(Date(program.endEpochMs))})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        program.description?.let { desc ->
                            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1), maxLines = 3)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Quick Switch", style = MaterialTheme.typography.labelLarge, color = Color(0xFF94A3B8))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(allChannels.take(40), key = { it.id }) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (ch.id == channel.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color(0xFF0F172A),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { onSelectChannel(ch) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${ch.channelNumber}. ${ch.name}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (ch.id == channel.id) FontWeight.Bold else FontWeight.Normal,
                                )
                                Text(ch.groupTitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }
        }
    }

    if (trackDialogMode != null) {
        AlertDialog(
            onDismissRequest = { trackDialogMode = null },
            title = { Text(if (trackDialogMode == "audio") "Audio Tracks" else "Subtitles") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trackDialogMode == "audio") {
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
                    } else {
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
    filterMode: String,
    searchQuery: String,
    onFilterChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = channels.filter { ch ->
        val matchesTab = when (filterMode) {
            "Favorites" -> ch.isFavorite
            "Group" -> ch.groupTitle == currentGroup
            else -> true
        }
        val matchesSearch = searchQuery.isBlank() ||
            ch.name.contains(searchQuery, ignoreCase = true) ||
            ch.groupTitle.contains(searchQuery, ignoreCase = true)
        matchesTab && matchesSearch
    }

    Column(
        modifier = modifier
            .background(Color(0xEB0B1120))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Channels", fontWeight = FontWeight.Bold, color = Color.White)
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
            listOf("All", "Favorites", "Group").forEach { tab ->
                FilterChip(
                    selected = filterMode == tab,
                    onClick = { onFilterChange(tab) },
                    label = { Text(if (tab == "Group") currentGroup.take(10) else tab) },
                )
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered.take(120), key = { it.id }) { ch ->
                val isCurrent = ch.id == activeChannelId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color(0xFF0F172A),
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelectChannel(ch) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${ch.channelNumber}. ${ch.name}",
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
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
