package com.ofetv.desktop.ui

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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WidthFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ofetv.desktop.data.DesktopBufferProfile
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopVideoQualityCap
import com.ofetv.desktop.data.DesktopPlaylistFetcher
import com.ofetv.desktop.player.DesktopVideoCanvas
import com.ofetv.desktop.player.DesktopVlcSupport
import kotlinx.coroutines.delay
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BlankPointerIcon: PointerIcon by lazy {
    val blankImg = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
    val cursor = Toolkit.getDefaultToolkit().createCustomCursor(blankImg, Point(0, 0), "blank")
    PointerIcon(cursor)
}

/**
 * Unified pure-Compose video player host used across Inline, Theatre, and Fullscreen modes.
 * Because video renders onto a Skia Canvas (no SwingPanel), overlays, pointer hover/wheel,
 * double-click fullscreen, channel search drawer, and mini-guide all work natively above the video.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopPlayerHost(
    appState: DesktopAppState,
    channel: DesktopChannel,
    modifier: Modifier = Modifier,
) {
    val playbackState by appState.playerController.state.collectAsState()
    val accent = appState.accentColor
    val isFav = channel.streamUrl in appState.favoriteUrls
    val isChannelRecording = appState.activeRecordingChannelId == channel.id

    var isPointerOverControls by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val offsetMs = appState.store.preferences.epgTimeOffsetHours * 3_600_000L
    val (currentProg, nextProg) = appState.currentAndNextProgram(channel, now)
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // Auto-hide HUD after 3s of pointer/keyboard inactivity; never hide while hovering controls or drawer/guide open
    LaunchedEffect(
        appState.overlayMode,
        appState.hudInteractionTick,
        isPointerOverControls,
        channel.id,
        appState.isFullscreen,
        appState.isTheatreMode,
    ) {
        if (appState.overlayMode == DesktopOverlayMode.CONTROLS && !isPointerOverControls) {
            delay(3_200)
            appState.overlayMode = DesktopOverlayMode.CLEAN
        }
    }

    val hideCursor = appState.isFullscreen && appState.overlayMode == DesktopOverlayMode.CLEAN

    Box(
        modifier = modifier
            .background(Color.Black)
            .pointerHoverIcon(if (hideCursor) BlankPointerIcon else PointerIcon.Default)
            .onPointerEvent(PointerEventType.Move) {
                appState.revealHud()
            },
    ) {
        // Pure-Compose video canvas — never occludes Compose overlays!
        DesktopVideoCanvas(
            controller = appState.playerController,
            streamUrl = channel.streamUrl,
            modifier = Modifier
                .fillMaxSize()
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    // Never hijack scroll when a list overlay (Channel Drawer / Mini-Guide) is open or event was consumed.
                    if (appState.overlayMode.suspendsAutoHide || event.changes.any { it.isConsumed }) {
                        return@onPointerEvent
                    }
                    val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (scrollY != 0f) {
                        if (event.keyboardModifiers.isShiftPressed) {
                            appState.zapChannel(if (scrollY > 0f) 1 else -1)
                        } else {
                            val delta = if (scrollY < 0f) 5 else -5
                            appState.playerController.adjustVolume(delta)
                            appState.showToast("Volume ${appState.playerController.state.value.volumePercent}%")
                        }
                        appState.revealHud()
                    }
                }
                .pointerInput(appState.overlayMode, appState.isFullscreen) {
                    detectTapGestures(
                        onTap = {
                            if (appState.overlayMode == DesktopOverlayMode.CHANNEL_DRAWER ||
                                appState.overlayMode == DesktopOverlayMode.MINI_GUIDE
                            ) {
                                appState.overlayMode = DesktopOverlayMode.CONTROLS
                            } else if (appState.overlayMode == DesktopOverlayMode.CONTROLS) {
                                appState.overlayMode = DesktopOverlayMode.CLEAN
                            } else {
                                appState.revealHud()
                            }
                        },
                        onDoubleTap = {
                            appState.isFullscreen = !appState.isFullscreen
                            appState.revealHud()
                        },
                    )
                },
        )

        // Buffering spinner
        if (playbackState.isBuffering) {
            CircularProgressIndicator(
                color = accent,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Active TV Cast status banner
        appState.activeCastDevice?.let { castDev ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(DesktopDesignTokens.ScrimHeavy, RoundedCornerShape(14.dp))
                    .border(1.dp, accent, RoundedCornerShape(14.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.CastConnected, contentDescription = null, tint = accent, modifier = Modifier.size(36.dp))
                Text("Casting to ${castDev.name}", fontWeight = FontWeight.Bold, color = DesktopDesignTokens.TextPrimary)
                Text("${channel.name} • ${castDev.protocol.label}", color = DesktopDesignTokens.TextMuted)
                Button(onClick = { appState.stopCasting() }) {
                    Text("Stop Casting (Play Here)")
                }
            }
        }

        // Stream error card with Retry / Next / External recovery
        playbackState.errorMessage?.let { error ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(DesktopDesignTokens.ScrimHeavy, RoundedCornerShape(14.dp))
                    .border(1.dp, DesktopDesignTokens.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Stream Unavailable", fontWeight = FontWeight.Bold, color = DesktopDesignTokens.DangerSoft)
                Text(error, color = DesktopDesignTokens.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { appState.playerController.retry() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }
                    Button(onClick = { appState.zapChannel(1) }) { Text("Next Channel") }
                    Button(onClick = { DesktopVlcSupport.openExternally(channel.streamUrl) }) {
                        Text("Open Externally")
                    }
                }
            }
        }

        // Direct Number-Entry OSD
        if (appState.numberTuneDigits.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(24.dp)
                    .background(DesktopDesignTokens.ScrimHeavy, RoundedCornerShape(12.dp))
                    .border(2.dp, accent, RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "CH ${appState.numberTuneDigits}",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
        }

        // Transient Toast (Volume / Aspect / Favorite)
        AnimatedVisibility(
            visible = appState.transientToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp),
        ) {
            Box(
                modifier = Modifier
                    .background(DesktopDesignTokens.ScrimHeavy, RoundedCornerShape(20.dp))
                    .border(1.dp, DesktopDesignTokens.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 7.dp),
            ) {
                Text(
                    text = appState.transientToast.orEmpty(),
                    color = DesktopDesignTokens.TextPrimary,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        // Floating Top & Bottom HUD Controls (rendered ABOVE video cleanly!)
        AnimatedVisibility(
            visible = appState.overlayMode == DesktopOverlayMode.CONTROLS,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(DesktopDesignTokens.ScrimTop, Color.Transparent)))
                        .onPointerEvent(PointerEventType.Enter) { isPointerOverControls = true }
                        .onPointerEvent(PointerEventType.Exit) { isPointerOverControls = false }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        DesktopChannelAvatar(channel = channel, accent = accent, sizeDp = 42)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${channel.channelNumber}. ${channel.name}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = DesktopDesignTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = currentProg?.let {
                                    "Now: ${it.title} (${timeFormat.format(Date(it.startEpochMs + offsetMs))}–${timeFormat.format(Date(it.endEpochMs + offsetMs))})" +
                                        (nextProg?.let { n -> "  •  Next: ${n.title}" } ?: "")
                                } ?: channel.groupTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = {
                            appState.overlayMode = DesktopOverlayMode.CHANNEL_DRAWER
                            appState.bumpHud()
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Channels")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Channels & Favorites (L)")
                        }
                        IconButton(onClick = {
                            appState.overlayMode = DesktopOverlayMode.MINI_GUIDE
                            appState.bumpHud()
                        }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "TV Guide (G)", tint = Color.White)
                        }
                        IconButton(onClick = { appState.toggleFavorite(channel); appState.bumpHud() }) {
                            Icon(
                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite (B)",
                                tint = if (isFav) accent else Color.White,
                            )
                        }
                        IconButton(onClick = { appState.watchlistPickerChannel = channel; appState.bumpHud() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to Watchlist",
                                tint = Color.White,
                            )
                        }
                        IconButton(onClick = { appState.showQualityDialog = true; appState.bumpHud() }) {
                            Icon(
                                Icons.Default.HighQuality,
                                contentDescription = "Video Quality & Buffer",
                                tint = if (appState.store.preferences.videoQualityCap != DesktopVideoQualityCap.AUTO) accent else Color.White,
                            )
                        }
                        if (!appState.isFullscreen) {
                            IconButton(onClick = { appState.isTheatreMode = !appState.isTheatreMode; appState.bumpHud() }) {
                                Icon(
                                    Icons.Default.WidthFull,
                                    contentDescription = "Theatre Mode (T)",
                                    tint = if (appState.isTheatreMode) accent else Color.White,
                                )
                            }
                        }
                        Button(onClick = {
                            appState.isFullscreen = !appState.isFullscreen
                            appState.bumpHud()
                        }) {
                            Icon(
                                if (appState.isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = "Toggle Fullscreen",
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (appState.isFullscreen) "Exit (Esc)" else "Fullscreen (F)")
                        }
                        if (!appState.isFullscreen) {
                            IconButton(onClick = { appState.closePlayer() }) {
                                Icon(Icons.Default.Close, contentDescription = "Close Player", tint = Color.White)
                            }
                        }
                    }
                }

                // Bottom bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, DesktopDesignTokens.ScrimBottom)))
                        .onPointerEvent(PointerEventType.Enter) { isPointerOverControls = true }
                        .onPointerEvent(PointerEventType.Exit) { isPointerOverControls = false }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (currentProg != null) {
                        val start = currentProg.startEpochMs + offsetMs
                        val end = currentProg.endEpochMs + offsetMs
                        val progress = ((now - start).toFloat() / (end - start).coerceAtLeast(1L)).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            color = accent,
                            trackColor = DesktopDesignTokens.BgElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { appState.zapChannel(-1); appState.bumpHud() },
                                modifier = Modifier.background(DesktopDesignTokens.ScrimPill, CircleShape),
                            ) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Channel", tint = Color.White)
                            }
                            IconButton(
                                onClick = { appState.playerController.togglePlayPause(); appState.bumpHud() },
                                modifier = Modifier.background(accent, CircleShape),
                            ) {
                                Icon(
                                    if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause (Space)",
                                    tint = DesktopDesignTokens.BgCanvas,
                                )
                            }
                            IconButton(
                                onClick = { appState.zapChannel(1); appState.bumpHud() },
                                modifier = Modifier.background(DesktopDesignTokens.ScrimPill, CircleShape),
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next Channel", tint = Color.White)
                            }
                            if (appState.previousChannel != null) {
                                IconButton(onClick = { appState.recallLastChannel(); appState.bumpHud() }) {
                                    Icon(Icons.Default.History, contentDescription = "Last Channel (Backspace)", tint = Color.White)
                                }
                            }
                            Text(
                                text = buildString {
                                    if (playbackState.videoWidth > 0) append("${playbackState.videoWidth}x${playbackState.videoHeight} • ")
                                    append(playbackState.aspectMode.label)
                                    append(" • Double-click: Fullscreen")
                                },
                                color = DesktopDesignTokens.TextMuted,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { appState.playerController.toggleMute(); appState.bumpHud() }) {
                                Icon(
                                    if (playbackState.isMuted || playbackState.volumePercent == 0) {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    contentDescription = "Mute (M)",
                                    tint = Color.White,
                                )
                            }
                            Slider(
                                value = playbackState.volumePercent.toFloat(),
                                onValueChange = {
                                    appState.playerController.setVolume(it.toInt())
                                    appState.bumpHud()
                                },
                                valueRange = 0f..100f,
                                modifier = Modifier.width(120.dp),
                            )
                            IconButton(onClick = {
                                val next = appState.playerController.cycleAspectMode()
                                appState.showToast("Aspect Ratio: ${next.label}")
                                appState.bumpHud()
                            }) {
                                Icon(Icons.Default.AspectRatio, contentDescription = "Aspect Ratio (A)", tint = Color.White)
                            }
                            IconButton(onClick = { appState.toggleRecord(channel); appState.bumpHud() }) {
                                Icon(
                                    Icons.Default.FiberManualRecord,
                                    contentDescription = "Record",
                                    tint = if (isChannelRecording) DesktopDesignTokens.Danger else Color.White,
                                )
                            }
                            IconButton(onClick = { appState.openCastDialog(); appState.bumpHud() }) {
                                Icon(
                                    if (appState.activeCastDevice != null) Icons.Default.CastConnected else Icons.Default.Cast,
                                    contentDescription = "Cast to TV",
                                    tint = if (appState.activeCastDevice != null) accent else Color.White,
                                )
                            }
                            IconButton(onClick = { DesktopVlcSupport.openExternally(channel.streamUrl) }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = "Open in External Player",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Slide-over Quick Channel, Search & Favorites Drawer (keyboard navigable + auto-focused search!)
        AnimatedVisibility(
            visible = appState.overlayMode == DesktopOverlayMode.CHANNEL_DRAWER,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x55000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            appState.overlayMode = DesktopOverlayMode.CONTROLS
                            appState.bumpHud()
                        },
                )
                DesktopQuickChannelDrawer(
                    appState = appState,
                    activeChannel = channel,
                    onClose = {
                        appState.overlayMode = DesktopOverlayMode.CONTROLS
                        appState.bumpHud()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(400.dp),
                )
            }
        }

        // Slide-up Mini EPG Guide over live video
        AnimatedVisibility(
            visible = appState.overlayMode == DesktopOverlayMode.MINI_GUIDE,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x55000000))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            appState.overlayMode = DesktopOverlayMode.CONTROLS
                            appState.bumpHud()
                        },
                )
                DesktopMiniGuideOverlay(
                    appState = appState,
                    activeChannel = channel,
                    onClose = {
                        appState.overlayMode = DesktopOverlayMode.CONTROLS
                        appState.bumpHud()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.65f),
                )
            }
        }

        if (appState.showCastDialog) {
            DesktopCastPickerDialog(
                appState = appState,
                onDismiss = { appState.showCastDialog = false },
            )
        }

        if (appState.showQualityDialog) {
            @OptIn(ExperimentalLayoutApi::class)
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { appState.showQualityDialog = false },
                title = { Text("Video Quality & Slow Network") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Max Video Quality (for adaptive streams)",
                            style = MaterialTheme.typography.labelMedium,
                            color = DesktopDesignTokens.TextMuted,
                        )
                        DesktopVideoQualityCap.entries.forEach { cap ->
                            val selected = appState.store.preferences.videoQualityCap == cap
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        appState.setVideoQualityCap(cap)
                                        appState.showQualityDialog = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (selected) "✓ ${cap.label}" else cap.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) accent else DesktopDesignTokens.TextPrimary,
                                )
                            }
                        }
                        Text(
                            text = "Network Buffer",
                            style = MaterialTheme.typography.labelMedium,
                            color = DesktopDesignTokens.TextMuted,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DesktopBufferProfile.entries.forEach { profile ->
                                FilterChip(
                                    selected = appState.store.preferences.bufferProfile == profile,
                                    onClick = { appState.setBufferProfile(profile) },
                                    label = { Text(profile.label) },
                                )
                            }
                        }
                        Text(
                            text = "Tip: If a channel only sends a single fixed quality, Anti-Stutter (4s) buffer still helps smooth out slow connections.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DesktopDesignTokens.TextMuted,
                        )
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { appState.showQualityDialog = false }) {
                        Text("Close")
                    }
                },
            )
        }
    }
}

@Composable
private fun DesktopCastPickerDialog(
    appState: DesktopAppState,
    onDismiss: () -> Unit,
) {
    val accent = appState.accentColor
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DesktopDesignTokens.BgSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Cast, contentDescription = null, tint = accent)
                Text("Cast to Smart TV", fontWeight = FontWeight.Bold, color = DesktopDesignTokens.TextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.width(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (appState.isScanningCast) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                        Text("Scanning Wi-Fi for Hisense / DLNA / Chromecast TVs...", color = DesktopDesignTokens.TextSecondary)
                    }
                }
                if (appState.castDevices.isEmpty() && !appState.isScanningCast) {
                    Text(
                        text = "No TVs found on this network yet. Make sure your TV and computer are on the same Wi-Fi (and DLNA / Chromecast is enabled on your TV).",
                        color = DesktopDesignTokens.TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    appState.castDevices.forEach { device ->
                        val isActive = appState.activeCastDevice?.id == device.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isActive) accent.copy(alpha = 0.2f) else DesktopDesignTokens.BgElevated,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { appState.castChannelToDevice(device) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = device.name,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isActive) accent else DesktopDesignTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = device.protocol.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DesktopDesignTokens.TextMuted,
                                )
                            }
                            if (isActive) {
                                Text("Connected", color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (appState.activeCastDevice != null) {
                    TextButton(onClick = { appState.stopCasting() }) {
                        Text("Stop Casting", color = DesktopDesignTokens.DangerSoft)
                    }
                }
                TextButton(onClick = { appState.scanCastDevices() }, enabled = !appState.isScanningCast) {
                    Text("Rescan")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}

@Composable
private fun DesktopQuickChannelDrawer(
    appState: DesktopAppState,
    activeChannel: DesktopChannel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = appState.accentColor
    val favs = appState.favoriteUrls
    val filtered = remember(
        appState.store.channels,
        appState.store.playlists,
        appState.store.preferences.favoriteUrls,
        appState.drawerFilter,
        appState.drawerSearch,
        activeChannel.groupTitle,
    ) {
        appState.playerChannelList(appState.drawerSearch)
    }

    var highlightedIndex by remember(filtered.size, appState.drawerFilter, appState.drawerSearch) {
        mutableIntStateOf(
            filtered.indexOfFirst { it.id == activeChannel.id }.coerceAtLeast(0),
        )
    }
    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { searchFocusRequester.requestFocus() }
    }
    LaunchedEffect(highlightedIndex, filtered.size) {
        if (filtered.isNotEmpty() && highlightedIndex in filtered.indices) {
            listState.scrollToItem((highlightedIndex - 2).coerceAtLeast(0))
        }
    }

    val now = System.currentTimeMillis()

    Column(
        modifier = modifier
            .background(DesktopDesignTokens.ScrimHeavy)
            .border(1.dp, DesktopDesignTokens.BorderSubtle)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> {
                        if (filtered.isNotEmpty()) {
                            highlightedIndex = (highlightedIndex + 1) % filtered.size
                        }
                        true
                    }
                    Key.DirectionUp -> {
                        if (filtered.isNotEmpty()) {
                            highlightedIndex = if (highlightedIndex <= 0) filtered.lastIndex else highlightedIndex - 1
                        }
                        true
                    }
                    Key.Enter -> {
                        filtered.getOrNull(highlightedIndex)?.let { selected ->
                            appState.playChannel(selected)
                        }
                        true
                    }
                    Key.Escape -> {
                        onClose()
                        true
                    }
                    else -> false
                }
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, tint = accent)
                Text(
                    text = "Jump to Station (${filtered.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Drawer")
            }
        }

        OutlinedTextField(
            value = appState.drawerSearch,
            onValueChange = { appState.drawerSearch = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Type to search • ↑↓ select • Enter tune") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(searchFocusRequester)
                .onFocusChanged { appState.isTextInputFocused = it.isFocused },
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DesktopChannelFilter.entries, key = { "flt_${it.name}" }) { tab ->
                FilterChip(
                    selected = appState.drawerWatchlistId == null && appState.drawerFilter == tab,
                    onClick = {
                        appState.drawerWatchlistId = null
                        appState.drawerFilter = tab
                    },
                    label = {
                        Text(
                            if (tab == DesktopChannelFilter.GROUP) activeChannel.groupTitle.take(12) else tab.label,
                        )
                    },
                )
            }
            items(appState.watchlists, key = { "wl_${it.id}" }) { wl ->
                FilterChip(
                    selected = appState.drawerWatchlistId == wl.id,
                    onClick = { appState.drawerWatchlistId = wl.id },
                    leadingIcon = {
                        Icon(
                            imageVector = desktopWatchlistIconVector(wl.icon),
                            contentDescription = null,
                            tint = Color(wl.colorArgb),
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    label = { Text(wl.name.take(14)) },
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (appState.drawerFilter == DesktopChannelFilter.FAVORITES) {
                        "No favorites yet. Click ♥ or press B to save a channel."
                    } else {
                        "No matching stations."
                    },
                    color = DesktopDesignTokens.TextMuted,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(filtered, key = { _, ch -> ch.id }) { idx, ch ->
                    val isCurrent = ch.id == activeChannel.id
                    val isHighlighted = idx == highlightedIndex
                    val isFav = ch.streamUrl in favs
                    val (curProg, _) = appState.currentAndNextProgram(ch, now)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                when {
                                    isCurrent -> accent.copy(alpha = 0.25f)
                                    isHighlighted -> DesktopDesignTokens.BgElevated
                                    else -> DesktopDesignTokens.BgSurface
                                },
                                RoundedCornerShape(8.dp),
                            )
                            .border(
                                width = if (isHighlighted) 1.dp else 0.dp,
                                color = if (isHighlighted) accent else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable {
                                highlightedIndex = idx
                                appState.playChannel(ch)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DesktopChannelAvatar(channel = ch, accent = accent, sizeDp = 32)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCurrent) "▶ ${ch.channelNumber}. ${ch.name}" else "${ch.channelNumber}. ${ch.name}",
                                fontWeight = if (isCurrent || isHighlighted) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) accent else DesktopDesignTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = curProg?.title ?: ch.groupTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = DesktopDesignTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { appState.toggleFavorite(ch) }) {
                            Icon(
                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFav) accent else DesktopDesignTokens.TextMuted,
                            )
                        }
                        IconButton(onClick = { appState.watchlistPickerChannel = ch }) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Add to Watchlist",
                                tint = DesktopDesignTokens.TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopMiniGuideOverlay(
    appState: DesktopAppState,
    activeChannel: DesktopChannel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = appState.accentColor
    val now = System.currentTimeMillis()
    val offsetMs = appState.store.preferences.epgTimeOffsetHours * 3_600_000L
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val channels = remember(appState.store.channels, appState.drawerFilter, activeChannel.groupTitle) {
        appState.playerChannelList().ifEmpty { appState.liveChannels }
    }

    Column(
        modifier = modifier
            .background(DesktopDesignTokens.ScrimHeavy, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .border(1.dp, DesktopDesignTokens.BorderSubtle, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("TV Guide — Now & Next", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Click a channel to tune, or click a past show with catch-up (↺) to watch from the start.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DesktopDesignTokens.TextMuted,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Mini-Guide")
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { _, ch ->
                val isCurrent = ch.id == activeChannel.id
                val (current, next) = appState.currentAndNextProgram(ch, now)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isCurrent) accent.copy(alpha = 0.22f) else DesktopDesignTokens.BgSurface,
                            RoundedCornerShape(10.dp),
                        )
                        .clickable {
                            appState.playChannel(ch)
                            onClose()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DesktopChannelAvatar(channel = ch, accent = accent, sizeDp = 36)
                    Column(modifier = Modifier.width(220.dp)) {
                        Text(
                            text = "${ch.channelNumber}. ${ch.name}",
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) accent else DesktopDesignTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(ch.groupTitle, style = MaterialTheme.typography.labelSmall, color = DesktopDesignTokens.TextMuted)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (current != null) {
                            Text(
                                text = "Now: ${current.title} (${fmt.format(Date(current.startEpochMs + offsetMs))}–${fmt.format(Date(current.endEpochMs + offsetMs))})",
                                fontWeight = FontWeight.SemiBold,
                                color = DesktopDesignTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text("No EPG schedule available", color = DesktopDesignTokens.TextDim, style = MaterialTheme.typography.bodySmall)
                        }
                        next?.let {
                            Text(
                                text = "Next: ${it.title} (${fmt.format(Date(it.startEpochMs + offsetMs))})",
                                style = MaterialTheme.typography.bodySmall,
                                color = DesktopDesignTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Optional catch-up jump if previous program exists
                    val pastCatchup = ch.epgChannelId
                        ?.let { appState.epgByChannel[it] }
                        ?.lastOrNull { (it.endEpochMs + offsetMs) < now && ch.catchupDays > 0 }
                    if (pastCatchup != null) {
                        Button(onClick = {
                            val cuUrl = DesktopPlaylistFetcher.resolveCatchupUrl(ch, pastCatchup)
                            if (cuUrl != null) {
                                appState.playChannel(
                                    ch.copy(
                                        id = "${ch.id}_cu_${pastCatchup.startEpochMs}",
                                        streamUrl = cuUrl,
                                        name = "${ch.name} (↺ ${pastCatchup.title})",
                                    ),
                                )
                                onClose()
                            }
                        }) {
                            Text("↺ ${pastCatchup.title.take(16)}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopChannelAvatar(channel: DesktopChannel, accent: Color, sizeDp: Int) {
    val initials = remember(channel.name) {
        channel.name
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "TV" }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.2f))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = accent,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
