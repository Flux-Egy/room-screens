package com.roomscreens.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.roomscreens.rendergl.SpatialRenderer
import java.util.concurrent.ConcurrentHashMap

/**
 * Bridges real Android Views (WebView, OwnGame Views) directly into per-panel
 * OpenGL ES 3.0 external OES surfaces so multiple live windows run, scroll, and
 * animate simultaneously in 3D space without full-screen blocking overlays.
 */
class LivePanelHostManager(
    private val hostContainer: FrameLayout,
    private val renderer: SpatialRenderer,
) {
    private data class HostedSlot(
        val panelId: String,
        val view: View,
        val widthPx: Int,
        val heightPx: Int,
        @Volatile var surface: Surface? = null,
        var touchDownTimeMs: Long = 0L,
    )

    private val slots = ConcurrentHashMap<String, HostedSlot>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var running = false
    private var tickCount = 0
    @Volatile var focusedPanelId: String? = null

    private val pumpRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            tickCount++
            drawAllSlots()
            mainHandler.postDelayed(this, 42L)
        }
    }

    fun start() {
        if (running) return
        running = true
        mainHandler.post(pumpRunnable)
    }

    fun stop() {
        running = false
        mainHandler.removeCallbacks(pumpRunnable)
    }

    fun attachPanelView(panelId: String, view: View, aspectRatio: Float) {
        val isWide = aspectRatio >= 1.35f
        val w = if (isWide) 1280 else 900
        val h = if (isWide) 720 else 1080

        val existing = slots[panelId]
        if (existing != null && existing.view === view && existing.widthPx == w && existing.heightPx == h) {
            return
        }

        detachPanel(panelId)
        (view.parent as? ViewGroup)?.removeView(view)
        val lp = FrameLayout.LayoutParams(w, h)
        hostContainer.addView(view, lp)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)

        val slot = HostedSlot(panelId = panelId, view = view, widthPx = w, heightPx = h)
        slots[panelId] = slot

        renderer.requestLiveSurface(panelId, w, h) { surf ->
            slot.surface = surf
            mainHandler.post { drawSlot(slot) }
        }
    }

    fun hasPanel(panelId: String): Boolean = slots.containsKey(panelId)

    fun detachPanel(panelId: String) {
        val removed = slots.remove(panelId) ?: return
        removed.surface = null
        renderer.releaseLiveSurface(panelId)
        (removed.view.parent as? ViewGroup)?.removeView(removed.view)
    }

    fun clearAll() {
        slots.keys.toList().forEach { detachPanel(it) }
    }

    fun dispatchTouch(panelId: String, action: Int, u: Float, v: Float) {
        val slot = slots[panelId] ?: return
        val x = (u.coerceIn(0f, 1f) * slot.widthPx)
        val y = (v.coerceIn(0f, 1f) * slot.heightPx)
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) {
            slot.touchDownTimeMs = now
        }
        val downTime = if (slot.touchDownTimeMs > 0L) slot.touchDownTimeMs else now
        val ev = MotionEvent.obtain(downTime, now, action, x, y, 0)
        slot.view.dispatchTouchEvent(ev)
        ev.recycle()
    }

    private fun drawAllSlots() {
        for (slot in slots.values) {
            val isFocused = slot.panelId == focusedPanelId
            if (!isFocused && tickCount % 2 != 0) continue
            drawSlot(slot)
        }
    }

    private fun drawSlot(slot: HostedSlot) {
        val surf = slot.surface ?: return
        if (!surf.isValid) return
        val view = slot.view
        if (view.width != slot.widthPx || view.height != slot.heightPx) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(slot.widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(slot.heightPx, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, slot.widthPx, slot.heightPx)
        }

        var canvas: Canvas? = null
        try {
            canvas = if (view is android.webkit.WebView) {
                surf.lockCanvas(null)
            } else {
                runCatching { surf.lockHardwareCanvas() }.getOrNull() ?: surf.lockCanvas(null)
            }
            if (canvas != null) {
                canvas.drawColor(Color.rgb(22, 22, 26), PorterDuff.Mode.SRC)
                view.draw(canvas)
            }
        } catch (_: Throwable) {
            // Surface may be tearing down concurrently on pause
        } finally {
            if (canvas != null) {
                runCatching { surf.unlockCanvasAndPost(canvas) }
            }
        }
    }
}
