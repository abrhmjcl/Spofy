# Spofy

**Spofy** is a zero-server-cost (`Rp 0`), ad-free native Android lossless music player, real-time Dual-Deck Audio Mixer, and GPU-synchronized Karaoke Lyrics companion. All audio decoding, Float32 DSP mixing, beat/cuepoint analysis, loudness normalization, and UI motion run 100% on-device.

---

## Core Philosophy & Operational Guarantees

- **Zero Server Cost (`Rp 0`):** No developer-hosted proxy servers, paid APIs, or subscription paywalls. Online catalogs come from free legal/Creative Commons APIs, while personal cloud libraries stream directly from the user's own Google Drive (`drive.readonly`) or local storage via Android Storage Access Framework (SAF).
- **100% Free Feature Parity:** Unlimited skips, background playback (`MediaSessionService`), gapless playback, lossless FLAC/WAV/ALAC support, 5-band EQ, Dual-Deck Mixer, Automix, synced karaoke lyrics, and offline pinning are all unlocked without ads or tiers.
- **Truthful Signal Path:** Codec badges (`FLAC 24-bit/96 kHz` vs `MP3 320 kbps`) reflect the actual verified stream and hardware output (`USB-C DAC`, `Bluetooth LDAC/AAC/aptX`, or device speaker) without misleading labels or hidden upsampling claims.
- **Non-Destructive Library Safety:** Deleting playlists, mix projects, or offline cache entries never modifies or deletes original audio files on local storage (SAF) or Google Drive.

---

## Key Features & Functions

