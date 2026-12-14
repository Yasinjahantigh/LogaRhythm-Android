# LogaRhythm — Features Reference

Back to [README](../README.md) · [فارسی](FEATURES.fa.md)

LogaRhythm runs on Android (8.0+) and desktop (Windows, Linux). Most features below exist on both platforms; items marked *(Android)* or *(Desktop)* are platform-specific.

## Playback & Vinyl Mode

- **Regular & Vinyl views** *(Android)*: Toggle between album artwork and a spinning vinyl player. Swipe left/right to switch tracks (in vinyl mode the next disc slides out of an album sleeve), or press and hold / drag along the outer edge to scrub by hand.
- **Everyday controls**: Double-tap left or right on the artwork to jump ±10 seconds *(Android)*, crossfade between songs, skip silent gaps *(Android)*, per-song speed and pitch, **Slowed + Reverb** preset *(Android)*, A–B loop *(Android)*, and **Car Mode** (portrait and two-column landscape) *(Android)*.
- **Sleep timer**: By minutes, remaining tracks, or end of the current track. The smart option fades the volume out gently over the last minute, and shaking the phone near the end adds 10 more minutes *(Android)*. Desktop has 15/30/45/60-minute presets with a live countdown.
- **Smart resume**: Remembers position on audio longer than 20 minutes, resumes playback if headphones reconnect within 10 minutes, and applies saved Auto-EQ profiles per Bluetooth or wired audio device *(Android)*.
- **Queue & Endless playback**: Split into Played, Now Playing, and Up Next. Drag to reorder, swipe to remove with undo, save multiple queues or export as playlists, and keep music playing at the end of a queue with similar tracks from your library.
- **Audio Output picker** *(Android)*: Switch active audio output routes (`MediaRouter2` / `ExoPlayer`) directly from the player and adjust media volume. Paired sync devices appear here too, so you can route playback to another device.
- **Song Moments** *(Android)*: Pin a note and a photo to an exact timestamp inside a song. When playback reaches that moment again, it pops up — like a memory attached to a specific part of a track.
- **Desktop playback**: MP3, FLAC, M4A, AAC, OGG, Opus, and WAV via a hybrid JavaFX / Java Sound engine, 0.5–2.0× speed, crossfade up to 8 seconds, and a waveform seek timeline.

## Equalizer & Audio Processing *(Android)*

- ReplayGain track and album normalization (with adjustable preamp) for MP3, FLAC, M4A, and OGG.
- 5-band equalizer with frequency curve preview, presets, bass boost, virtualizer, left/right stereo balance, and mono downmix.
- Separate Auto-EQ profiles remembered per headphone or speaker.

## Devices, Sync & Live Jam

Pair up to 6 devices (Android and desktop mixed) into a sync room. No account is needed, and no audio files or file paths ever leave your devices — only capped metadata.

- **Pairing**: Create a room on one device and join from another by scanning a QR code, entering an 8-character code (valid for 10 minutes), or opening a `logarhythm://sync` link. You can also pick a QR screenshot from your gallery *(Android)*.
- **Listening state**: See what every paired device is playing right now, with position and queue. Paused automatically during Private Session.
- **Remote control & handoff**: Play/pause, skip, seek, or queue tracks on a paired device from the player's device switcher. **Continue Here** moves the peer's current track to this device at the same position and pauses the peer.
- **Live Jam**: One device hosts, everyone else listens at the same position. Listeners correct their timing against the server clock (RTT-compensated) and re-seek if they drift more than ~1 second. Any listener can **take DJ control**; the old host becomes a listener without interrupting playback.
- **Missing-track fallback**: If a listener doesn't own the jam track, they see cover art and online synced lyrics instead, with one-tap **Download & Join** and optional auto-download of upcoming queue tracks.
- **Library comparison**: A diff of tracks each device is missing, with per-track or bulk download from iTunes/Deezer (source preference: Auto / iTunes / Deezer). Existing music folders can be indexed so songs you already have elsewhere aren't re-downloaded *(Android)*.
- **Playlists & favorites**: Import a peer's playlists (matched to your local files) and keep Liked Songs in sync automatically.
- **Merged stats**: Play events from all paired devices are merged into your listening Stats. Mood/Vibe tags merge non-destructively — a newer edit always wins over an older peer copy.
- **Per-category toggles & self-hosting**: Turn off listening state, library, playlists, or auto-sync individually, and point the app at your own HTTPS server instead of the default one. Room data is deleted when the last device leaves.
- **Background keep-alive** *(Android)*: Opt-in foreground service so a phone stays controllable while the app is in the background.

