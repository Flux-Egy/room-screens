package com.roomscreens.rendergl

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.roomscreens.spatial.RayPanelIntersection
import kotlin.math.abs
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
    var onPanelPinchResize: ((panelId: String, dWidthDeg: Float, finished: Boolean) -> Unit)? = null
    var onCameraSurfaceCreated: ((SurfaceTexture) -> Unit)? = null

    val spatialRenderer: SpatialRenderer

    private enum class DragMode {
        NONE,
        LOOK,
        HANDLE_MOVE,
        CORNER_RESIZE,
        PINCH_RESIZE,
        CHROME_PRESS,
        CONTENT_TOUCH,
    }

    private val touchSlopPx: Float =
        ViewConfiguration.get(context).scaledTouchSlop.toFloat().coerceAtLeast(12f)

    private var dragMode = DragMode.NONE
    private var activeHit: RayPanelIntersection.PanelChromeHit? = null
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var lastEventTimeMs = 0L
    private var moved = false
    private var contentDragging = false
    private var lastContentU = 0.5f
    private var lastContentV = 0.5f
    private var pinchPanelId: String? = null
    private var lastPinchSpan = 0f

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

    private fun dispatchPinchResize(panelId: String, dWidthDeg: Float, finished: Boolean) {
        val pinchCb = onPanelPinchResize
        if (pinchCb != null) {
            pinchCb.invoke(panelId, dWidthDeg, finished)
        } else {
            onPanelCornerResize?.invoke(panelId, dWidthDeg, 0f, finished)
        }
    }

    private fun pointerSpan(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        return hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        val refPx = minOf(w, h).coerceAtLeast(320f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                spatialRenderer.touchLook.stopInertia()
                activePointerId = event.getPointerId(0)
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                lastEventTimeMs = event.eventTime
                moved = false
                contentDragging = false
                pinchPanelId = null

                val hit = spatialRenderer.hitTestNormalizedWithChrome(event.x / w, event.y / h)
                activeHit = hit
                dragMode = when (hit?.zone) {
                    RayPanelIntersection.PanelHitZone.HANDLE_BAR -> {
                        onPanelHandleDrag?.invoke(hit.panelId, 0f, 0f, false)
                        DragMode.HANDLE_MOVE
                    }
                    RayPanelIntersection.PanelHitZone.CORNER_RESIZE -> DragMode.CORNER_RESIZE
                    RayPanelIntersection.PanelHitZone.CHROME_BAR -> DragMode.CHROME_PRESS
                    RayPanelIntersection.PanelHitZone.CONTENT -> {
                        lastContentU = hit.u.coerceIn(0f, 1f)
                        lastContentV = hit.v.coerceIn(0f, 1f)
                        onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_DOWN, lastContentU, lastContentV)
                        DragMode.CONTENT_TOUCH
                    }
                    null -> {
                        spatialRenderer.touchLook.beginDrag()
                        DragMode.LOOK
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2 && dragMode != DragMode.PINCH_RESIZE) {
                    val midX = (event.getX(0) + event.getX(1)) * 0.5f
                    val midY = (event.getY(0) + event.getY(1)) * 0.5f
                    val targetPanelId = activeHit?.panelId
                        ?: spatialRenderer.hitTestNormalizedWithChrome(midX / w, midY / h)?.panelId
                        ?: spatialRenderer.hitTestNormalizedWithChrome(event.getX(1) / w, event.getY(1) / h)?.panelId

                    if (targetPanelId != null) {
                        // Cleanly conclude any in-progress 1-finger interaction before pinching
                        when (dragMode) {
                            DragMode.CONTENT_TOUCH -> activeHit?.let { hit ->
                                onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_CANCEL, lastContentU, lastContentV)
                            }
                            DragMode.HANDLE_MOVE -> activeHit?.let { hit ->
                                onPanelHandleDrag?.invoke(hit.panelId, 0f, 0f, true)
                            }
                            DragMode.CORNER_RESIZE -> activeHit?.let { hit ->
                                onPanelCornerResize?.invoke(hit.panelId, 0f, 0f, true)
                            }
                            DragMode.LOOK -> {
                                spatialRenderer.touchLook.endDrag()
                                spatialRenderer.touchLook.stopInertia()
                            }
                            else -> Unit
                        }
                        pinchPanelId = targetPanelId
                        lastPinchSpan = pointerSpan(event).coerceAtLeast(24f)
                        dragMode = DragMode.PINCH_RESIZE
                        moved = true
                    }
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragMode == DragMode.PINCH_RESIZE) {
                    if (event.pointerCount >= 2) {
                        val pid = pinchPanelId
                        val span = pointerSpan(event).coerceAtLeast(24f)
                        if (pid != null && lastPinchSpan > 0f) {
                            val dSpan = span - lastPinchSpan
                            val dWidthDeg = (dSpan / refPx) * 115f
                            if (abs(dWidthDeg) > 0.02f) {
                                dispatchPinchResize(pid, dWidthDeg, finished = false)
                            }
                        }
                        lastPinchSpan = span
                    }
                    lastEventTimeMs = event.eventTime
                    return true
                }

                val ptrIndex = event.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
                val curX = event.getX(ptrIndex)
                val curY = event.getY(ptrIndex)
                val dx = curX - lastX
                val dy = curY - lastY
                val distFromDown = hypot((curX - downX).toDouble(), (curY - downY).toDouble()).toFloat()
                if (distFromDown > touchSlopPx) {
                    moved = true
                }
                val dtSec = ((event.eventTime - lastEventTimeMs) / 1000f).coerceIn(0.004f, 0.08f)

                when (dragMode) {
                    DragMode.LOOK -> {
                        spatialRenderer.touchLook.onDragNormalized(dx, dy, w, h, dtSec)
                    }
                    DragMode.HANDLE_MOVE -> {
                        activeHit?.let { hit ->
                            val dAz = (dx / w) * spatialRenderer.effectiveHorizontalFovDeg()
                            val dEl = -(dy / h) * spatialRenderer.effectiveVerticalFovDeg()
                            onPanelHandleDrag?.invoke(hit.panelId, dAz, dEl, false)
                        }
                    }
                    DragMode.CORNER_RESIZE -> {
                        activeHit?.let { hit ->
                            val horizSign = if (hit.isLeftCorner) -1f else 1f
                            val dW = (dx / refPx) * 95f * horizSign
                            val dAsp = (dx / refPx) * 0.85f * horizSign - (dy / refPx) * 0.55f
                            onPanelCornerResize?.invoke(hit.panelId, dW, dAsp, false)
                        }
                    }
                    DragMode.CONTENT_TOUCH -> {
                        val target = activeHit
                        if (target != null) {
                            if (!contentDragging && distFromDown >= touchSlopPx * 0.75f) {
                                contentDragging = true
                                moved = true
                            }
                            if (contentDragging) {
                                val hitNow = spatialRenderer.hitTestNormalizedWithChrome(curX / w, curY / h)
                                if (hitNow != null && hitNow.panelId == target.panelId) {
                                    lastContentU = hitNow.u.coerceIn(0f, 1f)
                                    lastContentV = hitNow.v.coerceIn(0f, 1f)
                                } else {
                                    // Smoothly continue scrolling even if finger drifts past panel border
                                    lastContentU = (lastContentU + dx / refPx).coerceIn(0f, 1f)
                                    lastContentV = (lastContentV + dy / refPx).coerceIn(0f, 1f)
                                }
                                onPanelContentTouch?.invoke(target.panelId, MotionEvent.ACTION_MOVE, lastContentU, lastContentV)
                            }
                        }
                    }
                    DragMode.CHROME_PRESS, DragMode.PINCH_RESIZE, DragMode.NONE -> Unit
                }
                lastX = curX
                lastY = curY
                lastEventTimeMs = event.eventTime
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (dragMode == DragMode.PINCH_RESIZE && event.pointerCount <= 2) {
                    pinchPanelId?.let { pid -> dispatchPinchResize(pid, 0f, finished = true) }
                    pinchPanelId = null
                    dragMode = DragMode.NONE
                    activeHit = null
                } else {
                    val liftedIdx = event.actionIndex
                    val liftedId = event.getPointerId(liftedIdx)
                    if (liftedId == activePointerId && event.pointerCount > 1) {
                        val newIdx = if (liftedIdx == 0) 1 else 0
                        activePointerId = event.getPointerId(newIdx)
                        lastX = event.getX(newIdx)
                        lastY = event.getY(newIdx)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val isCancel = event.actionMasked == MotionEvent.ACTION_CANCEL
                val hit = activeHit
                when (dragMode) {
                    DragMode.LOOK -> {
                        spatialRenderer.touchLook.endDrag()
                        if (isCancel) spatialRenderer.touchLook.stopInertia()
                    }
                    DragMode.HANDLE_MOVE -> if (hit != null) {
                        onPanelHandleDrag?.invoke(hit.panelId, 0f, 0f, true)
                    }
                    DragMode.CORNER_RESIZE -> if (hit != null) {
                        onPanelCornerResize?.invoke(hit.panelId, 0f, 0f, true)
                    }
                    DragMode.PINCH_RESIZE -> {
                        pinchPanelId?.let { pid -> dispatchPinchResize(pid, 0f, finished = true) }
                    }
                    DragMode.CHROME_PRESS -> if (hit != null && !isCancel) {
                        val distFromDown = hypot((event.x - downX).toDouble(), (event.y - downY).toDouble()).toFloat()
                        if (distFromDown <= touchSlopPx * 1.25f) {
                            onPanelChromeClick?.invoke(hit.panelId, hit.chromeSlotIndex)
                        }
                    }
                    DragMode.CONTENT_TOUCH -> if (hit != null) {
                        if (isCancel) {
                            onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_CANCEL, lastContentU, lastContentV)
                        } else if (!contentDragging) {
                            val tapU = hit.u.coerceIn(0f, 1f)
                            val tapV = hit.v.coerceIn(0f, 1f)
                            onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_UP, tapU, tapV)
                            onPanelTapped?.invoke(hit.panelId, tapU, tapV)
                        } else {
                            val hitUp = spatialRenderer.hitTestNormalizedWithChrome(event.x / w, event.y / h)
                            val upU = hitUp?.takeIf { it.panelId == hit.panelId }?.u?.coerceIn(0f, 1f) ?: lastContentU
                            val upV = hitUp?.takeIf { it.panelId == hit.panelId }?.v?.coerceIn(0f, 1f) ?: lastContentV
                            onPanelContentTouch?.invoke(hit.panelId, MotionEvent.ACTION_UP, upU, upV)
                        }
                    }
                    DragMode.NONE -> Unit
                }
                dragMode = DragMode.NONE
                activeHit = null
                pinchPanelId = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                contentDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
