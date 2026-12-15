package com.roomscreens.rendergl

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import com.roomscreens.spatial.RayPanelIntersection
import kotlin.math.hypot

class SpatialGlSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {

    var onPanelTapped: ((panelId: String, u: Float, v: Float) -> Unit)? = null
    var onPanelContentTouch: ((panelId: String, action: Int, u: Float, v: Float) -> Unit)? = null
    var onPanelChromeClick: ((panelId: String, slotIndex: Int) -> Unit)? = null
    var onPanelHandleDrag: ((panelId: String, dAzDeg: Float, dElDeg: Float, finished: Boolean) -> Unit)? = null
    var onPanelCornerResize: ((panelId: String, dWidthDeg: Float, dAspect: Float, finished: Boolean) -> Unit)? = null
    var onCameraSurfaceCreated: ((SurfaceTexture) -> Unit)? = null

    val spatialRenderer: SpatialRenderer

    private enum class DragMode {
        NONE,
        LOOK,
        HANDLE_MOVE,
        CORNER_RESIZE,
        CHROME_PRESS,
        CONTENT_TOUCH,
    }

    private var dragMode = DragMode.NONE
    private var activeHit: RayPanelIntersection.PanelChromeHit? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false

    init {
        setEGLContextClientVersion(3)
        // Translucent overlay config so direct camera SurfaceView renders straight to display underneath
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderMediaOverlay(true)
        spatialRenderer = SpatialRenderer { st ->
            onCameraSurfaceCreated?.invoke(st)
        }
        setRenderer(spatialRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                moved = false
                val hit = spatialRenderer.hitTestNormalizedWithChrome(event.x / w, event.y / h)
                activeHit = hit
                dragMode = when (hit?.zone) {
                    RayPanelIntersection.PanelHitZone.HANDLE_BAR -> DragMode.HANDLE_MOVE
                    RayPanelIntersection.PanelHitZone.CORNER_RESIZE -> DragMode.CORNER_RESIZE
                    RayPanelIntersection.PanelHitZone.CHROME_BAR -> DragMode.CHROME_PRESS
                    RayPanelIntersection.PanelHitZone.CONTENT -> {
                        onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_DOWN, hit.u, hit.v)
                        DragMode.CONTENT_TOUCH
                    }
                    null -> DragMode.LOOK
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                if (hypot((event.x - downX).toDouble(), (event.y - downY).toDouble()) > 10.0) {
                    moved = true
                }
                when (dragMode) {
                    DragMode.LOOK -> spatialRenderer.touchLook.onDrag(dx, dy)
                    DragMode.HANDLE_MOVE -> {
                        activeHit?.let { hit ->
                            onPanelHandleDrag?.invoke(hit.panelId, (dx / w) * 85f, -(dy / h) * 58f, false)
                        }
                    }
                    DragMode.CORNER_RESIZE -> {
                        activeHit?.let { hit ->
                            val dW = (dx / w) * 90f
                            val dAsp = (dx / w) * 0.9f - (dy / h) * 0.5f
                            onPanelCornerResize?.invoke(hit.panelId, dW, dAsp, false)
                        }
                    }
                    DragMode.CONTENT_TOUCH -> {
                        val hitNow = spatialRenderer.hitTestNormalizedWithChrome(event.x / w, event.y / h)
                        val target = activeHit
                        if (target != null) {
                            val u = hitNow?.takeIf { it.panelId == target.panelId }?.u ?: target.u
                            val v = hitNow?.takeIf { it.panelId == target.panelId }?.v ?: target.v
                            onPanelContentTouch?.invoke(target.panelId, MotionEvent.ACTION_MOVE, u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
                        }
                    }
                    DragMode.CHROME_PRESS, DragMode.NONE -> Unit
                }
                lastX = event.x
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val hit = activeHit
                when (dragMode) {
                    DragMode.HANDLE_MOVE -> if (hit != null) onPanelHandleDrag?.invoke(hit.panelId, 0f, 0f, true)
                    DragMode.CORNER_RESIZE -> if (hit != null) onPanelCornerResize?.invoke(hit.panelId, 0f, 0f, true)
                    DragMode.CHROME_PRESS -> if (hit != null && !moved && event.actionMasked == MotionEvent.ACTION_UP) {
                        onPanelChromeClick?.invoke(hit.panelId, hit.chromeSlotIndex)
                    }
                    DragMode.CONTENT_TOUCH -> if (hit != null) {
                        val hitUp = spatialRenderer.hitTestNormalizedWithChrome(event.x / w, event.y / h)
                        val u = hitUp?.takeIf { it.panelId == hit.panelId }?.u ?: hit.u
                        val v = hitUp?.takeIf { it.panelId == hit.panelId }?.v ?: hit.v
                        onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_UP, u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
                        if (!moved && event.actionMasked == MotionEvent.ACTION_UP) {
                            onPanelTapped?.invoke(hit.panelId, u, v)
                        }
                    }
                    DragMode.LOOK, DragMode.NONE -> Unit
                }
                dragMode = DragMode.NONE
                activeHit = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
