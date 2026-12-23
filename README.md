<div align="center">

<img src="docs/icon.svg" width="96" height="96" alt="LogaRhythm Logo" />

# LogaRhythm

An offline-first music player for Android, Windows, and Linux — for people who keep their own audio files.  
No ads, no accounts required, no paywalls, and no behavioral tracking.

<a href="https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/latest"><img alt="Download APK" src="https://img.shields.io/badge/Download-APK-2ea44f?logo=android&logoColor=white" /></a>
<a href="https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/latest"><img alt="Desktop" src="https://img.shields.io/badge/Desktop-Windows%20%7C%20Linux-0078D6?logo=windows&logoColor=white" /></a>
<a href="https://github.com/Yasinjahantigh/LogaRhythm-Android/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/Yasinjahantigh/LogaRhythm-Android/total?label=downloads&color=2ea44f" /></a>
<a href="https://logarhythm-installs.yasinjahantigh.workers.dev/stats"><img alt="Installs" src="https://img.shields.io/endpoint?url=https%3A%2F%2Flogarhythm-installs.yasinjahantigh.workers.dev%2Fbadge" /></a>
<a href="https://t.me/LogaRhythmApp"><img alt="Telegram" src="https://img.shields.io/badge/Telegram-@LogaRhythmApp-2CA5E0?logo=telegram&logoColor=white" /></a>
<img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" />
<img alt="License: GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" />

English · [فارسی](README.fa.md) · [All Features](docs/FEATURES.md)

</div>

---

<p align="center">
  <img src="docs/screenshots/01_home_screen.png" width="31%" alt="Home Screen" />
  <img src="docs/screenshots/showcase.gif" width="31%" alt="LogaRhythm App Tour" />
  <img src="docs/screenshots/04_karaoke_synced_lyrics.png" width="31%" alt="Time-Synced Lyrics" />
</p>
<p align="center">
  <img src="docs/screenshots/03_vinyl_scrubbing_mode.png" width="31%" alt="Vinyl Turntable Mode" />
  <img src="docs/screenshots/06_queue_drag_drop.png" width="31%" alt="Interactive 3-Section Queue" />
  <img src="docs/screenshots/07_share_card_studio.png" width="31%" alt="Story Clip & Share Card Studio" />
</p>
<p align="center">
  <img src="docs/screenshots/14_desktop_home.png" width="95%" alt="LogaRhythm Desktop (Windows & Linux)" />
</p>

<details>
<summary align="center"><b>More Screenshots</b></summary>
<br />
<p align="center">
  <img src="docs/screenshots/02_now_playing_player.png" width="31%" alt="Now Playing Player" />
  <img src="docs/screenshots/05_unified_artist_profile.png" width="31%" alt="Unified Artist Profile" />
  <img src="docs/screenshots/08_metadata_tag_fixer.png" width="31%" alt="Tag & Cover Studio" />
</p>
<p align="center">
  <img src="docs/screenshots/09_listening_insights.png" width="31%" alt="Listening Statistics" />
  <img src="docs/screenshots/11_home_made_for_you.png" width="31%" alt="Made for You & Daily Mixes" />
  <img src="docs/screenshots/12_release_radar.png" width="31%" alt="Release Radar & Moods" />
</p>
<p align="center">
  <img src="docs/screenshots/10_home_playlists.png" width="31%" alt="Playlists & Jump Back In" />
  <img src="docs/screenshots/13_settings_hub.png" width="31%" alt="Settings Hub" />
</p>
</details>

---

## About

I built LogaRhythm for listening to local MP3, FLAC, M4A, and OGG files without turning the app into a storefront or a heavy media manager. Everything you do with your local library stays on your device: playlists, queues, listening history, tags, and cached lyrics.

There is now a desktop version too. It shares the same core code with the Android app, so lyrics, smart mixes, downloads, and the tag engine behave the same on both. The two can also pair with each other: see what your other devices are playing, control them remotely, or listen together in perfect sync.

