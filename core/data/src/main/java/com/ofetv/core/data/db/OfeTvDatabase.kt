package com.ofetv.core.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.ofetv.core.data.model.MediaType
import com.ofetv.core.data.model.PlaylistType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String = PlaylistType.M3U.name,
    val url: String,
    val username: String? = null,
    val password: String? = null,
    val macAddress: String? = null,
    val epgUrl: String? = null,
    val customUserAgent: String? = null,
    val isEnabled: Boolean = true,
    val autoRefreshHours: Int = 12,
    val lastSyncedEpochMs: Long = 0L,
)

@Entity(
    tableName = "channels",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["groupTitle"]),
        Index(value = ["epgChannelId"]),
        Index(value = ["mediaType"]),
    ],
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val mediaType: String = MediaType.LIVE.name,
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val channelNumber: Int = 0,
    val sortOrder: Int = 0,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val catchupDays: Int = 0,
    val catchupType: String? = null,
    val catchupSource: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
)

@Entity(
    tableName = "epg_programs",
    indices = [
        Index(value = ["epgChannelId", "startEpochMs"]),
        Index(value = ["endEpochMs"]),
    ],
)
data class EpgProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epgChannelId: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val startEpochMs: Long,
    val endEpochMs: Long,
)

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelName: String,
    val programTitle: String,
    val streamUrl: String,
    val filePath: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long = 0L,
    val bytesWritten: Long = 0L,
    val status: String = "RECORDING",
)

@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val streamUrl: String,
    val channelId: Long,
    val channelName: String,
    val groupTitle: String,
    val mediaType: String = MediaType.LIVE.name,
    val logoUrl: String? = null,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watchedAtEpochMs: Long = System.currentTimeMillis(),
)

data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val type: String,
    val url: String,
    val username: String?,
    val password: String?,
    val macAddress: String?,
    val epgUrl: String?,
    val customUserAgent: String?,
    val isEnabled: Boolean,
    val autoRefreshHours: Int,
    val lastSyncedEpochMs: Long,
    val channelCount: Int,
)

@Dao
interface PlaylistDao {
    @Query(
        "SELECT p.*, COUNT(c.id) AS channelCount " +
            "FROM playlists p " +
            "LEFT JOIN channels c ON c.playlistId = p.id " +
            "GROUP BY p.id " +
            "ORDER BY p.id ASC",
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE isEnabled = 1 ORDER BY id ASC")
    suspend fun getEnabledPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getById(playlistId: Long): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET isEnabled = :enabled WHERE id = :playlistId")
    suspend fun setEnabled(playlistId: Long, enabled: Boolean)

    @Query("UPDATE playlists SET lastSyncedEpochMs = :syncedAt, epgUrl = COALESCE(:discoveredEpgUrl, epgUrl) WHERE id = :playlistId")
    suspend fun markSynced(playlistId: Long, syncedAt: Long, discoveredEpgUrl: String?)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deleteById(playlistId: Long)
}

@Dao
interface ChannelDao {
    @Query(
        "SELECT c.* FROM channels c " +
            "INNER JOIN playlists p ON p.id = c.playlistId " +
            "WHERE p.isEnabled = 1 AND c.isHidden = 0 AND c.mediaType = :mediaType " +
            "ORDER BY c.sortOrder ASC, c.channelNumber ASC, c.name ASC",
    )
    fun observeVisibleByType(mediaType: String = MediaType.LIVE.name): Flow<List<ChannelEntity>>

    @Query(
        "SELECT DISTINCT c.groupTitle FROM channels c " +
            "INNER JOIN playlists p ON p.id = c.playlistId " +
            "WHERE p.isEnabled = 1 AND c.isHidden = 0 AND c.mediaType = :mediaType " +
            "ORDER BY c.groupTitle ASC",
    )
    fun observeGroups(mediaType: String = MediaType.LIVE.name): Flow<List<String>>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 AND isHidden = 0 ORDER BY name ASC")
    fun observeFavorites(): Flow<List<ChannelEntity>>

