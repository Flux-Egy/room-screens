package com.roomscreens.inputgaze

import android.hardware.SensorManager
import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Test

class HeadPoseAxisTest {
    @Test
    fun axisXMatchesDisplayRotation() {
        assertEquals(SensorManager.AXIS_X, HeadPoseSensor.axisXForDisplayRotation(Surface.ROTATION_0))
        assertEquals(SensorManager.AXIS_MINUS_Y, HeadPoseSensor.axisXForDisplayRotation(Surface.ROTATION_90))
        assertEquals(SensorManager.AXIS_MINUS_X, HeadPoseSensor.axisXForDisplayRotation(Surface.ROTATION_180))
        assertEquals(SensorManager.AXIS_Y, HeadPoseSensor.axisXForDisplayRotation(Surface.ROTATION_270))
    }
}
