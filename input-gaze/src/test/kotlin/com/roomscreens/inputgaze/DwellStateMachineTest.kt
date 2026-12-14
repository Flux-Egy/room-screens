package com.roomscreens.inputgaze

import com.roomscreens.spatial.HeadPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DwellStateMachineTest {

    @Test
    fun dwellFiresAtConfiguredDurationAndDoesNotDoubleFire() {
        val sm = DwellStateMachine(DwellConfig(dwellDurationMs = 1200L, jitterGuardDeg = 0.3f))
        val pose = HeadPose(0f, 0f)

        val s0 = sm.update("btn-1", pose, 0L)
        assertEquals("btn-1", s0.highlightedTargetId)
        assertEquals(0f, s0.progress, 0.001f)
        assertNull(s0.activatedTargetId)

        val s100 = sm.update("btn-1", pose, 100L)
        assertTrue(s100.progress > 0f)
        assertNull(s100.activatedTargetId)

        val s1200 = sm.update("btn-1", pose, 1200L)
        assertEquals("btn-1", s1200.activatedTargetId)
        assertEquals(1f, s1200.progress, 0.001f)

        // Holding further must not re-fire
        val s1500 = sm.update("btn-1", pose, 1500L)
        assertNull(s1500.activatedTargetId)
    }

    @Test
    fun jitterUnderThresholdDoesNotCancelDwell() {
        val sm = DwellStateMachine(DwellConfig(dwellDurationMs = 1000L, jitterGuardDeg = 0.3f))
        sm.update("btn-1", HeadPose(0f, 0f), 0L)
        val jitter = sm.update(null, HeadPose(0.2f, 0.1f), 500L)
        assertEquals("btn-1", jitter.highlightedTargetId)
        assertNull(jitter.cancelledTargetId)
        assertEquals(0.5f, jitter.progress, 0.01f)

        val fired = sm.update("btn-1", HeadPose(0f, 0f), 1000L)
        assertEquals("btn-1", fired.activatedTargetId)
    }

    @Test
    fun leavingBeyondJitterGuardCancelsWithoutActivation() {
        val sm = DwellStateMachine(DwellConfig(dwellDurationMs = 1200L, jitterGuardDeg = 0.3f))
        sm.update("btn-1", HeadPose(0f, 0f), 0L)
        sm.update("btn-1", HeadPose(0f, 0f), 800L)
        val left = sm.update(null, HeadPose(5.0f, 0f), 900L)
        assertNull(left.highlightedTargetId)
        assertNull(left.activatedTargetId)
        assertEquals("btn-1", left.cancelledTargetId)
        assertEquals(0f, left.progress, 0.001f)
    }
}
