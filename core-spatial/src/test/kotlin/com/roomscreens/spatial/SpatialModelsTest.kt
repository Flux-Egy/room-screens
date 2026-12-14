package com.roomscreens.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialModelsTest {

    @Test
    fun sphericalRoundTripMatchesCartesian() {
        val pose = SphericalPose(azimuthDeg = 30f, elevationDeg = -10f, distanceMeters = 2.0f)
        val cart = pose.toCartesian()
        val back = SphericalPose.fromCartesian(cart)
        assertEquals(30f, back.azimuthDeg, 0.05f)
        assertEquals(-10f, back.elevationDeg, 0.05f)
        assertEquals(2.0f, back.distanceMeters, 0.01f)
    }

    @Test
    fun curvatureRuleMatchesThreshold() {
        val flatPanel = PanelRecord(id = "p1", title = "Flat", contentType = PanelContentType.TEST_CARD, widthDeg = 40f)
        val widePanel = PanelRecord(id = "p2", title = "Wide", contentType = PanelContentType.WEB, widthDeg = 72f)
        assertFalse(flatPanel.isCurved)
        assertEquals(1, flatPanel.curveSegments)
        assertTrue(widePanel.isCurved)
        assertTrue(widePanel.curveSegments in 8..16)
    }

    @Test
    fun textPanelBelowMinimumShowsEnlargeHint() {
        val smallWeb = PanelRecord(id = "w1", title = "Web", contentType = PanelContentType.WEB, widthDeg = 20f)
        val normalWeb = PanelRecord(id = "w2", title = "Web", contentType = PanelContentType.WEB, widthDeg = 40f)
        assertTrue(smallWeb.needsEnlargeHint)
        assertFalse(normalWeb.needsEnlargeHint)
    }

    @Test
    fun distanceClampedAboveHalfMeter() {
        assertEquals(0.5f, SpatialConstants.clampDistance(0.1f), 0.001f)
        assertEquals(2.0f, SpatialConstants.clampDistance(2.0f), 0.001f)
    }

    @Test
    fun rayIntersectsForwardPanelCenter() {
        val panel = PanelRecord(
            id = "center",
            title = "Test",
            contentType = PanelContentType.TEST_CARD,
            pose = SphericalPose(0f, 0f, 2.0f),
            widthDeg = 40f,
        )
        val hit = RayPanelIntersection.intersect(Vec3(0f, 0f, -1f), panel)
        assertNotNull(hit)
        assertEquals("center", hit!!.panelId)
        assertEquals(0.5f, hit.u, 0.02f)
        assertEquals(0.5f, hit.v, 0.02f)

        val miss = RayPanelIntersection.intersect(Vec3(1f, 0f, 0f), panel)
        assertNull(miss)
    }

    @Test
    fun touchLookControllerClampsPitchAndNormalizesYaw() {
        val look = TouchLookController()
        look.onDrag(dxPx = 2000f, dyPx = 2000f)
        assertTrue(look.pitchDeg <= 80f)
        assertTrue(look.yawDeg in -180f..180f)
        look.reset()
        assertEquals(0f, look.yawDeg, 0.001f)
        assertEquals(0f, look.pitchDeg, 0.001f)
    }
}
