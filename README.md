# Spofy

Spofy is a personal Android music player built for sideloading (`com.spofy.app`, `1.16.0`, `versionCode 35`). It plays YouTube Music streams via InnerTube and `NewPipeExtractor`, local audio via `MediaStore` and SAF, synchronized lyrics, and playlist Mix transitions inside a single-process Media3 + Jetpack Compose app.

There is no backend proxy, login requirement, or subscription layer. Every stream lookup, cache check, lyric sync, and Mix render runs directly on the device (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`).

## What it includes

### Playback and codec handling
Spofy runs ExoPlayer inside `SpofyMediaSessionService` (`foregroundServiceType="mediaPlayback"`) with lockscreen controls, `AudioFocus`, and noisy-audio pause. `YouTubeMusicClient` resolves streams with `M4A/AAC` priority and falls back to `OPUS` if a track rejects byte-range reads or returns `403`. `YouTubeChunkedDataSource` fetches streams in byte ranges and refreshes expired URLs.

A custom DSP chain (`FixedSampleRateAudioProcessor` at `48 kHz` + `SpofyAudioProcessor`) handles the 5-band equalizer, loudness normalization, optional DSP bypass, and vocal reduction slider. A signal path inspector shows the active codec, DSP stage, and output route from `AudioDeviceRouteMonitor`.

### Playlist Mix and continuous audio bridge
Playlists can run in normal mode or Mix mode. `DualDeckStudioEngine` analyzes BPM, Camelot key, and intro/outro waveform structure on device, stores transitions per playlist edge in Room (`playlist_transitions`), and renders transitions ahead of time in `MixRenderWorker` or right before handoff.

During playback, `MixBridgeAudioProcessor` triggers the pre-rendered transition on exact input frame counts, and `ContinuousBridgeAudioSink` keeps one `48 kHz` stereo PCM16 `AudioTrack` open across `MediaItem` changes and codec swaps (`AAC` to `OPUS`). When ExoPlayer delivers the next item at `playToEndOfStream()`, the sink measures decoder priming lag via normalized cross-correlation (`BridgeCatchupMath.findBestLagFrames48k`, capped to `±60 ms`) and runs a `35 ms` equal-power crossfade into live audio. The incoming `MixBridgeAudioProcessor` keeps the track's real decoded sample rate and post-bridge frame anchor so chained transitions stay aligned.

`SpofyMediaSessionService` shares `playlistMixEngine` and `ActivePlaybackContext` through `SpofyContainer`. When you swipe the app out of Recents, the service keeps staging, arming, and completing Mix transitions in the background and restores the queue cleanly when you reopen the app.

### Queue and playlist autoplay
Playlists expose a toggle called `Autoplay playlist` in Settings under Playback and as a quick `Autoplay: ON / OFF` pill in the Queue sheet header when playing from a playlist. With autoplay enabled, `AutoQueueRecommender` refills the tail of the queue. With autoplay disabled, the queue keeps only playlist tracks, skips smart refills, and wraps back to the first song when the last track finishes in sequential mode. `PlaylistPlaybackHelper` enforces these same rules in both the ViewModel and the background service.

### Discovery, search, lyrics, and offline cache
Home shows regional charts (`ID`, `US`, `GLOBAL`), personal top songs, recently played tracks, and taste-based recommendations. Search queries local Room records and YouTube Music concurrently, prioritizing official audio track results over music videos.

`LrcParser` and `LrclibClient` load word-synced, line-synced, and plain lyrics with optional translation, per-track timing offset, and per-Bluetooth device latency offset. `OfflineDownloadManager` and `OfflineCacheManager` store pinned and cached tracks under a configurable storage quota with unpinned cleanup controls.

### UI structure
The interface uses Jetpack Compose with Material 3, Haze frosted docks, and GPU-driven `graphicsLayer` motion. It adapts between portrait compact navigation, landscape two-pane layout, and a mini-player dock that collapses beside the navigation pill during scrolling. Detail views that pin a Play button or action chips (`PlaylistDetailOverlay`, `FavoritesDetailOverlay`, `Top50DetailOverlay`, `ArtistDetailOverlay`, `AlbumDetailOverlay`) disable `LazyColumn` stretch overscroll so pinned controls stay anchored when pulling at list edges.

## Project layout

```text
Spofy/
├── .gitattributes
├── .gitignore
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── cpp/
        │   │   ├── AudioBusEngine.cpp
        │   │   ├── CMakeLists.txt
        │   │   └── SpscRingBuffer.h
        │   └── java/com/spofy/app/
        │       ├── MainActivity.kt
        │       ├── SpofyApplication.kt
        │       ├── audio/
        │       │   ├── analysis/CuepointBeatAnalyzer.kt
        │       │   ├── dsp/
        │       │   │   ├── ContinuousBridgeAudioSink.kt
        │       │   │   ├── DspMathEngine.kt
        │       │   │   ├── FixedSampleRateAudioProcessor.kt
        │       │   │   ├── MixBridgeAudioProcessor.kt
        │       │   │   ├── PitchPreservingTimeStretcher.kt
        │       │   │   └── SpofyAudioProcessor.kt
        │       │   ├── network/ChunkedRangeDataSource.kt
        │       │   ├── service/
        │       │   │   ├── AudioDeviceRouteMonitor.kt
        │       │   │   └── SpofyMediaSessionService.kt
        │       │   └── studio/
        │       │       ├── DualDeckStudioEngine.kt
        │       │       ├── MixRenderWorker.kt
        │       │       └── MixTransitionKeys.kt
        │       ├── core/
        │       │   ├── design/SpofyTheme.kt
        │       │   ├── queue/
        │       │   │   ├── AutoQueueRecommender.kt
        │       │   │   └── PlaylistPlaybackHelper.kt
        │       │   ├── security/SecurityGuard.kt
        │       │   └── state/MobiusLoop.kt
        │       ├── data/
        │       │   ├── cache/
        │       │   │   ├── OfflineCacheManager.kt
        │       │   │   └── OfflineDownloadManager.kt
        │       │   ├── db/
        │       │   │   ├── Entities.kt
        │       │   │   └── SpofyDao.kt
        │       │   ├── local/LocalMediaScanner.kt
        │       │   ├── preferences/PreferencesRepository.kt
        │       │   └── remote/
        │       │       ├── LrclibClient.kt
        │       │       ├── NewPipeDownloaderImpl.kt
        │       │       ├── YouTubeChunkedDataSource.kt
        │       │       └── YouTubeMusicClient.kt
        │       └── ui/
        │           ├── LibraryCollectionLogic.kt
        │           ├── SpofyViewModel.kt
        │           ├── components/LiquidGlassComponents.kt
        │           ├── lyrics/LrcParser.kt
        │           └── screens/
        │               ├── DiagnosticsAndSettingsSheets.kt
        │               ├── HomeScreen.kt
        │               ├── LibraryOverlays.kt
        │               ├── LibraryScreen.kt
        │               ├── NowPlayingSheet.kt
        │               ├── ProfileAndDiscoveryScreens.kt
        │               ├── SearchScreen.kt
        │               └── StudioScreen.kt
        └── test/java/com/spofy/app/   (16 JUnit test files)
```

## Key dependencies

- Kotlin + Jetpack Compose (BOM `2024.10.01`, Material 3, Material Icons Extended)
- AndroidX Media3 `1.4.1` (`media3-exoplayer`, `media3-datasource-okhttp`, `media3-session`, `media3-common`)
- `NewPipeExtractor` `v0.27.1`
- Room `2.6.1`, DataStore Preferences `1.1.1`, WorkManager `2.9.1`
- OkHttp `4.12.0`, Coil `2.7.0`, Haze `1.3.1`, Coroutines `1.9.0`

## Build and test

Requires JDK 17 and an Android SDK matching `compileSdk = 35` in `local.properties`. Native C++ compilation is optional and gated behind `-PenableNdk=true`.

Run unit tests (latest run: 189 tests, 0 failures):

```powershell
.\gradlew.bat testDebugUnitTest --no-daemon
```

Build the minified `arm64-v8a` release APK (signed with the debug keystore in `app/build.gradle.kts` for local sideloading):

```powershell
.\gradlew.bat assembleRelease --no-daemon
Copy-Item app\build\outputs\apk\release\app-release.apk Spofy-arm64-release.apk -Force
```

Build with optional native C++ code when NDK and CMake `3.22.1` are installed:

```powershell
.\gradlew.bat assembleDebug -PenableNdk=true
```
