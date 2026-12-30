package com.spofy.app.ui

import com.spofy.app.ui.screens.MixTrailDancerEngine
import com.spofy.app.ui.screens.extractAlbumAccentPairArgb
import com.spofy.app.ui.screens.hueDistanceDeg
import com.spofy.app.ui.screens.resolveFourTrailColorsArgb
import com.spofy.app.ui.screens.rgbToHsvPure
import com.spofy.app.ui.screens.wrapAngleRad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class MixDancingTrailsTest {

    @Test
    fun `engine keeps strictly four dancers with zero bounce and smooth bounded heading turns over 10 seconds`() {
        val engine = MixTrailDancerEngine(seed = 42)
        assertEquals(4, MixTrailDancerEngine.DANCER_COUNT)
        assertEquals(4, engine.dancers.size)

        val prevThetas = FloatArray(MixTrailDancerEngine.DANCER_COUNT) { engine.dancers[it].theta }
        var maxTurnRad = 0f
        val dt = 1f / 60f

        var snap2s: FloatArray? = null
        var snap5s: FloatArray? = null
        var snap8s: FloatArray? = null

        for (frame in 1..600) {
            engine.step(dt)
            for (i in 0 until MixTrailDancerEngine.DANCER_COUNT) {
                val d = engine.dancers[i]
                assertTrue("x finite at frame $frame", d.x.isFinite())
                assertTrue("y finite at frame $frame", d.y.isFinite())
                assertTrue("x in bounds: ${d.x}", d.x in 0f..1f)
                assertTrue("y in bounds: ${d.y}", d.y in 0f..1f)

                val turn = abs(wrapAngleRad(d.theta - prevThetas[i]))
                if (turn > maxTurnRad) maxTurnRad = turn
                prevThetas[i] = d.theta

                for (k in 0 until d.trailCount) {
                    val tx = d.getTrailX(k)
                    val ty = d.getTrailY(k)
                    assertTrue("trail x valid", tx.isFinite() && tx in 0f..1f)
                    assertTrue("trail y valid", ty.isFinite() && ty in 0f..1f)
                }
            }
            when (frame) {
                120 -> snap2s = snapshotPositions(engine)
                300 -> snap5s = snapshotPositions(engine)
                480 -> snap8s = snapshotPositions(engine)
            }
        }

        assertTrue("Expected smooth heading turn <= 0.08 rad/frame, got $maxTurnRad", maxTurnRad <= 0.08f)
        assertTrue("Expected non-repeating motion between t=2s and t=5s", meanDisplacement(snap2s!!, snap5s!!) > 0.05f)
        assertTrue("Expected non-repeating motion between t=5s and t=8s", meanDisplacement(snap5s, snap8s!!) > 0.05f)
        assertTrue("Expected non-repeating motion between t=2s and t=8s", meanDisplacement(snap2s, snap8s) > 0.05f)
    }

    @Test
    fun `different pair seeds yield distinct dancing trajectories`() {
        val e1 = MixTrailDancerEngine(seed = 101)
        val e2 = MixTrailDancerEngine(seed = 909)
        repeat(180) {
            e1.step(1f / 60f)
            e2.step(1f / 60f)
        }
        val disp = meanDisplacement(snapshotPositions(e1), snapshotPositions(e2))
        assertTrue("Expected distinct trajectories for different seeds, got $disp", disp > 0.05f)
    }

    @Test
    fun `album palette extractor tracks vivid album color changes and handles monochrome covers`() {
        val redGold = IntArray(256) { i ->
            if (i < 160) 0xFFE53935.toInt() else 0xFFFFC107.toInt()
        }
        val blueCyan = IntArray(256) { i ->
            if (i < 160) 0xFF1E88E5.toInt() else 0xFF00BCD4.toInt()
        }
        val monoA = IntArray(256) { i ->
            val v = 175 + (i % 40)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val monoB = IntArray(256) { i ->
            val v = 95 + (i % 45)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }

        val pairRG = extractAlbumAccentPairArgb(redGold)
        val pairBC = extractAlbumAccentPairArgb(blueCyan)
        val hsvR = FloatArray(3)
        val hsvB = FloatArray(3)
        rgbToHsvPure((pairRG.first ushr 16) and 0xFF, (pairRG.first ushr 8) and 0xFF, pairRG.first and 0xFF, hsvR)
        rgbToHsvPure((pairBC.first ushr 16) and 0xFF, (pairBC.first ushr 8) and 0xFF, pairBC.first and 0xFF, hsvB)

        assertTrue("Expected distinct hues between red/gold and blue/cyan covers", hueDistanceDeg(hsvR[0], hsvB[0]) > 90f)
        assertTrue("Expected red primary hue near 0/360, got ${hsvR[0]}", hsvR[0] < 35f || hsvR[0] > 325f)
        assertTrue("Expected blue primary hue in 175..245, got ${hsvB[0]}", hsvB[0] in 175f..245f)

        val pairMA = extractAlbumAccentPairArgb(monoA)
        val pairMB = extractAlbumAccentPairArgb(monoB)
        assertTrue("Mono pair colors must be opaque", (pairMA.first ushr 24) == 0xFF && (pairMA.second ushr 24) == 0xFF)
        assertTrue("Mono pair must contrast internally", pairMA.first != pairMA.second)

        val fourMono = resolveFourTrailColorsArgb(pairMA, pairMB)
        assertEquals(4, fourMono.size)
        assertTrue("Four mono colors must stay opaque", fourMono.all { (it ushr 24) == 0xFF })
        assertTrue("Album A and B mono primaries must remain distinguishable", fourMono[0] != fourMono[2])
    }

    private fun snapshotPositions(engine: MixTrailDancerEngine): FloatArray {
        val out = FloatArray(MixTrailDancerEngine.DANCER_COUNT * 2)
        for (i in 0 until MixTrailDancerEngine.DANCER_COUNT) {
            out[i * 2] = engine.dancers[i].x
            out[i * 2 + 1] = engine.dancers[i].y
        }
        return out
    }

    private fun meanDisplacement(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        val count = a.size / 2
        for (i in 0 until count) {
            sum += hypot(a[i * 2] - b[i * 2], a[i * 2 + 1] - b[i * 2 + 1])
        }
        return sum / count.toFloat()
    }
}
