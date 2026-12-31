package com.spofy.app.ui

import com.spofy.app.ui.screens.extractAlbumAccentPairArgb
import com.spofy.app.ui.screens.hueDistanceDeg
import com.spofy.app.ui.screens.resolveFourTrailColorsArgb
import com.spofy.app.ui.screens.rgbToHsvPure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixDancingTrailsTest {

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
}
