package com.spofy.app.data

import com.spofy.app.audio.dsp.SpofyAudioProcessor
import com.spofy.app.audio.studio.DualDeckStudioEngine
import com.spofy.app.audio.studio.EqTransitionStyle
import com.spofy.app.audio.studio.TransitionCurveMath
import com.spofy.app.data.db.SourceType
import com.spofy.app.data.db.SyncTier
import com.spofy.app.data.db.TrackEntity
import com.spofy.app.ui.PlaylistAddPolicy
import com.spofy.app.ui.lyrics.LrcParser
import com.spofy.app.ui.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpofyV2ParityAndPerfTest {

    @Test
    fun findActiveLyricIndex_matchesLinearScanAcrossAllEdges() {
        val lines = listOf(
            LyricLine(1000L, 4000L, "Line 1"),
            LyricLine(4000L, 8000L, "Line 2"),
            LyricLine(8000L, 12000L, "Line 3"),
            LyricLine(12000L, 16000L, "Line 4"),
            LyricLine(16000L, 20000L, "Line 5")
        )
        assertEquals(-1, LrcParser.findActiveLyricIndex(emptyList(), 5000L))
        val probes = listOf(0L, 999L, 1000L, 2500L, 3999L, 4000L, 7999L, 8000L, 12000L, 15999L, 16000L, 99999L)
        for (pos in probes) {
            val expected = lines.indexOfLast { pos >= it.startMs }
            val actual = LrcParser.findActiveLyricIndex(lines, pos)
            assertEquals("Mismatch at pos=$pos", expected, actual)
        }
    }

    @Test
    fun camelotKeyEstimationAndSortOrdering_areDeterministicAndValid() {
        val t1 = TrackEntity(
            id = "yt:abc",
            sourceType = SourceType.YT_MUSIC,
            externalId = "abc",
            title = "Track One",
            artist = "Artist A",
            durationMs = 180_000L,
            codec = "OPUS",
            sampleRateHz = 48_000,
            bitDepth = 16,
            bitrateKbps = 128,
            isLossless = false,
            streamOrUri = "https://music.youtube.com/watch?v=abc",
            updatedAtMs = 1L
        )
        val (bpm1, key1) = DualDeckStudioEngine.estimateBpmAndCamelotKey(t1)
        val (bpm2, key2) = DualDeckStudioEngine.estimateBpmAndCamelotKey(t1)
        assertEquals(bpm1, bpm2)
        assertEquals(key1, key2)
        assertTrue("BPM out of expected range: $bpm1", bpm1 in 600..2000)
        assertTrue("Invalid Camelot key: $key1", key1.matches(Regex("""^(1[0-2]|[1-9])[AB]$""")))

        assertTrue(
            DualDeckStudioEngine.parseCamelotSortScore("1A") <
                DualDeckStudioEngine.parseCamelotSortScore("12A")
        )
        assertTrue(
            DualDeckStudioEngine.parseCamelotSortScore("12A") <
                DualDeckStudioEngine.parseCamelotSortScore("1B")
        )
        assertEquals(999, DualDeckStudioEngine.parseCamelotSortScore(null))
    }

    @Test
    fun audioProcessor_flatBypassFastPath_instantiatesAndUpdatesCleanly() {
        val proc = SpofyAudioProcessor()
        proc.updateSettings(
            eqTenthsDb = listOf(0, 0, 0, 0, 0),
            loudnessNorm = false,
            dspBypass = true,
            vocalReductionPct = 0
        )
        proc.updateSettings(
            eqTenthsDb = listOf(30, 0, -20, 10, 40),
            loudnessNorm = true,
            dspBypass = false,
            vocalReductionPct = 50
        )
        assertEquals(44_100, proc.activeSampleRateHz)
        assertEquals(2, proc.activeChannelCount)
    }

    @Test
    fun detectCamelotKeyFromMono_identifiesCMajorAndAMinorTriads() {
        val sr = 22_050
        val count = sr * 2
        val cMajor = FloatArray(count) { i ->
            val t = i.toDouble() / sr
            ((sin(2.0 * PI * 261.63 * t) + sin(2.0 * PI * 329.63 * t) + sin(2.0 * PI * 392.00 * t)) / 3.0).toFloat()
        }
        val aMinor = FloatArray(count) { i ->
            val t = i.toDouble() / sr
            ((sin(2.0 * PI * 220.00 * t) + sin(2.0 * PI * 261.63 * t) + sin(2.0 * PI * 329.63 * t)) / 3.0).toFloat()
        }
        assertEquals("8B", DualDeckStudioEngine.detectCamelotKeyFromMono(cMajor, sr))
        assertEquals("8A", DualDeckStudioEngine.detectCamelotKeyFromMono(aMinor, sr))
    }

    @Test
    fun threeBandFadeEq_outputsDistinctMidHighAndHighCurves() {
        val pt = TransitionCurveMath.evalEq(EqTransitionStyle.THREE_BAND_FADE, 0.25f, 8, 0.5f)
        assertTrue(pt.curveA in 0f..1f && pt.curveB in 0f..1f)
        assertTrue(pt.midHighOutA in 0f..1f && pt.midHighInB in 0f..1f)
        assertTrue(pt.highOutA in 0f..1f && pt.highInB in 0f..1f)
        assertTrue("Expected distinct mid/high Deck A gains at p=0.25", pt.midHighOutA != pt.highOutA)
        assertTrue("Expected distinct bass/mid Deck A gains at p=0.25", pt.curveA != pt.midHighOutA)
        assertTrue("Expected distinct mid/high Deck B gains at p=0.25", pt.midHighInB != pt.highInB)
    }

    @Test
    fun audioProcessor_setTrackLoudness_handlesNormalAndPeakLimitedInputs() {
        val proc = SpofyAudioProcessor()
        proc.setTrackLoudness(-14f, 0.89f)
        proc.setTrackLoudness(-6f, 1.2f)
        proc.setTrackLoudness(-24f, 0.25f)
        assertEquals(44_100, proc.activeSampleRateHz)
        assertEquals(2, proc.activeChannelCount)
    }

    private fun sampleTrack(id: String, title: String = id, artist: String = "Artist"): TrackEntity = TrackEntity(
        id = id,
        sourceType = SourceType.YT_MUSIC,
        externalId = id,
        title = title,
        artist = artist,
        durationMs = 180_000L,
        codec = "OPUS",
        sampleRateHz = 48_000,
        bitDepth = 16,
        bitrateKbps = 128,
        isLossless = false,
        streamOrUri = "https://music.youtube.com/watch?v=$id",
        updatedAtMs = 1L
    )

    @Test
    fun playlistAddPolicy_filtersExistingAndDeduplicates() {
        val candidates = listOf(
            sampleTrack("yt:1", "A"),
            sampleTrack("yt:2", "B"),
            sampleTrack("yt:2", "B dup"),
            sampleTrack("yt:3", "C")
        )
        val result = PlaylistAddPolicy.filterAvailableTracks(candidates, setOf("yt:1"))
        assertEquals(listOf("yt:2", "yt:3"), result.map { it.id })
    }

    @Test
    fun playlistAddPolicy_blendsRecommendationsWithoutDuplicatesOrExisting() {
        val seeds = (1..10).map { sampleTrack("seed:$it", "Seed $it") }
        val pool = (1..10).map { sampleTrack("pool:$it", "Pool $it") } + listOf(seeds.first())
        val existing = setOf("seed:2", "pool:3")

        val recs = PlaylistAddPolicy.blendRecommendations(
            seedTracks = seeds,
            discoveryPool = pool,
            existingIds = existing,
            limit = 12,
            randomSeed = 42L
        )
        assertEquals(12, recs.size)
        assertEquals(12, recs.map { it.id }.toSet().size)
        assertTrue(recs.none { it.id in existing })
    }

    @Test
    fun playlistAddPolicy_enforces500msCooldown() {
        assertTrue(PlaylistAddPolicy.canTriggerAction(lastActionMs = 0L, nowMs = 100L))
        assertTrue(!PlaylistAddPolicy.canTriggerAction(lastActionMs = 1_000L, nowMs = 1_200L))
        assertTrue(!PlaylistAddPolicy.canTriggerAction(lastActionMs = 1_000L, nowMs = 1_499L))
        assertTrue(PlaylistAddPolicy.canTriggerAction(lastActionMs = 1_000L, nowMs = 1_500L))
    }

    @Test
    fun lrcParser_denseMultiTimestamp_capsExpandedLinesAndRunsInLinearTime() {
        val sb = StringBuilder()
        // 1000 raw lines x 10 timestamps = 10,000 expanded lines (> MAX_LYRIC_LINES * 4 = 8000)
        for (i in 0 until 1000) {
            for (rep in 0 until 10) {
                val totalSec = i + rep * 2
                val mm = totalSec / 60
                val ss = totalSec % 60
                sb.append("[%02d:%02d.00]".format(mm, ss))
            }
            sb.append("Dense line ").append(i).append('\n')
        }
        val raw = sb.toString()
        val startNs = System.nanoTime()
        val parsed = LrcParser.parse(raw)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        assertEquals(LrcParser.MAX_EXPANDED_LYRIC_LINES, parsed.lines.size)
        assertTrue("Expected linear parse time < 2000ms, got ${elapsedMs}ms", elapsedMs < 2_000L)

        // Verify sorting and next-distinct-start endMs invariant in linear time
        val distinctStarts = parsed.lines.map { it.startMs }.distinct()
        var distinctIdx = 0
        for (i in parsed.lines.indices) {
            val cur = parsed.lines[i]
            if (i > 0) {
                assertTrue("Lines not sorted at idx=$i", cur.startMs >= parsed.lines[i - 1].startMs)
            }
            while (distinctIdx < distinctStarts.size && distinctStarts[distinctIdx] <= cur.startMs) {
                distinctIdx++
            }
            val expectedNext = if (distinctIdx < distinctStarts.size) {
                distinctStarts[distinctIdx]
            } else {
                cur.startMs + 4000L
            }
            assertEquals(
                "endMs mismatch at idx=$i startMs=${cur.startMs}",
                maxOf(cur.startMs + 250L, expectedNext),
                cur.endMs
            )
        }
    }

    @Test
    fun lrcParser_appliesOffsetTagEvenWhenPlacedAfterLyricLines() {
        val rawPos = """
            [00:01.00]Line A
            [00:04.20]Line B
            [offset:+500]
        """.trimIndent()
        val parsedPos = LrcParser.parse(rawPos)
        assertEquals(2, parsedPos.lines.size)
        assertEquals(500L, parsedPos.lines[0].startMs)
        assertEquals(3_700L, parsedPos.lines[1].startMs)

        val rawClamp = """
            [00:00.20]Clamped
            [00:02.00]Next
            [offset:+500]
        """.trimIndent()
        val parsedClamp = LrcParser.parse(rawClamp)
        assertEquals(0L, parsedClamp.lines[0].startMs)
        assertEquals(1_500L, parsedClamp.lines[1].startMs)

        val rawNeg = """
            [00:01.00]<00:01.00>Hello <00:01.40>world
            [offset:-300]
        """.trimIndent()
        val parsedNeg = LrcParser.parse(rawNeg)
        assertEquals(1, parsedNeg.lines.size)
        assertEquals(1_300L, parsedNeg.lines[0].startMs)
        assertEquals(1_300L, parsedNeg.lines[0].words[0].startMs)
        assertEquals(1_700L, parsedNeg.lines[0].words[1].startMs)
    }

    @Test
    fun lrcParser_handles1200SingleLineTagsWithoutStackOverflowAndCapsPerLine() {
        val raw = "[00:01.00]".repeat(1200) + "Chorus line"
        val parsed = LrcParser.parse(raw)
        assertEquals(SyncTier.LINE, parsed.tier)
        assertEquals(LrcParser.MAX_TAGS_PER_LINE, parsed.lines.size)
        assertTrue(parsed.lines.all { it.text == "Chorus line" && it.startMs == 1_000L })
    }

    @Test
    fun lrcParser_caps498KbElrcWordBombAt16000WordsWithoutOom() {
        val token = "<00:01.00>a"
        val repeatCount = (498 * 1024 - 16) / token.length
        val raw = "[00:01.00]" + token.repeat(repeatCount)
        assertTrue(raw.toByteArray(Charsets.UTF_8).size <= LrcParser.MAX_LYRIC_BYTES)

        val parsed = LrcParser.parse(raw)
        val totalWords = parsed.lines.sumOf { it.words.size }
        assertEquals(SyncTier.WORD, parsed.tier)
        assertTrue("Expected <= ${LrcParser.MAX_TOTAL_LYRIC_WORDS} words, got $totalWords", totalWords <= LrcParser.MAX_TOTAL_LYRIC_WORDS)
        assertEquals(LrcParser.MAX_TOTAL_LYRIC_WORDS, totalWords)
    }

    @Test
    fun lrcParser_clampsExtremeOffsetAndAvoidsGhostWordTierAndTagLeaks() {
        val minOffsetRaw = "[offset:${Long.MIN_VALUE}]\n[00:01.00]Safe line"
        val minParsed = LrcParser.parse(minOffsetRaw)
        assertEquals(SyncTier.LINE, minParsed.tier)
        assertEquals(1, minParsed.lines.size)
        assertEquals(1_000L + LrcParser.MAX_OFFSET_MS, minParsed.lines[0].startMs)

        val ghostRaw = "[00:01.00]<00:01.00><00:01.50>   \n[00:02.00]Normal line"
        val ghostParsed = LrcParser.parse(ghostRaw)
        assertEquals(SyncTier.LINE, ghostParsed.tier)
        assertEquals(1, ghostParsed.lines.size)
        assertEquals("Normal line", ghostParsed.lines[0].text)

        val blankSyncedOnly = "[00:01.00]   \n[00:02.00]\t"
        val blankParsed = LrcParser.parse(blankSyncedOnly)
        assertEquals(SyncTier.NONE, blankParsed.tier)
        assertTrue(blankParsed.lines.isEmpty())

        val leadingBeforeStart = LrcParser.parse("[00:10.00]Intro <00:09.50>word")
        assertEquals(SyncTier.WORD, leadingBeforeStart.tier)
        assertEquals(2, leadingBeforeStart.lines[0].words.size)
        assertEquals(9_500L, leadingBeforeStart.lines[0].words[0].startMs)
        assertEquals(9_500L, leadingBeforeStart.lines[0].words[0].endMs)
        assertEquals(9_500L, leadingBeforeStart.lines[0].words[1].startMs)
    }
}