## Optional Cloud Account

A passwordless account for keeping your data across reinstalls and devices, separate from sync rooms:

- Create an account and get a **recovery code** (`LG-XXXX-XXXX-XXXX`); an email is optional. The server stores only a hash of the code.
- Enter the code on a new device to recover playlists, favorites, listening stats, and Mood/Vibe track tags via delta sync.
- Reveal the code, sync now, or sign out from **Settings → Account**.

## Lyrics, Translation & Sharing

- **Multi-source lyrics**: Reads embedded USLT/SYLT tags and local `.lrc` files — including enhanced word-level karaoke timing — or searches LRCLIB, Genius, NetEase, Kugou, lyrics.ovh, and an optional custom HTTPS endpoint. All providers are raced in parallel and the first confident synced match wins; lyrics whose duration doesn't match the track are rejected, and sources that keep failing are temporarily skipped. Includes source diagnostics, timing offset nudge, "sync to current line", and a line-by-line `.lrc` timestamp editor *(Android)*.
- **Community lyrics**: When the usual providers come up empty, the app checks a crowdsourced pool. You can anonymously contribute your own manually fixed lyrics (rate-limited, size-capped). On by default; toggle in Settings.
- **Free bilingual translation**: Translates synced or plain lyrics line-by-line and caches translations offline without any API key. Desktop supports fa/en/es/fr/de/tr/ar/ru targets.
- **Instrumental silence animation**: A subtle pulse in the lyrics view and player glow during long instrumental intros, breaks, or outros.
- **Floating lyrics** *(Android)*: A small edge orb with playback controls plus a frameless live synced-lyrics overlay on top of other apps. Configurable default position, text size, and hide-when-paused.
- **Ambient Karaoke Stage** *(Desktop)*: Full-screen lyrics mode with instrumental-break animation.
- **Share Card Studio**: Export songs, selected lyric lines, or listening reports in `1:1`, `4:5`, or `9:16` with live theme, accent color, and text size controls. Selected lyric lines stay locked while playback continues, and Persian/English lines render cleanly together.
- **Story Clip video export** *(Android)*: Pick a start and end lyric line (or a single line), fine-tune the range, and export a real MP4 — H.264 720×1280 (9:16) or 720×720 (1:1) at 24 fps with the song's actual audio (AAC), animated highlighted lines, progress bar, and a short outro. Three themes (Cover / Dark / Light) with your accent color and app fonts. Save to the gallery (`Movies/LogaRhythm`) or share directly.
- **On-device lyrics sync**: Plain, untimed lyrics are turned into time-synced LRC using the lightweight [tinyasr](https://github.com/dkaraush/tinyasr) model (English + Persian). The audio is decoded to PCM, transcribed on the device, and matched back onto the original text line-by-line — the original wording is preserved verbatim and only timestamps are added. Tracks with no lyrics at all can get a draft generated from the audio instead. The model is downloaded from inside the app (verified size + SHA-256) and never leaves the device. Available on both Android and desktop — see [LYRICS_SYNC.md](LYRICS_SYNC.md).

## Home, Playlists & Online Discovery

- **Home**: 2-column Quick Picks grid, time-of-day Right Now card, jump-back shelves (Recent, New, On Repeat), daily mixes, mood chips, Release Radar, and optional Favorite Songs and Playlists shelves. Every section can be hidden, collapsed, or expanded, with undo and a reset-to-defaults option.
- **In-player context**: Peek at **Up Next**, open **About Artist & Audio Specs**, or delete the playing track directly from the player menu *(Android)*.
- **Playlists & Library**: Inline search inside any playlist, favorite/pinned playlists with a heart badge, swipe right on any track to play next, multi-select actions, per-tab sort and filter memory, folder blacklist or whitelist, minimum track duration filter, and Private Session.
- **Release Radar & Artist Online tab**: Follow artists (from any artist page or the Home radar picker) to track genuinely recent releases with verified dates via iTunes + Deezer, dismiss unwanted items, automatically hide tracks you already own, and browse an artist's merged online catalog across Deezer, Radio Javan, and Saavn.
- **Cover Detail Sheets**: Tap any result cover in Downloads or Release Radar for full release details, audio preview, sharing, or download.

## Downloads

- Search and download single tracks, albums, or playlists from **Radio Javan**, **Deezer**, **Saavn**, **iTunes**, **YouTube**, **SoundCloud**, and **Bandcamp**.
- **Personalized discovery feed**: Before you search, the Download screen shows a **For You** shelf ranked from the artists you actually listen to (your library + listening history, searched on iTunes and Deezer) and a **Top Charts** shelf. Tracks you already own are filtered out.
- **Spotify playlist import**: Paste a public Spotify playlist or album link — no login needed — review the track list, select what's missing, and batch-download into an automatically created local playlist.
- **In-app web browser**: A "Search on Google" tool with quick chips (e.g. "Persian MP3", "MP3 320"). Direct audio files found on a page (`.mp3`, `.m4a`, `.flac`) are detected and queued as regular downloads.
- Automatic source routing based on live VPN status and measured latency, with clear, actionable errors: turn on/switch your VPN, import YouTube cookies, or update `yt-dlp` from Download settings.
- **Download history**: Status filter chips with counts (All / Active / Failed / Saved / Cancelled), grouped sections, retry-all for failed items, and clear-finished with confirmation.
- Saves files into `Music/LogaRhythm` (or a folder you choose) with automatic tags and artwork, detects existing tracks to skip duplicates, and supports AES-256-GCM encrypted `cookies.txt` for restricted YouTube videos *(Android)*.
- **Desktop downloader**: Same sources plus iTunes previews and direct web URLs, with an auto-managed `yt-dlp` binary; downloads land in `~/Music/LogaRhythm Downloads` with embedded tags and artwork.

## Tag Editor, Batch Fixer & Audio Trimmer

- Safe tag editor (title, artist, album, album artist, genre, year, track/disc, composer, **Mood/Vibe**, cover crop or online cover search) for MP3, FLAC, M4A, and OGG. Writes to a temporary file and verifies checksums before replacing the original. Available on desktop too, from the full player.
- **Library Tools** *(Android)*: Bulk Tag & Cover Fixer (cleans site/bitrate clutter from filenames and searches Deezer, iTunes, MusicBrainz, and Radio Javan step-by-step), Missing Tags list, Duplicate Finder (cleaned metadata, duration + file size, and decoded audio fingerprinting), and Hidden Songs manager.
- **Audio Trimmer & Ringtone Maker** *(Android)*: Cut any segment of a track and save it or set it directly as your ringtone.

## Listening Stats & Smart Mixes

Computed locally on your device (and merged across paired devices when sync is on):

- Top songs, artists, and albums for presets or custom date ranges, ranked by **play count** or **listening time (minutes)**, with shareable Listening Report cards.
- Built-in Smart Mixes: Daily Mixes, Artist Radio, Recently Added, Recently Played, Most Played, Forgotten Favorites, Songs Without Lyrics, Long Tracks, Downloaded, plus taste-driven mixes like **Picked For You**, **For Right Now**, **Hidden Gems**, **Unplayed & Fresh**, **Rediscover**, and **No-Skip Flow**.

### How the recommendation side works

I keep this part deliberately small. Everything that decides what you hear runs on the device with plain Kotlin: a multi-interest model (up to four taste areas, and never more than one area until there is enough history), completion- and skip-aware weighting, a freshness cooldown, and a session signal that is kept apart from your long-term taste. Small libraries are not split into fake clusters.

The same numbers feed Smart Mixes, the auto-extended queue and the discovery feed on the download screen. With no network, no bundle and no participation, they keep working exactly as before.

There is a collective layer, on by default, with one switch to turn it off: **Settings → Privacy → Help improve recommendations**. While it is on, the app sends anonymous play sessions (track metadata, how much actually played, whether it finished, why it ended, and where the play came from) under a random installation token, never your account, file paths or audio. The server keeps those rows for at most one year, and turning the switch off stops uploads, clears the local queue and asks the server to delete what is left. Recommendations from listeners with overlapping taste only nudge the local score; they never replace it.

## Optional AI Playlists

Off by default; nothing leaves your device unless you configure a provider and generate a mix.

- Supports **Google Gemini** and **OpenAI-compatible** APIs (**Settings → AI**).
- Sends only compact metadata (title, artist, genre, year — never file paths). API keys are encrypted on-device with Android KeyStore.

## Backup, Privacy, Feedback & Updates

- Export and restore playlists, favorites, listening history, and lyrics in one backup file (**Settings → Backup and playlists**), plus M3U import/export. Restore asks for confirmation first.
- **Privacy & Diagnostics**: Transparent first-run privacy sheet and **Settings → Privacy** switches for sanitized crash reports and optional anonymous weekly summaries, plus **Shake-to-Report**, **Settings → Suggestions**, a one-time random-ID install counter, and an in-app **Open-Source Licenses (GPL-3.0)** viewer.
- **Updates** *(Android)*: GitHub builds check GitHub Releases and verify APK host, package name, and signing certificate before installing. Myket builds (`-PdistributionChannel=myket`) strip `REQUEST_INSTALL_PACKAGES` and open Myket instead.

## Home Screen Widgets *(Android)*

| Widget | Size | Contents |
| :--- | :--- | :--- |
| Small | 2×2 | Cover art and play/pause |
| Strip | 4×1 | Compact title and playback buttons |
| Medium | 4×2 | Cover, progress bar, shuffle, prev, play, next, repeat |
| Large | 4×4 | Full controls plus Up Next queue |
| Player | 4×4 | Full-bleed cover art with track info and themed buttons |

## Desktop App *(Windows & Linux)*

Native Compose Multiplatform app sharing `shared-core` with Android — not Electron.

- **Screens**: Collapsible sidebar with Home, Library (Tracks / Albums / Artists / Folders / Playlists / Favorites), Smart Mixes, Stats, Downloads, Sync & Jam, and Settings, plus playlist shortcuts.
- **Players**: Bottom mini player, full-player overlay with lyrics/queue side panel, a resizable always-on-top **floating mini player**, and a separate **floating lyrics window**.
- **OS integration**: System tray icon with playback menu and close-to-tray, Windows taskbar thumbnail buttons (prev/play/next) with progress, native folder picker, and window size/position memory.
- **Keyboard shortcuts**: Space play/pause, Ctrl+←/→ track, Ctrl+↑/↓ volume, Ctrl+M mute, Ctrl+L full player, Ctrl+F library search, Ctrl+1…7 switch screens, Esc close.
- **Library**: Multi-folder scanning (MP3, FLAC, M4A, AAC, OGG, Opus, WAV), rescan, excluded folders, whitelist-only mode, per-track hiding, and a minimum-duration filter.
- **Data**: Stored locally in SQLite + `settings.json` under `%APPDATA%\LogaRhythm` (Windows) or `~/.local/share/LogaRhythm` (Linux). Default library is your `~/Music` folder.
- **Installers**: `.msi` / `.exe` for Windows (attached to GitHub Releases), `.deb` for Linux (build from source). macOS runs from source but has no packaged installer yet.

## Themes, Fonts & Tablets

- Dynamic colors extracted from the current album cover by default, plus 10 curated presets, Material You wallpaper colors *(Android)*, Pure Black OLED, custom accent color, custom background image with opacity slider *(Android)*, and corner roundness options. Desktop adds dark/light/system mode.
- Default **Vazirmatn** font, System Font, paired English + Persian typography presets, and custom `.ttf` / `.otf` import *(Android)*; 7 font pairings on desktop.
- Floating bottom bar on phones; Navigation Rail and two-pane Settings on tablets and foldables; full English and Persian (RTL) UI switchable in Settings on both platforms.
