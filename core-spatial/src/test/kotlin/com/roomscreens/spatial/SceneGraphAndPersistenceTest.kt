package com.roomscreens.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneGraphAndPersistenceTest {

    @Test
    fun enforcesPanelCapAndEvictsLruNonFocusedOnLowMemory() {
        val graph = SceneGraph(maxLivePanels = 6)
        for (i in 1..6) {
            val res = graph.addPanel("p$i", "Panel $i", PanelContentType.TEST_CARD)
            assertTrue(res is AddPanelResult.Added)
        }
        val cap = graph.addPanel("p7", "Panel 7", PanelContentType.TEST_CARD)
        assertTrue(cap is AddPanelResult.CapReached)

        // Focus p6 (most recent); p1 is least recently used non-focused
        val evict = graph.evictLeastRecentlyUsedNonFocused()
        assertEquals("p1", evict.evictedPanel?.id)
        assertNotNull(evict.notice)
        assertEquals(5, graph.listPanels().size)
    }

    @Test
    fun newPanelsSpawnWithoutExactOverlap() {
        val graph = SceneGraph()
        val p1 = (graph.addPanel("a", "A", PanelContentType.TEST_CARD) as AddPanelResult.Added).panel
        val p2 = (graph.addPanel("b", "B", PanelContentType.TEST_CARD) as AddPanelResult.Added).panel
        assertTrue(kotlin.math.abs(p1.pose.azimuthDeg - p2.pose.azimuthDeg) >= 18f)
    }

    @Test
    fun recenterAndArrangeInFrontKeepPanelsAlignedToHeadPose() {
        val graph = SceneGraph()
        graph.addPanel("a", "A", PanelContentType.TEST_CARD)
        graph.addPanel("b", "B", PanelContentType.TEST_CARD)
        graph.recenter(HeadPose(yawDeg = 90f, pitchDeg = 0f))
        assertEquals(90f, graph.worldYawOffsetDeg, 0.01f)
        assertEquals(AnchorMode.RECENTERED, graph.getPanel("a")?.anchorMode)

        graph.arrangeInFront(HeadPose(yawDeg = -30f, pitchDeg = 5f))
        val pa = graph.getPanel("a")!!
        val pb = graph.getPanel("b")!!
        val midYaw = (pa.pose.azimuthDeg + pb.pose.azimuthDeg) / 2f
        assertEquals(-30f, midYaw, 0.5f)
    }

    @Test
    fun offscreenEdgeMarkersDetectPanelsBehindUser() {
        val graph = SceneGraph()
        graph.addPanel("front", "Front", PanelContentType.TEST_CARD)
        graph.movePanel("front", newAzimuthDeg = 120f, newElevationDeg = 0f)
        val markers = graph.computeOffscreenMarkers(HeadPose(yawDeg = 0f, pitchDeg = 0f))
        assertEquals(1, markers.size)
        assertEquals(EdgeMarker.Direction.RIGHT, markers[0].direction)
    }

    @Test
    fun layoutPersistenceRoundTripAndV0Migration() {
        val original = listOf(
            PanelRecord(
                id = "yt",
                title = "YouTube",
                contentType = PanelContentType.WEB,
                sourceUri = "https://m.youtube.com",
                pose = SphericalPose(15f, -5f, 2.2f),
                widthDeg = 68f,
                zOrder = 3,
            ),
        )
        val json = LayoutPersistence.serialize(original)
        val restored = LayoutPersistence.deserialize(json)
        assertEquals(1, restored.size)
        assertEquals("yt", restored[0].id)
        assertEquals(68f, restored[0].widthDeg, 0.01f)
        assertTrue(restored[0].isCurved)

        // Legacy v0 schema migration
        val v0 = """{"schemaVersion":0,"items":[{"id":"old","title":"Old","type":"WEB","url":"https://example.com","yaw":10,"pitch":0,"distance":0.2}]}"""
        val migrated = LayoutPersistence.deserialize(v0)
        assertEquals(1, migrated.size)
        assertEquals("old", migrated[0].id)
        assertEquals(SpatialConstants.MIN_PANEL_DISTANCE_M, migrated[0].pose.distanceMeters, 0.001f)
    }

    @Test
    fun inputArbitratorPriorityAndCursorVisibility() {
        val arb = InputArbitrator()
        val s0 = arb.evaluate(1000L)
        assertEquals(InputSource.GAZE, s0.activeSource)
        assertTrue(s0.showCentreCursor)

        val s1 = arb.reportHand(1100L)
        assertEquals(InputSource.HAND, s1.activeSource)
        assertFalse(s1.showCentreCursor)
        assertNotNull(s1.announcementMessage)

        // Touch preempts hand immediately
        val s2 = arb.reportTouch(1200L)
        assertEquals(InputSource.TOUCH, s2.activeSource)
        assertTrue(s2.showCentreCursor)
        // Announcement only shown on first switch in session
        assertNull(s2.announcementMessage)

        // After touch & hand expire, falls back to gaze
        val s3 = arb.evaluate(5000L)
        assertEquals(InputSource.GAZE, s3.activeSource)
        assertTrue(s3.showCentreCursor)
    }
}
