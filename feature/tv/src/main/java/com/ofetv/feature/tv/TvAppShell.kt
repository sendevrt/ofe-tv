package com.ofetv.feature.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import coil.compose.AsyncImage
import com.ofetv.core.data.db.RecordingEntity
import com.ofetv.core.data.db.WatchHistoryEntity
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.model.PlaylistType
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.preferences.AccentTheme
import com.ofetv.core.data.preferences.BufferProfile
import com.ofetv.core.data.preferences.DecoderMode
import com.ofetv.core.data.preferences.SmbConfig
import com.ofetv.core.data.preferences.VideoQualityCap
import com.ofetv.core.data.update.AppUpdateChecker
import com.ofetv.core.player.OfeBrandLogoMark
import com.ofetv.core.player.OfeDesignTokens
import com.ofetv.core.player.OfeVideoSurface
import kotlinx.coroutines.delay

private enum class TvSection(val label: String, val icon: ImageVector) {
    LIVE_TV("Live TV", Icons.Default.LiveTv),
    WATCHLISTS("Watchlists", Icons.AutoMirrored.Filled.PlaylistPlay),
    EPG("TV Guide", Icons.Default.CalendarMonth),
    MULTIVIEW("Multiview", Icons.Default.GridView),
    MOVIES("Movies", Icons.Default.Movie),
    SERIES("Series", Icons.Default.Tv),
    SEARCH("Search", Icons.Default.Search),
    RECORDINGS("Recordings", Icons.Default.FiberManualRecord),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.PlaylistAdd),
    SETTINGS("Settings & Legal", Icons.Default.Settings),
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvAppShell(
    disclaimerAccepted: Boolean,
    onAcceptDisclaimer: () -> Unit,
    libraryViewModel: TvLibraryViewModel = hiltViewModel(),
) {
    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val accentColor = Color(libraryState.appPreferences.accentTheme.primaryArgb)
    var hasAutoPlayed by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf(TvSection.LIVE_TV) }
    var showCreateWatchlistDialog by remember { mutableStateOf(false) }
    var editingWatchlist by remember { mutableStateOf<Watchlist?>(null) }

    LaunchedEffect(
        disclaimerAccepted,
        libraryState.appPreferences.autoPlayLastChannel,
        libraryState.recentHistory.size,
    ) {
        if (!hasAutoPlayed &&
            disclaimerAccepted &&
            libraryState.appPreferences.autoPlayLastChannel &&
            libraryState.activeChannel == null &&
            libraryState.recentHistory.isNotEmpty()
        ) {
            hasAutoPlayed = true
            libraryViewModel.playFromHistory(libraryState.recentHistory.first())
        }
    }

    val tvColors = darkColorScheme(
        primary = accentColor,
        onPrimary = Color(0xFF082F49),
        surface = OfeDesignTokens.BgSurface,
        onSurface = OfeDesignTokens.TextPrimary,
        background = OfeDesignTokens.BgCanvas,
        onBackground = OfeDesignTokens.TextPrimary,
    )

    MaterialTheme(colorScheme = tvColors) {
        Surface(modifier = Modifier.fillMaxSize()) {
            val active = libraryState.activeChannel
            when {
                !disclaimerAccepted -> TvLegalDisclaimerScreen(onAccept = onAcceptDisclaimer)
                libraryState.isMultiviewOpen -> {
                    TvMultiviewScreen(
                        multiviewState = libraryState.multiviewState,
                        availableChannels = libraryState.visibleLiveChannels,
                        onAddChannel = libraryViewModel::addChannelToMultiview,
                        onFocusAudio = libraryViewModel::focusMultiviewAudio,
                        onExpandFullscreen = libraryViewModel::playChannel,
                        onRemoveSlot = libraryViewModel::removeMultiviewSlot,
                        onCloseMultiview = libraryViewModel::closeMultiview,
                    )
                }
                active != null && !libraryState.isBrowseOpen -> {
                    val programs = active.epgChannelId?.let { libraryState.epgByChannel[it] }.orEmpty()
                    TvPlayerOverlay(
                        channel = active,
                        allChannels = libraryState.visibleLiveChannels,
                        zapFilterMode = libraryState.zapFilterMode,
                        hasPreviousChannel = libraryState.previousChannel != null,
                        epgByChannel = libraryState.epgByChannel,
                        playbackState = libraryState.playbackState,
                        epgPrograms = programs,
                        isRecording = libraryState.activeRecordingId != null,
                        autoFrameRateEnabled = libraryState.appPreferences.autoFrameRateEnabled,
                        videoSurface = { mod ->
                            OfeVideoSurface(
                                player = libraryViewModel.exoPlayer,
                                aspectRatioMode = libraryState.playbackState.aspectRatioMode,
                                modifier = mod,
                            )
                        },
                        onSelectChannel = libraryViewModel::playChannel,
                        onChangeZapFilter = libraryViewModel::setZapFilterMode,
                        onTuneByNumber = libraryViewModel::tuneByNumber,
                        onRecallLastChannel = libraryViewModel::recallLastChannel,
                        onPlayCatchup = libraryViewModel::playCatchup,
                        onScheduleRecording = libraryViewModel::scheduleProgramRecording,
                        onOpenBrowseSection = { sectionName ->
                            when (sectionName) {
                                "MULTIVIEW" -> {
                                    libraryViewModel.openMultiview(active)
                                    selectedSection = TvSection.MULTIVIEW
                                }
                                "EPG" -> {
                                    selectedSection = TvSection.EPG
                                    libraryViewModel.openBrowseKeepingPlayback()
                                }
                                "MOVIES" -> {
                                    selectedSection = TvSection.MOVIES
                                    libraryViewModel.openBrowseKeepingPlayback()
                                }
                                "PLAYLISTS" -> {
                                    selectedSection = TvSection.PLAYLISTS
                                    libraryViewModel.openBrowseKeepingPlayback()
                                }
                                "SETTINGS" -> {
                                    selectedSection = TvSection.SETTINGS
                                    libraryViewModel.openBrowseKeepingPlayback()
                                }
                                else -> {
                                    selectedSection = TvSection.LIVE_TV
                                    libraryViewModel.openBrowseKeepingPlayback()
                                }
                            }
                        },
                        onZapPrevious = libraryViewModel::zapPrevious,
                        onZapNext = libraryViewModel::zapNext,
                        onTogglePlayPause = libraryViewModel::togglePlayPause,
                        onPlay = libraryViewModel::play,
                        onPause = libraryViewModel::pause,
                        onRetry = libraryViewModel::retryCurrentChannel,
                        onSeekBackward = libraryViewModel::seekBackward,
                        onSeekForward = libraryViewModel::seekForward,
                        onJumpToLive = libraryViewModel::jumpToLiveEdge,
                        onToggleRecord = libraryViewModel::toggleRecordCurrentChannel,
                        onOpenMultiview = { libraryViewModel.openMultiview(active) },
                        onCycleSleepTimer = libraryViewModel::cycleSleepTimer,
                        onCycleAspectRatio = libraryViewModel::cycleAspectRatio,
                        onToggleFavorite = { libraryViewModel.toggleFavorite(active) },
                        onAddToWatchlist = { libraryViewModel.openWatchlistPicker(active) },
                        onSelectVideoQualityCap = libraryViewModel::setVideoQualityCap,
                        onSelectVideoTrack = libraryViewModel::selectVideoTrack,
                        onSelectAudio = libraryViewModel::selectAudioTrack,
                        onSelectSubtitle = libraryViewModel::selectSubtitleTrack,
                        onOpenHomeKeepPlaying = libraryViewModel::openBrowseKeepingPlayback,
                        onStopAndExit = libraryViewModel::stopPlayback,
                    )
                }
                else -> TvMainContent(
                    state = libraryState,
                    selectedSection = selectedSection,
                    previewVideoSurface = if (active != null) {
                        { mod ->
                            OfeVideoSurface(
                                player = libraryViewModel.exoPlayer,
                                aspectRatioMode = libraryState.playbackState.aspectRatioMode,
                                modifier = mod,
                            )
                        }
                    } else null,
                    onReturnToFullscreen = libraryViewModel::returnToFullscreenPlayer,
                    onStopActivePlayback = libraryViewModel::stopPlayback,
                    onSelectSection = { selectedSection = it },
                    onSelectGroup = libraryViewModel::selectGroup,
                    onSearchQueryChange = libraryViewModel::updateSearchQuery,
                    onPlayChannel = libraryViewModel::playChannel,
                    onPlayFromHistory = libraryViewModel::playFromHistory,
                    onPlayCatchup = libraryViewModel::playCatchup,
                    onScheduleRecording = libraryViewModel::scheduleProgramRecording,
                    onOpenMultiview = { libraryViewModel.openMultiview() },
                    onPlayRecording = libraryViewModel::playRecording,
                    onStopRecording = libraryViewModel::stopRecording,
                    onDeleteRecording = libraryViewModel::deleteRecording,
                    onSetParentalPin = libraryViewModel::setParentalPin,
                    onToggleParental = libraryViewModel::toggleParentalControl,
                    onToggleGroupLocked = libraryViewModel::toggleGroupLocked,
                    onExportBackup = libraryViewModel::exportBackup,
                    onRestoreBackup = libraryViewModel::restoreBackup,
                    onSelectTheme = libraryViewModel::setAccentTheme,
                    onToggleAutoFrameRate = libraryViewModel::toggleAutoFrameRate,
                    onCheckForUpdates = libraryViewModel::checkForUpdates,
                    onInstallUpdate = libraryViewModel::installAvailableUpdate,
                    onSaveSmbConfig = libraryViewModel::saveSmbConfig,
                    onTestSmbConfig = libraryViewModel::testSmbConnection,
                    onSaveTmdbKey = libraryViewModel::saveTmdbApiKey,
                    onSelectDecoderMode = libraryViewModel::setDecoderMode,
                    onSelectBufferProfile = libraryViewModel::setBufferProfile,
                    onSelectVideoQualityCap = libraryViewModel::setVideoQualityCap,
                    onAdjustEpgOffset = libraryViewModel::adjustEpgOffset,
                    onToggleAutoPlayLast = libraryViewModel::toggleAutoPlayLastChannel,
                    onToggleStartOnBoot = libraryViewModel::toggleStartOnBoot,
                    onRestoreHiddenChannels = libraryViewModel::unhideAllChannels,
                    onAddPlaylist = libraryViewModel::addAndSyncPlaylist,
                    onSyncPlaylist = libraryViewModel::syncPlaylist,
                    onTogglePlaylist = libraryViewModel::togglePlaylist,
                    onDeletePlaylist = libraryViewModel::deletePlaylist,
                    onSelectWatchlist = libraryViewModel::selectWatchlist,
                    onOpenWatchlistPicker = libraryViewModel::openWatchlistPicker,
                    onCreateWatchlistClick = { showCreateWatchlistDialog = true },
                    onEditWatchlistClick = { editingWatchlist = it },
                    onExportWatchlistM3u = libraryViewModel::exportWatchlistM3u,
                    onDeleteWatchlist = libraryViewModel::deleteWatchlist,
                    onMoveWatchlistItem = libraryViewModel::moveWatchlistItem,
                    onRemoveWatchlistItem = libraryViewModel::removeChannelFromWatchlist,
                )
            }

            libraryState.watchlistPickerChannel?.let { pickerCh ->
                TvAddToWatchlistDialog(
                    channel = pickerCh,
                    watchlists = libraryState.watchlists,
                    memberWatchlistIds = libraryState.watchlistPickerMemberIds,
                    onToggleWatchlist = { wlId -> libraryViewModel.toggleChannelInWatchlist(wlId, pickerCh) },
                    onRequestCreateWatchlist = { showCreateWatchlistDialog = true },
                    onDismiss = libraryViewModel::closeWatchlistPicker,
                )
            }

            if (showCreateWatchlistDialog) {
                TvWatchlistEditorDialog(
                    initial = null,
                    onDismiss = { showCreateWatchlistDialog = false },
                    onSave = { name, icon, colorArgb ->
                        libraryViewModel.createWatchlist(name, icon, colorArgb)
                    },
                )
            }

            editingWatchlist?.let { wl ->
                TvWatchlistEditorDialog(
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

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvLegalDisclaimerScreen(onAccept: () -> Unit) {
    val acceptFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        acceptFocusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF020617))
            .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .background(Color(0xFF0F172A))
                .padding(36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OfeBrandLogoMark(modifier = Modifier.size(54.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = "Welcome to OFE TV — Legal Notice",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF8FAFC),
                    )
                    Text(
                        text = "STREAM  •  WATCH  •  REPEAT",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF94A3B8),
                    )
                }
            }

            Text(
                text = "OFE TV is strictly a media player application. It does not provide, host, " +
                    "or include any television channels, playlists, EPG feeds, or media content.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFCBD5E1),
            )

            Text(
                text = "You are solely responsible for adding your own legally obtained playlists " +
                    "and complying with all applicable copyright and broadcasting laws. " +
                    "OFE TV collects anonymous app usage, crash, and performance diagnostics " +
                    "(never playlists, credentials, or viewing history) to improve stability. " +
                    "Distributed under the GNU GPL v3.0 without warranty.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onAccept,
                modifier = Modifier.focusRequester(acceptFocusRequester),
            ) {
                Text("I Understand and Accept")
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvMainContent(
    state: TvLibraryUiState,
    selectedSection: TvSection,
    previewVideoSurface: (@Composable (Modifier) -> Unit)?,
    onReturnToFullscreen: () -> Unit,
    onStopActivePlayback: () -> Unit,
    onSelectSection: (TvSection) -> Unit,
    onSelectGroup: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onPlayFromHistory: (WatchHistoryEntity) -> Unit,
    onPlayCatchup: (Channel, EpgProgram) -> Unit,
    onScheduleRecording: (Channel, EpgProgram) -> Unit,
    onOpenMultiview: () -> Unit,
    onPlayRecording: (RecordingEntity) -> Unit,
    onStopRecording: (Long) -> Unit,
    onDeleteRecording: (Long) -> Unit,
    onSetParentalPin: (String) -> Unit,
    onToggleParental: (Boolean) -> Unit,
    onToggleGroupLocked: (String) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: (String) -> Unit,
    onSelectTheme: (AccentTheme) -> Unit,
    onToggleAutoFrameRate: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onSaveSmbConfig: (SmbConfig) -> Unit,
    onTestSmbConfig: (SmbConfig) -> Unit,
    onSaveTmdbKey: (String) -> Unit,
    onSelectDecoderMode: (DecoderMode) -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onSelectVideoQualityCap: (VideoQualityCap) -> Unit,
    onAdjustEpgOffset: (Int) -> Unit,
    onToggleAutoPlayLast: (Boolean) -> Unit,
    onToggleStartOnBoot: (Boolean) -> Unit,
    onRestoreHiddenChannels: () -> Unit,
    onAddPlaylist: (String, PlaylistType, String, String?, String?, String?, String?) -> Unit,
    onSyncPlaylist: (Long) -> Unit,
    onTogglePlaylist: (Long, Boolean) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onSelectWatchlist: (Long) -> Unit,
    onOpenWatchlistPicker: (Channel) -> Unit,
    onCreateWatchlistClick: () -> Unit,
    onEditWatchlistClick: (Watchlist) -> Unit,
    onExportWatchlistM3u: (Long) -> Unit,
    onDeleteWatchlist: (Long) -> Unit,
    onMoveWatchlistItem: (Long, String, Boolean) -> Unit,
    onRemoveWatchlistItem: (Long, String) -> Unit,
) {
    // Back in Browse: if live video is playing in the hero preview, return to fullscreen immediately.
    // Otherwise return to Live TV tab first before allowing app exit.
    BackHandler(enabled = state.activeChannel != null || selectedSection != TvSection.LIVE_TV) {
        if (state.activeChannel != null) {
            onReturnToFullscreen()
        } else {
            onSelectSection(TvSection.LIVE_TV)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(OfeDesignTokens.BgCanvas),
    ) {
        Column(
            modifier = Modifier
                .width(230.dp)
                .fillMaxHeight()
                .background(Color(0xFF0F172A))
                .padding(horizontal = 14.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OfeBrandLogoMark(modifier = Modifier.size(38.dp))
                Column {
                    Text(
                        text = "OFE TV",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "v${AppUpdateChecker.CURRENT_APP_VERSION} • Android TV",
                        style = MaterialTheme.typography.labelSmall,
                        color = OfeDesignTokens.TextMuted,
                    )
                }
            }

            TvSection.entries.forEach { section ->
                val isSelected = section == selectedSection
                Button(
                    onClick = { onSelectSection(section) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = section.icon, contentDescription = section.label)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = section.label,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live Hero Preview Bar whenever a stream is active while browsing!
            if (state.activeChannel != null && previewVideoSurface != null) {
                val activeCh = state.activeChannel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(OfeDesignTokens.BgSurface, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(148.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black),
                    ) {
                        previewVideoSurface(Modifier.fillMaxSize())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOW PLAYING",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${activeCh.channelNumber}. ${activeCh.name}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = OfeDesignTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activeCh.groupTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = OfeDesignTokens.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(onClick = onReturnToFullscreen) {
                        Text("Fullscreen")
                    }
                    Button(onClick = onStopActivePlayback) {
                        Text("Stop")
                    }
                }
            }

            Text(
                text = selectedSection.label,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = OfeDesignTokens.TextPrimary,
            )

            when (selectedSection) {
                TvSection.LIVE_TV -> {
                    TvLiveChannelsPane(
                        state = state,
                        onSelectGroup = onSelectGroup,
                        onPlayChannel = onPlayChannel,
                        onPlayFromHistory = onPlayFromHistory,
                        onOpenWatchlistPicker = onOpenWatchlistPicker,
                    )
                }
                TvSection.WATCHLISTS -> {
                    TvWatchlistsPane(
                        state = state,
                        onSelectWatchlist = onSelectWatchlist,
                        onCreateWatchlistClick = onCreateWatchlistClick,
                        onEditWatchlistClick = onEditWatchlistClick,
                        onExportWatchlistM3u = onExportWatchlistM3u,
                        onDeleteWatchlist = onDeleteWatchlist,
                        onPlayChannel = onPlayChannel,
                        onMoveItem = onMoveWatchlistItem,
                        onRemoveItem = onRemoveWatchlistItem,
                    )
                }
                TvSection.EPG -> {
                    TvEpgGrid(
                        channels = state.filteredLiveChannels,
                        epgByChannel = state.epgByChannel,
                        onSelectChannel = onPlayChannel,
                        onPlayCatchup = onPlayCatchup,
                        onScheduleRecording = onScheduleRecording,
                    )
                }
                TvSection.MULTIVIEW -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Watch up to 4 live channels simultaneously with independent audio focus.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF94A3B8),
                        )
                        Button(onClick = onOpenMultiview) {
                            Text("Launch Multiview Grid")
                        }
                    }
                }
                TvSection.MOVIES -> {
                    TvVodListPane(
                        items = state.movies,
                        emptyMessage = "No movies found in your playlists yet.",
                        onPlay = onPlayChannel,
                    )
                }
                TvSection.SERIES -> {
                    TvVodListPane(
                        items = state.series,
                        emptyMessage = "No series found in your playlists yet.",
                        onPlay = onPlayChannel,
                    )
                }
                TvSection.SEARCH -> {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = { Text("Search channels, movies, or categories") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TvVodListPane(
                        items = state.searchResults,
                        emptyMessage = if (state.searchQuery.isBlank()) {
                            "Type a query to search across all enabled playlists."
                        } else {
                            "No matches for \"${state.searchQuery}\"."
                        },
                        onPlay = onPlayChannel,
                    )
                }
                TvSection.PLAYLISTS -> {
                    TvPlaylistsPane(
                        state = state,
                        onAddPlaylist = onAddPlaylist,
                        onSyncPlaylist = onSyncPlaylist,
                        onTogglePlaylist = onTogglePlaylist,
                        onDeletePlaylist = onDeletePlaylist,
                    )
                }
                TvSection.RECORDINGS -> {
                    if (state.recordings.isEmpty()) {
                        Text(
                            text = "No DVR recordings yet. Press Rec while watching any live channel to start recording.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF94A3B8),
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.recordings, key = { it.id }) { rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rec.channelName} — ${rec.programTitle}",
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF8FAFC),
                                        )
                                        Text(
                                            text = "${rec.status} • ${rec.bytesWritten / (1024 * 1024)} MB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF94A3B8),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (rec.status == "RECORDING") {
                                            Button(onClick = { onStopRecording(rec.id) }) { Text("Stop") }
                                        } else {
                                            Button(onClick = { onPlayRecording(rec) }) { Text("Play") }
                                        }
                                        Button(onClick = { onDeleteRecording(rec.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                TvSection.SETTINGS -> {
                    TvSettingsPane(
                        state = state,
                        onSetParentalPin = onSetParentalPin,
                        onToggleParental = onToggleParental,
                        onToggleGroupLocked = onToggleGroupLocked,
                        onExportBackup = onExportBackup,
                        onRestoreBackup = onRestoreBackup,
                        onSelectTheme = onSelectTheme,
                        onToggleAutoFrameRate = onToggleAutoFrameRate,
                        onCheckForUpdates = onCheckForUpdates,
                        onInstallUpdate = onInstallUpdate,
                        onSaveSmbConfig = onSaveSmbConfig,
                        onTestSmbConfig = onTestSmbConfig,
                        onSaveTmdbKey = onSaveTmdbKey,
                        onSelectDecoderMode = onSelectDecoderMode,
                        onSelectBufferProfile = onSelectBufferProfile,
                        onSelectVideoQualityCap = onSelectVideoQualityCap,
                        onAdjustEpgOffset = onAdjustEpgOffset,
                        onToggleAutoPlayLast = onToggleAutoPlayLast,
                        onToggleStartOnBoot = onToggleStartOnBoot,
                        onRestoreHiddenChannels = onRestoreHiddenChannels,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvLiveChannelsPane(
    state: TvLibraryUiState,
    onSelectGroup: (String) -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onPlayFromHistory: (WatchHistoryEntity) -> Unit,
    onOpenWatchlistPicker: (Channel) -> Unit,
) {
    if (state.liveChannels.isEmpty()) {
        Text(
            text = "No channels loaded yet. Open Playlists to add an M3U, Xtream Codes, or Stalker Portal source.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFF94A3B8),
        )
        return
    }

    if (state.recentHistory.isNotEmpty()) {
        Text(
            text = "Recently Watched",
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFF94A3B8),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.recentHistory.take(10), key = { it.streamUrl }) { entry ->
                Button(onClick = { onPlayFromHistory(entry) }) {
                    Text(entry.channelName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    val allGroups = listOf(TvLibraryUiState.GROUP_ALL, TvLibraryUiState.GROUP_FAVORITES) + state.groups
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(allGroups, key = { it }) { group ->
            Button(onClick = { onSelectGroup(group) }) {
                Text(
                    text = group,
                    fontWeight = if (state.selectedGroup == group) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }

    val now = System.currentTimeMillis()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.filteredLiveChannels, key = { it.id }) { channel ->
            val currentProgram = channel.epgChannelId
                ?.let { state.epgByChannel[it] }
                ?.firstOrNull { now in it.startEpochMs..it.endEpochMs }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            Button(
                onClick = { onPlayChannel(channel) },
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        TvChannelAvatar(channel = channel, accent = MaterialTheme.colorScheme.primary, sizeDp = 36)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "${channel.channelNumber}. ${channel.name}",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = currentProgram?.title ?: channel.groupTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (channel.isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = Color(0xFF38BDF8),
                        )
                    }
                }
            }
            Button(onClick = { onOpenWatchlistPicker(channel) }) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Add to Watchlist")
            }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvVodListPane(
    items: List<Channel>,
    emptyMessage: String,
    onPlay: (Channel) -> Unit,
) {
    if (items.isEmpty()) {
        Text(text = emptyMessage, style = MaterialTheme.typography.bodyLarge, color = Color(0xFF94A3B8))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items.take(150), key = { it.id }) { item ->
            Button(
                onClick = { onPlay(item) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text = item.groupTitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvPlaylistsPane(
    state: TvLibraryUiState,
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.statusMessage?.let { msg ->
            Text(text = msg, color = Color(0xFF38BDF8), style = MaterialTheme.typography.bodyMedium)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaylistType.entries.forEach { type ->
                Button(onClick = { selectedType = type }) {
                    Text(
                        text = when (type) {
                            PlaylistType.M3U -> "M3U / M3U8"
                            PlaylistType.XTREAM_CODES -> "Xtream Codes"
                            PlaylistType.STALKER_PORTAL -> "Stalker Portal"
                        },
                        fontWeight = if (selectedType == type) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist Name") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text(if (selectedType == PlaylistType.M3U) "M3U URL" else "Server / Portal URL") },
                singleLine = true,
                modifier = Modifier.weight(2f),
            )
        }

        when (selectedType) {
            PlaylistType.M3U -> {
                OutlinedTextField(
                    value = epgUrl,
                    onValueChange = { epgUrl = it },
                    label = { Text("Optional XMLTV EPG URL (.xml / .xml.gz)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PlaylistType.XTREAM_CODES -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            PlaylistType.STALKER_PORTAL -> {
                OutlinedTextField(
                    value = macAddress,
                    onValueChange = { macAddress = it },
                    label = { Text("MAC Address (e.g. 00:1A:79:XX:XX:XX)") },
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
        ) {
            Text(if (state.isSyncing) "Syncing..." else "Add & Sync Playlist")
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.playlists, key = { it.id }) { playlist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${playlist.name} (${playlist.type.name})",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF8FAFC),
                        )
                        Text(
                            text = "${playlist.channelCount} channels • ${if (playlist.isEnabled) "Enabled" else "Disabled"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onTogglePlaylist(playlist.id, !playlist.isEnabled) }) {
                            Text(if (playlist.isEnabled) "Disable" else "Enable")
                        }
                        Button(onClick = { onSyncPlaylist(playlist.id) }, enabled = !state.isSyncing) {
                            Icon(Icons.Default.Refresh, contentDescription = "Sync")
                        }
                        Button(onClick = { onDeletePlaylist(playlist.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvSettingsPane(
    state: TvLibraryUiState,
    onSetParentalPin: (String) -> Unit,
    onToggleParental: (Boolean) -> Unit,
    onToggleGroupLocked: (String) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: (String) -> Unit,
    onSelectTheme: (AccentTheme) -> Unit,
    onToggleAutoFrameRate: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onSaveSmbConfig: (SmbConfig) -> Unit,
    onTestSmbConfig: (SmbConfig) -> Unit,
    onSaveTmdbKey: (String) -> Unit,
    onSelectDecoderMode: (DecoderMode) -> Unit,
    onSelectBufferProfile: (BufferProfile) -> Unit,
    onSelectVideoQualityCap: (VideoQualityCap) -> Unit,
    onAdjustEpgOffset: (Int) -> Unit,
    onToggleAutoPlayLast: (Boolean) -> Unit,
    onToggleStartOnBoot: (Boolean) -> Unit,
    onRestoreHiddenChannels: () -> Unit,
) {
    var pinInput by remember { mutableStateOf("") }
    var restoreInput by remember { mutableStateOf("") }
    var smbHost by remember(state.appPreferences.smbConfig) { mutableStateOf(state.appPreferences.smbConfig.host) }
    var smbShare by remember(state.appPreferences.smbConfig) { mutableStateOf(state.appPreferences.smbConfig.shareName) }
    var smbUser by remember(state.appPreferences.smbConfig) { mutableStateOf(state.appPreferences.smbConfig.username) }
    var smbPass by remember(state.appPreferences.smbConfig) { mutableStateOf(state.appPreferences.smbConfig.password) }
    var tmdbKey by remember(state.appPreferences.tmdbApiKey) { mutableStateOf(state.appPreferences.tmdbApiKey) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OfeDesignTokens.BgSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    OfeBrandLogoMark(modifier = Modifier.size(46.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Installed Version",
                            style = MaterialTheme.typography.labelMedium,
                            color = OfeDesignTokens.TextMuted,
                        )
                        Text(
                            text = "OFE TV v${AppUpdateChecker.CURRENT_APP_VERSION} • Android TV",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onCheckForUpdates) { Text("Check for Updates") }
                    if (state.updateInfo?.isUpdateAvailable == true && state.updateInfo.apkDownloadUrl != null) {
                        Button(onClick = onInstallUpdate) {
                            Text("Install v${state.updateInfo.latestVersion}")
                        }
                    }
                }
            }
        }
        item {
            state.statusMessage?.let { msg ->
                Text(text = msg, color = Color(state.appPreferences.accentTheme.primaryArgb), style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Text(
                text = "Appearance & Display",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AccentTheme.entries, key = { it.name }) { theme ->
                    Button(onClick = { onSelectTheme(theme) }) {
                        Text(
                            text = if (state.appPreferences.accentTheme == theme) "✓ ${theme.label}" else theme.label,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Button(onClick = { onToggleAutoFrameRate(!state.appPreferences.autoFrameRateEnabled) }) {
                Text(
                    if (state.appPreferences.autoFrameRateEnabled) {
                        "Auto Frame Rate (AFR): ON"
                    } else {
                        "Auto Frame Rate (AFR): OFF"
                    },
                )
            }
        }
        item {
            Text(
                text = "Playback, EPG & System",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Text("Decoder Mode:", color = Color(0xFF94A3B8))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecoderMode.entries.forEach { mode ->
                    Button(onClick = { onSelectDecoderMode(mode) }) {
                        Text(if (state.appPreferences.decoderMode == mode) "✓ ${mode.label}" else mode.label)
                    }
                }
            }
            Text("Buffer Profile:", color = Color(0xFF94A3B8))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BufferProfile.entries.forEach { profile ->
                    Button(onClick = { onSelectBufferProfile(profile) }) {
                        Text(if (state.appPreferences.bufferProfile == profile) "✓ ${profile.label}" else profile.label)
                    }
                }
            }
            Text("Max Video Quality (Data Saver):", color = Color(0xFF94A3B8))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VideoQualityCap.entries, key = { it.name }) { cap ->
                    Button(onClick = { onSelectVideoQualityCap(cap) }) {
                        Text(if (state.appPreferences.videoQualityCap == cap) "✓ ${cap.label}" else cap.label)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("EPG Time Offset: ${state.appPreferences.epgTimeOffsetHours}h", color = Color(0xFFF8FAFC))
                Button(onClick = { onAdjustEpgOffset(-1) }) { Text("-1h") }
                Button(onClick = { onAdjustEpgOffset(1) }) { Text("+1h") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onToggleAutoPlayLast(!state.appPreferences.autoPlayLastChannel) }) {
                    Text("Auto-Play Last: ${if (state.appPreferences.autoPlayLastChannel) "ON" else "OFF"}")
                }
                Button(onClick = { onToggleStartOnBoot(!state.appPreferences.startOnBoot) }) {
                    Text("Start on Boot: ${if (state.appPreferences.startOnBoot) "ON" else "OFF"}")
                }
                Button(onClick = onRestoreHiddenChannels) {
                    Text("Restore Hidden Channels")
                }
            }
        }
        item {
            Text(
                text = "App Updates (GitHub Releases)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onCheckForUpdates) { Text("Check for Updates") }
                if (state.updateInfo?.isUpdateAvailable == true && state.updateInfo.apkDownloadUrl != null) {
                    Button(onClick = onInstallUpdate) {
                        Text("Download & Install v${state.updateInfo.latestVersion}")
                    }
                }
            }
        }
        item {
            Text(
                text = "Parental Controls",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    label = { Text("Set 4+ Digit PIN") },
                    singleLine = true,
                    modifier = Modifier.width(220.dp),
                )
                Button(onClick = { onSetParentalPin(pinInput); pinInput = "" }) {
                    Text("Save PIN")
                }
                Button(onClick = { onToggleParental(!state.appPreferences.parentalControlEnabled) }) {
                    Text(if (state.appPreferences.parentalControlEnabled) "Disable Lock" else "Enable Lock")
                }
            }
        }
        if (state.groups.isNotEmpty()) {
            item {
                Text("Lock Categories:", color = Color(0xFF94A3B8))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.groups, key = { it }) { group ->
                        val locked = group in state.appPreferences.lockedGroups
                        Button(onClick = { onToggleGroupLocked(group) }) {
                            Text(if (locked) "🔒 $group" else group)
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "Backup & Restore",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onExportBackup) { Text("Export JSON Backup") }
                Button(onClick = { if (restoreInput.isNotBlank()) onRestoreBackup(restoreInput) }) {
                    Text("Restore From JSON")
                }
            }
            OutlinedTextField(
                value = restoreInput,
                onValueChange = { restoreInput = it },
                label = { Text("Paste Backup JSON to Restore") },
                modifier = Modifier.fillMaxWidth(),
            )
            state.backupJsonPreview?.let { preview ->
                Text(
                    text = preview.take(400),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                )
            }
        }
        item {
            Text(
                text = "Network DVR Storage (SMB / NAS)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = smbHost,
                    onValueChange = { smbHost = it },
                    label = { Text("NAS IP / Host") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = smbShare,
                    onValueChange = { smbShare = it },
                    label = { Text("Share Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = smbUser,
                    onValueChange = { smbUser = it },
                    label = { Text("Username (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = smbPass,
                    onValueChange = { smbPass = it },
                    label = { Text("Password (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val cfg = SmbConfig(
                    enabled = smbHost.isNotBlank() && smbShare.isNotBlank(),
                    host = smbHost,
                    shareName = smbShare,
                    username = smbUser,
                    password = smbPass,
                )
                Button(onClick = { onSaveSmbConfig(cfg) }) { Text("Save SMB") }
                Button(onClick = { onTestSmbConfig(cfg) }) { Text("Test SMB") }
            }
        }
        item {
            Text(
                text = "VOD Metadata (Optional TMDB Key)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF8FAFC),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = tmdbKey,
                    onValueChange = { tmdbKey = it },
                    label = { Text("TMDB API Key") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { onSaveTmdbKey(tmdbKey) }) { Text("Save Key") }
            }
        }
        item {
            Text(
                text = "OFE TV v${AppUpdateChecker.CURRENT_APP_VERSION} • Licensed under GNU GPL v3.0.\n" +
                    "Media player only — no content or playlists are included.\n" +
                    "Cached EPG programs: ${state.epgProgramCount}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8),
            )
        }
    }
}
