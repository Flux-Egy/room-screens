package com.roomscreens.inputpad

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadControllerTest {

    @Test
    fun mapsDefaultButtonsAndSupportsRemapping() {
        val pad = GamepadController()
        assertEquals(GamepadAction.CONFIRM, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(GamepadAction.CONFIRM, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_X))
        assertEquals(GamepadAction.BACK, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(GamepadAction.ROTATE_OR_PREV_PAGE, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_L1))
        assertEquals(GamepadAction.ROTATE_OR_NEXT_PAGE, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_R1))
        assertEquals(GamepadAction.TOGGLE_LAUNCHER, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_START))
        assertNull(pad.mapKeyDown(KeyEvent.KEYCODE_VOLUME_UP))

        pad.remapConfirmAndBack(KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_SELECT)
        assertEquals(GamepadAction.CONFIRM, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_Y))
        assertEquals(GamepadAction.BACK, pad.mapKeyDown(KeyEvent.KEYCODE_BUTTON_SELECT))
    }

    @Test
    fun deadzoneFiltersNoiseAndTriggersResize() {
        val pad = GamepadController()
        val quiet = pad.mapAxes(0.05f, -0.08f, 0.02f, 0.0f, 0.0f)
        assertEquals(0f, quiet.pointerMoveX, 0.001f)
        assertEquals(0f, quiet.resizeDeltaDeg, 0.001f)

        val active = pad.mapAxes(0.8f, 0f, -0.5f, 0.0f, 1.0f)
        assertTrue(active.pointerMoveX > 0.5f)
        assertTrue(active.resizeDeltaDeg > 0f)
    }
}
