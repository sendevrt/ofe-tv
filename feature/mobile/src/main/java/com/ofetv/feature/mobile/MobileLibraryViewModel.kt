package com.ofetv.feature.mobile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.MediaType
import com.ofetv.core.data.model.PlaylistSource
import com.ofetv.core.data.model.PlaylistType
import com.ofetv.core.data.repository.PlaylistRepository
import com.ofetv.core.epg.MediaSyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MobileLibraryUiState(
    val playlists: List<PlaylistSource> = emptyList(),
    val liveChannels: List<Channel> = emptyList(),
    val epgProgramCount: Int = 0,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
)

@HiltViewModel
class MobileLibraryViewModel @Inject constructor(
    private val playlistRepository: PlaylistRepository,
    private val syncCoordinator: MediaSyncCoordinator,
    epgDao: EpgDao,
) : ViewModel() {

    private val syncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<MobileLibraryUiState> = combine(
        playlistRepository.observePlaylists(),
        playlistRepository.observeVisibleChannels(MediaType.LIVE),
        epgDao.observeProgramCount(),
        syncing,
        statusMessage,
    ) { playlists, channels, epgCount, isSyncing, status ->
        MobileLibraryUiState(
            playlists = playlists,
            liveChannels = channels,
            epgProgramCount = epgCount,
            isSyncing = isSyncing,
            statusMessage = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MobileLibraryUiState(),
    )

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
}
