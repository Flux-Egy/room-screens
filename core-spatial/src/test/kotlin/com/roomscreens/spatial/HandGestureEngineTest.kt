package com.roomscreens.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandGestureEngineTest {

    private fun pinchHand(): List<LandmarkPoint> {
        val pts = MutableList(21) { LandmarkPoint(0.5f, 0.7f, 0f) }
        pts[0] = LandmarkPoint(0.5f, 0.7f, 0f)
        pts[12] = LandmarkPoint(0.5f, 0.4f, 0f) // handScale = 0.30
        pts[4] = LandmarkPoint(0.48f, 0.5f, 0f)
        pts[8] = LandmarkPoint(0.49f, 0.5f, 0f) // pinchDist = 0.01 -> ratio 0.033
        return pts
    }

    @Test
    fun trackingLossReleasesGrabAt400msAndFallsBackAt1500msWithChipCap() {
        val engine = HandGestureEngine()
        val target = HandInteractionTarget(panelId = "p1", onHandleBar = true)
        val grabbed = engine.update(pinchHand(), 0L, target)
        assertEquals(HandGrabMode.HANDLE_MOVE, grabbed.grabMode)

        // 200ms missing -> grab still held
        val briefLoss = engine.update(null, 200L)
        assertEquals(HandGrabMode.HANDLE_MOVE, briefLoss.grabMode)
        assertFalse(briefLoss.fallBackToGaze)

        // 450ms missing -> grab released
        val grabReleased = engine.update(null, 450L)
        assertEquals(HandGrabMode.NONE, grabReleased.grabMode)
        assertFalse(grabReleased.fallBackToGaze)

        // 1600ms missing -> gaze fallback + chip #1
        val fallback1 = engine.update(null, 1600L)
        assertTrue(fallback1.fallBackToGaze)
        assertTrue(fallback1.showHandLostChip)

        // Repeated missing frames in same gap do not re-emit chip
        val stillMissing = engine.update(null, 2000L)
        assertFalse(stillMissing.showHandLostChip)

        // Trigger 3 more loss episodes: chip #2, chip #3, then capped (4th = false)
        var chips = 1
        var t = 3000L
        repeat(3) {
            engine.update(pinchHand(), t)
            t += 1600L
            if (engine.update(null, t).showHandLostChip) chips++
            t += 500L
        }
        assertEquals(3, chips)
    }

    @Test
    fun pinchOnToolbarControlActivatesWithoutGrabbing() {
        val engine = HandGestureEngine()
        val out = engine.update(pinchHand(), 100L, HandInteractionTarget(toolbarControlId = "play_pause"))
        assertEquals("play_pause", out.activatedToolbarControlId)
        assertEquals(HandGrabMode.NONE, out.grabMode)
        assertNull(out.grabbedPanelId)
    }
}
