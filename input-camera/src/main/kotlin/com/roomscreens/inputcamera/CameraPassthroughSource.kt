package com.roomscreens.inputcamera

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraInfo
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

/**
 * Single rear-camera source (CameraX + Camera2 interop) that delivers frames directly
 * into the renderer's GL SurfaceTexture and optionally fans out to an ImageAnalysis
 * consumer (used by hand detection in Phase 4) without copying the preview texture.
 */
class CameraPassthroughSource(
    private val context: Context,
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var activeSurface: Surface? = null
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var lastFrameTimestampNs: Long = 0L
    @Volatile var maxInterFrameGapMs: Long = 0L
        private set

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

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun start(
        lifecycleOwner: LifecycleOwner,
        surfaceTexture: SurfaceTexture,
        targetResolution: Size = Size(1280, 720),
        frameAnalyzer: ((ImageProxy) -> Unit)? = null,
        onStateChanged: (CameraState) -> Unit,
    ) {
        onStateChanged(CameraState.Starting)
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        onStateChanged(CameraState.Unavailable("No rear camera detected on this device."))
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

                    val preview = Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .build()

                    preview.setSurfaceProvider { request ->
                        val size = request.resolution
                        surfaceTexture.setDefaultBufferSize(size.width, size.height)
                        activeSurface?.release()
                        val surface = Surface(surfaceTexture)
                        activeSurface = surface
                        request.provideSurface(surface, ContextCompat.getMainExecutor(context)) {
                            surface.release()
                            if (activeSurface === surface) activeSurface = null
                        }
                        onStateChanged(CameraState.Active(size.width, size.height))
                    }

                    provider.unbindAll()
                    if (frameAnalyzer != null) {
                        val analysis = ImageAnalysis.Builder()
                            .setResolutionSelector(resolutionSelector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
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
                        // Touch Camera2CameraInfo to verify Camera2 interop availability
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
                    onStateChanged(CameraState.Unavailable(t.message ?: "Camera start failed."))
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun stop() {
        runCatching { cameraProvider?.unbindAll() }
        activeSurface?.release()
        activeSurface = null
        lastFrameTimestampNs = 0L
    }

    fun release() {
        stop()
        analysisExecutor.shutdown()
    }
}
