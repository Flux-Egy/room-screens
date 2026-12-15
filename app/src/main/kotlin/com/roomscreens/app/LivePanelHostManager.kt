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
import android.webkit.WebView
import android.widget.FrameLayout
import com.roomscreens.rendergl.SpatialRenderer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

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

    private fun computeDimensions(aspectRatio: Float): Pair<Int, Int> {
        val clamped = aspectRatio.coerceIn(0.65f, 2.2f)
        return when {
            clamped >= 1.35f -> {
                val w = 1080
                val h = (w / clamped).roundToInt().coerceIn(540, 820)
                w to h
            }
            clamped >= 1.05f -> {
                val w = 900
                val h = (w / clamped).roundToInt().coerceIn(640, 880)
                w to h
            }
            else -> {
                val w = 760
                val h = (w / clamped).roundToInt().coerceIn(760, 1020)
                w to h
            }
        }
    }

    private fun configureHostedWebView(webView: WebView, widthPx: Int) {
        webView.settings.useWideViewPort = true
        webView.settings.loadWithOverviewMode = true
        webView.settings.textZoom = 100
        webView.settings.builtInZoomControls = false
        webView.settings.displayZoomControls = false
        // Fixed pixel-to-CSS scale (~1.5x) keeps typography sharp and compact on 520dpi screens.
        webView.setInitialScale(if (widthPx >= 1000) 150 else 155)
        webView.setBackgroundColor(BASE_DARK_COLOR)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
    }

    fun attachPanelView(panelId: String, view: View, aspectRatio: Float) {
        val (w, h) = computeDimensions(aspectRatio)

        val existing = slots[panelId]
        if (existing != null && existing.view === view && existing.widthPx == w && existing.heightPx == h) {
            return
        }

        detachPanel(panelId)
        (view.parent as? ViewGroup)?.removeView(view)
        if (view is WebView) {
            configureHostedWebView(view, w)
        }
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

    fun updatePanelAspectIfNeeded(panelId: String, aspectRatio: Float) {
        val existing = slots[panelId] ?: return
        val (w, h) = computeDimensions(aspectRatio)
        if (abs(existing.widthPx - w) >= 48 || abs(existing.heightPx - h) >= 48) {
            attachPanelView(panelId, existing.view, aspectRatio)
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
            canvas = if (view is WebView) {
                surf.lockCanvas(null)
            } else {
                runCatching { surf.lockHardwareCanvas() }.getOrNull() ?: surf.lockCanvas(null)
            }
            if (canvas != null) {
                canvas.drawColor(BASE_DARK_COLOR, PorterDuff.Mode.SRC)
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

    companion object {
        private val BASE_DARK_COLOR = Color.rgb(20, 23, 32)
    }
}
