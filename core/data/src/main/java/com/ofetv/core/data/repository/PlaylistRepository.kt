package com.ofetv.core.data.repository

import android.content.Context
import android.net.Uri
import com.ofetv.core.data.db.ChannelDao
import com.ofetv.core.data.db.ChannelEntity
import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.db.PlaylistDao
import com.ofetv.core.data.db.PlaylistEntity
import com.ofetv.core.data.db.WatchHistoryDao
import com.ofetv.core.data.db.WatchHistoryEntity
import com.ofetv.core.data.db.WatchlistDao
import com.ofetv.core.data.db.WatchlistEntity
import com.ofetv.core.data.db.WatchlistItemEntity
import com.ofetv.core.data.model.Channel
import com.ofetv.core.data.model.EpgProgram
import com.ofetv.core.data.model.MediaType
import com.ofetv.core.data.model.PlaylistSource
import com.ofetv.core.data.model.PlaylistType
import com.ofetv.core.data.model.Watchlist
import com.ofetv.core.data.model.WatchlistColor
import com.ofetv.core.data.model.WatchlistIcon
import com.ofetv.core.data.parser.M3uExporter
import com.ofetv.core.data.parser.M3uParser
import com.ofetv.core.data.parser.StalkerPortalClient
import com.ofetv.core.data.parser.XtreamCodesClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class PlaylistSyncSummary(
    val playlistId: Long,
    val channelsImported: Int,
    val epgUrlToSync: String?,
    val customUserAgent: String?,
)

