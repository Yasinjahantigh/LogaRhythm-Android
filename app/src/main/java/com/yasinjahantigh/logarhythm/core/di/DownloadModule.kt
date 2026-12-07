package com.yasinjahantigh.logarhythm.core.di

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.yasinjahantigh.logarhythm.BuildConfig
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.download.AudioFileProbe
import com.yasinjahantigh.logarhythm.data.download.AudioFileValidator
import com.yasinjahantigh.logarhythm.data.download.ExternalMusicSearchProvider
import com.yasinjahantigh.logarhythm.data.download.JvmVpnStateProvider
import com.yasinjahantigh.logarhythm.data.download.VpnStateProvider
import com.yasinjahantigh.logarhythm.data.download.YtDlpSearchService
import com.yasinjahantigh.logarhythm.data.lyrics.CustomLyricsUrlProvider
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DownloadModule {

    private const val USER_AGENT =
        "LogaRhythm/1.0 (Android; +https://github.com/Yasinjahantigh/LogaRhythm-Android)"

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
            )
        }
        .build()

    @Provides
    @Singleton
    fun provideSyncApiClient(baseClient: OkHttpClient): SyncApiClient = SyncApiClient(
        baseClient = baseClient,
        platform = SyncPlatform.ANDROID,
        defaultAppVersion = BuildConfig.VERSION_NAME,
        defaultHitEndpoint = BuildConfig.INSTALL_ENDPOINT
    )

    @Provides
    @Singleton
    fun provideVpnStateProvider(
        @ApplicationContext context: Context
    ): VpnStateProvider = VpnStateProvider {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()

        if (cm != null) {
            val activeCaps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
                return@VpnStateProvider true
            }
            @Suppress("DEPRECATION")
            val anyVpn = runCatching {
                cm.allNetworks.any { network ->
                    val caps = cm.getNetworkCapabilities(network)
                    caps != null &&
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            }.getOrDefault(false)
            if (anyVpn) return@VpnStateProvider true
        }
        JvmVpnStateProvider.isVpnActive()
    }

    @Provides
    @Singleton
    fun provideAudioFileValidator(): AudioFileValidator =
        AudioFileValidator { file -> AudioFileProbe.isUsable(file) }

    @Provides
    @Singleton
    fun provideExternalMusicSearchProvider(
        impl: YtDlpSearchService
    ): ExternalMusicSearchProvider = impl

    @Provides
    @Singleton
    fun provideCustomLyricsUrlProvider(
        preferencesManager: PreferencesManager
    ): CustomLyricsUrlProvider = CustomLyricsUrlProvider {
        preferencesManager.lyricsSourcePreferences.first().customUrl
    }

    @Provides
    @Singleton
    fun provideSyncServerConfigProvider(
        preferencesManager: PreferencesManager
    ): SyncServerConfigProvider = SyncServerConfigProvider {
        preferencesManager.syncPreferences.first().customServerBaseUrl
    }
}
