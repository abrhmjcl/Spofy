package com.spofy.app.core.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobiusPlaybackTest {
    @Test
    fun `happy path IDLE to BUFFERING to PLAYING to PAUSED`() {
        val s0 = PlaybackSessionModel()
        val n1 = PlaybackSessionUpdate.update(s0, PlaybackEvent.SelectTrackAndPlay("trk-1", 180_000L))
        assertEquals(PlaybackLifecycleState.BUFFERING, n1.model.state)
        assertTrue(n1.effects.contains(PlaybackEffect.PrepareAudioSource("trk-1")))

        val n2 = PlaybackSessionUpdate.update(n1.model, PlaybackEvent.DecoderReady)
        assertEquals(PlaybackLifecycleState.PLAYING, n2.model.state)
        assertTrue(n2.effects.contains(PlaybackEffect.StartPlayback("trk-1", 0L)))

        val n3 = PlaybackSessionUpdate.update(n2.model, PlaybackEvent.Pause)
        assertEquals(PlaybackLifecycleState.PAUSED, n3.model.state)
        assertTrue(n3.effects.contains(PlaybackEffect.PausePlayback))
    }

    @Test
    fun `forbidden transitions IDLE to PLAYING and ENDED to PAUSED are blocked`() {
        val idle = PlaybackSessionModel(state = PlaybackLifecycleState.IDLE)
        val afterDecoder = PlaybackSessionUpdate.update(idle, PlaybackEvent.DecoderReady)
        assertEquals(PlaybackLifecycleState.IDLE, afterDecoder.model.state)
        assertTrue(afterDecoder.effects.isEmpty())

        val ended = PlaybackSessionModel(state = PlaybackLifecycleState.ENDED, activeTrackId = "trk-1")
        val afterPause = PlaybackSessionUpdate.update(ended, PlaybackEvent.Pause)
        assertEquals(PlaybackLifecycleState.ENDED, afterPause.model.state)
        assertTrue(afterPause.effects.isEmpty())
    }

    @Test
    fun `progress tick preserves position even when chart initial duration was zero`() {
        val playingZeroDur = PlaybackSessionModel(
            state = PlaybackLifecycleState.PLAYING,
            activeTrackId = "ytm:test",
            durationMs = 0L
        )
        val afterTick = PlaybackSessionUpdate.update(
            playingZeroDur,
            PlaybackEvent.ProgressTick(positionMs = 14_500L, durationMs = 212_000L)
        )
        assertEquals(14_500L, afterTick.model.positionMs)
        assertEquals(212_000L, afterTick.model.durationMs)
    }

    @Test
    fun `progress tick replaces inflated duration with real decoder duration`() {
        val playingInflated = PlaybackSessionModel(
            state = PlaybackLifecycleState.PLAYING,
            activeTrackId = "mix:test",
            durationMs = 210_000L
        )
        val afterTick = PlaybackSessionUpdate.update(
            playingInflated,
            PlaybackEvent.ProgressTick(positionMs = 12_000L, durationMs = 26_000L)
        )
        assertEquals(12_000L, afterTick.model.positionMs)
        assertEquals(26_000L, afterTick.model.durationMs)
    }

    @Test
    fun `seek preserves positive target while duration is still unknown`() {
        val buffering = PlaybackSessionModel(
            state = PlaybackLifecycleState.BUFFERING,
            activeTrackId = "ytm:seek",
            durationMs = 0L
        )
        val afterSeek = PlaybackSessionUpdate.update(buffering, PlaybackEvent.Seek(45_000L))
        assertEquals(45_000L, afterSeek.model.positionMs)
    }

    @Test
    fun `resume from BUFFERING transitions to PLAYING while IDLE stays blocked`() {
        val buffering = PlaybackSessionModel(
            state = PlaybackLifecycleState.BUFFERING,
            activeTrackId = "ytm:buf"
        )
        val resumed = PlaybackSessionUpdate.update(buffering, PlaybackEvent.Resume)
        assertEquals(PlaybackLifecycleState.PLAYING, resumed.model.state)

        val idle = PlaybackSessionModel(state = PlaybackLifecycleState.IDLE, activeTrackId = "ytm:idle")
        val blocked = PlaybackSessionUpdate.update(idle, PlaybackEvent.Resume)
        assertEquals(PlaybackLifecycleState.IDLE, blocked.model.state)
    }

    @Test
    fun `pause from BUFFERING transitions to PAUSED and invalid select emits PausePlayback`() {
        val buffering = PlaybackSessionModel(
            state = PlaybackLifecycleState.BUFFERING,
            activeTrackId = "ytm:buf"
        )
        val paused = PlaybackSessionUpdate.update(buffering, PlaybackEvent.Pause)
        assertEquals(PlaybackLifecycleState.PAUSED, paused.model.state)
        assertTrue(paused.effects.contains(PlaybackEffect.PausePlayback))

        val invalid = PlaybackSessionUpdate.update(
            PlaybackSessionModel(state = PlaybackLifecycleState.PLAYING, activeTrackId = "ytm:cur"),
            PlaybackEvent.SelectTrackAndPlay("", 0L)
        )
        assertEquals(PlaybackLifecycleState.ERROR, invalid.model.state)
        assertTrue(invalid.effects.contains(PlaybackEffect.PausePlayback))
    }

    @Test
    fun `restore live hydrates active background playback without side effects`() {
        val diskPaused = PlaybackSessionModel(
            state = PlaybackLifecycleState.PAUSED,
            activeTrackId = "ytm:old",
            positionMs = 5_000L,
            durationMs = 180_000L
        )
        val restored = PlaybackSessionUpdate.update(
            diskPaused,
            PlaybackEvent.RestoreLive(
                trackId = "ytm:live",
                positionMs = 64_200L,
                durationMs = 210_000L,
                isPlaying = true
            )
        )
        assertEquals(PlaybackLifecycleState.PLAYING, restored.model.state)
        assertEquals("ytm:live", restored.model.activeTrackId)
        assertEquals(64_200L, restored.model.positionMs)
        assertEquals(210_000L, restored.model.durationMs)
        assertTrue("RestoreLive must emit zero effects so background playback never restarts", restored.effects.isEmpty())
    }
}
