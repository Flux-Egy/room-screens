package com.roomscreens.testharness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseReplayHarnessTest {

    @Test
    fun replaysSynthesisedPoseSequenceWithExpectedClickAndCancel() {
        val text = javaClass.classLoader!!
            .getResourceAsStream("sequences/pose_dwell_synthesised.jsonl")!!
            .bufferedReader()
            .readText()
        val frames = PoseReplayHarness.parseJsonLines(text)
        val summary = PoseReplayHarness.replay(frames, dwellDurationMs = 1200L)

        assertTrue(summary.synthesisedInput)
        assertEquals(11, summary.framesProcessed)
        assertEquals(1, summary.activations.size)
        assertEquals(1200L, summary.activations[0].first)
        assertEquals("center-panel", summary.activations[0].second)
        assertEquals(1, summary.cancellations.size)
        assertTrue(summary.maxReturnYawErrorDeg < 2.0f)
    }
}
