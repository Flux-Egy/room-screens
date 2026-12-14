package com.roomscreens.rendergl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.roomscreens.spatial.HeadPose
import com.roomscreens.spatial.PanelRecord
import com.roomscreens.spatial.RayPanelIntersection
import com.roomscreens.spatial.SpatialConstants
import com.roomscreens.spatial.TouchLookController
import com.roomscreens.spatial.ViewerProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SpatialRenderer(
    private val onCameraSurfaceReady: (SurfaceTexture) -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var cameraBackgroundEnabled: Boolean = false
    @Volatile var panoramaBackgroundEnabled: Boolean = false
    @Volatile var stereoEnabled: Boolean = false
    @Volatile var viewerProfile: ViewerProfile = ViewerProfile.NEUTRAL_UNCALIBRATED
    @Volatile var verticalFovDeg: Float = 62f
    @Volatile var curvatureStrength: Float = 1.0f
    @Volatile var activePanels: List<PanelRecord> = emptyList()
    @Volatile var highlightedPanelId: String? = null
    @Volatile var showCentreCursor: Boolean = true
    @Volatile var dwellProgress: Float = 0f
    @Volatile var dwellConfirmPulse: Float = 0f
    @Volatile var cursorHighlighted: Boolean = false
    @Volatile var sensorHeadPose: HeadPose? = null
    @Volatile var horizonLockEnabled: Boolean = true
    @Volatile var lastFrameTimeMs: Float = 16.6f
        private set
    @Volatile var gpuRendererString: String = "unknown"
        private set
    @Volatile var glesVersionString: String = "unknown"
        private set
    @Volatile var maxTextureSize: Int = 0
        private set

    val touchLook = TouchLookController()

    private var viewportWidth = 1
    private var viewportHeight = 1

    private var oesProgram = 0
    private var gradientProgram = 0
    private var panoramaProgram = 0
    private var panelProgram = 0
    private var cursorProgram = 0

    private var cameraTextureId = 0
    private var panoramaTextureId = 0
    @Volatile private var pendingPanoramaBitmap: Bitmap? = null
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private val cameraFrameAvailable = AtomicBoolean(false)
    private val stMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    private val panelTextures = ConcurrentHashMap<String, Int>()
    private val pendingBitmaps = ConcurrentHashMap<String, Bitmap>()

    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    private var lastRenderNs = 0L

    private val fullScreenQuad: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            -1f, -1f, 0f, 0f,
            1f, -1f, 1f, 0f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 1f, 1f,
        ),
    )

    fun effectiveHeadPose(): HeadPose {
        val sensor = sensorHeadPose
        return if (sensor != null) {
            HeadPose(
                yawDeg = SpatialConstants.normalizeAngleDeg(sensor.yawDeg + touchLook.yawDeg),
                pitchDeg = (sensor.pitchDeg + touchLook.pitchDeg).coerceIn(-85f, 85f),
                rollDeg = if (horizonLockEnabled) 0f else sensor.rollDeg,
                positionMeters = sensor.positionMeters,
                timestampMs = sensor.timestampMs,
            )
        } else {
            HeadPose(
                yawDeg = touchLook.yawDeg,
                pitchDeg = touchLook.pitchDeg,
                rollDeg = 0f,
                timestampMs = System.currentTimeMillis(),
            )
        }
    }

    fun updatePanelBitmap(panelId: String, bitmap: Bitmap) {
        pendingBitmaps[panelId] = bitmap
    }

    fun updateEnvironmentBitmap(bitmap: Bitmap) {
        pendingPanoramaBitmap = bitmap
    }

    fun removePanelTexture(panelId: String) {
        pendingBitmaps.remove(panelId)
        panelTextures.remove(panelId)
    }

    fun hitTestScreenTap(xPx: Float, yPx: Float): RayPanelIntersection.Hit? {
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        val ndcX = (2f * xPx / viewportWidth) - 1f
        val ndcY = 1f - (2f * yPx / viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val pose = effectiveHeadPose()
        val ray = RayPanelIntersection.screenNdcToRay(
            ndcX = ndcX,
            ndcY = ndcY,
            aspect = aspect,
            verticalFovDeg = verticalFovDeg,
            yawDeg = pose.yawDeg,
            pitchDeg = pose.pitchDeg,
        )
        var best: RayPanelIntersection.Hit? = null
        var bestZ = Int.MIN_VALUE
        for (panel in activePanels) {
            val hit = RayPanelIntersection.intersect(ray, panel)
            if (hit != null && (best == null || panel.zOrder > bestZ || (panel.zOrder == bestZ && hit.distance < best.distance))) {
                best = hit
                bestZ = panel.zOrder
            }
        }
        return best
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.06f, 0.06f, 0.07f, 1f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        gpuRendererString = GLES30.glGetString(GLES30.GL_RENDERER) ?: "unknown"
        glesVersionString = GLES30.glGetString(GLES30.GL_VERSION) ?: "unknown"
        val maxTex = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTex, 0)
        maxTextureSize = maxTex[0]

        oesProgram = buildProgram(BG_VERTEX_SHADER, OES_FRAGMENT_SHADER)
        gradientProgram = buildProgram(BG_VERTEX_SHADER, GRADIENT_FRAGMENT_SHADER)
        panoramaProgram = buildProgram(BG_VERTEX_SHADER, PANORAMA_FRAGMENT_SHADER)
        panelProgram = buildProgram(PANEL_VERTEX_SHADER, PANEL_FRAGMENT_SHADER)
        cursorProgram = buildProgram(BG_VERTEX_SHADER, CURSOR_FRAGMENT_SHADER)

        cameraTextureId = createExternalTexture()
        panoramaTextureId = create2DTexture()
        val st = SurfaceTexture(cameraTextureId)
        st.setOnFrameAvailableListener { cameraFrameAvailable.set(true) }
        cameraSurfaceTexture = st
        onCameraSurfaceReady(st)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        if (lastRenderNs != 0L) {
            lastFrameTimeMs = (now - lastRenderNs) / 1_000_000f
        }
        lastRenderNs = now

        if (cameraFrameAvailable.compareAndSet(true, false)) {
            cameraSurfaceTexture?.let { st ->
                st.updateTexImage()
                st.getTransformMatrix(stMatrix)
            }
        }

        uploadPendingPanelBitmaps()
        val panoBmp = pendingPanoramaBitmap
        if (panoBmp != null) {
            pendingPanoramaBitmap = null
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, panoramaTextureId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, panoBmp, 0)
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        if (stereoEnabled) {
            val halfW = (viewportWidth / 2).coerceAtLeast(1)
            val halfIpd = viewerProfile.halfIpdMeters
            val camShift = viewerProfile.cameraShiftNormalized()
            renderEye(0, 0, halfW, viewportHeight, eyeOffsetX = -halfIpd, cameraShiftU = camShift - 0.015f, roundedMask = true)
            renderEye(halfW, 0, viewportWidth - halfW, viewportHeight, eyeOffsetX = halfIpd, cameraShiftU = camShift + 0.015f, roundedMask = true)
        } else {
            renderEye(0, 0, viewportWidth, viewportHeight, eyeOffsetX = 0f, cameraShiftU = 0f, roundedMask = false)
        }
    }

    private fun renderEye(
        vpX: Int,
        vpY: Int,
        vpW: Int,
        vpH: Int,
        eyeOffsetX: Float,
        cameraShiftU: Float,
        roundedMask: Boolean,
    ) {
        GLES30.glViewport(vpX, vpY, vpW, vpH)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        if (panoramaBackgroundEnabled) {
            drawPanoramaBackground(effectiveHeadPose())
        } else if (cameraBackgroundEnabled) {
            drawCameraBackground(cameraShiftU, roundedMask)
        } else {
            drawGradientBackground()
        }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        val aspect = vpW.toFloat() / vpH.coerceAtLeast(1).toFloat()
        val fov = if (stereoEnabled) viewerProfile.verticalFovDeg else verticalFovDeg
        Matrix.perspectiveM(projectionMatrix, 0, fov, aspect, 0.1f, 50f)

        val pose = effectiveHeadPose()
        val lookRay = pose.forwardRay()
        val rollRad = Math.toRadians(pose.rollDeg.toDouble())
        val upX = sin(rollRad).toFloat()
        val upY = cos(rollRad).toFloat()
        Matrix.setLookAtM(
            viewMatrix,
            0,
            eyeOffsetX, 0f, 0f,
            eyeOffsetX + lookRay.x, lookRay.y, lookRay.z,
            upX, upY, 0f,
        )
        Matrix.multiplyMM(vpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

        for (panel in activePanels.sortedBy { it.zOrder }) {
            drawPanel(panel)
        }

        if (showCentreCursor) {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            drawCentreCursor(aspect)
        }
    }

    private fun drawCentreCursor(aspect: Float) {
        GLES30.glUseProgram(cursorProgram)
        val posLoc = GLES30.glGetAttribLocation(cursorProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(cursorProgram, "aTexCoord")
        val aspectLoc = GLES30.glGetUniformLocation(cursorProgram, "uAspect")
        val progressLoc = GLES30.glGetUniformLocation(cursorProgram, "uDwellProgress")
        val pulseLoc = GLES30.glGetUniformLocation(cursorProgram, "uConfirmPulse")
        val hiLoc = GLES30.glGetUniformLocation(cursorProgram, "uHighlighted")

        GLES30.glUniform1f(aspectLoc, aspect)
        GLES30.glUniform1f(progressLoc, dwellProgress.coerceIn(0f, 1f))
        GLES30.glUniform1f(pulseLoc, dwellConfirmPulse.coerceIn(0f, 1f))
        GLES30.glUniform1f(hiLoc, if (cursorHighlighted) 1.0f else 0.0f)

        fullScreenQuad.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)
        fullScreenQuad.position(2)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
    }

    private fun drawCameraBackground(cameraShiftU: Float, roundedMask: Boolean) {
        GLES30.glUseProgram(oesProgram)
        val posLoc = GLES30.glGetAttribLocation(oesProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(oesProgram, "aTexCoord")
        val matLoc = GLES30.glGetUniformLocation(oesProgram, "uStMatrix")
        val texLoc = GLES30.glGetUniformLocation(oesProgram, "uCameraTex")
        val shiftLoc = GLES30.glGetUniformLocation(oesProgram, "uShiftU")
        val maskLoc = GLES30.glGetUniformLocation(oesProgram, "uRoundedMask")

        GLES30.glUniformMatrix4fv(matLoc, 1, false, stMatrix, 0)
        GLES30.glUniform1f(shiftLoc, cameraShiftU)
        GLES30.glUniform1f(maskLoc, if (roundedMask) 1.0f else 0.0f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        GLES30.glUniform1i(texLoc, 0)

        fullScreenQuad.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)
        fullScreenQuad.position(2)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
    }

    private fun drawPanoramaBackground(pose: HeadPose) {
        GLES30.glUseProgram(panoramaProgram)
        val posLoc = GLES30.glGetAttribLocation(panoramaProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(panoramaProgram, "aTexCoord")
        val yawLoc = GLES30.glGetUniformLocation(panoramaProgram, "uYawNorm")
        val pitchLoc = GLES30.glGetUniformLocation(panoramaProgram, "uPitchNorm")
        val texLoc = GLES30.glGetUniformLocation(panoramaProgram, "uPanoTex")

        GLES30.glUniform1f(yawLoc, pose.yawDeg / 360f)
        GLES30.glUniform1f(pitchLoc, pose.pitchDeg / 180f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, panoramaTextureId)
        GLES30.glUniform1i(texLoc, 0)

        fullScreenQuad.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)
        fullScreenQuad.position(2)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
    }

    private fun drawGradientBackground() {
        GLES30.glUseProgram(gradientProgram)
        val posLoc = GLES30.glGetAttribLocation(gradientProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(gradientProgram, "aTexCoord")

        fullScreenQuad.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)
        fullScreenQuad.position(2)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 16, fullScreenQuad)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
    }

    private fun drawPanel(panel: PanelRecord) {
        val texId = panelTextures[panel.id] ?: return
        val mesh = buildPanelMesh(panel, curvatureStrength.coerceIn(0f, 1f))

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES30.glUseProgram(panelProgram)
        val posLoc = GLES30.glGetAttribLocation(panelProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(panelProgram, "aTexCoord")
        val mvpLoc = GLES30.glGetUniformLocation(panelProgram, "uMvpMatrix")
        val texLoc = GLES30.glGetUniformLocation(panelProgram, "uPanelTex")
        val hiLoc = GLES30.glGetUniformLocation(panelProgram, "uHighlight")

        GLES30.glUniformMatrix4fv(mvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniform1f(hiLoc, if (panel.id == highlightedPanelId) 1.0f else 0.0f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glUniform1i(texLoc, 0)

        val buf = createFloatBuffer(mesh)
        buf.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 3, GLES30.GL_FLOAT, false, 20, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 20, buf)

        val vertexCount = mesh.size / 5
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, vertexCount)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
    }

    private fun buildPanelMesh(panel: PanelRecord, bendAmount: Float): FloatArray {
        val segments = panel.curveSegments
        val data = FloatArray((segments + 1) * 2 * 5)
        val r = panel.pose.distanceMeters
        val centerAz = Math.toRadians(panel.pose.azimuthDeg.toDouble())
        val centerEl = Math.toRadians(panel.pose.elevationDeg.toDouble())
        val halfW = panel.widthMeters / 2f
        val halfH = panel.heightMeters / 2f
        val widthRad = Math.toRadians(panel.widthDeg.toDouble())

        val cx = (r * cos(centerEl) * sin(centerAz)).toFloat()
        val cy = (r * sin(centerEl)).toFloat()
        val cz = (-r * cos(centerEl) * cos(centerAz)).toFloat()
        val rightX = cos(centerAz).toFloat()
        val rightZ = sin(centerAz).toFloat()

        var idx = 0
        for (i in 0..segments) {
            val u = i.toFloat() / segments.toFloat()
            val xLocal = (u - 0.5f) * 2f * halfW
            val flatX = cx + xLocal * rightX
            val flatZ = cz + xLocal * rightZ

            val px: Float
            val pz: Float
            if (panel.isCurved && bendAmount > 0.01f) {
                val az = centerAz + (u - 0.5f) * widthRad
                val curvedX = (r * cos(centerEl) * sin(az)).toFloat()
                val curvedZ = (-r * cos(centerEl) * cos(az)).toFloat()
                px = flatX + (curvedX - flatX) * bendAmount
                pz = flatZ + (curvedZ - flatZ) * bendAmount
            } else {
                px = flatX
                pz = flatZ
            }

            data[idx++] = px
            data[idx++] = cy + halfH
            data[idx++] = pz
            data[idx++] = u
            data[idx++] = 0f

            data[idx++] = px
            data[idx++] = cy - halfH
            data[idx++] = pz
            data[idx++] = u
            data[idx++] = 1f
        }
        return data
    }

    private fun uploadPendingPanelBitmaps() {
        val entries = pendingBitmaps.entries.toList()
        for ((panelId, bmp) in entries) {
            pendingBitmaps.remove(panelId)
            val texId = panelTextures.getOrPut(panelId) { create2DTexture() }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        }
    }

    private fun createExternalTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun create2DTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    private fun createFloatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(values)
                position(0)
            }

    companion object {
        fun renderTestCardBitmap(
            title: String,
            subtitle: String,
            tapCount: Int,
            isHighlighted: Boolean,
            handleTinted: Boolean = false,
            sharedScreenBadge: Boolean = false,
            enlargeHint: Boolean = false,
            isPlaying: Boolean = false,
        ): Bitmap {
            val w = 768
            val h = 500
            val cardBottom = h - 78f
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            // Reference frosted neutral-gray card (never navy blue)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isHighlighted) Color.argb(232, 46, 46, 52) else Color.argb(220, 34, 34, 38)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (isHighlighted) 4f else 2.5f
                color = if (isHighlighted) Color.argb(200, 255, 255, 255) else Color.argb(110, 255, 255, 255)
            }
            val rect = RectF(10f, 10f, w - 10f, cardBottom)
            canvas.drawRoundRect(rect, 28f, 28f, bgPaint)
            canvas.drawRoundRect(rect, 28f, 28f, borderPaint)

            if (sharedScreenBadge) {
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(198, 40, 40) }
                val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 22f
                    isFakeBoldText = true
                }
                canvas.drawRoundRect(RectF(w - 246f, 24f, w - 26f, 64f), 14f, 14f, badgeBg)
                canvas.drawText("SHARED SCREEN", w - 228f, 52f, badgeText)
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 38f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 235, 235, 240)
                textSize = 26f
            }
            canvas.drawText(title, 40f, 104f, titlePaint)
            if (enlargeHint) {
                val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 213, 79)
                    textSize = 30f
                    isFakeBoldText = true
                }
                canvas.drawText("Enlarge panel to read text", 40f, 190f, warnPaint)
            } else {
                canvas.drawText(subtitle, 40f, 174f, bodyPaint)
                canvas.drawText("Activations: $tapCount", 40f, 240f, bodyPaint)
            }

            // Reference attached bottom frosted control pill directly below the window (03.mp4 / 06.mp4 / 07.mp4)
            val pillRect = RectF(w * 0.20f, cardBottom + 10f, w * 0.80f, cardBottom + 54f)
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 38, 38, 42) }
            val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(90, 255, 255, 255)
            }
            canvas.drawRoundRect(pillRect, 22f, 22f, pillBg)
            canvas.drawRoundRect(pillRect, 22f, 22f, pillStroke)

            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                textAlign = Paint.Align.CENTER
            }
            val cy = pillRect.centerY() + 7f
            val icons = listOf("↺", if (isPlaying) "⏸" else "▶", "↻", "🔊", "⤢", "✕")
            val step = (pillRect.width() - 40f) / (icons.size - 1)
            icons.forEachIndexed { idx, glyph ->
                val ix = pillRect.left + 20f + idx * step
                if (idx == 1) {
                    val activeCircle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 255, 255, 255) }
                    canvas.drawCircle(ix, pillRect.centerY(), 17f, activeCircle)
                    iconPaint.color = Color.rgb(24, 24, 28)
                    canvas.drawText(glyph, ix, cy, iconPaint)
                    iconPaint.color = Color.WHITE
                } else if (idx == icons.lastIndex) {
                    iconPaint.color = Color.rgb(255, 110, 110)
                    canvas.drawText(glyph, ix, cy, iconPaint)
                    iconPaint.color = Color.WHITE
                } else {
                    canvas.drawText(glyph, ix, cy, iconPaint)
                }
            }

            // Bottom centre handle pill (white by default, pink when pinched per 07.mp4 00:04)
            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (handleTinted) Color.rgb(255, 105, 180) else Color.argb(225, 255, 255, 255)
            }
            canvas.drawRoundRect(RectF(w * 0.40f, h - 14f, w * 0.60f, h - 5f), 5f, 5f, handlePaint)

            // Bottom-right curved white corner resize L-bracket (F-05)
            val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                strokeWidth = 5f
                strokeCap = Paint.Cap.ROUND
                style = Paint.Style.STROKE
            }
            canvas.drawLine(w - 44f, cardBottom - 6f, w - 16f, cardBottom - 6f, bracketPaint)
            canvas.drawLine(w - 16f, cardBottom - 34f, w - 16f, cardBottom - 6f, bracketPaint)
            return bmp
        }

        private const val BG_VERTEX_SHADER = """#version 300 es
            in vec2 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                vTexCoord = aTexCoord;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        private const val OES_FRAGMENT_SHADER = """#version 300 es
            #extension GL_OES_EGL_image_external_essl3 : require
            precision mediump float;
            uniform samplerExternalOES uCameraTex;
            uniform mat4 uStMatrix;
            uniform float uShiftU;
            uniform float uRoundedMask;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                if (uRoundedMask > 0.5) {
                    vec2 q = abs(vTexCoord - vec2(0.5)) - vec2(0.42);
                    if (length(max(q, 0.0)) > 0.07) {
                        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
                        return;
                    }
                }
                vec2 shifted = vec2(clamp(vTexCoord.x + uShiftU, 0.0, 1.0), vTexCoord.y);
                vec2 uv = (uStMatrix * vec4(shifted, 0.0, 1.0)).xy;
                fragColor = texture(uCameraTex, uv);
            }
        """

        private const val GRADIENT_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec3 bottom = vec3(0.08, 0.08, 0.09);
                vec3 top = vec3(0.14, 0.14, 0.16);
                fragColor = vec4(mix(bottom, top, vTexCoord.y), 1.0);
            }
        """

        private const val PANORAMA_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform sampler2D uPanoTex;
            uniform float uYawNorm;
            uniform float uPitchNorm;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                // Seamless horizontal wrap around 360 degrees (u wraps in [0,1])
                float u = fract(uYawNorm + (vTexCoord.x - 0.5) * 0.32 + 0.5);
                float v = clamp(0.5 - uPitchNorm + (0.5 - vTexCoord.y) * 0.45, 0.01, 0.99);
                fragColor = texture(uPanoTex, vec2(u, v));
            }
        """

        private const val PANEL_VERTEX_SHADER = """#version 300 es
            uniform mat4 uMvpMatrix;
            in vec3 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                vTexCoord = aTexCoord;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val PANEL_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform sampler2D uPanelTex;
            uniform float uHighlight;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec4 c = texture(uPanelTex, vTexCoord);
                vec3 tint = mix(c.rgb, c.rgb + vec3(0.08, 0.12, 0.16), uHighlight);
                fragColor = vec4(tint, c.a);
            }
        """

        // Reference centre white circle cursor with radial dwell fill and confirmation pulse (02.mp4 00:12-00:23)
        private const val CURSOR_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform float uAspect;
            uniform float uDwellProgress;
            uniform float uConfirmPulse;
            uniform float uHighlighted;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec2 d = (vTexCoord - vec2(0.5)) * vec2(uAspect, 1.0);
                float dist = length(d);
                float pulseExpand = uConfirmPulse * 0.012;
                float outerHalo = 0.024 + pulseExpand;
                float ringOuter = 0.019 + pulseExpand * 0.6;
                float ringInner = 0.014;
                if (dist > outerHalo) {
                    discard;
                }
                if (uConfirmPulse > 0.05 && dist > ringInner && dist <= outerHalo) {
                    fragColor = vec4(1.0, 1.0, 1.0, uConfirmPulse * 0.90);
                    return;
                }
                float angle = atan(d.x, d.y);
                float normAngle = mod(angle + 6.2831853, 6.2831853) / 6.2831853;
                if (dist < ringInner) {
                    if (uDwellProgress > 0.01 && normAngle <= uDwellProgress) {
                        fragColor = vec4(1.0, 1.0, 1.0, 0.95);
                    } else if (dist < 0.004) {
                        fragColor = vec4(1.0, 1.0, 1.0, 0.85);
                    } else {
                        fragColor = vec4(1.0, 1.0, 1.0, 0.28 + 0.14 * uHighlighted);
                    }
                } else if (dist <= ringOuter) {
                    fragColor = vec4(1.0, 1.0, 1.0, mix(0.85, 1.0, uHighlighted));
                } else {
                    fragColor = vec4(0.0, 0.0, 0.0, 0.45);
                }
            }
        """
    }
}
