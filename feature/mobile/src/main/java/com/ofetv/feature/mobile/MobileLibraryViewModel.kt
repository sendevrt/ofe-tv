package com.ofetv.feature.mobile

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
import com.ofetv.core.data.preferences.AccentTheme
import com.ofetv.core.data.preferences.AppPreferences
import com.ofetv.core.data.preferences.UserPreferencesRepository
import com.ofetv.core.data.repository.PlaylistRepository
import com.ofetv.core.data.update.AppUpdateChecker
import com.ofetv.core.data.update.UpdateInfo
import com.ofetv.core.epg.MediaSyncCoordinator
import com.ofetv.core.player.DvrRecordingManager
import com.ofetv.core.player.OfeCastController
import com.ofetv.core.player.OfePlayerController
import com.ofetv.core.player.PlaybackUiState
import com.ofetv.core.player.PlayerFactory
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

data class MobileLibraryUiState(
    val playlists: List<PlaylistSource> = emptyList(),
    val liveChannels: List<Channel> = emptyList(),
    val movies: List<Channel> = emptyList(),
    val series: List<Channel> = emptyList(),
    val groups: List<String> = emptyList(),
    val selectedGroup: String = GROUP_ALL,
    val searchQuery: String = "",
    val searchResults: List<Channel> = emptyList(),
    val epgByChannel: Map<String, List<EpgProgram>> = emptyMap(),
    val epgProgramCount: Int = 0,
    val recordings: List<RecordingEntity> = emptyList(),
    val activeRecordingId: Long? = null,
    val appPreferences: AppPreferences = AppPreferences(),
    val updateInfo: UpdateInfo? = null,
    val activeChannel: Channel? = null,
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

    companion object {
        const val GROUP_ALL = "All"
        const val GROUP_FAVORITES = "Favorites"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MobileLibraryViewModel @Inject constructor(
    private val playlistRepository: PlaylistRepository,
    private val syncCoordinator: MediaSyncCoordinator,
    private val dvrRecordingManager: DvrRecordingManager,
    private val castController: OfeCastController,
    private val preferencesRepository: UserPreferencesRepository,
    private val backupRestoreManager: BackupRestoreManager,
    private val updateChecker: AppUpdateChecker,
    private val analyticsTracker: AnalyticsTracker,
    playerFactory: PlayerFactory,
    epgDao: EpgDao,
) : ViewModel() {

    private val playerController = OfePlayerController(playerFactory)

    val exoPlayer: ExoPlayer?
        get() = playerController.exoPlayer

    private val syncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val selectedGroup = MutableStateFlow(MobileLibraryUiState.GROUP_ALL)
    private val searchQuery = MutableStateFlow("")
    private val activeChannel = MutableStateFlow<Channel?>(null)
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

    val uiState: StateFlow<MobileLibraryUiState> = combine(
        catalogFlow,
        epgAndSearchFlow,
        dvrAndPrefsFlow,
        combine(activeChannel, playerController.state) { ch, pb -> ch to pb },
        combine(syncing, statusMessage, updateInfo) { s, m, u -> Triple(s, m, u) },
    ) { catalog, epgSearch, (recs, recId, prefs), (active, playback), (isSyncing, status, update) ->
        MobileLibraryUiState(
            playlists = catalog.playlists,
            liveChannels = catalog.live,
            movies = catalog.movies,
            series = catalog.series,
            groups = catalog.groups,
            selectedGroup = epgSearch.selectedGroup,
            searchQuery = epgSearch.searchQuery,
            searchResults = epgSearch.searchResults,
            epgByChannel = epgSearch.epgByChannel,
            epgProgramCount = epgSearch.epgProgramCount,
            recordings = recs,
            activeRecordingId = recId,
            appPreferences = prefs,
            updateInfo = update,
            activeChannel = active,
            playbackState = playback,
            isSyncing = isSyncing,
            statusMessage = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MobileLibraryUiState(),
    )

    fun selectGroup(group: String) {
        selectedGroup.value = group
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun playChannel(channel: Channel) {
        persistActiveWatchProgress()
        activeChannel.value = channel
        viewModelScope.launch {
            val resumeMs = if (channel.mediaType != MediaType.LIVE) {
                playlistRepository.getResumePositionMs(channel.streamUrl)
            } else {
                0L
            }
            playerController.playStream(
                streamUrl = channel.streamUrl,
                userAgent = channel.userAgent,
                referrer = channel.referrer,
                startPositionMs = resumeMs,
            )
            playlistRepository.recordWatchProgress(channel, resumeMs, 0L)
        }
    }

    fun stopPlayback() {
        persistActiveWatchProgress()
        playerController.release()
        activeChannel.value = null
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
        val list = uiState.value.filteredLiveChannels
        if (list.isEmpty()) return
        val currentIdx = list.indexOfFirst { it.id == activeChannel.value?.id }
        playChannel(list[(currentIdx + 1) % list.size])
    }

    fun zapPrevious() {
        val list = uiState.value.filteredLiveChannels
        if (list.isEmpty()) return
        val currentIdx = list.indexOfFirst { it.id == activeChannel.value?.id }
        val prevIdx = if (currentIdx <= 0) list.lastIndex else currentIdx - 1
        playChannel(list[prevIdx])
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun seekBackward() = playerController.seekRelativeMs(-15_000L)

    fun seekForward() = playerController.seekRelativeMs(15_000L)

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
        playerController.release()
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
}
