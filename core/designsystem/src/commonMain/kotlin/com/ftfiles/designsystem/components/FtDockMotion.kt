package com.ftfiles.designsystem.components

/** Shared motion principles for responsive, interruptible dock animation. */
object FtDockMotion {
    /** Doherty threshold: perceived response should stay below ~400 ms. */
    const val DohertyThresholdMillis = 400L
    const val QuickFeedbackMillis = 100L
    const val StaggerStepMillis = 34L
    const val StaggerMaxMillis = 180L
    const val SkeletonShimmerMillis = 1_100

    /** Entrance exaggeration while retaining readable size at rest. */
    const val EntranceScale = 0.88f
    const val ExaggeratedSelectionScale = 1.14f

    /** Volume-preserving squash + stretch on press/fling. */
    const val SquashScaleX = 0.90f
    const val SquashScaleY = 1.12f
    const val StretchScaleX = 1.12f
    const val StretchScaleY = 0.90f
    const val FlingSquashScaleX = 1.16f
    const val FlingSquashScaleY = 1f / FlingSquashScaleX
    const val RubberBandFactor = 0.32f
    const val FlingMinVelocity = 700f

    fun staggerDelayMillis(index: Int): Long =
        (index.coerceAtLeast(0) * StaggerStepMillis)
            .coerceAtMost(StaggerMaxMillis)
            .coerceAtMost(DohertyThresholdMillis - QuickFeedbackMillis)

    fun responseWithinDohertyThreshold(durationMillis: Long): Boolean =
        durationMillis in 0..DohertyThresholdMillis

    fun rubberBand(distancePx: Float, limitPx: Float = 96f): Float {
        if (!distancePx.isFinite() || distancePx == 0f) return 0f
        if (limitPx <= 0f) return 0f
        val sign = if (distancePx < 0f) -1f else 1f
        val absDistance = kotlin.math.abs(distancePx)
        // Asymptotic rubber banding: increasingly resistant, never teleports past limit.
        return sign * (limitPx * (1f - kotlin.math.exp(-absDistance * RubberBandFactor / limitPx)))
    }
}
