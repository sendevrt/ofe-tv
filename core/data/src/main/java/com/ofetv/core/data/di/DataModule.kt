package com.ofetv.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ofetv.core.data.db.ChannelDao
import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.db.OfeTvDatabase
import com.ofetv.core.data.db.PlaylistDao
import com.ofetv.core.data.db.RecordingDao
import com.ofetv.core.data.db.WatchHistoryDao
import com.ofetv.core.data.db.WatchlistDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

private val Context.ofeTvDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ofe_tv_preferences",
)

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.ofeTvDataStore

    private val migration4To5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `watchlists` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `icon` TEXT NOT NULL,
                    `colorArgb` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `createdAtEpochMs` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `watchlist_items` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `watchlistId` INTEGER NOT NULL,
                    `streamUrl` TEXT NOT NULL,
                    `channelName` TEXT NOT NULL,
                    `groupTitle` TEXT NOT NULL,
                    `logoUrl` TEXT,
                    `epgChannelId` TEXT,
                    `mediaType` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `addedAtEpochMs` INTEGER NOT NULL,
                    FOREIGN KEY(`watchlistId`) REFERENCES `watchlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watchlist_items_watchlistId` ON `watchlist_items` (`watchlistId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watchlist_items_streamUrl` ON `watchlist_items` (`streamUrl`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_watchlist_items_watchlistId_streamUrl` ON `watchlist_items` (`watchlistId`, `streamUrl`)")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OfeTvDatabase =
        Room.databaseBuilder(
            context,
            OfeTvDatabase::class.java,
            "ofe_tv.db",
        ).addMigrations(migration4To5)
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun providePlaylistDao(db: OfeTvDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideChannelDao(db: OfeTvDatabase): ChannelDao = db.channelDao()

    @Provides
    fun provideEpgDao(db: OfeTvDatabase): EpgDao = db.epgDao()

    @Provides
    fun provideRecordingDao(db: OfeTvDatabase): RecordingDao = db.recordingDao()

    @Provides
    fun provideWatchHistoryDao(db: OfeTvDatabase): WatchHistoryDao = db.watchHistoryDao()

    @Provides
    fun provideWatchlistDao(db: OfeTvDatabase): WatchlistDao = db.watchlistDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
}
