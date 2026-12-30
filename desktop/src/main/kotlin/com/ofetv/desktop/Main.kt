package com.ofetv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ofetv.desktop.data.DesktopAccentTheme
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopDvrRecorder
import com.ofetv.desktop.data.DesktopEpgProgram
import com.ofetv.desktop.data.DesktopLocalStorage
import com.ofetv.desktop.data.DesktopMediaType
import com.ofetv.desktop.data.DesktopPlaylist
import com.ofetv.desktop.data.DesktopPlaylistFetcher
import com.ofetv.desktop.data.DesktopPlaylistType
import com.ofetv.desktop.data.DesktopPostHogClient
import com.ofetv.desktop.data.DesktopStateStore
import com.ofetv.desktop.player.DesktopVideoSurface
import com.ofetv.desktop.player.DesktopVlcSupport
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private enum class DesktopSection(val label: String, val icon: ImageVector) {
    LIVE_TV("Live TV", Icons.Default.Home),
    EPG("TV Guide", Icons.Default.DateRange),
    MULTIVIEW("Multiview", Icons.AutoMirrored.Filled.List),
    VOD("Movies & Series", Icons.Default.PlayArrow),
    RECORDINGS("Recordings", Icons.Default.Star),
    PLAYLISTS("Playlists", Icons.Default.Add),
    SETTINGS("Settings & Legal", Icons.Default.Settings),
}

fun main() = application {
    val okHttpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
    val storage = remember { DesktopLocalStorage() }
    val fetcher = remember { DesktopPlaylistFetcher(okHttpClient) }
    val dvrRecorder = remember { DesktopDvrRecorder(okHttpClient, storage) }
    val analytics = remember { DesktopPostHogClient(okHttpClient) }

    val windowState = rememberWindowState(width = 1280.dp, height = 800.dp)
    var isVideoFullscreen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        analytics.track("app_opened", mapOf("device_type" to "desktop"))
    }

    LaunchedEffect(isVideoFullscreen) {
        windowState.placement = if (isVideoFullscreen) {
            WindowPlacement.Fullscreen
        } else {
            WindowPlacement.Floating
        }
    }

    var onKeyAction by remember { mutableStateOf<(Key) -> Boolean>({ false }) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "OFE TV — v${DesktopBuildConfig.VERSION_NAME}",
        state = windowState,
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown) {
                onKeyAction(event.key)
            } else {
                false
            }
        },
    ) {
        OfeTvDesktopApp(
            storage = storage,
            fetcher = fetcher,
            dvrRecorder = dvrRecorder,
            analytics = analytics,
            isVideoFullscreen = isVideoFullscreen,
            onToggleFullscreen = { isVideoFullscreen = it },
            onRegisterKeyHandler = { onKeyAction = it },
        )
    }
}

