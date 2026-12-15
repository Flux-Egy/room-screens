package com.roomscreens.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LandmarkSmootherAndHitZoneTest {

    @Test
    fun oneEuroSmootherReducesJitterAndFollowsStep() {
        val smoother = LandmarkSmoother()
        fun pts(x: Float, y: Float) = List(21) { LandmarkPoint(x, y, 0f) }

        val first = smoother.filter(pts(0.50f, 0.50f), 0L)!!
        assertEquals(0.50f, first[8].x, 0.001f)

        // Small +-0.02 jitter at steady hand should be damped strongly
        val noisy = smoother.filter(pts(0.52f, 0.48f), 16L)!!
        assertTrue(noisy[8].x in 0.50f..0.51f)

        // Intentional sweep to 0.80 converges smoothly over multiple frames
        var latest = noisy
        for (step in 1..20) {
            latest = smoother.filter(pts(0.80f, 0.50f), 16L + step * 16L)!!
        }
        assertTrue(latest[8].x > 0.78f)
    }

    @Test
    fun intersectWithChromeDistinguishesContentCornerChromeAndHandle() {
        val panel = PanelRecord(
            id = "p1",
            title = "Window",
            contentType = PanelContentType.WEB,
            pose = SphericalPose(0f, 0f, 2.0f),
            widthDeg = 40f,
            aspectRatio = 16f / 9f,
        )

        // Center content hit
        val contentHit = RayPanelIntersection.intersectWithChrome(Vec3(0f, 0f, -1f), panel)
        assertNotNull(contentHit)
        assertEquals(RayPanelIntersection.PanelHitZone.CONTENT, contentHit!!.zone)

        // Attached chrome bar hit (just below bottom edge)
        val chromeHit = RayPanelIntersection.intersectWithChrome(
            SphericalPose(0f, -13.1f, 2.0f).toCartesian(),
            panel,
        )
        assertNotNull(chromeHit)
        assertEquals(RayPanelIntersection.PanelHitZone.CHROME_BAR, chromeHit!!.zone)
        assertTrue(chromeHit.chromeSlotIndex in 0..5)

        // Handle bar hit (just below chrome bar)
        val handleHit = RayPanelIntersection.intersectWithChrome(
            SphericalPose(0f, -15.4f, 2.0f).toCartesian(),
            panel,
        )
        assertNotNull(handleHit)
        assertEquals(RayPanelIntersection.PanelHitZone.HANDLE_BAR, handleHit!!.zone)
    }
}
