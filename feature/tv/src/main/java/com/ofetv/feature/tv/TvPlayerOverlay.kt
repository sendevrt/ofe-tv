package com.ofetv.feature.tv

import android.app.Activity
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.player.AutoFrameRateController
import com.ofetv.core.player.ExternalPlayerLauncher
import com.ofetv.core.player.OfeVideoSurface
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.TrackOption
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvPlayerOverlay(
    channel: Channel,
    allChannels: List<Channel>,
    epgByChannel: Map<String, List<EpgProgram>>,
    exoPlayer: ExoPlayer?,
    playbackState: PlaybackUiState,
    epgPrograms: List<EpgProgram>,
    isRecording: Boolean,
    autoFrameRateEnabled: Boolean,
    onSelectChannel: (Channel) -> Unit,
    onNavigateToSection: (String) -> Unit,
    onZapPrevious: () -> Unit,
    onZapNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onJumpToLive: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenMultiview: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onClose: () -> Unit,
) {
    var showOverlay by remember { mutableStateOf(true) }
    var showQuickDrawer by remember { mutableStateOf(false) }
    var showTrackPanel by remember { mutableStateOf<String?>(null) }
    var drawerFilter by remember { mutableStateOf("All") }
    var drawerSearch by remember { mutableStateOf("") }

    val activity = LocalContext.current as? Activity
    val rootFocusRequester = remember { FocusRequester() }
    val overlayPrimaryFocusRequester = remember { FocusRequester() }
    val drawerFocusRequester = remember { FocusRequester() }

    // Intercept Android TV / Google TV system Back button so it NEVER kills the app!
    BackHandler(enabled = true) {
        when {
            showTrackPanel != null -> showTrackPanel = null
            showQuickDrawer -> showQuickDrawer = false
            showOverlay -> showOverlay = false
            else -> {
                // Pressing Back during clean fullscreen opens the Quick Channels & Menu Drawer
                // so the user can effortlessly switch stations or jump to Home Menu without closing the app.
                showQuickDrawer = true
                showOverlay = false
            }
        }
    }

    LaunchedEffect(playbackState.videoFrameRate, autoFrameRateEnabled) {
        if (autoFrameRateEnabled && activity != null && playbackState.videoFrameRate > 0f) {
            AutoFrameRateController.matchFrameRate(activity, playbackState.videoFrameRate)
        }
    }

    DisposableEffect(activity) {
        onDispose {
            if (activity != null) {
                AutoFrameRateController.restoreDefaultFrameRate(activity)
            }
        }
    }

    // Keep D-Pad focus alive in every state so the remote ALWAYS responds
    LaunchedEffect(showOverlay, showQuickDrawer, showTrackPanel) {
        runCatching {
            when {
                showQuickDrawer -> drawerFocusRequester.requestFocus()
                showOverlay && showTrackPanel == null -> overlayPrimaryFocusRequester.requestFocus()
                !showOverlay && !showQuickDrawer && showTrackPanel == null -> rootFocusRequester.requestFocus()
            }
        }
    }

    LaunchedEffect(channel.id, showOverlay, showQuickDrawer, showTrackPanel) {
        if (showOverlay && !showQuickDrawer && showTrackPanel == null) {
            delay(6_000)
            showOverlay = false
        }
    }

    val now = System.currentTimeMillis()
    val currentProgram = epgPrograms.firstOrNull { now in it.startEpochMs..it.endEpochMs }
    val nextProgram = epgPrograms.firstOrNull { it.startEpochMs >= (currentProgram?.endEpochMs ?: now) }
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val code = keyEvent.nativeKeyEvent.keyCode

                when (code) {
                    KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV_CONTENTS_MENU -> {
                        showQuickDrawer = !showQuickDrawer
                        showOverlay = false
                        showTrackPanel = null
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        showOverlay = true
                        onZapNext()
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        showOverlay = true
                        onZapPrevious()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        showOverlay = true
                        onTogglePlayPause()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showOverlay && !showQuickDrawer && showTrackPanel == null) {
                            showQuickDrawer = true
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (!showOverlay && !showQuickDrawer && showTrackPanel == null) {
                            showOverlay = true
                            onZapPrevious()
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!showOverlay && !showQuickDrawer && showTrackPanel == null) {
                            showOverlay = true
                            onZapNext()
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!showOverlay && !showQuickDrawer && showTrackPanel == null) {
                            showOverlay = true
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            },
    ) {
        OfeVideoSurface(
            player = exoPlayer,
            aspectRatioMode = playbackState.aspectRatioMode,
            modifier = Modifier.fillMaxSize(),
        )

        if (playbackState.isBuffering) {
            CircularProgressIndicator(
                color = accent,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        playbackState.errorMessage?.let { error ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xDD0F172A), RoundedCornerShape(14.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "Stream Error", fontWeight = FontWeight.Bold, color = Color(0xFFF87171))
                Text(text = error, color = Color(0xFFF8FAFC))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showQuickDrawer = true }) { Text("Switch Channel") }
                    Button(onClick = onClose) { Text("Home Menu") }
                }
            }
        }

        if (showOverlay && !showQuickDrawer) {
            // Top remote-hint & telemetry bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xE60B1120), Color.Transparent)))
                    .padding(horizontal = 40.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "◀ / Back: Channels & Menu   •   ▲▼: Zap   •   OK: Controls",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFCBD5E1),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playbackState.videoWidth > 0 && playbackState.videoHeight > 0) {
                        TelemetryBadge("${playbackState.videoWidth}x${playbackState.videoHeight}", accent)
                    }
                    if (playbackState.videoFrameRate > 0f) {
                        TelemetryBadge("${playbackState.videoFrameRate.toInt()} fps", accent)
                    }
                    playbackState.videoCodec?.let { TelemetryBadge(it.uppercase(), accent) }
                    playbackState.audioCodec?.let { TelemetryBadge(it.uppercase(), accent) }
                }
            }

            // Bottom floating info & action bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF00B1120))))
                    .padding(horizontal = 40.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1E293B)),
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                        }
                        Column {
                            Text(
                                text = "${channel.channelNumber}. ${channel.name}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF8FAFC),
                            )
                            Text(
                                text = channel.groupTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = accent,
                            )
                        }
                    }
                }

                if (currentProgram != null) {
                    val progress = ((now - currentProgram.startEpochMs).toFloat() /
                        (currentProgram.endEpochMs - currentProgram.startEpochMs).coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Now: ${currentProgram.title} (${formatTime(currentProgram.startEpochMs)} - ${formatTime(currentProgram.endEpochMs)})",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF8FAFC),
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = accent,
                            trackColor = Color(0xFF334155),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                        )
                        nextProgram?.let { next ->
                            Text(
                                text = "Next: ${next.title} (${formatTime(next.startEpochMs)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }
                }

                // Horizontally scrollable D-Pad control bar so nothing ever clips on 720p/1080p TVs
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Button(
                            onClick = { showQuickDrawer = true; showOverlay = false },
                            modifier = Modifier.focusRequester(overlayPrimaryFocusRequester),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Channels & Menu")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Channels & Menu")
                        }
                    }
                    item {
                        Button(onClick = onZapPrevious) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous")
                        }
                    }
                    item {
                        Button(onClick = onSeekBackward) {
                            Icon(Icons.Default.Replay10, contentDescription = "Rewind")
                        }
                    }
                    item {
                        Button(onClick = onTogglePlayPause) {
                            Icon(
                                if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                            )
                        }
                    }
                    item {
                        Button(onClick = onSeekForward) {
                            Icon(Icons.Default.Forward10, contentDescription = "Forward")
                        }
                    }
                    item {
                        Button(onClick = onJumpToLive) { Text("LIVE") }
                    }
                    item {
                        Button(onClick = onZapNext) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next")
                        }
                    }
                    item {
                        Button(onClick = onToggleRecord) {
                            Icon(
                                Icons.Default.FiberManualRecord,
                                contentDescription = "Record",
                                tint = if (isRecording) Color(0xFFEF4444) else Color.White,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isRecording) "REC" else "Rec")
                        }
                    }
                    item {
                        Button(onClick = onOpenMultiview) {
                            Icon(Icons.Default.GridView, contentDescription = "Multiview")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Multiview")
                        }
                    }
                    item {
                        Button(onClick = onCycleSleepTimer) {
                            Icon(Icons.Default.Bedtime, contentDescription = "Sleep Timer")
                            playbackState.sleepTimerMinutes?.let { mins ->
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("${mins}m")
                            }
                        }
                    }
                    item {
                        Button(onClick = onCycleAspectRatio) {
                            Icon(Icons.Default.AspectRatio, contentDescription = "Aspect Ratio")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(playbackState.aspectRatioMode.label)
                        }
                    }
                    item {
                        Button(onClick = { showTrackPanel = if (showTrackPanel == "audio") null else "audio" }) {
                            Icon(Icons.Default.Audiotrack, contentDescription = "Audio")
                        }
                    }
                    item {
                        Button(onClick = { showTrackPanel = if (showTrackPanel == "sub") null else "sub" }) {
                            Icon(Icons.Default.Subtitles, contentDescription = "Subtitles")
                        }
                    }
                    item {
                        Button(onClick = onToggleFavorite) {
                            Icon(
                                if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                            )
                        }
                    }
                    item {
                        Button(onClick = { activity?.let { ExternalPlayerLauncher.launch(it, channel) } }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External Player")
                        }
                    }
                    item {
                        Button(onClick = onClose) {
                            Icon(Icons.Default.Home, contentDescription = "Home Menu")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Home")
                        }
                    }
                }
            }
        }

        // Slide-over Quick Channels, Favorites, Search & Navigation Drawer over live video
        if (showQuickDrawer) {
            TvQuickOverlayDrawer(
                channels = allChannels,
                activeChannelId = channel.id,
                currentGroup = channel.groupTitle,
                epgByChannel = epgByChannel,
                filterMode = drawerFilter,
                searchQuery = drawerSearch,
                accent = accent,
                initialFocusRequester = drawerFocusRequester,
                onFilterChange = { drawerFilter = it },
                onSearchChange = { drawerSearch = it },
                onSelectChannel = { selected ->
                    onSelectChannel(selected)
                    showQuickDrawer = false
                    showOverlay = true
                },
                onNavigateToSection = { sectionName ->
                    showQuickDrawer = false
                    onNavigateToSection(sectionName)
                },
                onCloseDrawer = { showQuickDrawer = false },
                onExitToHome = {
                    showQuickDrawer = false
                    onClose()
                },
            )
        }

        if (showTrackPanel != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(32.dp)
                    .width(340.dp)
                    .background(Color(0xF00F172A), RoundedCornerShape(12.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (showTrackPanel == "audio") "Audio Tracks" else "Subtitles",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF8FAFC),
                )
                if (showTrackPanel == "audio") {
                    if (playbackState.audioTracks.isEmpty()) {
                        Text("No alternate audio tracks detected.", color = Color(0xFF94A3B8))
                    } else {
                        playbackState.audioTracks.forEach { track ->
                            Button(
                                onClick = {
                                    onSelectAudio(track)
                                    showTrackPanel = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (track.isSelected) "✓ ${track.label}" else track.label)
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            onSelectSubtitle(null)
                            showTrackPanel = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Off")
                    }
                    playbackState.subtitleTracks.forEach { track ->
                        Button(
                            onClick = {
                                onSelectSubtitle(track)
                                showTrackPanel = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (track.isSelected) "✓ ${track.label}" else track.label)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvQuickOverlayDrawer(
    channels: List<Channel>,
    activeChannelId: Long,
    currentGroup: String,
    epgByChannel: Map<String, List<EpgProgram>>,
    filterMode: String,
    searchQuery: String,
    accent: Color,
    initialFocusRequester: FocusRequester,
    onFilterChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChannel: (Channel) -> Unit,
    onNavigateToSection: (String) -> Unit,
    onCloseDrawer: () -> Unit,
    onExitToHome: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val filtered = channels.filter { ch ->
        val matchesFilter = when (filterMode) {
            "Favorites" -> ch.isFavorite
            "Group" -> ch.groupTitle == currentGroup
            else -> true
        }
        val matchesSearch = searchQuery.isBlank() ||
            ch.name.contains(searchQuery, ignoreCase = true) ||
            ch.groupTitle.contains(searchQuery, ignoreCase = true)
        matchesFilter && matchesSearch
    }

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.72f)
            .background(Color(0xEB0B1120))
            .border(1.dp, Color(0xFF1E293B))
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Left column: Quick Menu & Filter Shortcuts
        Column(
            modifier = Modifier
                .width(190.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "OFE TV Menu",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Button(
                onClick = { onFilterChange("All") },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(initialFocusRequester),
            ) {
                Text(if (filterMode == "All") "● All Channels" else "All Channels")
            }
            Button(onClick = { onFilterChange("Favorites") }, modifier = Modifier.fillMaxWidth()) {
                Text(if (filterMode == "Favorites") "● Favorites" else "Favorites")
            }
            Button(onClick = { onFilterChange("Group") }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (filterMode == "Group") "● ${currentGroup.take(12)}" else currentGroup.take(14),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { onNavigateToSection("EPG") }, modifier = Modifier.fillMaxWidth()) {
                Text("TV Guide")
            }
            Button(onClick = { onNavigateToSection("MULTIVIEW") }, modifier = Modifier.fillMaxWidth()) {
                Text("Multiview")
            }
            Button(onClick = { onNavigateToSection("MOVIES") }, modifier = Modifier.fillMaxWidth()) {
                Text("Movies & Series")
            }
            Button(onClick = { onNavigateToSection("PLAYLISTS") }, modifier = Modifier.fillMaxWidth()) {
                Text("Playlists")
            }
            Button(onClick = { onNavigateToSection("SETTINGS") }, modifier = Modifier.fillMaxWidth()) {
                Text("Settings")
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onExitToHome, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Home, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Home Menu")
            }
            Button(onClick = onCloseDrawer, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Resume Video")
            }
        }

        // Right column: Search + Live Channel Switcher
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search stations...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (filtered.isEmpty()) {
                Text("No matching channels.", color = Color(0xFF94A3B8))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered.take(150), key = { it.id }) { ch ->
                        val isCurrent = ch.id == activeChannelId
                        val currentProg = ch.epgChannelId
                            ?.let { epgByChannel[it] }
                            ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }

                        Button(
                            onClick = { onSelectChannel(ch) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isCurrent) "▶ ${ch.channelNumber}. ${ch.name}" else "${ch.channelNumber}. ${ch.name}",
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = currentProg?.title ?: ch.groupTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF94A3B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (ch.isFavorite) {
                                    Icon(Icons.Default.Favorite, contentDescription = "Favorite", tint = accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TelemetryBadge(label: String, accent: Color) {
    Box(
        modifier = Modifier
            .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent)
    }
}

private fun formatTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMs))
}
