package com.roomscreens.spatial

import kotlin.math.PI
import kotlin.math.abs

/**
 * Pure-Kotlin One-Euro adaptive low-pass filter over 21 hand landmarks.
 * Eliminates high-frequency MediaPipe jitter while keeping fast drags and pinches responsive.
 */
class LandmarkSmoother(
    private val minCutoff: Float = 1.6f,
    private val beta: Float = 0.04f,
    private val dCutoff: Float = 1.0f,
) {
    private var prevTimestampMs: Long = Long.MIN_VALUE
    private val prevX = FloatArray(21)
    private val prevY = FloatArray(21)
    private val prevZ = FloatArray(21)
    private val prevDx = FloatArray(21)
    private val prevDy = FloatArray(21)
    private val prevDz = FloatArray(21)
    private var initialized = false

    fun reset() {
        prevTimestampMs = Long.MIN_VALUE
        initialized = false
    }

    fun filter(landmarks: List<LandmarkPoint>?, timestampMs: Long): List<LandmarkPoint>? {
        if (landmarks == null || landmarks.size < 21) {
            reset()
            return landmarks
        }
        if (!initialized || prevTimestampMs == Long.MIN_VALUE || timestampMs <= prevTimestampMs) {
            for (i in 0 until 21) {
                val p = landmarks[i]
                prevX[i] = p.x
                prevY[i] = p.y
                prevZ[i] = p.z
                prevDx[i] = 0f
                prevDy[i] = 0f
                prevDz[i] = 0f
            }
            prevTimestampMs = timestampMs
            initialized = true
            return landmarks
        }

        val dt = ((timestampMs - prevTimestampMs) / 1000f).coerceIn(1f / 240f, 0.25f)
        prevTimestampMs = timestampMs

        val out = ArrayList<LandmarkPoint>(landmarks.size)
        for (i in 0 until 21) {
            val raw = landmarks[i]
            val sx = smoothScalar(i, raw.x, prevX, prevDx, dt)
            val sy = smoothScalar(i, raw.y, prevY, prevDy, dt)
            val sz = smoothScalar(i, raw.z, prevZ, prevDz, dt)
            out.add(LandmarkPoint(sx, sy, sz))
        }
        for (i in 21 until landmarks.size) {
            out.add(landmarks[i])
        }
        return out
    }

    private fun smoothScalar(
        idx: Int,
        raw: Float,
        prevVal: FloatArray,
        prevDeriv: FloatArray,
        dt: Float,
    ): Float {
        val edx = (raw - prevVal[idx]) / dt
        val aDeriv = alpha(dt, dCutoff)
        val dx = prevDeriv[idx] + aDeriv * (edx - prevDeriv[idx])
        prevDeriv[idx] = dx

        val cutoff = minCutoff + beta * abs(dx)
        val aVal = alpha(dt, cutoff)
        val filtered = prevVal[idx] + aVal * (raw - prevVal[idx])
        prevVal[idx] = filtered
        return filtered
    }

    private fun alpha(dt: Float, cutoff: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff.coerceAtLeast(0.05f))
        return (1f / (1f + tau / dt)).coerceIn(0f, 1f)
    }
}
