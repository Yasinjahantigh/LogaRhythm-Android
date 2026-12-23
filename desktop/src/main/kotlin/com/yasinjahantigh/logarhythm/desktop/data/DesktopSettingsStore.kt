package com.yasinjahantigh.logarhythm.desktop.data

import com.yasinjahantigh.logarhythm.domain.sync.SyncCatalogSource
import com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class DesktopSettings(
    val language: String = "en",
    val themeMode: String = "dark",
    val themeStyle: String = "ink_ember",
    val themePresetId: String = "midnight_emerald",
    val cornerRoundness: String = "standard",
    val appFont: String = "vazirmatn",
    val customAccentHex: Long = 0xFFF4B266L,
    val musicFolders: List<String> = emptyList(),
    val excludedFolders: List<String> = emptyList(),
    val folderWhitelistMode: Boolean = false,
    val whitelistedFolders: List<String> = emptyList(),
    val hiddenTrackIds: List<String> = emptyList(),
    val minTrackDurationSec: Int = 0,
    val showPlayerSeekButtons: Boolean = true,
    val minimizeToTray: Boolean = true,
    val crossfadeSec: Int = 0,
    val downloadDirectory: String = "",
    val volume: Float = 0.85f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: String = "OFF",
    val customLyricsUrl: String = "",
    val lyricsSyncPromptEnabled: Boolean = true,
    val syncDeviceId: String = "",
    val syncDeviceName: String = "",
    val syncRoomId: String? = null,
    val syncRoomSecret: String? = null,
    val syncCustomServerBaseUrl: String? = null,
    val syncListeningState: Boolean = true,
    val syncLibraryTracks: Boolean = true,
    val syncPlaylists: Boolean = true,
    val autoSyncForeground: Boolean = true,
    val syncPreferredCatalog: SyncCatalogSource = SyncCatalogSource.AUTO_ITUNES_FIRST,
    val syncLastSyncedAtMs: Long = 0L,
    val floatingWindowX: Float = -1f,
    val floatingWindowY: Float = -1f,
    val floatingWindowWidth: Float = 368f,
    val floatingWindowHeight: Float = 138f,
    val windowWidth: Float = 1280f,
    val windowHeight: Float = 840f,
    val windowX: Float = -1f,
    val windowY: Float = -1f,
    val windowMaximized: Boolean = false,
    val sidebarCollapsed: Boolean = false,
    val syncAccountId: String? = null,
    val syncAccountAuthToken: String? = null,
    val syncAccountRecoveryCode: String? = null,
    val syncAccountEmail: String? = null,
    val syncAccountUsername: String? = null,
    val syncAccountDisplayName: String? = null,
    val syncAccountAvatarColor: String? = null,
    val syncAccountBio: String? = null,
    val syncAccountHasPassword: Boolean = false,
    val syncLastAccountSyncAtMs: Long = 0L,
    val lyricsCrowdsourceEnabled: Boolean = true,
    val recoContributionEnabled: Boolean = true,
    val recoConsentVersion: String = "",
    val recoConsentAtMs: Long = 0L,
    val recoContributorToken: String? = null,
    val recoLastUploadAtMs: Long = 0L,
    val wrappedCalendar: String = "jalali",
    val wrappedLanguage: String = "app",
    val wrappedSetupDone: Boolean = false,
    val lyricsRequestedKeys: List<String> = emptyList(),
    val savedQueueTrackIds: List<String> = emptyList(),
    val savedQueueIndex: Int = -1,
    val replayGainMode: String = "OFF",
    val eqEnabled: Boolean = false,
    val eqBandsDb: List<Float> = List(10) { 0f }
) {
    fun toSyncPreferences(): SyncPreferences = SyncPreferences(
        roomId = syncRoomId,
        deviceName = syncDeviceName,
        syncListeningState = syncListeningState,
        syncLibraryTracks = syncLibraryTracks,
        syncPlaylists = syncPlaylists,
        autoSyncForeground = autoSyncForeground,
        lyricsCrowdsourceEnabled = lyricsCrowdsourceEnabled,
        preferredCatalog = syncPreferredCatalog,
        customServerBaseUrl = syncCustomServerBaseUrl,
        lastSyncedAtMs = syncLastSyncedAtMs,
        accountId = syncAccountId,
        recoveryCodePreview = syncAccountRecoveryCode?.take(7)?.let { "$it••••" },
        accountEmail = syncAccountEmail,
        accountUsername = syncAccountUsername,
        accountDisplayName = syncAccountDisplayName,
        accountAvatarColor = syncAccountAvatarColor,
        accountBio = syncAccountBio,
        accountHasPassword = syncAccountHasPassword,
        lastAccountSyncAtMs = syncLastAccountSyncAtMs
    )
}

