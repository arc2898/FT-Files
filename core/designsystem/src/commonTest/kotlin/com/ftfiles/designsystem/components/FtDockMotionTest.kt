package com.ftfiles.designsystem.components

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FtDockMotionTest {
    @Test
    fun `stagger is non-negative monotonic and bounded by Doherty threshold`() {
        val delays = (0 until 30).map { FtDockMotion.staggerDelayMillis(it) }
        assertEquals(0L, delays.first())
        assertTrue(delays.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(delays.all { it >= 0L })
        assertTrue(delays.last() <= FtDockMotion.DohertyThresholdMillis)
        assertTrue(delays.all { FtDockMotion.responseWithinDohertyThreshold(it + FtDockMotion.QuickFeedbackMillis) })
        assertEquals(0L, FtDockMotion.staggerDelayMillis(-3))
    }

    @Test
    fun `squash and stretch pairs preserve approximate volume`() {
        val squashVolume = FtDockMotion.SquashScaleX * FtDockMotion.SquashScaleY
        val stretchVolume = FtDockMotion.StretchScaleX * FtDockMotion.StretchScaleY
        val flingVolume = FtDockMotion.FlingSquashScaleX * FtDockMotion.FlingSquashScaleY
        assertTrue(abs(squashVolume - 1f) < 0.02f)
        assertTrue(abs(stretchVolume - 1f) < 0.02f)
        assertTrue(abs(flingVolume - 1f) < 0.02f)
        assertTrue(FtDockMotion.ExaggeratedSelectionScale > 1f)
        assertTrue(FtDockMotion.EntranceScale < 1f)
    }

    @Test
    fun `rubber banding is symmetric resistant bounded and invalid-safe`() {
        assertEquals(0f, FtDockMotion.rubberBand(0f), 0f)
        assertEquals(0f, FtDockMotion.rubberBand(Float.NaN), 0f)
        assertEquals(0f, FtDockMotion.rubberBand(Float.POSITIVE_INFINITY), 0f)
        val small = FtDockMotion.rubberBand(10f, 96f)
        val large = FtDockMotion.rubberBand(1000f, 96f)
        assertTrue(small in 0f..96f)
        assertTrue(large in 0f..96f)
        assertTrue(large > small)
        assertTrue(large < 96f)
        assertEquals(-large, FtDockMotion.rubberBand(-1000f, 96f), 0.0001f)
        assertEquals(0f, FtDockMotion.rubberBand(10f, 0f), 0f)
    }
}
