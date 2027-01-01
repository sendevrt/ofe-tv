package com.ofetv.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.ofetv.desktop.data.DesktopAccentTheme
import com.ofetv.desktop.data.DesktopBufferProfile
import com.ofetv.desktop.data.DesktopChannel
import com.ofetv.desktop.data.DesktopDvrRecorder
import com.ofetv.desktop.data.DesktopEpgProgram
import com.ofetv.desktop.data.DesktopLocalStorage
import com.ofetv.desktop.data.DesktopM3uExporter
import com.ofetv.desktop.data.DesktopMediaType
import com.ofetv.desktop.data.DesktopPlaylist
import com.ofetv.desktop.data.DesktopPlaylistFetcher
import com.ofetv.desktop.data.DesktopPostHogClient
import com.ofetv.desktop.data.DesktopSentry
import com.ofetv.desktop.data.DesktopStateStore
import com.ofetv.desktop.data.DesktopVideoQualityCap
import com.ofetv.desktop.data.DesktopWatchlist
import com.ofetv.desktop.data.DesktopWatchlistColor
import com.ofetv.desktop.data.DesktopWatchlistIcon
import com.ofetv.desktop.data.DesktopWatchlistItem
import java.io.File
import java.util.UUID
import com.ofetv.desktop.player.CastProtocol
import com.ofetv.desktop.player.DesktopCastDevice
import com.ofetv.desktop.player.DesktopCastManager
import com.ofetv.desktop.player.DesktopPlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class DesktopSection(val label: String) {
    LIVE_TV("Live TV"),
    WATCHLISTS("Watchlists"),
    EPG("TV Guide"),
    MULTIVIEW("Multiview"),
    VOD("Movies & Series"),
    RECORDINGS("Recordings"),
    PLAYLISTS("Playlists"),
    SETTINGS("Settings & Legal"),
}

enum class DesktopChannelFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    GROUP("Group"),
}

enum class DesktopOverlayMode {
    CLEAN,
    CONTROLS,
    CHANNEL_DRAWER,
    MINI_GUIDE,
    ;

    val suspendsAutoHide: Boolean
        get() = this == CHANNEL_DRAWER || this == MINI_GUIDE
}

object DesktopDesignTokens {
    val BgCanvas = Color(0xFF020617)
    val BgSurface = Color(0xFF0F172A)
    val BgElevated = Color(0xFF1E293B)
    val ScrimHeavy = Color(0xEB0B1120)
    val ScrimTop = Color(0xE6020617)
    val ScrimBottom = Color(0xF0020617)
    val ScrimPill = Color(0xAA0B1120)
    val BorderSubtle = Color(0xFF1E293B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF94A3B8)
    val TextDim = Color(0xFF64748B)
    val Danger = Color(0xFFEF4444)
    val DangerSoft = Color(0xFFF87171)
}

/**
 * Centralized state holder for the Desktop app. Owns a single persistent [DesktopPlayerController]
 * so toggling inline ↔ theatre ↔ fullscreen NEVER disposes or restarts playback.
 */
