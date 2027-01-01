package com.ofetv.feature.tv

import android.content.Context
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.ofetv.core.data.analytics.AnalyticsTracker
import com.ofetv.core.data.backup.BackupRestoreManager
import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.db.RecordingEntity
import com.ofetv.core.data.db.WatchHistoryEntity
import com.ofetv.core.data.metadata.TmdbMetadataClient
import com.ofetv.core.data.metadata.VodMetadata
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.model.MediaType
import com.ofetv.core.data.model.PlaylistSource
import com.ofetv.core.data.model.PlaylistType
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.model.WatchlistColor
import com.ofetv.core.data.model.WatchlistIcon
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import com.ofetv.core.data.preferences.AccentTheme
import com.ofetv.core.data.preferences.AppPreferences
import com.ofetv.core.data.preferences.BufferProfile
import com.ofetv.core.data.preferences.DecoderMode
import com.ofetv.core.data.preferences.SmbConfig
import com.ofetv.core.data.preferences.UserPreferencesRepository
import com.ofetv.core.data.preferences.VideoQualityCap
import com.ofetv.core.data.repository.PlaylistRepository
import com.ofetv.core.data.update.AppUpdateChecker
import com.ofetv.core.data.update.UpdateInfo
import com.ofetv.core.epg.EpgTimeOffsetHelper
import com.ofetv.core.epg.MediaSyncCoordinator
import com.ofetv.core.epg.ProgramReminderScheduler
import com.ofetv.core.player.CatchupUrlResolver
import com.ofetv.core.player.ChannelFilterMode
import com.ofetv.core.player.ChannelNavigator
import com.ofetv.core.player.DvrRecordingManager
import com.ofetv.core.player.DvrScheduler
import com.ofetv.core.player.MultiviewController
import com.ofetv.core.player.MultiviewUiState
import com.ofetv.core.player.OfeDesignTokens
import com.ofetv.core.player.OfePlayerController
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.PlayerFactory
import com.ofetv.core.player.SmbRecordingUploader
import com.ofetv.core.player.TrackOption
import dagger.hilt.android.lifecycle.HiltViewModel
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

