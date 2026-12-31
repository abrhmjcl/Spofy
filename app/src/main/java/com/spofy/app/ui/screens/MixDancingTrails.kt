package com.spofy.app.ui.screens

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure Kotlin palette extractor returning two distinct luminous ARGB accents for a single album cover.
 * Designed to run on JVM unit tests as well as Android without android.graphics.Color dependencies.
 */
internal fun extractAlbumAccentPairArgb(pixels: IntArray): Pair<Int, Int> {
    if (pixels.isEmpty()) return 0xFFE6ECF2.toInt() to 0xFF7B8FA6.toInt()

    val bucketWeights = FloatArray(12)
    val bucketHueCos = FloatArray(12)
    val bucketHueSin = FloatArray(12)
    val bucketSatSum = FloatArray(12)
    val bucketValSum = FloatArray(12)
    val bucketCount = IntArray(12)

    var totalChromatic = 0
    var sumR = 0f
    var sumG = 0f
    var sumB = 0f
    val hsv = FloatArray(3)
    val twoPiOver360 = (PI / 180.0).toFloat()

    for (argb in pixels) {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        sumR += r
        sumG += g
        sumB += b

        rgbToHsvPure(r, g, b, hsv)
        val h = hsv[0]
        val s = hsv[1]
        val v = hsv[2]
        if (s >= 0.14f && v >= 0.12f) {
            val idx = ((h / 30f).toInt()).coerceIn(0, 11)
            val w = (0.35f + s * 1.4f) * (0.35f + v)
            val rad = h * twoPiOver360
            bucketWeights[idx] += w
            bucketHueCos[idx] += cos(rad) * w
            bucketHueSin[idx] += sin(rad) * w
            bucketSatSum[idx] += s * w
            bucketValSum[idx] += v * w
            bucketCount[idx]++
            totalChromatic++
        }
    }

    val invN = 1f / pixels.size.toFloat()
    rgbToHsvPure(
        (sumR * invN).toInt().coerceIn(0, 255),
        (sumG * invN).toInt().coerceIn(0, 255),
        (sumB * invN).toInt().coerceIn(0, 255),
        hsv
    )
    val avgHue = hsv[0]
    val avgSat = hsv[1]
    val avgVal = hsv[2]

    // Monochrome / near-achromatic cover: preserve warm/cool tint and output luminous + smoky pair.
    if (totalChromatic < max(1, (pixels.size * 0.05f).toInt())) {
        val subtleSat = avgSat.coerceAtMost(0.18f)
        val primaryVal = (if (avgVal >= 0.45f) 0.90f else 0.82f)
        val secondaryVal = (if (avgVal >= 0.45f) 0.56f else 0.48f)
        val primary = hsvToArgbPure(avgHue, subtleSat, primaryVal)
        val secondary = hsvToArgbPure((avgHue + 18f) % 360f, (subtleSat * 1.15f).coerceAtMost(0.22f), secondaryVal)
        return primary to secondary
    }

    var topIdx = 0
    for (i in 1 until 12) {
        if (bucketWeights[i] > bucketWeights[topIdx]) topIdx = i
    }
    val topW = bucketWeights[topIdx].coerceAtLeast(1e-4f)
    val primaryHue = normalizeHue(atan2(bucketHueSin[topIdx], bucketHueCos[topIdx]) * (180f / PI.toFloat()))
    val primaryRawSat = (bucketSatSum[topIdx] / topW)
    val primaryRawVal = (bucketValSum[topIdx] / topW)
    val primaryArgb = hsvToArgbPure(
        h = primaryHue,
        s = primaryRawSat.coerceIn(0.45f, 0.90f),
        v = primaryRawVal.coerceIn(0.68f, 0.96f)
    )

    var secondIdx = -1
    var secondBestW = 0f
    for (i in 0 until 12) {
        if (bucketCount[i] == 0 || i == topIdx) continue
        val candW = bucketWeights[i]
        if (candW < topW * 0.18f) continue
        val candHue = normalizeHue(atan2(bucketHueSin[i], bucketHueCos[i]) * (180f / PI.toFloat()))
        if (hueDistanceDeg(primaryHue, candHue) >= 35f && candW > secondBestW) {
            secondBestW = candW
            secondIdx = i
        }
    }

    val secondaryArgb = if (secondIdx >= 0) {
        val w2 = bucketWeights[secondIdx].coerceAtLeast(1e-4f)
        val h2 = normalizeHue(atan2(bucketHueSin[secondIdx], bucketHueCos[secondIdx]) * (180f / PI.toFloat()))
        hsvToArgbPure(
            h = h2,
            s = (bucketSatSum[secondIdx] / w2).coerceIn(0.42f, 0.88f),
            v = (bucketValSum[secondIdx] / w2).coerceIn(0.56f, 0.90f)
        )
    } else {
        hsvToArgbPure(
            h = (primaryHue + 28f) % 360f,
            s = (primaryRawSat * 0.82f).coerceIn(0.32f, 0.78f),
            v = (primaryRawVal * 0.70f).coerceIn(0.46f, 0.68f)
        )
    }

    return primaryArgb to secondaryArgb
}

