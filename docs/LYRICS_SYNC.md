# On-Device Lyrics Sync (tinyasr)

LogaRhythm can turn **plain (untimed) lyrics** into **time-synced LRC** entirely on the
device, and it can also **generate lyrics from scratch** for tracks that have none.

Everything runs locally: the audio never leaves the phone or desktop, and the ASR model
is downloaded by the user from inside the app.

---

## How it works

```
track file ──► PCM extraction ──► tinyasr ASR ──► timed transcript
                                                       │
 plain lyric text ──► tokenizer ──► similarity match ───┴──► timed LRC
```

1. **PCM extraction** — `AndroidPcmExtractor` (MediaCodec) on Android, `DesktopPcmExtractor`
   (Java Sound SPI) on desktop. Both decode the file to mono 16 kHz `FloatArray` PCM.
2. **ASR** — the [tinyasr](https://github.com/dkaraush/tinyasr) `en-fa` model transcribes the
   audio into segments with `start`/`end` timestamps in **seconds**.
3. **Alignment** — `LyricsAligner` tokenizes the original lyrics and the ASR transcript,
   scores candidate line matches (`Similarity`), and assigns a start/end time to each
   original line. The original text is preserved **verbatim**; only timestamps are added.
4. **Output** — `SyncedLyricsResult.toLrc()` produces the LRC text that is stored in the
   lyrics database with source `tinyasr_sync`.

### Fallback: no lyrics at all

When a track has no lyrics, `LyricsSyncService.draftFromAudio()` builds a `LyricsDraft`
directly from the ASR transcript (segments split on silence gaps of 600 ms by default).
The draft is stored with source `tinyasr_generated` and can later be corrected by hand
and re-aligned with `LyricsSyncService.reAlign()` (no audio decode required).

---

## Supported languages

The pinned `en-fa` model handles **English** and **Persian**. The language hint is
passed to tinyasr as `langs`; unknown languages fall back to auto-detection across
both supported languages.

---

## Model download (in-app)

The model is **not** bundled with the app. The user downloads it from the app:

* **Android** — *Settings → Lyrics Sync → Download model*
* **Desktop** — *Settings → Lyrics Sync → Download model*

The downloader fetches the pinned assets over HTTPS, verifies the **size and SHA-256**
of every file, writes to a `.part` file, and only then moves it into place. A failed
download cleans up its partial file.

| Asset | Size | Purpose |
| :--- | ---: | :--- |
| `en-fa.tzf.gz` | 30,111,631 bytes | int4 ASR recognizer (English + Persian) |
| `silero_vad.onnx.gz` | 1,936,861 bytes | Silero VAD v5/v6 voice activity detection |

The archive is gunzipped in memory at load time (`RawTinyAsrModels.uncompress`), because
`tinyasr_load()` expects **raw, uncompressed** model bytes.

Models are stored per-platform:

* Android — app-private storage (`filesDir/tinyasr`)
* Desktop — `<data dir>/tinyasr`

---

## Building the native library

> The native archive is **not** committed to this repository and **cannot** be built in
> environments without an Android NDK, CMake, or a Rust toolchain. When it is missing,
> the app still builds and runs — the lyrics-sync actions simply report that the native
> engine is unavailable instead of pretending to work.

### 1. Build tinyasr with the C API

```bash
git clone https://github.com/dkaraush/tinyasr.git
cd tinyasr
git checkout 525b2b7746dc7d08d89227741956cae111c31232
cargo build --release --features c-api
```

This produces `target/release/libtinyasr.a` (or `libtinyasr.so` / `tinyasr.dll` on other
platforms) plus the public header `include/tinyasr.h`.

### 2. Android (static library → JNI)

Stage the prebuilt files:

```
app/src/main/tinyasr-prebuilt/
├── include/tinyasr.h
└── lib/libtinyasr.a
```

Then build with the native target enabled:

```bash
./gradlew :app:assembleDebug -Ptinyasr.native=true
```

The flag is only needed when the prebuilt directory is missing or laid out differently
from the canonical `lib/libtinyasr.a` path — Gradle auto-detects the canonical layout.
Without the archive (or the flag) the `externalNativeBuild` block is skipped entirely
and the Kotlin layer reports `NativeEngineUnavailableException`.

Requirements: **Android NDK** + **CMake 3.18.1+** installed via the SDK Manager, and a
Rust toolchain on the build machine.

The JNI bridge lives in `app/src/main/cpp/tinyasr_jni.cpp` and is written against the
tinyasr **v8** C API (`tinyasr_load`, `tinyasr_file_new`, `tinyasr_file_next`, …).

### 3. Desktop (shared library → JNA)

The desktop app loads the shared library at runtime with JNA
(`desktop/src/main/kotlin/.../data/audio/DesktopTinyAsrBinding.kt`).

| Platform | Expected file | Location |
| :--- | :--- | :--- |
| Windows | `tinyasr.dll` | next to the app executable, or on `PATH` |
| Linux | `libtinyasr.so` | next to the app executable, or on `LD_LIBRARY_PATH` |
| macOS | `libtinyasr.dylib` | next to the app executable, or on `DYLD_LIBRARY_PATH` |

Copy the built library to the matching name and run the desktop app — no Gradle flag is
needed. If the library cannot be loaded, the desktop settings card shows a warning and
the sync actions are disabled.

---

## Using the feature

### Android

Open the **Lyrics** tab of a track and tap the **⋮** menu next to the track title:

* **Sync lyrics on-device** — aligns the existing plain lyrics.
* **Generate lyrics from audio** — creates a new draft when the track has no lyrics.

A progress banner appears while the audio is decoded and transcribed, and a toast
confirms the result.

### Desktop

In the full player's **Lyrics** panel (right side), two buttons are available:

* **Sync Lyrics On-Device**
* **Generate Lyrics From Audio**

The same progress indicator and result messages appear next to them.

---

## Architecture

| Layer | Module | Contents |
| :--- | :--- | :--- |
| Core | `shared-core` | `TinyAsrEngine`, `SpeechTimingEngine`, `LyricsAligner`, `LyricsSyncService`, `LyricsSyncManager`, `ModelDownloader`, `TinyAsrModelStore`, `PcmExtractor`, `TinyAsrSegmentParser` |
| Android | `app` | `AndroidPcmExtractor` (MediaCodec), `AndroidTinyAsrBinding` (JNI), `LyricsSyncModule` (Hilt), `LyricsViewModel` / `LyricsView` |
| Desktop | `desktop` | `DesktopPcmExtractor` (Java Sound SPI), `DesktopTinyAsrBinding` (JNA), `DesktopAppContainer` (DI), `DesktopLyricsSyncController`, `DesktopLyricsSyncRow` |

`shared-core` is a pure Kotlin/JVM module — it cannot reference `android.*`, so every
platform-specific type lives in the `app` or `desktop` module.

The public seam consumed by both UIs is `LyricsSyncManager`
(`syncExistingLyrics`, `generateLyricsFromAudio`, `reAlignDraft`, `downloadModel`,
`isModelAvailable`, `isNativeEngineAvailable`).

---

## Troubleshooting

| Symptom | Cause | Fix |
| :--- | :--- | :--- |
| "Native engine unavailable" (Android) | `libtinyasr.a` was not staged | Build and stage the archive, then rebuild with `-Ptinyasr.native=true` |
| "Native engine unavailable" (desktop) | The shared library is not on the library search path | Copy `tinyasr.dll` / `libtinyasr.so` next to the executable |
| Model download fails | Network blocked, or the host is not reachable | Retry from *Settings → Lyrics Sync*; partial files are cleaned automatically |
| Lyrics align poorly | Noisy audio, heavy instrumentation, or a wrong language hint | Use the editor to nudge timestamps, or re-run with the other language hint |
| Sync reports "no text" | The track has no plain lyrics stored | Use **Generate lyrics from audio** instead |

---

## License

tinyasr is licensed under **GPL-3.0**, the same license as LogaRhythm. See
[`THIRD_PARTY_NOTICES`](../THIRD_PARTY_NOTICES) for the full attribution.