class DesktopSettingsStore(private val paths: DesktopPaths) {

    private val lock = Any()
    private val _settings = MutableStateFlow(loadOrInit())
    val settings: StateFlow<DesktopSettings> = _settings.asStateFlow()
    private val _persistenceError = MutableStateFlow<String?>(null)
    val persistenceError: StateFlow<String?> = _persistenceError.asStateFlow()

    val current: DesktopSettings get() = _settings.value

    fun update(transform: (DesktopSettings) -> DesktopSettings): Boolean {
        synchronized(lock) {
            val next = transform(_settings.value)
            try {
                persist(next)
                _settings.value = next
                _persistenceError.value = null
                return true
            } catch (e: Exception) {
                val message = "Could not save settings: ${e.message ?: e.javaClass.simpleName}"
                _persistenceError.value = message
                return false
            }
        }
    }

    private fun loadOrInit(): DesktopSettings {
        val file = paths.settingsFile
        val defaultFolders = buildList {
            if (paths.defaultMusicDir.exists()) add(paths.defaultMusicDir.absolutePath)
            if (paths.defaultDownloadsDir.exists()) add(paths.defaultDownloadsDir.absolutePath)
        }.distinct()
        val defaultDeviceName = DesktopPlatformUtils.defaultDeviceName()

        if (!file.isFile) {
            val initial = DesktopSettings(
                musicFolders = defaultFolders,
                downloadDirectory = paths.defaultDownloadsDir.absolutePath,
                syncDeviceId = UUID.randomUUID().toString(),
                syncDeviceName = defaultDeviceName
            )
            persist(initial)
            return initial
        }

        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            val foldersArr = json.optJSONArray("musicFolders")
            val folders = if (foldersArr != null) {
                (0 until foldersArr.length())
                    .mapNotNull { idx -> foldersArr.optString(idx)?.trim()?.takeIf { it.isNotBlank() } }
                    .distinct()
            } else {
                defaultFolders
            }
            fun readStringList(key: String): List<String> {
                val arr = json.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length())
                    .mapNotNull { idx -> arr.optString(idx)?.trim()?.takeIf { it.isNotBlank() } }
                    .distinct()
            }
            val excludedFolders = readStringList("excludedFolders")
            val whitelistedFolders = readStringList("whitelistedFolders")
            val hiddenTrackIds = readStringList("hiddenTrackIds")
            val deviceId = json.optString("syncDeviceId").trim().ifBlank { UUID.randomUUID().toString() }
            val deviceName = json.optString("syncDeviceName").trim().ifBlank { defaultDeviceName }
            val dlDir = json.optString("downloadDirectory").trim()
                .ifBlank { paths.defaultDownloadsDir.absolutePath }