class DesktopAppState(
    private val storage: DesktopLocalStorage,
    private val fetcher: DesktopPlaylistFetcher,
    private val dvrRecorder: DesktopDvrRecorder,
    val analytics: DesktopPostHogClient,
    val playerController: DesktopPlayerController,
    val castManager: DesktopCastManager,
    private val scope: CoroutineScope,
) {
    var store by mutableStateOf(storage.load())
        private set

    var epgByChannel by mutableStateOf(storage.loadEpgCache())
        private set

    var selectedSection by mutableStateOf(DesktopSection.LIVE_TV)
    var browseSelectedGroup by mutableStateOf("All")
    var browseSearchQuery by mutableStateOf("")

    var activeChannel by mutableStateOf<DesktopChannel?>(null)
        private set
    var previousChannel by mutableStateOf<DesktopChannel?>(null)
        private set

    /** True while video fills the app window (hiding sidebar) without OS fullscreen. */
    var isTheatreMode by mutableStateOf(false)

    /** True while OS WindowPlacement.Fullscreen is active (synced bi-directionally with WindowState). */
    var isFullscreen by mutableStateOf(false)

    /** Single overlay state machine shared across windowed, theatre, and fullscreen playback. */
    var overlayMode by mutableStateOf(DesktopOverlayMode.CONTROLS)
    var hudInteractionTick by mutableIntStateOf(0)
        private set

    var drawerFilter by mutableStateOf(DesktopChannelFilter.ALL)
    var drawerWatchlistId by mutableStateOf<String?>(null)
    var drawerSearch by mutableStateOf("")

    var selectedWatchlistId by mutableStateOf<String?>(null)
    var watchlistPickerChannel by mutableStateOf<DesktopChannel?>(null)
    var showCreateWatchlistDialog by mutableStateOf(false)
    var editingWatchlist by mutableStateOf<DesktopWatchlist?>(null)

    /** Number-entry OSD buffer for direct channel tuning. */
    var numberTuneDigits by mutableStateOf("")
        private set
    private var numberTuneJob: Job? = null

    /** Tracks whether any text field has keyboard focus so global shortcuts never eat typing. */
    var isTextInputFocused by mutableStateOf(false)

    var activeRecordingId by mutableStateOf<String?>(null)
        private set
    var activeRecordingChannelId by mutableStateOf<String?>(null)
        private set

    var multiviewChannels by mutableStateOf<List<DesktopChannel>>(emptyList())
    var multiviewAudioIdx by mutableIntStateOf(0)

    var castDevices by mutableStateOf<List<DesktopCastDevice>>(emptyList())
        private set
    var activeCastDevice by mutableStateOf<DesktopCastDevice?>(null)
        private set
    var isScanningCast by mutableStateOf(false)
        private set
    var showCastDialog by mutableStateOf(false)
    var showQualityDialog by mutableStateOf(false)

    var isSyncing by mutableStateOf(false)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set
    private var statusClearJob: Job? = null

    var transientToast by mutableStateOf<String?>(null)
        private set
    private var toastClearJob: Job? = null

    val accentColor: Color
        get() = Color(store.preferences.accentTheme.primaryArgb)

    val favoriteUrls: Set<String>
        get() = store.preferences.favoriteUrls.toSet()

    val liveChannels: List<DesktopChannel>
        get() {
            val enabledIds = store.playlists.filter { it.isEnabled }.map { it.id }.toSet()
            return store.channels.filter {
                it.playlistId in enabledIds && it.mediaType == DesktopMediaType.LIVE && !it.isHidden
            }
        }

    val vodChannels: List<DesktopChannel>
        get() {
            val enabledIds = store.playlists.filter { it.isEnabled }.map { it.id }.toSet()
            return store.channels.filter {
                it.playlistId in enabledIds && it.mediaType != DesktopMediaType.LIVE && !it.isHidden
            }
        }

    /** Unified channel list used identically by zapping and the quick channel drawer. */
    fun playerChannelList(query: String = ""): List<DesktopChannel> {
        val trimmed = query.trim()
        val wlId = drawerWatchlistId
        val base = if (wlId != null) {
            channelsForWatchlist(wlId)
        } else {
            val favs = favoriteUrls
            val curGroup = activeChannel?.groupTitle
            liveChannels.filter { ch ->
                when (drawerFilter) {
                    DesktopChannelFilter.ALL -> true
                    DesktopChannelFilter.FAVORITES -> ch.streamUrl in favs
                    DesktopChannelFilter.GROUP -> curGroup.isNullOrBlank() || ch.groupTitle == curGroup
                }
            }
        }
        return base.filter { ch ->
            trimmed.isEmpty() ||
                ch.name.contains(trimmed, ignoreCase = true) ||
                ch.groupTitle.contains(trimmed, ignoreCase = true) ||
                ch.channelNumber.toString().contains(trimmed)
        }
    }

    // ── Custom Watchlists ────────────────────────────────────────────────────────

    val watchlists: List<DesktopWatchlist>
        get() = store.watchlists

    fun channelsForWatchlist(watchlistId: String): List<DesktopChannel> {
        val wl = store.watchlists.firstOrNull { it.id == watchlistId } ?: return emptyList()
        val enabledIds = store.playlists.filter { it.isEnabled }.map { it.id }.toSet()
        val liveByUrl = store.channels
            .filter { it.playlistId in enabledIds }
            .associateBy { it.streamUrl }
        return wl.items.map { item ->
            liveByUrl[item.streamUrl] ?: DesktopChannel(
                id = "wl_${wl.id}_${item.streamUrl.hashCode()}",
                playlistId = "",
                name = item.channelName,
                groupTitle = item.groupTitle,
                streamUrl = item.streamUrl,
                mediaType = item.mediaType,
                logoUrl = item.logoUrl,
                epgChannelId = item.epgChannelId,
            )
        }
    }

    fun watchlistIdsForChannel(streamUrl: String): Set<String> =
        store.watchlists
            .filter { wl -> wl.items.any { it.streamUrl == streamUrl } }
            .map { it.id }
            .toSet()

    fun createWatchlist(
        name: String,
        icon: DesktopWatchlistIcon = DesktopWatchlistIcon.STAR,
        colorArgb: Long = DesktopWatchlistColor.GOLD.argb,
    ): DesktopWatchlist? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val initialItems = watchlistPickerChannel?.let { ch ->
            listOf(
                DesktopWatchlistItem(
                    streamUrl = ch.streamUrl,
                    channelName = ch.name,
                    groupTitle = ch.groupTitle,
                    logoUrl = ch.logoUrl,
                    epgChannelId = ch.epgChannelId,
                    mediaType = ch.mediaType,
                ),
            )
        }.orEmpty()
        val created = DesktopWatchlist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            icon = icon,
            colorArgb = colorArgb,
            items = initialItems,
        )
        updateStore { it.copy(watchlists = it.watchlists + created) }
        selectedWatchlistId = created.id
        analytics.track("feature_used", mapOf("feature" to "watchlist_created"))
        setStatus("Created watchlist \"$trimmed\".")
        return created
    }

    fun updateWatchlist(
        watchlistId: String,
        name: String,
        icon: DesktopWatchlistIcon,
        colorArgb: Long,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updateStore { s ->
            s.copy(
                watchlists = s.watchlists.map { wl ->
                    if (wl.id == watchlistId) wl.copy(name = trimmed, icon = icon, colorArgb = colorArgb) else wl
                },
            )
        }
        setStatus("Updated watchlist \"$trimmed\".")
    }

    fun deleteWatchlist(watchlistId: String) {
        val remaining = store.watchlists.filterNot { it.id == watchlistId }
        if (selectedWatchlistId == watchlistId) {
            selectedWatchlistId = remaining.firstOrNull()?.id
        }
        if (drawerWatchlistId == watchlistId) {
            drawerWatchlistId = null
        }
        updateStore { it.copy(watchlists = remaining) }
        setStatus("Watchlist deleted.")
    }

    fun toggleChannelInWatchlist(watchlistId: String, channel: DesktopChannel): Boolean {
        var added = false
        val updated = store.watchlists.map { wl ->
            if (wl.id != watchlistId) {
                wl
            } else if (wl.items.any { it.streamUrl == channel.streamUrl }) {
                added = false
                wl.copy(items = wl.items.filterNot { it.streamUrl == channel.streamUrl })
            } else {
                added = true
                wl.copy(
                    items = wl.items + DesktopWatchlistItem(
                        streamUrl = channel.streamUrl,
                        channelName = channel.name,
                        groupTitle = channel.groupTitle,
                        logoUrl = channel.logoUrl,
                        epgChannelId = channel.epgChannelId,
                        mediaType = channel.mediaType,
                    ),
                )
            }
        }
        updateStore { it.copy(watchlists = updated) }
        if (added) {
            analytics.track("feature_used", mapOf("feature" to "watchlist_item_added"))
        }
        return added
    }

    fun removeChannelFromWatchlist(watchlistId: String, streamUrl: String) {
        updateStore { s ->
            s.copy(
                watchlists = s.watchlists.map { wl ->
                    if (wl.id == watchlistId) {
                        wl.copy(items = wl.items.filterNot { it.streamUrl == streamUrl })
                    } else {
                        wl
                    }
                },
            )
        }
    }

    fun moveWatchlistItem(watchlistId: String, streamUrl: String, moveUp: Boolean) {
        updateStore { s ->
            s.copy(
                watchlists = s.watchlists.map { wl ->
                    if (wl.id != watchlistId) return@map wl
                    val idx = wl.items.indexOfFirst { it.streamUrl == streamUrl }
                    val targetIdx = if (moveUp) idx - 1 else idx + 1
                    if (idx < 0 || targetIdx !in wl.items.indices) return@map wl
                    val mutable = wl.items.toMutableList()
                    val moved = mutable.removeAt(idx)
                    mutable.add(targetIdx, moved)
                    wl.copy(items = mutable)
                },
            )
        }
    }

    fun buildWatchlistM3u(watchlistId: String): Pair<String, String>? {
        val wl = store.watchlists.firstOrNull { it.id == watchlistId } ?: return null
        val channels = channelsForWatchlist(watchlistId)
        val fileName = DesktopM3uExporter.suggestedFileName(wl.name)
        val content = DesktopM3uExporter.exportWatchlist(wl.name, channels)
        return fileName to content
    }

    fun exportWatchlistM3uToFile(watchlistId: String, targetFile: File): Boolean {
        val (_, content) = buildWatchlistM3u(watchlistId) ?: return false
        return runCatching {
            targetFile.parentFile?.mkdirs()
            targetFile.writeText(content, Charsets.UTF_8)
            analytics.track("feature_used", mapOf("feature" to "watchlist_m3u_export"))
            setStatus("Exported M3U to ${targetFile.absolutePath}")
            showToast("Exported ${targetFile.name}")
            true
        }.getOrElse { err ->
            setStatus("Export failed: ${err.message}")
            false
        }
    }

    fun bumpHud() {
        hudInteractionTick++
    }

    fun revealHud() {
        if (overlayMode == DesktopOverlayMode.CLEAN) {
            overlayMode = DesktopOverlayMode.CONTROLS
        }
        bumpHud()
    }

    fun showToast(message: String) {
        transientToast = message
        toastClearJob?.cancel()
        toastClearJob = scope.launch {
            delay(2_000)
            transientToast = null
        }
    }

    fun setStatus(message: String, autoClearMs: Long = 5_000L) {
        statusMessage = message
        statusClearJob?.cancel()
        if (autoClearMs > 0L) {
            statusClearJob = scope.launch {
                delay(autoClearMs)
                statusMessage = null
            }
        }
    }

    private fun updateStore(transform: (DesktopStateStore) -> DesktopStateStore) {
        val next = transform(store)
        store = next
        storage.save(next)
    }

    fun acceptDisclaimer() {
        updateStore { it.copy(preferences = it.preferences.copy(disclaimerAccepted = true)) }
    }

    fun playChannel(channel: DesktopChannel) {
        val prev = activeChannel
        if (prev != null && prev.id != channel.id) {
            previousChannel = prev
        }
        activeChannel = channel
        val dlnaTarget = activeCastDevice?.takeIf { it.protocol == CastProtocol.DLNA }
        if (dlnaTarget != null) {
            castChannelToDevice(dlnaTarget, channel)
        } else {
            val prefs = store.preferences
            playerController.play(
                streamUrl = channel.streamUrl,
                userAgent = channel.userAgent,
                referrer = channel.referrer,
                maxVideoWidth = prefs.videoQualityCap.maxWidth,
                maxVideoHeight = prefs.videoQualityCap.maxHeight,
                networkCachingMs = prefs.bufferProfile.networkCachingMs,
            )
        }
        revealHud()
    }

    fun openCastDialog() {
        showCastDialog = true
        scanCastDevices()
    }

    fun scanCastDevices() {
        if (isScanningCast) return
        scope.launch {
            isScanningCast = true
            runCatching { castManager.discoverDevices() }
                .onSuccess { castDevices = it }
                .onFailure { showToast("Cast scan failed: ${it.message}") }
            isScanningCast = false
        }
    }

    fun castChannelToDevice(device: DesktopCastDevice, channel: DesktopChannel? = activeChannel) {
        val targetChannel = channel ?: return
        analytics.track("feature_used", mapOf("feature" to "desktop_cast_${device.protocol.name.lowercase()}"))
        when (device.protocol) {
            CastProtocol.CHROMECAST -> {
                activeCastDevice = device
                playerController.setRenderer(device.vlcRendererItem)
                showToast("Casting to ${device.name}")
                showCastDialog = false
            }
            CastProtocol.DLNA -> {
                scope.launch {
                    showToast("Connecting to ${device.name}...")
                    runCatching {
                        castManager.castToDlna(device, targetChannel.streamUrl, targetChannel.name)
                    }.onSuccess {
                        activeCastDevice = device
                        playerController.stop()
                        showToast("Casting ${targetChannel.name} to ${device.name}")
                        showCastDialog = false
                    }.onFailure { err ->
                        showToast("DLNA cast failed: ${err.message ?: "Unable to connect"}")
                    }
                }
            }
        }
    }

    fun stopCasting() {
        val current = activeCastDevice ?: return
        activeCastDevice = null
        when (current.protocol) {
            CastProtocol.CHROMECAST -> playerController.setRenderer(null)
            CastProtocol.DLNA -> {
                scope.launch { castManager.stopDlna(current) }
                activeChannel?.let { ch ->
                    val prefs = store.preferences
                    playerController.play(
                        streamUrl = ch.streamUrl,
                        userAgent = ch.userAgent,
                        referrer = ch.referrer,
                        maxVideoWidth = prefs.videoQualityCap.maxWidth,
                        maxVideoHeight = prefs.videoQualityCap.maxHeight,
                        networkCachingMs = prefs.bufferProfile.networkCachingMs,
                    )
                }
            }
        }
        showToast("Returned playback to this device")
        showCastDialog = false
    }

    fun closePlayer() {
        playerController.stop()
        activeChannel = null
        isFullscreen = false
        isTheatreMode = false
        overlayMode = DesktopOverlayMode.CONTROLS
    }

    fun zapChannel(delta: Int) {
        val list = playerChannelList().ifEmpty { liveChannels }
        if (list.isEmpty()) return
        val curIdx = list.indexOfFirst { it.id == activeChannel?.id }
        val nextIdx = if (curIdx < 0) 0 else (curIdx + delta + list.size) % list.size
        playChannel(list[nextIdx])
    }

    fun recallLastChannel() {
        val prev = previousChannel
        if (prev != null) {
            playChannel(prev)
        } else {
            showToast("No previous channel")
        }
    }

    fun appendNumberDigit(digit: Int) {
        if (digit !in 0..9) return
        val next = if (numberTuneDigits.length >= 4) digit.toString() else numberTuneDigits + digit.toString()
        numberTuneDigits = next
        numberTuneJob?.cancel()
        numberTuneJob = scope.launch {
            delay(1_500)
            commitNumberTune()
        }
    }

    fun commitNumberTune() {
        val num = numberTuneDigits.toIntOrNull()
        numberTuneDigits = ""
        numberTuneJob?.cancel()
        if (num == null || num <= 0) return
        val target = liveChannels.firstOrNull { it.channelNumber == num }
            ?: liveChannels.getOrNull(num - 1)
        if (target != null) {
            playChannel(target)
        } else {
            showToast("Channel $num not found")
        }
    }

    fun toggleFavorite(channel: DesktopChannel) {
        val isFav = channel.streamUrl in store.preferences.favoriteUrls
        updateStore { st ->
            val nextFavs = if (isFav) {
                st.preferences.favoriteUrls - channel.streamUrl
            } else {
                st.preferences.favoriteUrls + channel.streamUrl
            }
            st.copy(preferences = st.preferences.copy(favoriteUrls = nextFavs))
        }
        showToast(if (isFav) "Removed from Favorites" else "Added to Favorites")
    }

    fun toggleRecord(channel: DesktopChannel) {
        val currentId = activeRecordingId
        if (currentId != null) {
            dvrRecorder.stopRecording(currentId)
            activeRecordingId = null
            activeRecordingChannelId = null
            setStatus("Recording saved.")
            showToast("Recording saved")
        } else {
            analytics.track("feature_used", mapOf("feature" to "dvr_record"))
            val rec = dvrRecorder.startRecording(channel) { updated ->
                updateStore { st ->
                    val others = st.recordings.filterNot { it.id == updated.id }
                    st.copy(recordings = listOf(updated) + others)
                }
            }
            activeRecordingId = rec.id
            activeRecordingChannelId = channel.id
            setStatus("Recording ${channel.name}...")
            showToast("Recording started")
        }
    }

    fun stopRecording(id: String) {
        dvrRecorder.stopRecording(id)
        if (activeRecordingId == id) {
            activeRecordingId = null
            activeRecordingChannelId = null
        }
        setStatus("Recording stopped.")
    }

    fun setAccentTheme(theme: DesktopAccentTheme) {
        updateStore { it.copy(preferences = it.preferences.copy(accentTheme = theme)) }
    }

    fun setVideoQualityCap(cap: DesktopVideoQualityCap) {
        updateStore { it.copy(preferences = it.preferences.copy(videoQualityCap = cap)) }
        analytics.track("feature_used", mapOf("feature" to "video_quality_${cap.name.lowercase()}"))
        showToast("Max Quality: ${cap.label}")
        activeChannel?.let { ch ->
            if (activeCastDevice == null) {
                val prefs = store.preferences
                playerController.play(
                    streamUrl = ch.streamUrl,
                    userAgent = ch.userAgent,
                    referrer = ch.referrer,
                    maxVideoWidth = cap.maxWidth,
                    maxVideoHeight = cap.maxHeight,
                    networkCachingMs = prefs.bufferProfile.networkCachingMs,
                )
            }
        }
    }

    fun setBufferProfile(profile: DesktopBufferProfile) {
        updateStore { it.copy(preferences = it.preferences.copy(bufferProfile = profile)) }
        showToast("Buffer: ${profile.label}")
        activeChannel?.let { ch ->
            if (activeCastDevice == null) {
                val prefs = store.preferences
                playerController.play(
                    streamUrl = ch.streamUrl,
                    userAgent = ch.userAgent,
                    referrer = ch.referrer,
                    maxVideoWidth = prefs.videoQualityCap.maxWidth,
                    maxVideoHeight = prefs.videoQualityCap.maxHeight,
                    networkCachingMs = profile.networkCachingMs,
                )
            }
        }
    }

    fun adjustEpgOffset(deltaHours: Int) {
        updateStore {
            val next = (it.preferences.epgTimeOffsetHours + deltaHours).coerceIn(-12, 12)
            it.copy(preferences = it.preferences.copy(epgTimeOffsetHours = next))
        }
    }

    fun addAndSyncPlaylist(playlist: DesktopPlaylist) {
        scope.launch {
            isSyncing = true
            setStatus("Syncing ${playlist.name}...", autoClearMs = 0L)
            val syncTx = DesktopSentry.startTransaction("playlist.sync", "media.sync")
            syncTx?.setTag("playlist_type", playlist.type.name)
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
                    val epgTx = DesktopSentry.startTransaction("epg.sync", "media.epg")
                    runCatching {
                        val parsed = fetcher.fetchEpg(resolvedEpg, playlist.customUserAgent)
                        val merged = epgByChannel + parsed
                        epgByChannel = merged
                        storage.saveEpgCache(merged)
                        parsed.values.sumOf { it.size }
                    }.onSuccess {
                        DesktopSentry.finishTransaction(epgTx, ok = true)
                    }.onFailure { err ->
                        DesktopSentry.finishTransaction(epgTx, ok = false)
                        DesktopSentry.captureException(err, category = "epg_sync")
                    }.getOrDefault(0)
                } else 0
                analytics.track("playlist_added", mapOf("playlist_type" to playlist.type.name))
                DesktopSentry.finishTransaction(syncTx, ok = true)
                setStatus("Imported ${result.channels.size} channels and $epgCount EPG entries.")
            }.onFailure { err ->
                DesktopSentry.finishTransaction(syncTx, ok = false)
                DesktopSentry.captureException(err, category = "playlist_sync", extras = mapOf("playlist_type" to playlist.type.name))
                setStatus("Sync failed: ${err.message}")
            }
            isSyncing = false
        }
    }

    fun deletePlaylist(id: String) {
        updateStore { st ->
            st.copy(
                playlists = st.playlists.filterNot { it.id == id },
                channels = st.channels.filterNot { it.playlistId == id },
            )
        }
        setStatus("Playlist deleted.")
    }

    /**
     * Layered Esc behavior: closes drawer/guide -> hides HUD -> exits fullscreen -> exits theatre.
     * Never accidentally closes/kills the player!
     */
    fun handleEscape(): Boolean {
        if (showQualityDialog) {
            showQualityDialog = false
            return true
        }
        if (showCastDialog) {
            showCastDialog = false
            return true
        }
        if (numberTuneDigits.isNotEmpty()) {
            numberTuneDigits = ""
            numberTuneJob?.cancel()
            return true
        }
        return when {
            overlayMode == DesktopOverlayMode.CHANNEL_DRAWER || overlayMode == DesktopOverlayMode.MINI_GUIDE -> {
                overlayMode = DesktopOverlayMode.CONTROLS
                bumpHud()
                true
            }
            isFullscreen -> {
                isFullscreen = false
                revealHud()
                true
            }
            isTheatreMode -> {
                isTheatreMode = false
                revealHud()
                true
            }
            overlayMode == DesktopOverlayMode.CONTROLS && activeChannel != null -> {
                overlayMode = DesktopOverlayMode.CLEAN
                true
            }
            else -> false
        }
    }

    fun currentAndNextProgram(channel: DesktopChannel, nowMs: Long = System.currentTimeMillis()): Pair<DesktopEpgProgram?, DesktopEpgProgram?> {
        val offsetMs = store.preferences.epgTimeOffsetHours * 3_600_000L
        val progs = channel.epgChannelId?.let { epgByChannel[it] }.orEmpty()
        val current = progs.firstOrNull { nowMs in (it.startEpochMs + offsetMs)..(it.endEpochMs + offsetMs) }
        val next = progs.firstOrNull { (it.startEpochMs + offsetMs) >= ((current?.endEpochMs?.plus(offsetMs)) ?: nowMs) }
        return current to next
    }
}
