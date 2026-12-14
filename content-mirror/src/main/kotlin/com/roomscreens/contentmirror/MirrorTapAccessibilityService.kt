package com.roomscreens.contentmirror

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

/**
 * Strictly optional, user-enabled single-tap dispatch service for watch-only mirror panels (sections 9.5 & 15.6).
 * - OFF by default; never required for any core feature.
 * - Single tap ONLY via dispatchGesture (no key injection, no drags, no text injection).
 * - Does NOT read window content or accessibility trees (canRetrieveWindowContent=false).
 * - Never requests INJECT_EVENTS.
 */
class MirrorTapAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        tapThroughEnabled = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally ignored: never inspect other apps' content or events.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        tapThroughEnabled = false
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun dispatchSingleTap(screenX: Float, screenY: Float): Boolean {
        if (!tapThroughEnabled) return false
        val path = Path().apply { moveTo(screenX, screenY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile var instance: MirrorTapAccessibilityService? = null
        @Volatile var tapThroughEnabled: Boolean = false
        @Volatile var requirePerTapConfirmation: Boolean = true

        fun disableImmediately() {
            tapThroughEnabled = false
        }
    }
}