            DesktopSettings(
                language = json.optString("language", "en").ifBlank { "en" },
                themeMode = json.optString("themeMode", "dark").ifBlank { "dark" },
                themeStyle = json.optString("themeStyle", "ink_ember").ifBlank { "ink_ember" },
                themePresetId = json.optString("themePresetId", "midnight_emerald").ifBlank { "midnight_emerald" },
                cornerRoundness = json.optString("cornerRoundness", "standard").ifBlank { "standard" },
                appFont = json.optString("appFont", "vazirmatn").ifBlank { "vazirmatn" },
                customAccentHex = json.optLong("customAccentHex", 0xFFF4B266L),
                musicFolders = folders,
                excludedFolders = excludedFolders,
                folderWhitelistMode = json.optBoolean("folderWhitelistMode", false),
                whitelistedFolders = whitelistedFolders,
                hiddenTrackIds = hiddenTrackIds,
                minTrackDurationSec = json.optInt("minTrackDurationSec", 0).coerceAtLeast(0),
                showPlayerSeekButtons = json.optBoolean("showPlayerSeekButtons", true),
                minimizeToTray = json.optBoolean("minimizeToTray", true),
                crossfadeSec = json.optInt("crossfadeSec", 0).coerceIn(0, 8),
                downloadDirectory = dlDir,
                volume = json.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1f),
                shuffleEnabled = json.optBoolean("shuffleEnabled", false),
                repeatMode = json.optString("repeatMode", "OFF").ifBlank { "OFF" },
                customLyricsUrl = json.optString("customLyricsUrl", "").trim(),
                lyricsSyncPromptEnabled = json.optBoolean("lyricsSyncPromptEnabled", true),
                syncDeviceId = deviceId,
                syncDeviceName = deviceName,
                syncRoomId = json.optString("syncRoomId").trim().takeIf { it.isNotBlank() },
                syncRoomSecret = json.optString("syncRoomSecret").trim().takeIf { it.isNotBlank() },
                syncCustomServerBaseUrl = json.optString("syncCustomServerBaseUrl").trim().takeIf { it.startsWith("https://") },
                syncListeningState = json.optBoolean("syncListeningState", true),
                syncLibraryTracks = json.optBoolean("syncLibraryTracks", true),
                syncPlaylists = json.optBoolean("syncPlaylists", true),
                autoSyncForeground = json.optBoolean("autoSyncForeground", true),
                syncPreferredCatalog = SyncCatalogSource.fromRaw(json.optString("syncPreferredCatalog")),
                syncLastSyncedAtMs = json.optLong("syncLastSyncedAtMs", 0L),
                floatingWindowX = json.optDouble("floatingWindowX", -1.0).toFloat(),
                floatingWindowY = json.optDouble("floatingWindowY", -1.0).toFloat(),
                floatingWindowWidth = json.optDouble("floatingWindowWidth", 368.0).toFloat().coerceIn(260f, 780f),
                floatingWindowHeight = json.optDouble("floatingWindowHeight", 138.0).toFloat().coerceIn(86f, 440f),
                windowWidth = json.optDouble("windowWidth", 1280.0).toFloat().coerceIn(1000f, 3840f),
                windowHeight = json.optDouble("windowHeight", 840.0).toFloat().coerceIn(660f, 2160f),
                windowX = json.optDouble("windowX", -1.0).toFloat(),
                windowY = json.optDouble("windowY", -1.0).toFloat(),
                windowMaximized = json.optBoolean("windowMaximized", false),
                sidebarCollapsed = json.optBoolean("sidebarCollapsed", false),
                syncAccountId = json.optString("syncAccountId").trim().takeIf { it.isNotBlank() },
                syncAccountAuthToken = json.optString("syncAccountAuthToken").trim().takeIf { it.isNotBlank() },
                syncAccountRecoveryCode = json.optString("syncAccountRecoveryCode").trim().takeIf { it.isNotBlank() },
                syncAccountEmail = json.optString("syncAccountEmail").trim().takeIf { it.isNotBlank() },
                syncAccountUsername = json.optString("syncAccountUsername").trim().takeIf { it.isNotBlank() },
                syncAccountDisplayName = json.optString("syncAccountDisplayName").trim().takeIf { it.isNotBlank() },
                syncAccountAvatarColor = json.optString("syncAccountAvatarColor").trim().takeIf { it.isNotBlank() },
                syncAccountBio = json.optString("syncAccountBio").trim().takeIf { it.isNotBlank() },
                syncAccountHasPassword = json.optBoolean("syncAccountHasPassword", false),
                syncLastAccountSyncAtMs = json.optLong("syncLastAccountSyncAtMs", 0L),
                lyricsCrowdsourceEnabled = json.optBoolean("lyricsCrowdsourceEnabled", true),
                recoContributionEnabled = json.optBoolean("recoContributionEnabled", true),
                recoConsentVersion = json.optString("recoConsentVersion").trim(),
                recoConsentAtMs = json.optLong("recoConsentAtMs", 0L),
                recoContributorToken = json.optString("recoContributorToken").trim().takeIf { it.isNotBlank() },
                recoLastUploadAtMs = json.optLong("recoLastUploadAtMs", 0L),
                wrappedCalendar = json.optString("wrappedCalendar", "jalali").ifBlank { "jalali" },
                wrappedLanguage = json.optString("wrappedLanguage", "app").ifBlank { "app" },
                wrappedSetupDone = json.optBoolean("wrappedSetupDone", false),
                lyricsRequestedKeys = readStringList("lyricsRequestedKeys"),
                savedQueueTrackIds = readStringList("savedQueueTrackIds"),
                savedQueueIndex = json.optInt("savedQueueIndex", -1),
                replayGainMode = json.optString("replayGainMode", "OFF").ifBlank { "OFF" },
                eqEnabled = json.optBoolean("eqEnabled", false),
                eqBandsDb = json.optJSONArray("eqBandsDb")?.let { arr ->
                    List(10) { idx -> arr.optDouble(idx, 0.0).toFloat().coerceIn(-12f, 12f) }
                } ?: List(10) { 0f }
            )
        }.getOrElse {
            DesktopSettings(
                musicFolders = defaultFolders,
                downloadDirectory = paths.defaultDownloadsDir.absolutePath,
                syncDeviceId = UUID.randomUUID().toString(),
                syncDeviceName = defaultDeviceName
            )
        }
    }

    private fun persist(state: DesktopSettings) {
        paths.dataDir.mkdirs()
        val obj = JSONObject().apply {
                put("language", state.language)
                put("themeMode", state.themeMode)
                put("themeStyle", state.themeStyle)
                put("themePresetId", state.themePresetId)
                put("cornerRoundness", state.cornerRoundness)
                put("appFont", state.appFont)
                put("customAccentHex", state.customAccentHex)
                put("musicFolders", JSONArray(state.musicFolders))
                put("excludedFolders", JSONArray(state.excludedFolders))
                put("folderWhitelistMode", state.folderWhitelistMode)
                put("whitelistedFolders", JSONArray(state.whitelistedFolders))
                put("hiddenTrackIds", JSONArray(state.hiddenTrackIds))
                put("minTrackDurationSec", state.minTrackDurationSec)
                put("showPlayerSeekButtons", state.showPlayerSeekButtons)
                put("minimizeToTray", state.minimizeToTray)
                put("crossfadeSec", state.crossfadeSec)
                put("downloadDirectory", state.downloadDirectory)
                put("volume", state.volume.toDouble())
                put("shuffleEnabled", state.shuffleEnabled)
                put("repeatMode", state.repeatMode)
                put("customLyricsUrl", state.customLyricsUrl)
                put("lyricsSyncPromptEnabled", state.lyricsSyncPromptEnabled)
                put("syncDeviceId", state.syncDeviceId)
                put("syncDeviceName", state.syncDeviceName)
                put("syncRoomId", state.syncRoomId.orEmpty())
                put("syncRoomSecret", state.syncRoomSecret.orEmpty())
                put("syncCustomServerBaseUrl", state.syncCustomServerBaseUrl.orEmpty())
                put("syncListeningState", state.syncListeningState)
                put("syncLibraryTracks", state.syncLibraryTracks)
                put("syncPlaylists", state.syncPlaylists)
                put("autoSyncForeground", state.autoSyncForeground)
                put("syncPreferredCatalog", state.syncPreferredCatalog.raw)
                put("syncLastSyncedAtMs", state.syncLastSyncedAtMs)
                put("floatingWindowX", state.floatingWindowX.toDouble())
                put("floatingWindowY", state.floatingWindowY.toDouble())
                put("floatingWindowWidth", state.floatingWindowWidth.toDouble())
                put("floatingWindowHeight", state.floatingWindowHeight.toDouble())
                put("windowWidth", state.windowWidth.toDouble())
                put("windowHeight", state.windowHeight.toDouble())
                put("windowX", state.windowX.toDouble())
                put("windowY", state.windowY.toDouble())
                put("windowMaximized", state.windowMaximized)
                put("sidebarCollapsed", state.sidebarCollapsed)
                put("syncAccountId", state.syncAccountId.orEmpty())
                put("syncAccountAuthToken", state.syncAccountAuthToken.orEmpty())
                put("syncAccountRecoveryCode", state.syncAccountRecoveryCode.orEmpty())
                put("syncAccountEmail", state.syncAccountEmail.orEmpty())
                put("syncAccountUsername", state.syncAccountUsername.orEmpty())
                put("syncAccountDisplayName", state.syncAccountDisplayName.orEmpty())
                put("syncAccountAvatarColor", state.syncAccountAvatarColor.orEmpty())
                put("syncAccountBio", state.syncAccountBio.orEmpty())
                put("syncAccountHasPassword", state.syncAccountHasPassword)
                put("syncLastAccountSyncAtMs", state.syncLastAccountSyncAtMs)
                put("lyricsCrowdsourceEnabled", state.lyricsCrowdsourceEnabled)
                put("recoContributionEnabled", state.recoContributionEnabled)
                put("recoConsentVersion", state.recoConsentVersion)
                put("recoConsentAtMs", state.recoConsentAtMs)
                put("recoContributorToken", state.recoContributorToken.orEmpty())
                put("recoLastUploadAtMs", state.recoLastUploadAtMs)
                put("wrappedCalendar", state.wrappedCalendar)
                put("wrappedLanguage", state.wrappedLanguage)
                put("wrappedSetupDone", state.wrappedSetupDone)
                put("lyricsRequestedKeys", JSONArray(state.lyricsRequestedKeys))
                put("savedQueueTrackIds", JSONArray(state.savedQueueTrackIds))
                put("savedQueueIndex", state.savedQueueIndex)
                put("replayGainMode", state.replayGainMode)
                put("eqEnabled", state.eqEnabled)
                put("eqBandsDb", JSONArray(state.eqBandsDb.map { it.toDouble() }))
        }
        val tmp = File(paths.dataDir, "settings.json.tmp")
        try {
            tmp.writeText(obj.toString(2), Charsets.UTF_8)
            if (!tmp.renameTo(paths.settingsFile)) {
                tmp.copyTo(paths.settingsFile, overwrite = true)
                tmp.delete()
            }
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            throw e
        }
    }
}
