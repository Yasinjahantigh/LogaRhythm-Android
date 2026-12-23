# Changelog

## 3.0.0 - 2026-12-23

### Downloads & Smart Discovery
- Added **open-web MP3 discovery** in `PersianWebMusicClient`: queries **Bing RSS** and **DuckDuckGo HTML** concurrently (Persian & English queries), filters/ranks music hosts, extracts direct 320/128 kbps MP3 links with cover art and cleaned titles, and normalizes Persian ZWNJ and Arabic `ي`/`ك` letters.
- Added cross-source track deduplication (`TrackResultMerger`), moved **JioSaavn** to last-resort fallback in `DownloadSourceRouter`, added `&media=music` + audiobook/chapter filtering in `ItunesClient`, and added origin `Referer` support in `DirectWebDownloader`.
- Added nested online artist discography browsing from `OnlineTrackDetailSheet`, dedicated `SoundCloudMetadataClient`, improved YouTube Slowed+Reverb lyrics matching with timestamp scaling, and automatic 1:1 square thumbnail cropping.
- Refreshed Download UI on Android and Desktop: larger square `For You` / `Popular` discovery cards with cover source badges, cleaner result card metadata hierarchy (`artist · duration · album`), VPN/Direct status pill, and pill segmented tabs.

### Home, Library & Stats
- Added Spotify-style **`This Is [Artist]`** and **`[Artist] Radio`** mixes (`ArtistMixGenerator`) on **Android and Desktop**.
- Added custom local playlist cover picker/cropper (`PlaylistCoverStore`) and **Bing Images** artist photo search fallback.
- Added Samsung Music-style **multi-select & bulk delete** across Library and detail screens.
- Overhauled the Library **Artists** tab with a clean list layout, 56dp avatars, inline filter bar, sorting chips, and a `2+ songs` declutter toggle.
- Added **lyrics search** across local `.lrc` files and online lyrics.
- Added detailed per-track play & completion stats (`TrackStatsSheet`) and fixed cross-device **stats deduplication** on Desktop when a phone is reinstalled.

### Settings, Inbox & Sync
- Rebuilt the Android **Settings hub** with a compact **Profile Hero Card** at the top, inline **Quick Controls** (Inbox, Theme, Language, Floating Lyrics), grouped sections, and color-coded category & sub-menu accents (`LocalSettingsAccentColor`).
- Added automatic first-open popup dialogs for unread admin **Inbox broadcasts**.
- Fixed reinstall/login cloud sync race condition on Android & Desktop: `lastAccountSyncAtMs` no longer advances before local library scanning finishes, ensuring favorites, playlists, and Mood/Vibe tags restore cleanly.
- Improved email login compatibility on client and worker (`LOWER(TRIM(email))` / `LOWER(TRIM(username))`).

### MiniPlayer & Nowruz Wrapped
- Hid MiniPlayer on Wrapped and Onboarding routes, fixed phantom playback on empty/idle queue restore, and fixed Play/Pause circle & icon centering inside the circular progress ring on both Android and Desktop.
- Fixed Nowruz Wrapped page 10 top-album track playback, added `MIN_COMMUNITY_LISTENERS = 25` threshold on community stats, and gated all Wrapped entry points (Home, Account/Settings, Android Stats, Desktop Stats) with `JalaliDate.isSeasonalBannerWindow(...)` (`20 Esfand – 15 Farvardin` / `Dec 15 – Jan 15`).

### Desktop Polish
- Decluttered Desktop sidebar into Primary / Utilities / pinned bottom Settings groups, and reorganized Desktop Settings into 5 clean tabs (`Account`, `Appearance`, `Playback`, `Library`, `Sync & About`).
- Added Windows in-app updater checking GitHub releases with download progress and installer launch.

