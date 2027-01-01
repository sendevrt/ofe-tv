package com.ofetv.feature.mobile

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.PlaylistType
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.model.WatchlistIcon
import com.ofetv.core.data.preferences.AccentTheme
import com.ofetv.core.data.preferences.BufferProfile
import com.ofetv.core.data.preferences.VideoQualityCap
import com.ofetv.core.data.update.AppUpdateChecker
import com.ofetv.core.player.LocalInPictureInPictureMode
import com.ofetv.core.player.OfeBrandLogoMark
import com.ofetv.core.player.OfeDesignTokens
import com.ofetv.core.player.OfeVideoSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MobileTab(val label: String, val icon: ImageVector) {
    LIVE_TV("Live", Icons.Default.LiveTv),
    EPG("Guide", Icons.Default.CalendarMonth),
    VOD("VOD", Icons.Default.Movie),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.PlaylistAdd),
    SETTINGS("Settings", Icons.Default.Settings),
}

@Composable
fun MobileAppShell(
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
    libraryViewModel: MobileLibraryViewModel = hiltViewModel(),
) {
    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val accentColor = Color(libraryState.appPreferences.accentTheme.primaryArgb)

    val colorScheme = darkColorScheme(
        primary = accentColor,
        onPrimary = Color(0xFF082F49),
        background = OfeDesignTokens.BgCanvas,
        surface = OfeDesignTokens.BgSurface,
        onBackground = OfeDesignTokens.TextPrimary,
        onSurface = OfeDesignTokens.TextPrimary,
    )

    var selectedTabName by rememberSaveable { mutableStateOf(MobileTab.LIVE_TV.name) }
    val selectedTab = runCatching { MobileTab.valueOf(selectedTabName) }.getOrDefault(MobileTab.LIVE_TV)
    val inPipMode = LocalInPictureInPictureMode.current
    val context = LocalContext.current

    var editingWatchlist by remember { mutableStateOf<Watchlist?>(null) }
    var showCreateWatchlistDialog by remember { mutableStateOf(false) }
    var pendingExportM3uContent by remember { mutableStateOf<String?>(null) }
    val ioScope = rememberCoroutineScope()

    val saveM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        val content = pendingExportM3uContent
        pendingExportM3uContent = null
        if (uri != null && content != null) {
            ioScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open destination file")
                    }
                }
                result.onSuccess {
                    libraryViewModel.setStatusMessage("Exported watchlist .m3u successfully.")
                }.onFailure { err ->
                    libraryViewModel.setStatusMessage("Export failed: ${err.message ?: "Unknown error"}")
                }
            }
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            val active = libraryState.activeChannel
            when {
                !disclaimerAccepted -> MobileLegalDisclaimerScreen(onAccept = onAcceptDisclaimer)
                active != null && (!libraryState.isPlayerMinimized || inPipMode) -> {
                    val programs = active.epgChannelId?.let { libraryState.epgByChannel[it] }.orEmpty()
                    MobilePlayerScreen(
                        channel = active,
                        allChannels = libraryState.visibleLiveChannels,
                        zapFilterMode = libraryState.zapFilterMode,
                        hasPreviousChannel = libraryState.previousChannel != null,
                        epgByChannel = libraryState.epgByChannel,
                        playbackState = libraryState.playbackState,
                        epgPrograms = programs,
                        isRecording = libraryState.activeRecordingId != null,
                        videoSurface = { mod ->
                            OfeVideoSurface(
                                player = libraryViewModel.exoPlayer,
                                aspectRatioMode = libraryState.playbackState.aspectRatioMode,
                                modifier = mod,
                            )
                        },
                        onSelectChannel = libraryViewModel::playChannel,
                        onChangeZapFilter = libraryViewModel::setZapFilterMode,
                        onRecallLastChannel = libraryViewModel::recallLastChannel,
                        onZapPrevious = libraryViewModel::zapPrevious,
                        onZapNext = libraryViewModel::zapNext,
                        onTogglePlayPause = libraryViewModel::togglePlayPause,
                        onRetry = libraryViewModel::retryCurrentChannel,
                        onSeekBackward = libraryViewModel::seekBackward,
                        onSeekForward = libraryViewModel::seekForward,
                        onToggleRecord = libraryViewModel::toggleRecordCurrentChannel,
                        onCastChannel = libraryViewModel::castCurrentChannel,
                        onCycleSleepTimer = libraryViewModel::cycleSleepTimer,
                        onCycleAspectRatio = libraryViewModel::cycleAspectRatio,
                        onSetAspectRatioMode = libraryViewModel::setAspectRatioMode,
                        onToggleFavorite = { libraryViewModel.toggleFavorite(active) },
                        onAddToWatchlist = { libraryViewModel.openWatchlistPicker(active) },
                        onSelectVideoQualityCap = libraryViewModel::setVideoQualityCap,
                        onSelectVideoTrack = libraryViewModel::selectVideoTrack,
                        onSelectAudio = libraryViewModel::selectAudioTrack,
                        onSelectSubtitle = libraryViewModel::selectSubtitleTrack,
                        onMinimizeToMiniPlayer = libraryViewModel::minimizePlayer,
                        onStopAndClose = libraryViewModel::stopPlayback,
                    )
                }
                else -> MobileMainContent(
                    state = libraryState,
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTabName = it.name },
                    miniVideoSurface = if (active != null) {
                        { mod ->
                            OfeVideoSurface(
                                player = libraryViewModel.exoPlayer,
                                aspectRatioMode = libraryState.playbackState.aspectRatioMode,
                                modifier = mod,
                            )
                        }
                    } else null,
                    onExpandMiniPlayer = libraryViewModel::expandPlayer,
                    onTogglePlayPause = libraryViewModel::togglePlayPause,
                    onZapNext = libraryViewModel::zapNext,
                    onStopMiniPlayer = libraryViewModel::stopPlayback,
                    onSelectGroup = libraryViewModel::selectGroup,
                    onSelectWatchlist = libraryViewModel::selectWatchlist,
                    onOpenWatchlistPicker = libraryViewModel::openWatchlistPicker,
                    onCreateWatchlistClick = { showCreateWatchlistDialog = true },
                    onEditWatchlistClick = { editingWatchlist = it },
                    onMoveWatchlistItem = libraryViewModel::moveWatchlistItem,
                    onRemoveWatchlistItem = libraryViewModel::removeChannelFromWatchlist,
                    onDeleteWatchlist = libraryViewModel::deleteWatchlist,
                    onExportWatchlistM3u = { watchlistId ->
                        libraryViewModel.exportWatchlistM3u(watchlistId) { fileName, content ->
                            pendingExportM3uContent = content
                            runCatching { saveM3uLauncher.launch(fileName) }.onFailure {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, fileName)
                                    putExtra(Intent.EXTRA_TEXT, content)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "Export $fileName")) }
                            }
                        }
                    },
                    onSearchQueryChange = libraryViewModel::updateSearchQuery,
                    onPlayChannel = libraryViewModel::playChannel,
                    onAddPlaylist = libraryViewModel::addAndSyncPlaylist,
                    onSyncPlaylist = libraryViewModel::syncPlaylist,
                    onTogglePlaylist = libraryViewModel::togglePlaylist,
                    onDeletePlaylist = libraryViewModel::deletePlaylist,
                    onSelectTheme = libraryViewModel::setAccentTheme,
                    onSelectVideoQualityCap = libraryViewModel::setVideoQualityCap,
                    onSelectBufferProfile = libraryViewModel::setBufferProfile,
                    onToggleParental = libraryViewModel::toggleParentalControl,
                    onExportBackup = libraryViewModel::exportBackup,
                    onCheckForUpdates = libraryViewModel::checkForUpdates,
                    onInstallUpdate = libraryViewModel::installAvailableUpdate,
                )
            }

            libraryState.watchlistPickerChannel?.let { pickerCh ->
                MobileAddToWatchlistDialog(
                    channel = pickerCh,
                    watchlists = libraryState.watchlists,
                    memberWatchlistIds = libraryState.watchlistPickerMemberIds,
                    onToggleWatchlist = { wlId -> libraryViewModel.toggleChannelInWatchlist(wlId, pickerCh) },
                    onRequestCreateWatchlist = { showCreateWatchlistDialog = true },
                    onDismiss = libraryViewModel::closeWatchlistPicker,
                )
            }

            if (showCreateWatchlistDialog) {
                MobileWatchlistEditorDialog(
                    initial = null,
                    onDismiss = { showCreateWatchlistDialog = false },
                    onSave = { name, icon, colorArgb ->
                        libraryViewModel.createWatchlist(name, icon, colorArgb)
                    },
                )
            }

            editingWatchlist?.let { wl ->
                MobileWatchlistEditorDialog(
                    initial = wl,
                    onDismiss = { editingWatchlist = null },
                    onSave = { name, icon, colorArgb ->
                        libraryViewModel.updateWatchlist(wl.id, name, icon, colorArgb)
                    },
                )
            }
        }
    }
}

