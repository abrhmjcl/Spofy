package com.spofy.app.ui.screens

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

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

/**
 * Abstract, non-repeating C2-smooth motion engine for 4 pure color trails dancing behind Mix covers.
 * Uses zero per-frame allocations, irrational frequency ratios (never loops), cubic-ramped curved
 * edge banking (no bounce), and tangential swirl avoidance (no sharp collision kink).
 */
internal class MixTrailDancerEngine(seed: Int) {

    class DancerState {
        var x: Float = 0.5f
        var y: Float = 0.35f
        var theta: Float = 0f
        var omega: Float = 0f
        var speed: Float = 0.26f
        var phaseX: Float = 0f
        var phaseY: Float = 0f
        var freqScale: Float = 1f

        val trailX = FloatArray(TRAIL_CAPACITY)
        val trailY = FloatArray(TRAIL_CAPACITY)
        var trailHead: Int = 0
        var trailCount: Int = 0

        fun getTrailX(ageFromTail: Int): Float {
            val start = (trailHead - trailCount + TRAIL_CAPACITY) % TRAIL_CAPACITY
            return trailX[(start + ageFromTail) % TRAIL_CAPACITY]
        }

        fun getTrailY(ageFromTail: Int): Float {
            val start = (trailHead - trailCount + TRAIL_CAPACITY) % TRAIL_CAPACITY
            return trailY[(start + ageFromTail) % TRAIL_CAPACITY]
        }

        internal fun pushSample(px: Float, py: Float) {
            trailX[trailHead] = px
            trailY[trailHead] = py
            trailHead = (trailHead + 1) % TRAIL_CAPACITY
            if (trailCount < TRAIL_CAPACITY) trailCount++
        }

        internal fun clearTrail(px: Float, py: Float) {
            trailHead = 0
            trailCount = 0
            pushSample(px, py)
        }
    }

    val dancers: Array<DancerState> = Array(DANCER_COUNT) { DancerState() }
    var elapsedSec: Float = 0f
        private set
    private var sampleAccumSec: Float = 0f

    init {
        reset(seed)
    }

    fun reset(seed: Int) {
        elapsedSec = 0f
        sampleAccumSec = 0f
        val s = abs(seed.toLong() % 10_000L).toFloat() / 10_000f
        val basePhase = s * TWO_PI

        // Dancers 0,1 (Album A) enter gracefully from left; dancers 2,3 (Album B) from right.
        val initX = floatArrayOf(0.18f, 0.23f, 0.82f, 0.77f)
        val initY = floatArrayOf(0.24f, 0.48f, 0.27f, 0.50f)
        val initTheta = floatArrayOf(0.22f, -0.34f, PI.toFloat() - 0.28f, PI.toFloat() + 0.30f)
        val speeds = floatArrayOf(0.25f, 0.28f, 0.24f, 0.27f)
        val freqScales = floatArrayOf(0.94f, 1.07f, 1.02f, 0.91f)

        for (i in 0 until DANCER_COUNT) {
            val d = dancers[i]
            d.x = initX[i] + sin(basePhase + i * PHI) * 0.025f
            d.y = initY[i] + cos(basePhase + i * SQRT2) * 0.03f
            d.theta = initTheta[i]
            d.omega = 0f
            d.speed = speeds[i]
            d.phaseX = basePhase + i * 1.91f
            d.phaseY = basePhase * SQRT2 + i * 2.57f
            d.freqScale = freqScales[i]
            d.clearTrail(d.x, d.y)
        }
    }

    fun step(rawDtSec: Float) {
        val dt = rawDtSec.coerceIn(0.001f, 0.033f)
        elapsedSec += dt
        sampleAccumSec += dt
        val t = elapsedSec
        val omegaSmooth = 1f - exp(-5.2f * dt)

        for (i in 0 until DANCER_COUNT) {
            val d = dancers[i]
            val fs = d.freqScale

            // Smooth aperiodic target flow using irrational ratios so paths dance without repeating.
            val ax = t * fs * 0.58f + d.phaseX
            val ay = t * fs * 0.47f + d.phaseY
            var fx = cos(ax) * 0.62f + sin(ay * PHI + 0.8f) * 0.44f + cos(t * SQRT3 * 0.31f + i * 1.3f) * 0.26f
            var fy = sin(ay) * 0.58f + cos(ax * SQRT2 - 0.5f) * 0.42f + sin(t * E_HALF * 0.33f - i * 1.7f) * 0.24f

            // Gentle central gravity ribbon pulls all 4 dancers across the split behind the two covers.
            val toCx = 0.50f - d.x
            val toCy = 0.36f - d.y
            fx += toCx * 0.85f
            fy += toCy * 1.05f

            // Soft curved banking near canvas margins (zero reflection bounce!).
            if (d.x < MARGIN_LEFT) {
                val u = ((MARGIN_LEFT - d.x) / MARGIN_LEFT).coerceIn(0f, 1f)
                val w = u * u * u
                fx += w * 3.4f
                fy += (if (d.y < 0.36f) 1f else -1f) * w * 1.15f
            } else if (d.x > MARGIN_RIGHT) {
                val u = ((d.x - MARGIN_RIGHT) / (1f - MARGIN_RIGHT)).coerceIn(0f, 1f)
                val w = u * u * u
                fx -= w * 3.4f
                fy += (if (d.y < 0.36f) 1f else -1f) * w * 1.15f
            }
            if (d.y < MARGIN_TOP) {
                val u = ((MARGIN_TOP - d.y) / MARGIN_TOP).coerceIn(0f, 1f)
                val w = u * u * u
                fy += w * 3.4f
                fx += (if (d.x < 0.50f) 1f else -1f) * w * 1.15f
            } else if (d.y > MARGIN_BOTTOM) {
                val u = ((d.y - MARGIN_BOTTOM) / (1f - MARGIN_BOTTOM)).coerceIn(0f, 1f)
                val w = u * u * u
                fy -= w * 3.4f
                fx += (if (d.x < 0.50f) 1f else -1f) * w * 1.15f
            }

            // Smooth tangential swirl + soft separation when dancers pass near each other.
            for (j in 0 until DANCER_COUNT) {
                if (i == j) continue
                val other = dancers[j]
                val dx = d.x - other.x
                val dy = d.y - other.y
                val distSq = dx * dx + dy * dy
                if (distSq < SWIRL_RADIUS * SWIRL_RADIUS && distSq > 1e-6f) {
                    val dist = sqrt(distSq)
                    val inv = 1f / dist
                    val nx = dx * inv
                    val ny = dy * inv
                    val u = ((SWIRL_RADIUS - dist) / SWIRL_RADIUS)
                    val w = u * u
                    // Swirl tangentially so they weave around each other smoothly instead of bouncing.
                    fx += (-ny * 1.15f + nx * 0.45f) * w
                    fy += (nx * 1.15f + ny * 0.45f) * w
                }
            }

            val targetTheta = atan2(fy, fx)
            val err = wrapAngleRad(targetTheta - d.theta)
            val desiredOmega = (err * 2.5f).coerceIn(-MAX_OMEGA_RAD_PER_SEC, MAX_OMEGA_RAD_PER_SEC)
            d.omega += (desiredOmega - d.omega) * omegaSmooth
            d.theta = wrapAngleRad(d.theta + d.omega * dt)

            d.x = (d.x + cos(d.theta) * d.speed * dt).coerceIn(0.04f, 0.96f)
            d.y = (d.y + sin(d.theta) * d.speed * dt).coerceIn(0.05f, 0.80f)
        }

        if (sampleAccumSec >= SAMPLE_STEP_SEC) {
            sampleAccumSec -= SAMPLE_STEP_SEC
            if (sampleAccumSec > SAMPLE_STEP_SEC) sampleAccumSec = 0f
            for (i in 0 until DANCER_COUNT) {
                val d = dancers[i]
                d.pushSample(d.x, d.y)
            }
        }
    }

    companion object {
        const val DANCER_COUNT = 4
        const val TRAIL_CAPACITY = 44
        const val SAMPLE_STEP_SEC = 0.016f
        const val MAX_OMEGA_RAD_PER_SEC = 2.4f

        private const val TWO_PI = (2.0 * PI).toFloat()
        private const val PHI = 1.6180339f
        private const val SQRT2 = 1.4142135f
        private const val SQRT3 = 1.7320508f
        private const val E_HALF = 1.3591409f

        private const val MARGIN_LEFT = 0.14f
        private const val MARGIN_RIGHT = 0.86f
        private const val MARGIN_TOP = 0.12f
        private const val MARGIN_BOTTOM = 0.72f
        private const val SWIRL_RADIUS = 0.22f
    }
}

internal fun wrapAngleRad(angle: Float): Float {
    var a = angle
    val twoPi = (2.0 * PI).toFloat()
    val pi = PI.toFloat()
    while (a > pi) a -= twoPi
    while (a < -pi) a += twoPi
    return a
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

internal fun taperFraction(t: Float): Float = t.coerceIn(0f, 1f).pow(1.35f)
