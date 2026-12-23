package com.yasinjahantigh.logarhythm.core.di

import android.content.Context
import com.yasinjahantigh.logarhythm.data.audio.AndroidPcmExtractor
import com.yasinjahantigh.logarhythm.data.audio.AndroidTinyAsrBinding
import com.yasinjahantigh.logarhythm.data.audio.PcmExtractor
import com.yasinjahantigh.logarhythm.data.model.FileTinyAsrModelStore
import com.yasinjahantigh.logarhythm.data.model.TinyAsrModelStore
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManager
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManagerImpl
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsr
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsrProvider
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * Dependency wiring for the on-device lyrics-sync pipeline.
 *
 * The model lives in the app-private files directory so it is downloaded once, stays out of
 * the user's media library and is removed with the app.
 */
@Module
@InstallIn(SingletonComponent::class)
object LyricsSyncModule {

    private const val MODEL_DIR = "tinyasr"

    @Provides
    @Singleton
    fun provideTinyAsrModelStore(
        @ApplicationContext context: Context
    ): TinyAsrModelStore = FileTinyAsrModelStore(
        directory = File(context.filesDir, MODEL_DIR),
        model = TinyAsrManifest.EN_FA
    )

    @Provides
    @Singleton
    fun providePcmExtractor(
        @ApplicationContext context: Context
    ): PcmExtractor = AndroidPcmExtractor(context)

    @Provides
    @Singleton
    fun provideNativeTinyAsrProvider(): NativeTinyAsrProvider = object : NativeTinyAsrProvider {
        override fun isAvailable(): Boolean = AndroidTinyAsrBinding.isAvailable()

        override fun provide(): NativeTinyAsr? =
            if (AndroidTinyAsrBinding.isAvailable()) AndroidTinyAsrBinding() else null

        override fun loadError(): String? = AndroidTinyAsrBinding.getLoadError()
    }

    @Provides
    @Singleton
    fun provideLyricsSyncManager(
        impl: LyricsSyncManagerImpl
    ): LyricsSyncManager = impl
}
