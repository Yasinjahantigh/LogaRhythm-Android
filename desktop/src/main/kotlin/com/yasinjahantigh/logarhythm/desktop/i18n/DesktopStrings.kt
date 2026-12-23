package com.yasinjahantigh.logarhythm.desktop.i18n

import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val isRtl: Boolean, val nativeLabel: String) {
    ENGLISH("en", false, "English"),
    PERSIAN("fa", true, "فارسی");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ENGLISH
    }
}

interface DesktopStrings {
    val language: AppLanguage
    val appName: String
    val appTagline: String
    // Navigation
    val navHome: String
    val navLibrary: String
    val navSmartMixes: String
    val navDownloads: String
    val navSync: String
    val navSettings: String
    val navQueue: String
    // Home
    val greetingMorning: String
    val greetingAfternoon: String
    val greetingEvening: String
    val greetingNight: String
    val quickPicksTitle: String
    val yourPlaylistsTitle: String
    val favoriteSongsTitle: String
    val jumpBackInTitle: String
    val recentlyPlayedTab: String
    val recentlyAddedTab: String
    val mostPlayedTab: String
    val seeAll: String
    val takeDjControl: String
    val jamTakeControlPromptTitle: String
    val jamTakeControlPromptBody: (String) -> String
    val jamTakeControlConfirm: String
    val floatingMiniPlayer: String
    val floatingLyrics: String
    val featureGuideTitle: String
    val featureGuideSubtitle: String
    val syncToCurrentLine: String
    val rewind10: String
    val forward10: String
    val sortTitle: String
    val sortArtist: String
    val sortRecent: String
    val sortMostPlayed: String
    val sidebarPlaylists: String
    val liveJamBannerActive: String
    val liveJamJoinPrompt: String
    val continueHere: String
    val recentHistoryTitle: String
    val skipToSharedTrack: String
    fun jamNextMissingPrompt(title: String): String
    val jamDownloadAction: String
    val downloadAndAutoPlay: String
    val waitingDownloadAutoPlay: String
    val missingOnPeersWarning: (String) -> String
    val unsyncedLyricsBadge: String
    val myDevicesTitle: String
    // Library
    val searchPlaceholder: String
    val tabTracks: String
    val tabAlbums: String
    val tabArtists: String
    val tabFolders: String
    val tabPlaylists: String
    val tabFavorites: String
    val rescanFolders: String
    val scanningFolders: String
    val addFolder: String
    val tracksCount: (Int) -> String
    val albumsCount: (Int) -> String
    val artistsCount: (Int) -> String
    val playAll: String
    val shufflePlay: String
    val addToQueue: String
    val addToPlaylist: String
    val favorite: String
    val unfavorite: String
    val newPlaylist: String
    val playlistNameHint: String
    val create: String
    val cancel: String
    val delete: String
    val close: String
    val back: String
    val emptyLibraryTitle: String
    val emptyLibraryBody: String
    val supportedFormats: String
    val noSearchResults: String
    val unknownArtist: String
    val unknownAlbum: String
    // Player & Lyrics
    val nowPlaying: String
    val lyricsTab: String
    val queueTab: String
    val openPlayer: String
    val play: String
    val pause: String
    val previous: String
    val next: String
    val shuffle: String
    val repeat: String
    val volume: String
    val searchLyrics: String
    val searchingLyrics: String
    val lyricsNotFound: String
    val lyricsOffset: String
    val resetOffset: String
    // Manual Lyrics Timing Studio
    val lyricsEditTimings: String
    val lyricsStudioTitle: String
    val lyricsStudioCascade: String
    val lyricsStudioStampNext: String
    val lyricsStudioStampNow: String
    val lyricsStudioPlayFrom: String
    val lyricsStudioDuplicate: String
    val lyricsStudioAddLine: String
    val lyricsStudioInsertBelow: String
    val lyricsStudioDelete: String
    val lyricsStudioUndo: String
    val lyricsStudioRedo: String
    val lyricsStudioSort: String
    val lyricsStudioAllMinus: String
    val lyricsStudioAllPlus: String
    val lyricsStudioSave: String
    val lyricsStudioEmpty: String
    // On-device lyrics sync (TinyASR)
    val lyricsSyncTitle: String
    val lyricsSyncSubtitle: String
    val lyricsSyncAction: String
    val lyricsGenerateAction: String
    val lyricsGenerateDownloadAction: String
    val lyricsSyncRunning: String
    val lyricsSyncSaved: String
    val lyricsSyncApproximateSaved: String
    val lyricsSyncGenerated: String
    val lyricsSyncNoText: String
    val lyricsSyncAlreadyHasLyrics: String
    val lyricsSyncNoSpeech: String
    val lyricsSyncLowConfidence: String
    val lyricsSyncNoAlignment: String
    val lyricsSyncDecodeFailed: String
    val lyricsSyncFailed: String
    val lyricsSyncDownloadFailed: String
    val lyricsSyncModelMissing: String
    val lyricsSyncNativeMissing: String
    val lyricsSyncDownloadModel: String
    val lyricsSyncPromptTitle: String
    val lyricsSyncPromptMessage: String
    val lyricsSyncPromptDownloadNote: String
    val lyricsSyncPromptConfirmDownload: String
    val lyricsSyncPromptConfirmSync: String
    val lyricsSyncPromptLater: String
    val lyricsSyncPromptNever: String
    val lyricsSyncPromptSettings: String
    val lyricsSyncPromptSettingsDesc: String
    val lyricsSyncDownloadingModel: String
    val lyricsSyncModelReady: String
    val upNext: String
    val clearQueue: String
    val nothingPlaying: String
    // Smart Mixes
    val dailyMixesTitle: String
    val artistMixesTitle: String
    fun thisIsArtist(artist: String): String
    fun artistRadio(artist: String): String
    val smartMixesTitle: String
    val mixTrackCount: (Int) -> String
    val emptyMixesHint: String
    val mixForYou: String
    val mixTimeOfDay: String
    val mixHiddenGems: String
    val mixUnplayedFresh: String
    val mixRediscover: String
    val mixNoSkipFlow: String
    val mixRecentlyAdded: String
    val mixRecentlyPlayed: String
    val mixMostPlayed: String
    val mixForgottenFavorites: String
    val mixNoLyrics: String
    val mixLongSongs: String
    val mixDownloaded: String
    val dailyMixTitles: List<String>
    // Downloads & Spotify
    val downloadTitle: String
    val downloadSearchHint: String
    val searchOnline: String
    val spotifyTab: String
    val searchTab: String
    val historyTab: String
    val spotifyUrlHint: String
    val importSpotify: String
    val downloadAll: String
    val download: String
    val downloading: String
    val downloaded: String
    val failed: String
    val retry: String
    val sourceAll: String
    val ytDlpReady: String
    val ytDlpNotInstalled: String
    val ytDlpDownloadingTool: String
    val downloadFolderLabel: String
    val emptyDownloadSearch: String
    val openFolder: String
    // Sync & Live Jam
    val syncTitle: String
    val syncSubtitle: String
    val createRoom: String
    val joinRoom: String
    val pairCodeHint: String
    val syncNow: String
    val leaveRoom: String
    val generateNewCode: String
    val scanQrFromPhone: String
    val pairCodeExpiresNote: String
    val connectedDevices: String
    val missingFromPeers: String
    val missingCount: (Int) -> String
    val downloadMissingAll: String
    val peerListeningNow: String
    val listenAlong: String
    val liveJamTitle: String
    val startLiveJam: String
    val joinLiveJam: String
    val leaveLiveJam: String
    val stopLiveJam: String
    val jamHostLabel: (String) -> String
    val jamListenerLabel: String
    val jamMissingTrackNote: String
    val downloadJamTrack: String
    val lyricsInstrumental: String
    val syncedPlaylists: String
    val importPeerPlaylist: String
    val syncedStatusOk: String
    val syncNotPairedHint: String
    // Settings
    val settingsTitle: String
    val appearanceSection: String
    val languageLabel: String
    val themeModeLabel: String
    val themeModeDark: String
    val themeModeLight: String
    val themeModeSystem: String
    val themeStyleLabel: String
    val themeStyleInkEmber: String
    val themeStyleOled: String
    val themeStyleAlbumArt: String
    val themeStylePreset: String
    val fontLabel: String
    val cornerLabel: String
    val cornerStandard: String
    val cornerSoft: String
    val cornerSharp: String
    val libraryFoldersSection: String
    val addMusicFolder: String
    val removeFolder: String
    val changeDownloadFolder: String
    val syncSettingsSection: String
    val deviceNameLabel: String
    val customSyncUrlLabel: String
    val save: String
    val syncListeningToggle: String
    val syncLibraryToggle: String
    val syncPlaylistsToggle: String
    val autoSyncToggle: String
    // Library Filters & Hidden Folders + Playback Controls + Connect
    val libraryFiltersSection: String
    val excludedFoldersTitle: String
    val excludedFoldersDesc: String
    val addHiddenFolder: String
    val restoreFolder: String
    val whitelistModeLabel: String
    val whitelistModeDesc: String
    val hiddenTracksTitle: String
    val hideTrack: String
    val unhideTrack: String
    val minDurationLabel: String
    val minDurationOff: String
    val sleepTimerTitle: String
    val sleepTimerOff: String
    val sleepTimerRemaining: (String) -> String
    val showSeekButtonsLabel: String
    val connectDevices: String
    val thisDevice: String
    val playingOnDevice: (String) -> String
    val pausedOnDevice: (String) -> String
    val controllingRemote: (String) -> String
    val backToThisPc: String
    val switchControlToDevice: String
    // Stats + Connect Full Player + Tag Editor + Tray + Ambient
    val navStats: String
    val statsTitle: String
    val requestLyricsBtn: String
    val requestLyricsSent: String
    val wrappedEntryTitle: String
    val wrappedEntrySubtitle: String
    val wrappedPlayStory: String
    val statsSubtitle: String
    val statsRangeWeek: String
    val statsRangeMonth: String
    val statsRangeYear: String
    val statsRangeAll: String
    val statsTotalTime: String
    val statsCompletedPlays: String
    val statsPeakHour: String
    val statsStreakDays: (Int) -> String
    val statsCompletionRate: (Int) -> String
    val statsDeviceBreakdown: String
    val statsLocalPlays: String
    val statsRemotePlays: String
    val statsTopSongs: String
    val statsTopArtists: String
    val statsTopAlbums: String
    val statsRecentHistory: String
    val statsEmptyHint: String
    val ambientModeLabel: String
    val exitAmbientMode: String
    val editTagsTitle: String
    val tagTitleLabel: String
    val tagArtistLabel: String
    val tagAlbumLabel: String
    val tagLyricsLabel: String
    val tagsSavedMessage: String
    val notOnPeerBadge: (String) -> String
    val autoDownloadJamNext: String
    val playOnDevice: (String) -> String
    val addToRemoteQueue: (String) -> String
    val crossfadeLabel: String
    val minimizeToTrayLabel: String
    val resumeFromPeerTitle: (String) -> String
    val floatingWindowLabel: String
    val translateLyricsLabel: String
    val connConnected: String
    val connReconnecting: String
    val connDisconnected: String
    val accountTitle: String
    val accountSubtitle: String
    val accountCreateBtn: String
    val accountRecoverBtn: String
    val accountCopyCode: String
    val accountSignOut: String
    val accountSyncNow: String
    val discoveredFoldersTitle: String
    val hideFolderAction: String
    val unhideFolderAction: String
    val tagMoodLabel: String
    val tagVibeLabel: String
    val retryFailedAction: String
    val dlGroupActive: (Int) -> String
    val dlGroupFailed: (Int) -> String
    val dlGroupSaved: (Int) -> String
    val lyricsCrowdsourceToggle: String
    val recoConsentToggle: String
    val recoConsentDesc: String
    val syncTabDevices: String
    val syncTabJam: String
    val syncTabLibrary: String
    val syncTabSettings: String
    val dlFilterAll: (Int) -> String
    val dlFilterActive: (Int) -> String
    val dlFilterFailed: (Int) -> String
    val dlFilterSaved: (Int) -> String
    val dlFiltersToggle: String
    val collapseSidebar: String
    val expandSidebar: String
    val playNextInQueue: String
    val openContainingFolder: String
    val editTagsAction: String
    val undoAction: String
    val trackHiddenMessage: (String) -> String
    val folderHiddenMessage: (String) -> String
    val scanCompleteMessage: (Int) -> String
    val confirmDeletePlaylistTitle: String
    val confirmDeletePlaylistBody: (String) -> String
    val confirmLeaveRoomTitle: String
    val confirmLeaveRoomBody: String
    val confirmClearQueueTitle: String
    val confirmClearQueueBody: String
    val speedControlUnavailableHint: String
    val savingTags: String
    val copyInviteCode: String
    val copiedToClipboard: String
    val invalidHttpsUrlHint: String
    val systemDefaultFontLabel: String
    val openWithTitle: String
    val openWithHint: String
    val addToLibrary: String
    val cannotPlayFile: String
    val preparingFile: String
    val addedToLibrary: String
    val trackerArtistLabel: (String) -> String

