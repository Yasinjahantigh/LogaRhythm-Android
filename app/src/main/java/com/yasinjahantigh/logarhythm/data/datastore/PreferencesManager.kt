package com.yasinjahantigh.logarhythm.data.datastore

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.sync.ExistingMusicFolder
import com.yasinjahantigh.logarhythm.domain.sync.SyncCatalogSource
import com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class SavedQueueState(
    val trackIds: List<String>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val originalTrackIds: List<String>
)

/** Raw AI settings; the API key is kept separately in the encrypted [com.yasinjahantigh.logarhythm.data.ai.AiKeyStore]. */
data class AiPreferences(
    val provider: String?,
    val baseUrl: String?,
    val model: String?
)

/** Every online lyrics source and the optional user-owned endpoint. */
data class LyricsSourcePreferences(
    val lrclib: Boolean = true,
    val netease: Boolean = false,
    val kugou: Boolean = false,
    val lyricsOvh: Boolean = true,
    val genius: Boolean = true,
    val custom: Boolean = false,
    val customUrl: String? = null
) {
    val customUsable: Boolean
        get() = custom && !customUrl.isNullOrBlank() && customUrl.startsWith("https://")

    val anyEnabled: Boolean
        get() = lrclib || netease || kugou || lyricsOvh || genius || customUsable
}

/** Consolidated theme/appearance preferences to avoid separate collectors at the root composable. */
data class ThemePreferences(
    val themeMode: String = "system",
    val themeStyle: String = "album_art",
    val themePresetId: String = com.yasinjahantigh.logarhythm.ui.theme.ThemePresets.DEFAULT_ID,
    val customAccentColor: Long = 0xFFF4B266,
    val customBase: String = "dark",
    val cornerRoundness: String = "standard",
    val appFont: String = "vazirmatn",
    val customFontPath: String? = null,
    val customBackgroundUri: String? = null,
    val customBackgroundAlpha: Float = 0.35f
)

enum class UiVisibilityToggle(
    val keyName: String,
    val defaultEnabled: Boolean = true
) {
    PLAYER_SHOW_FORMAT_BADGE("key_ui_player_format_badge", defaultEnabled = false),
    PLAYER_SHOW_SEEK_BUTTONS("key_ui_player_seek_buttons", defaultEnabled = false),
    PLAYER_WAVEFORM_SEEKBAR("key_ui_player_waveform_seekbar"),
    PLAYER_SHOW_OUTPUT_BUTTON("key_ui_player_output_button"),
    PLAYER_SHOW_UP_NEXT_HEADER("key_ui_player_up_next_header"),
    PLAYER_SHOW_QUICK_ACTIONS("key_ui_player_quick_actions"),
    HOME_SHOW_RIGHT_NOW("key_ui_home_right_now"),
    HOME_SHOW_QUICK_PICKS("key_ui_home_quick_picks"),
    HOME_SHOW_QUICK_ACTIONS("key_ui_home_quick_actions"),
    HOME_SHOW_PLAYLISTS("key_ui_home_playlists"),
    HOME_SHOW_FAVORITES("key_ui_home_favorites"),
    HOME_SHOW_JUMP_BACK_IN("key_ui_home_jump_back_in"),
    HOME_SHOW_DAILY_MIXES("key_ui_home_daily_mixes"),
    HOME_SHOW_MOODS("key_ui_home_moods"),
    HOME_SHOW_STATS_BANNER("key_ui_home_stats_banner"),
    SHOW_MICRO_TIPS("key_ui_show_micro_tips"),
    SHOW_ARTIST_PORTRAIT_BADGES("key_ui_show_artist_badges", defaultEnabled = false)
}

/** Per-section UI element visibility preferences. */
data class UiVisibilityPreferences(
    val playerShowFormatBadge: Boolean = false,
    val playerShowSeekButtons: Boolean = false,
    val playerWaveformSeekbar: Boolean = true,
    val playerShowOutputButton: Boolean = true,
    val playerShowUpNextHeader: Boolean = true,
    val playerShowQuickActions: Boolean = true,
    val homeShowRightNow: Boolean = true,
    val homeShowQuickPicks: Boolean = true,
    val homeShowQuickActions: Boolean = true,
    val homeShowPlaylists: Boolean = true,
    val homeShowFavorites: Boolean = true,
    val homeShowJumpBackIn: Boolean = true,
    val homeShowDailyMixes: Boolean = true,
    val homeShowMoods: Boolean = true,
    val homeShowStatsBanner: Boolean = true,
    val showMicroTips: Boolean = true,
    val showArtistPortraitBadges: Boolean = false
)