@Singleton
class PlaylistRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistDao: PlaylistDao,
    private val channelDao: ChannelDao,
    private val epgDao: EpgDao,
    private val watchHistoryDao: WatchHistoryDao,
    private val watchlistDao: WatchlistDao,
    private val okHttpClient: OkHttpClient,
    private val m3uParser: M3uParser,
    private val xtreamCodesClient: XtreamCodesClient,
    private val stalkerPortalClient: StalkerPortalClient,
) {
    fun observePlaylists(): Flow<List<PlaylistSource>> =
        playlistDao.observePlaylistsWithCount().map { list ->
            list.map { item ->
                PlaylistSource(
                    id = item.id,
                    name = item.name,
                    type = runCatching { PlaylistType.valueOf(item.type) }.getOrDefault(PlaylistType.M3U),
                    url = item.url,
                    username = item.username,
                    password = item.password,
                    macAddress = item.macAddress,
                    epgUrl = item.epgUrl,
                    customUserAgent = item.customUserAgent,
                    isEnabled = item.isEnabled,
                    autoRefreshHours = item.autoRefreshHours,
                    lastSyncedEpochMs = item.lastSyncedEpochMs,
                    channelCount = item.channelCount,
                )
            }
        }

    fun observeVisibleChannels(mediaType: MediaType = MediaType.LIVE): Flow<List<Channel>> =
        channelDao.observeVisibleByType(mediaType.name).map { entities ->
            entities.map { it.toDomain() }
        }

    fun observeGroups(mediaType: MediaType = MediaType.LIVE): Flow<List<String>> =
        channelDao.observeGroups(mediaType.name)

    fun observeFavorites(): Flow<List<Channel>> =
        channelDao.observeFavorites().map { list -> list.map { it.toDomain() } }

    fun searchChannels(query: String): Flow<List<Channel>> =
        channelDao.searchVisible(query.trim()).map { list -> list.map { it.toDomain() } }

    fun observeRecentHistory(limit: Int = 25): Flow<List<WatchHistoryEntity>> =
        watchHistoryDao.observeRecent(limit)

    suspend fun getResumePositionMs(streamUrl: String): Long =
        watchHistoryDao.getByStreamUrl(streamUrl)?.lastPositionMs ?: 0L

    suspend fun recordWatchProgress(channel: Channel, positionMs: Long, durationMs: Long) {
        watchHistoryDao.upsert(
            WatchHistoryEntity(
                streamUrl = channel.streamUrl,
                channelId = channel.id,
                channelName = channel.name,
                groupTitle = channel.groupTitle,
                mediaType = channel.mediaType.name,
                logoUrl = channel.logoUrl,
                lastPositionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                watchedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearWatchHistory() {
        watchHistoryDao.clearAll()
    }

    // ── Custom Watchlists ────────────────────────────────────────────────────────

    fun observeWatchlists(): Flow<List<Watchlist>> =
        watchlistDao.observeWatchlistsWithCount().map { list ->
            list.map { item ->
                Watchlist(
                    id = item.id,
                    name = item.name,
                    icon = runCatching { WatchlistIcon.valueOf(item.icon) }.getOrDefault(WatchlistIcon.STAR),
                    colorArgb = item.colorArgb,
                    sortOrder = item.sortOrder,
                    createdAtEpochMs = item.createdAtEpochMs,
                    itemCount = item.itemCount,
                )
            }
        }

    fun observeWatchlistChannels(watchlistId: Long): Flow<List<Channel>> =
        combine(
            watchlistDao.observeItems(watchlistId),
            channelDao.observeAllEnabled(),
        ) { items, enabledChannels ->
            val byUrl = enabledChannels.associateBy { it.streamUrl }
            items.map { item ->
                byUrl[item.streamUrl]?.toDomain() ?: item.toFallbackChannel()
            }
        }

    fun observeWatchlistIdsForStream(streamUrl: String): Flow<Set<Long>> =
        watchlistDao.observeWatchlistIdsForStream(streamUrl).map { it.toSet() }

    suspend fun createWatchlist(
        name: String,
        icon: WatchlistIcon = WatchlistIcon.STAR,
        colorArgb: Long = WatchlistColor.GOLD.argb,
    ): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Watchlist name cannot be empty" }
        val nextSort = (watchlistDao.getMaxWatchlistSortOrder() ?: -1) + 1
        return watchlistDao.insertWatchlist(
            WatchlistEntity(
                name = trimmed,
                icon = icon.name,
                colorArgb = colorArgb,
                sortOrder = nextSort,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateWatchlist(
        watchlistId: Long,
        name: String,
        icon: WatchlistIcon,
        colorArgb: Long,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        watchlistDao.updateWatchlist(watchlistId, trimmed, icon.name, colorArgb)
    }

    suspend fun deleteWatchlist(watchlistId: Long) {
        watchlistDao.deleteWatchlist(watchlistId)
    }

    suspend fun addChannelToWatchlist(watchlistId: Long, channel: Channel) {
        val nextSort = (watchlistDao.getMaxItemSortOrder(watchlistId) ?: -1) + 1
        watchlistDao.insertItem(
            WatchlistItemEntity(
                watchlistId = watchlistId,
                streamUrl = channel.streamUrl,
                channelName = channel.name,
                groupTitle = channel.groupTitle,
                logoUrl = channel.logoUrl,
                epgChannelId = channel.epgChannelId,
                mediaType = channel.mediaType.name,
                sortOrder = nextSort,
                addedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeChannelFromWatchlist(watchlistId: Long, streamUrl: String) {
        watchlistDao.deleteItem(watchlistId, streamUrl)
    }

    suspend fun toggleChannelInWatchlist(watchlistId: Long, channel: Channel): Boolean {
        val existingIds = watchlistDao.getWatchlistIdsForStream(channel.streamUrl)
        return if (watchlistId in existingIds) {
            watchlistDao.deleteItem(watchlistId, channel.streamUrl)
            false
        } else {
            addChannelToWatchlist(watchlistId, channel)
            true
        }
    }

    suspend fun moveWatchlistItem(watchlistId: Long, streamUrl: String, moveUp: Boolean) {
        val items = watchlistDao.getItems(watchlistId)
        val idx = items.indexOfFirst { it.streamUrl == streamUrl }
        if (idx < 0) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in items.indices) return
        val reordered = items.toMutableList()
        val moved = reordered.removeAt(idx)
        reordered.add(targetIdx, moved)
        reordered.forEachIndexed { index, item ->
            if (item.sortOrder != index) {
                watchlistDao.updateItemSortOrder(item.id, index)
            }
        }
    }

    suspend fun exportWatchlistM3u(watchlistId: Long): Pair<String, String>? {
        val watchlist = watchlistDao.getById(watchlistId) ?: return null
        val items = watchlistDao.getItems(watchlistId)
        val byUrl = channelDao.getAllEnabled().associateBy { it.streamUrl }
        val channels = items.map { item ->
            byUrl[item.streamUrl]?.toDomain() ?: item.toFallbackChannel()
        }
        val fileName = M3uExporter.suggestedFileName(watchlist.name)
        val content = M3uExporter.exportWatchlist(watchlist.name, channels)
        return fileName to content
    }

    private fun WatchlistItemEntity.toFallbackChannel(): Channel = Channel(
        id = -id,
        playlistId = 0L,
        name = channelName,
        groupTitle = groupTitle,
        streamUrl = streamUrl,
        mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.LIVE),
        logoUrl = logoUrl,
        epgChannelId = epgChannelId,
        sortOrder = sortOrder,
    )

    fun observeEpgWindow(fromEpochMs: Long, toEpochMs: Long): Flow<Map<String, List<EpgProgram>>> =
        epgDao.observeProgramsInWindow(fromEpochMs, toEpochMs).map { entities ->
            entities.map {
                EpgProgram(
                    id = it.id,
                    epgChannelId = it.epgChannelId,
                    title = it.title,
                    description = it.description,
                    category = it.category,
                    startEpochMs = it.startEpochMs,
                    endEpochMs = it.endEpochMs,
                )
            }.groupBy { it.epgChannelId }
        }

    suspend fun addPlaylist(source: PlaylistSource): Long = playlistDao.upsert(
        PlaylistEntity(
            id = source.id,
            name = source.name.trim(),
            type = source.type.name,
            url = source.url.trim(),
            username = source.username?.trim()?.ifEmpty { null },
            password = source.password?.trim()?.ifEmpty { null },
            macAddress = source.macAddress?.trim()?.ifEmpty { null },
            epgUrl = source.epgUrl?.trim()?.ifEmpty { null },
            customUserAgent = source.customUserAgent?.trim()?.ifEmpty { null },
            isEnabled = source.isEnabled,
            autoRefreshHours = source.autoRefreshHours,
            lastSyncedEpochMs = source.lastSyncedEpochMs,
        ),
    )

    suspend fun setPlaylistEnabled(playlistId: Long, enabled: Boolean) {
        playlistDao.setEnabled(playlistId, enabled)
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deleteById(playlistId)
    }

    suspend fun setChannelFavorite(channelId: Long, favorite: Boolean) {
        channelDao.setFavorite(channelId, favorite)
    }

    suspend fun setChannelHidden(channelId: Long, hidden: Boolean) {
        channelDao.setHidden(channelId, hidden)
    }

    suspend fun unhideAllChannels(): Int = channelDao.unhideAllChannels()

    fun observeHiddenChannelCount(): Flow<Int> = channelDao.observeHiddenCount()

    suspend fun renameChannel(channelId: Long, newName: String, newGroup: String) {
        channelDao.updateCustomization(channelId, newName.trim(), newGroup.trim())
    }

    suspend fun getEnabledPlaylistIds(): List<Long> =
        playlistDao.getEnabledPlaylists().map { it.id }

    suspend fun syncPlaylist(playlistId: Long): PlaylistSyncSummary = withContext(Dispatchers.IO) {
        val entity = playlistDao.getById(playlistId)
            ?: throw IllegalArgumentException("Playlist $playlistId not found")

        val type = runCatching { PlaylistType.valueOf(entity.type) }.getOrDefault(PlaylistType.M3U)
        val existingFavorites = channelDao.getFavoriteUrlsForPlaylist(playlistId).toHashSet()
        val existingHidden = channelDao.getHiddenUrlsForPlaylist(playlistId).toHashSet()

        var discoveredEpgUrl: String? = null
        val parsedChannels: List<Channel> = when (type) {
            PlaylistType.M3U -> {
                val result = fetchAndParseM3u(entity)
                discoveredEpgUrl = result.discoveredEpgUrl
                result.channels
            }
            PlaylistType.XTREAM_CODES -> {
                val user = entity.username.orEmpty()
                val pass = entity.password.orEmpty()
                val result = xtreamCodesClient.fetchAll(
                    serverUrl = entity.url,
                    username = user,
                    password = pass,
                    playlistId = playlistId,
                    userAgent = entity.customUserAgent,
                )
                discoveredEpgUrl = result.epgUrl
                result.channels
            }
            PlaylistType.STALKER_PORTAL -> {
                val mac = entity.macAddress.orEmpty()
                stalkerPortalClient.fetchChannels(
                    portalUrl = entity.url,
                    macAddress = mac,
                    playlistId = playlistId,
                    userAgent = entity.customUserAgent,
                )
            }
        }

        channelDao.deleteByPlaylistId(playlistId)

        val entitiesToInsert = parsedChannels.map { channel ->
            ChannelEntity(
                playlistId = playlistId,
                name = channel.name,
                groupTitle = channel.groupTitle,
                streamUrl = channel.streamUrl,
                mediaType = channel.mediaType.name,
                logoUrl = channel.logoUrl,
                epgChannelId = channel.epgChannelId,
                channelNumber = channel.channelNumber,
                sortOrder = channel.sortOrder,
                isFavorite = channel.streamUrl in existingFavorites,
                isHidden = channel.streamUrl in existingHidden,
                catchupDays = channel.catchupDays,
                catchupType = channel.catchupType,
                catchupSource = channel.catchupSource,
                userAgent = channel.userAgent,
                referrer = channel.referrer,
            )
        }

        entitiesToInsert.chunked(500).forEach { chunk ->
            channelDao.insertAll(chunk)
        }

        val resolvedEpgUrl = entity.epgUrl?.ifBlank { null } ?: discoveredEpgUrl
        playlistDao.markSynced(
            playlistId = playlistId,
            syncedAt = System.currentTimeMillis(),
            discoveredEpgUrl = discoveredEpgUrl,
        )

        PlaylistSyncSummary(
            playlistId = playlistId,
            channelsImported = entitiesToInsert.size,
            epgUrlToSync = resolvedEpgUrl,
            customUserAgent = entity.customUserAgent,
        )
    }

    private fun fetchAndParseM3u(entity: PlaylistEntity) =
        if (entity.url.startsWith("content://") || entity.url.startsWith("file://")) {
            val uri = Uri.parse(entity.url)
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to open local playlist: ${entity.url}")
            stream.use { m3uParser.parse(it, entity.id, entity.customUserAgent) }
        } else {
            val reqBuilder = Request.Builder().url(entity.url).get()
            if (!entity.customUserAgent.isNullOrBlank()) {
                reqBuilder.header("User-Agent", entity.customUserAgent)
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Failed to download playlist: HTTP ${response.code}")
                }
                val stream = response.body?.byteStream()
                    ?: throw IOException("Empty playlist response")
                m3uParser.parse(stream, entity.id, entity.customUserAgent)
            }
        }

    private fun ChannelEntity.toDomain(): Channel = Channel(
        id = id,
        playlistId = playlistId,
        name = name,
        groupTitle = groupTitle,
        streamUrl = streamUrl,
        mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.LIVE),
        logoUrl = logoUrl,
        epgChannelId = epgChannelId,
        channelNumber = channelNumber,
        sortOrder = sortOrder,
        isFavorite = isFavorite,
        isHidden = isHidden,
        catchupDays = catchupDays,
        catchupType = catchupType,
        catchupSource = catchupSource,
        userAgent = userAgent,
        referrer = referrer,
    )
}