/**
 * Resolves 4 distinct trail ARGB colors `[a1, a2, b1, b2]` so two similar/monochrome covers
 * still yield four clearly distinguishable dancing streams.
 */
internal fun resolveFourTrailColorsArgb(
    pairA: Pair<Int, Int>,
    pairB: Pair<Int, Int>
): IntArray {
    var b1 = pairB.first
    var b2 = pairB.second
    val hsvA1 = FloatArray(3)
    val hsvB1 = FloatArray(3)
    val hsvB2 = FloatArray(3)
    rgbToHsvPure((pairA.first ushr 16) and 0xFF, (pairA.first ushr 8) and 0xFF, pairA.first and 0xFF, hsvA1)
    rgbToHsvPure((b1 ushr 16) and 0xFF, (b1 ushr 8) and 0xFF, b1 and 0xFF, hsvB1)
    rgbToHsvPure((b2 ushr 16) and 0xFF, (b2 ushr 8) and 0xFF, b2 and 0xFF, hsvB2)

    val bothLowSat = hsvA1[1] < 0.22f && hsvB1[1] < 0.22f
    val tooClose = hueDistanceDeg(hsvA1[0], hsvB1[0]) < 22f && abs(hsvA1[2] - hsvB1[2]) < 0.14f
    if (bothLowSat && tooClose) {
        b1 = hsvToArgbPure((hsvA1[0] + 185f) % 360f, 0.18f, (hsvA1[2] - 0.16f).coerceIn(0.62f, 0.84f))
        b2 = hsvToArgbPure((hsvA1[0] + 210f) % 360f, 0.20f, 0.42f)
    } else if (tooClose) {
        b1 = hsvToArgbPure((hsvB1[0] + 32f) % 360f, hsvB1[1].coerceIn(0.42f, 0.90f), (hsvB1[2] - 0.12f).coerceIn(0.58f, 0.92f))
        b2 = hsvToArgbPure((hsvB2[0] + 38f) % 360f, hsvB2[1].coerceIn(0.36f, 0.86f), (hsvB2[2] - 0.10f).coerceIn(0.44f, 0.78f))
    }

    return intArrayOf(pairA.first, pairA.second, b1, b2)
}

internal fun hueDistanceDeg(h1: Float, h2: Float): Float {
    val diff = abs(normalizeHue(h1) - normalizeHue(h2))
    return min(diff, 360f - diff)
}

private fun normalizeHue(h: Float): Float {
    var out = h % 360f
    if (out < 0f) out += 360f
    return out
}

internal fun rgbToHsvPure(r: Int, g: Int, b: Int, out: FloatArray) {
    val rf = r / 255f
    val gf = g / 255f
    val bf = b / 255f
    val maxC = max(rf, max(gf, bf))
    val minC = min(rf, min(gf, bf))
    val delta = maxC - minC

    val h = when {
        delta < 1e-6f -> 0f
        maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
        maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
        else -> 60f * (((rf - gf) / delta) + 4f)
    }
    out[0] = normalizeHue(h)
    out[1] = if (maxC < 1e-6f) 0f else delta / maxC
    out[2] = maxC
}

internal fun hsvToArgbPure(h: Float, s: Float, v: Float): Int {
    val hh = normalizeHue(h)
    val ss = s.coerceIn(0f, 1f)
    val vv = v.coerceIn(0f, 1f)
    val c = vv * ss
    val x = c * (1f - abs((hh / 60f) % 2f - 1f))
    val m = vv - c
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        hh < 60f -> { r1 = c; g1 = x; b1 = 0f }
        hh < 120f -> { r1 = x; g1 = c; b1 = 0f }
        hh < 180f -> { r1 = 0f; g1 = c; b1 = x }
        hh < 240f -> { r1 = 0f; g1 = x; b1 = c }
        hh < 300f -> { r1 = x; g1 = 0f; b1 = c }
        else -> { r1 = c; g1 = 0f; b1 = x }
    }
    val ri = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
    val gi = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
    val bi = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
}
