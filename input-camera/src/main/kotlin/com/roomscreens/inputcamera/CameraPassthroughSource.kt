package com.roomscreens.inputcamera

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

sealed class CameraState {
    data object Idle : CameraState()
    data object Starting : CameraState()
    data class Active(val width: Int, val height: Int, val fpsEstimate: Float = 0f) : CameraState()
    data class PermissionDenied(val reason: String) : CameraState()
    data class Unavailable(val reason: String) : CameraState()
}

data class CameraHardwareInfo(
    val rearCameraCount: Int,
    val focalLengthMm: Float?,
    val horizontalFovDeg: Float?,
    val verticalFovDeg: Float?,
)

data class CameraLatencyStats(
    val sampleCount: Int,
    val lastMs: Float,
    val p50Ms: Float,
    val p95Ms: Float,
)

/**
 * Single rear-camera source (CameraX + Camera2 interop) optimized for low-latency passthrough:
 *  - [startDirectSurface] binds Preview directly to the display SurfaceView surface (zero GL copy).
 *  - [start] binds Preview to a GL SurfaceTexture (used for side-by-side stereo mode).
 *  - Disables heavy video/optical stabilization & heavy noise reduction via Camera2Interop and
 *    selects the lowest-latency supported AE target FPS range up to 60 fps.
 *  - Only binds ImageAnalysis when [frameAnalyzer] is non-null (zero per-frame CPU copy otherwise).
 */
