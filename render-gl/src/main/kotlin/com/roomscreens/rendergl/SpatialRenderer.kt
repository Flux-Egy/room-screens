package com.roomscreens.rendergl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.view.Surface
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
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class SpatialRenderer(
    private val onCameraSurfaceReady: (SurfaceTexture) -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var directCameraSurfaceActive: Boolean = false
    @Volatile var suppressPanelsForLauncher: Boolean = false
    @Volatile var suppressPanelsForFocusedOverlay: Boolean = false
    @Volatile var cameraBackgroundEnabled: Boolean = false
    @Volatile var panoramaBackgroundEnabled: Boolean = false
    @Volatile var stereoEnabled: Boolean = false
    @Volatile var viewerProfile: ViewerProfile = ViewerProfile.NEUTRAL_UNCALIBRATED
    @Volatile var verticalFovDeg: Float = 62f
    @Volatile var curvatureStrength: Float = 1.0f
    @Volatile var activePanels: List<PanelRecord> = emptyList()
    @Volatile var highlightedPanelId: String? = null
    @Volatile var tintedHandlePanelId: String? = null
    @Volatile var showCentreCursor: Boolean = true
    @Volatile var showHandheldReticle: Boolean = false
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
    private var oesPanelProgram = 0
    private var chromeProgram = 0
    private var cursorProgram = 0

    private var cameraTextureId = 0
    private var panoramaTextureId = 0
    @Volatile private var pendingPanoramaBitmap: Bitmap? = null
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private val pendingCameraFrames = AtomicInteger(0)
    private val stMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    private val panelTextures = ConcurrentHashMap<String, Int>()
    private val pendingBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val chromeTextureCache = HashMap<Int, Int>()

    private data class SurfaceRequest(
        val panelId: String,
        val widthPx: Int,
        val heightPx: Int,
        val onReady: (Surface) -> Unit,
    )

    private class PanelOesSlot(
        val texId: Int,
        val surfaceTexture: SurfaceTexture,
        val surface: Surface,
        val pendingFrames: AtomicInteger = AtomicInteger(0),
        val stMatrix: FloatArray = FloatArray(16).also { Matrix.setIdentityM(it, 0) },
        @Volatile var hasFrame: Boolean = false,
    )

    private data class AnimatedPose(
        var azimuthDeg: Float,
        var elevationDeg: Float,
        var distanceMeters: Float,
        var widthDeg: Float,
        var aspectRatio: Float,
    )

    private val liveSlots = ConcurrentHashMap<String, PanelOesSlot>()
    private val pendingSurfaceRequests = ConcurrentLinkedQueue<SurfaceRequest>()
    private val pendingSurfaceReleases = ConcurrentLinkedQueue<String>()
    private val animatedPoses = HashMap<String, AnimatedPose>()

    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    private var lastRenderNs = 0L
    private var lastSpringDtSec = 0.016f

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

    fun requestLiveSurface(panelId: String, widthPx: Int, heightPx: Int, onReady: (Surface) -> Unit) {
        pendingSurfaceRequests.add(SurfaceRequest(panelId, widthPx.coerceAtLeast(128), heightPx.coerceAtLeast(128), onReady))
    }

    fun releaseLiveSurface(panelId: String) {
        pendingSurfaceReleases.add(panelId)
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
        releaseLiveSurface(panelId)
        animatedPoses.remove(panelId)
    }

    fun effectiveVerticalFovDeg(vpW: Int = viewportWidth, vpH: Int = viewportHeight): Float {
        if (stereoEnabled) return viewerProfile.verticalFovDeg
        val aspect = vpW.coerceAtLeast(1).toFloat() / vpH.coerceAtLeast(1).toFloat()
        if (aspect >= 1f) return verticalFovDeg
        // Keep >=60° horizontal FOV in portrait so floating windows remain comfortably readable
        val minHalfH = kotlin.math.tan(Math.toRadians(30.0))
        val vRad = 2.0 * kotlin.math.atan(minHalfH / aspect.toDouble())
        return Math.toDegrees(vRad).toFloat().coerceIn(verticalFovDeg, 102f)
    }

    fun effectiveHorizontalFovDeg(vpW: Int = viewportWidth, vpH: Int = viewportHeight): Float {
        val eyeW = if (stereoEnabled) (vpW / 2).coerceAtLeast(1) else vpW.coerceAtLeast(1)
        val aspect = eyeW.toFloat() / vpH.coerceAtLeast(1).toFloat()
        val vHalf = kotlin.math.tan(Math.toRadians(effectiveVerticalFovDeg(vpW, vpH) / 2.0))
        return Math.toDegrees(2.0 * kotlin.math.atan(vHalf * aspect.toDouble())).toFloat()
    }

    fun hitTestScreenTap(xPx: Float, yPx: Float): RayPanelIntersection.Hit? {
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        val chrome = hitTestNormalizedWithChrome(xPx / viewportWidth, yPx / viewportHeight) ?: return null
        return RayPanelIntersection.Hit(chrome.panelId, chrome.distance, chrome.u, chrome.v)
    }

    fun hitTestNormalizedWithChrome(normX: Float, normY: Float): RayPanelIntersection.PanelChromeHit? {
        if (suppressPanelsForLauncher || suppressPanelsForFocusedOverlay || viewportWidth <= 0 || viewportHeight <= 0) {
            return null
        }
        val ndcX = (2f * normX.coerceIn(0f, 1f)) - 1f
        val ndcY = 1f - (2f * normY.coerceIn(0f, 1f))
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val fov = effectiveVerticalFovDeg(viewportWidth, viewportHeight)
        val pose = effectiveHeadPose()
        val ray = RayPanelIntersection.screenNdcToRay(
            ndcX = ndcX,
            ndcY = ndcY,
            aspect = aspect,
            verticalFovDeg = fov,
            yawDeg = pose.yawDeg,
            pitchDeg = pose.pitchDeg,
        )
        var best: RayPanelIntersection.PanelChromeHit? = null
        var bestZ = Int.MIN_VALUE
        for (panel in activePanels) {
            val hit = RayPanelIntersection.intersectWithChrome(ray, panel)
            if (hit != null && (best == null || panel.zOrder > bestZ || (panel.zOrder == bestZ && hit.distance < best.distance))) {
                best = hit
                bestZ = panel.zOrder
            }
        }
        return best
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(
            GLES30.GL_SRC_ALPHA,
            GLES30.GL_ONE_MINUS_SRC_ALPHA,
            GLES30.GL_ONE,
            GLES30.GL_ONE_MINUS_SRC_ALPHA,
        )

        gpuRendererString = GLES30.glGetString(GLES30.GL_RENDERER) ?: "unknown"
        glesVersionString = GLES30.glGetString(GLES30.GL_VERSION) ?: "unknown"
        val maxTex = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTex, 0)
        maxTextureSize = maxTex[0]

        oesProgram = buildProgram(BG_VERTEX_SHADER, OES_FRAGMENT_SHADER)
        gradientProgram = buildProgram(BG_VERTEX_SHADER, GRADIENT_FRAGMENT_SHADER)
        panoramaProgram = buildProgram(BG_VERTEX_SHADER, PANORAMA_FRAGMENT_SHADER)
        panelProgram = buildProgram(PANEL_VERTEX_SHADER, PANEL_FRAGMENT_SHADER)
        oesPanelProgram = buildProgram(PANEL_VERTEX_SHADER, OES_PANEL_FRAGMENT_SHADER)
        chromeProgram = buildProgram(PANEL_VERTEX_SHADER, CHROME_FRAGMENT_SHADER)
        cursorProgram = buildProgram(BG_VERTEX_SHADER, CURSOR_FRAGMENT_SHADER)

        chromeTextureCache.clear()
        panelTextures.clear()
        liveSlots.values.forEach { slot ->
            runCatching { slot.surface.release() }
            runCatching { slot.surfaceTexture.release() }
        }
        liveSlots.clear()

        cameraTextureId = createExternalTexture()
        panoramaTextureId = create2DTexture()
        val st = SurfaceTexture(cameraTextureId)
        st.setOnFrameAvailableListener { pendingCameraFrames.incrementAndGet() }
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
            val dtMs = (now - lastRenderNs) / 1_000_000f
            lastFrameTimeMs = dtMs
            lastSpringDtSec = (dtMs / 1000f).coerceIn(0.001f, 0.05f)
        }
        lastRenderNs = now

        var pending = pendingCameraFrames.getAndSet(0)
        if (pending > 0) {
            cameraSurfaceTexture?.let { st ->
                while (pending > 0) {
                    st.updateTexImage()
                    pending--
                }
                st.getTransformMatrix(stMatrix)
            }
        }

        processLiveSurfaceQueues()
        for (slot in liveSlots.values) {
            var count = slot.pendingFrames.getAndSet(0)
            if (count > 0) {
                while (count > 0) {
                    slot.surfaceTexture.updateTexImage()
                    count--
                }
                slot.surfaceTexture.getTransformMatrix(slot.stMatrix)
                slot.hasFrame = true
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

        val useDirectUnderlay = directCameraSurfaceActive && !stereoEnabled && !panoramaBackgroundEnabled
        if (useDirectUnderlay) {
            GLES30.glClearColor(0f, 0f, 0f, 0f)
        } else {
            GLES30.glClearColor(0.06f, 0.06f, 0.07f, 1f)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        if (stereoEnabled) {
            val halfW = (viewportWidth / 2).coerceAtLeast(1)
            val halfIpd = viewerProfile.halfIpdMeters
            val camShift = viewerProfile.cameraShiftNormalized()
            renderEye(0, 0, halfW, viewportHeight, eyeOffsetX = -halfIpd, cameraShiftU = camShift - 0.015f, roundedMask = true, useDirectUnderlay = false)
            renderEye(halfW, 0, viewportWidth - halfW, viewportHeight, eyeOffsetX = halfIpd, cameraShiftU = camShift + 0.015f, roundedMask = true, useDirectUnderlay = false)
        } else {
            renderEye(0, 0, viewportWidth, viewportHeight, eyeOffsetX = 0f, cameraShiftU = 0f, roundedMask = false, useDirectUnderlay = useDirectUnderlay)
        }
    }

    private fun processLiveSurfaceQueues() {
        while (true) {
            val relId = pendingSurfaceReleases.poll() ?: break
            val removed = liveSlots.remove(relId) ?: continue
            runCatching { removed.surface.release() }
            runCatching { removed.surfaceTexture.release() }
            GLES30.glDeleteTextures(1, intArrayOf(removed.texId), 0)
        }
        while (true) {
            val req = pendingSurfaceRequests.poll() ?: break
            liveSlots.remove(req.panelId)?.let { old ->
                runCatching { old.surface.release() }
                runCatching { old.surfaceTexture.release() }
                GLES30.glDeleteTextures(1, intArrayOf(old.texId), 0)
            }
            val texId = createExternalTexture()
            val st = SurfaceTexture(texId)
            st.setDefaultBufferSize(req.widthPx, req.heightPx)
            val slot = PanelOesSlot(texId, st, Surface(st))
            st.setOnFrameAvailableListener { slot.pendingFrames.incrementAndGet() }
            liveSlots[req.panelId] = slot
            req.onReady(slot.surface)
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
        useDirectUnderlay: Boolean,
    ) {
        GLES30.glViewport(vpX, vpY, vpW, vpH)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        if (panoramaBackgroundEnabled) {
            drawPanoramaBackground(effectiveHeadPose())
        } else if (useDirectUnderlay) {
            // Hardware SurfaceView beneath this translucent GLSurfaceView displays camera frames directly
        } else if (cameraBackgroundEnabled) {
            drawCameraBackground(cameraShiftU, roundedMask)
        } else {
            drawGradientBackground()
        }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        val aspect = vpW.toFloat() / vpH.coerceAtLeast(1).toFloat()
        val fov = effectiveVerticalFovDeg(vpW, vpH)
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

        if (!suppressPanelsForLauncher && !suppressPanelsForFocusedOverlay) {
            for (panel in activePanels.sortedBy { it.zOrder }) {
                drawPanel(panel)
            }
        }

        if (showCentreCursor && (stereoEnabled || showHandheldReticle || dwellProgress > 0.02f || dwellConfirmPulse > 0.02f)) {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            drawCentreCursor(aspect)
        }
    }

    private fun smoothedPanel(panel: PanelRecord): PanelRecord {
        val alpha = (1f - exp(-lastSpringDtSec * 14f)).coerceIn(0.08f, 1f)
        val cur = animatedPoses[panel.id]
        if (cur == null) {
            val init = AnimatedPose(
                panel.pose.azimuthDeg,
                panel.pose.elevationDeg,
                panel.pose.distanceMeters,
                panel.widthDeg,
                panel.aspectRatio,
            )
            animatedPoses[panel.id] = init
            return panel
        }
        val dAz = SpatialConstants.normalizeAngleDeg(panel.pose.azimuthDeg - cur.azimuthDeg)
        cur.azimuthDeg = SpatialConstants.normalizeAngleDeg(cur.azimuthDeg + dAz * alpha)
        cur.elevationDeg += (panel.pose.elevationDeg - cur.elevationDeg) * alpha
        cur.distanceMeters += (panel.pose.distanceMeters - cur.distanceMeters) * alpha
        cur.widthDeg += (panel.widthDeg - cur.widthDeg) * alpha
        cur.aspectRatio += (panel.aspectRatio - cur.aspectRatio) * alpha
        return panel.copy(
            pose = panel.pose.copy(
                azimuthDeg = cur.azimuthDeg,
                elevationDeg = cur.elevationDeg,
                distanceMeters = cur.distanceMeters,
            ),
            widthDeg = cur.widthDeg,
            aspectRatio = cur.aspectRatio,
        )
    }

    private fun drawPanel(rawPanel: PanelRecord) {
        val panel = smoothedPanel(rawPanel)
        val live = liveSlots[panel.id]?.takeIf { it.hasFrame }
        val fallbackTex = panelTextures[panel.id]
        if (live == null && fallbackTex == null) return

        val bend = curvatureStrength.coerceIn(0f, 1f)
        val contentMesh = buildStripMesh(panel, bend, vTop = 0f, vBot = 1f, heightScale = 1f, yOffset = 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        val isHi = if (panel.id == highlightedPanelId) 1.0f else 0.0f
        if (live != null) {
            GLES30.glUseProgram(oesPanelProgram)
            val posLoc = GLES30.glGetAttribLocation(oesPanelProgram, "aPosition")
            val uvLoc = GLES30.glGetAttribLocation(oesPanelProgram, "aTexCoord")
            GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(oesPanelProgram, "uMvpMatrix"), 1, false, mvpMatrix, 0)
            GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(oesPanelProgram, "uStMatrix"), 1, false, live.stMatrix, 0)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(oesPanelProgram, "uAspect"), panel.aspectRatio)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(oesPanelProgram, "uHighlight"), isHi)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, live.texId)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(oesPanelProgram, "uPanelTex"), 0)
            drawTexturedStrip(posLoc, uvLoc, contentMesh)
        } else if (fallbackTex != null) {
            GLES30.glUseProgram(panelProgram)
            val posLoc = GLES30.glGetAttribLocation(panelProgram, "aPosition")
            val uvLoc = GLES30.glGetAttribLocation(panelProgram, "aTexCoord")
            GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(panelProgram, "uMvpMatrix"), 1, false, mvpMatrix, 0)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(panelProgram, "uAspect"), panel.aspectRatio)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(panelProgram, "uHighlight"), isHi)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fallbackTex)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(panelProgram, "uPanelTex"), 0)
            drawTexturedStrip(posLoc, uvLoc, contentMesh)
        }

        // Attached 3D bottom control pill & handle bar strip below every window (v in 1.0..1.24)
        val chromeTexId = getOrCreateChromeTexture(
            isPlaying = panel.isPlaying,
            handleTinted = panel.id == tintedHandlePanelId,
            highlighted = panel.id == highlightedPanelId,
        )
        val chromeMesh = buildChromeStripMesh(panel, bend)
        GLES30.glUseProgram(chromeProgram)
        val cPosLoc = GLES30.glGetAttribLocation(chromeProgram, "aPosition")
        val cUvLoc = GLES30.glGetAttribLocation(chromeProgram, "aTexCoord")
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(chromeProgram, "uMvpMatrix"), 1, false, mvpMatrix, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, chromeTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(chromeProgram, "uChromeTex"), 0)
        drawTexturedStrip(cPosLoc, cUvLoc, chromeMesh)
    }

    private fun drawTexturedStrip(posLoc: Int, uvLoc: Int, mesh: FloatArray) {
        val buf = createFloatBuffer(mesh)
        buf.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 3, GLES30.GL_FLOAT, false, 20, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 20, buf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, mesh.size / 5)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
    }

    private fun buildStripMesh(
        panel: PanelRecord,
        bendAmount: Float,
        vTop: Float,
        vBot: Float,
        heightScale: Float,
        yOffset: Float,
    ): FloatArray {
        val segments = panel.curveSegments
        val data = FloatArray((segments + 1) * 2 * 5)
        val r = panel.pose.distanceMeters
        val centerAz = Math.toRadians(panel.pose.azimuthDeg.toDouble())
        val centerEl = Math.toRadians(panel.pose.elevationDeg.toDouble())
        val halfW = panel.widthMeters / 2f
        val halfH = (panel.heightMeters / 2f) * heightScale
        val widthRad = Math.toRadians(panel.widthDeg.toDouble())

        val cx = (r * cos(centerEl) * sin(centerAz)).toFloat()
        val cy = (r * sin(centerEl)).toFloat() + yOffset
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
            data[idx++] = vTop

            data[idx++] = px
            data[idx++] = cy - halfH
            data[idx++] = pz
            data[idx++] = u
            data[idx++] = vBot
        }
        return data
    }

    private fun buildChromeStripMesh(panel: PanelRecord, bendAmount: Float): FloatArray {
        val h = panel.heightMeters
        val chromeH = h * 0.24f
        val topY = -(h / 2f) - 0.015f
        val centerY = topY - chromeH / 2f
        val fakePanel = panel.copy(aspectRatio = panel.widthMeters / chromeH.coerceAtLeast(0.05f))
        return buildStripMesh(fakePanel, bendAmount, vTop = 0f, vBot = 1f, heightScale = 1f, yOffset = centerY)
    }

    private fun getOrCreateChromeTexture(isPlaying: Boolean, handleTinted: Boolean, highlighted: Boolean): Int {
        val key = (if (isPlaying) 1 else 0) or (if (handleTinted) 2 else 0) or (if (highlighted) 4 else 0)
        chromeTextureCache[key]?.let { return it }
        val bmp = renderChromeStripBitmap(isPlaying, handleTinted, highlighted)
        val texId = create2DTexture()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        chromeTextureCache[key] = texId
        return texId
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
        fun renderChromeStripBitmap(
            isPlaying: Boolean,
            handleTinted: Boolean,
            highlighted: Boolean,
        ): Bitmap {
            val w = 768
            val h = 144
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val pillRect = RectF(w * 0.13f, 10f, w * 0.87f, 92f)
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (highlighted) Color.argb(232, 30, 35, 48) else Color.argb(223, 20, 23, 32)
            }
            val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.6f
                color = if (highlighted) Color.argb(215, 191, 224, 255) else Color.argb(110, 255, 255, 255)
            }
            canvas.drawRoundRect(pillRect, 41f, 41f, pillBg)
            canvas.drawRoundRect(pillRect, 41f, 41f, pillStroke)

            val vectorStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.4f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = Color.WHITE
            }
            val vectorFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }

            val innerStart = pillRect.left + 52f
            val slotStep = (pillRect.width() - 104f) / 5f
            val cy = pillRect.centerY()
            val iconHalf = 13f

            // Slot 0: Rewind / Back
            drawRewindVector(canvas, innerStart + 0 * slotStep, cy, iconHalf, vectorStroke)
            // Slot 1: Play / Pause white circle
            val playCx = innerStart + 1 * slotStep
            val activeCircle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(248, 255, 255, 255) }
            canvas.drawCircle(playCx, cy, 27f, activeCircle)
            vectorFill.color = Color.rgb(20, 23, 32)
            if (isPlaying) {
                canvas.drawRoundRect(playCx - 8f, cy - 9f, playCx - 2.5f, cy + 9f, 2f, 2f, vectorFill)
                canvas.drawRoundRect(playCx + 2.5f, cy - 9f, playCx + 8f, cy + 9f, 2f, 2f, vectorFill)
            } else {
                val playPath = Path().apply {
                    moveTo(playCx - 6f, cy - 9f)
                    lineTo(playCx + 9f, cy)
                    lineTo(playCx - 6f, cy + 9f)
                    close()
                }
                canvas.drawPath(playPath, vectorFill)
            }
            vectorFill.color = Color.WHITE

            // Slot 2: Forward
            drawForwardVector(canvas, innerStart + 2 * slotStep, cy, iconHalf, vectorStroke)
            // Slot 3: Speaker / Audio
            drawVolumeVector(canvas, innerStart + 3 * slotStep, cy, iconHalf, vectorStroke)
            // Slot 4: Expand / Curve
            drawExpandVector(canvas, innerStart + 4 * slotStep, cy, iconHalf, vectorStroke)
            // Slot 5: Red Close X
            val closeCx = innerStart + 5 * slotStep
            vectorStroke.color = Color.rgb(255, 107, 107)
            canvas.drawLine(closeCx - 9f, cy - 9f, closeCx + 9f, cy + 9f, vectorStroke)
            canvas.drawLine(closeCx + 9f, cy - 9f, closeCx - 9f, cy + 9f, vectorStroke)
            vectorStroke.color = Color.WHITE

            // Centred Meta Quest handle bar directly beneath chrome pill (pink when pinched)
            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (handleTinted) Color.rgb(255, 105, 180) else Color.argb(240, 235, 244, 255)
            }
            canvas.drawRoundRect(RectF(w * 0.35f, 108f, w * 0.65f, 124f), 8f, 8f, handlePaint)
            return bmp
        }

        fun renderTestCardBitmap(
            title: String,
            subtitle: String,
            tapCount: Int,
            isHighlighted: Boolean,
            handleTinted: Boolean = false,
            sharedScreenBadge: Boolean = false,
            enlargeHint: Boolean = false,
            isPlaying: Boolean = false,
            showDebugCounters: Boolean = false,
        ): Bitmap {
            val w = 1024
            val h = 640
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isHighlighted) Color.argb(240, 38, 40, 46) else Color.argb(230, 28, 30, 36)
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

            if (sharedScreenBadge) {
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(198, 40, 40) }
                val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 26f
                    isFakeBoldText = true
                    textAlign = Paint.Align.CENTER
                }
                val badgeRect = RectF(32f, 32f, 240f, 82f)
                canvas.drawRoundRect(badgeRect, 16f, 16f, badgeBg)
                canvas.drawText("شاشة مشتركة", badgeRect.centerX(), badgeRect.centerY() + 9f, badgeText)
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 48f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 224, 228, 236)
                textSize = 34f
                textAlign = Paint.Align.RIGHT
            }
            val textRightX = w - 56f
            canvas.drawText(title, textRightX, 148f, titlePaint)
            if (enlargeHint) {
                val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 213, 79)
                    textSize = 36f
                    isFakeBoldText = true
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText("كبّر اللوحة لقراءة النص", textRightX, 240f, warnPaint)
            } else {
                canvas.drawText(subtitle, textRightX, 234f, bodyPaint)
                if (showDebugCounters) {
                    canvas.drawText("التفعيلات: $tapCount", textRightX, 304f, bodyPaint)
                }
            }
            return bmp
        }

        private fun drawRewindVector(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
            canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 20f, 260f, false, p)
            canvas.drawLine(cx - r, cy - r + 2f, cx - r + 1f, cy - r + 8f, p)
            canvas.drawLine(cx - r, cy - r + 2f, cx - r + 7f, cy - r + 2f, p)
        }

        private fun drawForwardVector(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
            canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -100f, 260f, false, p)
            canvas.drawLine(cx + r, cy - r + 2f, cx + r - 1f, cy - r + 8f, p)
            canvas.drawLine(cx + r, cy - r + 2f, cx + r - 7f, cy - r + 2f, p)
        }

        private fun drawVolumeVector(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
            val spk = Path().apply {
                moveTo(cx - r + 1f, cy - 4f)
                lineTo(cx - 4f, cy - 4f)
                lineTo(cx + 2f, cy - 9f)
                lineTo(cx + 2f, cy + 9f)
                lineTo(cx - 4f, cy + 4f)
                lineTo(cx - r + 1f, cy + 4f)
                close()
            }
            canvas.drawPath(spk, p)
            canvas.drawArc(RectF(cx + 1f, cy - 6f, cx + r - 2f, cy + 6f), -55f, 110f, false, p)
        }

        private fun drawExpandVector(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
            val d = r - 2f
            canvas.drawLine(cx - d, cy + d, cx + d, cy - d, p)
            canvas.drawLine(cx + 2f, cy - d, cx + d, cy - d, p)
            canvas.drawLine(cx + d, cy - d, cx + d, cy - 2f, p)
            canvas.drawLine(cx - d, cy + 2f, cx - d, cy + d, p)
            canvas.drawLine(cx - d, cy + d, cx - 2f, cy + d, p)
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
            uniform float uAspect;
            uniform float uHighlight;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec2 p = (vTexCoord - vec2(0.5)) * vec2(uAspect, 1.0);
                float r = 0.042;
                vec2 halfBox = vec2(0.5 * uAspect, 0.5) - vec2(r);
                vec2 q = abs(p) - halfBox;
                float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
                float mask = 1.0 - smoothstep(-0.004, 0.004, sdf);
                if (mask < 0.01) discard;
                vec4 c = texture(uPanelTex, vTexCoord);
                float rim = (1.0 - smoothstep(0.0, 0.009, abs(sdf))) * mask;
                vec3 rimTint = mix(vec3(1.0), vec3(0.75, 0.88, 1.0), uHighlight);
                vec3 col = mix(c.rgb, rimTint, rim * mix(0.35, 0.85, uHighlight));
                fragColor = vec4(col, c.a * mask);
            }
        """

        private const val OES_PANEL_FRAGMENT_SHADER = """#version 300 es
            #extension GL_OES_EGL_image_external_essl3 : require
            precision mediump float;
            uniform samplerExternalOES uPanelTex;
            uniform mat4 uStMatrix;
            uniform float uAspect;
            uniform float uHighlight;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec2 p = (vTexCoord - vec2(0.5)) * vec2(uAspect, 1.0);
                float r = 0.042;
                vec2 halfBox = vec2(0.5 * uAspect, 0.5) - vec2(r);
                vec2 q = abs(p) - halfBox;
                float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
                float mask = 1.0 - smoothstep(-0.004, 0.004, sdf);
                if (mask < 0.01) discard;
                vec2 stUv = (uStMatrix * vec4(vTexCoord.x, 1.0 - vTexCoord.y, 0.0, 1.0)).xy;
                vec4 c = texture(uPanelTex, stUv);
                float rim = (1.0 - smoothstep(0.0, 0.009, abs(sdf))) * mask;
                // Luminous resize brackets in bottom-left and bottom-right corners on focused windows
                float bottomBand = step(0.86, vTexCoord.y);
                float cornerMask = bottomBand * (step(0.87, vTexCoord.x) + step(vTexCoord.x, 0.13)) * rim;
                vec3 rimTint = mix(vec3(1.0), vec3(0.75, 0.88, 1.0), uHighlight);
                vec3 col = mix(c.rgb, rimTint, max(rim * mix(0.35, 0.85, uHighlight), cornerMask * (0.5 + 0.45 * uHighlight)));
                fragColor = vec4(col, mask);
            }
        """

        private const val CHROME_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform sampler2D uChromeTex;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                fragColor = texture(uChromeTex, vTexCoord);
            }
        """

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
