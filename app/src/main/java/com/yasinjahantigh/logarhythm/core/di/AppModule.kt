package com.yasinjahantigh.logarhythm.core.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.yasinjahantigh.logarhythm.data.lyrics.TranslationCacheDir
import com.yasinjahantigh.logarhythm.data.room.DownloadDao
import com.yasinjahantigh.logarhythm.data.room.LyricsDao
import com.yasinjahantigh.logarhythm.data.room.MusicDao
import com.yasinjahantigh.logarhythm.data.room.MusicDatabase
import com.yasinjahantigh.logarhythm.data.room.PlaySessionDao
import com.yasinjahantigh.logarhythm.data.room.PlaylistDao
import com.yasinjahantigh.logarhythm.data.room.SyncPendingActionDao
import com.yasinjahantigh.logarhythm.data.room.SyncProtocolStateDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "music_settings")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideMusicDatabase(
        @ApplicationContext context: Context
    ): MusicDatabase {
        return Room.databaseBuilder(
            context,
            MusicDatabase::class.java,
            "music_player.db"
        )
            .addMigrations(*MusicDatabase.ALL_MIGRATIONS)
            .build()
    }

    @Provides
    fun provideMusicDao(database: MusicDatabase): MusicDao {
        return database.musicDao()
    }

    @Provides
    fun providePlaylistDao(database: MusicDatabase): PlaylistDao {
        return database.playlistDao()
    }

    @Provides
    fun provideLyricsDao(database: MusicDatabase): LyricsDao {
        return database.lyricsDao()
    }

    @Provides
    fun provideDownloadDao(database: MusicDatabase): DownloadDao {
        return database.downloadDao()
    }

    @Provides
    fun provideDownloadCatalogDao(database: MusicDatabase): com.yasinjahantigh.logarhythm.data.room.DownloadCatalogDao {
        return database.downloadCatalogDao()
    }

    @Provides
    fun provideArtistFollowDao(database: MusicDatabase): com.yasinjahantigh.logarhythm.data.room.ArtistFollowDao {
        return database.artistFollowDao()
    }

    @Provides
    fun provideSavedQueueDao(database: MusicDatabase): com.yasinjahantigh.logarhythm.data.room.SavedQueueDao {
        return database.savedQueueDao()
    }

    @Provides
    fun provideDeviceEqDao(database: MusicDatabase): com.yasinjahantigh.logarhythm.data.room.DeviceEqDao {
        return database.deviceEqDao()
    }

    @Provides
    fun provideSongMomentDao(database: MusicDatabase): com.yasinjahantigh.logarhythm.data.room.SongMomentDao {
        return database.songMomentDao()
    }

    @Provides
    fun providePlaySessionDao(database: MusicDatabase): PlaySessionDao {
        return database.playSessionDao()
    }

    @Provides
    fun provideSyncPendingActionDao(database: MusicDatabase): SyncPendingActionDao {
        return database.syncPendingActionDao()
    }

    @Provides
    fun provideSyncProtocolStateDao(database: MusicDatabase): SyncProtocolStateDao {
        return database.syncProtocolStateDao()
    }

    @Provides
    @Singleton
    fun provideRecoApiClient(): com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient =
        com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient()

    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context
    ): DataStore<Preferences> = context.dataStore

    @Provides
    @Singleton
    fun provideTranslationCacheDir(
        @ApplicationContext context: Context
    ): TranslationCacheDir = TranslationCacheDir(File(context.filesDir, "lyrics_translations"))
}