@Singleton
class PreferencesManager @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val context: Context
) {
    private val keyDarkTheme = booleanPreferencesKey("key_dark_theme")
    private val keyAppLanguage = stringPreferencesKey("key_app_language")
    private val keyThemeMode = stringPreferencesKey("key_theme_mode")
    private val keyColorSource = stringPreferencesKey("key_color_source")
    private val keyThemeStyle = stringPreferencesKey("key_theme_style")
    private val keyThemePresetId = stringPreferencesKey("key_theme_preset_id")
    private val keyCustomAccent = longPreferencesKey("key_custom_accent")
    private val keyCustomBase = stringPreferencesKey("key_custom_base")
    private val keyCustomBackgroundUri = stringPreferencesKey("key_custom_background_uri")
    private val keyCustomBackgroundAlpha = floatPreferencesKey("key_custom_background_alpha")
    private val keyCornerRoundness = stringPreferencesKey("key_corner_roundness")
    private val keyCompactMiniPlayer = booleanPreferencesKey("key_compact_mini_player")
    private val keyHideDesktopPromoDialog = booleanPreferencesKey("key_hide_desktop_promo_dialog")
    private val keyMinTrackLengthSec = intPreferencesKey("key_min_track_length_sec")
    private val keyExcludedFolders = stringPreferencesKey("key_excluded_folders")
    private val keyShowSystemAudio = booleanPreferencesKey("key_show_system_audio")
    private val keyHiddenTracks = stringPreferencesKey("key_hidden_track_ids")
    private val keyRecentSearches = stringPreferencesKey("key_recent_searches")
    private val keyQueueTrackIds = stringPreferencesKey("key_queue_track_ids")
    private val keyQueueCurrentIndex = intPreferencesKey("key_queue_current_index")
    private val keyQueuePositionMs = longPreferencesKey("key_queue_position_ms")
    private val keyQueueShuffle = booleanPreferencesKey("key_queue_shuffle")
    private val keyQueueOriginalIds = stringPreferencesKey("key_queue_original_ids")
    private val keyLrclibEnabled = booleanPreferencesKey("key_lrclib_enabled")
    private val keyGeniusEnabled = booleanPreferencesKey("key_genius_enabled")
    private val keyNeteaseEnabled = booleanPreferencesKey("key_netease_enabled")
    private val keyKugouEnabled = booleanPreferencesKey("key_kugou_enabled")
    private val keyLyricsOvhEnabled = booleanPreferencesKey("key_lyrics_ovh_enabled")
    private val keyCustomLyricsEnabled = booleanPreferencesKey("key_custom_lyrics_enabled")
    private val keyCustomLyricsUrl = stringPreferencesKey("key_custom_lyrics_url")
    private val keyEqualizerEnabled = booleanPreferencesKey("key_equalizer_enabled")
    private val keyEqualizerPreset = intPreferencesKey("key_equalizer_preset")
    private val keyEqualizerBandLevels = stringPreferencesKey("key_equalizer_band_levels")
    private val keyBassBoostStrength = intPreferencesKey("key_bass_boost_strength")
    private val keyVirtualizerStrength = intPreferencesKey("key_virtualizer_strength")

    // ---- Lyrics Sync (TinyASR) ----------------------------------------------------------------
    private val keyLyricsSyncEnabled = booleanPreferencesKey("key_lyrics_sync_enabled")
    private val keyLyricsSyncFallbackEnabled = booleanPreferencesKey("key_lyrics_sync_fallback_enabled")
    private val keyLyricsSyncPromptEnabled = booleanPreferencesKey("key_lyrics_sync_prompt_enabled")
    private val keyTinyasrModelDownloaded = booleanPreferencesKey("key_tinyasr_model_downloaded")
    private val keyTinyasrModelPath = stringPreferencesKey("key_tinyasr_model_path")
    private val keyDismissedMismatchTrackIds = stringPreferencesKey("key_dismissed_mismatch_track_ids")

    /** App locale override: "system", "en", or "fa". */
    val appLanguage: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyAppLanguage] ?: "system"
    }.distinctUntilChanged()

    suspend fun setAppLanguage(language: String) {
        val normalized = language.takeIf { it in setOf("system", "en", "fa") } ?: "system"
        // attachBaseContext runs before DataStore/Hilt are ready, so keep this small bootstrap
        // preference in sync with DataStore. The activity is recreated only after this method returns.
        val bootstrap = context.getSharedPreferences("music_settings", Context.MODE_PRIVATE)
        val previousBootstrap = bootstrap.getString("app_locale_override", null)
        try {
            withContext(Dispatchers.IO) {
                check(bootstrap.edit().putString("app_locale_override", normalized).commit()) {
                    "Could not persist the startup language preference"
                }
            }
            dataStore.edit { preferences -> preferences[keyAppLanguage] = normalized }
        } catch (cancelled: CancellationException) {
            rollbackBootstrapLanguage(bootstrap, previousBootstrap)
            throw cancelled
        } catch (failure: Exception) {
            rollbackBootstrapLanguage(bootstrap, previousBootstrap)
            throw failure
        }
    }

    private suspend fun rollbackBootstrapLanguage(
        bootstrap: android.content.SharedPreferences,
        previousLanguage: String?
    ) {
        withContext(NonCancellable + Dispatchers.IO) {
            val editor = bootstrap.edit()
            if (previousLanguage == null) editor.remove("app_locale_override")
            else editor.putString("app_locale_override", previousLanguage)
            if (!editor.commit()) {
                Log.e("PreferencesManager", "Could not roll back the startup language preference")
            }
        }
    }

    val themeMode: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyThemeMode] ?: "system"
    }.distinctUntilChanged()

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[keyThemeMode] = mode
            preferences[keyDarkTheme] = when (mode) {
                "dark" -> true
                "light" -> false
                else -> false
            }
        }
    }

    val isDarkTheme: Flow<Boolean?> = dataStore.data.map { preferences ->
        preferences[keyDarkTheme]
    }.distinctUntilChanged()

    val colorSource: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyColorSource] ?: "album_art"
    }.distinctUntilChanged()

    suspend fun setColorSource(source: String) {
        dataStore.edit { preferences ->
            preferences[keyColorSource] = source
        }
    }

    /**
     * album_art | default | oled | preset | wallpaper | custom.
     * Older builds stored only a color source; map it on first read so nobody loses their pick.
     */
    val themeStyle: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyThemeStyle] ?: when (preferences[keyColorSource]) {
            "wallpaper" -> "wallpaper"
            "album_art" -> "album_art"
            else -> "album_art"
        }
    }.distinctUntilChanged()

    val customAccentColor: Flow<Long> = dataStore.data.map { preferences ->
        preferences[keyCustomAccent] ?: 0xFFF4B266
    }.distinctUntilChanged()

    /** dark | light | oled. */
    val customBase: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyCustomBase] ?: "dark"
    }.distinctUntilChanged()

    val themePresetId: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyThemePresetId] ?: com.yasinjahantigh.logarhythm.ui.theme.ThemePresets.DEFAULT_ID
    }.distinctUntilChanged()

    suspend fun setThemePresetId(presetId: String) {
        dataStore.edit { preferences -> preferences[keyThemePresetId] = presetId }
    }

    suspend fun setThemeStyle(style: String) {
        val normalized = style.takeIf { it in setOf("default", "oled", "album_art", "wallpaper", "custom", "preset") }
            ?: "default"
        dataStore.edit { preferences -> preferences[keyThemeStyle] = normalized }
    }

    suspend fun setCustomAccentColor(argb: Long) {
        dataStore.edit { preferences -> preferences[keyCustomAccent] = argb }
    }

    suspend fun setCustomBase(base: String) {
        val normalized = base.takeIf { it in setOf("dark", "light", "oled") } ?: "dark"
        dataStore.edit { preferences -> preferences[keyCustomBase] = normalized }
    }

    val customBackgroundUri: Flow<String?> = dataStore.data.map { preferences ->
        preferences[keyCustomBackgroundUri]?.takeIf { it.isNotBlank() }
    }.distinctUntilChanged()

    val customBackgroundAlpha: Flow<Float> = dataStore.data.map { preferences ->
        preferences[keyCustomBackgroundAlpha] ?: 0.35f
    }.distinctUntilChanged()

    suspend fun setCustomBackgroundUri(uri: String?) {
        dataStore.edit { preferences ->
            if (uri.isNullOrBlank()) {
                preferences.remove(keyCustomBackgroundUri)
            } else {
                preferences[keyCustomBackgroundUri] = uri
            }
        }
    }

    suspend fun setCustomBackgroundAlpha(alpha: Float) {
        dataStore.edit { preferences ->
            preferences[keyCustomBackgroundAlpha] = alpha.coerceIn(0.05f, 1.0f)
        }
    }

    val cornerRoundness: Flow<String> = dataStore.data.map { preferences ->
        preferences[keyCornerRoundness] ?: "standard"
    }.distinctUntilChanged()

    suspend fun setCornerRoundness(roundness: String) {
        dataStore.edit { preferences ->
            preferences[keyCornerRoundness] = roundness
        }
    }

    val isCompactMiniPlayer: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyCompactMiniPlayer] ?: false
    }.distinctUntilChanged()

    suspend fun setCompactMiniPlayer(compact: Boolean) {
        dataStore.edit { preferences ->
            preferences[keyCompactMiniPlayer] = compact
        }
    }

    val hideDesktopPromoDialog: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyHideDesktopPromoDialog] ?: false
    }.distinctUntilChanged()

    suspend fun setHideDesktopPromoDialog(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[keyHideDesktopPromoDialog] = hide
        }
    }

    val minTrackLengthSec: Flow<Int> = dataStore.data.map { preferences ->
        preferences[keyMinTrackLengthSec] ?: 15
    }.distinctUntilChanged()

    suspend fun setMinTrackLengthSec(seconds: Int) {
        dataStore.edit { preferences ->
            preferences[keyMinTrackLengthSec] = seconds
        }
    }

    val excludedFolders: Flow<Set<String>> = dataStore.data.map { preferences ->
        val raw = preferences[keyExcludedFolders]
        if (raw == null) {
            com.yasinjahantigh.logarhythm.data.sources.LocalMusicSource.DEFAULT_EXCLUDED_FOLDERS
        } else if (raw.isBlank()) {
            emptySet()
        } else {
            raw.split("\n").filter { it.isNotBlank() }.toSet()
        }
    }.distinctUntilChanged()

    suspend fun setExcludedFolders(folders: Set<String>) {
        dataStore.edit { preferences ->
            preferences[keyExcludedFolders] = folders.joinToString("\n")
        }
    }

    suspend fun resetExcludedFoldersToDefault() {
        dataStore.edit { preferences ->
            preferences.remove(keyExcludedFolders)
        }
    }

    suspend fun clearAllExcludedFolders() {
        dataStore.edit { preferences ->
            preferences[keyExcludedFolders] = ""
        }
    }

    suspend fun excludeFolder(folder: String) {
        dataStore.edit { preferences ->
            val raw = preferences[keyExcludedFolders]
            val current = if (raw == null) {
                com.yasinjahantigh.logarhythm.data.sources.LocalMusicSource.DEFAULT_EXCLUDED_FOLDERS.toMutableSet()
            } else if (raw.isBlank()) {
                mutableSetOf()
            } else {
                raw.split("\n").filter { it.isNotBlank() }.toMutableSet()
            }
            current.add(folder)
            preferences[keyExcludedFolders] = current.joinToString("\n")
        }
    }

    suspend fun toggleExcludedFolder(folder: String) {
        dataStore.edit { preferences ->
            val raw = preferences[keyExcludedFolders]
            val current = if (raw == null) {
                com.yasinjahantigh.logarhythm.data.sources.LocalMusicSource.DEFAULT_EXCLUDED_FOLDERS.toMutableSet()
            } else if (raw.isBlank()) {
                mutableSetOf()
            } else {
                raw.split("\n").filter { it.isNotBlank() }.toMutableSet()
            }
            if (current.contains(folder)) {
                current.remove(folder)
            } else {
                current.add(folder)
            }
            preferences[keyExcludedFolders] = current.joinToString("\n")
        }
    }

    /** System sounds and recordings stay out of the library unless the user opts in. */
    val showSystemAudio: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyShowSystemAudio] ?: false
    }.distinctUntilChanged()

    suspend fun setShowSystemAudio(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[keyShowSystemAudio] = show
        }
    }

    /**
     * Folders the user explicitly excluded. Unlike [excludedFolders] this does not fall back to
     * the built-in list, so turning on system audio can drop those defaults without losing custom
     * exclusions the user made on purpose.
     */
    val customExcludedFolders: Flow<Set<String>> = dataStore.data.map { preferences ->
        val raw = preferences[keyExcludedFolders]
        if (raw.isNullOrBlank()) emptySet() else raw.split("\n").filter { it.isNotBlank() }.toSet()
    }.distinctUntilChanged()

    // ---- Hidden Tracks ----------------------------------------------------------------------

    val hiddenTrackIds: Flow<Set<String>> = dataStore.data.map { preferences ->
        val raw = preferences[keyHiddenTracks].orEmpty()
        if (raw.isBlank()) emptySet()
        else raw.split("\n").filter { it.isNotBlank() }.toSet()
    }.distinctUntilChanged()

    suspend fun hideTrack(trackId: String) {
        dataStore.edit { preferences ->
            val current = preferences[keyHiddenTracks].orEmpty()
                .split("\n").filter { it.isNotBlank() }.toMutableSet()
            current.add(trackId)
            preferences[keyHiddenTracks] = current.joinToString("\n")
        }
    }

    suspend fun unhideTrack(trackId: String) {
        dataStore.edit { preferences ->
            val current = preferences[keyHiddenTracks].orEmpty()
                .split("\n").filter { it.isNotBlank() }.toMutableSet()
            current.remove(trackId)
            preferences[keyHiddenTracks] = current.joinToString("\n")
        }
    }

    suspend fun unhideAllTracks() {
        dataStore.edit { preferences ->
            preferences.remove(keyHiddenTracks)
        }
    }

    val isLrclibEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyLrclibEnabled] ?: true
    }.distinctUntilChanged()

    suspend fun setLrclibEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[keyLrclibEnabled] = enabled
        }
    }

    val isGeniusEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyGeniusEnabled] ?: true
    }.distinctUntilChanged()

    suspend fun setGeniusEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[keyGeniusEnabled] = enabled
        }
    }

    val lyricsSourcePreferences: Flow<LyricsSourcePreferences> = dataStore.data.map { preferences ->
        LyricsSourcePreferences(
            lrclib = preferences[keyLrclibEnabled] ?: true,
            netease = preferences[keyNeteaseEnabled] ?: false,
            kugou = preferences[keyKugouEnabled] ?: false,
            lyricsOvh = preferences[keyLyricsOvhEnabled] ?: true,
            genius = preferences[keyGeniusEnabled] ?: true,
            custom = preferences[keyCustomLyricsEnabled] ?: false,
            customUrl = preferences[keyCustomLyricsUrl]?.takeIf { it.isNotBlank() }
        )
    }.distinctUntilChanged()

    val anyLyricsSourceEnabled: Flow<Boolean> = lyricsSourcePreferences.map { it.anyEnabled }.distinctUntilChanged()

    suspend fun lyricsSourcePreferencesNow(): LyricsSourcePreferences = lyricsSourcePreferences.first()

    suspend fun setNeteaseEnabled(enabled: Boolean) {
        dataStore.edit { it[keyNeteaseEnabled] = enabled }
    }

    suspend fun setKugouEnabled(enabled: Boolean) {
        dataStore.edit { it[keyKugouEnabled] = enabled }
    }

    suspend fun setLyricsOvhEnabled(enabled: Boolean) {
        dataStore.edit { it[keyLyricsOvhEnabled] = enabled }
    }

    suspend fun setCustomLyricsEnabled(enabled: Boolean) {
        dataStore.edit { it[keyCustomLyricsEnabled] = enabled }
    }

    suspend fun setCustomLyricsUrl(url: String?) {
        dataStore.edit { preferences ->
            val clean = url?.trim()?.takeIf { it.startsWith("https://") }
            if (clean == null) preferences.remove(keyCustomLyricsUrl)
            else preferences[keyCustomLyricsUrl] = clean
        }
    }

    val recentSearches: Flow<List<String>> = dataStore.data.map { preferences ->
        val raw = preferences[keyRecentSearches].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split("\n").filter { it.isNotBlank() }
    }.distinctUntilChanged()

    suspend fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        dataStore.edit { preferences ->
            val current = preferences[keyRecentSearches].orEmpty()
                .split("\n")
                .filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            val updated = (listOf(trimmed) + current).take(10)
            preferences[keyRecentSearches] = updated.joinToString("\n")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        val trimmed = query.trim()
        dataStore.edit { preferences ->
            val current = preferences[keyRecentSearches].orEmpty()
                .split("\n")
                .filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            preferences[keyRecentSearches] = current.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        dataStore.edit { preferences ->
            preferences.remove(keyRecentSearches)
        }
    }

    suspend fun restoreRecentSearches(terms: List<String>) {
        val cleaned = terms.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(15)
        if (cleaned.isEmpty()) return
        dataStore.edit { preferences ->
            preferences[keyRecentSearches] = cleaned.joinToString("\n")
        }
    }

    val savedQueue: Flow<SavedQueueState> = dataStore.data.map { preferences ->
        val raw = preferences[keyQueueTrackIds].orEmpty()
        val ids = if (raw.isBlank()) emptyList() else raw.split("\n").filter { it.isNotBlank() }
        val index = preferences[keyQueueCurrentIndex] ?: 0
        val pos = preferences[keyQueuePositionMs] ?: 0L
        val originalIds = preferences[keyQueueOriginalIds]?.split("\n")?.filter { it.isNotBlank() } ?: ids
        SavedQueueState(ids, index, pos, preferences[keyQueueShuffle] ?: false, originalIds)
    }.distinctUntilChanged()

    suspend fun saveQueue(
        trackIds: List<String>, currentIndex: Int, positionMs: Long,
        shuffle: Boolean, originalTrackIds: List<String>
    ) {
        dataStore.edit { preferences ->
            preferences[keyQueueTrackIds] = trackIds.joinToString("\n")
            preferences[keyQueueCurrentIndex] = currentIndex
            preferences[keyQueuePositionMs] = positionMs
            preferences[keyQueueShuffle] = shuffle
            if (!shuffle && originalTrackIds == trackIds) {
                preferences.remove(keyQueueOriginalIds)
            } else {
                preferences[keyQueueOriginalIds] = originalTrackIds.joinToString("\n")
            }
        }
    }

    val isEqualizerEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyEqualizerEnabled] ?: false
    }.distinctUntilChanged()

    val equalizerPreset: Flow<Int> = dataStore.data.map { preferences ->
        preferences[keyEqualizerPreset] ?: -1
    }.distinctUntilChanged()

    val equalizerBandLevels: Flow<Map<Int, Int>> = dataStore.data.map { preferences ->
        val raw = preferences[keyEqualizerBandLevels].orEmpty()
        if (raw.isBlank()) emptyMap()
        else {
            raw.split(";").mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) {
                    val band = parts[0].toIntOrNull()
                    val level = parts[1].toIntOrNull()
                    if (band != null && level != null) band to level else null
                } else null
            }.toMap()
        }
    }.distinctUntilChanged()

    val bassBoostStrength: Flow<Int> = dataStore.data.map { preferences ->
        preferences[keyBassBoostStrength] ?: 0
    }.distinctUntilChanged()

    val virtualizerStrength: Flow<Int> = dataStore.data.map { preferences ->
        preferences[keyVirtualizerStrength] ?: 0
    }.distinctUntilChanged()

    suspend fun saveEqualizerSettings(
        enabled: Boolean,
        preset: Int,
        bandLevels: Map<Int, Int>,
        bassBoost: Int = 0,
        virtualizer: Int = 0
    ) {
        dataStore.edit { preferences ->
            preferences[keyEqualizerEnabled] = enabled
            preferences[keyEqualizerPreset] = preset
            preferences[keyEqualizerBandLevels] = bandLevels.entries.joinToString(";") { "${it.key}:${it.value}" }
            preferences[keyBassBoostStrength] = bassBoost
            preferences[keyVirtualizerStrength] = virtualizer
        }
    }

    private val keyOnboardingCompleted = booleanPreferencesKey("key_onboarding_completed")

    val isOnboardingCompleted: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[keyOnboardingCompleted] ?: readOnboardingBootstrap()
    }.distinctUntilChanged()

    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        dataStore.edit { preferences ->
            preferences[keyOnboardingCompleted] = completed
        }
        writeOnboardingBootstrap(completed)
    }

    /**
     * Synchronous SharedPreferences mirror so the first frame never guesses.
     * DataStore reads are disk-async; without this the UI must start with `false` and flashes the
     * onboarding menu for a few hundred ms on slow phones. The bootstrap value is only a starting
     * point — the DataStore flow above remains the source of truth afterwards.
     */
    private fun readOnboardingBootstrap(): Boolean =
        runCatching {
            context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
                .getBoolean(BOOTSTRAP_ONBOARDING_KEY, false)
        }.getOrDefault(false)

    private fun writeOnboardingBootstrap(completed: Boolean) {
        runCatching {
            context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(BOOTSTRAP_ONBOARDING_KEY, completed).apply()
        }
    }

    companion object {
        const val BOOTSTRAP_PREFS = "music_settings"
        const val BOOTSTRAP_ONBOARDING_KEY = "onboarding_completed_bootstrap"
        const val BOOTSTRAP_CRASH_REPORTS_KEY = "crash_reports_enabled_bootstrap"
        private const val MIX_EXPOSURE_RETENTION_DAYS = 14L
        private const val MAX_MIX_EXPOSURE_ENTRIES = 400
    }

    // ---- Playback quality -------------------------------------------------------------------

    private val keyFadeSec = intPreferencesKey("key_fade_between_songs_sec")
    private val keySkipSilence = booleanPreferencesKey("key_skip_silence")
    private val keyReplayGain = stringPreferencesKey("key_replay_gain_mode")
    private val keyReplayGainPreamp = floatPreferencesKey("key_replay_gain_preamp_db")
    private val keyResumeOnHeadset = booleanPreferencesKey("key_resume_on_headset")
    private val keySleepTimerSmartFadeShake = booleanPreferencesKey("key_sleep_timer_smart_fade_shake")

    /** 0 = off. The player fades out/in around each song change (single player, no overlap). */
    val fadeBetweenSongsSec: Flow<Int> = dataStore.data.map { it[keyFadeSec] ?: 0 }.distinctUntilChanged()
    val skipSilence: Flow<Boolean> = dataStore.data.map { it[keySkipSilence] ?: false }.distinctUntilChanged()
    /** "off" | "track" | "album". */
    val replayGainMode: Flow<String> = dataStore.data.map { it[keyReplayGain] ?: "off" }.distinctUntilChanged()
    /** Manual pre-amplifier added on top of the picked ReplayGain tag, in dB [-6, +6]. */
    val replayGainPreampDb: Flow<Float> = dataStore.data.map { it[keyReplayGainPreamp] ?: 0f }.distinctUntilChanged()
    val resumeOnHeadset: Flow<Boolean> = dataStore.data.map { it[keyResumeOnHeadset] ?: true }.distinctUntilChanged()
    val sleepTimerSmartFadeShake: Flow<Boolean> = dataStore.data.map { it[keySleepTimerSmartFadeShake] ?: true }.distinctUntilChanged()

    suspend fun setFadeBetweenSongsSec(seconds: Int) { dataStore.edit { it[keyFadeSec] = seconds.coerceIn(0, 12) } }
    suspend fun setSkipSilence(enabled: Boolean) { dataStore.edit { it[keySkipSilence] = enabled } }
    suspend fun setReplayGainMode(mode: String) { dataStore.edit { it[keyReplayGain] = mode } }
    suspend fun setReplayGainPreampDb(db: Float) { dataStore.edit { it[keyReplayGainPreamp] = db.coerceIn(-6f, 6f) } }
    suspend fun setResumeOnHeadset(enabled: Boolean) { dataStore.edit { it[keyResumeOnHeadset] = enabled } }
    suspend fun setSleepTimerSmartFadeShake(enabled: Boolean) { dataStore.edit { it[keySleepTimerSmartFadeShake] = enabled } }

    // ---- Pro Audio, Privacy, Whitelist, Radar & Download Quality --------------------------

    private val keyPrivateSession = booleanPreferencesKey("key_private_session")
    private val keyDoubleTapSeek = booleanPreferencesKey("key_double_tap_seek")
    private val keyFolderWhitelistMode = booleanPreferencesKey("key_folder_whitelist_mode")
    private val keyWhitelistedFolders = stringPreferencesKey("key_whitelisted_folders")
    private val keyAppFont = stringPreferencesKey("key_app_font")
    private val keyDownloadQuality = stringPreferencesKey("key_download_quality")
    private val keyReleaseRadarEnabled = booleanPreferencesKey("key_release_radar_enabled")
    private val keyDismissedRadarIds = stringPreferencesKey("key_dismissed_radar_ids")
    private val keyPlaybackPitch = floatPreferencesKey("key_playback_pitch")
    private val keySlowedReverb = booleanPreferencesKey("key_slowed_reverb")
    private val keyStereoBalance = floatPreferencesKey("key_stereo_balance")
    private val keyMonoAudio = booleanPreferencesKey("key_mono_audio")
    private val keyDeviceAutoEq = booleanPreferencesKey("key_device_auto_eq")
    private val keyLyricsLineSpacing = floatPreferencesKey("key_lyrics_line_spacing")

    val privateSession: Flow<Boolean> = dataStore.data.map { it[keyPrivateSession] ?: false }.distinctUntilChanged()
    val doubleTapSeek: Flow<Boolean> = dataStore.data.map { it[keyDoubleTapSeek] ?: true }.distinctUntilChanged()
    val folderWhitelistMode: Flow<Boolean> = dataStore.data.map { it[keyFolderWhitelistMode] ?: false }.distinctUntilChanged()
    val whitelistedFolders: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[keyWhitelistedFolders].orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }.distinctUntilChanged()
    private val keyCustomFontPath = stringPreferencesKey("key_custom_font_path")
    private val keyCustomFontName = stringPreferencesKey("key_custom_font_name")

    /** "vazirmatn" | "system" | "jakarta_vazir" | "space_kufi" | "playfair_naskh" | "mono" | "lalezar_jakarta" | "custom". */
    val appFont: Flow<String> = dataStore.data.map { it[keyAppFont] ?: "vazirmatn" }.distinctUntilChanged()
    val customFontPath: Flow<String?> = dataStore.data
        .map { prefs -> prefs[keyCustomFontPath]?.takeIf { it.isNotBlank() } }
        .distinctUntilChanged()
        .map { path -> path?.takeIf { File(it).isFile } }
        .distinctUntilChanged()
    val customFontName: Flow<String?> = dataStore.data.map { it[keyCustomFontName]?.takeIf { name -> name.isNotBlank() } }.distinctUntilChanged()
    /** Consolidated appearance flow to avoid 10 separate root-level DataStore collectors. */
    val themePreferences: Flow<ThemePreferences> = dataStore.data
        .map { prefs ->
            ThemePreferences(
                themeMode = prefs[keyThemeMode] ?: "system",
                themeStyle = prefs[keyThemeStyle] ?: when (prefs[keyColorSource]) {
                    "wallpaper" -> "wallpaper"
                    "album_art" -> "album_art"
                    else -> "album_art"
                },
                themePresetId = prefs[keyThemePresetId] ?: com.yasinjahantigh.logarhythm.ui.theme.ThemePresets.DEFAULT_ID,
                customAccentColor = prefs[keyCustomAccent] ?: 0xFFF4B266,
                customBase = prefs[keyCustomBase] ?: "dark",
                cornerRoundness = prefs[keyCornerRoundness] ?: "standard",
                appFont = prefs[keyAppFont] ?: "vazirmatn",
                customFontPath = prefs[keyCustomFontPath]?.takeIf { it.isNotBlank() },
                customBackgroundUri = prefs[keyCustomBackgroundUri]?.takeIf { it.isNotBlank() },
                customBackgroundAlpha = prefs[keyCustomBackgroundAlpha] ?: 0.35f
            )
        }
        .distinctUntilChanged()
        .map { tp ->
            val validatedFont = tp.customFontPath?.takeIf { File(it).isFile }
            if (validatedFont == tp.customFontPath) tp else tp.copy(customFontPath = validatedFont)
        }
        .distinctUntilChanged()
    /** "best" | "320" | "192" | "128". */
    val downloadQualityPref: Flow<String> = dataStore.data.map { it[keyDownloadQuality] ?: "best" }.distinctUntilChanged()
    val releaseRadarEnabled: Flow<Boolean> = dataStore.data.map { it[keyReleaseRadarEnabled] ?: true }.distinctUntilChanged()
    val dismissedRadarIds: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[keyDismissedRadarIds].orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }.distinctUntilChanged()
    val playbackPitch: Flow<Float> = dataStore.data.map { it[keyPlaybackPitch] ?: 1f }.distinctUntilChanged()
    val slowedReverbEnabled: Flow<Boolean> = dataStore.data.map { it[keySlowedReverb] ?: false }.distinctUntilChanged()
    val stereoBalance: Flow<Float> = dataStore.data.map { it[keyStereoBalance] ?: 0f }.distinctUntilChanged()
    val monoAudio: Flow<Boolean> = dataStore.data.map { it[keyMonoAudio] ?: false }.distinctUntilChanged()
    val deviceAutoEqEnabled: Flow<Boolean> = dataStore.data.map { it[keyDeviceAutoEq] ?: true }.distinctUntilChanged()
    /** Extra vertical spacing between lyrics lines, in dp (4..32, default 12). */
    val lyricsLineSpacing: Flow<Float> = dataStore.data.map { (it[keyLyricsLineSpacing] ?: 12f).coerceIn(4f, 32f) }.distinctUntilChanged()

    // ---- Lyrics Sync (TinyASR) ----------------------------------------------------------------
    /** Whether on-device lyrics sync using TinyASR is enabled. */
    val isLyricsSyncEnabled: Flow<Boolean> = dataStore.data.map { it[keyLyricsSyncEnabled] ?: false }.distinctUntilChanged()
    /** Whether fallback auto-sync for songs without lyrics is enabled. */
    val isLyricsSyncFallbackEnabled: Flow<Boolean> = dataStore.data.map { it[keyLyricsSyncFallbackEnabled] ?: false }.distinctUntilChanged()
    val isLyricsSyncPromptEnabled: Flow<Boolean> = dataStore.data.map { it[keyLyricsSyncPromptEnabled] ?: true }.distinctUntilChanged()
    /** Whether the TinyASR model has been downloaded. */
    val isTinyasrModelDownloaded: Flow<Boolean> = dataStore.data.map { it[keyTinyasrModelDownloaded] ?: false }.distinctUntilChanged()
    /** Path to the downloaded TinyASR model directory. */
    val tinyasrModelPath: Flow<String?> = dataStore.data.map { it[keyTinyasrModelPath]?.takeIf { it.isNotBlank() } }.distinctUntilChanged()
    /** Songs whose "lyrics may belong to another version" warning the user dismissed. */
    val dismissedMismatchTrackIds: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[keyDismissedMismatchTrackIds].orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }.distinctUntilChanged()

    suspend fun dismissLyricsMismatch(trackId: String) {
        if (trackId.isBlank()) return
        dataStore.edit { prefs ->
            val ids = prefs[keyDismissedMismatchTrackIds].orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            if (ids.add(trackId)) prefs[keyDismissedMismatchTrackIds] = ids.joinToString("\n")
        }
    }

    suspend fun clearLyricsMismatchDismissal(trackId: String) {
        if (trackId.isBlank()) return
        dataStore.edit { prefs ->
            val ids = prefs[keyDismissedMismatchTrackIds].orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != trackId }
            if (ids.isEmpty()) prefs.remove(keyDismissedMismatchTrackIds)
            else prefs[keyDismissedMismatchTrackIds] = ids.joinToString("\n")
        }
    }

    suspend fun setLyricsSyncEnabled(enabled: Boolean) { dataStore.edit { it[keyLyricsSyncEnabled] = enabled } }
    suspend fun setLyricsSyncFallbackEnabled(enabled: Boolean) { dataStore.edit { it[keyLyricsSyncFallbackEnabled] = enabled } }
    suspend fun setLyricsSyncPromptEnabled(enabled: Boolean) { dataStore.edit { it[keyLyricsSyncPromptEnabled] = enabled } }
    suspend fun setTinyasrModelDownloaded(downloaded: Boolean) { dataStore.edit { it[keyTinyasrModelDownloaded] = downloaded } }
    suspend fun setTinyasrModelPath(path: String?) { dataStore.edit { prefs -> if (path.isNullOrBlank()) prefs.remove(keyTinyasrModelPath) else prefs[keyTinyasrModelPath] = path } }

    suspend fun setPrivateSession(enabled: Boolean) { dataStore.edit { it[keyPrivateSession] = enabled } }
    suspend fun setDoubleTapSeek(enabled: Boolean) { dataStore.edit { it[keyDoubleTapSeek] = enabled } }
    suspend fun setFolderWhitelistMode(enabled: Boolean) { dataStore.edit { it[keyFolderWhitelistMode] = enabled } }
    suspend fun setWhitelistedFolders(folders: Set<String>) {
        dataStore.edit { it[keyWhitelistedFolders] = folders.joinToString("\n") }
    }
    suspend fun setAppFont(font: String) {
        val allowed = setOf(
            "system", "vazirmatn", "jakarta_vazir", "space_kufi",
            "playfair_naskh", "mono_lalezar", "lalezar_jakarta", "custom",
            "default", "sans", "serif", "mono"
        )
        val safe = font.takeIf { it in allowed } ?: "vazirmatn"
        dataStore.edit { it[keyAppFont] = safe }
    }

    suspend fun importCustomFont(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "Custom Font"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        c.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
            val lower = displayName.lowercase()
            require(lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".ttc")) {
                "Unsupported font file. Please select a .ttf or .otf file."
            }
            val dir = File(context.filesDir, "custom_fonts").apply { mkdirs() }
            dir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }
            val ext = lower.substringAfterLast('.', "ttf")
            val target = File(dir, "imported_font_${System.currentTimeMillis()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected font file")
            require(target.length() in 1_024L..(25L * 1024L * 1024L)) {
                target.delete()
                "Font file is empty or too large"
            }
            // Verify Android Typeface can actually parse it before activating.
            android.graphics.Typeface.createFromFile(target)
            val cleanName = displayName.substringBeforeLast('.').ifBlank { displayName }
            dataStore.edit { prefs ->
                prefs[keyCustomFontPath] = target.absolutePath
                prefs[keyCustomFontName] = cleanName
                prefs[keyAppFont] = "custom"
            }
            cleanName
        }
    }

    suspend fun clearCustomFont() {
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "custom_fonts")
            dir.listFiles()?.forEach { it.delete() }
        }
        dataStore.edit { prefs ->
            prefs.remove(keyCustomFontPath)
            prefs.remove(keyCustomFontName)
            if (prefs[keyAppFont] == "custom") {
                prefs[keyAppFont] = "vazirmatn"
            }
        }
    }
    suspend fun setDownloadQualityPref(quality: String) {
        val safe = quality.takeIf { it in setOf("best", "320", "192", "128") } ?: "best"
        dataStore.edit { it[keyDownloadQuality] = safe }
    }
    suspend fun setReleaseRadarEnabled(enabled: Boolean) { dataStore.edit { it[keyReleaseRadarEnabled] = enabled } }
    suspend fun dismissRadarRelease(keys: Collection<String>) {
        val clean = keys.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[keyDismissedRadarIds].orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableList()
            clean.forEach { k ->
                if (k !in current) current += k
            }
            prefs[keyDismissedRadarIds] = current.takeLast(400).joinToString("\n")
        }
    }
    suspend fun setPlaybackPitch(pitch: Float) { dataStore.edit { it[keyPlaybackPitch] = pitch.coerceIn(0.5f, 2.0f) } }
    suspend fun setSlowedReverbEnabled(enabled: Boolean) { dataStore.edit { it[keySlowedReverb] = enabled } }
    suspend fun setStereoBalance(balance: Float) { dataStore.edit { it[keyStereoBalance] = balance.coerceIn(-1f, 1f) } }
    suspend fun setMonoAudio(enabled: Boolean) { dataStore.edit { it[keyMonoAudio] = enabled } }
    suspend fun setDeviceAutoEqEnabled(enabled: Boolean) { dataStore.edit { it[keyDeviceAutoEq] = enabled } }
    suspend fun setLyricsLineSpacing(spacingDp: Float) { dataStore.edit { it[keyLyricsLineSpacing] = spacingDp.coerceIn(4f, 32f) } }

    // ---- Library intelligence ---------------------------------------------------------------

    private val keySplitArtists = booleanPreferencesKey("key_split_artists")
    private val keyArtistSeparators = stringPreferencesKey("key_artist_separators")
    private val keyArtistNeverSplit = stringPreferencesKey("key_artist_never_split")
    private val keyLibraryGeneration = stringPreferencesKey("key_library_generation")

    val splitArtists: Flow<Boolean> = dataStore.data.map { it[keySplitArtists] ?: true }.distinctUntilChanged()
    /** One separator per line; null means "use the built-in defaults". */
    val artistSeparators: Flow<String?> = dataStore.data.map { it[keyArtistSeparators] }.distinctUntilChanged()
    /** Artist names the user never wants split, one per line. */
    val artistNeverSplit: Flow<Set<String>> = dataStore.data.map { preferences ->
        preferences[keyArtistNeverSplit].orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }.distinctUntilChanged()
    /** MediaStore version+generation seen by the last successful scan; lets a scan be skipped. */
    val libraryGeneration: Flow<String?> = dataStore.data.map { it[keyLibraryGeneration] }.distinctUntilChanged()

    suspend fun setSplitArtists(enabled: Boolean) { dataStore.edit { it[keySplitArtists] = enabled } }
    suspend fun setArtistSeparators(raw: String?) {
        dataStore.edit { if (raw == null) it.remove(keyArtistSeparators) else it[keyArtistSeparators] = raw }
    }
    suspend fun setArtistNeverSplit(names: Set<String>) {
        dataStore.edit { preferences ->
            val clean = names.map { it.trim() }.filter { it.isNotBlank() }
            if (clean.isEmpty()) preferences.remove(keyArtistNeverSplit)
            else preferences[keyArtistNeverSplit] = clean.joinToString("\n")
        }
    }
    suspend fun setLibraryGeneration(value: String?) {
        dataStore.edit { if (value == null) it.remove(keyLibraryGeneration) else it[keyLibraryGeneration] = value }
    }

    // ---- Library sorting --------------------------------------------------------------------

    private fun librarySortKey(tab: String) = stringPreferencesKey("key_library_sort_${tab.lowercase()}")
    private fun librarySortMirrorKey(tab: String) = "library_sort_${tab.lowercase()}"

    /**
     * Synchronous copy of the last chosen sort. DataStore writes are asynchronous and can be lost
     * when the process is killed right after the user taps a sort option, which made the library
     * reopen on Title/Ascending.
     */
    fun librarySortOrderCached(tab: String): Pair<String, String> =
        librarySortRawCached(tab).toSortPair()

    private fun librarySortRawCached(tab: String): String? = runCatching {
        context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
            .getString(librarySortMirrorKey(tab), null)
    }.getOrNull()

    /** Persisted field/direction pair for one library tab, e.g. ("YEAR", "DESCENDING"). */
    fun librarySortOrder(tab: String): Flow<Pair<String, String>> = dataStore.data.map { preferences ->
        (librarySortRawCached(tab) ?: preferences[librarySortKey(tab)]).toSortPair()
    }.distinctUntilChanged()

    @android.annotation.SuppressLint("ApplySharedPref")
    suspend fun setLibrarySortOrder(tab: String, field: String, direction: String) {
        val value = "$field|$direction"
        withContext(NonCancellable + Dispatchers.IO) {
            context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(librarySortMirrorKey(tab), value)
                .commit()
            dataStore.edit { it[librarySortKey(tab)] = value }
        }
    }

    private fun String?.toSortPair(): Pair<String, String> {
        val field = this?.substringBefore('|')?.takeIf { it.isNotBlank() } ?: "TITLE"
        val direction = this?.substringAfter('|', "")?.takeIf { it.isNotBlank() } ?: "ASCENDING"
        return field to direction
    }

    // ---- Music download ---------------------------------------------------------------------

    private val keyDownloadRecentSearches = stringPreferencesKey("key_download_recent_searches")
    private val keyYtdlpFirstUpdateDone = booleanPreferencesKey("key_ytdlp_first_update_done")
    private val keyDownloadSource = stringPreferencesKey("key_download_source")

    val downloadRecentSearches: Flow<List<String>> = dataStore.data.map { preferences ->
        val raw = preferences[keyDownloadRecentSearches].orEmpty()
        if (raw.isBlank()) emptyList() else raw.split("\n").filter { it.isNotBlank() }
    }.distinctUntilChanged()

    suspend fun addDownloadRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        dataStore.edit { preferences ->
            val current = preferences[keyDownloadRecentSearches].orEmpty()
                .split("\n")
                .filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            preferences[keyDownloadRecentSearches] =
                (listOf(trimmed) + current).take(10).joinToString("\n")
        }
    }

    suspend fun removeDownloadRecentSearch(query: String) {
        val trimmed = query.trim()
        dataStore.edit { preferences ->
            val current = preferences[keyDownloadRecentSearches].orEmpty()
                .split("\n")
                .filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            preferences[keyDownloadRecentSearches] = current.joinToString("\n")
        }
    }

    suspend fun clearDownloadRecentSearches() {
        dataStore.edit { it.remove(keyDownloadRecentSearches) }
    }

    val ytdlpFirstUpdateDone: Flow<Boolean> = dataStore.data.map { it[keyYtdlpFirstUpdateDone] ?: false }.distinctUntilChanged()

    suspend fun setYtdlpFirstUpdateDone(done: Boolean) {
        dataStore.edit { it[keyYtdlpFirstUpdateDone] = done }
    }

    /** null means search every source. */
    val downloadSourceFilter: Flow<DownloadSource?> = dataStore.data.map { preferences ->
        preferences[keyDownloadSource]?.let { raw ->
            DownloadSource.entries.firstOrNull { it.raw == raw }
        }
    }.distinctUntilChanged()

    suspend fun setDownloadSourceFilter(source: DownloadSource?) {
        dataStore.edit { preferences ->
            if (source == null) preferences.remove(keyDownloadSource)
            else preferences[keyDownloadSource] = source.raw
        }
    }

    // ---- Optional bring-your-own-key AI -----------------------------------------------------

    private val keyAiProvider = stringPreferencesKey("key_ai_provider")
    private val keyAiBaseUrl = stringPreferencesKey("key_ai_base_url")
    private val keyAiModel = stringPreferencesKey("key_ai_model")

    val aiPreferences: Flow<AiPreferences> = dataStore.data.map { preferences ->
        AiPreferences(
            provider = preferences[keyAiProvider],
            baseUrl = preferences[keyAiBaseUrl],
            model = preferences[keyAiModel]
        )
    }.distinctUntilChanged()

    suspend fun setAiPreferences(provider: String, baseUrl: String, model: String) {
        dataStore.edit { preferences ->
            preferences[keyAiProvider] = provider
            preferences[keyAiBaseUrl] = baseUrl
            preferences[keyAiModel] = model
        }
    }

    // ---- Smart Mix & AI anti-repetition exposure history (trackId -> epochDay) ---------------

    private val keyMixExposureHistory = stringPreferencesKey("mix_exposure_history")

    val mixExposureHistory: Flow<Map<String, Long>> = dataStore.data
        .map { preferences -> preferences[keyMixExposureHistory] }
        .distinctUntilChanged()
        .map { raw -> parseMixExposure(raw) }
        .distinctUntilChanged()

    suspend fun recordMixExposure(trackIds: Collection<String>, seedDate: Long) {
        val cleanIds = trackIds.filter { it.isNotBlank() }
        if (cleanIds.isEmpty()) return
        dataStore.edit { preferences ->
            val current = parseMixExposure(preferences[keyMixExposureHistory]).toMutableMap()
            val minKeepDay = seedDate - MIX_EXPOSURE_RETENTION_DAYS
            current.entries.removeAll { it.value < minKeepDay }
            var changed = false
            for (id in cleanIds) {
                if (current[id] != seedDate) {
                    current[id] = seedDate
                    changed = true
                }
            }
            if (!changed && current.size <= MAX_MIX_EXPOSURE_ENTRIES) return@edit
            val trimmed = if (current.size > MAX_MIX_EXPOSURE_ENTRIES) {
                current.entries
                    .sortedByDescending { it.value }
                    .take(MAX_MIX_EXPOSURE_ENTRIES)
                    .associate { it.key to it.value }
            } else {
                current
            }
            val obj = org.json.JSONObject()
            for ((id, day) in trimmed) {
                obj.put(id, day)
            }
            preferences[keyMixExposureHistory] = obj.toString()
        }
    }

    private fun parseMixExposure(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = org.json.JSONObject(raw)
            val result = HashMap<String, Long>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val day = obj.optLong(key, -1L)
                if (key.isNotBlank() && day >= 0L) {
                    result[key] = day
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    // ---- Player Vinyl Mode (persisted across restarts) --------------------------------------

    private val keyVinylMode = booleanPreferencesKey("key_vinyl_mode")

    fun isVinylModeCached(): Boolean = runCatching {
        context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
            .getBoolean("vinyl_mode_bootstrap", false)
    }.getOrDefault(false)

    val vinylMode: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[keyVinylMode] ?: isVinylModeCached()
    }.distinctUntilChanged()

    @android.annotation.SuppressLint("ApplySharedPref")
    suspend fun setVinylMode(enabled: Boolean) {
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("vinyl_mode_bootstrap", enabled)
                    .commit()
            }
            dataStore.edit { it[keyVinylMode] = enabled }
        }
    }

    // ---- Batch Tag Fixer scanned track history ----------------------------------------------

    private val keyTagFixerScannedIds = stringPreferencesKey("key_tag_fixer_scanned_ids")

    val tagFixerScannedIds: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[keyTagFixerScannedIds].orEmpty()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }.distinctUntilChanged()

    suspend fun addTagFixerScannedIds(ids: Collection<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[keyTagFixerScannedIds].orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            if (current.addAll(clean)) {
                prefs[keyTagFixerScannedIds] = current.joinToString("\n")
            }
        }
    }

    suspend fun clearTagFixerScannedIds() {
        dataStore.edit { it.remove(keyTagFixerScannedIds) }
    }

    // ---- First-time contextual feature micro-tips -------------------------------------------

    private val keySeenFeatureHints = stringPreferencesKey("key_seen_feature_hints")

    fun seenFeatureHintsCached(): Set<String> = runCatching {
        val raw = context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
            .getString("seen_feature_hints_bootstrap", null).orEmpty()
        if (raw.isBlank()) emptySet() else raw.split("\n").filter { it.isNotBlank() }.toSet()
    }.getOrDefault(emptySet())

    val seenFeatureHints: Flow<Set<String>> = dataStore.data.map { prefs ->
        val raw = prefs[keySeenFeatureHints]
        val fromStore = if (raw.isNullOrBlank()) emptySet() else raw.split("\n").filter { it.isNotBlank() }.toSet()
        fromStore + seenFeatureHintsCached()
    }.distinctUntilChanged()

    @android.annotation.SuppressLint("ApplySharedPref")
    suspend fun markFeatureHintSeen(hintId: String) {
        val clean = hintId.trim()
        if (clean.isBlank()) return
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                val sp = context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
                val current = sp.getString("seen_feature_hints_bootstrap", null).orEmpty()
                    .split("\n").filter { it.isNotBlank() }.toMutableSet()
                if (current.add(clean)) {
                    sp.edit().putString("seen_feature_hints_bootstrap", current.joinToString("\n")).commit()
                }
            }
            dataStore.edit { prefs ->
                val current = prefs[keySeenFeatureHints].orEmpty()
                    .split("\n").filter { it.isNotBlank() }.toMutableSet()
                if (current.add(clean)) {
                    prefs[keySeenFeatureHints] = current.joinToString("\n")
                }
            }
        }
    }

    // ---- Privacy, crash logs & anonymous weekly listening stats -----------------------------

    private val keyPrivacyConsentAnswered = booleanPreferencesKey("key_privacy_consent_answered")
    private val keyCrashReportsEnabled = booleanPreferencesKey("key_crash_reports_enabled")
    private val keyWeeklyStatsEnabled = booleanPreferencesKey("key_weekly_stats_enabled")
    private val keyLastWeeklyStatsWeek = stringPreferencesKey("key_last_weekly_stats_week")

    val privacyConsentAnswered: Flow<Boolean> = dataStore.data
        .map { it[keyPrivacyConsentAnswered] ?: false }
        .distinctUntilChanged()

    val crashReportsEnabled: Flow<Boolean> = dataStore.data
        .map { it[keyCrashReportsEnabled] ?: readCrashReportsBootstrap() }
        .distinctUntilChanged()

    val weeklyStatsEnabled: Flow<Boolean> = dataStore.data
        .map { it[keyWeeklyStatsEnabled] ?: true }
        .distinctUntilChanged()

    val lastWeeklyStatsWeek: Flow<String> = dataStore.data
        .map { it[keyLastWeeklyStatsWeek].orEmpty() }
        .distinctUntilChanged()

    private fun readCrashReportsBootstrap(): Boolean = runCatching {
        context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
            .getBoolean(BOOTSTRAP_CRASH_REPORTS_KEY, true)
    }.getOrDefault(true)

    @android.annotation.SuppressLint("ApplySharedPref")
    private fun writeCrashReportsBootstrap(enabled: Boolean) {
        runCatching {
            context.getSharedPreferences(BOOTSTRAP_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(BOOTSTRAP_CRASH_REPORTS_KEY, enabled)
                .commit()
        }
    }

    suspend fun setPrivacyConsent(crashEnabled: Boolean, weeklyEnabled: Boolean) {
        withContext(NonCancellable + Dispatchers.IO) {
            writeCrashReportsBootstrap(crashEnabled)
            dataStore.edit { prefs ->
                prefs[keyPrivacyConsentAnswered] = true
                prefs[keyCrashReportsEnabled] = crashEnabled
                prefs[keyWeeklyStatsEnabled] = weeklyEnabled
            }
        }
    }

    suspend fun setCrashReportsEnabled(enabled: Boolean) {
        withContext(NonCancellable + Dispatchers.IO) {
            writeCrashReportsBootstrap(enabled)
            dataStore.edit { it[keyCrashReportsEnabled] = enabled }
        }
    }

    suspend fun setWeeklyStatsEnabled(enabled: Boolean) {
        dataStore.edit { it[keyWeeklyStatsEnabled] = enabled }
    }

    suspend fun setLastWeeklyStatsWeek(week: String) {
        dataStore.edit { it[keyLastWeeklyStatsWeek] = week }
    }

    // ---- Favorite playlists (pinned at top of Playlists tab) --------------------------------

    private val keyFavoritePlaylistIds = stringPreferencesKey("key_favorite_playlist_ids")

    val favoritePlaylistIds: Flow<Set<Long>> = dataStore.data
        .map { prefs ->
            prefs[keyFavoritePlaylistIds].orEmpty()
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .toSet()
        }
        .distinctUntilChanged()

    suspend fun toggleFavoritePlaylist(playlistId: Long) {
        dataStore.edit { prefs ->
            val current = prefs[keyFavoritePlaylistIds].orEmpty()
                .split(",")
                .mapNotNull { it.trim().toLongOrNull() }
                .toMutableSet()
            if (!current.add(playlistId)) {
                current.remove(playlistId)
            }
            if (current.isEmpty()) {
                prefs.remove(keyFavoritePlaylistIds)
            } else {
                prefs[keyFavoritePlaylistIds] = current.sorted().joinToString(",")
            }
        }
    }

    // ---- Bilingual lyrics translation target language ---------------------------------------

    private val keyLyricsTranslateLang = stringPreferencesKey("key_lyrics_translate_lang")

    /** Empty string = off, otherwise ISO code like "fa", "en", "ar", "tr", "es", "fr". */
    val lyricsTranslateLang: Flow<String> = dataStore.data
        .map { it[keyLyricsTranslateLang].orEmpty() }
        .distinctUntilChanged()

    suspend fun setLyricsTranslateLang(lang: String) {
        val clean = lang.trim().lowercase().take(12)
        dataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(keyLyricsTranslateLang)
            else prefs[keyLyricsTranslateLang] = clean
        }
    }

    // ---- Home Quick Picks minimized state --------------------------------------------------

    private val keyQuickPicksMinimized = booleanPreferencesKey("key_quick_picks_minimized")

    val quickPicksMinimized: Flow<Boolean> = dataStore.data
        .map { it[keyQuickPicksMinimized] ?: false }
        .distinctUntilChanged()

    suspend fun setQuickPicksMinimized(minimized: Boolean) {
        dataStore.edit { it[keyQuickPicksMinimized] = minimized }
    }

    private val keyHomePlaylistsMinimized = booleanPreferencesKey("key_home_playlists_minimized")
    private val keyHomeFavoritesMinimized = booleanPreferencesKey("key_home_favorites_minimized")

    val homePlaylistsMinimized: Flow<Boolean> = dataStore.data
        .map { it[keyHomePlaylistsMinimized] ?: false }
        .distinctUntilChanged()

    suspend fun setHomePlaylistsMinimized(minimized: Boolean) {
        dataStore.edit { it[keyHomePlaylistsMinimized] = minimized }
    }

    val homeFavoritesMinimized: Flow<Boolean> = dataStore.data
        .map { it[keyHomeFavoritesMinimized] ?: false }
        .distinctUntilChanged()

    suspend fun setHomeFavoritesMinimized(minimized: Boolean) {
        dataStore.edit { it[keyHomeFavoritesMinimized] = minimized }
    }

    // ---- Interface visibility customization --------------------------------------------------

    val uiVisibility: Flow<UiVisibilityPreferences> = dataStore.data.map { prefs ->
        fun flag(toggle: UiVisibilityToggle): Boolean =
            prefs[booleanPreferencesKey(toggle.keyName)] ?: toggle.defaultEnabled
        UiVisibilityPreferences(
            playerShowFormatBadge = flag(UiVisibilityToggle.PLAYER_SHOW_FORMAT_BADGE),
            playerShowSeekButtons = flag(UiVisibilityToggle.PLAYER_SHOW_SEEK_BUTTONS),
            playerWaveformSeekbar = flag(UiVisibilityToggle.PLAYER_WAVEFORM_SEEKBAR),
            playerShowOutputButton = flag(UiVisibilityToggle.PLAYER_SHOW_OUTPUT_BUTTON),
            playerShowUpNextHeader = flag(UiVisibilityToggle.PLAYER_SHOW_UP_NEXT_HEADER),
            playerShowQuickActions = flag(UiVisibilityToggle.PLAYER_SHOW_QUICK_ACTIONS),
            homeShowRightNow = flag(UiVisibilityToggle.HOME_SHOW_RIGHT_NOW),
            homeShowQuickPicks = flag(UiVisibilityToggle.HOME_SHOW_QUICK_PICKS),
            homeShowQuickActions = flag(UiVisibilityToggle.HOME_SHOW_QUICK_ACTIONS),
            homeShowPlaylists = flag(UiVisibilityToggle.HOME_SHOW_PLAYLISTS),
            homeShowFavorites = flag(UiVisibilityToggle.HOME_SHOW_FAVORITES),
            homeShowJumpBackIn = flag(UiVisibilityToggle.HOME_SHOW_JUMP_BACK_IN),
            homeShowDailyMixes = flag(UiVisibilityToggle.HOME_SHOW_DAILY_MIXES),
            homeShowMoods = flag(UiVisibilityToggle.HOME_SHOW_MOODS),
            homeShowStatsBanner = flag(UiVisibilityToggle.HOME_SHOW_STATS_BANNER),
            showMicroTips = flag(UiVisibilityToggle.SHOW_MICRO_TIPS),
            showArtistPortraitBadges = prefs[booleanPreferencesKey(UiVisibilityToggle.SHOW_ARTIST_PORTRAIT_BADGES.keyName)] ?: false
        )
    }.distinctUntilChanged()

    suspend fun setUiVisibility(toggle: UiVisibilityToggle, enabled: Boolean) {
        dataStore.edit { it[booleanPreferencesKey(toggle.keyName)] = enabled }
    }

    suspend fun resetUiVisibilityDefaults() {
        dataStore.edit { prefs ->
            UiVisibilityToggle.entries.forEach { toggle ->
                prefs.remove(booleanPreferencesKey(toggle.keyName))
            }
        }
    }

    // ---- Floating orb & frameless center lyrics preferences --------------------------------

    private val keyFloatingLyricsVerticalBias = floatPreferencesKey("key_floating_lyrics_vertical_bias")
    private val keyFloatingLyricsFontScale = floatPreferencesKey("key_floating_lyrics_font_scale")
    private val keyFloatingLyricsHideWhenPaused = booleanPreferencesKey("key_floating_lyrics_hide_when_paused")
    private val keyFloatingLyricsVisible = booleanPreferencesKey("key_floating_lyrics_visible")

    val floatingLyricsPreferences: Flow<FloatingLyricsPreferences> = dataStore.data.map { prefs ->
        FloatingLyricsPreferences(
            lyricsVisible = prefs[keyFloatingLyricsVisible] ?: true,
            verticalBias = (prefs[keyFloatingLyricsVerticalBias] ?: 0.46f).coerceIn(0.15f, 0.85f),
            fontScale = (prefs[keyFloatingLyricsFontScale] ?: 1.0f).coerceIn(0.8f, 1.45f),
            hideWhenPaused = prefs[keyFloatingLyricsHideWhenPaused] ?: true
        )
    }.distinctUntilChanged()

    suspend fun setFloatingLyricsVisible(visible: Boolean) {
        dataStore.edit { it[keyFloatingLyricsVisible] = visible }
    }

    suspend fun setFloatingLyricsVerticalBias(bias: Float) {
        dataStore.edit { it[keyFloatingLyricsVerticalBias] = bias.coerceIn(0.15f, 0.85f) }
    }

    suspend fun setFloatingLyricsFontScale(scale: Float) {
        dataStore.edit { it[keyFloatingLyricsFontScale] = scale.coerceIn(0.8f, 1.45f) }
    }

    suspend fun setFloatingLyricsHideWhenPaused(hide: Boolean) {
        dataStore.edit { it[keyFloatingLyricsHideWhenPaused] = hide }
    }

    // ---- Cross-platform Device & Partner Sync preferences ----------------------------------

    private val keySyncRoomId = stringPreferencesKey("key_sync_room_id")
    private val keySyncDeviceName = stringPreferencesKey("key_sync_device_name")
    private val keySyncListeningState = booleanPreferencesKey("key_sync_listening_state")
    private val keySyncLibraryTracks = booleanPreferencesKey("key_sync_library_tracks")
    private val keySyncPlaylists = booleanPreferencesKey("key_sync_playlists")
    private val keySyncAutoForeground = booleanPreferencesKey("key_sync_auto_foreground")
    private val keySyncCatalogSource = stringPreferencesKey("key_sync_catalog_source")
    private val keySyncCustomServerUrl = stringPreferencesKey("key_sync_custom_server_url")
    private val keySyncExistingFolders = stringPreferencesKey("key_sync_existing_folders")
    private val keySyncLastSyncedAt = longPreferencesKey("key_sync_last_synced_at")
    private val keySyncBackgroundKeepAlive = booleanPreferencesKey("key_sync_background_keep_alive")
    private val keyLyricsCrowdsourceEnabled = booleanPreferencesKey("key_lyrics_crowdsource_enabled")
    private val keySyncAccountId = stringPreferencesKey("key_sync_account_id")
    private val keySyncRecoveryPreview = stringPreferencesKey("key_sync_recovery_preview")
    private val keySyncAccountEmail = stringPreferencesKey("key_sync_account_email")
    private val keySyncLastAccountSyncAt = longPreferencesKey("key_sync_last_account_sync_at")
    private val keySyncAccountUsername = stringPreferencesKey("key_sync_account_username")
    private val keySyncAccountDisplayName = stringPreferencesKey("key_sync_account_display_name")
    private val keySyncAccountAvatarColor = stringPreferencesKey("key_sync_account_avatar_color")
    private val keySyncAccountBio = stringPreferencesKey("key_sync_account_bio")
    private val keySyncAccountHasPassword = booleanPreferencesKey("key_sync_account_has_password")
    private val keySyncDeletedPlaylists = stringSetPreferencesKey("key_sync_deleted_playlists")
    private val keySyncUnfavoritedKeys = stringSetPreferencesKey("key_sync_unfavorited_keys")

    val syncPreferences: Flow<SyncPreferences> = dataStore.data.map { prefs ->
        SyncPreferences(
            roomId = prefs[keySyncRoomId]?.takeIf { it.isNotBlank() },
            deviceName = prefs[keySyncDeviceName].orEmpty(),
            syncListeningState = prefs[keySyncListeningState] ?: true,
            syncLibraryTracks = prefs[keySyncLibraryTracks] ?: true,
            syncPlaylists = prefs[keySyncPlaylists] ?: true,
            autoSyncForeground = prefs[keySyncAutoForeground] ?: true,
            backgroundSyncKeepAlive = prefs[keySyncBackgroundKeepAlive] ?: false,
            lyricsCrowdsourceEnabled = prefs[keyLyricsCrowdsourceEnabled] ?: true,
            preferredCatalog = SyncCatalogSource.fromRaw(prefs[keySyncCatalogSource]),
            customServerBaseUrl = prefs[keySyncCustomServerUrl]?.takeIf { it.startsWith("https://") },
            existingMusicFolders = parseExistingMusicFolders(prefs[keySyncExistingFolders]),
            lastSyncedAtMs = prefs[keySyncLastSyncedAt] ?: 0L,
            accountId = prefs[keySyncAccountId]?.takeIf { it.isNotBlank() },
            recoveryCodePreview = prefs[keySyncRecoveryPreview]?.takeIf { it.isNotBlank() },
            accountEmail = prefs[keySyncAccountEmail]?.takeIf { it.isNotBlank() },
            lastAccountSyncAtMs = prefs[keySyncLastAccountSyncAt] ?: 0L,
            accountUsername = prefs[keySyncAccountUsername]?.takeIf { it.isNotBlank() },
            accountDisplayName = prefs[keySyncAccountDisplayName]?.takeIf { it.isNotBlank() },
            accountAvatarColor = prefs[keySyncAccountAvatarColor]?.takeIf { it.isNotBlank() },
            accountBio = prefs[keySyncAccountBio]?.takeIf { it.isNotBlank() },
            accountHasPassword = prefs[keySyncAccountHasPassword] ?: false
        )
    }.distinctUntilChanged()

    suspend fun setSyncRoomId(roomId: String?) {
        val clean = roomId?.trim()?.take(64).orEmpty()
        dataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(keySyncRoomId)
            else prefs[keySyncRoomId] = clean
        }
    }

    suspend fun setSyncDeviceName(name: String) {
        val clean = name.trim().replace(Regex("""[\r\n\t]"""), " ").take(48)
        dataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(keySyncDeviceName)
            else prefs[keySyncDeviceName] = clean
        }
    }

    suspend fun setSyncListeningState(enabled: Boolean) {
        dataStore.edit { it[keySyncListeningState] = enabled }
    }

    suspend fun setSyncLibraryTracks(enabled: Boolean) {
        dataStore.edit { it[keySyncLibraryTracks] = enabled }
    }

    suspend fun setSyncPlaylists(enabled: Boolean) {
        dataStore.edit { it[keySyncPlaylists] = enabled }
    }

    suspend fun setSyncAutoForeground(enabled: Boolean) {
        dataStore.edit { it[keySyncAutoForeground] = enabled }
    }

    suspend fun setSyncCatalogSource(source: SyncCatalogSource) {
        dataStore.edit { it[keySyncCatalogSource] = source.raw }
    }

    suspend fun setSyncCustomServerBaseUrl(url: String?) {
        val clean = url?.trim()?.trimEnd('/')?.take(200).orEmpty()
        dataStore.edit { prefs ->
            if (clean.startsWith("https://")) prefs[keySyncCustomServerUrl] = clean
            else prefs.remove(keySyncCustomServerUrl)
        }
    }

    suspend fun addSyncExistingMusicFolder(folder: ExistingMusicFolder) {
        dataStore.edit { prefs ->
            val current = parseExistingMusicFolders(prefs[keySyncExistingFolders]).toMutableList()
            if (current.none { it.uri == folder.uri }) {
                current.add(folder)
            }
            prefs[keySyncExistingFolders] = serializeExistingMusicFolders(current)
        }
    }

    suspend fun removeSyncExistingMusicFolder(uri: String) {
        dataStore.edit { prefs ->
            val updated = parseExistingMusicFolders(prefs[keySyncExistingFolders])
                .filterNot { it.uri == uri }
            if (updated.isEmpty()) prefs.remove(keySyncExistingFolders)
            else prefs[keySyncExistingFolders] = serializeExistingMusicFolders(updated)
        }
    }

    suspend fun setSyncLastSyncedAt(timestampMs: Long) {
        dataStore.edit { it[keySyncLastSyncedAt] = timestampMs }
    }

    suspend fun setSyncBackgroundKeepAlive(enabled: Boolean) {
        dataStore.edit { it[keySyncBackgroundKeepAlive] = enabled }
    }

    suspend fun setLyricsCrowdsourceEnabled(enabled: Boolean) {
        dataStore.edit { it[keyLyricsCrowdsourceEnabled] = enabled }
    }

    // ---- Collective-learning consent (anonymous, never tied to Sync or an account) ----------

    private val keyRecoConsentAnswered = booleanPreferencesKey("key_reco_consent_answered")
    private val keyRecoContributionEnabled = booleanPreferencesKey("key_reco_contribution_enabled")
    private val keyRecoConsentVersion = stringPreferencesKey("key_reco_consent_version")
    private val keyRecoConsentAtMs = longPreferencesKey("key_reco_consent_at_ms")
    private val keyRecoContributorToken = stringPreferencesKey("key_reco_contributor_token")

    val recoConsentAnswered: Flow<Boolean> = dataStore.data
        .map { it[keyRecoConsentAnswered] ?: false }
        .distinctUntilChanged()

    /** On by default; the listener can turn it off at any time in Settings > Privacy. */
    val recoContributionEnabled: Flow<Boolean> = dataStore.data
        .map { it[keyRecoContributionEnabled] ?: true }
        .distinctUntilChanged()

    val recoConsentVersion: Flow<String> = dataStore.data
        .map { it[keyRecoConsentVersion].orEmpty() }
        .distinctUntilChanged()

    val recoConsentAtMs: Flow<Long> = dataStore.data
        .map { it[keyRecoConsentAtMs] ?: 0L }
        .distinctUntilChanged()

    val recoContributorToken: Flow<String?> = dataStore.data
        .map { it[keyRecoContributorToken]?.takeIf { token -> token.isNotBlank() } }
        .distinctUntilChanged()

    /**
     * Records consent together with the exact copy version and time. Enabling starts contribution
     * from "now"; older sessions are never uploaded automatically.
     */
    suspend fun setRecoContributionEnabled(enabled: Boolean, consentVersion: String) {
        dataStore.edit { prefs ->
            prefs[keyRecoConsentAnswered] = true
            prefs[keyRecoContributionEnabled] = enabled
            prefs[keyRecoConsentVersion] = consentVersion
            if (enabled) prefs[keyRecoConsentAtMs] = System.currentTimeMillis()
        }
    }

    /**
     * Grants the participation window from first start when the default-on switch was never touched,
     * so sessions recorded before the first upload are still covered.
     */
    suspend fun ensureRecoConsentTimestamp() {
        dataStore.edit { prefs ->
            val enabled = prefs[keyRecoContributionEnabled] ?: true
            val at = prefs[keyRecoConsentAtMs] ?: 0L
            if (enabled && at <= 0L) {
                prefs[keyRecoConsentAtMs] = System.currentTimeMillis()
                prefs[keyRecoConsentAnswered] = true
                prefs[keyRecoConsentVersion] = com.yasinjahantigh.logarhythm.domain.reco.RecoSessionCodec.CONSENT_VERSION
            }
        }
    }

    suspend fun setRecoContributorToken(token: String?) {
        dataStore.edit { prefs ->
            if (token.isNullOrBlank()) prefs.remove(keyRecoContributorToken)
            else prefs[keyRecoContributorToken] = token
        }
    }

    suspend fun setSyncAccountInfo(
        accountId: String?,
        recoveryCodePreview: String?,
        email: String?,
        lastSyncAtMs: Long = 0L,
        username: String? = null,
        displayName: String? = null,
        avatarColor: String? = null,
        bio: String? = null,
        hasPassword: Boolean? = null
    ) {
        dataStore.edit { prefs ->
            if (accountId.isNullOrBlank()) {
                prefs.remove(keySyncAccountId)
                prefs.remove(keySyncRecoveryPreview)
                prefs.remove(keySyncAccountEmail)
                prefs.remove(keySyncLastAccountSyncAt)
                prefs.remove(keySyncAccountUsername)
                prefs.remove(keySyncAccountDisplayName)
                prefs.remove(keySyncAccountAvatarColor)
                prefs.remove(keySyncAccountBio)
                prefs.remove(keySyncAccountHasPassword)
                prefs.remove(keySyncDeletedPlaylists)
                prefs.remove(keySyncUnfavoritedKeys)
            } else {
                prefs[keySyncAccountId] = accountId.trim()
                if (!recoveryCodePreview.isNullOrBlank()) prefs[keySyncRecoveryPreview] = recoveryCodePreview.trim()
                if (!email.isNullOrBlank()) prefs[keySyncAccountEmail] = email.trim()
                else prefs.remove(keySyncAccountEmail)
                if (lastSyncAtMs > 0L) prefs[keySyncLastAccountSyncAt] = lastSyncAtMs
                if (username != null) {
                    if (username.isBlank()) prefs.remove(keySyncAccountUsername)
                    else prefs[keySyncAccountUsername] = username.trim()
                }
                if (displayName != null) {
                    if (displayName.isBlank()) prefs.remove(keySyncAccountDisplayName)
                    else prefs[keySyncAccountDisplayName] = displayName.trim()
                }
                if (avatarColor != null) {
                    if (avatarColor.isBlank()) prefs.remove(keySyncAccountAvatarColor)
                    else prefs[keySyncAccountAvatarColor] = avatarColor.trim()
                }
                if (bio != null) {
                    if (bio.isBlank()) prefs.remove(keySyncAccountBio)
                    else prefs[keySyncAccountBio] = bio.trim()
                }
                if (hasPassword != null) {
                    prefs[keySyncAccountHasPassword] = hasPassword
                }
            }
        }
    }

    val pendingSyncDeletedPlaylists: Flow<Set<String>> = dataStore.data
        .map { it[keySyncDeletedPlaylists] ?: emptySet() }
        .distinctUntilChanged()

    val pendingSyncUnfavoritedKeys: Flow<Set<String>> = dataStore.data
        .map { it[keySyncUnfavoritedKeys] ?: emptySet() }
        .distinctUntilChanged()

    suspend fun addPendingDeletedPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        dataStore.edit { prefs ->
            prefs[keySyncDeletedPlaylists] = (prefs[keySyncDeletedPlaylists] ?: emptySet()) + clean
        }
    }

    suspend fun clearPendingDeletedPlaylists(names: Set<String>) {
        if (names.isEmpty()) return
        dataStore.edit { prefs ->
            val next = (prefs[keySyncDeletedPlaylists] ?: emptySet()) - names
            if (next.isEmpty()) prefs.remove(keySyncDeletedPlaylists) else prefs[keySyncDeletedPlaylists] = next
        }
    }

    suspend fun addPendingUnfavoritedKey(artist: String, title: String) {
        val key = "${artist.trim()}::${title.trim()}"
        if (title.isBlank()) return
        dataStore.edit { prefs ->
            prefs[keySyncUnfavoritedKeys] = (prefs[keySyncUnfavoritedKeys] ?: emptySet()) + key
        }
    }

    suspend fun clearPendingUnfavoritedKeys(keys: Set<String>) {
        if (keys.isEmpty()) return
        dataStore.edit { prefs ->
            val next = (prefs[keySyncUnfavoritedKeys] ?: emptySet()) - keys
            if (next.isEmpty()) prefs.remove(keySyncUnfavoritedKeys) else prefs[keySyncUnfavoritedKeys] = next
        }
    }

    suspend fun setSyncLastAccountSyncAt(timestampMs: Long) {
        dataStore.edit { it[keySyncLastAccountSyncAt] = timestampMs }
    }

    // ---- Nowruz / Yearly Wrapped & Lyrics Requests -----------------------------------------
    private val keyWrappedCalendar = stringPreferencesKey("key_wrapped_calendar")
    private val keyWrappedLanguage = stringPreferencesKey("key_wrapped_language")
    private val keyWrappedSetupDone = booleanPreferencesKey("key_wrapped_setup_done")
    private val keyWrappedBannerDismissedYear = intPreferencesKey("key_wrapped_banner_dismissed_year")
    private val keyLyricsRequestedKeys = stringSetPreferencesKey("key_lyrics_requested_keys")

    val wrappedCalendar: Flow<String> = dataStore.data
        .map { it[keyWrappedCalendar] ?: "jalali" }
        .distinctUntilChanged()

    val wrappedLanguage: Flow<String> = dataStore.data
        .map { it[keyWrappedLanguage] ?: "app" }
        .distinctUntilChanged()

    val wrappedSetupDone: Flow<Boolean> = dataStore.data
        .map { it[keyWrappedSetupDone] ?: false }
        .distinctUntilChanged()

    val wrappedBannerDismissedYear: Flow<Int> = dataStore.data
        .map { it[keyWrappedBannerDismissedYear] ?: 0 }
        .distinctUntilChanged()

    val lyricsRequestedKeys: Flow<Set<String>> = dataStore.data
        .map { it[keyLyricsRequestedKeys] ?: emptySet() }
        .distinctUntilChanged()

    suspend fun setWrappedSetup(calendar: String, language: String) {
        val normCal = if (calendar.equals("gregorian", ignoreCase = true)) "gregorian" else "jalali"
        val normLang = when (language.lowercase()) {
            "fa", "en" -> language.lowercase()
            else -> "app"
        }
        dataStore.edit { prefs ->
            prefs[keyWrappedCalendar] = normCal
            prefs[keyWrappedLanguage] = normLang
            prefs[keyWrappedSetupDone] = true
        }
    }

    suspend fun dismissWrappedBannerForYear(year: Int) {
        dataStore.edit { prefs -> prefs[keyWrappedBannerDismissedYear] = year }
    }

    suspend fun addRequestedLyricsKey(key: String) {
        if (key.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[keyLyricsRequestedKeys] ?: emptySet()
            prefs[keyLyricsRequestedKeys] = current + key
        }
    }

    private fun parseExistingMusicFolders(raw: String?): List<ExistingMusicFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val uri = obj.optString("uri").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = obj.optString("name").trim().ifBlank { "Music" }
                ExistingMusicFolder(uri = uri, displayName = name)
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeExistingMusicFolders(folders: List<ExistingMusicFolder>): String {
        val arr = JSONArray()
        for (folder in folders.take(20)) {
            arr.put(JSONObject().apply {
                put("uri", folder.uri)
                put("name", folder.displayName)
            })
        }
        return arr.toString()
    }
}

data class FloatingLyricsPreferences(
    val lyricsVisible: Boolean = true,
    val verticalBias: Float = 0.46f,
    val fontScale: Float = 1.0f,
    val hideWhenPaused: Boolean = true
)
