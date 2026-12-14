package com.roomscreens.capability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalGovernorTest {

    @Test
    fun degradesThroughLadderAndStopsHandAtSevere() {
        val gov = ThermalGovernor()
        assertEquals(ThermalStep.NONE, gov.currentStep)

        val s1 = gov.evaluate(ThermalLevel.LIGHT, p95FrameTimeMs = 18f, stereoActive = false, nowMs = 1000L)
        assertEquals(ThermalStep.HAND_15HZ, s1)
        assertEquals(15, s1.handHz)

        val s2 = gov.evaluate(ThermalLevel.LIGHT, p95FrameTimeMs = 24f, stereoActive = false, nowMs = 2000L)
        assertEquals(ThermalStep.CAM_540P, s2)
        assertEquals(960, s2.cameraWidth)

        val s3 = gov.evaluate(ThermalLevel.LIGHT, p95FrameTimeMs = 24f, stereoActive = false, nowMs = 3000L)
        assertEquals(ThermalStep.TEX_075, s3)
        assertEquals(0.75f, s3.panelTextureScale, 0.001f)

        val s4 = gov.evaluate(ThermalLevel.LIGHT, p95FrameTimeMs = 24f, stereoActive = false, nowMs = 4000L)
        assertEquals(ThermalStep.HAND_10HZ, s4)
        assertEquals(10, s4.handHz)

        val severe = gov.evaluate(ThermalLevel.SEVERE, p95FrameTimeMs = 28f, stereoActive = false, nowMs = 5000L)
        assertEquals(ThermalStep.SEVERE_STOP_HAND, severe)
        assertTrue(severe.stopHandTracking)
        assertTrue(gov.history().size >= 5)

        // User can re-enable once below CRITICAL
        val reen = gov.userReenableHandTracking(6000L, ThermalLevel.MODERATE)
        assertEquals(ThermalStep.WARN_HOT, reen)
        assertFalse(reen.stopHandTracking)
    }

    @Test
    fun recoversGraduallyWhenCoolAndUnderBudget() {
        val gov = ThermalGovernor()
        gov.evaluate(ThermalLevel.LIGHT, 25f, false, 1000L)
        assertEquals(ThermalStep.HAND_15HZ, gov.currentStep)
        gov.evaluate(ThermalLevel.NONE, 14f, false, 2000L)
        assertEquals(ThermalStep.NONE, gov.currentStep)
    }
}