@Composable
private fun MobileLegalDisclaimerScreen(onAccept: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OfeBrandLogoMark(modifier = Modifier.size(52.dp))
                    Column {
                        Text(
                            text = "OFE TV",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "STREAM  •  WATCH  •  REPEAT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = "OFE TV is strictly a media player application. It does not provide, " +
                        "host, or include any television channels, playlists, EPG feeds, or media content.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "You are solely responsible for supplying your own legal media sources " +
                        "and complying with applicable copyright laws. Anonymous app usage, crash, " +
                        "and performance diagnostics (never playlists, credentials, or viewing history) " +
                        "are collected to improve stability. Distributed under GNU GPL v3.0 without warranty.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAccept,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("I Understand and Accept")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MobileMainContent(
    state: MobileLibraryUiState,
    selectedTab: MobileTab,
    onSelectTab: (MobileTab) -> Unit,
    miniVideoSurface: (@Composable (Modifier) -> Unit)?,
    onExpandMiniPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onZapNext: () -> Unit,
    onStopMiniPlayer: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onSelectWatchlist: (Long?) -> Unit,
    onOpenWatchlistPicker: (Channel) -> Unit,
    onCreateWatchlistClick: () -> Unit,
    onEditWatchlistClick: (Watchlist) -> Unit,
    onMoveWatchlistItem: (Long, String, Boolean) -> Unit,
    onRemoveWatchlistItem: (Long, String) -> Unit,
    onDeleteWatchlist: (Long) -> Unit,
    onExportWatchlistM3u: (Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onAddPlaylist: (String, PlaylistType, String, String?, String?, String?, String?) -> Unit,
    onSyncPlaylist: (Long) -> Unit,
    onTogglePlaylist: (Long, Boolean) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onSelectTheme: (AccentTheme) -> Unit,
    onSelectVideoQualityCap: (VideoQualityCap) -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onToggleParental: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val useNavigationRail = LocalConfiguration.current.screenWidthDp >= 600

    val miniPlayerBar: @Composable () -> Unit = {
        val active = state.activeChannel
        if (active != null && miniVideoSurface != null) {
            val now = System.currentTimeMillis()
            val prog = active.epgChannelId
                ?.let { state.epgByChannel[it] }
                ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .background(OfeDesignTokens.BgSurface)
                    .border(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    .clickable { onExpandMiniPlayer() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black),
                ) {
                    miniVideoSurface(Modifier.fillMaxSize())
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${active.channelNumber}. ${active.name}",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = prog?.title ?: active.groupTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        if (state.playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                    )
                }
                IconButton(onClick = onZapNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next Channel")
                }
                IconButton(onClick = onStopMiniPlayer) {
                    Icon(Icons.Default.Close, contentDescription = "Stop")
                }
            }
        }
    }

    Scaffold(
        topBar = {
            if (!useNavigationRail) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OfeBrandLogoMark(modifier = Modifier.size(30.dp))
                            Text(
                                text = "OFE TV — ${selectedTab.label}",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (!useNavigationRail) {
                Column {
                    miniPlayerBar()
                    NavigationBar {
                        MobileTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = tab == selectedTab,
                                onClick = { onSelectTab(tab) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (useNavigationRail) {
                NavigationRail(containerColor = OfeDesignTokens.BgSurface) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OfeBrandLogoMark(modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    MobileTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = tab == selectedTab,
                            onClick = { onSelectTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
            when (selectedTab) {
                MobileTab.PLAYLISTS -> {
                    MobilePlaylistsPane(
                        state = state,
                        onAddPlaylist = onAddPlaylist,
                        onSyncPlaylist = onSyncPlaylist,
                        onTogglePlaylist = onTogglePlaylist,
                        onDeletePlaylist = onDeletePlaylist,
                    )
                }
                MobileTab.LIVE_TV -> {
                    state.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (state.liveChannels.isEmpty()) {
                        Text(
                            text = "No playlists configured yet. Tap Playlists to add an M3U, Xtream Codes, or Stalker source.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF94A3B8),
                        )
                    } else {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text("Search channels...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        val groups = listOf(MobileLibraryUiState.GROUP_ALL, MobileLibraryUiState.GROUP_FAVORITES) + state.groups
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(groups, key = { "grp_$it" }) { group ->
                                FilterChip(
                                    selected = state.selectedWatchlistId == null && state.selectedGroup == group,
                                    onClick = { onSelectGroup(group) },
                                    label = { Text(group) },
                                )
                            }
                            items(state.watchlists, key = { "wl_${it.id}" }) { wl ->
                                val wlColor = Color(wl.colorArgb)
                                FilterChip(
                                    selected = state.selectedWatchlistId == wl.id,
                                    onClick = { onSelectWatchlist(wl.id) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = watchlistIconVector(wl.icon),
                                            contentDescription = null,
                                            tint = wlColor,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("${wl.name} (${wl.itemCount})") },
                                )
                            }
                            item(key = "wl_new") {
                                FilterChip(
                                    selected = false,
                                    onClick = onCreateWatchlistClick,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "New Watchlist",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("New List") },
                                )
                            }
                        }

                        val activeWatchlist = state.watchlists.firstOrNull { it.id == state.selectedWatchlistId }
                        if (activeWatchlist != null && state.searchQuery.isBlank()) {
                            MobileSelectedWatchlistView(
                                watchlist = activeWatchlist,
                                channels = state.selectedWatchlistChannels,
                                onPlayChannel = onPlayChannel,
                                onMoveItem = { url, up -> onMoveWatchlistItem(activeWatchlist.id, url, up) },
                                onRemoveItem = { url -> onRemoveWatchlistItem(activeWatchlist.id, url) },
                                onEditWatchlist = { onEditWatchlistClick(activeWatchlist) },
                                onExportM3u = { onExportWatchlistM3u(activeWatchlist.id) },
                                onDeleteWatchlist = { onDeleteWatchlist(activeWatchlist.id) },
                            )
                        } else {
                        val now = System.currentTimeMillis()
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.filteredLiveChannels, key = { it.id }) { channel ->
                                val nowProgram = channel.epgChannelId
                                    ?.let { state.epgByChannel[it] }
                                    ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayChannel(channel) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        MobileChannelAvatar(
                                            channel = channel,
                                            accent = MaterialTheme.colorScheme.primary,
                                            sizeDp = 40,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${channel.channelNumber}. ${channel.name}",
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = nowProgram?.title ?: channel.groupTitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF94A3B8),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (channel.isFavorite) {
                                            Icon(
                                                imageVector = Icons.Default.Favorite,
                                                contentDescription = "Favorite",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        IconButton(onClick = { onOpenWatchlistPicker(channel) }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                                contentDescription = "Add to Watchlist",
                                                tint = Color(0xFF94A3B8),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
                MobileTab.EPG -> {
                    val now = System.currentTimeMillis()
                    if (state.liveChannels.isEmpty()) {
                        Text(
                            text = "Add a playlist with an XMLTV guide to view schedules.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF94A3B8),
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.liveChannels, key = { it.id }) { channel ->
                                val programs = channel.epgChannelId?.let { state.epgByChannel[it] }.orEmpty()
                                val current = programs.firstOrNull { now in it.startEpochMs..it.endEpochMs }
                                val next = programs.firstOrNull { it.startEpochMs >= (current?.endEpochMs ?: now) }

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayChannel(channel) },
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(text = channel.name, fontWeight = FontWeight.Bold)
                                        if (current != null) {
                                            Text(
                                                text = "Now: ${current.title} (${timeFormat.format(Date(current.startEpochMs))})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        } else {
                                            Text(
                                                text = "No current EPG entry",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF64748B),
                                            )
                                        }
                                        next?.let {
                                            Text(
                                                text = "Next: ${it.title} (${timeFormat.format(Date(it.startEpochMs))})",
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
                MobileTab.VOD -> {
                    val vodItems = state.movies + state.series
                    if (vodItems.isEmpty()) {
                        Text(
                            text = "No movies or series loaded from your playlists yet.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF94A3B8),
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(vodItems, key = { it.id }) { item ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayChannel(item) },
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(text = item.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${item.mediaType.name} • ${item.groupTitle}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF94A3B8),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                MobileTab.SETTINGS -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        OfeBrandLogoMark(modifier = Modifier.size(44.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Installed Version",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = OfeDesignTokens.TextMuted,
                                            )
                                            Text(
                                                text = "OFE TV v${AppUpdateChecker.CURRENT_APP_VERSION}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = "Android Mobile • GNU GPL v3.0",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OfeDesignTokens.TextMuted,
                                            )
                                        }
                                    }
                                    Button(onClick = onCheckForUpdates) { Text("Check Updates") }
                                }
                            }
                        }
                        item {
                            state.statusMessage?.let { msg ->
                                Text(text = msg, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        item {
                            Text("Accent Theme", fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(AccentTheme.entries, key = { it.name }) { theme ->
                                    FilterChip(
                                        selected = state.appPreferences.accentTheme == theme,
                                        onClick = { onSelectTheme(theme) },
                                        label = { Text(theme.label) },
                                    )
                                }
                            }
                        }
                        item {
                            Text("Max Video Quality (Data Saver)", fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(VideoQualityCap.entries, key = { it.name }) { cap ->
                                    FilterChip(
                                        selected = state.appPreferences.videoQualityCap == cap,
                                        onClick = { onSelectVideoQualityCap(cap) },
                                        label = { Text(cap.label) },
                                    )
                                }
                            }
                        }
                        item {
                            Text("Network Buffer Profile", fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(BufferProfile.entries, key = { it.name }) { profile ->
                                    FilterChip(
                                        selected = state.appPreferences.bufferProfile == profile,
                                        onClick = { onSelectBufferProfile(profile) },
                                        label = { Text(profile.label) },
                                    )
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Parental Controls")
                                Switch(
                                    checked = state.appPreferences.parentalControlEnabled,
                                    onCheckedChange = onToggleParental,
                                )
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onExportBackup) { Text("Export Backup") }
                                Button(onClick = onCheckForUpdates) { Text("Check Updates") }
                            }
                            if (state.updateInfo?.isUpdateAvailable == true && state.updateInfo.apkDownloadUrl != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(onClick = onInstallUpdate, modifier = Modifier.fillMaxWidth()) {
                                    Text("Install v${state.updateInfo.latestVersion}")
                                }
                            }
                        }
                        item {
                            Text(
                                text = "OFE TV v${AppUpdateChecker.CURRENT_APP_VERSION} • GNU GPL v3.0.\n" +
                                    "Media player only — no content or playlists are included.\n" +
                                    "Cached EPG programs: ${state.epgProgramCount} • Recordings: ${state.recordings.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }
                }
            }
                }
                if (useNavigationRail) {
                    miniPlayerBar()
                }
            }
        }
    }
}

@Composable
private fun MobilePlaylistsPane(
    state: MobileLibraryUiState,
    onAddPlaylist: (String, PlaylistType, String, String?, String?, String?, String?) -> Unit,
    onSyncPlaylist: (Long) -> Unit,
    onTogglePlaylist: (Long, Boolean) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
) {
    var selectedType by remember { mutableStateOf(PlaylistType.M3U) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var macAddress by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            state.statusMessage?.let { msg ->
                Text(text = msg, color = MaterialTheme.colorScheme.primary)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaylistType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = {
                            Text(
                                when (type) {
                                    PlaylistType.M3U -> "M3U"
                                    PlaylistType.XTREAM_CODES -> "Xtream"
                                    PlaylistType.STALKER_PORTAL -> "Stalker"
                                },
                            )
                        },
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (selectedType == PlaylistType.M3U) "M3U URL" else "Server / Portal URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                when (selectedType) {
                    PlaylistType.M3U -> {
                        OutlinedTextField(
                            value = epgUrl,
                            onValueChange = { epgUrl = it },
                            label = { Text("Optional XMLTV EPG URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    PlaylistType.XTREAM_CODES -> {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    PlaylistType.STALKER_PORTAL -> {
                        OutlinedTextField(
                            value = macAddress,
                            onValueChange = { macAddress = it },
                            label = { Text("MAC Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Button(
                    onClick = {
                        onAddPlaylist(
                            name,
                            selectedType,
                            url,
                            username.ifBlank { null },
                            password.ifBlank { null },
                            macAddress.ifBlank { null },
                            epgUrl.ifBlank { null },
                        )
                        name = ""
                        url = ""
                        username = ""
                        password = ""
                        macAddress = ""
                        epgUrl = ""
                    },
                    enabled = !state.isSyncing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.isSyncing) "Syncing..." else "Add & Sync Playlist")
                }
            }
        }

        items(state.playlists, key = { it.id }) { playlist ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = playlist.name, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${playlist.type.name} • ${playlist.channelCount} channels",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = playlist.isEnabled,
                            onCheckedChange = { onTogglePlaylist(playlist.id, it) },
                        )
                        IconButton(
                            onClick = { onSyncPlaylist(playlist.id) },
                            enabled = !state.isSyncing,
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Sync")
                        }
                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }
}