Online tools like music search, lyrics lookup, lyrics translation, Release Radar, device sync, and optional AI playlists only run when you use them.

## Main Features

### Devices, Sync & Live Jam
- **Pair your devices**: Create a sync room and join it with a QR code or an 8-character code — up to 6 devices, Android and desktop mixed. No account needed, and audio files never leave your devices; only metadata (track names, playlists, favorites, listening state) is exchanged.
- **Remote control & handoff**: Control a paired phone from your desktop (or the other way around), and use **Continue Here** to move the current song to this device at the exact same position.
- **Live Jam**: Listen together in real time. Position is corrected against the server clock so everyone stays in sync, any listener can take over DJ control, and if someone doesn't have the track, they get cover art + synced lyrics with a one-tap download to join in.
- **Library compare & merged stats**: See which songs your other device has that you don't (and download the missing ones from iTunes/Deezer), import each other's playlists, auto-sync Liked Songs, and get listening stats merged across devices.

### Playback & Queue
- **Vinyl mode & regular cover view**: Switch between album artwork and a turntable view where swiping slides the next record out of its sleeve, and holding or dragging the outer edge scrubs through the track.
- **Audio controls**: Crossfade, skip silence, ReplayGain (track/album + preamp), 5-band equalizer, bass boost, virtualizer, left/right balance, mono downmix, per-device Auto-EQ, speed & pitch controls, a **Slowed + Reverb** preset, A-B loop, and sleep timer (by minutes, track count, or end of track — with an optional gentle fade-out you can extend by shaking the phone).
- **Queue & Audio Output**: Split queue (**Played**, **Now Playing**, **Up Next**) with drag reordering, swipe-to-remove, saved queues, swipe-right on any track to play next, endless auto-queue from your library, and an in-player audio output device picker.
- **Extras**: Double-tap cover sides to seek ±10s, long-audio position memory (>20 min), Car Mode (portrait and landscape), **Song Moments** (pin notes and photos to a timestamp inside a song and get them back when you reach it), and 5 home screen widgets (`2x2`, `4x1`, `4x2`, `4x4` queue, `4x4` cover player).

### Desktop (Windows & Linux)
- Native Compose Multiplatform app — not Electron. Plays MP3, FLAC, M4A, AAC, OGG, Opus, and WAV, with crossfade, playback speed, sleep timer, and a waveform seek bar.
- Sidebar grouped into Primary, Utilities, and pinned Settings; full player with lyrics/queue panel, **Ambient Lyrics** full-screen mode, tag editor, and a 5-tab Settings screen.
- **Floating mini player** and a separate **floating lyrics window** that stay on top of other apps, system tray controls, keyboard shortcuts, Windows taskbar media buttons with progress, and an in-app Windows updater.
- Built-in downloader (Radio Javan, Deezer, iTunes, smart open-web MP3 discovery, YouTube/SoundCloud/Bandcamp via an auto-managed `yt-dlp`, JioSaavn fallback, plus direct URLs) with automatic tags and artwork.
- Full English and Persian (RTL) interface, 10 theme presets, album-art dynamic colors, OLED black, and 7 font pairings.

### Home, Playlists & Online Discovery
- **Home**: Quick Picks 2-column grid, Right Now greeting card, jump-back shelves, daily mixes, mood mixes, Spotify-style **`This Is [Artist]`** and **`[Artist] Radio`** mixes (Android & desktop), smart mixes like **Hidden Gems**, **Rediscover**, and **No-Skip Flow**, an optional Release Radar section with a follow-artist picker, and optional Favorite Songs and Playlists shelves. Every section can be hidden or collapsed.
- **Playlists & Library**: Custom local playlist covers with crop tool, Bing image search for artist photos, multi-select & bulk delete, searchable playlists, pinned favorites, folder exclude/whitelist, overhauled Artists list view, short-clip/system-audio filter, and Private Session.
- **Personalized discovery**: Before you even search, the Download screen shows a **For You** feed built from the artists you actually listen to (searched on iTunes and Deezer), plus a Popular shelf with large square cover cards. Tracks you already own are filtered out.