data class TvLibraryUiState(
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
    val recentHistory: List<WatchHistoryEntity> = emptyList(),
    val selectedVodMetadata: VodMetadata? = null,
    val activeRecordingId: Long? = null,
    val activeChannel: Channel? = null,
    val previousChannel: Channel? = null,
    val isBrowseOpen: Boolean = true,
    val zapFilterMode: ChannelFilterMode = ChannelFilterMode.ALL,
    val playbackState: PlaybackUiState = PlaybackUiState(),
    val multiviewState: MultiviewUiState = MultiviewUiState(),
    val isMultiviewOpen: Boolean = false,
    val appPreferences: AppPreferences = AppPreferences(),
    val backupJsonPreview: String? = null,
    val updateInfo: UpdateInfo? = null,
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
        get() = when (selectedGroup) {
            GROUP_ALL -> visibleLiveChannels
            GROUP_FAVORITES -> visibleLiveChannels.filter { it.isFavorite }
            else -> visibleLiveChannels.filter { it.groupTitle == selectedGroup }
        }

    /** Unified live channel list shared by both zapping and the in-player channel drawer. */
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
class TvLibraryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val playlistRepository: PlaylistRepository,
    private val syncCoordinator: MediaSyncCoordinator,
    private val dvrRecordingManager: DvrRecordingManager,
    private val dvrScheduler: DvrScheduler,
    private val smbUploader: SmbRecordingUploader,
    private val preferencesRepository: UserPreferencesRepository,
    private val backupRestoreManager: BackupRestoreManager,
    private val updateChecker: AppUpdateChecker,
    private val tmdbMetadataClient: TmdbMetadataClient,
    private val reminderScheduler: ProgramReminderScheduler,
    private val analyticsTracker: AnalyticsTracker,
    private val playerController: OfePlayerController,
    playerFactory: PlayerFactory,
    epgDao: EpgDao,
) : ViewModel() {

    private val multiviewController = MultiviewController(playerFactory)

    val exoPlayer: ExoPlayer?
        get() = playerController.exoPlayer

    private val syncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val selectedGroup = MutableStateFlow(TvLibraryUiState.GROUP_ALL)
    private val selectedWatchlistId = MutableStateFlow<Long?>(null)
    private val watchlistPickerChannel = MutableStateFlow<Channel?>(null)
    private val searchQuery = MutableStateFlow("")
    private val activeChannel = MutableStateFlow<Channel?>(null)
    private val previousChannel = MutableStateFlow<Channel?>(null)
    private val isBrowseOpen = MutableStateFlow(true)
    private val zapFilterMode = MutableStateFlow(ChannelFilterMode.ALL)
    private val activeRecordingId = MutableStateFlow<Long?>(null)
    private val isMultiviewOpen = MutableStateFlow(false)
    private val backupJsonPreview = MutableStateFlow<String?>(null)
    private val updateInfo = MutableStateFlow<UpdateInfo?>(null)
    private val selectedVodMetadata = MutableStateFlow<VodMetadata?>(null)

    private val nowMs = System.currentTimeMillis()
    private val epgWindowFlow = playlistRepository.observeEpgWindow(
        fromEpochMs = nowMs - 24L * 60 * 60 * 1000,
        toEpochMs = nowMs + 12L * 60 * 60 * 1000,
    )

    private val searchResultsFlow = searchQuery.flatMapLatest { query ->
        if (query.isBlank()) flowOf(emptyList()) else playlistRepository.searchChannels(query)
    }

    private val watchlistsFlow = playlistRepository.observeWatchlists()

    private val effectiveSelectedWatchlistIdFlow = combine(
        selectedWatchlistId,
        watchlistsFlow,
    ) { sel, lists ->
        sel?.takeIf { id -> lists.any { it.id == id } } ?: lists.firstOrNull()?.id
    }

    private val selectedWatchlistChannelsFlow = effectiveSelectedWatchlistIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else playlistRepository.observeWatchlistChannels(id)
    }

    private val pickerMemberIdsFlow = watchlistPickerChannel.flatMapLatest { ch ->
        if (ch == null) flowOf(emptySet()) else playlistRepository.observeWatchlistIdsForStream(ch.streamUrl)
    }

    private val watchlistFlow = combine(
        watchlistsFlow,
        effectiveSelectedWatchlistIdFlow,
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

    private val advancedFlow = combine(
        dvrRecordingManager.observeRecordings(),
        activeRecordingId,
        multiviewController.state,
        isMultiviewOpen,
        preferencesRepository.preferences,
    ) { recordings, recId, mvState, mvOpen, prefs ->
        AdvancedSnapshot(recordings, recId, mvState, mvOpen, prefs)
    }

    private val miscFlow = combine(
        syncing,
        statusMessage,
        backupJsonPreview,
        updateInfo,
        combine(playlistRepository.observeRecentHistory(), selectedVodMetadata) { h, m -> h to m },
    ) { s, msg, b, u, (history, vodMeta) ->
        MiscSnapshot(s, msg, b, u, history, vodMeta)
    }

    private val playerSessionFlow = combine(
        activeChannel,
        previousChannel,
        isBrowseOpen,
        zapFilterMode,
        playerController.state,
    ) { active, prev, browseOpen, filterMode, playback ->
        PlayerSessionSnapshot(active, prev, browseOpen, filterMode, playback)
    }

    val uiState: StateFlow<TvLibraryUiState> = combine(
        catalogFlow,
        epgAndSearchFlow,
        advancedFlow,
        playerSessionFlow,
        combine(miscFlow, watchlistFlow) { m, wl -> m to wl },
    ) { catalog, epgSearch, adv, session, (misc, wl) ->
        TvLibraryUiState(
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
            epgByChannel = epgSearch.epgByChannel.mapValues { (_, list) ->
                EpgTimeOffsetHelper.applyOffset(list, adv.preferences.epgTimeOffsetHours)
            },
            epgProgramCount = epgSearch.epgProgramCount,
            recordings = adv.recordings,
            recentHistory = misc.recentHistory,
            selectedVodMetadata = misc.vodMetadata,
            activeRecordingId = adv.activeRecordingId,
            activeChannel = session.activeChannel,
            previousChannel = session.previousChannel,
            isBrowseOpen = session.isBrowseOpen,
            zapFilterMode = session.zapFilterMode,
            playbackState = session.playbackState,
            multiviewState = adv.multiviewState,
            isMultiviewOpen = adv.isMultiviewOpen,
            appPreferences = adv.preferences,
            backupJsonPreview = misc.backupJson,
            updateInfo = misc.updateInfo,
            isSyncing = misc.isSyncing,
            statusMessage = misc.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TvLibraryUiState(),
    )

    fun selectGroup(group: String) {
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
            selectedWatchlistId.value = newId
            watchlistPickerChannel.value?.let { ch ->
                playlistRepository.addChannelToWatchlist(newId, ch)
            }
            analyticsTracker.trackFeatureUsed("watchlist_created", "tv")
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
                analyticsTracker.trackFeatureUsed("watchlist_item_added", "tv")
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

    fun exportWatchlistM3u(watchlistId: Long) {
        viewModelScope.launch {
            val exported = playlistRepository.exportWatchlistM3u(watchlistId)
            if (exported == null) {
                statusMessage.value = "Watchlist not found."
                return@launch
            }
            val (fileName, content) = exported
            val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: appContext.filesDir
            val outFile = File(dir, fileName)
            runCatching {
                outFile.writeText(content, Charsets.UTF_8)
            }.onSuccess {
                analyticsTracker.trackFeatureUsed("watchlist_m3u_export", "tv")
                statusMessage.value = "Exported M3U to ${outFile.absolutePath}"
            }.onFailure { err ->
                statusMessage.value = "Export failed: ${err.message}"
            }
        }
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
        multiviewController.releaseAll()
        isMultiviewOpen.value = false
        isBrowseOpen.value = false
        activeChannel.value = channel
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
            playlistRepository.recordWatchProgress(channel, resumeMs, 0L)
        }
    }

    fun retryCurrentChannel() {
        val current = activeChannel.value ?: return
        playChannel(current)
    }

    fun openBrowseKeepingPlayback() {
        isBrowseOpen.value = true
    }

    fun returnToFullscreenPlayer() {
        if (activeChannel.value != null) {
            isBrowseOpen.value = false
        }
    }

    fun setZapFilterMode(mode: ChannelFilterMode) {
        zapFilterMode.value = mode
    }

    fun recallLastChannel() {
        val prev = previousChannel.value ?: return
        playChannel(prev)
    }

    fun tuneByNumber(number: Int): Boolean {
        val target = ChannelNavigator.findByNumber(
            channels = uiState.value.visibleLiveChannels,
            targetNumber = number,
            numberOf = { it.channelNumber },
        ) ?: return false
        playChannel(target)
        return true
    }

    fun playFromHistory(entry: WatchHistoryEntity) {
        playChannel(
            Channel(
                id = entry.channelId,
                playlistId = 0L,
                name = entry.channelName,
                groupTitle = entry.groupTitle,
                streamUrl = entry.streamUrl,
                mediaType = runCatching { MediaType.valueOf(entry.mediaType) }.getOrDefault(MediaType.LIVE),
                logoUrl = entry.logoUrl,
            ),
        )
    }

    fun loadVodMetadata(channel: Channel) {
        val apiKey = uiState.value.appPreferences.tmdbApiKey
        if (apiKey.isBlank()) return
        viewModelScope.launch {
            selectedVodMetadata.value = tmdbMetadataClient.lookupByTitle(channel.name, apiKey)
        }
    }

    fun hideChannel(channel: Channel) {
        viewModelScope.launch {
            playlistRepository.setChannelHidden(channel.id, true)
            statusMessage.value = "Hidden ${channel.name}."
        }
    }

    fun unhideAllChannels() {
        viewModelScope.launch {
            val restored = playlistRepository.unhideAllChannels()
            statusMessage.value = "Restored $restored hidden channel(s)."
        }
    }

    fun setDecoderMode(mode: DecoderMode) {
        viewModelScope.launch { preferencesRepository.setDecoderMode(mode) }
    }

    fun setBufferProfile(profile: BufferProfile) {
        viewModelScope.launch { preferencesRepository.setBufferProfile(profile) }
    }

    fun setVideoQualityCap(cap: VideoQualityCap) {
        playerController.selectVideoQualityCap(cap)
        viewModelScope.launch {
            preferencesRepository.setVideoQualityCap(cap)
            analyticsTracker.trackFeatureUsed("video_quality_${cap.name.lowercase()}", "tv")
            statusMessage.value = "Max video quality: ${cap.label}"
        }
    }

    fun selectVideoTrack(option: TrackOption?) {
        playerController.selectVideoTrack(option)
        statusMessage.value = option?.let { "Video quality: ${it.label}" } ?: "Video quality: Auto"
    }

    fun adjustEpgOffset(deltaHours: Int) {
        val next = (uiState.value.appPreferences.epgTimeOffsetHours + deltaHours).coerceIn(-12, 12)
        viewModelScope.launch { preferencesRepository.setEpgTimeOffsetHours(next) }
    }

    fun toggleAutoPlayLastChannel(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoPlayLastChannel(enabled) }
    }

    fun toggleStartOnBoot(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setStartOnBoot(enabled) }
    }

    fun scheduleProgramReminder(channel: Channel, program: EpgProgram) {
        reminderScheduler.scheduleReminder(channel, program)
        statusMessage.value = "Reminder set for \"${program.title}\" (5 min before start)."
    }

    fun cycleSleepTimer() {
        val mins = playerController.cycleSleepTimer(viewModelScope) {
            stopPlayback()
        }
        statusMessage.value = if (mins != null) "Sleep timer set for $mins min." else "Sleep timer off."
    }

    private fun persistActiveWatchProgress() {
        val prev = activeChannel.value ?: return
        val pos = playerController.currentPositionMs()
        val dur = playerController.durationMs()
        viewModelScope.launch {
            playlistRepository.recordWatchProgress(prev, pos, dur)
        }
    }

    fun playCatchup(channel: Channel, program: EpgProgram) {
        val catchupUrl = CatchupUrlResolver.resolve(channel, program)
        if (catchupUrl == null) {
            statusMessage.value = "Catch-up is not supported for ${channel.name}."
            return
        }
        analyticsTracker.trackFeatureUsed("catchup", "tv")
        playChannel(
            channel.copy(
                name = "${channel.name} (Catch-up: ${program.title})",
                streamUrl = catchupUrl,
            ),
        )
    }

    fun playRecording(recording: RecordingEntity) {
        playChannel(
            Channel(
                id = -recording.id,
                playlistId = 0L,
                name = "${recording.channelName} — ${recording.programTitle}",
                groupTitle = "Recordings",
                streamUrl = "file://${recording.filePath}",
            ),
        )
    }

    fun stopPlayback() {
        persistActiveWatchProgress()
        playerController.release()
        activeChannel.value = null
        isBrowseOpen.value = true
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

    fun play() = playerController.play()

    fun pause() = playerController.pause()

    fun seekBackward() = playerController.seekRelativeMs(-OfeDesignTokens.SEEK_STEP_MS)

    fun seekForward() = playerController.seekRelativeMs(OfeDesignTokens.SEEK_STEP_MS)

    fun jumpToLiveEdge() = playerController.jumpToLiveEdge()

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

    // Multiview
    fun openMultiview(initialChannel: Channel? = null) {
        analyticsTracker.trackFeatureUsed("multiview", "tv")
        playerController.release()
        activeChannel.value = null
        isMultiviewOpen.value = true
        initialChannel?.let { multiviewController.addOrReplaceSlot(it) }
    }

    fun addChannelToMultiview(channel: Channel) {
        multiviewController.addOrReplaceSlot(channel)
    }

    fun focusMultiviewAudio(slotIndex: Int) = multiviewController.focusAudioSlot(slotIndex)

    fun removeMultiviewSlot(slotIndex: Int) = multiviewController.removeSlot(slotIndex)

    fun closeMultiview() {
        multiviewController.releaseAll()
        isMultiviewOpen.value = false
    }

    // DVR Recordings
    fun toggleRecordCurrentChannel() {
        val currentRecId = activeRecordingId.value
        if (currentRecId != null && dvrRecordingManager.isChannelRecording(currentRecId)) {
            dvrRecordingManager.stopRecording(currentRecId)
            activeRecordingId.value = null
            statusMessage.value = "Recording saved."
            return
        }
        val channel = activeChannel.value ?: return
        analyticsTracker.trackFeatureUsed("dvr_record", "tv")
        viewModelScope.launch {
            val id = dvrRecordingManager.startRecording(channel)
            activeRecordingId.value = id
            statusMessage.value = "Recording started for ${channel.name}."
        }
    }

    fun stopRecording(recordingId: Long) {
        dvrRecordingManager.stopRecording(recordingId)
        if (activeRecordingId.value == recordingId) activeRecordingId.value = null
    }

    fun deleteRecording(recordingId: Long) {
        viewModelScope.launch {
            dvrRecordingManager.deleteRecording(recordingId)
        }
    }

    fun scheduleProgramRecording(channel: Channel, program: EpgProgram) {
        val delayMs = dvrScheduler.scheduleProgramRecording(channel, program)
        val mins = delayMs / 60_000L
        statusMessage.value = "Scheduled recording for \"${program.title}\" (starts in ${mins}m)."
    }

    fun saveSmbConfig(config: SmbConfig) {
        viewModelScope.launch {
            preferencesRepository.saveSmbConfig(config)
            statusMessage.value = "SMB network recording settings saved."
        }
    }

    fun testSmbConnection(config: SmbConfig) {
        viewModelScope.launch {
            statusMessage.value = "Testing SMB connection to ${config.host}..."
            runCatching { smbUploader.testConnection(config) }
                .onSuccess { ok ->
                    statusMessage.value = if (ok) "SMB connection succeeded!" else "SMB connection failed."
                }
                .onFailure { statusMessage.value = "SMB error: ${it.message}" }
        }
    }

    fun saveTmdbApiKey(apiKey: String) {
        viewModelScope.launch {
            preferencesRepository.setTmdbApiKey(apiKey)
            statusMessage.value = "TMDB API key saved."
        }
    }

    // Parental Controls & Backup/Restore
    fun setParentalPin(pin: String) {
        if (pin.length < 4) {
            statusMessage.value = "PIN must be at least 4 digits."
            return
        }
        viewModelScope.launch {
            preferencesRepository.setParentalPin(pin)
            statusMessage.value = "Parental PIN saved and enabled."
        }
    }

    fun toggleParentalControl(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setParentalControlEnabled(enabled)
        }
    }

    fun toggleGroupLocked(group: String) {
        viewModelScope.launch {
            preferencesRepository.toggleGroupLocked(group)
        }
    }

    fun exportBackup() {
        viewModelScope.launch {
            runCatching { backupRestoreManager.exportJson() }
                .onSuccess { json ->
                    backupJsonPreview.value = json
                    statusMessage.value = "Backup JSON generated (${json.length} chars)."
                }
                .onFailure { statusMessage.value = "Backup failed: ${it.message}" }
        }
    }

    fun restoreBackup(rawJson: String) {
        viewModelScope.launch {
            runCatching { backupRestoreManager.restoreJson(rawJson) }
                .onSuccess { count ->
                    statusMessage.value = "Restored $count playlist(s) from backup."
                }
                .onFailure { statusMessage.value = "Restore failed: ${it.message}" }
        }
    }

    fun setAccentTheme(theme: AccentTheme) {
        analyticsTracker.trackFeatureUsed("theme_changed", "tv")
        viewModelScope.launch { preferencesRepository.setAccentTheme(theme) }
    }

    fun toggleAutoFrameRate(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoFrameRateEnabled(enabled) }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            statusMessage.value = "Checking GitHub Releases for updates..."
            runCatching { updateChecker.checkForUpdate() }
                .onSuccess { info ->
                    updateInfo.value = info
                    statusMessage.value = if (info.isUpdateAvailable) {
                        "Update v${info.latestVersion} is available."
                    } else {
                        "You are on the latest version (v${AppUpdateChecker.CURRENT_APP_VERSION})."
                    }
                }
                .onFailure { statusMessage.value = "Update check failed: ${it.message}" }
        }
    }

    fun installAvailableUpdate() {
        val url = updateInfo.value?.apkDownloadUrl ?: return
        viewModelScope.launch {
            statusMessage.value = "Downloading APK update..."
            runCatching { updateChecker.downloadAndPromptInstall(url) }
                .onSuccess { statusMessage.value = "Launching Android package installer..." }
                .onFailure { statusMessage.value = "Download failed: ${it.message}" }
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
                analyticsTracker.trackPlaylistAdded(type.name, "tv")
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
        playerController.release()
        multiviewController.releaseAll()
    }

    private data class CatalogSnapshot(
        val playlists: List<PlaylistSource>,
        val live: List<Channel>,
        val movies: List<Channel>,
        val series: List<Channel>,
        val groups: List<String>,
    )

    private data class EpgSearchSnapshot(
        val epgByChannel: Map<String, List<EpgProgram>>,
        val epgProgramCount: Int,
        val selectedGroup: String,
        val searchQuery: String,
        val searchResults: List<Channel>,
    )

    private data class AdvancedSnapshot(
        val recordings: List<RecordingEntity>,
        val activeRecordingId: Long?,
        val multiviewState: MultiviewUiState,
        val isMultiviewOpen: Boolean,
        val preferences: AppPreferences,
    )

    private data class PlayerSessionSnapshot(
        val activeChannel: Channel?,
        val previousChannel: Channel?,
        val isBrowseOpen: Boolean,
        val zapFilterMode: ChannelFilterMode,
        val playbackState: PlaybackUiState,
    )

    private data class MiscSnapshot(
        val isSyncing: Boolean,
        val statusMessage: String?,
        val backupJson: String?,
        val updateInfo: UpdateInfo?,
        val recentHistory: List<WatchHistoryEntity>,
        val vodMetadata: VodMetadata?,
    )

    private data class WatchlistSnapshot(
        val watchlists: List<Watchlist>,
        val selectedWatchlistId: Long?,
        val selectedWatchlistChannels: List<Channel>,
        val pickerChannel: Channel?,
        val pickerMemberIds: Set<Long>,
    )
}