### Admin Studio & Backend
- Rebuilt `/admin` as an Obsidian Studio bilingual (فارسی RTL / English LTR) panel with Jalali (default) and Gregorian calendars, Telegram 2FA login (with optional `ADMIN_RECOVERY_CODE` fallback), CSRF-protected sessions, active session management, and strict CSP/noindex headers.
- Replaced per-crash Telegram spam with D1 crash grouping (fingerprint dedup + regression detection), bulk deletion (`fixed`, `ignored`, `all`), Shake bug reports & suggestions triage, worker 5xx error logs, configurable Telegram notification toggles, and a daily digest cron.
- Added a full Lyrics Studio: user contributions now enter a moderation queue first (with LCS diff, LRC timestamp shifting/sorting/validation, approve & lock, and an off-by-default `lyrics_auto_approve` toggle), plus user lyric requests (`POST /lyrics/request`), missing-lyrics Gap Radar, and machine pipeline endpoints.
- Weekly listening data is now kept permanently for Nowruz Wrapped (`GET /wrapped/community`), with redacted NDJSON/CSV exports and `tools/admin-backup.py` for incremental local SQLite backups.

### Nowruz Wrapped & Lyrics Requests
- Added local, offline-first **Nowruz / Yearly Wrapped** animated stories on Android and desktop (works for every listener without opt-in consent), with first-open Jalali/Gregorian and language chooser, 12 motion-crafted chapters, optional isolated soundtrack on Android, and shareable summary posters.
- Added a **Request lyrics for this song** action in the lyrics empty state on Android and desktop.

### Lyrics
- **Web-provider synced lyrics take priority.** Confidently synced lyrics from web providers now outrank community lyrics, including synced community entries. Community lyrics are still queried in parallel and are used as a fallback when providers have no synced match or fail; the candidate list shows provider synced entries before community entries.
- **More of your work is shared.** Manual, clipboard, imported, candidate-selected, on-device transcribed, and locally aligned lyrics are contributed anonymously when Community Lyrics Sharing is enabled, so a sync done by one listener helps everyone else. The worker keeps the best entry (synced over plain, never a shorter downgrade) and mirrors the exact winning copy to both D1 and KV.
- The worker now detects synced lyrics from real LRC timestamps instead of trusting the client flag, and community metadata that does not match the requested song/duration is rejected.
- Desktop now contributes lyrics chosen or generated on-device and includes community entries in "find others" searches. Android candidate selection now contributes too.
- **On-device sync accuracy:** timing guidance is now only a tie-breaker instead of forcing lyrics onto a uniform timeline, low-confidence word matches keep their real position, and unmatched lines use the measured line stride instead of stretching to the song end over instrumental outros. Fixed `AntiAliasedStreamingResampler` floating-point drift using exact integer output indexing so timestamps stay aligned on long tracks.
- **Approximate sync instead of a dead end:** when TinyASR mishears too many words, lines without a lexical match are placed from the transcript's vocal-activity timeline (skipping instrumental gaps), Persian homophone spellings match phonetically, and usable low-confidence alignments are saved as approximate with a note pointing to tap-to-sync or the LRC editor. Section headers and website metadata are stripped from synced output, and repeated choruses reuse the timing of the recognised occurrence.

### Library
- The Library empty state and **Settings → Library** now show the supported audio formats (MP3, M4A, AAC, FLAC, WAV, OGG, Opus), on Android and desktop.