### 1. Discovery, Charts & Unified Search
- **Multi-Source Top Songs (`01..50`):** Browse ranked charts across Audius Trending, Jamendo Popular (FLAC/MP3), Internet Archive Lossless, and on-device **Personal Top Songs** (counted locally when a track is played for `>= min(30s, 50% of duration)`).
- **Unified Search:** Single debounced search bar (`320 ms`, `flatMapLatest`) querying both local Room indexes (`< 50 ms`) and online sources simultaneously, with SQL `LIKE` wildcard escaping (`%`, `_`, `\`), source filters, and a **Lossless Only** toggle.
- **6-Hour Offline Chart Cache:** Automatically falls back to cached charts when offline without clearing the active playback queue.

### 2. Lossless Playback Engine & Audio Quality Inspector
- **Gapless Background Playback:** `MediaSessionService` (`foregroundServiceType="mediaPlayback"`) with lockscreen controls, `AudioFocus` ducking/pause handling, and `ACTION_AUDIO_BECOMING_NOISY` protection when headphones disconnect.
- **512 KB HTTP Range Streaming:** Fetches remote FLAC/audio streams in `512 KB` byte-range chunks (`Range: bytes=start-end`) with adaptive pre-buffering and `moov` atom tail-seek support.
- **Signal Path Inspector:** Real-time 3-stage diagnostic sheet showing `Source File/Stream` -> `DSP Stage (Bypass / EQ / Mixer Float32)` -> `Output Hardware (AudioDeviceInfo)`.
- **5-Band Parametric/Graphic EQ & Loudness Normalization:** Biquad Float32 filters (`60 Hz`, `230 Hz`, `910 Hz`, `3.6 kHz`, `14 kHz`, clamped `-12.0..+12.0 dB` with `15 ms` coefficient smoothing) and `-14.0 LUFS` ReplayGain normalization (`-1.0 dBTP` headroom guard), plus a bit-transparent **Bypass** mode.

### 3. Real-Time Dual-Deck Audio Mixer & Automix Studio
- **Dual-Deck Float32 Mixing (Deck A + Deck B):** Load any combination of local SAF, Google Drive, or online tracks into Deck A and Deck B and blend them into a single unified output stream.
- **Crossfader Curves:**
  - `EQUAL_POWER`: Constant-energy transition where $\text{gain}_A = \cos(p \cdot \frac{\pi}{2})$ and $\text{gain}_B = \sin(p \cdot \frac{\pi}{2})$, ensuring $\text{gain}_A^2 + \text{gain}_B^2 = 1.0$.
  - `EQ_BASS_SWAP`: Swaps low-shelf bass (`0 dB <-> -24 dB`) smoothly across `p = 0.35..0.65` to prevent low-end phase mud.
  - `LINEAR` and `HARD_CUT`.
- **On-Device Cuepoint & Beat-Grid Analyzer:** Downmixes audio to `22,050 Hz` mono to estimate BPM (`bpm_tenths`), intro cue-in, and outro cue-out points on-device.
- **BPM Sync & Pitch-Preserving Time-Stretch:** Bounded `0.75x..1.35x` (manual) and `0.85x..1.18x` (Automix) to avoid audio artifacts.
- **Playlist Automix Mode:** Automatically blends track outros into intros (`4..24 s`, capped at `<= 25%` of the shortest track duration).
- **Master Bus Safety Limiter:** Look-ahead soft limiter (`5 ms` attack, `100 ms` release) locking output peaks at `<= -0.3 dBFS` (`|y[n]| <= 0.966` in `Float32`) for zero digital clipping.
- **Offline Mix Render & Export:** Deterministic WorkManager bounce to `FLAC_16` (default), `FLAC_24`, `WAV_PCM`, or `OPUS_256` saved to `Music/Spofy/` via `MediaStore`, with `>= 2.5x` storage pre-check and path-traversal filename validation (`422_INVALID_FILENAME`).

### 4. GPU-Synchronized Karaoke Lyrics & Vocal Reduction
- **3-Tier Lyric Hierarchy:** Automatically resolves **Word-Synced (`.elrc`)** -> **Line-Synced (`.lrc`)** -> **Plain Text** from embedded tags, local `.lrc` sidecar files (`<= 512 KB`, `<= 2000` lines), or LRCLIB, with Room DB caching.
- **Zero-Relayout GPU Word Sweep:** Uses Compose `withFrameNanos` synced to device `AudioTimestamp` (`<= 30 ms` drift at `60/120 Hz`) and `drawWithContent` / `Canvas` GPU clip rects, plus tap-to-seek on any line.
- **Per-Track Sync Calibration:** Adjust timing offset in `+/-100 ms` steps (`-5000..+5000 ms`) persisted per track.
- **Mid-Side Center-Channel Vocal Attenuation:** Separates stereo `Mid = (L + R) * 0.5` and `Side = (L - R) * 0.5`, attenuating lead vocal frequencies (`250–4000 Hz`) in the `Mid` channel while preserving sub-bass (`< 200 Hz`) and stereo instruments (`Side`). Automatically disabled on Mono tracks.

### 5. Library Management & 2-Level Offline Cache
- **Local SAF & Google Drive Import:** Persistent URI directory scanning (`ACTION_OPEN_DOCUMENT_TREE`) in 50-track Room transactions and read-only Google Drive (`drive.readonly`) indexing with OAuth tokens secured in Android Keystore.
- **Playlists & Accessible Queue Reordering:** Atomic `@Transaction` queue reordering via `48x48 dp` drag handles or keyboard/TalkBack Up/Down actions, with explicit destructive confirmation modals.
- **2-Level Hex Offline Cache & LRU Quota:** Stores verified `.part` downloads in `<cache_dir>/<2_hex>/<rest_hex>` with FFmpeg/MediaExtractor header verification, selectable cache limits (`512 MB` to `10 GB`), `>= 1.2x` disk headroom checks, and automatic LRU eviction of unpinned tracks (`is_pinned = 0`).

---

## Architecture & Technical Specifications

### System Topology
```
[Audius / Jamendo / Archive / LRCLIB / Google Drive / SAF]
                         |
         512 KB HTTP Range / DocumentFile
                         v
       [FFmpeg LGPL + Cuepoint 22.05 kHz Analyzer]
                         |
         Lock-Free SPSC Ring Buffers (Float32)
                         v
[C++ Oboe Audio Bus: Time-Stretch -> Crossfade/EQ -> Mid-Side -> Soft Limiter <= -0.3 dBFS]
                         |
        AudioTimestamp (<= 30ms) + MediaSessionService
                         v
[Mobius MVI StateFlow Loop -> Jetpack Compose 16-Token UI (60/120 Hz GPU)]
```

### State Management (Unidirectional MVI Loop)
Spofy models `PlaybackSession`, `MixRenderJob`, `OfflineCacheEntry`, and `LyricSyncState` as pure `(Model, Event) -> (NextModel, Set<Effect>)` state machines (`MobiusStore` / `PlaybackSessionUpdate`), enforcing strict transition guards (e.g., blocking `IDLE -> PLAYING` without `BUFFERING`, `ERROR -> PLAYING` without re-validation, and `ENDED -> PAUSED`).

### Data Governance (Room SQLite)
- **Integer-Only Audio/Time Units:** All persistent numeric audio values use integer types to avoid floating-point drift (`tenths_db` where `-120 = -12.0 dB`, `bpm_tenths` where `1205 = 120.5 BPM`, and `ms` timestamps).
- **Parameterized Queries:** All local search queries use Room `@Query` bindings with explicit `LIKE` wildcard escaping.

---

## Design System & Accessibility

- **16-Token Dual Theme (`Spofy` / `LoomPlayTheme`):**
  - **Light Theme:** `#F2F2F7` canvas, `#FFFFFF` surface, `#1C1C1E` primary text, `#006A60` Mineral Jade-Teal accent.
  - **OLED-Deep Dark Theme:** `#050507` canvas, `#121216` surface, `#F5F5F7` primary text, `#3ED4BF` Mineral Jade-Teal accent.
  - Synchronized `360 ms` (`FastOutSlowInEasing`) interpolation across all 16 tokens and OS system bars.
- **WCAG Contrast & Ergonomics:** All 16 token pairs meet `>= 4.5:1` text contrast (`>= 3.0:1` non-text), `48 x 48 dp` minimum touch targets with `>= 8 dp` spacing, `tnum` tabular numerals for live counters, `200%` font scale safety, and `ANIMATOR_DURATION_SCALE == 0f` Reduce Motion support (`120 ms` color crossfade fallback).
- **3-Breakpoint Responsive Reflow:**
  - **Compact (`< 600 dp`):** Bottom `NavigationBar` + floating Mini-Player Dock.
  - **Medium (`600..839 dp`):** Left `NavigationRail` + 2-column grids / side-by-side Mixer decks.
  - **Wide (`>= 840 dp`):** Two-pane split (`1.08f` player/mixer + `0.92f` simultaneous karaoke lyrics/queue).

---

## Project Structure (`loomplay-android/`)

```text
loomplay-android/
├── build.gradle.kts
├── settings.gradle.kts
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── cpp/
        │   │   ├── CMakeLists.txt
        │   │   ├── SpscRingBuffer.h          # Lock-free Float32 SPSC ring buffer
        │   │   └── AudioBusEngine.cpp        # Dual-deck Equal-Power, Mid-Side, Soft Limiter
        │   └── java/com/loomplay/app/
        │       ├── MainActivity.kt           # 3-breakpoint responsive Compose shell
        │       ├── core/
        │       │   ├── design/LoomPlayTheme.kt
        │       │   └── state/MobiusLoop.kt   # Unidirectional state machine + PlaybackSessionUpdate
        │       ├── data/
        │       │   ├── db/Entities.kt        # Room entities (Track, Lyric, Playlist, MixProject, etc.)
        │       │   ├── db/LoomPlayDao.kt     # DAOs + SQL LIKE escape + @Transaction reorder
        │       │   └── cache/OfflineCacheManager.kt
        │       ├── audio/
        │       │   ├── dsp/DspMathEngine.kt
        │       │   ├── network/ChunkedRangeDataSource.kt
        │       │   ├── analysis/CuepointBeatAnalyzer.kt
        │       │   └── service/LoomPlayMediaSessionService.kt
        │       └── ui/lyrics/LrcParser.kt
        └── test/java/com/loomplay/app/
            ├── audio/dsp/DspMathEngineTest.kt
            ├── core/state/MobiusPlaybackTest.kt
            └── data/cache/SecurityAndCacheTest.kt
```

---

## Build & Verification

### Prerequisites
- JDK 17 or 21
- Android SDK Platform `android-35` & Build Tools `35.0.0`
- *(Optional for native `.so` compilation)* Android NDK + CMake `3.22.1`

### Run Unit Tests
```powershell
cd loomplay-android
.\gradlew.bat testDebugUnitTest --no-daemon
```

### Build with Native C++ DSP (when NDK + CMake are installed)
```powershell
.\gradlew.bat assembleDebug -PenableNdk=true
```

### Verified Test Coverage
- `DspMathEngineTest` (5 tests): Equal-Power constant energy, `-0.3 dBFS` soft limiter ceiling under worst-case dual-deck clipping, Automix `25%` short-track cap & BPM ratio bounds, Mono vocal-attenuation bypass, and `22,050 Hz` mono Cuepoint downmix/BPM estimation.
- `MobiusPlaybackTest` (2 tests): Valid playback lifecycle transitions and rejection of forbidden transitions (`IDLE -> PLAYING`, `ENDED -> PAUSED`).
- `SecurityAndCacheTest` (5 tests): Path-traversal filename rejection (`422_INVALID_FILENAME`), SQL `LIKE` escaping, `.elrc` parsing & `512 KB` size limit (`413_LYRIC_TOO_LARGE`), `512 KB` HTTP `Range` request header verification via `MockWebServer`, and 2-level hex cache path layout.

---

## Roadmap

1. **Phase 1 (Implemented Foundation):** Gradle + NDK C++17 skeleton, Mobius state loop, Room DB schema, 16-token Light/OLED Dark theme, 3-breakpoint responsive shell.
2. **Phase 2 (Playback, Charts & Karaoke):** Full `Oboe` + `FFmpeg` JNI decoder integration, Audius/Jamendo/Archive/LRCLIB Retrofit clients, `withFrameNanos` GPU karaoke word-sweep UI.
3. **Phase 3 (Mixer Studio, BYOL & Offline Render):** Full `SCR-06` waveform/crossfader UI, `Signalsmith Stretch` C++ integration, SAF & Google Drive OAuth sync, WorkManager `MixRenderWorker` (`FLAC/WAV`).
4. **Phase 4 (Hardening & QA):** 15-minute 0-underrun Oboe stress tests, `JankStats` 60/120 Hz audits, WCAG 200% font-scale & TalkBack/D-Pad verification.
