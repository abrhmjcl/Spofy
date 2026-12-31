# MIX_CONTRACT.md — Spofy Audio & Lifecycle Contract

## 1. Official Audio Pipeline Order

```text
ExoPlayer Decoder (input sr, e.g. 44.1 kHz AAC or 48 kHz Opus)
  -> MixBridgeAudioProcessor (input sr! tracks activeClipOffsetMsA + srcPos44k)
  -> FixedSampleRateAudioProcessor (resamples input sr -> 48_000 Hz)
  -> [During XFADE_TO_LIVE: pre-DSP blend of bridge pcm44kStereo (or bridgeLast decay) + live PCM]
  -> SpofyAudioProcessor (48_000 Hz: EQ, loudness norm, vocal reduction, soft limiter)
  -> AudioTrack (48_000 Hz stereo PCM16, owned by ContinuousBridgeAudioSink)
```

### Sample-Rate & Format Rules
- `ContinuousBridgeAudioSink.configure()` saves `configuredInSampleRate`, `configuredInChannels`, `configuredInEncoding`.
- If `configure()` runs while `bridgeState != IDLE`, set `mixProcessorNeedsReconfig = true` and skip mutating `mixBridgeProcessor` mid-bridge.
- Consume `mixProcessorNeedsReconfig` (reconfigure `mixBridgeProcessor` to stored **input** format) on **all** exits: normal bridge finish (`onBridgeFinished`), `cancelBridge()`, and non-preserving `flush()`.

## 2. Timing & Splice Invariants (`44.1 kHz` source space)

- `triggerPosAMs = fullDurAMs - winMs` (anchored to full decoded Deck A outro; truncated Deck A outros with `!outroReachedEof && sourceDurationMs > 65_000L` must abort staging).
- `mixTotalFrames44k` = end of pre-rendered Mix + overshoot FX tail (`ECHO` / `REVERB`).
- `clipStartFrame44k = wrapFrames - overshootFrames` = start of live Song B item (`clipStartBMs`).
- **Join gate:** `joinReadyFrame44k = max(clipStartFrame44k, mixTotalFrames44k)`. `XFADE_TO_LIVE` must NOT start before `bridgeSrcPos44k >= joinReadyFrame44k`.
- **Dry safety tail:** `renderPlaylistTransitionSplice` appends dry Song B frames past `mixTotalFrames44k` (`2.5–3.0 s` when available, including when `overshootMs > 0`) so lag alignment compares **dry Song B vs dry Song B**.
- `MixBridgeAudioProcessor.onAutoTransitionIntoNextItem(expectedEdgeKey)` returns `Boolean`: `false` if aborted from `ARMED`/`IDLE` (never shift `activeClipOffsetMs` or log `singleSinkAutoTransition` on an aborted splice). External bridge handoffs preserve `lastExternalBridgeEdgeKey` across `onQueueEndOfStream()` -> `takeBridgeHandoff()` so delayed `onMediaItemTransition(AUTO)` still commits `clipStartBMs` instead of resetting `activeClipOffsetMs` to `0`.

## 3. Lag Alignment & Threading Rules

- `BridgeCatchupMath.findBestLagFrames48k()` returns `LagMatch(lagFrames48k, correlation, measured)`.
  - Low-RMS silence returns `measured = false`; caller must NOT set `bridgeLagMeasured = true`.
  - Apply small zero-lag tie-break penalty (`abs(lag) * 1e-6f`) so periodic bass picks `lag = 0` over `±50 ms` duplicates.
  - Cap probe length to `1024` frames with coarse stride `8` to bound playback-thread cost.
- `bridgeWriterLoop` uses a per-thread `AtomicBoolean` stop token (never revive an old thread after `join(40L)`).
- Negative `AudioTrack.write()` returns are treated as errors (clear pending tail, backoff sleep, abort after 5 consecutive failures). Never clamp negatives to `0` with `sleepMs = 0`.
- Pause/flush/reset of `dspProcessor`, `outputResampler`, and `pendingPcm16*` must run serialized under `audioTrackWriteLock` (after pausing/flushing `audioTrack` to release `WRITE_BLOCKING`).
- Reset `bridgeHoldStartMs = 0L` when paused so `MAX_LAG_HOLD_MS` counts playing time only.

## 4. Foreground ↔ Background Ownership Rules

- `SpofyViewModel.init()` awaits `MediaController` connect (bounded timeout) before disk restore, restores `playbackMode` and `playlistAutoplayEnabled` from `activePlaybackContext`, and fires `container.onUiAttached` to synchronously clear background staging/caches.
- When `!hasActiveUi`:
  - `SpofyMediaSessionService` owns `bgMixJob` (with backoff on `bgArmJob` failures and max retries), `bgAdvanceJob` (bounded `PARTIAL_WAKE_LOCK`, retry/skip up to 3 tracks on resolve failure), lockscreen Next/Prev via `PlaylistPlaybackHelper`, and `onPlayerError` recovery.
  - `onTaskRemoved()` preserves service during active bridge, `bgAdvanceJob`, or armed splice with `playWhenReady == true`.
  - `onDestroy()` releases `playlistMixEngine` buffers and clears static pins.
- On `SpofyViewModel.onCleared()`, capture `wasFallbackBridging` before flipping `isPlaylistMixBridging = false`; never double-play fallback `AudioTrack` alongside ExoPlayer or unpin active playing `studio_media`.

## 5. Autoplay & Queue Wrap Rules

- `playlistAutoplayEnabled` applies synchronously via an in-memory override in `SpofyViewModel` before DataStore I/O completes.
- When `playlistAutoplayEnabled == false` in a playlist context:
  - Never call `refillSmartQueue()`.
  - Toggling OFF strips `autoQueuedIds` and cancels any staged/armed Mix splice whose `toTrack.id` is no longer in `_queue`.
  - End-of-playlist wraps to `queue.first()` in `SEQUENTIAL`, `REPEAT_ALL`, AND `SHUFFLE` (both FG and BG, including orphaned active tracks).
  - Wrapping `last -> first` clears completed Mix edge states so loop 2+ keeps mixing.
