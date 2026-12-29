package com.ofetv.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.ofetv.core.data.db.ChannelDao
import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.db.OfeTvDatabase
import com.ofetv.core.data.db.PlaylistDao
import com.ofetv.core.data.db.RecordingDao
import com.ofetv.core.data.db.WatchHistoryDao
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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OfeTvDatabase =
        Room.databaseBuilder(
            context,
            OfeTvDatabase::class.java,
            "ofe_tv.db",
        ).fallbackToDestructiveMigration().build()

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
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
}