    @Query(
        "SELECT c.* FROM channels c " +
            "INNER JOIN playlists p ON p.id = c.playlistId " +
            "WHERE p.isEnabled = 1 AND c.isHidden = 0 " +
            "AND (c.name LIKE '%' || :query || '%' OR c.groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY c.name ASC LIMIT 100",
    )
    fun searchVisible(query: String): Flow<List<ChannelEntity>>

    @Query("SELECT streamUrl FROM channels WHERE playlistId = :playlistId AND isFavorite = 1")
    suspend fun getFavoriteUrlsForPlaylist(playlistId: Long): List<String>

    @Query("SELECT streamUrl FROM channels WHERE playlistId = :playlistId AND isHidden = 1")
    suspend fun getHiddenUrlsForPlaylist(playlistId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("UPDATE channels SET isFavorite = :favorite WHERE id = :channelId")
    suspend fun setFavorite(channelId: Long, favorite: Boolean)

    @Query("UPDATE channels SET isHidden = :hidden WHERE id = :channelId")
    suspend fun setHidden(channelId: Long, hidden: Boolean)

    @Query("UPDATE channels SET isHidden = 0 WHERE isHidden = 1")
    suspend fun unhideAllChannels(): Int

    @Query("SELECT COUNT(*) FROM channels WHERE isHidden = 1")
    fun observeHiddenCount(): Flow<Int>

    @Query("UPDATE channels SET name = :newName, groupTitle = :newGroup WHERE id = :channelId")
    suspend fun updateCustomization(channelId: Long, newName: String, newGroup: String)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylistId(playlistId: Long)
}

@Dao
interface EpgDao {
    @Query(
        "SELECT * FROM epg_programs " +
            "WHERE epgChannelId = :epgChannelId AND endEpochMs >= :fromEpochMs AND startEpochMs <= :toEpochMs " +
            "ORDER BY startEpochMs ASC",
    )
    fun observeProgramsForChannel(
        epgChannelId: String,
        fromEpochMs: Long,
        toEpochMs: Long,
    ): Flow<List<EpgProgramEntity>>

    @Query(
        "SELECT * FROM epg_programs " +
            "WHERE endEpochMs >= :fromEpochMs AND startEpochMs <= :toEpochMs " +
            "ORDER BY epgChannelId ASC, startEpochMs ASC LIMIT 2000",
    )
    fun observeProgramsInWindow(
        fromEpochMs: Long,
        toEpochMs: Long,
    ): Flow<List<EpgProgramEntity>>

    @Query("SELECT COUNT(*) FROM epg_programs")
    fun observeProgramCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(programs: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs WHERE endEpochMs < :cutoffEpochMs")
    suspend fun pruneExpired(cutoffEpochMs: Long)

    @Query("DELETE FROM epg_programs")
    suspend fun clearAll()
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY startedAtEpochMs DESC")
    fun observeRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :recordingId LIMIT 1")
    suspend fun getById(recordingId: Long): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recording: RecordingEntity): Long

    @Query("UPDATE recordings SET bytesWritten = :bytes, status = :status, endedAtEpochMs = :endedAt WHERE id = :id")
    suspend fun updateProgress(id: Long, bytes: Long, status: String, endedAt: Long)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY watchedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 25): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE streamUrl = :streamUrl LIMIT 1")
    suspend fun getByStreamUrl(streamUrl: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}

@Database(
    entities = [
        PlaylistEntity::class,
        ChannelEntity::class,
        EpgProgramEntity::class,
        RecordingEntity::class,
        WatchHistoryEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class OfeTvDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun channelDao(): ChannelDao
    abstract fun epgDao(): EpgDao
    abstract fun recordingDao(): RecordingDao
    abstract fun watchHistoryDao(): WatchHistoryDao
}
