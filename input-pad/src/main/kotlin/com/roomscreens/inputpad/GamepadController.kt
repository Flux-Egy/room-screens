package com.roomscreens.inputpad

import android.view.KeyEvent
import android.view.MotionEvent

enum class GamepadAction {
    CONFIRM,
    BACK,
    ROTATE_OR_PREV_PAGE,
    ROTATE_OR_NEXT_PAGE,
    TOGGLE_LAUNCHER,
    DPAD_LEFT,
    DPAD_RIGHT,
    DPAD_UP,
    DPAD_DOWN,
}

data class GamepadMapping(
    val confirmKeyCode: Int = KeyEvent.KEYCODE_BUTTON_A,
    val altConfirmKeyCode: Int = KeyEvent.KEYCODE_BUTTON_X,
    val backKeyCode: Int = KeyEvent.KEYCODE_BUTTON_B,
    val l1KeyCode: Int = KeyEvent.KEYCODE_BUTTON_L1,
    val r1KeyCode: Int = KeyEvent.KEYCODE_BUTTON_R1,
    val startKeyCode: Int = KeyEvent.KEYCODE_BUTTON_START,
)

data class GamepadAnalogState(
    val pointerMoveX: Float = 0f,
    val pointerMoveY: Float = 0f,
    val scrollDeltaY: Float = 0f,
    val resizeDeltaDeg: Float = 0f,
)

/**
 * Standard Bluetooth HID gamepad & keyboard/mouse mapper (section 7.3, R-08, GT-4).
 * Zero vendor SDK dependency. Confirm and Back are user-remappable in settings.
 */
class GamepadController(
    var mapping: GamepadMapping = GamepadMapping(),
    private val deadzone: Float = 0.15f,
) {
    fun mapKeyDown(keyCode: Int): GamepadAction? = when (keyCode) {
        mapping.confirmKeyCode, mapping.altConfirmKeyCode, KeyEvent.KEYCODE_ENTER -> GamepadAction.CONFIRM
        mapping.backKeyCode, KeyEvent.KEYCODE_ESCAPE -> GamepadAction.BACK
        mapping.l1KeyCode -> GamepadAction.ROTATE_OR_PREV_PAGE
        mapping.r1KeyCode -> GamepadAction.ROTATE_OR_NEXT_PAGE
        mapping.startKeyCode -> GamepadAction.TOGGLE_LAUNCHER
        KeyEvent.KEYCODE_DPAD_LEFT -> GamepadAction.DPAD_LEFT
        KeyEvent.KEYCODE_DPAD_RIGHT -> GamepadAction.DPAD_RIGHT
        KeyEvent.KEYCODE_DPAD_UP -> GamepadAction.DPAD_UP
        KeyEvent.KEYCODE_DPAD_DOWN -> GamepadAction.DPAD_DOWN
        else -> null
    }

    fun mapAxes(
        leftX: Float,
        leftY: Float,
        rightY: Float,
        leftTrigger: Float,
        rightTrigger: Float,
    ): GamepadAnalogState {
        val lx = applyDeadzone(leftX)
        val ly = applyDeadzone(leftY)
        val ry = applyDeadzone(rightY)
        val lt = if (leftTrigger > deadzone) leftTrigger else 0f
        val rt = if (rightTrigger > deadzone) rightTrigger else 0f
        return GamepadAnalogState(
            pointerMoveX = lx,
            pointerMoveY = ly,
            scrollDeltaY = ry,
            resizeDeltaDeg = (rt - lt) * 4f,
        )
    }

    fun mapMotionEvent(event: MotionEvent): GamepadAnalogState = mapAxes(
        leftX = event.getAxisValue(MotionEvent.AXIS_X),
        leftY = event.getAxisValue(MotionEvent.AXIS_Y),
        rightY = event.getAxisValue(MotionEvent.AXIS_RZ),
        leftTrigger = event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
        rightTrigger = event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
    )

    fun remapConfirmAndBack(newConfirmKey: Int, newBackKey: Int) {
        mapping = mapping.copy(confirmKeyCode = newConfirmKey, backKeyCode = newBackKey)
    }

    private fun applyDeadzone(v: Float): Float = if (kotlin.math.abs(v) < deadzone) 0f else v
}
