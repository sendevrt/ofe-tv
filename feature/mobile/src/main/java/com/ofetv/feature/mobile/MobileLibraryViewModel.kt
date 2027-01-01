package com.ofetv.feature.mobile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.ofetv.core.data.analytics.AnalyticsTracker
import com.ofetv.core.data.backup.BackupRestoreManager
import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.db.RecordingEntity
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.model.MediaType
import com.ofetv.core.data.model.PlaylistSource
import com.ofetv.core.data.model.PlaylistType
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.model.WatchlistColor
import com.ofetv.core.data.model.WatchlistIcon
import com.ofetv.core.data.preferences.AccentTheme
import com.ofetv.core.data.preferences.AppPreferences
import com.ofetv.core.data.preferences.BufferProfile
import com.ofetv.core.data.preferences.UserPreferencesRepository
import com.ofetv.core.data.preferences.VideoQualityCap
import com.ofetv.core.data.repository.PlaylistRepository
import com.ofetv.core.data.update.AppUpdateChecker
import com.ofetv.core.data.update.UpdateInfo
import com.ofetv.core.epg.MediaSyncCoordinator
import com.ofetv.core.player.AspectRatioMode
import com.ofetv.core.player.ChannelFilterMode
import com.ofetv.core.player.ChannelNavigator
import com.ofetv.core.player.DvrRecordingManager
import com.ofetv.core.player.OfeCastController
import com.ofetv.core.player.OfeDesignTokens
import com.ofetv.core.player.OfePlaybackService
import com.ofetv.core.player.OfePlayerController
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.TrackOption
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MobileLibraryUiState(
    val playlists: List<PlaylistSource> = emptyList(),
    val liveChannels: List<Channel> = emptyList(),
    val movies: List<Channel> = emptyList(),
    val series: List<Channel> = emptyList(),
    val groups: List<String> = emptyList(),
    val selectedGroup: String = GROUP_ALL,
    val watchlists: List<Watchlist> = emptyList(),
    val selectedWatchlistId: Long? = null,
    val selectedWatchlistChannels: List<Channel> = emptyList(),
    val watchlistPickerChannel: Channel? = null,
    val watchlistPickerMemberIds: Set<Long> = emptySet(),
    val searchQuery: String = "",
    val searchResults: List<Channel> = emptyList(),
    val epgByChannel: Map<String, List<EpgProgram>> = emptyMap(),
    val epgProgramCount: Int = 0,
    val recordings: List<RecordingEntity> = emptyList(),
    val activeRecordingId: Long? = null,
    val appPreferences: AppPreferences = AppPreferences(),
    val updateInfo: UpdateInfo? = null,
    val activeChannel: Channel? = null,
    val previousChannel: Channel? = null,
    val isPlayerMinimized: Boolean = false,
    val zapFilterMode: ChannelFilterMode = ChannelFilterMode.ALL,
    val playbackState: PlaybackUiState = PlaybackUiState(),
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
) {
    val visibleLiveChannels: List<Channel>
        get() = if (appPreferences.parentalControlEnabled && appPreferences.lockedGroups.isNotEmpty()) {
            liveChannels.filter { it.groupTitle !in appPreferences.lockedGroups }
        } else {
            liveChannels
        }

    val filteredLiveChannels: List<Channel>
        get() = when {
            searchQuery.isNotBlank() -> searchResults.filter { it.mediaType == MediaType.LIVE }
            selectedGroup == GROUP_ALL -> visibleLiveChannels
            selectedGroup == GROUP_FAVORITES -> visibleLiveChannels.filter { it.isFavorite }
            else -> visibleLiveChannels.filter { it.groupTitle == selectedGroup }
        }

    val playerChannelContext: List<Channel>
        get() = ChannelNavigator.filterChannels(
            channels = visibleLiveChannels,
            filterMode = zapFilterMode,
            currentGroup = activeChannel?.groupTitle,
            isFavorite = { it.isFavorite },
            groupOf = { it.groupTitle },
            nameOf = { it.name },
            numberOf = { it.channelNumber },
        ).ifEmpty { visibleLiveChannels }

    companion object {
        const val GROUP_ALL = "All"
        const val GROUP_FAVORITES = "Favorites"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MobileLibraryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val playlistRepository: PlaylistRepository,
    private val syncCoordinator: MediaSyncCoordinator,
    private val dvrRecordingManager: DvrRecordingManager,
    private val castController: OfeCastController,
    private val preferencesRepository: UserPreferencesRepository,
    private val backupRestoreManager: BackupRestoreManager,
    private val updateChecker: AppUpdateChecker,
    private val analyticsTracker: AnalyticsTracker,
    private val playerController: OfePlayerController,
    epgDao: EpgDao,
) : ViewModel() {

    val exoPlayer: ExoPlayer?
        get() = playerController.exoPlayer

    private val syncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val selectedGroup = MutableStateFlow(MobileLibraryUiState.GROUP_ALL)
    private val selectedWatchlistId = MutableStateFlow<Long?>(null)
    private val watchlistPickerChannel = MutableStateFlow<Channel?>(null)
    private val searchQuery = MutableStateFlow("")
    private val activeChannel = MutableStateFlow<Channel?>(null)
    private val previousChannel = MutableStateFlow<Channel?>(null)
    private val isPlayerMinimized = MutableStateFlow(false)
    private val zapFilterMode = MutableStateFlow(ChannelFilterMode.ALL)
    private val activeRecordingId = MutableStateFlow<Long?>(null)
    private val updateInfo = MutableStateFlow<UpdateInfo?>(null)

    private val nowMs = System.currentTimeMillis()
    private val epgWindowFlow = playlistRepository.observeEpgWindow(
        fromEpochMs = nowMs - 2L * 60 * 60 * 1000,
        toEpochMs = nowMs + 12L * 60 * 60 * 1000,
    )

    private val searchResultsFlow = searchQuery.flatMapLatest { query ->
        if (query.isBlank()) flowOf(emptyList()) else playlistRepository.searchChannels(query)
    }

    private val selectedWatchlistChannelsFlow = selectedWatchlistId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else playlistRepository.observeWatchlistChannels(id)
    }

    private val pickerMemberIdsFlow = watchlistPickerChannel.flatMapLatest { ch ->
        if (ch == null) flowOf(emptySet()) else playlistRepository.observeWatchlistIdsForStream(ch.streamUrl)
    }

    private val watchlistFlow = combine(
        playlistRepository.observeWatchlists(),
        selectedWatchlistId,
        selectedWatchlistChannelsFlow,
        watchlistPickerChannel,
        pickerMemberIdsFlow,
    ) { lists, selId, selChannels, pickerCh, pickerIds ->
        WatchlistSnapshot(lists, selId, selChannels, pickerCh, pickerIds)
    }

    private val catalogFlow = combine(
        playlistRepository.observePlaylists(),
        playlistRepository.observeVisibleChannels(MediaType.LIVE),
        playlistRepository.observeVisibleChannels(MediaType.MOVIE),
        playlistRepository.observeVisibleChannels(MediaType.SERIES),
        playlistRepository.observeGroups(MediaType.LIVE),
    ) { playlists, live, movies, series, groups ->
        CatalogSnapshot(playlists, live, movies, series, groups)
    }

    private val epgAndSearchFlow = combine(
        epgWindowFlow,
        epgDao.observeProgramCount(),
        selectedGroup,
        searchQuery,
        searchResultsFlow,
    ) { epgMap, epgCount, group, query, results ->
        EpgSearchSnapshot(epgMap, epgCount, group, query, results)
    }

    private val dvrAndPrefsFlow = combine(
        dvrRecordingManager.observeRecordings(),
        activeRecordingId,
        preferencesRepository.preferences,
    ) { recs, recId, prefs -> Triple(recs, recId, prefs) }

    private val playerSessionFlow = combine(
        activeChannel,
        previousChannel,
        isPlayerMinimized,
        zapFilterMode,
        playerController.state,
    ) { active, prev, minimized, filterMode, playback ->
        PlayerSessionSnapshot(active, prev, minimized, filterMode, playback)
    }

    val uiState: StateFlow<MobileLibraryUiState> = combine(
        catalogFlow,
        epgAndSearchFlow,
        dvrAndPrefsFlow,
        playerSessionFlow,
        combine(
            combine(syncing, statusMessage, updateInfo) { s, m, u -> Triple(s, m, u) },
            watchlistFlow,
        ) { meta, wl -> meta to wl },
    ) { catalog, epgSearch, (recs, recId, prefs), session, (meta, wl) ->
        val (isSyncing, status, update) = meta
        MobileLibraryUiState(
            playlists = catalog.playlists,
            liveChannels = catalog.live,
            movies = catalog.movies,
            series = catalog.series,
            groups = catalog.groups,
            selectedGroup = epgSearch.selectedGroup,
            watchlists = wl.watchlists,
            selectedWatchlistId = wl.selectedWatchlistId,
            selectedWatchlistChannels = wl.selectedWatchlistChannels,
            watchlistPickerChannel = wl.pickerChannel,
            watchlistPickerMemberIds = wl.pickerMemberIds,
            searchQuery = epgSearch.searchQuery,
            searchResults = epgSearch.searchResults,
            epgByChannel = epgSearch.epgByChannel,
            epgProgramCount = epgSearch.epgProgramCount,
            recordings = recs,
            activeRecordingId = recId,
            appPreferences = prefs,
            updateInfo = update,
            activeChannel = session.activeChannel,
            previousChannel = session.previousChannel,
            isPlayerMinimized = session.isMinimized,
            zapFilterMode = session.zapFilterMode,
            playbackState = session.playbackState,
            isSyncing = isSyncing,
            statusMessage = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MobileLibraryUiState(),
    )

    fun selectGroup(group: String) {
        selectedWatchlistId.value = null
        selectedGroup.value = group
    }

    fun selectWatchlist(watchlistId: Long?) {
        selectedWatchlistId.value = watchlistId
    }

    fun openWatchlistPicker(channel: Channel) {
        watchlistPickerChannel.value = channel
    }

    fun closeWatchlistPicker() {
        watchlistPickerChannel.value = null
    }

    fun createWatchlist(
        name: String,
        icon: WatchlistIcon = WatchlistIcon.STAR,
        colorArgb: Long = WatchlistColor.GOLD.argb,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val newId = playlistRepository.createWatchlist(trimmed, icon, colorArgb)
            watchlistPickerChannel.value?.let { ch ->
                playlistRepository.addChannelToWatchlist(newId, ch)
            }
            analyticsTracker.trackFeatureUsed("watchlist_created", "mobile")
            statusMessage.value = "Created watchlist \"$trimmed\"."
        }
    }

    fun updateWatchlist(
        watchlistId: Long,
        name: String,
        icon: WatchlistIcon,
        colorArgb: Long,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            playlistRepository.updateWatchlist(watchlistId, trimmed, icon, colorArgb)
            statusMessage.value = "Updated watchlist \"$trimmed\"."
        }
    }

    fun deleteWatchlist(watchlistId: Long) {
        viewModelScope.launch {
            if (selectedWatchlistId.value == watchlistId) {
                selectedWatchlistId.value = null
            }
            playlistRepository.deleteWatchlist(watchlistId)
            statusMessage.value = "Watchlist deleted."
        }
    }

    fun toggleChannelInWatchlist(watchlistId: Long, channel: Channel) {
        viewModelScope.launch {
            val added = playlistRepository.toggleChannelInWatchlist(watchlistId, channel)
            if (added) {
                analyticsTracker.trackFeatureUsed("watchlist_item_added", "mobile")
            }
        }
    }

    fun removeChannelFromWatchlist(watchlistId: Long, streamUrl: String) {
        viewModelScope.launch {
            playlistRepository.removeChannelFromWatchlist(watchlistId, streamUrl)
        }
    }

    fun moveWatchlistItem(watchlistId: Long, streamUrl: String, moveUp: Boolean) {
        viewModelScope.launch {
            playlistRepository.moveWatchlistItem(watchlistId, streamUrl, moveUp)
        }
    }

    fun exportWatchlistM3u(watchlistId: Long, onReady: (fileName: String, content: String) -> Unit) {
        viewModelScope.launch {
            val exported = playlistRepository.exportWatchlistM3u(watchlistId)
            if (exported == null) {
                statusMessage.value = "Watchlist not found."
            } else {
                analyticsTracker.trackFeatureUsed("watchlist_m3u_export", "mobile")
                onReady(exported.first, exported.second)
            }
        }
    }

    fun setStatusMessage(message: String) {
        statusMessage.value = message
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun playChannel(channel: Channel) {
        persistActiveWatchProgress()
        val current = activeChannel.value
        if (current != null && current.id != channel.id) {
            previousChannel.value = current
        }
        activeChannel.value = channel
        isPlayerMinimized.value = false
        viewModelScope.launch {
            val resumeMs = if (channel.mediaType != MediaType.LIVE) {
                playlistRepository.getResumePositionMs(channel.streamUrl)
            } else {
                0L
            }
            val prefs = uiState.value.appPreferences
            playerController.playStream(
                streamUrl = channel.streamUrl,
                userAgent = channel.userAgent,
                referrer = channel.referrer,
                startPositionMs = resumeMs,
                decoderMode = prefs.decoderMode,
                bufferProfile = prefs.bufferProfile,
                videoQualityCap = prefs.videoQualityCap,
                title = channel.name,
                subtitle = channel.groupTitle,
            )
            OfePlaybackService.start(appContext)
            playlistRepository.recordWatchProgress(channel, resumeMs, 0L)
        }
    }

    fun retryCurrentChannel() {
        val current = activeChannel.value ?: return
        playChannel(current)
    }

    fun minimizePlayer() {
        if (activeChannel.value != null) {
            isPlayerMinimized.value = true
        }
    }

    fun expandPlayer() {
        if (activeChannel.value != null) {
            isPlayerMinimized.value = false
        }
    }

    fun setZapFilterMode(mode: ChannelFilterMode) {
        zapFilterMode.value = mode
    }

    fun recallLastChannel() {
        val prev = previousChannel.value ?: return
        playChannel(prev)
    }

    fun stopPlayback() {
        persistActiveWatchProgress()
        OfePlaybackService.stop(appContext)
        playerController.release()
        activeChannel.value = null
        isPlayerMinimized.value = false
    }

    fun cycleSleepTimer() {
        val mins = playerController.cycleSleepTimer(viewModelScope) {
            stopPlayback()
        }
        statusMessage.value = if (mins != null) "Sleep timer: ${mins}m" else "Sleep timer off"
    }

    private fun persistActiveWatchProgress() {
        val prev = activeChannel.value ?: return
        val pos = playerController.currentPositionMs()
        val dur = playerController.durationMs()
        viewModelScope.launch {
            playlistRepository.recordWatchProgress(prev, pos, dur)
        }
    }

    fun zapNext() {
        val list = uiState.value.playerChannelContext
        val next = ChannelNavigator.nextChannel(list, activeChannel.value?.id) { it.id } ?: return
        playChannel(next)
    }

    fun zapPrevious() {
        val list = uiState.value.playerChannelContext
        val prev = ChannelNavigator.previousChannel(list, activeChannel.value?.id) { it.id } ?: return
        playChannel(prev)
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun seekBackward() = playerController.seekRelativeMs(-OfeDesignTokens.SEEK_STEP_MS)

    fun seekForward() = playerController.seekRelativeMs(OfeDesignTokens.SEEK_STEP_MS)

    fun setAspectRatioMode(mode: AspectRatioMode) = playerController.setAspectRatioMode(mode)

    fun toggleRecordCurrentChannel() {
        val currentRecId = activeRecordingId.value
        if (currentRecId != null && dvrRecordingManager.isChannelRecording(currentRecId)) {
            dvrRecordingManager.stopRecording(currentRecId)
            activeRecordingId.value = null
            statusMessage.value = "Recording saved."
            return
        }
        val channel = activeChannel.value ?: return
        viewModelScope.launch {
            activeRecordingId.value = dvrRecordingManager.startRecording(channel)
            statusMessage.value = "Recording started for ${channel.name}."
        }
    }

    fun castCurrentChannel() {
        val channel = activeChannel.value ?: return
        analyticsTracker.trackFeatureUsed("cast", "mobile")
        val sent = castController.castChannel(channel)
        statusMessage.value = if (sent) {
            "Casting ${channel.name} to Chromecast..."
        } else {
            "No active Chromecast session connected."
        }
    }

    fun setParentalPin(pin: String) {
        if (pin.length < 4) return
        viewModelScope.launch {
            preferencesRepository.setParentalPin(pin)
            statusMessage.value = "Parental PIN saved."
        }
    }

    fun toggleParentalControl(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setParentalControlEnabled(enabled) }
    }

    fun exportBackup() {
        viewModelScope.launch {
            runCatching { backupRestoreManager.exportJson() }
                .onSuccess { statusMessage.value = "Exported backup (${it.length} chars)." }
                .onFailure { statusMessage.value = "Export failed: ${it.message}" }
        }
    }

    fun setAccentTheme(theme: AccentTheme) {
        viewModelScope.launch { preferencesRepository.setAccentTheme(theme) }
    }

    fun setBufferProfile(profile: BufferProfile) {
        viewModelScope.launch {
            preferencesRepository.setBufferProfile(profile)
            statusMessage.value = "Network buffer: ${profile.label}"
        }
    }

    fun setVideoQualityCap(cap: VideoQualityCap) {
        playerController.selectVideoQualityCap(cap)
        viewModelScope.launch {
            preferencesRepository.setVideoQualityCap(cap)
            analyticsTracker.trackFeatureUsed("video_quality_${cap.name.lowercase()}", "mobile")
            statusMessage.value = "Max video quality: ${cap.label}"
        }
    }

    fun selectVideoTrack(option: TrackOption?) {
        playerController.selectVideoTrack(option)
        statusMessage.value = option?.let { "Video quality: ${it.label}" } ?: "Video quality: Auto"
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            statusMessage.value = "Checking GitHub Releases..."
            runCatching { updateChecker.checkForUpdate() }
                .onSuccess { info ->
                    updateInfo.value = info
                    statusMessage.value = if (info.isUpdateAvailable) {
                        "Update v${info.latestVersion} available."
                    } else {
                        "Up to date (v${AppUpdateChecker.CURRENT_APP_VERSION})."
                    }
                }
                .onFailure { statusMessage.value = "Update check failed: ${it.message}" }
        }
    }

    fun installAvailableUpdate() {
        val url = updateInfo.value?.apkDownloadUrl ?: return
        viewModelScope.launch {
            statusMessage.value = "Downloading APK..."
            runCatching { updateChecker.downloadAndPromptInstall(url) }
                .onFailure { statusMessage.value = "Download failed: ${it.message}" }
        }
    }

    fun cycleAspectRatio() {
        playerController.cycleAspectRatio()
    }

    fun selectAudioTrack(option: TrackOption) = playerController.selectAudioTrack(option)

    fun selectSubtitleTrack(option: TrackOption?) = playerController.selectSubtitleTrack(option)

    fun toggleFavorite(channel: Channel) {
        viewModelScope.launch {
            val newFav = !channel.isFavorite
            playlistRepository.setChannelFavorite(channel.id, newFav)
            if (activeChannel.value?.id == channel.id) {
                activeChannel.value = channel.copy(isFavorite = newFav)
            }
        }
    }

    fun addAndSyncPlaylist(
        name: String,
        type: PlaylistType,
        url: String,
        username: String? = null,
        password: String? = null,
        macAddress: String? = null,
        epgUrl: String? = null,
    ) {
        if (name.isBlank() || url.isBlank()) {
            statusMessage.value = "Name and URL are required."
            return
        }
        viewModelScope.launch {
            syncing.value = true
            statusMessage.value = "Saving & syncing $name..."
            runCatching {
                val id = playlistRepository.addPlaylist(
                    PlaylistSource(
                        name = name,
                        type = type,
                        url = url,
                        username = username,
                        password = password,
                        macAddress = macAddress,
                        epgUrl = epgUrl,
                    ),
                )
                syncCoordinator.syncPlaylistAndEpg(id)
            }.onSuccess { report ->
                analyticsTracker.trackPlaylistAdded(type.name, "mobile")
                statusMessage.value = "Imported ${report.channelsImported} channels and ${report.epgProgramsImported} EPG entries."
            }.onFailure { err ->
                statusMessage.value = "Sync failed: ${err.message ?: "Unknown error"}"
            }
            syncing.value = false
        }
    }

    fun syncPlaylist(playlistId: Long) {
        viewModelScope.launch {
            syncing.value = true
            statusMessage.value = "Refreshing playlist & EPG..."
            runCatching {
                syncCoordinator.syncPlaylistAndEpg(playlistId)
            }.onSuccess { report ->
                statusMessage.value = "Synced ${report.channelsImported} channels and ${report.epgProgramsImported} EPG entries."
            }.onFailure { err ->
                statusMessage.value = "Refresh failed: ${err.message ?: "Unknown error"}"
            }
            syncing.value = false
        }
    }

    fun togglePlaylist(playlistId: Long, enabled: Boolean) {
        viewModelScope.launch {
            playlistRepository.setPlaylistEnabled(playlistId, enabled)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(playlistId)
            statusMessage.value = "Playlist removed."
        }
    }

    override fun onCleared() {
        super.onCleared()
        OfePlaybackService.stop(appContext)
        playerController.release()
    }

    private data class CatalogSnapshot(
        val playlists: List<PlaylistSource>,
        val live: List<Channel>,
        val movies: List<Channel>,
        val series: List<Channel>,
        val groups: List<String>,
    )

    private data class PlayerSessionSnapshot(
        val activeChannel: Channel?,
        val previousChannel: Channel?,
        val isMinimized: Boolean,
        val zapFilterMode: ChannelFilterMode,
        val playbackState: PlaybackUiState,
    )

    private data class EpgSearchSnapshot(
        val epgByChannel: Map<String, List<EpgProgram>>,
        val epgProgramCount: Int,
        val selectedGroup: String,
        val searchQuery: String,
        val searchResults: List<Channel>,
    )

    private data class WatchlistSnapshot(
        val watchlists: List<Watchlist>,
        val selectedWatchlistId: Long?,
        val selectedWatchlistChannels: List<Channel>,
        val pickerChannel: Channel?,
        val pickerMemberIds: Set<Long>,
    )
}
