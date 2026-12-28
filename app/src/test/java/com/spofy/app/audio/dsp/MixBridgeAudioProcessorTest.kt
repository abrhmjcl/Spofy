package com.spofy.app.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.spofy.app.audio.studio.MixEdgeKey
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class MixBridgeAudioProcessorTest {

    private fun dummyTrack(id: String, durationMs: Long = 180_000L) = TrackEntity(
        id = id,
        sourceType = SourceType.YT_MUSIC,
        externalId = id,
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        durationMs = durationMs,
        codec = "aac",
        bitrateKbps = 128,
        sampleRateHz = 44_100,
        bitDepth = 16,
        isLossless = false,
        streamOrUri = "file:///tmp/$id.media",
        updatedAtMs = 1L
    )

    private fun makePlan(
        sampleValue: Short = 16_384,
        mixTotalFrames44k: Int = 4_410, // 100 ms
        totalFrames44k: Int = 4_410,
        triggerPosAMs: Long = 100L,
        fullDurAMs: Long = 200L,
        overshootMs: Long = 0L,
        activeClipOffsetMsA: Long = 0L
    ): MixSplicePlan {
        val pcm = ShortArray(totalFrames44k * 2) { sampleValue }
        return MixSplicePlan(
            edgeKey = MixEdgeKey("pl1", "a", "b"),
            fromTrackId = "a",
            toTrack = dummyTrack("b", 200_000L),
            toMediaUri = "file:///tmp/b.media",
            pcm44kStereo = pcm,
            mixTotalFrames44k = mixTotalFrames44k,
            winFrames44k = mixTotalFrames44k,
            totalFrames44k = totalFrames44k,
            triggerPosAMs = triggerPosAMs,
            mixEndInAMs = triggerPosAMs + (mixTotalFrames44k * 1000L) / 44_100L,
            fullDurAMs = fullDurAMs,
            overshootMs = overshootMs,
            handoffPosBMs = 10_000L,
            clipStartBMs = 10_000L,
            deckBStartPosMs = 5_000L,
            deckBTempoRatio = 1f,
            uiTakeoverFrac = 0.4f,
            activeClipOffsetMsA = activeClipOffsetMsA,
            fromDurationMs = fullDurAMs,
            presetName = "CUSTOM",
            transitionBars = 4,
            isIntroBLoopCleanComplete = false,
            bIntroStartFrame44k = 0,
            rawLoopSpanB44k = 0,
            fxTailFrames44k = 0
        )
    }

    private fun pcm16Buffer(frames: Int, sample: Short): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames * 2) { buf.putShort(sample) }
        buf.flip()
        return buf
    }

    private fun readShorts(buf: ByteBuffer): ShortArray {
        val dup = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val out = ShortArray(dup.remaining() / 2)
        for (i in out.indices) out[i] = dup.short
        return out
    }

    @Test
    fun idlePassthroughCopiesPcm16Exactly() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        val input = pcm16Buffer(512, 8_192)
        proc.queueInput(input)
        val out = readShorts(proc.output)
        assertEquals(512 * 2, out.size)
        assertEquals(8_192.toShort(), out[0])
        assertEquals(8_192.toShort(), out[out.lastIndex])
    }

    @Test
    fun armedSpliceSwitchesAtExactTriggerFrameAndResamples48k() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        var started = false
        proc.setCallbacks(started = { started = true }, finished = null)
        // trigger at 100 ms => frame 4800 @ 48 kHz
        proc.armPlan(makePlan(sampleValue = -16_384, mixTotalFrames44k = 8_820, totalFrames44k = 8_820, triggerPosAMs = 100L))

        val out1 = run {
            proc.queueInput(pcm16Buffer(4_000, 4_000))
            readShorts(proc.output)
        }
        assertFalse(started)
        assertEquals(4_000.toShort(), out1[0])
        assertEquals(4_000.toShort(), out1[out1.lastIndex])

        val out2 = run {
            proc.queueInput(pcm16Buffer(1_600, 4_000))
            readShorts(proc.output)
        }
        assertTrue(started)
        // Frame 799 (global 4799) still passthrough; frame 800 (global 4800) spliced to ~-16384
        assertEquals(4_000.toShort(), out2[799 * 2])
        assertTrue("Expected spliced sample near -16384, got ${out2[800 * 2]}", abs(out2[800 * 2] + 16_384) <= 2)
        assertEquals(MixBridgeAudioProcessor.SplicePhase.SPLICING_A, proc.getCurrentPhase())
    }

    @Test
    fun overshootSurvivesFlushAndMicroCrossfadesIntoLiveItemB() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        var finishedPlan: MixSplicePlan? = null
        proc.setCallbacks(started = null, finished = { finishedPlan = it })
        // 4410 frames = 100 ms mix starting at 100 ms, durA = 150 ms => overshootMs = 50 ms
        proc.armPlan(
            makePlan(
                sampleValue = 16_000,
                mixTotalFrames44k = 4_410,
                totalFrames44k = 4_410,
                triggerPosAMs = 100L,
                fullDurAMs = 150L,
                overshootMs = 50L
            )
        )

        // Feed Song A frames 0..6615 (150 ms): 100 ms dry + 50 ms Mix (2205 frames played)
        proc.queueInput(pcm16Buffer(6_615, 2_000))
        val _ignored = readShorts(proc.output)
        assertEquals(MixBridgeAudioProcessor.SplicePhase.SPLICING_A, proc.getCurrentPhase())

        // MediaItem[0] ends -> flush -> MediaItem[1] begins at 1000
        proc.queueEndOfStream()
        proc.flush()
        assertEquals(MixBridgeAudioProcessor.SplicePhase.SPLICING_B_OVERFLOW, proc.getCurrentPhase())

        // Feed 2205 frames (remaining 50 ms overshoot) + 600 frames (10 ms micro-xfade + passthrough)
        proc.queueInput(pcm16Buffer(2_805, 1_000))
        val outB = readShorts(proc.output)
        // First frame of MediaItem[1] still carries Mix tail (~16000)
        assertTrue("Expected tail carry near 16000, got ${outB[0]}", abs(outB[0] - 16_000) <= 5)
        // Last frame after micro-crossfade is pure live MediaItem[1] (1000)
        assertEquals(1_000.toShort(), outB[outB.lastIndex])
        assertNotNull(finishedPlan)
        assertEquals(MixBridgeAudioProcessor.SplicePhase.IDLE, proc.getCurrentPhase())
        assertNull(proc.getActivePlan())
    }

    @Test
    fun zeroOvershootCrossfadesSmoothlyAcrossBoundary() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        var finished = false
        proc.setCallbacks(started = null, finished = { finished = true })
        proc.armPlan(
            makePlan(
                sampleValue = 12_000,
                mixTotalFrames44k = 2_205,
                totalFrames44k = 2_205,
                triggerPosAMs = 50L,
                fullDurAMs = 100L,
                overshootMs = 0L
            )
        )
        proc.queueInput(pcm16Buffer(4_410, 0))
        proc.output // consume
        proc.queueEndOfStream()
        proc.onAutoTransitionIntoNextItem()
        proc.flush()
        assertEquals(MixBridgeAudioProcessor.SplicePhase.MICRO_XFADE_TO_B, proc.getCurrentPhase())

        proc.queueInput(pcm16Buffer(1_000, 2_000))
        val out = readShorts(proc.output)
        // At frame 0, cosine blend preserves previous Mix level (~12000) with zero drop to 0
        assertTrue("Expected smooth start near 12000, got ${out[0]}", abs(out[0] - 12_000) <= 20)
        // Mid-xfade (~220 frames @ 441 total): smooth blend between 12000 and 2000
        assertTrue("Expected blended mid value, got ${out[220 * 2]}", out[220 * 2] in 8_000..11_500)
        // After 441 frames, live Item B dominates exactly (2000)
        assertEquals(2_000.toShort(), out[out.lastIndex])
        assertTrue(finished)
        assertEquals(MixBridgeAudioProcessor.SplicePhase.IDLE, proc.getCurrentPhase())
    }

    @Test
    fun seekBeforeTriggerKeepsArmedAndSeekInsideCancels() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()
        proc.armPlan(makePlan(triggerPosAMs = 10_000L, fullDurAMs = 20_000L))

        val cancelledEarly = proc.onUserSeek(5_000L, isSameItem = true)
        assertFalse(cancelledEarly)
        assertEquals(MixBridgeAudioProcessor.SplicePhase.ARMED, proc.getCurrentPhase())

        val cancelledLate = proc.onUserSeek(9_900L, isSameItem = true)
        assertTrue(cancelledLate)
        assertEquals(MixBridgeAudioProcessor.SplicePhase.IDLE, proc.getCurrentPhase())
        assertNull(proc.getActivePlan())
    }

    @Test
    fun chainedClipOffsetTriggersAtRelativeFrame() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()
        // Song A started clipped at 20,000 ms; next Mix starts at 20,100 ms => relative 100 ms (4410 frames)
        proc.armPlan(makePlan(sampleValue = -10_000, triggerPosAMs = 20_100L, fullDurAMs = 25_000L, activeClipOffsetMsA = 20_000L))

        proc.queueInput(pcm16Buffer(5_000, 500))
        val out = readShorts(proc.output)
        assertEquals(500.toShort(), out[4_409 * 2])
        assertTrue("Expected spliced sample near -10000, got ${out[4_410 * 2]}", abs(out[4_410 * 2] + 10_000) <= 2)
    }

    @Test
    fun earlyEofWithZeroOvershootFinishesMixInOverflowInsteadOfCutting() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        val diags = mutableListOf<String>()
        proc.setDiagnosticCallback { event, _ -> diags.add(event) }

        val plan = makePlan(
            sampleValue = 12_000,
            mixTotalFrames44k = 4_410, // 100 ms Mix
            totalFrames44k = 4_410,
            triggerPosAMs = 100L,
            fullDurAMs = 200L,
            overshootMs = 0L
        )
        proc.armPlan(plan, currentFallbackPosMs = 0L)

        // Feed 150 ms (100 ms Song A + only 50 ms of 100 ms Mix) before early EOF.
        proc.queueInput(pcm16Buffer(6_615, 3_000))
        proc.getOutput()
        proc.queueEndOfStream()

        assertEquals(
            "Early EOF with remaining Mix frames must enter SPLICING_B_OVERFLOW",
            MixBridgeAudioProcessor.SplicePhase.SPLICING_B_OVERFLOW,
            proc.getCurrentPhase()
        )
        assertTrue("Expected singleSinkEarlyEof diagnostic", "singleSinkEarlyEof" in diags)

        // Feed next item: first ~2205 frames must still be remaining Mix (12000), not live Item B (1000).
        proc.flush()
        proc.queueInput(pcm16Buffer(4_000, 1_000))
        val out = readShorts(proc.output)
        assertTrue("Expected remaining Mix sample near 12000, got ${out[100 * 2]}", abs(out[100 * 2] - 12_000) <= 2)
    }

    @Test
    fun onAutoTransitionIntoNextItemDoesNotWipeAlreadyCountedNextItemFrames() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        // Already played 2000 frames (~45 ms) of Item B while SPLICING_B_OVERFLOW is still running
        // (queueEndOfStream left 4410 - 441 = 3969 frames in overflow).
        val plan1Overflow = makePlan(
            sampleValue = 9_000,
            mixTotalFrames44k = 4_410,
            totalFrames44k = 4_410,
            triggerPosAMs = 0L,
            fullDurAMs = 100L,
            overshootMs = 90L
        )
        proc.armPlan(plan1Overflow, currentFallbackPosMs = 0L)
        proc.queueInput(pcm16Buffer(441, 1_000))
        proc.getOutput()
        proc.queueEndOfStream()
        proc.flush()

        proc.queueInput(pcm16Buffer(2_000, 500))
        proc.getOutput()
        // Now onAutoTransitionIntoNextItem arrives late while awaitingNextItem is already false:
        // must NOT wipe the 2000 frames already counted in Item B.
        proc.onAutoTransitionIntoNextItem()
        // Drain remaining 1969 overflow + 441 xfade = 2410 frames => total Item B frames = 4410 (100 ms)
        proc.queueInput(pcm16Buffer(2_500, 500))
        proc.getOutput()
        assertEquals(MixBridgeAudioProcessor.SplicePhase.IDLE, proc.getCurrentPhase())

        // Arm next plan triggering at 150 ms (6615 frames); already counted ~4500 => needs ~2115 more frames.
        val plan2 = makePlan(
            sampleValue = -11_000,
            mixTotalFrames44k = 2_205,
            totalFrames44k = 2_205,
            triggerPosAMs = 150L,
            fullDurAMs = 500L,
            activeClipOffsetMsA = 0L
        )
        proc.armPlan(plan2, currentFallbackPosMs = null)
        proc.queueInput(pcm16Buffer(3_000, 500))
        val out = readShorts(proc.output)
        assertTrue(
            "Expected plan2 trigger at 2115 frames (no wiped counter), got ${out[2_115 * 2]}",
            abs(out[2_115 * 2] + 11_000) <= 2
        )
    }

    @Test
    fun armPlanResyncsAnchorWhenTrackedFrameDriftsAfterUnanchoredFlush() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        val diags = mutableListOf<String>()
        proc.setDiagnosticCallback { event, _ -> diags.add(event) }

        // Advance 500 ms then flush without onUserSeek, then feed 50 ms so trackedMs=50 (non-zero drift > 400 ms).
        proc.queueInput(pcm16Buffer(22_050, 500))
        proc.getOutput()
        proc.flush()
        proc.queueInput(pcm16Buffer(2_205, 500))
        proc.getOutput()

        val plan = makePlan(sampleValue = -14_000, triggerPosAMs = 650L, fullDurAMs = 1_000L)
        proc.armPlan(plan, currentFallbackPosMs = 550L)
        assertTrue("Expected singleSinkAnchorResync diagnostic", "singleSinkAnchorResync" in diags)
        proc.queueInput(pcm16Buffer(6_615, 500)) // 150 ms => crosses 650 ms at frame 4410
        val out = readShorts(proc.output)
        assertTrue("Expected splice triggered at +100 ms, got ${out[4_410 * 2]}", abs(out[4_410 * 2] + 14_000) <= 2)
    }

    @Test
    fun safetyTailExhaustionEmitsDiagnosticOnce() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        val diags = mutableListOf<String>()
        proc.setDiagnosticCallback { event, _ -> diags.add(event) }

        val plan = makePlan(
            sampleValue = 16_000,
            mixTotalFrames44k = 441,
            totalFrames44k = 441,
            triggerPosAMs = 100L,
            fullDurAMs = 110L
        )
        proc.armPlan(plan, currentFallbackPosMs = 0L)
        proc.queueInput(pcm16Buffer(10_000, 1_000)) // well past 4410 + 441
        proc.getOutput()
        assertEquals(1, diags.count { it == "singleSinkSafetyExhausted" })
    }

    @Test
    fun armPlanDoesNotPullTrackedFrameBackwardForNormalAudioTrackBufferLag() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        val diags = mutableListOf<String>()
        proc.setDiagnosticCallback { event, _ -> diags.add(event) }

        // Simulate MediaCodecAudioRenderer queued 3900 ms while speaker position lags ~489 ms at 3411 ms.
        proc.queueInput(pcm16Buffer((44_100 * 3.9).toInt(), 500))
        proc.getOutput()

        val plan = makePlan(sampleValue = -12_000, triggerPosAMs = 4_000L, fullDurAMs = 5_000L)
        proc.armPlan(plan, currentFallbackPosMs = 3_411L)
        assertFalse("Must NOT resync backward on normal AudioTrack buffer lag", "singleSinkAnchorResync" in diags)

        // Feeding 150 ms must trigger at +100 ms (4410 frames), NOT at +589 ms.
        proc.queueInput(pcm16Buffer(6_615, 500))
        val out = readShorts(proc.output)
        assertTrue(
            "Expected splice at +100 ms (frame 4410), got ${out[4_410 * 2]}",
            abs(out[4_410 * 2] + 12_000) <= 2
        )
    }

    @Test
    fun armPlanIgnoresSmallTimestampJitterBehindFallback() {
        val proc = MixBridgeAudioProcessor()
        val fmt = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        proc.configure(fmt)
        proc.flush()

        val diags = mutableListOf<String>()
        proc.setDiagnosticCallback { event, _ -> diags.add(event) }

        proc.queueInput(pcm16Buffer(44_100, 500)) // trackedMs = 1000
        proc.getOutput()

        val plan = makePlan(sampleValue = -9_000, triggerPosAMs = 1_100L, fullDurAMs = 2_000L)
        // Simulate 120 ms forward interpolation jitter on ExoPlayer timestamp (1120 vs tracked 1000).
        proc.armPlan(plan, currentFallbackPosMs = 1_120L)
        assertFalse("Must NOT resync on small 120 ms timestamp jitter", "singleSinkAnchorResync" in diags)
    }
}
