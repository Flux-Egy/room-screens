package com.roomscreens.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.roomscreens.spatial.HandGestureFrameOutput
import com.roomscreens.spatial.LandmarkPoint

/**
 * Tracked hand joint-and-bone overlay in the reference pure-white style (01.mp4 00:36-00:41; Checklist #4)
 * plus the palm-attached frosted-glass button (07.mp4 00:00-00:02; F-26, R-14).
 * Automatically shown while hand tracking is active and hidden when hand tracking is off.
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
        strokeWidth = 8f
        strokeCap = Paint.Cap.ROUND
    }
    private val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 5f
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
    private val palmBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 32, 32, 36)
    }
    private val palmStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val palmTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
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
            for (c in connections) {
                val a = pts[c[0]]
                val b = pts[c[1]]
                canvas.drawLine(a.x * w, a.y * h, b.x * w, b.y * h, boneShadowPaint)
                canvas.drawLine(a.x * w, a.y * h, b.x * w, b.y * h, bonePaint)
            }
            for (p in pts) {
                canvas.drawCircle(p.x * w, p.y * h, 9f, jointShadowPaint)
                canvas.drawCircle(p.x * w, p.y * h, 7f, jointPaint)
            }
        }

        if (output.handVisible) {
            pointerPaint.color = if (output.isPinching) Color.rgb(255, 105, 180) else Color.argb(235, 255, 255, 255)
            canvas.drawCircle(output.pointerX * w, output.pointerY * h, if (output.isPinching) 14f else 10f, pointerPaint)
        }

        if (output.palmButtonVisible) {
            val bx = output.palmButtonX * w
            val by = output.palmButtonY * h
            canvas.drawCircle(bx, by, 34f, palmBgPaint)
            canvas.drawCircle(bx, by, 34f, palmStrokePaint)
            val glyph = if (launcherOpen) "✕" else "⊞"
            canvas.drawText(glyph, bx, by + 9f, palmTextPaint)
        }
    }
}