    // About
    val aboutSectionTitle: String
    val appVersionTitle: String
    val githubTitle: String
    val githubDesc: String

    // Updates
    val checkForUpdatesTitle: String
    val checkForUpdatesDesc: String
    val autoUpdateTitle: String
    val autoUpdateDesc: String
    val updateInstallerStarted: String
    val updateChecking: String
    val updateWhatsNewTitle: String
    val updateAvailableTitle: (String) -> String
    val updateAvailableShort: (String) -> String
    val updateInstalledVersion: (String) -> String
    val updateMeta: (String, String) -> String
    val updateLatestShort: (String, String) -> String
    val updateDownloadInstall: String
    val updateLater: String
    val updateDownloadingTitle: String
    val updateDownloadingPercent: (Int) -> String
    val updateDownloadingWait: String
    val updateDownloadingHint: String
    val updateHide: String
    val updateFailedTitle: String
    val updateFailedBody: String
    val updateRetry: String
    val updateClose: String
    val updateCheckFailed: String
    val updateUpToDate: String
    val updateInstallFailed: String
}

val EnglishDesktopStrings: DesktopStrings = object : DesktopStrings {
    override val language = AppLanguage.ENGLISH
    override val appName = "LogaRhythm"
    override val appTagline = "Offline-first music player, lyrics, smart mixes & cross-device sync"
    override val navHome = "Home"
    override val navLibrary = "Library"
    override val navSmartMixes = "Smart Mixes"
    override val navDownloads = "Download"
    override val navSync = "Sync & Jam"
    override val navSettings = "Settings"
    override val navQueue = "Queue"
    override val greetingMorning = "Good morning"
    override val greetingAfternoon = "Good afternoon"
    override val greetingEvening = "Good evening"
    override val greetingNight = "Late night vibes"
    override val quickPicksTitle = "Quick Picks"
    override val yourPlaylistsTitle = "Your Playlists"
    override val favoriteSongsTitle = "Favorite Songs"
    override val jumpBackInTitle = "Jump Back In"
    override val recentlyPlayedTab = "Recently Played"
    override val recentlyAddedTab = "Recently Added"
    override val mostPlayedTab = "Most Played"
    override val seeAll = "See all"
    override val takeDjControl = "Take DJ Control"
    override val jamTakeControlPromptTitle = "Take Jam control?"
    override val jamTakeControlPromptBody: (String) -> String = { host ->
        "You don't have playback control in this Jam ($host is DJ). Would you like to take over control?"
    }
    override val jamTakeControlConfirm = "Take Control"
    override val floatingMiniPlayer = "Floating Mini Player"
    override val floatingLyrics = "Floating Lyrics"
    override val featureGuideTitle = "Features & Guide"
    override val featureGuideSubtitle = "Discover what LogaRhythm Desktop can do"
    override val syncToCurrentLine = "Live line"
    override val rewind10 = "Rewind 10s"
    override val forward10 = "Forward 10s"
    override val sortTitle = "Title"
    override val sortArtist = "Artist"
    override val sortRecent = "Recent"
    override val sortMostPlayed = "Most Played"
    override val sidebarPlaylists = "Playlists"
    override val liveJamBannerActive = "Live Jam Active"
    override val liveJamJoinPrompt = "Live Jam session available — Join now"
    override val continueHere = "Continue Here"
    override val recentHistoryTitle = "Recent Listening Across Devices"
    override val skipToSharedTrack = "Skip to Shared Song"
    override fun jamNextMissingPrompt(title: String) = "Next track \"$title\" is missing — Download"
    override val jamDownloadAction = "Download"
    override val downloadAndAutoPlay = "Download & Auto-Play"
    override val waitingDownloadAutoPlay = "Downloading — will auto-play in Jam..."
    override val missingOnPeersWarning: (String) -> String = { "$it doesn't have this song yet" }
    override val unsyncedLyricsBadge = "Plain Lyrics"
    override val myDevicesTitle = "My Devices & Handoff"
    override val searchPlaceholder = "Search songs, artists, albums..."
    override val tabTracks = "Songs"
    override val tabAlbums = "Albums"
    override val tabArtists = "Artists"
    override val tabFolders = "Folders"
    override val tabPlaylists = "Playlists"
    override val tabFavorites = "Favorites"
    override val rescanFolders = "Rescan"
    override val scanningFolders = "Scanning..."
    override val addFolder = "Add Folder"
    override val tracksCount: (Int) -> String = { "$it tracks" }
    override val albumsCount: (Int) -> String = { "$it albums" }
    override val artistsCount: (Int) -> String = { "$it artists" }
    override val playAll = "Play All"
    override val shufflePlay = "Shuffle"
    override val addToQueue = "Add to Queue"
    override val addToPlaylist = "Add to Playlist"
    override val favorite = "Favorite"
    override val unfavorite = "Remove Favorite"
    override val newPlaylist = "New Playlist"
    override val playlistNameHint = "Playlist name"
    override val create = "Create"
    override val cancel = "Cancel"
    override val delete = "Delete"
    override val close = "Close"
    override val back = "Back"
    override val emptyLibraryTitle = "Your library is empty"
    override val emptyLibraryBody = "Add a Windows music folder or download tracks to start listening."
    override val supportedFormats = "Supported formats: MP3, FLAC, M4A, AAC, OGG, Opus, WAV"
    override val noSearchResults = "No matching tracks found."
    override val unknownArtist = "Unknown Artist"
    override val unknownAlbum = "Unknown Album"
    override val nowPlaying = "Now Playing"
    override val lyricsTab = "Lyrics"
    override val queueTab = "Queue"
    override val openPlayer = "Open Full Player"
    override val play = "Play"
    override val pause = "Pause"
    override val previous = "Previous"
    override val next = "Next"
    override val shuffle = "Shuffle"
    override val repeat = "Repeat"
    override val volume = "Volume"
    override val searchLyrics = "Fetch Online Lyrics"
    override val searchingLyrics = "Searching lyrics sources..."
    override val lyricsNotFound = "No lyrics found for this track."
    override val lyricsOffset = "Timing Offset"
    override val resetOffset = "Reset"
    override val lyricsEditTimings = "Edit Timings"
    override val lyricsStudioTitle = "Lyrics Timing Studio"
    override val lyricsStudioCascade = "Shift following"
    override val lyricsStudioStampNext = "Stamp & Next"
    override val lyricsStudioStampNow = "Stamp now"
    override val lyricsStudioPlayFrom = "Play from line"
    override val lyricsStudioDuplicate = "Duplicate"
    override val lyricsStudioAddLine = "Add line"
    override val lyricsStudioInsertBelow = "Add below"
    override val lyricsStudioDelete = "Delete"
    override val lyricsStudioUndo = "Undo"
    override val lyricsStudioRedo = "Redo"
    override val lyricsStudioSort = "Sort by time"
    override val lyricsStudioAllMinus = "All -0.2s"
    override val lyricsStudioAllPlus = "All +0.2s"
    override val lyricsStudioSave = "Save LRC"
    override val lyricsStudioEmpty = "No lyric lines yet. Click Add line to start."
    override val lyricsSyncTitle = "Lyrics Sync (Experimental)"
    override val lyricsSyncSubtitle = "Align plain lyrics with the audio on-device using the TinyASR model (Persian + English)."
    override val lyricsSyncAction = "Sync Lyrics On-Device (Experimental)"
    override val lyricsGenerateAction = "Transcribe Song to Text (On-Device)"
    override val lyricsGenerateDownloadAction = "Download Model & Transcribe"
    override val lyricsSyncRunning = "Syncing lyrics on device..."
    override val lyricsSyncSaved = "Synced lyrics saved."
    override val lyricsSyncApproximateSaved = "Lyrics synced approximately and saved. Use the timing offset controls to fine-tune if needed."
    override val lyricsSyncGenerated = "Generated lyrics saved."
    override val lyricsSyncNoText = "This track has no lyrics text to sync."
    override val lyricsSyncAlreadyHasLyrics = "This track already has lyrics. Delete or edit the current lyrics before transcribing to avoid overwriting them."
    override val lyricsSyncNoSpeech = "No speech could be recognized in this audio."
    override val lyricsSyncLowConfidence = "This song couldn't be synced accurately on this device. Your original lyrics were kept. You can fetch synced lyrics online or adjust timings manually."
    override val lyricsSyncNoAlignment = "No lyric lines could be matched to this audio. Your original lyrics were kept. Try fetching synced lyrics online or adjusting timings manually."
    override val lyricsSyncDecodeFailed = "Could not read the audio of this track. Your original lyrics were kept unchanged."
    override val lyricsSyncFailed = "Lyrics sync failed: %s"
    override val lyricsSyncDownloadFailed = "The speech model could not be downloaded. Check your connection and try again."
    override val lyricsSyncModelMissing = "Download the TinyASR model first (Settings > Lyrics Sync)."
    override val lyricsSyncNativeMissing = "The tinyasr native library is not available on this system."
    override val lyricsSyncDownloadModel = "Download TinyASR Model"
    override val lyricsSyncPromptTitle = "Bring these lyrics to life?"
    override val lyricsSyncPromptMessage = "This song has lyrics without timestamps. Match them to the music on this device while keeping your original text intact."
    override val lyricsSyncPromptDownloadNote = "One-time model download: about 32 MB. After that, synchronization works offline."
    override val lyricsSyncPromptConfirmDownload = "Download & sync"
    override val lyricsSyncPromptConfirmSync = "Sync now"
    override val lyricsSyncPromptLater = "Not now"
    override val lyricsSyncPromptNever = "Don’t show again"
    override val lyricsSyncPromptSettings = "Unsynced lyrics suggestions"
    override val lyricsSyncPromptSettingsDesc = "Show a sync offer when a song has lyrics without timestamps."
    override val lyricsSyncDownloadingModel = "Downloading TinyASR model..."
    override val lyricsSyncModelReady = "TinyASR model is ready."
    override val upNext = "Up Next"
    override val clearQueue = "Clear Queue"
    override val nothingPlaying = "Select a track to play"
    override val dailyMixesTitle = "Daily Mixes"
    override val artistMixesTitle = "Artist Mixes"
    override fun thisIsArtist(artist: String) = "This Is $artist"
    override fun artistRadio(artist: String) = "$artist Radio"
    override val smartMixesTitle = "Smart Mixes"
    override val mixTrackCount: (Int) -> String = { "$it tracks" }
    override val emptyMixesHint = "Add and play a few songs to unlock personalized mixes."
    override val mixForYou = "For You"
    override val mixTimeOfDay = "Time of Day Vibe"
    override val mixHiddenGems = "Hidden Gems"
    override val mixUnplayedFresh = "Fresh & Unplayed"
    override val mixRediscover = "Rediscover"
    override val mixNoSkipFlow = "No-Skip Flow"
    override val mixRecentlyAdded = "Recently Added"
    override val mixRecentlyPlayed = "Recently Played"
    override val mixMostPlayed = "Most Played"
    override val mixForgottenFavorites = "Forgotten Favorites"
    override val mixNoLyrics = "Missing Lyrics"
    override val mixLongSongs = "Long Journeys (5m+)"
    override val mixDownloaded = "Downloaded"
    override val dailyMixTitles = listOf("Daily Mix 1 • Rotation", "Daily Mix 2 • Rediscover", "Daily Mix 3 • Discovery")
    override val downloadTitle = "Online Music & Spotify Import"
    override val downloadSearchHint = "Search song, artist, or paste a direct link..."
    override val searchOnline = "Search"
    override val spotifyTab = "Spotify Playlist"
    override val searchTab = "Search & Direct"
    override val historyTab = "Downloads"
    override val spotifyUrlHint = "Paste public Spotify playlist or album URL..."
    override val importSpotify = "Load Playlist"
    override val downloadAll = "Download All"
    override val download = "Download"
    override val downloading = "Downloading..."
    override val downloaded = "Saved"
    override val failed = "Failed"
    override val retry = "Retry"
    override val sourceAll = "All Sources"
    override val ytDlpReady = "yt-dlp ready"
    override val ytDlpNotInstalled = "yt-dlp auto-downloads on first YouTube link"
    override val ytDlpDownloadingTool = "Downloading yt-dlp binary..."
    override val downloadFolderLabel = "Download Folder"
    override val emptyDownloadSearch = "Search RadioJavan, JioSaavn, iTunes, Deezer or paste a link."
    override val openFolder = "Open Folder"
    override val syncTitle = "Cross-Device Sync & Live Jam"
    override val syncSubtitle = "Pair directly with LogaRhythm Android over Cloudflare Worker"
    override val createRoom = "Create Sync Room"
    override val joinRoom = "Join with Code"
    override val pairCodeHint = "8-char code (e.g. K7M9-P4X2) or logarhythm:// link"
    override val syncNow = "Sync Now"
    override val leaveRoom = "Leave Room"
    override val generateNewCode = "New Pair Code"
    override val scanQrFromPhone = "Scan this QR or enter code on Android"
    override val pairCodeExpiresNote = "Pair codes stay valid for 10 minutes"
    override val connectedDevices = "Paired Devices"
    override val missingFromPeers = "Tracks from Other Devices"
    override val missingCount: (Int) -> String = { "$it missing locally" }
    override val downloadMissingAll = "Download All Missing"
    override val peerListeningNow = "Listening Now on Peer"
    override val listenAlong = "Listen Along"
    override val liveJamTitle = "Live Jam"
    override val startLiveJam = "Host Live Jam"
    override val joinLiveJam = "Join Live Jam"
    override val leaveLiveJam = "Leave Jam"
    override val stopLiveJam = "Stop Jam"
    override val jamHostLabel: (String) -> String = { "Hosting Live Jam • $it" }
    override val jamListenerLabel = "Synced Listener"
    override val jamMissingTrackNote = "You don't have the host's track yet."
    override val downloadJamTrack = "Download Jam Track"
    override val lyricsInstrumental = "Instrumental break"
    override val syncedPlaylists = "Peer Playlists"
    override val importPeerPlaylist = "Import Playlist"
    override val syncedStatusOk = "Connected"
    override val syncNotPairedHint = "Create a room on Windows or enter a pair code from your Android phone."
    override val settingsTitle = "Settings"
    override val appearanceSection = "Appearance & Language"
    override val languageLabel = "Language"
    override val themeModeLabel = "Brightness Mode"
    override val themeModeDark = "Dark"
    override val themeModeLight = "Light"
    override val themeModeSystem = "System"
    override val themeStyleLabel = "Color Theme"
    override val themeStyleInkEmber = "Ink & Ember"
    override val themeStyleOled = "OLED Black"
    override val themeStyleAlbumArt = "Dynamic Album Art"
    override val themeStylePreset = "Curated Preset"
    override val fontLabel = "Typography"
    override val cornerLabel = "Corner Roundness"
    override val cornerStandard = "Standard"
    override val cornerSoft = "Soft"
    override val cornerSharp = "Sharp"
    override val libraryFoldersSection = "Music Folders & Downloads"
    override val addMusicFolder = "Add Music Folder"
    override val removeFolder = "Remove"
    override val changeDownloadFolder = "Change Download Folder"
    override val syncSettingsSection = "Sync Configuration"
    override val deviceNameLabel = "This PC Name"
    override val customSyncUrlLabel = "Custom Cloudflare Worker URL (optional)"
    override val save = "Save"
    override val syncListeningToggle = "Share current listening track"
    override val syncLibraryToggle = "Share library catalog for diff"
    override val syncPlaylistsToggle = "Share playlists & favorites"
    override val autoSyncToggle = "Auto-sync in background"
    override val libraryFiltersSection = "Hidden Folders & Library Filters"
    override val excludedFoldersTitle = "Hidden Folders"
    override val excludedFoldersDesc = "Folders listed here are excluded from scans and library tabs."
    override val addHiddenFolder = "Hide Folder"
    override val restoreFolder = "Restore"
    override val whitelistModeLabel = "Folder Whitelist Mode"
    override val whitelistModeDesc = "Only show songs inside explicitly allowed folders"
    override val hiddenTracksTitle = "Hidden Tracks"
    override val hideTrack = "Hide Track"
    override val unhideTrack = "Unhide"
    override val minDurationLabel = "Minimum Track Length"
    override val minDurationOff = "Off"
    override val sleepTimerTitle = "Sleep Timer"
    override val sleepTimerOff = "Off"
    override val sleepTimerRemaining: (String) -> String = { "Sleep in $it" }
    override val showSeekButtonsLabel = "Show 10s rewind / forward buttons"
    override val connectDevices = "Devices"
    override val thisDevice = "This PC"
    override val playingOnDevice: (String) -> String = { "Playing on $it" }
    override val pausedOnDevice: (String) -> String = { "Paused on $it" }
    override val controllingRemote: (String) -> String = { "Controlling $it" }
    override val backToThisPc = "This PC"
    override val switchControlToDevice = "Control"
    override val navStats = "Statistics"
    override val statsTitle = "Listening Statistics"
    override val requestLyricsBtn = "Request lyrics for this song"
    override val requestLyricsSent = "Request saved — we will add it soon"
    override val wrappedEntryTitle = "Your year in music is ready"
    override val wrappedEntrySubtitle = "Open your animated listening story"
    override val wrappedPlayStory = "Play Story"
    override val statsSubtitle = "Combined listening activity synced across your phone & desktop"
    override val statsRangeWeek = "7 Days"
    override val statsRangeMonth = "30 Days"
    override val statsRangeYear = "1 Year"
    override val statsRangeAll = "All Time"
    override val statsTotalTime = "Total Listen Time"
    override val statsCompletedPlays = "Completed Plays"
    override val statsPeakHour = "Peak Hour"
    override val statsStreakDays: (Int) -> String = { "$it day streak" }
    override val statsCompletionRate: (Int) -> String = { "$it% completion" }
    override val statsDeviceBreakdown = "Sources"
    override val statsLocalPlays = "This PC"
    override val statsRemotePlays = "Paired Devices"
    override val statsTopSongs = "Top Songs"
    override val statsTopArtists = "Top Artists"
    override val statsTopAlbums = "Top Albums"
    override val statsRecentHistory = "Recent Listens"
    override val statsEmptyHint = "Play some music or sync your paired device to see your combined stats."
    override val ambientModeLabel = "Ambient Lyrics"
    override val exitAmbientMode = "Exit Ambient"
    override val editTagsTitle = "Edit Track Tags"
    override val tagTitleLabel = "Title"
    override val tagArtistLabel = "Artist"
    override val tagAlbumLabel = "Album"
    override val tagLyricsLabel = "Lyrics / LRC"
    override val tagsSavedMessage = "Track tags saved"
    override val notOnPeerBadge: (String) -> String = { "Not on $it" }
    override val autoDownloadJamNext = "Auto-download next missing Jam songs"
    override val playOnDevice: (String) -> String = { "Play on $it" }
    override val addToRemoteQueue: (String) -> String = { "Queue on $it" }
    override val crossfadeLabel = "Smooth Fade In/Out"
    override val minimizeToTrayLabel = "Keep playing in System Tray on close"
    override val resumeFromPeerTitle: (String) -> String = { "Continue from $it" }
    override val floatingWindowLabel = "Floating Mini Player"
    override val translateLyricsLabel = "Translate"
    override val connConnected = "Connected"
    override val connReconnecting = "Reconnecting…"
    override val connDisconnected = "Disconnected"
    override val accountTitle = "Offline-First Cloud Account"
    override val accountSubtitle = "Sync playlists, favorites, listening stats & Mood/Vibe tags with a Recovery Code"
    override val accountCreateBtn = "Create Account"
    override val accountRecoverBtn = "Restore"
    override val accountCopyCode = "Copy Code"
    override val accountSignOut = "Sign Out"
    override val accountSyncNow = "Sync Account"
    override val discoveredFoldersTitle = "All Detected Audio Folders"
    override val hideFolderAction = "Hide"
    override val unhideFolderAction = "Show"
    override val tagMoodLabel = "Mood"
    override val tagVibeLabel = "Vibe"
    override val retryFailedAction = "Retry Failed"
    override val dlGroupActive: (Int) -> String = { "Downloading ($it)" }
    override val dlGroupFailed: (Int) -> String = { "Failed ($it)" }
    override val dlGroupSaved: (Int) -> String = { "Downloaded ($it)" }
    override val lyricsCrowdsourceToggle = "Share synced lyrics & use community synced lyrics as fallback"
    override val recoConsentToggle = "Help improve recommendations"
    override val recoConsentDesc = "Listening data (what you play and how you react) is shared anonymously to improve suggestions. Audio files and file paths are never sent. Turn it off anytime."
    override val syncTabDevices = "Devices"
    override val syncTabJam = "Live Jam"
    override val syncTabLibrary = "Library"
    override val syncTabSettings = "Settings"
    override val dlFilterAll: (Int) -> String = { "All ($it)" }
    override val dlFilterActive: (Int) -> String = { "Active ($it)" }
    override val dlFilterFailed: (Int) -> String = { "Failed ($it)" }
    override val dlFilterSaved: (Int) -> String = { "Saved ($it)" }
    override val dlFiltersToggle = "Sources"
    override val collapseSidebar = "Collapse sidebar (Ctrl+B)"
    override val expandSidebar = "Expand sidebar (Ctrl+B)"
    override val playNextInQueue = "Play Next"
    override val openContainingFolder = "Open File Location"
    override val editTagsAction = "Edit Tags"
    override val undoAction = "Undo"
    override val trackHiddenMessage: (String) -> String = { "Hidden \"$it\"" }
    override val folderHiddenMessage: (String) -> String = { "Hidden folder \"$it\"" }
    override val scanCompleteMessage: (Int) -> String = { "Library updated: $it tracks" }
    override val confirmDeletePlaylistTitle = "Delete Playlist?"
    override val confirmDeletePlaylistBody: (String) -> String = { "Remove playlist \"$it\"? Your audio files on disk will not be deleted." }
    override val confirmLeaveRoomTitle = "Leave Sync Room?"
    override val confirmLeaveRoomBody = "This device will stop syncing playback and playlists until you pair again."
    override val confirmClearQueueTitle = "Clear Playback Queue?"
    override val confirmClearQueueBody = "This will stop current playback and remove all queued tracks."
    override val speedControlUnavailableHint = "Speed control is supported for MP3, M4A, AAC, and WAV tracks."
    override val savingTags = "Saving tags..."
    override val copyInviteCode = "Copy Code"
    override val copiedToClipboard = "Copied to clipboard"
    override val invalidHttpsUrlHint = "Server URL must start with https://"
    override val systemDefaultFontLabel = "System Default"
    override val openWithTitle = "Open with LogaRhythm"
    override val openWithHint = "Play this file now, or keep a copy in your library."
    override val addToLibrary = "Add to library"
    override val cannotPlayFile = "This file cannot be played"
    override val preparingFile = "Preparing…"
    override val addedToLibrary = "Added to your library"
    override val trackerArtistLabel: (String) -> String = { "$it tracker module" }

    // About
    override val aboutSectionTitle = "About"
    override val appVersionTitle = "App version"
    override val githubTitle = "View on GitHub"
    override val githubDesc = "Source code and releases"

    // Updates
    override val checkForUpdatesTitle = "Check for updates"
    override val checkForUpdatesDesc = "Look for a newer release on GitHub"
    override val autoUpdateTitle = "Check for updates automatically"
    override val autoUpdateDesc = "Once a day at startup, when a connection is available"
    override val updateInstallerStarted = "Installer launched"
    override val updateChecking = "Checking…"
    override val updateWhatsNewTitle = "What's new in this version"
    override val updateAvailableTitle: (String) -> String = { version -> "Version $version is ready" }
    override val updateAvailableShort: (String) -> String = { version -> "Version $version is available" }
    override val updateInstalledVersion: (String) -> String = { version -> "Installed: $version" }
    override val updateMeta: (String, String) -> String = { version, count -> "$version · $count installs" }
    override val updateLatestShort: (String, String) -> String = { version, count -> "Latest $version · $count installs" }
    override val updateDownloadInstall = "Download & install"
    override val updateLater = "Later"
    override val updateDownloadingTitle = "Downloading update"
    override val updateDownloadingPercent: (Int) -> String = { percent -> "Downloading $percent%" }
    override val updateDownloadingWait = "Starting download…"
    override val updateDownloadingHint = "The installer opens automatically when the file is ready."
    override val updateHide = "Hide"
    override val updateFailedTitle = "Update failed"
    override val updateFailedBody = "The update could not be downloaded or opened. Check your connection and try again."
    override val updateRetry = "Try again"
    override val updateClose = "Close"
    override val updateCheckFailed = "Could not check for updates"
    override val updateUpToDate = "You are on the latest version"
    override val updateInstallFailed = "Could not open the installer"
}