### Downloads
- Search and download tracks, albums, or playlists from iTunes, Deezer, Radio Javan, **open-web MP3 discovery** (Bing RSS + DuckDuckGo HTML for Persian & English queries with ZWNJ/`ي`/`ك` normalization), YouTube, SoundCloud, Bandcamp, and JioSaavn fallback — with deduplicated results, audiobook filtering, automatic latency/VPN routing, nested online artist browsing, and YouTube Slowed+Reverb matching.
- **Spotify playlist import**: Paste a public Spotify playlist or album link — no login — pick the tracks you're missing, and download them into a matching local playlist.
- **In-app web browser**: Find a song on the web without leaving the app; direct audio files on a page are detected and queued as downloads.
- Download history with status filters (Active / Failed / Saved / Cancelled), retry-all for failed items, `cookies.txt` support for YouTube, and cover detail sheets.

### Lyrics, Translation & Sharing
- **Lyrics**: Reads embedded tags and local `.lrc` files (including word-level karaoke timing), searches inside local and online lyrics, or fetches synced/plain lyrics from LRCLIB, Genius, NetEase, Kugou, lyrics.ovh, or a custom HTTPS endpoint. Providers are searched in parallel and the first confident match wins; lyrics with the wrong duration are rejected. Includes a line-by-line LRC timestamp editor and timing offset controls.
- **On-device lyrics sync**: Turns plain, untimed lyrics into time-synced LRC using the lightweight [tinyasr](https://github.com/dkaraush/tinyasr) model (English + Persian) — entirely on the device, no audio uploaded. The model is downloaded from inside the app, and tracks with no lyrics at all can get a draft generated from the audio. Works on both Android and desktop.
- **Community lyrics**: Optionally share your manually fixed lyrics anonymously so others can find them when the usual sources come up empty (on by default, can be turned off in Settings).
- **Free bilingual translation**: Translates lyrics line-by-line and caches them locally without needing an API key, plus a gentle ambient pulse during long instrumental breaks.
- **Floating lyrics** *(Android)*: A small edge orb with live synced lyrics over other apps, with position, size, and hide-when-paused options.
- **Story Clip video export** *(Android)*: Turn selected lyric lines into a real MP4 with the song's audio — 9:16 or 1:1, three themes, animated highlighted lines — saved to the gallery or shared directly.
- **Share Card Studio**: Export track info, selected lyric lines, or listening reports as `1:1`, `4:5`, or `9:16` cards with live theme, color, and font-size previews.

### Library Tools & Listening Stats
- **Tag Editor & Batch Fixer**: Edit tags for MP3, FLAC, M4A, and OGG safely via temporary verified writes (including Mood/Vibe tags), clean noisy filenames in bulk and match metadata/covers from Deezer, iTunes, MusicBrainz, and Radio Javan, find duplicate tracks (metadata + audio fingerprinting), or trim audio to make ringtones.
- **Offline Stats**: Top tracks, artists, and albums for any date range, ranked by play count or listening minutes — merged across paired devices if you use sync.

### Themes, Fonts, Backups & Account
- **Appearance**: Dynamic colors extracted from the playing album cover by default, plus 10 built-in presets, Material You, Pure Black OLED, custom accent/background wallpaper, and corner roundness options.
- **Typography & Languages**: Full English and Persian (RTL) interface, Vazirmatn default font, paired font presets, and custom `.ttf` / `.otf` font import. Adapted for phones, foldables, and tablets.
- **Backup & AI**: Single-file backup/restore (playlists, favorites, history, lyrics), M3U playlist import/export, and optional AI playlist generation (Gemini or any OpenAI-compatible API, off by default, key stored in Android KeyStore).
- **Optional cloud account**: Sign in with a username, optional email, and password (or recovery code) to keep playlists, favorites, listening stats, and Mood/Vibe tags in sync across reinstalls and devices. Redesigned Settings hub features a compact Profile Hero Card, Quick Controls, and color-coded sub-menus.

> See [docs/FEATURES.md](docs/FEATURES.md) for the complete breakdown.

## Installation

### Android

Requires **Android 8.0 (API 26)** or newer.

| Build | Best For | Download |
| :--- | :--- | :--- |
| **arm64-v8a** | Most modern Android phones | [Latest Release](https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/latest) |
| **armeabi-v7a** | Older 32-bit Android phones | [All Releases](https://github.com/Yasinjahantigh/LogaRhythm-Android/releases) |
| **Universal APK** | Any Android ABI (larger file) | [Latest Release](https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/latest) |

Direct APKs are also posted in the Telegram channel: [@LogaRhythmApp](https://t.me/LogaRhythmApp).

### Desktop

Windows installers (`.msi` and `.exe`) are attached to the [GitHub Releases](https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/latest) page. On Linux, build the `.deb` from source (below) or run the app directly with Gradle.

## Building from Source

Built with Kotlin, Jetpack Compose, Media3 ExoPlayer, Room, Hilt, and Glance on Android; Compose Multiplatform on desktop. Both share the `shared-core` module (lyrics engine, tag writers, sync client, download routing, smart mixes).

Requirements: JDK 17 or 21 for Android (SDK Platform 35, `minSdk = 26`, `targetSdk = 35`); JDK 21 for desktop (downloaded automatically by the Gradle toolchain resolver).

```bash
git clone https://github.com/Yasinjahantigh/LogaRhythm-Android.git
cd LogaRhythm-Android

# Android debug build
./gradlew :app:assembleDebug

# Android release build for Myket (strips REQUEST_INSTALL_PACKAGES and routes updates to Myket)
./gradlew :app:assembleRelease -PdistributionChannel=myket

# Run the desktop app
./gradlew :desktop:run

# Package desktop installers
./gradlew :desktop:packageMsi   # Windows
./gradlew :desktop:packageExe   # Windows
./gradlew :desktop:packageDeb   # Linux
```

On Windows, `Build-LogaRhythm.bat` runs the full release build script (`build-release.ps1`) in one go.

## Privacy & Security

- **Local library**: Your songs, playlists, tags, and listening history stay on your device.
- **Device sync**: Rooms are protected by a random secret, pairing codes expire after 10 minutes, and only capped metadata is exchanged — never audio files or file paths. Each sync category can be turned off individually, you can point the app at your own self-hosted server, and room data is wiped when the last device leaves. The optional cloud account stores a hashed recovery code, not a password.
- **Transport & credentials**: Network calls enforce HTTPS with standard system TLS verification. Optional YouTube `cookies.txt` files are encrypted with Android KeyStore (AES-256-GCM) and only decrypted to a `0600` temp file that is deleted immediately after use.
- **Verified self-updates** *(GitHub builds)*: Checks GitHub Releases periodically, and checks host, package ID, and signing certificate before opening the installer. Myket builds remove `REQUEST_INSTALL_PACKAGES` and open Myket instead.
- **One-time install counter & optional diagnostics**: On first launch, the app records a single random `installId`, version, and channel (`github` or `myket`) with no device/hardware IDs and no recurring pings. Crash reports (sanitized of tokens, cookies, and file paths) and anonymous weekly summaries are controlled via the first-run consent sheet and **Settings → Privacy**. **Shake-to-Report** and **Settings → Suggestions** only send data when you tap Send.

The backend is a single Cloudflare Worker (install stats, Release Radar relay, sync rooms, community lyrics, accounts) — see [server/install-counter](server/install-counter/README.md) if you want to self-host it.

## Support & License

If you find LogaRhythm useful, starring the repo helps a lot. Optional donations are available in **Settings → About** ([Daramet](https://daramet.com/yasinjahantigh) or TON).

LogaRhythm is free software licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE), [NOTICE](NOTICE), and [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES).