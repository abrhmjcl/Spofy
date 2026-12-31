package com.spofy.app.core.design

/**
 * Pure two-phase interpolation math for the Option 2 (Compact Dock) sliding morph.
 * Phase 1 (p: 1.0 -> 0.44): Koleksi/droplet exit early and Home/Search glide out to their side circles.
 * Phase 2 (p: 0.62 -> 0.0): The single mini-player narrows and drops cleanly into the center gap.
 */
object CompactDockMotion {

    data class Frame(
        val iconExpandedT: Float,
        val miniCollapseT: Float,
        val earlyOutAlpha: Float,
        val navPillAlpha: Float,
        val sideCircleAlpha: Float,
        val skipButtonsAlpha: Float,
        val homeCenterX: Float,
        val searchCenterX: Float
    )

    private fun smoothStep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    fun evaluate(
        expandProgress: Float,
        fullWidthPx: Float,
        circlePx: Float,
        navPadXPx: Float
    ): Frame {
        val p = expandProgress.coerceIn(0f, 1f)
        val safeW = fullWidthPx.coerceAtLeast(1f)
        val circleHalf = circlePx * 0.5f
        val innerNavW = (safeW - navPadXPx * 2f).coerceAtLeast(1f)
        val tabW = innerNavW / 3f

        val expandedHomeCx = navPadXPx + tabW * 0.5f
        val expandedSearchCx = navPadXPx + tabW * 1.5f
        val collapsedHomeCx = circleHalf
        val collapsedSearchCx = (safeW - circleHalf).coerceAtLeast(collapsedHomeCx)

        val iconExpandedT = smoothStep(((p - 0.44f) / 0.52f).coerceIn(0f, 1f))
        val miniCollapseT = smoothStep(((0.62f - p) / 0.62f).coerceIn(0f, 1f))
        val earlyOutAlpha = smoothStep(((p - 0.72f) / 0.24f).coerceIn(0f, 1f))
        val navPillAlpha = smoothStep(((p - 0.56f) / 0.26f).coerceIn(0f, 1f))
        val sideCircleAlpha = smoothStep(((0.62f - p) / 0.24f).coerceIn(0f, 1f))
        val skipButtonsAlpha = ((0.35f - miniCollapseT) / 0.35f).coerceIn(0f, 1f)

        val homeCx = collapsedHomeCx + (expandedHomeCx - collapsedHomeCx) * iconExpandedT
        val searchCx = collapsedSearchCx + (expandedSearchCx - collapsedSearchCx) * iconExpandedT

        return Frame(
            iconExpandedT = iconExpandedT,
            miniCollapseT = miniCollapseT,
            earlyOutAlpha = earlyOutAlpha,
            navPillAlpha = navPillAlpha,
            sideCircleAlpha = sideCircleAlpha,
            skipButtonsAlpha = skipButtonsAlpha,
            homeCenterX = homeCx,
            searchCenterX = searchCx
        )
    }
}