val PersianDesktopStrings: DesktopStrings = object : DesktopStrings {
    override val language = AppLanguage.PERSIAN
    override val appName = "لوگاریتم"
    override val appTagline = "پخش‌کننده آفلاین موزیک، لیریک هماهنگ، میکس هوشمند و سینک بین‌دستگاهی"
    override val navHome = "صفحه اصلی"
    override val navLibrary = "کتابخانه"
    override val navSmartMixes = "میکس هوشمند"
    override val navDownloads = "دانلود"
    override val navSync = "سینک و لایو جم"
    override val navSettings = "تنظیمات"
    override val navQueue = "صف پخش"
    override val greetingMorning = "صبح بخیر"
    override val greetingAfternoon = "ظهر بخیر"
    override val greetingEvening = "عصر بخیر"
    override val greetingNight = "حال‌وهوای شبانه"
    override val quickPicksTitle = "انتخاب‌های سریع"
    override val yourPlaylistsTitle = "پلی‌لیست‌های شما"
    override val favoriteSongsTitle = "آهنگ‌های مورد علاقه"
    override val jumpBackInTitle = "ادامه شنیدن"
    override val recentlyPlayedTab = "پخش‌های اخیر"
    override val recentlyAddedTab = "تازه‌افزوده‌شده"
    override val mostPlayedTab = "پرتکرارترین‌ها"
    override val seeAll = "مشاهده همه"
    override val takeDjControl = "در دست گرفتن کنترل DJ"
    override val jamTakeControlPromptTitle = "گرفتن کنترل جم"
    override val jamTakeControlPromptBody: (String) -> String = { host ->
        "شما دسترسی کنترل جم را ندارید (کنترل دست $host است). می‌خواهید دسترسی کنترل را به دست بگیرید؟"
    }
    override val jamTakeControlConfirm = "گرفتن کنترل"
    override val floatingMiniPlayer = "مینی‌پلیر شناور"
    override val floatingLyrics = "متن شناور"
    override val featureGuideTitle = "آموزش قابلیت‌ها"
    override val featureGuideSubtitle = "آشنایی با امکانات و قابلیت‌های نسخه دسکتاپ لوگاریتم"
    override val syncToCurrentLine = "خط فعلی"
    override val rewind10 = "۱۰ ثانیه عقب"
    override val forward10 = "۱۰ ثانیه جلو"
    override val sortTitle = "عنوان"
    override val sortArtist = "هنرمند"
    override val sortRecent = "جدیدترین"
    override val sortMostPlayed = "پرتکرار"
    override val sidebarPlaylists = "پلی‌لیست‌ها"
    override val liveJamBannerActive = "لایو جم فعال است"
    override val liveJamJoinPrompt = "یک جلسه لایو جم در حال برگزاری است — پیوستن"
    override val continueHere = "ادامه در این دستگاه"
    override val recentHistoryTitle = "تاریخچه پخش در دستگاه‌های شما"
    override val skipToSharedTrack = "رفتن به آهنگ مشترک"
    override fun jamNextMissingPrompt(title: String) = "آهنگ بعدی «$title» را ندارید — دانلود"
    override val jamDownloadAction = "دانلود"
    override val downloadAndAutoPlay = "دانلود و پخش خودکار"
    override val waitingDownloadAutoPlay = "در حال دانلود — به محض اتمام پخش می‌شود..."
    override val missingOnPeersWarning: (String) -> String = { "$it هنوز این آهنگ را ندارد" }
    override val unsyncedLyricsBadge = "متن ساده (غیرهماهنگ)"
    override val myDevicesTitle = "دستگاه‌های من و انتقال پخش"
    override val searchPlaceholder = "جستجوی آهنگ، هنرمند یا آلبوم..."
    override val tabTracks = "آهنگ‌ها"
    override val tabAlbums = "آلبوم‌ها"
    override val tabArtists = "هنرمندان"
    override val tabFolders = "پوشه‌ها"
    override val tabPlaylists = "پلی‌لیست‌ها"
    override val tabFavorites = "علاقه‌مندی‌ها"
    override val rescanFolders = "اسکن مجدد"
    override val scanningFolders = "در حال اسکن..."
    override val addFolder = "افزودن پوشه"
    override val tracksCount: (Int) -> String = { "$it آهنگ" }
    override val albumsCount: (Int) -> String = { "$it آلبوم" }
    override val artistsCount: (Int) -> String = { "$it هنرمند" }
    override val playAll = "پخش همه"
    override val shufflePlay = "پخش تصادفی"
    override val addToQueue = "افزودن به صف"
    override val addToPlaylist = "افزودن به پلی‌لیست"
    override val favorite = "افزودن به علاقه‌مندی‌ها"
    override val unfavorite = "حذف از علاقه‌مندی‌ها"
    override val newPlaylist = "پلی‌لیست جدید"
    override val playlistNameHint = "نام پلی‌لیست"
    override val create = "ساختن"
    override val cancel = "انصراف"
    override val delete = "حذف"
    override val close = "بستن"
    override val back = "بازگشت"
    override val emptyLibraryTitle = "کتابخانه موسیقی خالی است"
    override val emptyLibraryBody = "یک پوشه موسیقی از ویندوز انتخاب کنید یا آهنگ دانلود کنید."
    override val supportedFormats = "قالب‌های پشتیبانی‌شده: MP3، FLAC، M4A، AAC، OGG، Opus، WAV"
    override val noSearchResults = "آهنگی مطابق جستجو پیدا نشد."
    override val unknownArtist = "هنرمند ناشناس"
    override val unknownAlbum = "آلبوم ناشناس"
    override val nowPlaying = "در حال پخش"
    override val lyricsTab = "متن آهنگ"
    override val queueTab = "صف پخش"
    override val openPlayer = "باز کردن پلیر کامل"
    override val play = "پخش"
    override val pause = "توقف"
    override val previous = "قبلی"
    override val next = "بعدی"
    override val shuffle = "پخش تصادفی"
    override val repeat = "تکرار"
    override val volume = "صدا"
    override val searchLyrics = "جستجوی آنلاین لیریک"
    override val searchingLyrics = "در حال جستجو در منابع لیریک..."
    override val lyricsNotFound = "متن آهنگی برای این قطعه پیدا نشد."
    override val lyricsOffset = "تنظیم زمان‌بندی"
    override val resetOffset = "بازنشانی"
    override val lyricsEditTimings = "ویرایش دستی زمان‌بندی"
    override val lyricsStudioTitle = "استودیو زمان‌بندی لیریک"
    override val lyricsStudioCascade = "جابه‌جایی خطوط بعدی"
    override val lyricsStudioStampNext = "ثبت زمان و خط بعدی"
    override val lyricsStudioStampNow = "ثبت زمان فعلی"
    override val lyricsStudioPlayFrom = "پخش از این خط"
    override val lyricsStudioDuplicate = "تکرار خط"
    override val lyricsStudioAddLine = "افزودن خط"
    override val lyricsStudioInsertBelow = "افزودن پایین"
    override val lyricsStudioDelete = "حذف"
    override val lyricsStudioUndo = "واگرد"
    override val lyricsStudioRedo = "از نو"
    override val lyricsStudioSort = "مرتب‌سازی"
    override val lyricsStudioAllMinus = "همه -۰.۲ث"
    override val lyricsStudioAllPlus = "همه +۰.۲ث"
    override val lyricsStudioSave = "ذخیره لیریک"
    override val lyricsStudioEmpty = "هنوز خطی وجود ندارد. روی افزودن خط بزنید."
    override val lyricsSyncTitle = "هم‌زمان‌سازی لیریک (آزمایشی)"
    override val lyricsSyncSubtitle = "تطبیق متن لیریک با صدای آهنگ روی خود دستگاه با مدل TinyASR (فارسی + انگلیسی)."
    override val lyricsSyncAction = "هم‌زمان‌سازی لیریک روی دستگاه (آزمایشی)"
    override val lyricsGenerateAction = "تبدیل آهنگ به متن روی دستگاه"
    override val lyricsGenerateDownloadAction = "دانلود مدل و تبدیل به متن"
    override val lyricsSyncRunning = "در حال هم‌زمان‌سازی لیریک روی دستگاه..."
    override val lyricsSyncSaved = "لیریک هم‌زمان‌شده ذخیره شد."
    override val lyricsSyncApproximateSaved = "لیریک به‌صورت تقریبی هم‌زمان و ذخیره شد. اگر لازم بود، با کنترل‌های تنظیم زمان‌بندی دقیق‌ترش کن."
    override val lyricsSyncGenerated = "لیریک ساخته‌شده ذخیره شد."
    override val lyricsSyncNoText = "این آهنگ متن لیریک برای هم‌زمان‌سازی ندارد."
    override val lyricsSyncAlreadyHasLyrics = "این آهنگ از قبل متن دارد؛ برای جلوگیری از پاک‌شدن آن، ابتدا متن فعلی را حذف یا ویرایش کن."
    override val lyricsSyncNoSpeech = "در این صدا گفتاری برای تشخیص پیدا نشد."
    override val lyricsSyncLowConfidence = "امکان هم‌زمان‌سازی دقیق این آهنگ روی این دستگاه نبود و متن اصلی حفظ شد. می‌توانی لیریک هم‌زمان‌شده را آنلاین بگیر یا زمان‌ها را دستی تنظیم کنی."
    override val lyricsSyncNoAlignment = "هیچ خطی از لیریک با صدای این آهنگ تطبیق داده نشد و متن اصلی حفظ شد. لیریک هم‌زمان‌شده را آنلاین امتحان کن یا زمان‌ها را دستی تنظیم کن."
    override val lyricsSyncDecodeFailed = "خواندن صدای این آهنگ ممکن نشد. متن اصلی لیریک دست‌نخورده باقی ماند."
    override val lyricsSyncFailed = "هم‌زمان‌سازی لیریک ناموفق بود: %s"
    override val lyricsSyncDownloadFailed = "مدل گفتار دانلود نشد. اتصال اینترنت را بررسی کن و دوباره تلاش کن."
    override val lyricsSyncModelMissing = "ابتدا مدل TinyASR را دانلود کنید (تنظیمات > هم‌زمان‌سازی لیریک)."
    override val lyricsSyncNativeMissing = "کتابخانه بومی tinyasr روی این سیستم در دسترس نیست."
    override val lyricsSyncDownloadModel = "دانلود مدل TinyASR"
    override val lyricsSyncPromptTitle = "لیریک را با موسیقی سینک کنیم؟"
    override val lyricsSyncPromptMessage = "متن این آهنگ تایم‌استمپ ندارد. آن را روی همین دستگاه با موسیقی تطبیق بده؛ متن اصلی دست‌نخورده می‌ماند."
    override val lyricsSyncPromptDownloadNote = "فقط بار اول دانلود حدود ۳۲ مگابایت مدل لازم است؛ بعد از آن سینک آفلاین انجام می‌شود."
    override val lyricsSyncPromptConfirmDownload = "دانلود و سینک"
    override val lyricsSyncPromptConfirmSync = "شروع سینک"
    override val lyricsSyncPromptLater = "فعلاً نه"
    override val lyricsSyncPromptNever = "دیگر نشان نده"
    override val lyricsSyncPromptSettings = "پیشنهاد سینک برای لیریک ساده"
    override val lyricsSyncPromptSettingsDesc = "وقتی متن آهنگ تایم‌استمپ ندارد، پیشنهاد سینک نمایش داده شود."
    override val lyricsSyncDownloadingModel = "در حال دانلود مدل TinyASR..."
    override val lyricsSyncModelReady = "مدل TinyASR آماده است."
    override val upNext = "در ادامه صف"
    override val clearQueue = "پاک کردن صف"
    override val nothingPlaying = "آهنگی برای پخش انتخاب کنید"
    override val dailyMixesTitle = "میکس‌های روزانه"
    override val artistMixesTitle = "پلی‌لیست‌های خواننده"
    override fun thisIsArtist(artist: String) = "بهترین‌های $artist"
    override fun artistRadio(artist: String) = "رادیو $artist"
    override val smartMixesTitle = "میکس‌های هوشمند"
    override val mixTrackCount: (Int) -> String = { "$it آهنگ" }
    override val emptyMixesHint = "برای ساخت میکس‌های شخصی‌سازی‌شده چند آهنگ اضافه و پخش کنید."
    override val mixForYou = "برای شما"
    override val mixTimeOfDay = "حال‌وهوای این ساعت"
    override val mixHiddenGems = "گنج‌های پنهان"
    override val mixUnplayedFresh = "تازه و نشنیده"
    override val mixRediscover = "کشف دوباره"
    override val mixNoSkipFlow = "جریان بدون اسکیپ"
    override val mixRecentlyAdded = "تازه‌افزوده‌شده"
    override val mixRecentlyPlayed = "پخش‌های اخیر"
    override val mixMostPlayed = "پرتکرارترین‌ها"
    override val mixForgottenFavorites = "علاقه‌مندی‌های فراموش‌شده"
    override val mixNoLyrics = "بدون لیریک"
    override val mixLongSongs = "قطعات طولانی (+۵ دقیقه)"
    override val mixDownloaded = "دانلودشده‌ها"
    override val dailyMixTitles = listOf("میکس روزانه ۱ • چرخش محبوب", "میکس روزانه ۲ • کشف دوباره", "میکس روزانه ۳ • پیشنهاد تازه")
    override val downloadTitle = "دانلود موزیک و ایمپورت اسپاتیفای"
    override val downloadSearchHint = "نام آهنگ، هنرمند یا لینک مستقیم را وارد کنید..."
    override val searchOnline = "جستجو"
    override val spotifyTab = "پلی‌لیست اسپاتیفای"
    override val searchTab = "جستجو و لینک"
    override val historyTab = "تاریخچه دانلود"
    override val spotifyUrlHint = "لینک عمومی پلی‌لیست یا آلبوم اسپاتیفای را بچسبانید..."
    override val importSpotify = "دریافت لیست"
    override val downloadAll = "دانلود همه"
    override val download = "دانلود"
    override val downloading = "در حال دانلود..."
    override val downloaded = "ذخیره شد"
    override val failed = "ناموفق"
    override val retry = "تلاش مجدد"
    override val sourceAll = "همه منابع"
    override val ytDlpReady = "ابزار yt-dlp آماده است"
    override val ytDlpNotInstalled = "yt-dlp در اولین دانلود یوتیوب خودکار دریافت می‌شود"
    override val ytDlpDownloadingTool = "در حال دریافت yt-dlp..."
    override val downloadFolderLabel = "پوشه ذخیره دانلودها"
    override val emptyDownloadSearch = "از RadioJavan، JioSaavn، iTunes، Deezer یا لینک مستقیم جستجو کنید."
    override val openFolder = "باز کردن پوشه"
    override val syncTitle = "سینک بین‌دستگاهی و لایو جم"
    override val syncSubtitle = "اتصال مستقیم به لوگاریتم اندروید از طریق Cloudflare Worker"
    override val createRoom = "ساخت اتاق سینک"
    override val joinRoom = "اتصال با کد"
    override val pairCodeHint = "کد ۸ رقمی (مثلاً K7M9-P4X2) یا لینک logarhythm://"
    override val syncNow = "همگام‌سازی"
    override val leaveRoom = "خروج از اتاق"
    override val generateNewCode = "ساخت کد جدید"
    override val scanQrFromPhone = "با گوشی اندروید اسکن کنید یا کد را وارد نمایید"
    override val pairCodeExpiresNote = "کد اتصال تا ۱۰ دقیقه معتبر است"
    override val connectedDevices = "دستگاه‌های متصل"
    override val missingFromPeers = "آهنگ‌های موجود در دستگاه‌های دیگر"
    override val missingCount: (Int) -> String = { "$it آهنگ روی ویندوز نیست" }
    override val downloadMissingAll = "دانلود همه کمبودها"
    override val peerListeningNow = "در حال پخش روی دستگاه دیگر"
    override val listenAlong = "هم‌گوش‌دادن"
    override val liveJamTitle = "لایو جم (پخش همزمان)"
    override val startLiveJam = "شروع لایو جم (میزبان)"
    override val joinLiveJam = "پیوستن به لایو جم"
    override val leaveLiveJam = "خروج از جم"
    override val stopLiveJam = "توقف جم"
    override val jamHostLabel: (String) -> String = { "میزبان لایو جم • $it" }
    override val jamListenerLabel = "شنونده همگام"
    override val jamMissingTrackNote = "آهنگ میزبان هنوز روی ویندوز دانلود نشده است."
    override val downloadJamTrack = "دانلود آهنگ جم"
    override val lyricsInstrumental = "بخش بی‌کلام"
    override val syncedPlaylists = "پلی‌لیست‌های دستگاه دیگر"
    override val importPeerPlaylist = "ایمپورت پلی‌لیست"
    override val syncedStatusOk = "متصل"
    override val syncNotPairedHint = "روی ویندوز یک اتاق بسازید یا کد اتصال گوشی اندرویدی را وارد کنید."
    override val settingsTitle = "تنظیمات"
    override val appearanceSection = "ظاهر و زبان"
    override val languageLabel = "زبان برنامه"
    override val themeModeLabel = "حالت روشنایی"
    override val themeModeDark = "تیره"
    override val themeModeLight = "روشن"
    override val themeModeSystem = "هماهنگ با سیستم"
    override val themeStyleLabel = "پالت رنگی"
    override val themeStyleInkEmber = "جوهر و اخگر"
    override val themeStyleOled = "مشکی OLED"
    override val themeStyleAlbumArt = "رنگ پویا از کاور"
    override val themeStylePreset = "پالت آماده"
    override val fontLabel = "فونت برنامه"
    override val cornerLabel = "گردی گوشه‌ها"
    override val cornerStandard = "استاندارد"
    override val cornerSoft = "نرم"
    override val cornerSharp = "تیز"
    override val libraryFoldersSection = "پوشه‌های موسیقی و دانلود"
    override val addMusicFolder = "افزودن پوشه موسیقی"
    override val removeFolder = "حذف"
    override val changeDownloadFolder = "تغییر پوشه دانلود"
    override val syncSettingsSection = "تنظیمات سینک"
    override val deviceNameLabel = "نام این کامپیوتر"
    override val customSyncUrlLabel = "آدرس دلخواه Cloudflare Worker (اختیاری)"
    override val save = "ذخیره"
    override val syncListeningToggle = "اشتراک‌گذاری آهنگ در حال پخش"
    override val syncLibraryToggle = "اشتراک‌گذاری فهرست کتابخانه برای Diff"
    override val syncPlaylistsToggle = "اشتراک‌گذاری پلی‌لیست‌ها و علاقه‌مندی‌ها"
    override val autoSyncToggle = "همگام‌سازی خودکار در پس‌زمینه"
    override val libraryFiltersSection = "پوشه‌های مخفی و فیلتر کتابخانه"
    override val excludedFoldersTitle = "پوشه‌های مخفی (Hidden Folders)"
    override val excludedFoldersDesc = "پوشه‌های این فهرست در اسکن و کتابخانه نمایش داده نمی‌شوند."
    override val addHiddenFolder = "مخفی کردن پوشه"
    override val restoreFolder = "بازگردانی"
    override val whitelistModeLabel = "حالت پوشه‌های مجاز (Whitelist)"
    override val whitelistModeDesc = "نمایش آهنگ‌ها فقط از پوشه‌های انتخاب‌شده"
    override val hiddenTracksTitle = "آهنگ‌های پنهان‌شده"
    override val hideTrack = "مخفی کردن آهنگ"
    override val unhideTrack = "بازگردانی"
    override val minDurationLabel = "حداقل مدت‌زمان آهنگ"
    override val minDurationOff = "همه"
    override val sleepTimerTitle = "تایمر خواب"
    override val sleepTimerOff = "خاموش"
    override val sleepTimerRemaining: (String) -> String = { "خواب تا $it" }
    override val showSeekButtonsLabel = "نمایش دکمه‌های ۱۰ ثانیه عقب/جلو"
    override val connectDevices = "دستگاه‌ها"
    override val thisDevice = "این کامپیوتر"
    override val playingOnDevice: (String) -> String = { "در حال پخش در $it" }
    override val pausedOnDevice: (String) -> String = { "متوقف در $it" }
    override val controllingRemote: (String) -> String = { "در حال کنترل $it" }
    override val backToThisPc = "پخش روی همین سیستم"
    override val switchControlToDevice = "کنترل دستگاه"
    override val navStats = "آمار شنیدن"
    override val statsTitle = "آمار شنیدن (همگام‌سازی‌شده)"
    override val requestLyricsBtn = "درخواست متن این آهنگ"
    override val requestLyricsSent = "درخواستت ثبت شد؛ به‌زودی اضافه می‌شود"
    override val wrappedEntryTitle = "سالِ موسیقی‌ات آماده است"
    override val wrappedEntrySubtitle = "تماشای داستانِ انیمیشنی شنیده‌هایت"
    override val wrappedPlayStory = "پخش داستان"
    override val statsSubtitle = "آمار یکپارچه از موبایل و کامپیوتر در کنار هم"
    override val statsRangeWeek = "۷ روز اخیر"
    override val statsRangeMonth = "۳۰ روز اخیر"
    override val statsRangeYear = "امسال"
    override val statsRangeAll = "همه زمان‌ها"
    override val statsTotalTime = "مجموع زمان شنیدن"
    override val statsCompletedPlays = "پخش‌های کامل"
    override val statsPeakHour = "ساعت اوج شنیدن"
    override val statsStreakDays: (Int) -> String = { "$it روز پیاپی" }
    override val statsCompletionRate: (Int) -> String = { "$it٪ تکمیل آهنگ" }
    override val statsDeviceBreakdown = "سهم دستگاه‌ها"
    override val statsLocalPlays = "این سیستم"
    override val statsRemotePlays = "دستگاه‌های متصل"
    override val statsTopSongs = "برترین آهنگ‌ها"
    override val statsTopArtists = "برترین هنرمندان"
    override val statsTopAlbums = "برترین آلبوم‌ها"
    override val statsRecentHistory = "تاریخچه پخش"
    override val statsEmptyHint = "چند آهنگ گوش بدهید یا با گوشی همگام‌سازی کنید تا آمار یکپارچه نمایش داده شود."
    override val ambientModeLabel = "متن تمام‌صفحه"
    override val exitAmbientMode = "خروج از متن تمام‌صفحه"
    override val editTagsTitle = "ویرایش تگ و لیریک آهنگ"
    override val tagTitleLabel = "عنوان"
    override val tagArtistLabel = "هنرمند"
    override val tagAlbumLabel = "آلبوم"
    override val tagLyricsLabel = "متن یا LRC آهنگ"
    override val tagsSavedMessage = "تگ‌های آهنگ ذخیره شد"
    override val notOnPeerBadge: (String) -> String = { "در $it موجود نیست" }
    override val autoDownloadJamNext = "دانلود خودکار آهنگ‌های بعدی جم در پس‌زمینه"
    override val playOnDevice: (String) -> String = { "پخش در $it" }
    override val addToRemoteQueue: (String) -> String = { "افزودن به صف $it" }
    override val crossfadeLabel = "محوشدن نرم بین آهنگ‌ها"
    override val minimizeToTrayLabel = "ادامه پخش در System Tray هنگام بستن پنجره"
    override val resumeFromPeerTitle: (String) -> String = { "ادامه شنیدن از $it" }
    override val floatingWindowLabel = "پنجره شناور (Mini Player)"
    override val translateLyricsLabel = "ترجمه"
    override val connConnected = "متصل"
    override val connReconnecting = "تلاش برای اتصال مجدد…"
    override val connDisconnected = "ارتباط قطع شد"
    override val accountTitle = "حساب ابری (Offline-First)"
    override val accountSubtitle = "همگام‌سازی پلی‌لیست‌ها، علاقه‌مندی‌ها، آمار و تگ‌های Mood/Vibe با کد بازیابی"
    override val accountCreateBtn = "ساخت حساب"
    override val accountRecoverBtn = "بازیابی"
    override val accountCopyCode = "کپی کد"
    override val accountSignOut = "خروج"
    override val accountSyncNow = "همگام‌سازی حساب"
    override val discoveredFoldersTitle = "تمام پوشه‌های صوتی شناسایی‌شده"
    override val hideFolderAction = "مخفی کن"
    override val unhideFolderAction = "نمایش بده"
    override val tagMoodLabel = "حالت (Mood)"
    override val tagVibeLabel = "فضا / حس (Vibe)"
    override val retryFailedAction = "تلاش مجدد ناموفق‌ها"
    override val dlGroupActive: (Int) -> String = { "در حال دانلود ($it)" }
    override val dlGroupFailed: (Int) -> String = { "خطادار ($it)" }
    override val dlGroupSaved: (Int) -> String = { "دانلودشده ($it)" }
    override val lyricsCrowdsourceToggle = "اشتراک لیریک‌های سینک‌شده و استفادهٔ جایگزین از لیریک‌های همگام کاربران"
    override val recoConsentToggle = "به بهتر شدن پیشنهادها کمک کن"
    override val recoConsentDesc = "اطلاعات شنیدن (چی می‌گذاری و چه واکنشی داری) به‌صورت ناشناس برای بهترشدن پیشنهادها فرستاده می‌شه. فایل موسیقی و مسیر فایل‌ها ارسال نمی‌شن. هر وقت بخوای می‌تونی خاموشش کنی."
    override val syncTabDevices = "دستگاه‌ها"
    override val syncTabJam = "لایو جم"
    override val syncTabLibrary = "کتابخانه"
    override val syncTabSettings = "تنظیمات"
    override val dlFilterAll: (Int) -> String = { "همه ($it)" }
    override val dlFilterActive: (Int) -> String = { "فعال ($it)" }
    override val dlFilterFailed: (Int) -> String = { "ناموفق ($it)" }
    override val dlFilterSaved: (Int) -> String = { "ذخیره‌شده ($it)" }
    override val dlFiltersToggle = "منابع"
    override val collapseSidebar = "بستن منوی کناری (Ctrl+B)"
    override val expandSidebar = "باز کردن منوی کناری (Ctrl+B)"
    override val playNextInQueue = "پخش بعدی"
    override val openContainingFolder = "نمایش در پوشه"
    override val editTagsAction = "ویرایش تگ‌ها"
    override val undoAction = "بازگردانی"
    override val trackHiddenMessage: (String) -> String = { "آهنگ «$it» پنهان شد" }
    override val folderHiddenMessage: (String) -> String = { "پوشه «$it» پنهان شد" }
    override val scanCompleteMessage: (Int) -> String = { "کتابخانه به‌روزرسانی شد: $it آهنگ" }
    override val confirmDeletePlaylistTitle = "حذف پلی‌لیست؟"
    override val confirmDeletePlaylistBody: (String) -> String = { "پلی‌لیست «$it» حذف شود؟ فایل‌های صوتی روی سیستم پاک نمی‌شوند." }
    override val confirmLeaveRoomTitle = "خروج از اتاق همگام‌سازی؟"
    override val confirmLeaveRoomBody = "تا زمان اتصال مجدد، همگام‌سازی پخش و پلی‌لیست‌ها روی این دستگاه متوقف می‌شود."
    override val confirmClearQueueTitle = "پاک کردن صف پخش؟"
    override val confirmClearQueueBody = "پخش فعلی متوقف می‌شود و تمام آهنگ‌های صف حذف می‌شوند."
    override val speedControlUnavailableHint = "تغییر سرعت برای فایل‌های MP3، M4A، AAC و WAV فعال است."
    override val savingTags = "در حال ذخیره تگ‌ها..."
    override val copyInviteCode = "کپی کد"
    override val copiedToClipboard = "در کلیپ‌بورد کپی شد"
    override val invalidHttpsUrlHint = "آدرس سرور باید با https:// شروع شود"
    override val systemDefaultFontLabel = "پیش‌فرض سیستم"
    override val openWithTitle = "باز کردن با لوگاریتم"
    override val openWithHint = "همین حالا پخش شود، یا یک نسخه در کتابخانه بماند."
    override val addToLibrary = "افزودن به کتابخانه"
    override val cannotPlayFile = "این فایل قابل پخش نیست"
    override val preparingFile = "در حال آماده‌سازی…"
    override val addedToLibrary = "به کتابخانه اضافه شد"
    override val trackerArtistLabel: (String) -> String = { "ماژول ترکر $it" }

    // About
    override val aboutSectionTitle = "درباره"
    override val appVersionTitle = "نسخه برنامه"
    override val githubTitle = "مشاهده پروژه در گیت‌هاب"
    override val githubDesc = "سورس‌کد و نسخه‌های منتشر شده"

    // Updates
    override val checkForUpdatesTitle = "بررسی بروزرسانی"
    override val checkForUpdatesDesc = "جست‌وجوی نسخه تازه‌تر در گیت‌هاب"
    override val autoUpdateTitle = "بررسی خودکار بروزرسانی"
    override val autoUpdateDesc = "هر ۱۲ ساعت هنگام باز شدن برنامه، در صورت داشتن اینترنت"
    override val updateInstallerStarted = "نصب‌کننده اجرا شد"
    override val updateChecking = "در حال بررسی…"
    override val updateWhatsNewTitle = "تغییرات این نسخه"
    override val updateAvailableTitle: (String) -> String = { version -> "نسخه $version آماده است" }
    override val updateAvailableShort: (String) -> String = { version -> "نسخه $version موجود است" }
    override val updateInstalledVersion: (String) -> String = { version -> "نسخه نصب‌شده: $version" }
    override val updateMeta: (String, String) -> String = { version, count -> "$version · $count نصب" }
    override val updateLatestShort: (String, String) -> String = { version, count -> "آخرین نسخه $version · $count نصب" }
    override val updateDownloadInstall = "دانلود و نصب"
    override val updateLater = "بعداً"
    override val updateDownloadingTitle = "دانلود بروزرسانی"
    override val updateDownloadingPercent: (Int) -> String = { percent -> "در حال دانلود ٪$percent" }
    override val updateDownloadingWait = "شروع دانلود…"
    override val updateDownloadingHint = "وقتی فایل آماده شود، نصب‌کننده خودکار باز می‌شود."
    override val updateHide = "پنهان کردن"
    override val updateFailedTitle = "بروزرسانی ناموفق بود"
    override val updateFailedBody = "دانلود یا باز کردن بروزرسانی ممکن نشد. اتصال اینترنت را بررسی کنید و دوباره تلاش کنید."
    override val updateRetry = "تلاش دوباره"
    override val updateClose = "بستن"
    override val updateCheckFailed = "بررسی بروزرسانی ممکن نشد"
    override val updateUpToDate = "شما آخرین نسخه را دارید"
    override val updateInstallFailed = "باز کردن نصب‌کننده ممکن نشد"
}

fun stringsFor(language: AppLanguage): DesktopStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishDesktopStrings
    AppLanguage.PERSIAN -> PersianDesktopStrings
}

val LocalDesktopStrings = staticCompositionLocalOf { EnglishDesktopStrings }
