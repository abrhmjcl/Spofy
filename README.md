# Spofy

**Spofy** is a personal, ad-free, zero-server-cost (`Rp 0`) Android music player, GPU-synchronized karaoke lyrics companion, and Dual-Deck audio mixer designed for private sideload distribution (not published to Google Play Store). It pairs a real artist and studio track catalog from YouTube Music (via InnerTube / `NewPipeExtractor`) with your local device audio library (`MediaStore` / SAF) under a Material 3 Jetpack Compose interface inspired by Apple Liquid Glass.

For the full 14-section functional, data, DSP, and UI/UX specification, see [PRD.md](PRD.md).

---

## Core Philosophy & Operational Scope

- **Personal Sideload APK (`Rp 0` Server Cost):** Built for private installation on personal Android devices (`minSdk = 26`, `targetSdk = 35`) with zero developer-hosted proxy servers, paid API keys, or subscription tiers.
- **Real Artist & Studio Catalog (No Random Remix Clutter):** Online discovery and search query YouTube Music with music-scoped filters (`Songs`, `Albums`, `Artists`, `Charts`) so official label Art Tracks appear by default instead of uncurated user remixes or video uploads (with an explicit opt-in filter if you want videos/covers).
- **Truthful Signal Path:** Codec and output indicators display the actual verified format (`OPUS ~160 kbps`, `AAC 128/256 kbps` from YouTube Music, or `FLAC` / `WAV` / `MP3` from local storage) alongside the active output hardware (`Speaker`, `USB-C DAC`, or `Bluetooth A2DP`).
- **Non-Destructive Local Library:** Managing playlists, offline cache entries, or mix projects never modifies or deletes original audio files stored in local folders.

---

## Key Features & Architecture