@Composable
private fun OfeTvDesktopApp(
    storage: DesktopLocalStorage,
    fetcher: DesktopPlaylistFetcher,
    dvrRecorder: DesktopDvrRecorder,
    analytics: DesktopPostHogClient,
    isVideoFullscreen: Boolean,
    onToggleFullscreen: (Boolean) -> Unit,
    onRegisterKeyHandler: ((Key) -> Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var store by remember { mutableStateOf(storage.load()) }
    var epgByChannel by remember { mutableStateOf<Map<String, List<DesktopEpgProgram>>>(emptyMap()) }
    var selectedSection by remember { mutableStateOf(DesktopSection.LIVE_TV) }
    var selectedGroup by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var activeChannel by remember { mutableStateOf<DesktopChannel?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var volume by remember { mutableStateOf(80) }
    var muted by remember { mutableStateOf(false) }
    var activeRecordingId by remember { mutableStateOf<String?>(null) }
    var multiviewChannels by remember { mutableStateOf<List<DesktopChannel>>(emptyList()) }
    var multiviewAudioIdx by remember { mutableStateOf(0) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Fullscreen overlay & quick channel drawer state
    var showPlayerOverlay by remember { mutableStateOf(true) }
    var showQuickDrawer by remember { mutableStateOf(false) }
    var quickDrawerFilter by remember { mutableStateOf("All") }
    var quickDrawerSearch by remember { mutableStateOf("") }

    fun updateStore(transform: (DesktopStateStore) -> DesktopStateStore) {
        val next = transform(store)
        store = next
        storage.save(next)
    }

    val enabledIds = store.playlists.filter { it.isEnabled }.map { it.id }.toSet()
    val liveChannels = store.channels.filter {
        it.playlistId in enabledIds && it.mediaType == DesktopMediaType.LIVE && !it.isHidden
    }
    val vodChannels = store.channels.filter {
        it.playlistId in enabledIds && it.mediaType != DesktopMediaType.LIVE && !it.isHidden
    }
    val favSet = store.preferences.favoriteUrls.toSet()

    fun toggleFavorite(ch: DesktopChannel) {
        val isFav = ch.streamUrl in store.preferences.favoriteUrls
        updateStore { st ->
            val nextFavs = if (isFav) {
                st.preferences.favoriteUrls - ch.streamUrl
            } else {
                st.preferences.favoriteUrls + ch.streamUrl
            }
            st.copy(preferences = st.preferences.copy(favoriteUrls = nextFavs))
        }
    }

    fun zapChannel(delta: Int) {
        if (liveChannels.isEmpty()) return
        val curIdx = liveChannels.indexOfFirst { it.id == activeChannel?.id }
        val nextIdx = if (curIdx < 0) 0 else (curIdx + delta + liveChannels.size) % liveChannels.size
        activeChannel = liveChannels[nextIdx]
        isPlaying = true
        showPlayerOverlay = true
    }

    fun toggleRecord(channel: DesktopChannel) {
        val currentId = activeRecordingId
        if (currentId != null) {
            dvrRecorder.stopRecording(currentId)
            activeRecordingId = null
            statusMessage = "Recording saved."
        } else {
            analytics.track("feature_used", mapOf("feature" to "dvr_record"))
            val rec = dvrRecorder.startRecording(channel) { updated ->
                updateStore { st ->
                    val others = st.recordings.filterNot { it.id == updated.id }
                    st.copy(recordings = listOf(updated) + others)
                }
            }
            activeRecordingId = rec.id
            statusMessage = "Recording ${channel.name}..."
        }
    }

    // Register intuitive keyboard shortcuts when a stream is active
    LaunchedEffect(activeChannel, isVideoFullscreen, showQuickDrawer, isPlaying, muted, liveChannels) {
        onRegisterKeyHandler { key ->
            val hasPlayer = activeChannel != null
            if (!hasPlayer) return@onRegisterKeyHandler false
            when (key) {
                Key.Escape -> {
                    when {
                        showQuickDrawer -> showQuickDrawer = false
                        isVideoFullscreen -> onToggleFullscreen(false)
                        else -> activeChannel = null
                    }
                    true
                }
                Key.F -> {
                    if (!showQuickDrawer) {
                        onToggleFullscreen(!isVideoFullscreen)
                        showPlayerOverlay = true
                        true
                    } else false
                }
                Key.Spacebar -> {
                    if (!showQuickDrawer) {
                        isPlaying = !isPlaying
                        showPlayerOverlay = true
                        true
                    } else false
                }
                Key.M -> {
                    if (!showQuickDrawer) {
                        muted = !muted
                        showPlayerOverlay = true
                        true
                    } else false
                }
                Key.L -> {
                    if (!showQuickDrawer) {
                        showQuickDrawer = true
                        showPlayerOverlay = true
                        true
                    } else false
                }
                Key.DirectionUp -> {
                    if (isVideoFullscreen && !showQuickDrawer) {
                        zapChannel(-1)
                        true
                    } else false
                }
                Key.DirectionDown -> {
                    if (isVideoFullscreen && !showQuickDrawer) {
                        zapChannel(1)
                        true
                    } else false
                }
                else -> false
            }
        }
    }

    // Auto-hide fullscreen control overlay after 4.5s unless quick drawer is open
    LaunchedEffect(isVideoFullscreen, showPlayerOverlay, showQuickDrawer, activeChannel?.id) {
        if (isVideoFullscreen && showPlayerOverlay && !showQuickDrawer) {
            delay(4_500)
            showPlayerOverlay = false
        }
    }

    val accent = Color(store.preferences.accentTheme.primaryArgb)
    val colors = darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF0B1120),
        background = Color(0xFF0B1120),
        surface = Color(0xFF0F172A),
        onBackground = Color(0xFFF8FAFC),
        onSurface = Color(0xFFF8FAFC),
    )

    MaterialTheme(colorScheme = colors) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !store.preferences.disclaimerAccepted -> {
                    DesktopDisclaimerScreen(
                        onAccept = {
                            updateStore { it.copy(preferences = it.preferences.copy(disclaimerAccepted = true)) }
                        },
                    )
                }

                isVideoFullscreen && activeChannel != null -> {
                    val channel = activeChannel!!
                    val isFav = channel.streamUrl in favSet
                    val now = System.currentTimeMillis()
                    val offsetMs = store.preferences.epgTimeOffsetHours * 3_600_000L
                    val currentProg = channel.epgChannelId
                        ?.let { epgByChannel[it] }
                        ?.firstOrNull { now in (it.startEpochMs + offsetMs)..(it.endEpochMs + offsetMs) }

                    // True edge-to-edge Fullscreen Player with translucent overlay & quick channel/favorites drawer
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                    ) {
                        DesktopVideoSurface(
                            streamUrl = channel.streamUrl,
                            isPlaying = isPlaying,
                            volumePercent = volume,
                            muted = muted,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Invisible click layer to toggle overlay cleanly
                        if (!showQuickDrawer) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { showPlayerOverlay = !showPlayerOverlay },
                            )
                        }

                        if (showPlayerOverlay) {
                            // Top floating HUD bar
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xE60B1120), Color.Transparent),
                                        ),
                                    )
                                    .padding(horizontal = 24.dp, vertical = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${channel.channelNumber}. ${channel.name}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFF8FAFC),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = currentProg?.title?.let { "${channel.groupTitle} • Now: $it" }
                                            ?: channel.groupTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Button(onClick = { showQuickDrawer = !showQuickDrawer }) {
                                        Icon(Icons.Default.Search, contentDescription = "Channels")
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Channels & Favorites (L)")
                                    }
                                    IconButton(onClick = { toggleFavorite(channel) }) {
                                        Icon(
                                            if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = "Favorite",
                                            tint = if (isFav) accent else Color.White,
                                        )
                                    }
                                    Button(onClick = { onToggleFullscreen(false) }) {
                                        Text("Exit Fullscreen (Esc)")
                                    }
                                }
                            }

                            // Bottom floating control bar
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color(0xE60B1120)),
                                        ),
                                    )
                                    .padding(horizontal = 24.dp, vertical = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Button(onClick = { zapChannel(-1) }) {
                                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Prev")
                                        Text("Prev")
                                    }
                                    Button(onClick = { isPlaying = !isPlaying }) {
                                        Text(if (isPlaying) "Pause" else "Play")
                                    }
                                    Button(onClick = { zapChannel(1) }) {
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next")
                                        Text("Next")
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Button(onClick = { muted = !muted }) {
                                        Text(if (muted) "Unmute" else "Mute")
                                    }
                                    Slider(
                                        value = volume.toFloat(),
                                        onValueChange = { volume = it.toInt(); showPlayerOverlay = true },
                                        valueRange = 0f..100f,
                                        modifier = Modifier.width(120.dp),
                                    )
                                    Button(onClick = { toggleRecord(channel) }) {
                                        Text(
                                            text = if (activeRecordingId != null) "● REC" else "Rec",
                                            color = if (activeRecordingId != null) Color(0xFFEF4444) else Color(0xFF0B1120),
                                        )
                                    }
                                    IconButton(onClick = { DesktopVlcSupport.openExternally(channel.streamUrl) }) {
                                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "External Player", tint = Color.White)
                                    }
                                }
                            }
                        }

                        // Always-accessible subtle top-right pill when HUD is hidden so mouse users can summon controls anytime
                        if (!showPlayerOverlay && !showQuickDrawer) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(14.dp)
                                    .background(Color(0x880B1120), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Controls",
                                    color = Color(0xFFF8FAFC),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier
                                        .clickable { showPlayerOverlay = true }
                                        .padding(6.dp),
                                )
                                Text(
                                    text = "Channels",
                                    color = accent,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier
                                        .clickable { showQuickDrawer = true; showPlayerOverlay = true }
                                        .padding(6.dp),
                                )
                            }
                        }

                        // Slide-over Quick Channel, Search & Favorites Drawer over live fullscreen video
                        if (showQuickDrawer) {
                            DesktopQuickChannelDrawer(
                                channels = liveChannels,
                                activeChannelId = channel.id,
                                currentGroup = channel.groupTitle,
                                favorites = favSet,
                                filterMode = quickDrawerFilter,
                                searchQuery = quickDrawerSearch,
                                accent = accent,
                                onFilterChange = { quickDrawerFilter = it },
                                onSearchChange = { quickDrawerSearch = it },
                                onSelectChannel = { selected ->
                                    activeChannel = selected
                                    isPlaying = true
                                    showPlayerOverlay = true
                                },
                                onToggleFavorite = ::toggleFavorite,
                                onClose = { showQuickDrawer = false },
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .fillMaxHeight()
                                    .width(380.dp),
                            )
                        }
                    }
                }

                else -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Sidebar
                        Column(
                            modifier = Modifier
                                .width(230.dp)
                                .fillMaxHeight()
                                .background(Color(0xFF0F172A))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "OFE TV",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                            )
                            DesktopSection.entries.forEach { section ->
                                val selected = section == selectedSection
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
                                            RoundedCornerShape(8.dp),
                                        )
                                        .clickable {
                                            selectedSection = section
                                            if (section == DesktopSection.MULTIVIEW) {
                                                analytics.track("feature_used", mapOf("feature" to "multiview"))
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = section.icon,
                                        contentDescription = section.label,
                                        tint = if (selected) accent else Color(0xFF94A3B8),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = section.label,
                                        color = if (selected) Color(0xFFF8FAFC) else Color(0xFFCBD5E1),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }

                        // Main pane
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            statusMessage?.let { msg ->
                                Text(text = msg, color = accent, style = MaterialTheme.typography.bodyMedium)
                            }

                            // Inline active player with Maximize / Fullscreen + Channel Zap controls
                            activeChannel?.let { channel ->
                                val isFav = channel.streamUrl in favSet
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                    modifier = Modifier.fillMaxWidth().height(360.dp),
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            DesktopVideoSurface(
                                                streamUrl = channel.streamUrl,
                                                isPlaying = isPlaying,
                                                volumePercent = volume,
                                                muted = muted,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            Button(
                                                onClick = {
                                                    showPlayerOverlay = true
                                                    onToggleFullscreen(true)
                                                },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp),
                                            ) {
                                                Text("Maximize / Fullscreen (F)")
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "${channel.channelNumber}. ${channel.name}",
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                IconButton(onClick = { zapChannel(-1) }) {
                                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous Channel")
                                                }
                                                Button(onClick = { isPlaying = !isPlaying }) {
                                                    Text(if (isPlaying) "Pause" else "Play")
                                                }
                                                IconButton(onClick = { zapChannel(1) }) {
                                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next Channel")
                                                }
                                                Button(onClick = { muted = !muted }) {
                                                    Text(if (muted) "Unmute" else "Mute")
                                                }
                                                Slider(
                                                    value = volume.toFloat(),
                                                    onValueChange = { volume = it.toInt() },
                                                    valueRange = 0f..100f,
                                                    modifier = Modifier.width(90.dp),
                                                )
                                                Button(onClick = { toggleRecord(channel) }) {
                                                    Text(
                                                        text = if (activeRecordingId != null) "● REC" else "Rec",
                                                        color = if (activeRecordingId != null) Color(0xFFEF4444) else Color(0xFF0B1120),
                                                    )
                                                }
                                                IconButton(onClick = { toggleFavorite(channel) }) {
                                                    Icon(
                                                        if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                        contentDescription = "Favorite",
                                                        tint = if (isFav) accent else Color.White,
                                                    )
                                                }
                                                IconButton(onClick = { DesktopVlcSupport.openExternally(channel.streamUrl) }) {
                                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "External Player")
                                                }
                                                IconButton(onClick = { activeChannel = null; onToggleFullscreen(false) }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Close Player")
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            when (selectedSection) {
                                DesktopSection.LIVE_TV -> {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        placeholder = { Text("Search live channels...") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    val groups = listOf("All", "Favorites") + liveChannels.map { it.groupTitle }.distinct().sorted()
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(groups, key = { it }) { group ->
                                            FilterChip(
                                                selected = selectedGroup == group,
                                                onClick = { selectedGroup = group },
                                                label = { Text(group) },
                                            )
                                        }
                                    }
                                    val filtered = liveChannels.filter { ch ->
                                        val matchesGroup = when (selectedGroup) {
                                            "All" -> true
                                            "Favorites" -> ch.streamUrl in favSet
                                            else -> ch.groupTitle == selectedGroup
                                        }
                                        val matchesQuery = searchQuery.isBlank() ||
                                            ch.name.contains(searchQuery, ignoreCase = true) ||
                                            ch.groupTitle.contains(searchQuery, ignoreCase = true)
                                        matchesGroup && matchesQuery
                                    }
                                    if (filtered.isEmpty()) {
                                        Text("No channels loaded. Open Playlists to add an M3U, Xtream Codes, or Stalker source.", color = Color(0xFF94A3B8))
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(filtered.take(250), key = { it.id }) { ch ->
                                                val isFav = ch.streamUrl in favSet
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                                    modifier = Modifier.fillMaxWidth().clickable {
                                                        activeChannel = ch
                                                        isPlaying = true
                                                    },
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text("${ch.channelNumber}. ${ch.name}", fontWeight = FontWeight.SemiBold)
                                                            Text(ch.groupTitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                                                        }
                                                        IconButton(onClick = { toggleFavorite(ch) }) {
                                                            Icon(
                                                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                                contentDescription = "Favorite",
                                                                tint = if (isFav) accent else Color(0xFF94A3B8),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                DesktopSection.EPG -> {
                                    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                                    val now = System.currentTimeMillis()
                                    val offsetMs = store.preferences.epgTimeOffsetHours * 3_600_000L
                                    if (liveChannels.isEmpty()) {
                                        Text("Add a playlist with an XMLTV guide to browse the TV Guide.", color = Color(0xFF94A3B8))
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(liveChannels.take(100), key = { it.id }) { ch ->
                                                val progs = ch.epgChannelId?.let { epgByChannel[it] }.orEmpty()
                                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    ) {
                                                        Button(onClick = { activeChannel = ch; isPlaying = true }, modifier = Modifier.width(200.dp)) {
                                                            Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                        if (progs.isEmpty()) {
                                                            Text("No EPG data", color = Color(0xFF64748B))
                                                        } else {
                                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                                items(progs.take(6)) { p ->
                                                                    val start = p.startEpochMs + offsetMs
                                                                    val end = p.endEpochMs + offsetMs
                                                                    val isPast = end < now && ch.catchupDays > 0
                                                                    Card(
                                                                        colors = CardDefaults.cardColors(
                                                                            containerColor = if (now in start..end) accent.copy(alpha = 0.25f) else Color(0xFF1E293B),
                                                                        ),
                                                                        modifier = Modifier.width(220.dp).clickable {
                                                                            if (isPast) {
                                                                                val cu = DesktopPlaylistFetcher.resolveCatchupUrl(ch, p)
                                                                                if (cu != null) {
                                                                                    activeChannel = ch.copy(streamUrl = cu, name = "${ch.name} (↺ ${p.title})")
                                                                                    isPlaying = true
                                                                                }
                                                                            } else {
                                                                                activeChannel = ch
                                                                                isPlaying = true
                                                                            }
                                                                        },
                                                                    ) {
                                                                        Column(modifier = Modifier.padding(8.dp)) {
                                                                            Text(
                                                                                text = if (isPast) "↺ ${p.title}" else p.title,
                                                                                maxLines = 1,
                                                                                overflow = TextOverflow.Ellipsis,
                                                                                fontWeight = FontWeight.Medium,
                                                                            )
                                                                            Text(
                                                                                text = "${fmt.format(Date(start))} - ${fmt.format(Date(end))}",
                                                                                style = MaterialTheme.typography.bodySmall,
                                                                                color = Color(0xFF94A3B8),
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                DesktopSection.MULTIVIEW -> {
                                    Text("Multiview (${multiviewChannels.size}/4) — click a channel below to add", fontWeight = FontWeight.Bold)
                                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        multiviewChannels.take(4).forEachIndexed { idx, ch ->
                                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                    DesktopVideoSurface(
                                                        streamUrl = ch.streamUrl,
                                                        isPlaying = true,
                                                        volumePercent = volume,
                                                        muted = idx != multiviewAudioIdx,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().background(Color(0xFF0F172A)).padding(6.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                    Button(onClick = { multiviewAudioIdx = idx }) {
                                                        Text(if (idx == multiviewAudioIdx) "Audio ON" else "Muted")
                                                    }
                                                    IconButton(onClick = { multiviewChannels = multiviewChannels.filterNot { it.id == ch.id } }) {
                                                        Icon(Icons.Default.Close, contentDescription = "Remove")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(liveChannels.take(30), key = { it.id }) { ch ->
                                            Button(onClick = {
                                                if (multiviewChannels.size < 4 && multiviewChannels.none { it.id == ch.id }) {
                                                    multiviewChannels = multiviewChannels + ch
                                                }
                                            }) {
                                                Text("+ ${ch.name}")
                                            }
                                        }
                                    }
                                }
                                DesktopSection.VOD -> {
                                    if (vodChannels.isEmpty()) {
                                        Text("No movies or series found in your playlists yet.", color = Color(0xFF94A3B8))
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(vodChannels.take(150), key = { it.id }) { item ->
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                                    modifier = Modifier.fillMaxWidth().clickable {
                                                        activeChannel = item
                                                        isPlaying = true
                                                    },
                                                ) {
                                                    Column(modifier = Modifier.padding(12.dp)) {
                                                        Text(item.name, fontWeight = FontWeight.SemiBold)
                                                        Text("${item.mediaType.name} • ${item.groupTitle}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                DesktopSection.RECORDINGS -> {
                                    if (store.recordings.isEmpty()) {
                                        Text("No DVR recordings yet. Click the record icon while watching any channel.", color = Color(0xFF94A3B8))
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(store.recordings, key = { it.id }) { rec ->
                                                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Column {
                                                            Text("${rec.channelName} — ${rec.programTitle}", fontWeight = FontWeight.Bold)
                                                            Text("${rec.status} • ${rec.bytesWritten / (1024 * 1024)} MB • ${rec.filePath}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            if (rec.status == "RECORDING") {
                                                                Button(onClick = { dvrRecorder.stopRecording(rec.id); activeRecordingId = null }) { Text("Stop") }
                                                            } else {
                                                                Button(onClick = { DesktopVlcSupport.openExternally(rec.filePath) }) { Text("Play") }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                DesktopSection.PLAYLISTS -> {
                                    DesktopPlaylistsPane(
                                        playlists = store.playlists,
                                        channels = store.channels,
                                        isSyncing = isSyncing,
                                        onAddAndSync = { playlist ->
                                            scope.launch {
                                                isSyncing = true
                                                statusMessage = "Syncing ${playlist.name}..."
                                                runCatching {
                                                    val result = fetcher.syncPlaylist(playlist)
                                                    val resolvedEpg = playlist.epgUrl?.ifBlank { null } ?: result.discoveredEpgUrl
                                                    val updatedPlaylist = playlist.copy(
                                                        epgUrl = resolvedEpg,
                                                        lastSyncedEpochMs = System.currentTimeMillis(),
                                                    )
                                                    updateStore { st ->
                                                        val nextPlaylists = st.playlists.filterNot { it.id == playlist.id } + updatedPlaylist
                                                        val nextChannels = st.channels.filterNot { it.playlistId == playlist.id } + result.channels
                                                        st.copy(playlists = nextPlaylists, channels = nextChannels)
                                                    }
                                                    val epgCount = if (!resolvedEpg.isNullOrBlank()) {
                                                        runCatching {
                                                            val parsed = fetcher.fetchEpg(resolvedEpg, playlist.customUserAgent)
                                                            epgByChannel = epgByChannel + parsed
                                                            parsed.values.sumOf { it.size }
                                                        }.getOrDefault(0)
                                                    } else 0
                                                    analytics.track("playlist_added", mapOf("playlist_type" to playlist.type.name))
                                                    statusMessage = "Imported ${result.channels.size} channels and $epgCount EPG entries."
                                                }.onFailure { err ->
                                                    statusMessage = "Sync failed: ${err.message}"
                                                }
                                                isSyncing = false
                                            }
                                        },
                                        onDelete = { id ->
                                            updateStore { st ->
                                                st.copy(
                                                    playlists = st.playlists.filterNot { it.id == id },
                                                    channels = st.channels.filterNot { it.playlistId == id },
                                                )
                                            }
                                            statusMessage = "Playlist deleted."
                                        },
                                    )
                                }
                                DesktopSection.SETTINGS -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Text("Accent Theme", fontWeight = FontWeight.Bold)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(DesktopAccentTheme.entries, key = { it.name }) { theme ->
                                                FilterChip(
                                                    selected = store.preferences.accentTheme == theme,
                                                    onClick = {
                                                        updateStore { it.copy(preferences = it.preferences.copy(accentTheme = theme)) }
                                                    },
                                                    label = { Text(theme.label) },
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("EPG Time Offset: ${store.preferences.epgTimeOffsetHours}h")
                                            Button(onClick = {
                                                updateStore {
                                                    it.copy(preferences = it.preferences.copy(epgTimeOffsetHours = (it.preferences.epgTimeOffsetHours - 1).coerceIn(-12, 12)))
                                                }
                                            }) { Text("-1h") }
                                            Button(onClick = {
                                                updateStore {
                                                    it.copy(preferences = it.preferences.copy(epgTimeOffsetHours = (it.preferences.epgTimeOffsetHours + 1).coerceIn(-12, 12)))
                                                }
                                            }) { Text("+1h") }
                                        }
                                        Text(
                                            text = "Keyboard Shortcuts (when playing): F = Fullscreen • L = Quick Channels & Favorites • Space = Play/Pause • M = Mute • Up/Down = Zap • Esc = Exit",
                                            color = accent,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            text = "OFE TV Desktop v${DesktopBuildConfig.VERSION_NAME} • GNU GPL v3.0\n" +
                                                "Media player only — no channels, playlists, or media content are provided.\n" +
                                                "Analytics tag: system = ${analytics.systemTag()}",
                                            color = Color(0xFF94A3B8),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopQuickChannelDrawer(
    channels: List<DesktopChannel>,
    activeChannelId: String,
    currentGroup: String,
    favorites: Set<String>,
    filterMode: String,
    searchQuery: String,
    accent: Color,
    onFilterChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectChannel: (DesktopChannel) -> Unit,
    onToggleFavorite: (DesktopChannel) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = channels.filter { ch ->
        val matchesTab = when (filterMode) {
            "Favorites" -> ch.streamUrl in favorites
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
            .border(1.dp, Color(0xFF1E293B))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Jump to Channel", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Drawer")
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search station or group...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Favorites", "Group").forEach { tab ->
                FilterChip(
                    selected = filterMode == tab,
                    onClick = { onFilterChange(tab) },
                    label = { Text(if (tab == "Group") currentGroup.take(12) else tab) },
                )
            }
        }

        if (filtered.isEmpty()) {
            Text("No matching stations.", color = Color(0xFF94A3B8))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered.take(200), key = { it.id }) { ch ->
                    val isCurrent = ch.id == activeChannelId
                    val isFav = ch.streamUrl in favorites
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isCurrent) accent.copy(alpha = 0.25f) else Color(0xFF0F172A),
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { onSelectChannel(ch) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${ch.channelNumber}. ${ch.name}",
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) accent else Color(0xFFF8FAFC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = ch.groupTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onToggleFavorite(ch) }) {
                            Icon(
                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFav) accent else Color(0xFF94A3B8),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopDisclaimerScreen(onAccept: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            modifier = Modifier.width(640.dp),
        ) {
            Column(modifier = Modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Welcome to OFE TV — Legal Notice", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "OFE TV is strictly a media player application. It does not provide, host, or include any television channels, playlists, EPG feeds, or media content.",
                )
                Text(
                    "You are solely responsible for supplying your own legal media sources and complying with applicable copyright laws. Anonymous app usage telemetry (never playlists, credentials, or viewing history) is collected to improve stability. Distributed under GNU GPL v3.0 without warranty.",
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onAccept) {
                    Text("I Understand and Accept")
                }
            }
        }
    }
}

@Composable
private fun DesktopPlaylistsPane(
    playlists: List<DesktopPlaylist>,
    channels: List<DesktopChannel>,
    isSyncing: Boolean,
    onAddAndSync: (DesktopPlaylist) -> Unit,
    onDelete: (String) -> Unit,
) {
    var type by remember { mutableStateOf(DesktopPlaylistType.M3U) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DesktopPlaylistType.entries.forEach { t ->
                FilterChip(
                    selected = type == t,
                    onClick = { type = t },
                    label = { Text(t.name) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL or Local File Path") }, singleLine = true, modifier = Modifier.weight(2f))
        }
        when (type) {
            DesktopPlaylistType.M3U -> OutlinedTextField(value = epgUrl, onValueChange = { epgUrl = it }, label = { Text("Optional XMLTV EPG URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            DesktopPlaylistType.XTREAM_CODES -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            DesktopPlaylistType.STALKER_PORTAL -> OutlinedTextField(value = mac, onValueChange = { mac = it }, label = { Text("MAC Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Button(
            enabled = !isSyncing && name.isNotBlank() && url.isNotBlank(),
            onClick = {
                onAddAndSync(
                    DesktopPlaylist(
                        id = DesktopPlaylistFetcher.newId(),
                        name = name.trim(),
                        type = type,
                        url = url.trim(),
                        username = username.ifBlank { null },
                        password = password.ifBlank { null },
                        macAddress = mac.ifBlank { null },
                        epgUrl = epgUrl.ifBlank { null },
                    ),
                )
                name = ""; url = ""; username = ""; password = ""; mac = ""; epgUrl = ""
            },
        ) {
            Text(if (isSyncing) "Syncing..." else "Add & Sync Playlist")
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(playlists, key = { it.id }) { pl ->
                val count = channels.count { it.playlistId == pl.id }
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("${pl.name} (${pl.type.name})", fontWeight = FontWeight.Bold)
                            Text("$count channels", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                        }
                        Row {
                            IconButton(onClick = { onAddAndSync(pl) }, enabled = !isSyncing) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                            }
                            IconButton(onClick = { onDelete(pl.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}
