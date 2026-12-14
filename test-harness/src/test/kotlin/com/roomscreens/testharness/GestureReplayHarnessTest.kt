package com.roomscreens.testharness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureReplayHarnessTest {

    private fun load(name: String): List<GestureFrame> {
        val text = javaClass.classLoader!!
            .getResourceAsStream("sequences/$name")!!
            .bufferedReader()
            .readText()
        return GestureReplayHarness.parseJsonLines(text)
    }

    @Test
    fun pinchDragMovesPanelAndTintsHandle() {
        val res = GestureReplayHarness.replay(load("gesture_pinch_drag_synthesised.jsonl"))
        assertTrue(res.synthesisedInput)
        assertTrue(res.pinchFrames >= 9)
        assertTrue(res.handleTintedFrames >= 9)
        assertTrue("Expected positive azimuth move, got ${res.totalMoveAzimuthDeg}", res.totalMoveAzimuthDeg > 15f)
    }

    @Test
    fun cornerResizeGrowsWidthOverFiftyPercent() {
        val res = GestureReplayHarness.replay(load("gesture_corner_resize_synthesised.jsonl"))
        // Starting panel is 40 deg wide -> +20 deg is >= 50% growth
        assertTrue("Expected >= 20 deg width growth, got ${res.totalResizeWidthDeg}", res.totalResizeWidthDeg >= 20f)
    }

    @Test
    fun openPalmShowsButtonAndDoesNotSelfToggleFlicker() {
        val res = GestureReplayHarness.replay(load("gesture_open_palm_synthesised.jsonl"))
        assertTrue(res.palmVisibleFrames >= 25)
        // Must toggle launcher ONCE during a 3-second steady hold, never flicker!
        assertEquals(1, res.palmToggleCount)
    }

    @Test
    fun pointOpensTargetIconAndNeverOpensNeighbour() {
        val res = GestureReplayHarness.replay(load("gesture_point_launcher_synthesised.jsonl"))
        assertEquals(listOf("youtube"), res.openedIcons)
    }

    @Test
    fun sixtySecondsOpenHandProducesZeroFalsePinches() {
        val res = GestureReplayHarness.replay(load("gesture_open_hand_60s_false_pinch_synthesised.jsonl"))
        assertEquals(121, res.frames)
        assertEquals(0, res.pinchFrames)
    }
}