### 1. Discovery, Charts & Unified Search (`P0`)
- **YouTube Music Home, Charts & Artist Pages:** Browse regional charts (`ID`, `US`, `GLOBAL`), official albums, artist discographies, and on-device **Personal Top Songs** (counted when listened for `>= min(30s, 50% of duration)`).
- **Unified Debounced Search (`320 ms`):** Queries local Room SQLite (`< 50 ms`, with SQL `LIKE` wildcard escaping for `%`, `_`, `\`) and YouTube Music concurrently using `flatMapLatest`, separated by clear source tags (`YT MUSIC`, `LOKAL`, `OFFLINE CACHED`).
- **6-Hour Chart Snapshot Cache:** Falls back to cached charts when offline without clearing the active playback queue.

### 2. Media3 Playback Engine & Audio DSP (`P0`)
- **Background Playback & Hardware Integration:** Built around AndroidX Media3 (`ExoPlayer` + `MediaSessionService`, `foregroundServiceType="mediaPlayback"`) with lockscreen/Bluetooth AVRCP controls, `AudioFocus` ducking/pause handling, and `ACTION_AUDIO_BECOMING_NOISY` pause on headphone disconnect.
- **Stream Resolution & 512 KB HTTP Range Chunking:** Resolves `Opus` / `AAC` streams with automatic URL expiry refresh, `512 KB` byte-range chunk fetching (`Range: bytes=start-end`), and multi-client fallback with exponential backoff on `403/429/503` responses.
- **5-Band EQ & ReplayGain Normalization:** Custom Float32 `AudioProcessor` supporting 5 bands (`60 Hz`, `230 Hz`, `910 Hz`, `3.6 kHz`, `14 kHz`, clamped `-12.0..+12.0 dB` with `15 ms` smoothing), `-14.0 LUFS` normalization (`-1.0 dBTP` headroom guard), and a DSP **Bypass** switch.
- **3-Stage Signal Path Inspector:** Displays `Source Stream/File -> DSP Chain (Bypass / Float32 EQ / Mixer) -> Active Output Device (AudioDeviceInfo)`.

### 3. GPU Karaoke Lyrics & Bluetooth Latency Calibration (`P0`)
- **Multi-Source Lyric Hierarchy:** Resolves Word-Synced (`.elrc`), Line-Synced (`.lrc`), and Plain Text from embedded audio tags, local `.lrc`/`.elrc` sidecars (`<= 512 KB`, `<= 2000` lines), YouTube Music lyrics, and **LRCLIB** (with custom `User-Agent` and `429 Retry-After` backoff), cached locally in Room.
- **Zero-Relayout GPU Highlighting:** Uses Compose `withFrameNanos` and `drawWithContent` GPU clip rects, plus tap-to-seek on any lyric line.
- **Per-Track & Per-Bluetooth Device Sync Calibration:** Adjust per-track sync (`-5000..+5000 ms` in `100 ms` steps) and per-Bluetooth device latency offset (`0..600 ms`) to compensate for wireless A2DP codec delay.

### 4. Local Library & 2-Level Hex Offline Cache (`P0`)
- **Local Audio Scanning:** Indexes device music via `MediaStore` and Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) in 50-track Room transactions.
- **2-Level Hex Cache & LRU Quota:** Saves verified `.part` downloads under `<cacheDir>/<2_hex>/<rest_hex>` with `MediaExtractor` header verification, user-selectable quotas (`512 MB` to `10 GB`), `>= 1.2x` free-disk checks, and automatic LRU eviction of unpinned tracks (`is_pinned = 0`).
- **Accessible Queue Reordering:** Atomic `@Transaction` reordering with `48 x 48 dp` drag handles and Move Up/Down actions, plus explicit confirmation dialogs before deleting playlists or cache items.

### 5. Dual-Deck Audio Mixer, Automix & Vocal Reducer (`P1` - Phase 3)
Because YouTube Music `Opus/AAC` streams and local files are free of Widevine DRM, decoded `Float32` PCM remains accessible to the mixer bus:
- **Dual-Deck Float32 Mixing (Deck A + Deck B):** Blends online cached/streamed tracks or local files via lock-free `SpscRingBuffer` and C++ `Oboe` / `AudioBusEngine`.
- **Crossfade Curves:** `EQUAL_POWER` ($\text{gain}_A^2 + \text{gain}_B^2 = 1.0$), `EQ_BASS_SWAP` (low-shelf `0 dB <-> -24 dB` swap across `p = 0.35..0.65`), `LINEAR`, and `HARD_CUT`.
- **On-Device BPM/Cuepoint & Automix:** Downmixes PCM to `22,050 Hz` mono to estimate BPM (`bpm_tenths`) and intro/outro cuepoints, capping Automix transitions at `4..24 s` (`<= 25%` of the shortest track) and optional `Signalsmith Stretch` pitch-preserving beatmatch (`0.85x..1.18x` Automix, `0.75x..1.35x` manual) in Phase 4.
- **Basic Mid-Side Vocal Reducer:** Attenuates center-panned vocal frequencies (`250..4000 Hz`) in the `Mid` channel while keeping stereo instruments (`Side`) intact, with automatic bypass on mono tracks.
- **Master Soft Limiter & Offline Bounce:** Look-ahead limiter (`5 ms` attack, `100 ms` release) locking peaks at `<= -0.3 dBFS` (`|y[n]| <= 0.966`), plus `WorkManager` offline mix export (`OPUS_256`, `M4A_AAC`, `WAV_PCM`, `FLAC_16`) to `Music/Spofy/` with `>= 2.5x` disk headroom and path-traversal filename validation (`422_INVALID_FILENAME`).

---

## System Architecture

```text
[YouTube Music InnerTube / NewPipeExtractor]     [LRCLIB API]     [Local MediaStore / SAF]
                    |                                 |                      |
        Filtered Songs/Albums/Artists        LRC / eLRC / YAML         Content URI /
        + 512 KB HTTP Range Opus/AAC         (Custom User-Agent)       DocumentFile
                    |                                 |                      |
                    +------------------------+--------+----------------------+
                                             |
                                             v
                   [Repository Layer + Room SQLite + 2-Level Hex Cache]
                                             |
                                             v
            [Media3 ExoPlayer + Custom Float32 AudioProcessor Chain (P0)]
            (ReplayGain -14 LUFS -> 5-Band EQ -> Simple Crossfade)
                                             |
         (P1 Studio Mode)                    v
         [Dual-Deck Bus / Oboe C++ SPSC: Equal-Power / Bass-Swap / Mid-Side / Limiter <= -0.3 dBFS]
                                             |
                                             v
         [MediaSessionService + AudioTimestamp + Manual Bluetooth Latency Offset]
                                             |
                                             v
         [Mobius MVI StateFlow Loop -> Material 3 Compose + Liquid Glass Chrome (60/120 Hz GPU)]
```

---

## Design System & Apple Liquid Glass UI

- **16-Token Dual Theme (`Soundtrack Ruby` + Cool Quartz / OLED Obsidian):**
  - **Light Theme:** `#F4F4F8` canvas, `#FFFFFF` solid content surface, `#E8E8EF` muted well, `#18181D` primary text (`17.69:1`), `#545460` secondary text (`7.46:1`), `#C21D32` Soundtrack Ruby accent (`5.97:1`).
  - **OLED Dark Theme:** `#050508` canvas, `#121218` solid content surface, `#1D1D26` muted well, `#F5F5F8` primary text (`17.15:1`), `#A6A6B4` secondary text (`7.76:1`), `#FF6477` Warm Coral-Ruby accent (`6.52:1`).
  - Synchronized `360 ms` (`FastOutSlowInEasing`) theme interpolation across all 16 tokens, glass tints, and OS system bars.
- **2-Layer Liquid Glass Discipline:** Translucent frost blur (`RenderEffect` on Android 12+, `94%` tonal fallback on Android 8 to 11) and `0.75 dp` specular rim borders are applied strictly to the **Floating Navigation + Mini-Player Dock** and **Now-Playing Control Capsule**, keeping scrollable track lists on solid surfaces for `>= 4.5:1` WCAG AA legibility.
- **Smooth Motion & Accessibility:** Critically damped springs (`dampingRatio = 0.85`, `NoBouncy` container expansions) using GPU-only `graphicsLayer` transforms, `tnum` tabular numerals, `48 x 48 dp` minimum touch targets, `200%` font scale safety, and `ANIMATOR_DURATION_SCALE == 0f` Reduce Motion crossfade fallback (`120 ms`).
- **3-Breakpoint Responsive Shell:**
  - **Compact (`< 600 dp`):** Floating Liquid Glass Bottom Pill + Mini-Player Dock (`>= 148 dp` scroll bottom padding).
  - **Medium (`600..839 dp`):** Floating Liquid Glass `NavigationRail` + 2-column album grids / side-by-side Mixer decks.
  - **Wide (`>= 840 dp`):** Two-pane split (`1.08f` catalog/mixer + `0.92f` persistent Now-Playing & karaoke lyrics).

---

## Project Structure

```text
Spofy/
├── .gitignore
├── PRD.md                                    # Full 14-section PRD & Liquid Glass Design Spec
├── README.md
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
        │   └── java/com/spofy/app/
        │       ├── MainActivity.kt           # 3-breakpoint Material 3 + Liquid Glass Compose shell
        │       ├── core/
        │       │   ├── design/SpofyTheme.kt
        │       │   └── state/MobiusLoop.kt   # Unidirectional state machine + PlaybackSessionUpdate
        │       ├── data/
        │       │   ├── db/Entities.kt        # Room entities (Track, Lyric, Playlist, MixProject, BluetoothOffset)
        │       │   ├── db/SpofyDao.kt        # DAOs + SQL LIKE escape + @Transaction reorder
        │       │   └── cache/OfflineCacheManager.kt
        │       ├── audio/
        │       │   ├── dsp/DspMathEngine.kt
        │       │   ├── network/ChunkedRangeDataSource.kt
        │       │   ├── analysis/CuepointBeatAnalyzer.kt
        │       │   └── service/SpofyMediaSessionService.kt
        │       └── ui/lyrics/LrcParser.kt
        └── test/java/com/spofy/app/
            ├── audio/dsp/DspMathEngineTest.kt
            ├── core/state/MobiusPlaybackTest.kt
            └── data/cache/SecurityAndCacheTest.kt
```

---

## Build & Verification

### Prerequisites
- JDK 17 or 21
- Android SDK Platform (34/35/36) configured in `local.properties` (`sdk.dir=...`)
- *(Optional for native `.so` compilation in Phase 3/4)* Android NDK + CMake `3.22.1`

### Run Unit Tests
```powershell
cd D:\Spofy
.\gradlew.bat testDebugUnitTest --no-daemon
```

### Build Debug APK
```powershell
.\gradlew.bat assembleDebug --no-daemon
```

### Build with Native C++ DSP (when NDK + CMake are installed)
```powershell
.\gradlew.bat assembleDebug -PenableNdk=true
```

---

## Roadmap

1. **Phase 1 (Implemented Foundation - Synchronized):** Clean `.gitignore`, Room DB schema (`YT_MUSIC`, `LOCAL_SAF`, `MIX_EXPORT`, `BluetoothOffsetEntity`), `MobiusLoop` unidirectional state loop, 16-token Light/OLED Dark + Liquid Glass theme tokens, 3-breakpoint Liquid Glass shell, DSP math invariants, and unit tests.
2. **Phase 2 (Real Catalog, Media3 Playback & GPU Lyrics - `P0`):** YouTube Music InnerTube / `NewPipeExtractor` client filtered to official `Songs`/`Albums`/`Artists`, `Media3 ExoPlayer` playback + 5-band EQ/ReplayGain `AudioProcessor`, `MediaStore`/SAF scanner, `YouTube Music + LRCLIB` lyrics + `withFrameNanos` GPU sweep + Bluetooth offset UI, and full Liquid Glass screens (`SCR-01`..`SCR-05`, `SCR-07`, `SCR-08`).
3. **Phase 3 (Dual-Deck Mixer Studio & Offline Export - `P1`):** Full `SCR-06` mixer UI, `Oboe` C++ JNI integration with biquad `EQ_BASS_SWAP`, `250..4000 Hz` Mid-Side vocal reduction, `CuepointBeatAnalyzer` Automix wiring, and `WorkManager` `MixRenderWorker`.
4. **Phase 4 (Hardening & Personal APK Release - `P2`):** Optional `Signalsmith Stretch` C++ integration (`-O3`), `JankStats` 60/120 Hz frame audits, 200% font-scale & TalkBack/Reduce Motion QA, and minified release APK signing for personal sideloading.
