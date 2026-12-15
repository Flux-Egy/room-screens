package com.roomscreens.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.roomscreens.spatial.HandGestureFrameOutput
import com.roomscreens.spatial.LandmarkPoint

/**
 * Tracked hand joint-and-bone overlay in pure white with a vector palm button
 * rendered on the same optical stroke weight as the rest of the app chrome.
 */
class HandSkeletonOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var showDiagnosticSkeleton: Boolean = true
    var launcherOpen: Boolean = false

    private var landmarks: List<LandmarkPoint>? = null
    private var output: HandGestureFrameOutput = HandGestureFrameOutput()

    private val boneShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 0, 0, 0)
        strokeWidth = context.dpF(3)
        strokeCap = Paint.Cap.ROUND
    }
    private val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = context.dpF(2)
        strokeCap = Paint.Cap.ROUND
    }
    private val jointShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 0, 0, 0)
    }
    private val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
    }
    private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val pointerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = context.dpF(2)
    }
    private val pointerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val palmBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(196, 34, 34, 38)
    }
    private val palmStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = context.dpF(1)
    }

    private val connections = arrayOf(
        intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(2, 3), intArrayOf(3, 4),
        intArrayOf(0, 5), intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(7, 8),
        intArrayOf(5, 9), intArrayOf(9, 10), intArrayOf(10, 11), intArrayOf(11, 12),
        intArrayOf(9, 13), intArrayOf(13, 14), intArrayOf(14, 15), intArrayOf(15, 16),
        intArrayOf(13, 17), intArrayOf(17, 18), intArrayOf(18, 19), intArrayOf(19, 20),
        intArrayOf(0, 17),
    )

    fun updateHand(points: List<LandmarkPoint>?, frameOut: HandGestureFrameOutput, isLauncherOpen: Boolean) {
        landmarks = points
        output = frameOut
        launcherOpen = isLauncherOpen
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val pts = landmarks
        if (showDiagnosticSkeleton && pts != null && pts.size >= 21) {
            val jShadow = context.dpF(4)
            val jRadius = context.dpF(3)
            for (c in connections) {
                val a = pts[c[0]]
                val b = pts[c[1]]
                canvas.drawLine(a.x * w, a.y * h, b.x * w, b.y * h, boneShadowPaint)
                canvas.drawLine(a.x * w, a.y * h, b.x * w, b.y * h, bonePaint)
            }
            for (p in pts) {
                canvas.drawCircle(p.x * w, p.y * h, jShadow, jointShadowPaint)
                canvas.drawCircle(p.x * w, p.y * h, jRadius, jointPaint)
            }
        }

        if (output.handVisible) {
            val px = output.pointerX * w
            val py = output.pointerY * h
            val ringRadius = if (output.isPinching) context.dpF(10) else context.dpF(15)
            val pinchColor = if (output.isPinching) Color.rgb(255, 105, 180) else Color.WHITE
            pointerHaloPaint.color = if (output.isPinching) Color.argb(110, 255, 105, 180) else Color.argb(65, 255, 255, 255)
            pointerRingPaint.color = pinchColor
            pointerPaint.color = pinchColor
            canvas.drawCircle(px, py, ringRadius, pointerHaloPaint)
            canvas.drawCircle(px, py, ringRadius, pointerRingPaint)
            canvas.drawCircle(
                px,
                py,
                if (output.isPinching) context.dpF(5) else context.dpF(3),
                pointerPaint,
            )
        }

        if (output.palmButtonVisible) {
            val bx = output.palmButtonX * w
            val by = output.palmButtonY * h
            val rad = context.dpF(24)
            canvas.drawCircle(bx, by, rad, palmBgPaint)
            canvas.drawCircle(bx, by, rad, palmStrokePaint)
            val iconRes = if (launcherOpen) R.drawable.ic_close else R.drawable.ic_apps_grid
            ContextCompat.getDrawable(context, iconRes)?.mutate()?.let { drawable ->
                val halfIcon = context.dp(12)
                drawable.setTint(Color.WHITE)
                drawable.setBounds(
                    (bx - halfIcon).toInt(),
                    (by - halfIcon).toInt(),
                    (bx + halfIcon).toInt(),
                    (by + halfIcon).toInt(),
                )
                drawable.draw(canvas)
            }
        }
    }
}
