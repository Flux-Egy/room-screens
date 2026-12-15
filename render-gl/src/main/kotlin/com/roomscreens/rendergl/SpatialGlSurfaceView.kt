package com.roomscreens.rendergl

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import kotlin.math.hypot

class SpatialGlSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {

    var onPanelTapped: ((panelId: String, u: Float, v: Float) -> Unit)? = null
    var onCameraSurfaceCreated: ((SurfaceTexture) -> Unit)? = null

    val spatialRenderer: SpatialRenderer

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
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                if (hypot((event.x - downX).toDouble(), (event.y - downY).toDouble()) > 12.0) {
                    moved = true
                }
                spatialRenderer.touchLook.onDrag(dx, dy)
                lastX = event.x
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    val hit = spatialRenderer.hitTestScreenTap(event.x, event.y)
                    if (hit != null) {
                        onPanelTapped?.invoke(hit.panelId, hit.u, hit.v)
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
