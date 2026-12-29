# AGENTS.md — Spofy (`loomplay-android`)

Read this file and [docs/MIX_CONTRACT.md](docs/MIX_CONTRACT.md) before editing audio, background playback, playlist queue, or large Compose screens. Do not rely on chat history for invariants.

> **Discovery note:** Open your agent/IDE directly at `loomplay-android` (the `.git` root), not a parent folder. Do **not** add a `CLAUDE.md` so modern Claude Code falls back directly to this file; for Gemini CLI, point `.gemini/settings.json` `context.fileName` to `AGENTS.md`.

## Tech Stack & Versions

| Layer | Technology | Version |
| :--- | :--- | :--- |
| Build | Gradle / AGP / KSP | `8.14.3` / `8.7.3` / `2.0.21-1.0.28` |
| Language & JVM | Kotlin / Java Target | `2.0.21` / `17` |
| Android SDK | `minSdk` / `compileSdk` / `targetSdk` | `26` / `35` / `35` (`1.16.0`, code `35`) |
| UI | Compose BOM / Haze | `2024.10.01` / `1.3.1` |
| Media | Media3 (ExoPlayer, Session, OkHttp) | `1.4.1` |
| Storage & Jobs | Room / DataStore / WorkManager | `2.6.1` / `1.1.1` / `2.9.1` |
| Network & Images | OkHttp / Coroutines / Coil / NewPipeExtractor | `4.12.0` / `1.9.0` / `2.7.0` / `v0.27.1` |

## Commands (Windows PowerShell 5.1 — no `&&` / `||`)

- Build & all unit tests (stop emulator first on low-RAM hosts):
  `cmd.exe /c ".\gradlew.bat testDebugUnitTest assembleDebug --no-daemon"`
- Run one test class:
  `cmd.exe /c ".\gradlew.bat testDebugUnitTest --tests com.spofy.app.audio.dsp.ContinuousBridgeHelperTest --no-daemon"`
- Release APK (R8 minified, `arm64-v8a`, currently debug-signed):
  `cmd.exe /c ".\gradlew.bat assembleRelease --no-daemon"`
- Install & smoke-check on `emulator-5554`:
  `powershell -NoProfile -ExecutionPolicy Bypass -File scripts\qa_emulator.ps1 -Serial emulator-5554 -Install -ClearLogcat`
- Collect Mix telemetry:
  `adb -s emulator-5554 logcat -d -s SpofyMixAudit:V SpofyPosAudit:V`

## Structure & Ownership

Single-module Android repo (`:app`). Root layout under `app/src/main/java/com/spofy/app/`:
- `audio/` (`dsp/`, `service/`, `studio/`) — playback, splice DSP, MediaSession service, offline decode
- `core/` (`design/`, `queue/`, `security/`, `state/`) — theme, autoplay/queue rules, Mobius state
- `data/` (`cache/`, `db/`, `local/`, `preferences/`, `remote/`) — Room, DataStore, OkHttp/YouTube/LRCLIB
- `ui/` (`components/`, `screens/`, `SpofyViewModel.kt`) — Compose screens & foreground controller
- `scripts/` — `qa_emulator.ps1`; `docs/` — [MIX_CONTRACT.md](docs/MIX_CONTRACT.md)

| Subsystem | Single Source of Truth |
| :--- | :--- |
| Mix keys & cache IDs | `MixTransitionKeys.kt` (`deckCacheKey`, `extractItemEdgeKey`, `isItemScopedEdgeId`) |
| Pre-resampler splice clock | `MixBridgeAudioProcessor.kt` |
| 48 kHz output & lag bridge | `ContinuousBridgeAudioSink.kt` |
| Deck decode / Sonic / render | `DualDeckStudioEngine.kt` |
| Background playback & Mix | `SpofyMediaSessionService.kt` |
| Autoplay & queue wrap rules | `PlaylistPlaybackHelper.kt` |
| Foreground state & UI bridge | `SpofyViewModel.kt` |
| Persisted preferences | `PreferencesRepository.kt` |

## Hard Invariants & Pitfalls

1. `deckCacheKey` lives only in `MixTransitionKeys.kt`. Never duplicate it.
2. Never convert `FAILED_SKIPPED` to `COMPLETED`.
3. `MixBridgeAudioProcessor` must stay at decoder input sample rate (never hardcoded `48_000 Hz`), including after finish, `cancelBridge()`, and non-preserving `flush()`.
4. `XFADE_TO_LIVE` never starts before `max(clipStartFrame44k, mixTotalFrames44k)` and always blends pre-DSP (`bridgeExhausted` decays from `bridgeLastL/R`).
5. When `!hasActiveUi`, `SpofyMediaSessionService` owns playback, Mix staging/arming, Next/Prev, and `onPlayerError`.
6. `PlaylistPlaybackHelper` governs all next/prev/wrap/autoplay-off logic across FG and BG (including `SHUFFLE` and `SEQUENTIAL` wrap).
7. Avoid expanding `LibraryScreen.kt` `PlaylistDetailOverlay` (ART rejected it with `VerifyError v263` in debug builds before `v1.16.0`).
8. Prefer `linearGradient`/`radialGradient` over `Brush.sweepGradient` on small metallic discs (avoids 3 o'clock seam artifact on SwiftShader).
9. Detailed audio chain, lag-alignment, and handoff rules live in [docs/MIX_CONTRACT.md](docs/MIX_CONTRACT.md).

## Boundaries

### Always
- Run `testDebugUnitTest assembleDebug --no-daemon` (0 Kotlin warnings, all tests passing) after code changes.
- Add or update regression tests for audio, queue, or matching bugs before/with fixes.
- Smoke-test the **debug** APK on `emulator-5554` (open `Koleksi` + `MixQA2`) to catch ART `VerifyError` regressions.
- Update this file and [docs/MIX_CONTRACT.md](docs/MIX_CONTRACT.md) in the same commit when changing invariants, versions, or commands.

### Ask First
- Adding or upgrading dependencies in `build.gradle.kts` / `app/build.gradle.kts`.
- Changing Room schema or migrations in `SpofyDatabase`.
- Modifying `app/proguard-rules.pro` or release signing configuration.

### Never
- Touch physical device `RRCX500YJCD` (always pin `-s emulator-5554` or use `scripts\qa_emulator.ps1`).
- Run heavy Gradle builds concurrently with `emulator-5554` (causes Windows paging-file OOM).
- Read, print, or commit secrets/signing files (`local.properties`, `*.jks`, `*.keystore`, `key.properties`, `google-services.json`).
- Run `git push --force` or delete failing tests to make builds green.

## Git & Handoff

- Note: this repo has no `.github/` CI yet — `AGENTS.md` is soft guidance, enforced by local tests + smoke checks.
- Commit format: `feat(scope): summary` or `fix(scope): summary`. One subsystem per commit when possible.
- Do not commit `.kotlin/`.
- End every commit/handoff note with 3 lines:
  - **Invariant changed:** `<what changed or none>`
  - **Verified:** `<unit tests / debug emulator / release phone>`
  - **Not fixed / next:** `<deferred items>`