### Recommendations
- Android and desktop now share one listening model (`PlaySession`): it counts only the time you actually listened (pauses and buffering don't count), marks a track finished when you reach the end, and remembers why it stopped and where the play started. Your existing play/skip stats are untouched.
- The app learns up to four sides of your taste from what you finish and skip — just one until there's enough history — and uses them for Smart Mixes, the self-extending queue and the download discovery feed.
- A shared layer (on by default, one switch in **Settings → Privacy → Help improve recommendations**) sends anonymous sessions under a random install token — no audio, no file paths — kept on the server for at most a year. Turning it off clears the local queue and deletes the server rows. Listeners with similar taste only nudge your local score, never replace it.
- Desktop gets the same tracking, the same opt-in switch, an outbox and cohort-aware Smart Mixes.

### Open With & Tracker Modules
- Opening a file from another app now shows a small dialog — play it now, or keep a copy in `Music/LogaRhythm` — instead of bringing the whole library to the front; multi-file shares and Android 9-and-below imports are handled, and files already in the media index keep their `local:` id so playback, stats and sync treat them like any other track
- Desktop registers itself in the Windows "Open with" menu for audio and tracker extensions (per-user, without taking over the default player) and shows the same play/import dialog, with a one-click copy into `Music/LogaRhythm`
- Tracker modules (MOD, XM, S3M, IT, MPTM and the rest of the demoscene family) are indexed in the library — cover, title and real duration come from a cheap header parse — and their audio is rendered to a cached WAV on first play, on Media3's loading thread, so nothing blocks the UI and no large files are generated up front

### Desktop App (Windows & Linux)
- New native desktop player built with Compose Multiplatform, sharing a new `shared-core` module with Android (lyrics engine, tag writers, sync client, download routing, smart mixes)
- Plays MP3, FLAC, M4A, AAC, OGG, Opus, and WAV with crossfade, 0.5–2.0× speed, sleep timer, and a waveform seek bar
- Sidebar navigation (Home, Library, Smart Mixes, Stats, Downloads, Sync & Jam, Settings), full player with lyrics/queue panel, full-screen Ambient Lyrics mode, and a tag editor
- Floating always-on-top mini player and a separate floating lyrics window, system tray controls, keyboard shortcuts, and Windows taskbar media buttons with progress
- Built-in downloader (Radio Javan, Deezer, Saavn, iTunes previews, YouTube/SoundCloud/Bandcamp via auto-managed `yt-dlp`, direct URLs) with automatic tags and artwork
- Full English and Persian (RTL) UI, 10 theme presets, album-art dynamic colors, OLED black, and 7 font pairings
- Windows `.msi`/`.exe` installers attached to GitHub Releases; Linux `.deb` via `:desktop:packageDeb`

### Devices, Sync & Live Jam
- Pair up to 6 devices (Android + desktop) into a sync room with a QR code or 8-character code — no account, no audio files uploaded, metadata only
- New **Devices** tab on Android and **Sync & Jam** screen on desktop: listening state, remote control, and **Continue Here** playback handoff at the exact position
- **Live Jam**: synchronized group listening with server-clock drift correction, shared DJ control, and a cover + synced-lyrics fallback with one-tap download for listeners missing the track
- Library comparison with bulk download of missing tracks from iTunes/Deezer, peer playlist import, auto-synced Liked Songs, and merged cross-device listening stats
- Optional passwordless cloud account with a recovery code (`LG-XXXX-XXXX-XXXX`) that delta-syncs playlists, favorites, stats, and Mood/Vibe tags across devices
- Sync engine overhaul: streaming JSON uploads for large libraries, multi-artist track matching, and non-destructive Mood/Vibe tag merges (newer edit wins)
- Per-category sync toggles, custom self-hosted server URL, and room data wiped when the last device leaves

### Lyrics
- Faster, smarter lookup: providers raced in parallel, first confident synced match wins, wrong-duration lyrics rejected, failing sources temporarily skipped (shared engine on Android and desktop)
- Zero-regex LRC fast path plus enhanced word-level karaoke timing that survives parse/export round-trips
- **Community lyrics**: anonymous crowdsourced lyrics pool with opt-out contribution when the usual providers come up empty
- **Floating lyrics** on Android: edge orb with controls and a frameless synced-lyrics overlay over other apps
- **Story Clip export** on Android: selected lyric lines become a real MP4 (9:16 or 1:1, 720p, 24 fps, H.264 + AAC of the actual song) with three themes, animated lines, and gallery save or direct share

### Downloads & Discovery
- Personalized **For You** feed on the Download screen ranked from your own library artists and listening history (iTunes + Deezer), plus a Top Charts shelf; owned tracks filtered out
- **Spotify playlist import**: paste a public playlist/album link (no login), pick missing tracks, batch-download into a matching local playlist
- In-app web music browser with quick search chips; direct audio files on a page are detected and queued as downloads
- Clearer download errors (VPN switch, YouTube bot-check/cookies, yt-dlp update) and a no-VPN banner; download history regrouped with status filter chips and retry-all
- Removed the MusicMan source entirely; iTunes takes its place in the source filter

### Player, Home & Library
- **Song Moments**: pin notes and photos to a timestamp inside a song and see them again when playback reaches that moment
- Smart sleep timer option: gentle 60-second fade-out, shake near the end to add 10 minutes
- New smart mixes: Unplayed & Fresh, Rediscover, and No-Skip Flow
- Optional Favorite Songs and Playlists shelves on Home with per-section hide/collapse, undo, and reset-to-defaults; follow-artist picker directly in the Home Release Radar section
- Mood/Vibe tag fields in the tag editor
- Confirmation dialogs for destructive actions (clear queue, clear finished downloads, restore backup, reset appearance, and more)

### Backend
- The Cloudflare Worker now also hosts sync rooms (Durable Objects), accounts and community lyrics (D1), Spotify playlist extraction, and a password-protected admin web UI at `/admin` for logs and stats

## 2.2.5 - 2026-11-26

### Player UI/UX & Interface Customization
- **Refined Full Player Layout**: Moved **Up Next** cleanly into the player header (tappable to open the queue), turned the artist row into a clear tappable button with an artist avatar/person icon that opens **About Artist**, and unified player quick actions into a single 4-button Material 3 dock (`Lyrics · Timer · Speed · Queue`)
- **Fixed Dynamic Artwork Colors & Bitrate Display**: Tuned `generateDynamicSchemeFromSeed` so warm/gold album covers no longer shift toward olive/muddy green, and fixed `AudioFormatReader` reporting `320000 kbps` instead of `320 kbps`
- **Settings → Interface & Sections**: Added 15 individual toggles (all enabled by default) to hide or show optional UI elements across the Player (next track in header, artist button, format/quality badge, seek ±10s buttons, waveform vs. Material 3 slider, shuffle, repeat, quick-action dock, output button, favorite button), Home (Quick Picks, Greeting, Daily Mixes, Mood Mixes), and Lyrics (translation toggle)

### Features & Bug Fixes
- **Add Songs Inside Playlists**: Added a `+` button in the Playlist Detail header, an empty-state CTA, and a searchable multi-select sheet to add songs directly while browsing a playlist
- **Instrumental Silence Threshold**: Updated instrumental/silence animation detection so it only triggers during breaks strictly longer than 4 seconds (`> 4s`) across intro, between-line gaps, and outro
- **Internet Artist Photo Search**: Added direct internet photo lookup (Bing Web Images, Wikipedia `fa`/`en`, Wikimedia Commons) for artist avatars without requiring a VPN
- **Share Card Studio Fonts & Controls**: Fixed bundled/selected fonts missing when rendering lyric cards and listening reports (`resolveAppTypefacePair`), and added font chips and text alignment controls
- **Downloader Reliability & Logging**: Fixed YouTube/SoundCloud channel/label uploader verification, MusicMan fallback URLs & ID cleanup, and unified `yt-dlp`/direct fallback recovery with detailed diagnostic logging
- **Duplicate Finder & Home Quick Picks**: Upgraded Duplicate Finder with decoded PCM audio fingerprinting alongside metadata matching, and added a minimize/expand toggle for Home Quick Picks
- **Diagnostics & Bug Reporting**: Added rolling in-app logs, diagnostic context tracking, and sanitized bug/crash snapshots for Shake-to-Report and Settings feedback

## 2.2.0 - 2026-11-25

### Security, Licensing & Store Compliance
- Unified project license under **GNU GPL-3.0** (`LICENSE`, `NOTICE`, `THIRD_PARTY_NOTICES`) with bundled license text and an in-app Open-Source Licenses viewer
- Removed TLS certificate bypasses, enforced HTTPS in `network_security_config`, encrypted YouTube `cookies.txt` via Android KeyStore (AES-256-GCM) with `0600` temp cleanup, and added host + package + signing-certificate verification for self-updates
- Added `-PdistributionChannel=myket` release build support: strips `REQUEST_INSTALL_PACKAGES` from the merged manifest and routes updates to Myket while keeping GitHub self-update for GitHub builds

### Privacy, Feedback & Backend
- Replaced the 24-hour device-info install ping with a true one-time minimal install record (`installId`, version, channel)
- Added a transparent first-run Privacy Consent sheet, **Settings → Privacy** controls, sanitized crash reporting, **Shake-to-Report**, **Settings → Suggestions**, and optional anonymous weekly listening stats backed by Cloudflare Worker + Telegram bot alerts

### Bug Fixes & Stability
- Fixed mini-player disappearance after launching playback from home screen widgets by hydrating live `MediaController` queue/metadata on attach and resetting dismissed state
- Fixed Audio Output picker applying routes directly via `MediaRouter2` / `ExoPlayer.setPreferredAudioDevice` and updating the player icon immediately
- Fixed AI Playlist generation failures on Gemini 2.5 thinking responses and OpenAI reasoning models, plus provider switching and clear server error surfacing
- Fixed `yt-dlp` runtime update vs. concurrent download race conditions, MusicMan/RadioJavan/Saavn `0..100%` download progress scaling, HTTP download cancellation, and Android 8–15 foreground service/Samsung & Xiaomi compatibility
- Fixed Release Radar dates by querying iTunes Artist Lookup + Deezer Artist Albums with strict recency filtering instead of relying on inaccurate source dates

### New Features & Spotify-Inspired UX
- Added Spotify-style 2-column **Quick Picks** on Home, **Up Next** & **About Artist / Audio Specs** inside the player, and direct **Delete from device** in the player 3-dot menu
- Added inline **Playlist Search** and **Favorite/Pinned Playlists** with heart indicator
- Added **Cover Detail Sheets** and automatic **Hide Owned Tracks** filtering across Downloads and Release Radar
- Added free **Bilingual Lyrics Translation** (no API key required, locally cached) and subtle **Instrumental Silence** animations

## 2.1.0 - 2026-11-18

### Playback & Vinyl
- Endless playback: queues automatically keep going with similar songs from your library instead of stopping after a few tracks
- Vinyl mode now supports horizontal swipes to switch tracks with a calm sleeve-unboxing animation, plus holding or dragging the grooves to spin and scrub
- Removed the square shadow outline behind playing album artwork

### Home, Navigation & Settings
- Brought back the animated floating bottom navigation bar and made transitions lighter across the app
- Cleaned up the Home screen: removed the 15/30/60 min session buttons, scaled down the Shuffle button, and placed Download and New Playlist near the top
- Split Settings into clear pages and added a two-pane layout for tablets
- Updated the Feature Guide so every item matches real features in the app

### Release Radar, Artist Online & Tag Fixer
- Rebuilt Release Radar with artist filter chips, release dates on every card, a dismiss button (`×`) for tracks you don't want, and iTunes fallback
- Added an Online tab on every artist page to preview and download tracks directly (songs already on your phone show cleanly without a download button and play locally)
- Artist photos now load automatically online and can be edited from your gallery or online search if a match is wrong
- Added a one-tap Tag & Cover Fixer shortcut in the Library header, with step-by-step filename cleanup and metadata/cover matching from Deezer, iTunes, MusicBrainz, RadioJavan, and MusicMan
- Fixed a crash when picking an online cover in the Tag Editor and saving the crop
- Added helpful VPN notices in online sections for restricted networks

### Share Cards, Lyrics & Stats
- Added live previews and customization (theme, colors, aspect ratio, text size) when sharing songs, lyrics, or listening reports
- Fixed overlapping Persian/English lines on lyric cards, added a Share button to the Lyrics top bar, and kept selected lines from resetting while the song plays
- Listening Stats can now rank top tracks, artists, and albums by either **play count** or **listening time (minutes)** (and Listening Report cards reflect your choice)

### Theme & Fonts
- Album Art dynamic colors are now the default theme
- Vazirmatn remains the default font, with System Font, paired English + Persian font options, and custom `.ttf`/`.otf` font import

## 2.0.0 - 2026-11-16

### Release Radar & Followed Artists
- Follow artists from any artist page and receive notifications when new tracks or albums drop (powered by MusicMan, Cloudflare Worker `/releases` edge relay with iTunes + Deezer fallback, and old-catalog date filtering)
- Manual refresh button with VPN hint when blocked, plus a dedicated Release Radar section on Home

### Pro Audio DSP & Player
- Stereo Balance, Mono downmix, per-device Auto-EQ profiles, Pitch shift, Slowed + Reverb preset, and A–B Loop
- Car Mode with high-contrast portrait and two-column landscape layouts
- Double-tap left/right artwork to seek ±10s, and vinyl turntable angle preservation on pause
- Audio Trimmer & Ringtone Maker in the track menu

### Reports, Lyrics & Tag Fixer
- Custom date-range Listening Reports with in-app 9:16 Story Card PNG preview before sharing
- Lyric Card 9:16 quote sharing and a line-by-line LRC timestamp editor
- Batch Tag & Cover Fixer combining fast algorithmic cleanup/matching with optional AI refinement

### Downloader, Library & Customization
- MusicMan auto-crawling for uncached tracks, playlist/album batch downloads, quality & folder picker, and faster search/downloads
- Multiple saved queues, Private Session mode, Folder Whitelist mode, custom app fonts (Vazirmatn, Sans, Serif, Mono), and a Power Features Guide in Home & Settings
- Support / Donate links (Daramet & GRAM/TON) in Settings → About

## 1.8.0 - 2026-10-29

### Player
- The next cover always waits on the right: swipe left to advance and right to go back, in English and Persian alike, and the mini player uses the same rule. The direction setting is gone
- Shuffle keeps the songs that already played in place and reshuffles only what is still upcoming

### Queue
- Played songs are read-only: no drag handle and no swipe-to-delete, because their order is history
- The drag handle is a clear grip icon instead of something that looked like a delete button
- The drop line now appears exactly where the row will land when dragging down

### Widgets
- The 4×2 widget fits again instead of clipping its buttons, and shows shuffle and repeat next to previous, play and next

### Updates
- In-app update check against GitHub releases, with an ABI-matched APK download, progress and the system installer
- The automatic check runs at startup and is on by default; **Settings → About** can switch it off
- Anonymous first-launch install record (random install id, app version, device model and Android version), so installs from Telegram count too. It is sent once per install; app updates never count again
- Settings → About shows the installed version, the latest release and its download count

## 1.7.0 - 2026-10-29

### Widgets
- The single widget is replaced by five: Small (2×2), Strip (4×1), Medium (4×2), Large (4×4 with an up-next queue) and Player (4×4 with full-bleed artwork)
- Widget state now comes from the live player, so buttons and playing state stay in sync

### Download
- New source: MusicMan, with a source filter (All, MusicMan, YouTube, SoundCloud) that is remembered
- Download a whole album from a search result, with duplicate detection and one summary notification
- Better metadata merging from Deezer, iTunes and MusicBrainz

### Playback and queue
- Shuffle can be toggled without interrupting the current song, and its state survives restarts
- Queue edits stay in sync with the original order, so songs added while shuffled are not lost
- Swipe the cover to preview the next or previous track before changing it
- Swipe a song row to play it next
- The speed dialog shows one consistent value

### Library and tags
- Albums with the same name are separated by album artist
- New "Fix names" tool: review before/after corrections and apply them per track
- Find cover art online from the tag editor
- Auto-fill tags from online metadata
- More robust M4A tag editing (64-bit boxes, QuickTime metadata, `moov` at the end, fragmented files)
- Sort order is remembered per tab, even if the app is killed right after changing it

### Lyrics
- Genius works again (it no longer accepts the old page size)
- If Genius is blocked, lyrics come from lyrics.ovh and are labeled as a fallback

### AI
- Magic playlist banner on the Home screen
- Regenerate a daily mix: current songs stay and the AI adds new ones
- Smaller requests: a limited sample of song metadata is sent, and album names and file paths never are