class CameraPassthroughSource(
    private val context: Context,
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var activeSurface: Surface? = null
    private var ownsActiveSurface: Boolean = false
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var lastFrameTimestampNs: Long = 0L

    private val latencyRing = FloatArray(120)
    private var latencyWriteIdx = 0
    private var latencyValidCount = 0
    private var totalMeasuredSamples = 0L
    @Volatile private var selectedFpsRangeLabel: String = "default"
    @Volatile private var activeModeLabel: String = "idle"
    @Volatile var timestampSourceRealtime: Boolean = false
        private set

    @Volatile var maxInterFrameGapMs: Long = 0L
        private set

    fun latencyStats(): CameraLatencyStats? {
        synchronized(latencyRing) {
            if (latencyValidCount == 0) return null
            val copy = FloatArray(latencyValidCount)
            for (i in 0 until latencyValidCount) {
                copy[i] = latencyRing[i]
            }
            val last = latencyRing[(latencyWriteIdx - 1 + latencyRing.size) % latencyRing.size]
            copy.sort()
            val p50 = copy[(copy.size * 0.50f).toInt().coerceIn(0, copy.lastIndex)]
            val p95 = copy[(copy.size * 0.95f).toInt().coerceIn(0, copy.lastIndex)]
            return CameraLatencyStats(
                sampleCount = latencyValidCount,
                lastMs = last,
                p50Ms = p50,
                p95Ms = p95,
            )
        }
    }

    fun probeHardware(): CameraHardwareInfo {
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return CameraHardwareInfo(0, null, null, null)
            var rearCount = 0
            var focalMm: Float? = null
            var hFov: Float? = null
            var vFov: Float? = null
            for (id in manager.cameraIdList) {
                val chars = manager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    rearCount++
                    if (focalMm == null) {
                        val focals = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                        if (focals != null && focals.isNotEmpty()) {
                            focalMm = focals[0]
                            if (sensorSize != null && focalMm > 0f) {
                                hFov = Math.toDegrees(
                                    2.0 * kotlin.math.atan((sensorSize.width / (2.0 * focalMm))),
                                ).toFloat()
                                vFov = Math.toDegrees(
                                    2.0 * kotlin.math.atan((sensorSize.height / (2.0 * focalMm))),
                                ).toFloat()
                            }
                        }
                    }
                }
            }
            CameraHardwareInfo(rearCount, focalMm, hFov, vFov)
        } catch (_: Throwable) {
            CameraHardwareInfo(0, null, null, null)
        }
    }

    fun startDirectSurface(
        lifecycleOwner: LifecycleOwner,
        displaySurface: Surface,
        targetResolution: Size = Size(1280, 720),
        displayRotation: Int = Surface.ROTATION_0,
        frameAnalyzer: ((ImageProxy) -> Unit)? = null,
        onPreviewResolution: ((Size) -> Unit)? = null,
        onStateChanged: (CameraState) -> Unit,
    ) {
        activeModeLabel = "direct_surface"
        startInternal(
            lifecycleOwner = lifecycleOwner,
            targetResolution = targetResolution,
            displayRotation = displayRotation,
            frameAnalyzer = frameAnalyzer,
            onStateChanged = onStateChanged,
            surfaceProvider = { request ->
                val size = request.resolution
                if (!displaySurface.isValid) {
                    onStateChanged(CameraState.Unavailable("Display surface is invalid."))
                    return@startInternal
                }
                onPreviewResolution?.invoke(size)
                releaseOwnedSurface()
                activeSurface = displaySurface
                ownsActiveSurface = false
                request.provideSurface(displaySurface, ContextCompat.getMainExecutor(context)) {
                    if (activeSurface === displaySurface) activeSurface = null
                }
                onStateChanged(CameraState.Active(size.width, size.height))
            },
        )
    }

    fun start(
        lifecycleOwner: LifecycleOwner,
        surfaceTexture: SurfaceTexture,
        targetResolution: Size = Size(1280, 720),
        displayRotation: Int = Surface.ROTATION_0,
        frameAnalyzer: ((ImageProxy) -> Unit)? = null,
        onStateChanged: (CameraState) -> Unit,
    ) {
        activeModeLabel = "gl_oes_texture"
        startInternal(
            lifecycleOwner = lifecycleOwner,
            targetResolution = targetResolution,
            displayRotation = displayRotation,
            frameAnalyzer = frameAnalyzer,
            onStateChanged = onStateChanged,
            surfaceProvider = { request ->
                val size = request.resolution
                surfaceTexture.setDefaultBufferSize(size.width, size.height)
                releaseOwnedSurface()
                val surface = Surface(surfaceTexture)
                activeSurface = surface
                ownsActiveSurface = true
                request.provideSurface(surface, ContextCompat.getMainExecutor(context)) {
                    surface.release()
                    if (activeSurface === surface) activeSurface = null
                }
                onStateChanged(CameraState.Active(size.width, size.height))
            },
        )
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun startInternal(
        lifecycleOwner: LifecycleOwner,
        targetResolution: Size,
        displayRotation: Int,
        frameAnalyzer: ((ImageProxy) -> Unit)?,
        onStateChanged: (CameraState) -> Unit,
        surfaceProvider: Preview.SurfaceProvider,
    ) {
        onStateChanged(CameraState.Starting)
        resetLatencyStats()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        onStateChanged(CameraState.Unavailable("لا توجد كاميرا خلفية على هذا الجهاز."))
                        return@addListener
                    }

                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                targetResolution,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            ),
                        )
                        .build()

                    val previewBuilder = Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setTargetRotation(displayRotation)

                    applyLowLatencyCamera2Options(previewBuilder)

                    val preview = previewBuilder.build()
                    preview.setSurfaceProvider(surfaceProvider)

                    provider.unbindAll()
                    if (frameAnalyzer != null) {
                        val analysisResSelector = ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(480, 360),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                ),
                            )
                            .build()
                        val analysis = ImageAnalysis.Builder()
                            .setResolutionSelector(analysisResSelector)
                            .setTargetRotation(displayRotation)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setImageQueueDepth(1)
                            .build()
                        analysis.setAnalyzer(analysisExecutor) { image ->
                            val now = System.nanoTime()
                            if (lastFrameTimestampNs != 0L) {
                                val gapMs = (now - lastFrameTimestampNs) / 1_000_000L
                                if (gapMs > maxInterFrameGapMs) maxInterFrameGapMs = gapMs
                            }
                            lastFrameTimestampNs = now
                            frameAnalyzer(image)
                        }
                        val camera = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                        runCatching { Camera2CameraInfo.from(camera.cameraInfo) }
                    } else {
                        val camera = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                        )
                        runCatching { Camera2CameraInfo.from(camera.cameraInfo) }
                    }
                } catch (t: Throwable) {
                    onStateChanged(CameraState.Unavailable(t.message ?: "تعذّر تشغيل الكاميرا."))
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun applyLowLatencyCamera2Options(previewBuilder: Preview.Builder) {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        var bestFpsRange: Range<Int>? = null
        var isRealtime = false

        runCatching {
            if (manager != null) {
                for (id in manager.cameraIdList) {
                    val chars = manager.getCameraCharacteristics(id)
                    if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                        val tsSource = chars.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
                        isRealtime = tsSource == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
                        val ranges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                        bestFpsRange = chooseLowLatencyFpsRange(ranges)
                        break
                    }
                }
            }
        }
        timestampSourceRealtime = isRealtime
        selectedFpsRangeLabel = bestFpsRange?.let { "[${it.lower},${it.upper}]" } ?: "default"

        val extender = Camera2Interop.Extender(previewBuilder)
        runCatching {
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF,
            )
            extender.setCaptureRequestOption(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF,
            )
            extender.setCaptureRequestOption(
                CaptureRequest.NOISE_REDUCTION_MODE,
                CaptureRequest.NOISE_REDUCTION_MODE_FAST,
            )
            extender.setCaptureRequestOption(
                CaptureRequest.EDGE_MODE,
                CaptureRequest.EDGE_MODE_FAST,
            )
            bestFpsRange?.let { range ->
                extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, range)
            }
            extender.setSessionCaptureCallback(captureLatencyCallback)
        }
    }

    private fun chooseLowLatencyFpsRange(ranges: Array<Range<Int>>?): Range<Int>? {
        if (ranges == null || ranges.isEmpty()) return null
        val eligible = ranges.filter { it.upper <= 60 }
        val pool = if (eligible.isNotEmpty()) eligible else ranges.toList()
        return pool.maxWithOrNull(
            compareBy<Range<Int>> { it.upper }.thenBy { it.lower },
        )
    }

    private val captureLatencyCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult,
        ) {
            if (!timestampSourceRealtime) return
            val sensorTs = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: return
            val nowNs = SystemClock.elapsedRealtimeNanos()
            val deltaMs = (nowNs - sensorTs) / 1_000_000f
            if (deltaMs !in 0.5f..500f) return

            var logSample: CameraLatencyStats? = null
            synchronized(latencyRing) {
                latencyRing[latencyWriteIdx] = deltaMs
                latencyWriteIdx = (latencyWriteIdx + 1) % latencyRing.size
                if (latencyValidCount < latencyRing.size) latencyValidCount++
                totalMeasuredSamples++
                if (totalMeasuredSamples % 30L == 0L) {
                    logSample = latencyStats()
                }
            }
            logSample?.let { s ->
                Log.i(
                    LATENCY_TAG,
                    "camera_pipeline_ms mode=$activeModeLabel n=$totalMeasuredSamples last=${"%.1f".format(s.lastMs)} p50=${"%.1f".format(s.p50Ms)} p95=${"%.1f".format(s.p95Ms)} fps=$selectedFpsRangeLabel",
                )
            }
        }
    }

    private fun resetLatencyStats() {
        synchronized(latencyRing) {
            latencyWriteIdx = 0
            latencyValidCount = 0
            totalMeasuredSamples = 0L
        }
    }

    private fun releaseOwnedSurface() {
        if (ownsActiveSurface) {
            activeSurface?.release()
        }
        activeSurface = null
        ownsActiveSurface = false
    }

    fun stop() {
        runCatching { cameraProvider?.unbindAll() }
        releaseOwnedSurface()
        lastFrameTimestampNs = 0L
        activeModeLabel = "idle"
    }

    fun release() {
        stop()
        analysisExecutor.shutdown()
    }

    companion object {
        const val LATENCY_TAG = "RoomScreensLatency"
    }
}
