package com.roomscreens.inputhand

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import com.roomscreens.spatial.LandmarkPoint
import com.roomscreens.spatial.LandmarkSmoother
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class HandTrackerSettings(
    val minDetectionConfidence: Float = 0.5f,
    val minPresenceConfidence: Float = 0.5f,
    val minTrackingConfidence: Float = 0.5f,
    val preferGpuDelegate: Boolean = true,
    val modelAssetPath: String = "hand_landmarker.task",
)

sealed class HandTrackerStatus {
    data object Disabled : HandTrackerStatus()
    data class Active(val delegateName: String) : HandTrackerStatus()
    data class Failed(val reason: String) : HandTrackerStatus()
}

/**
 * MediaPipe Tasks Vision HandLandmarker wrapper with GPU-first fallback,
 * One-Euro landmark smoothing, and ThermalGovernor-controlled frame pacing.
 */
class MediaPipeHandTracker(
    private val context: Context,
    private val onLandmarks: (List<LandmarkPoint>?, Long) -> Unit,
    private val onStatusChanged: (HandTrackerStatus) -> Unit,
) {
    private var handLandmarker: HandLandmarker? = null
    private val enabled = AtomicBoolean(false)
    private val targetHz = AtomicInteger(30)
    private val smoother = LandmarkSmoother()
    private val rotateMatrix = Matrix()
    private var lastRotationDeg: Int = Int.MIN_VALUE
    private var lastSubmittedMs = 0L
    private var lastDispatchStartMs = 0L

    private val inferenceWindow = FloatArray(100)
    private var inferenceCount = 0
    private var inferenceIndex = 0

    @Volatile var activeDelegateName: String = "disabled"
        private set

    fun averageInferenceMs(): Float? {
        if (inferenceCount == 0) return null
        var sum = 0f
        for (i in 0 until inferenceCount) sum += inferenceWindow[i]
        return sum / inferenceCount
    }

    fun setTargetHz(hz: Int) {
        targetHz.set(hz.coerceIn(0, 60))
        if (hz <= 0) {
            stop()
        }
    }

    fun isEnabled(): Boolean = enabled.get()

    fun start(settings: HandTrackerSettings = HandTrackerSettings()): Boolean {
        stop()
        val assetExists = runCatching {
            context.assets.open(settings.modelAssetPath).use { it.available() > 0 }
        }.getOrDefault(false)
        if (!assetExists) {
            activeDelegateName = "missing_model"
            onStatusChanged(HandTrackerStatus.Failed("Hand landmark model (${settings.modelAssetPath}) not found in assets."))
            return false
        }

        val delegatesToTry = if (settings.preferGpuDelegate) {
            listOf(Delegate.GPU, Delegate.CPU)
        } else {
            listOf(Delegate.CPU)
        }

        var lastError: Throwable? = null
        for (delegate in delegatesToTry) {
            try {
                val baseOptions = BaseOptions.builder()
                    .setModelAssetPath(settings.modelAssetPath)
                    .setDelegate(delegate)
                    .build()
                val options = HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(baseOptions)
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setNumHands(1)
                    .setMinHandDetectionConfidence(settings.minDetectionConfidence)
                    .setMinHandPresenceConfidence(settings.minPresenceConfidence)
                    .setMinTrackingConfidence(settings.minTrackingConfidence)
                    .setResultListener { result, _ -> handleResult(result) }
                    .setErrorListener { err ->
                        onStatusChanged(HandTrackerStatus.Failed(err.message ?: "HandLandmarker runtime error"))
                    }
                    .build()
                handLandmarker = HandLandmarker.createFromOptions(context, options)
                activeDelegateName = delegate.name
                smoother.reset()
                enabled.set(true)
                onStatusChanged(HandTrackerStatus.Active(delegate.name))
                return true
            } catch (t: Throwable) {
                lastError = t
            }
        }

        activeDelegateName = "failed"
        onStatusChanged(
            HandTrackerStatus.Failed(
                "Hand landmark model failed to load: ${lastError?.message ?: "unknown error"}. Gaze pointer remains active.",
            ),
        )
        return false
    }

    fun processCameraFrame(image: ImageProxy) {
        try {
            if (!enabled.get()) return
            val landmarker = handLandmarker ?: return
            val hz = targetHz.get()
            if (hz <= 0) return

            val nowMs = SystemClock.uptimeMillis()
            val minIntervalMs = 1000L / hz.coerceAtLeast(1)
            if (nowMs - lastSubmittedMs < minIntervalMs) return
            lastSubmittedMs = nowMs
            lastDispatchStartMs = nowMs

            val bmp = image.toBitmap()
            val rotated = rotateBitmapIfNeeded(bmp, image.imageInfo.rotationDegrees)
            val mpImage = BitmapImageBuilder(rotated).build()
            landmarker.detectAsync(mpImage, nowMs)
        } catch (_: Throwable) {
            // Isolate frame conversion/inference errors so camera and GL rendering never drop
        } finally {
            image.close()
        }
    }

    fun stop() {
        enabled.set(false)
        smoother.reset()
        val lm = handLandmarker
        handLandmarker = null
        if (lm != null) {
            runCatching { lm.close() }
        }
        activeDelegateName = "disabled"
        onStatusChanged(HandTrackerStatus.Disabled)
    }

    private fun handleResult(result: HandLandmarkerResult) {
        val nowMs = SystemClock.uptimeMillis()
        if (lastDispatchStartMs > 0L && nowMs >= lastDispatchStartMs) {
            val inferMs = (nowMs - lastDispatchStartMs).toFloat()
            inferenceWindow[inferenceIndex] = inferMs
            inferenceIndex = (inferenceIndex + 1) % inferenceWindow.size
            if (inferenceCount < inferenceWindow.size) inferenceCount++
        }

        val firstHand = result.landmarks().firstOrNull()
        val rawPoints = firstHand?.map { lm -> LandmarkPoint(lm.x(), lm.y(), lm.z()) }
        val ts = result.timestampMs().takeIf { it > 0L } ?: nowMs
        val smoothed = smoother.filter(rawPoints, ts)
        onLandmarks(smoothed, ts)
    }

    private fun rotateBitmapIfNeeded(src: Bitmap, rotationDeg: Int): Bitmap {
        if (rotationDeg == 0) return src
        if (lastRotationDeg != rotationDeg) {
            rotateMatrix.reset()
            rotateMatrix.postRotate(rotationDeg.toFloat())
            lastRotationDeg = rotationDeg
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, rotateMatrix, false)
    }
}
