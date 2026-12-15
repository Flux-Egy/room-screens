package com.roomscreens.rendergl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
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
import com.roomscreens.spatial.Vec3
import com.roomscreens.spatial.ViewerProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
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
    @Volatile private var lastPanoramaBitmap: Bitmap? = null
    private var hasPanoramaTexture = false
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
    private val rotationOnlyViewMatrix = FloatArray(16)
    private val skyVpMatrix = FloatArray(16)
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

    private val skySphereMesh: SkySphereBuffers = buildSkySphereBuffers(
        lonSegments = SKY_SPHERE_LON_SEGMENTS,
        latSegments = SKY_SPHERE_LAT_SEGMENTS,
        radius = SKY_SPHERE_RADIUS_M,
    )

    private class SkySphereBuffers(
        val vertexBuffer: FloatBuffer,
        val indexBuffer: ShortBuffer,
        val indexCount: Int,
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
        lastPanoramaBitmap = bitmap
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
        panoramaProgram = buildProgram(SKY_SPHERE_VERTEX_SHADER, SKY_SPHERE_FRAGMENT_SHADER)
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
        hasPanoramaTexture = false
        if (pendingPanoramaBitmap == null) {
            lastPanoramaBitmap?.takeIf { !it.isRecycled }?.let { pendingPanoramaBitmap = it }
        }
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
        touchLook.stepInertia(lastSpringDtSec)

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
        if (panoBmp != null && !panoBmp.isRecycled) {
            pendingPanoramaBitmap = null
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, panoramaTextureId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, panoBmp, 0)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            hasPanoramaTexture = true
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

        val aspect = vpW.toFloat() / vpH.coerceAtLeast(1).toFloat()
        val fov = effectiveVerticalFovDeg(vpW, vpH)
        Matrix.perspectiveM(projectionMatrix, 0, fov, aspect, 0.1f, 50f)

        val pose = effectiveHeadPose()
        val lookRay = pose.forwardRay()
        val rollRad = Math.toRadians(pose.rollDeg.toDouble())
        val worldUp = Vec3(0f, 1f, 0f)
        val camRight = lookRay.cross(worldUp).let {
            if (it.length() < 1e-4f) Vec3(1f, 0f, 0f) else it.normalized()
        }
        val camUp0 = camRight.cross(lookRay).normalized()
        val cosRoll = cos(rollRad).toFloat()
        val sinRoll = sin(rollRad).toFloat()
        val upX = camUp0.x * cosRoll + camRight.x * sinRoll
        val upY = camUp0.y * cosRoll + camRight.y * sinRoll
        val upZ = camUp0.z * cosRoll + camRight.z * sinRoll

        Matrix.setLookAtM(
            rotationOnlyViewMatrix,
            0,
            0f, 0f, 0f,
            lookRay.x, lookRay.y, lookRay.z,
            upX, upY, upZ,
        )
        Matrix.multiplyMM(skyVpMatrix, 0, projectionMatrix, 0, rotationOnlyViewMatrix, 0)

        val eyeX = camRight.x * eyeOffsetX
        val eyeY = camRight.y * eyeOffsetX
        val eyeZ = camRight.z * eyeOffsetX
        Matrix.setLookAtM(
            viewMatrix,
            0,
            eyeX, eyeY, eyeZ,
            eyeX + lookRay.x, eyeY + lookRay.y, eyeZ + lookRay.z,
            upX, upY, upZ,
        )
        Matrix.multiplyMM(vpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        if (panoramaBackgroundEnabled && hasPanoramaTexture) {
            drawPanoramaBackground(skyVpMatrix)
        } else if (useDirectUnderlay) {
            // Hardware SurfaceView beneath this translucent GLSurfaceView displays camera frames directly
        } else if (cameraBackgroundEnabled) {
            drawCameraBackground(cameraShiftU, roundedMask)
        } else {
            drawGradientBackground()
        }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)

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
        val contentMesh = buildStripMesh(
            panel = panel,
            bendAmount = bend,
            vTop = 0f,
            vBot = 1f,
            heightScale = 1f,
            yOffset = 0f,
            padV = PANEL_SHADOW_PAD_V,
        )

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
        padV: Float = 0f,
    ): FloatArray {
        val segments = panel.curveSegments
        val data = FloatArray((segments + 1) * 2 * 5)
        val r = panel.pose.distanceMeters
        val centerAz = Math.toRadians(panel.pose.azimuthDeg.toDouble())
        val centerEl = Math.toRadians(panel.pose.elevationDeg.toDouble())
        val halfW = panel.widthMeters / 2f
        val halfH = (panel.heightMeters / 2f) * heightScale
        val padMeters = panel.heightMeters * padV
        val padU = if (panel.widthMeters > 1e-4f) padMeters / panel.widthMeters else 0f
        val widthRad = Math.toRadians(panel.widthDeg.toDouble())

        val cx = (r * cos(centerEl) * sin(centerAz)).toFloat()
        val cy = (r * sin(centerEl)).toFloat() + yOffset
        val cz = (-r * cos(centerEl) * cos(centerAz)).toFloat()
        val rightX = cos(centerAz).toFloat()
        val rightZ = sin(centerAz).toFloat()

        val uStart = -padU
        val uSpan = 1f + 2f * padU
        val meshTopY = cy + halfH + padMeters
        val meshBotY = cy - halfH - padMeters
        val meshVTop = vTop - padV
        val meshVBot = vBot + padV

        var idx = 0
        for (i in 0..segments) {
            val t = i.toFloat() / segments.toFloat()
            val u = uStart + t * uSpan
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
            data[idx++] = meshTopY
            data[idx++] = pz
            data[idx++] = u
            data[idx++] = meshVTop

            data[idx++] = px
            data[idx++] = meshBotY
            data[idx++] = pz
            data[idx++] = u
            data[idx++] = meshVBot
        }
        return data
    }

    private fun buildChromeStripMesh(panel: PanelRecord, bendAmount: Float): FloatArray {
        val h = panel.heightMeters
        val chromeH = h * 0.25f
        val topY = -(h / 2f) - h * 0.015f
        val centerY = topY - chromeH / 2f
        val fakePanel = panel.copy(aspectRatio = panel.widthMeters / chromeH.coerceAtLeast(0.05f))
        return buildStripMesh(fakePanel, bendAmount, vTop = 0f, vBot = 1f, heightScale = 1f, yOffset = centerY, padV = 0f)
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

    private fun drawPanoramaBackground(skyVp: FloatArray) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(panoramaProgram)
        val posLoc = GLES30.glGetAttribLocation(panoramaProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(panoramaProgram, "aTexCoord")
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(panoramaProgram, "uMvpMatrix"), 1, false, skyVp, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, panoramaTextureId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(panoramaProgram, "uPanoTex"), 0)

        val vBuf = skySphereMesh.vertexBuffer
        val iBuf = skySphereMesh.indexBuffer
        vBuf.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 3, GLES30.GL_FLOAT, false, 20, vBuf)
        vBuf.position(3)
        GLES30.glEnableVertexAttribArray(uvLoc)
        GLES30.glVertexAttribPointer(uvLoc, 2, GLES30.GL_FLOAT, false, 20, vBuf)

        iBuf.position(0)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, skySphereMesh.indexCount, GLES30.GL_UNSIGNED_SHORT, iBuf)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(uvLoc)
        GLES30.glDepthMask(true)
    }

    private fun buildSkySphereBuffers(lonSegments: Int, latSegments: Int, radius: Float): SkySphereBuffers {
        val verts = FloatArray((lonSegments + 1) * (latSegments + 1) * 5)
        var vIdx = 0
        for (lat in 0..latSegments) {
            val v = lat.toFloat() / latSegments.toFloat()
            val theta = (0.5 - v.toDouble()) * PI
            val cosTheta = cos(theta)
            val sinTheta = sin(theta)
            for (lon in 0..lonSegments) {
                val u = lon.toFloat() / lonSegments.toFloat()
                val phi = (u.toDouble() - 0.5) * 2.0 * PI
                val x = (radius * cosTheta * sin(phi)).toFloat()
                val y = (radius * sinTheta).toFloat()
                val z = (-radius * cosTheta * cos(phi)).toFloat()
                verts[vIdx++] = x
                verts[vIdx++] = y
                verts[vIdx++] = z
                verts[vIdx++] = u
                verts[vIdx++] = v
            }
        }

        val indices = ShortArray(lonSegments * latSegments * 6)
        var iIdx = 0
        val stride = lonSegments + 1
        for (lat in 0 until latSegments) {
            for (lon in 0 until lonSegments) {
                val a = (lat * stride + lon).toShort()
                val b = (lat * stride + lon + 1).toShort()
                val c = ((lat + 1) * stride + lon).toShort()
                val d = ((lat + 1) * stride + lon + 1).toShort()
                // Inside-facing CCW triangles as viewed from the sphere center
                indices[iIdx++] = a
                indices[iIdx++] = c
                indices[iIdx++] = b
                indices[iIdx++] = b
                indices[iIdx++] = c
                indices[iIdx++] = d
            }
        }
        return SkySphereBuffers(
            vertexBuffer = createFloatBuffer(verts),
            indexBuffer = createShortBuffer(indices),
            indexCount = indices.size,
        )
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

    private fun createShortBuffer(values: ShortArray): ShortBuffer =
        ByteBuffer.allocateDirect(values.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(values)
                position(0)
            }

    companion object {
        private const val SKY_SPHERE_LON_SEGMENTS = 32
        private const val SKY_SPHERE_LAT_SEGMENTS = 16
        private const val SKY_SPHERE_RADIUS_M = 25f
        private const val PANEL_SHADOW_PAD_V = 0.036f

        fun renderChromeStripBitmap(
            isPlaying: Boolean,
            handleTinted: Boolean,
            highlighted: Boolean,
        ): Bitmap {
            val w = 1024
            val h = 160
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val pillRect = RectF(w * 0.12f, 10f, w * 0.88f, 92f)
            val pillRadius = pillRect.height() / 2f

            // Soft layered outer shadow beneath the frosted glass pill
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (step in 3 downTo 1) {
                val expand = step * 3.5f
                shadowPaint.color = Color.argb(26 / step, 4, 6, 12)
                canvas.drawRoundRect(
                    RectF(
                        pillRect.left - expand,
                        pillRect.top - expand * 0.4f + step * 2.2f,
                        pillRect.right + expand,
                        pillRect.bottom + expand + step * 2.2f,
                    ),
                    pillRadius + expand,
                    pillRadius + expand,
                    shadowPaint,
                )
            }

            // Sleek dark frosted glass pill (#E0121620 unfocused, subtle luminous lift when focused)
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (highlighted) Color.argb(0xEA, 0x18, 0x1E, 0x2C) else Color.argb(0xE0, 0x12, 0x16, 0x20)
            }
            canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBg)

            // Subtle upper glass specular sheen inside the pill
            val pillSheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, pillRect.top, 0f, pillRect.centerY(),
                    Color.argb(if (highlighted) 42 else 26, 235, 245, 255),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillSheen)

            // Refined 1.5px specular highlight border
            val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                color = if (highlighted) Color.argb(210, 198, 228, 255) else Color.argb(96, 255, 255, 255)
            }
            canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillStroke)

            val vectorStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.8f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = Color.argb(242, 244, 248, 255)
            }
            val vectorFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(242, 244, 248, 255)
            }

            // Align the 6 icon centers exactly with hit-test slots (u = 0.20 + i * 0.12)
            val cy = pillRect.centerY()
            val iconHalf = 14.5f
            fun slotCx(index: Int): Float = w * (0.20f + index * 0.12f)

            // Slot 0: Back / Rewind
            drawRewindVector(canvas, slotCx(0), cy, iconHalf, vectorStroke)

            // Slot 1: Play / Pause white circle
            val playCx = slotCx(1)
            val activeCircle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(250, 255, 255, 255)
            }
            canvas.drawCircle(playCx, cy, 29f, activeCircle)
            vectorFill.color = Color.rgb(0x12, 0x16, 0x20)
            if (isPlaying) {
                canvas.drawRoundRect(playCx - 8.5f, cy - 10.5f, playCx - 2.5f, cy + 10.5f, 2.5f, 2.5f, vectorFill)
                canvas.drawRoundRect(playCx + 2.5f, cy - 10.5f, playCx + 8.5f, cy + 10.5f, 2.5f, 2.5f, vectorFill)
            } else {
                val playPath = Path().apply {
                    moveTo(playCx - 6.5f, cy - 10.5f)
                    lineTo(playCx + 11f, cy)
                    lineTo(playCx - 6.5f, cy + 10.5f)
                    close()
                }
                canvas.drawPath(playPath, vectorFill)
            }
            vectorFill.color = Color.argb(242, 244, 248, 255)

            // Slot 2: Forward
            drawForwardVector(canvas, slotCx(2), cy, iconHalf, vectorStroke)

            // Slot 3: Volume / Audio
            drawVolumeVector(canvas, slotCx(3), cy, iconHalf, vectorStroke)

            // Slot 4: Expand / Cinema Curve
            drawExpandVector(canvas, slotCx(4), cy, iconHalf, vectorStroke)

            // Slot 5: Red Close X inside a subtle soft red halo
            val closeCx = slotCx(5)
            val closeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(42, 255, 92, 108)
            }
            canvas.drawCircle(closeCx, cy, 23f, closeBg)
            vectorStroke.color = Color.rgb(255, 108, 120)
            canvas.drawLine(closeCx - 10f, cy - 10f, closeCx + 10f, cy + 10f, vectorStroke)
            canvas.drawLine(closeCx + 10f, cy - 10f, closeCx - 10f, cy + 10f, vectorStroke)
            vectorStroke.color = Color.argb(242, 244, 248, 255)

            // Generous luminous grab bar directly underneath (luminous cyan-pink when dragged)
            val handleRect = RectF(w * 0.30f, 110f, w * 0.70f, 130f)
            val handleRadius = handleRect.height() / 2f

            // Soft outer halo behind the grab bar
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (step in 3 downTo 1) {
                val pad = step * 4.5f
                glowPaint.color = if (handleTinted) {
                    Color.argb(58 / step, 96, 224, 255)
                } else if (highlighted) {
                    Color.argb(38 / step, 190, 226, 255)
                } else {
                    Color.argb(22 / step, 210, 228, 255)
                }
                canvas.drawRoundRect(
                    RectF(
                        handleRect.left - pad,
                        handleRect.top - pad * 0.75f,
                        handleRect.right + pad,
                        handleRect.bottom + pad * 0.75f,
                    ),
                    handleRadius + pad,
                    handleRadius + pad,
                    glowPaint,
                )
            }

            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                if (handleTinted) {
                    shader = LinearGradient(
                        handleRect.left, 0f, handleRect.right, 0f,
                        Color.rgb(58, 232, 255),
                        Color.rgb(255, 94, 184),
                        Shader.TileMode.CLAMP,
                    )
                } else {
                    color = if (highlighted) Color.argb(245, 242, 249, 255) else Color.argb(218, 224, 234, 248)
                }
            }
            canvas.drawRoundRect(handleRect, handleRadius, handleRadius, handlePaint)

            // Crisp specular hairline on the grab bar
            val handleBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
                color = if (handleTinted) Color.argb(220, 255, 255, 255) else Color.argb(135, 255, 255, 255)
            }
            canvas.drawRoundRect(handleRect, handleRadius, handleRadius, handleBorder)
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
                moveTo(cx - r + 1f, cy - 4.5f)
                lineTo(cx - 5f, cy - 4.5f)
                lineTo(cx + 1.5f, cy - 10f)
                lineTo(cx + 1.5f, cy + 10f)
                lineTo(cx - 5f, cy + 4.5f)
                lineTo(cx - r + 1f, cy + 4.5f)
                close()
            }
            canvas.drawPath(spk, p)
            canvas.drawArc(RectF(cx + 1.5f, cy - 6.5f, cx + r - 3.5f, cy + 6.5f), -52f, 104f, false, p)
            canvas.drawArc(RectF(cx + 4.5f, cy - 10.5f, cx + r + 1.5f, cy + 10.5f), -48f, 96f, false, p)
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

        private const val SKY_SPHERE_VERTEX_SHADER = """#version 300 es
            uniform mat4 uMvpMatrix;
            in vec3 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                vTexCoord = aTexCoord;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val SKY_SPHERE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform sampler2D uPanoTex;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                fragColor = texture(uPanoTex, vTexCoord);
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
                float r = 0.040;
                vec2 halfBox = vec2(0.5 * uAspect, 0.5) - vec2(r);
                vec2 q = abs(p) - halfBox;
                float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
                float aa = max(fwidth(sdf), 0.0018);
                float bodyMask = 1.0 - smoothstep(-aa, aa, sdf);

                // Soft outer drop shadow feathered cleanly within the quad margin
                vec2 sp = p - vec2(0.0, 0.007);
                vec2 sq = abs(sp) - halfBox;
                float shadowSdf = length(max(sq, 0.0)) + min(max(sq.x, sq.y), 0.0) - r;
                float edgeFade = 1.0 - smoothstep(0.017, 0.035, sdf);
                float shadowAlpha = exp(-max(shadowSdf, 0.0) * 95.0) * mix(0.36, 0.50, uHighlight) * edgeFade * (1.0 - bodyMask);

                // Subtle bottom-left and bottom-right curved corner resize cues on focused windows
                float cornerX = smoothstep(0.5 * uAspect - 0.105, 0.5 * uAspect - 0.070, abs(p.x));
                float cornerY = smoothstep(0.5 - 0.105, 0.5 - 0.070, p.y);
                float cornerArc = (1.0 - smoothstep(0.0018, 0.0052, abs(sdf - 0.011))) * cornerX * cornerY;
                float cornerAlpha = cornerArc * mix(0.14, 0.86, uHighlight) * edgeFade;

                vec4 c = texture(uPanelTex, clamp(vTexCoord, 0.0, 1.0));
                float innerRim = (1.0 - smoothstep(0.0, 0.0075, -sdf)) * bodyMask;
                float topSheen = (1.0 - smoothstep(0.0, 0.08, vTexCoord.y)) * bodyMask * mix(0.025, 0.065, uHighlight);
                vec3 rimTint = mix(vec3(0.86, 0.91, 0.98), vec3(0.76, 0.91, 1.0), uHighlight);
                vec3 bodyRgb = mix(c.rgb, rimTint, innerRim * mix(0.24, 0.78, uHighlight)) + vec3(0.85, 0.93, 1.0) * topSheen;

                vec3 premul = vec3(0.015, 0.02, 0.04) * shadowAlpha;
                float outA = shadowAlpha;

                vec3 cornerCol = vec3(0.82, 0.94, 1.0);
                premul = cornerCol * cornerAlpha + premul * (1.0 - cornerAlpha);
                outA = cornerAlpha + outA * (1.0 - cornerAlpha);

                float panelA = c.a * bodyMask;
                premul = bodyRgb * panelA + premul * (1.0 - panelA);
                outA = panelA + outA * (1.0 - panelA);

                if (outA < 0.004) discard;
                fragColor = vec4(premul / outA, outA);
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
                float r = 0.040;
                vec2 halfBox = vec2(0.5 * uAspect, 0.5) - vec2(r);
                vec2 q = abs(p) - halfBox;
                float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
                float aa = max(fwidth(sdf), 0.0018);
                float bodyMask = 1.0 - smoothstep(-aa, aa, sdf);

                // Soft outer drop shadow feathered cleanly within the quad margin
                vec2 sp = p - vec2(0.0, 0.007);
                vec2 sq = abs(sp) - halfBox;
                float shadowSdf = length(max(sq, 0.0)) + min(max(sq.x, sq.y), 0.0) - r;
                float edgeFade = 1.0 - smoothstep(0.017, 0.035, sdf);
                float shadowAlpha = exp(-max(shadowSdf, 0.0) * 95.0) * mix(0.36, 0.50, uHighlight) * edgeFade * (1.0 - bodyMask);

                // Subtle bottom-left and bottom-right curved corner resize cues on focused windows
                float cornerX = smoothstep(0.5 * uAspect - 0.105, 0.5 * uAspect - 0.070, abs(p.x));
                float cornerY = smoothstep(0.5 - 0.105, 0.5 - 0.070, p.y);
                float cornerArc = (1.0 - smoothstep(0.0018, 0.0052, abs(sdf - 0.011))) * cornerX * cornerY;
                float cornerAlpha = cornerArc * mix(0.14, 0.86, uHighlight) * edgeFade;

                vec2 contentUv = clamp(vTexCoord, 0.0, 1.0);
                vec2 stUv = (uStMatrix * vec4(contentUv.x, 1.0 - contentUv.y, 0.0, 1.0)).xy;
                vec4 c = texture(uPanelTex, stUv);
                float innerRim = (1.0 - smoothstep(0.0, 0.0075, -sdf)) * bodyMask;
                float topSheen = (1.0 - smoothstep(0.0, 0.08, vTexCoord.y)) * bodyMask * mix(0.025, 0.065, uHighlight);
                vec3 rimTint = mix(vec3(0.86, 0.91, 0.98), vec3(0.76, 0.91, 1.0), uHighlight);
                vec3 bodyRgb = mix(c.rgb, rimTint, innerRim * mix(0.24, 0.78, uHighlight)) + vec3(0.85, 0.93, 1.0) * topSheen;

                vec3 premul = vec3(0.015, 0.02, 0.04) * shadowAlpha;
                float outA = shadowAlpha;

                vec3 cornerCol = vec3(0.82, 0.94, 1.0);
                premul = cornerCol * cornerAlpha + premul * (1.0 - cornerAlpha);
                outA = cornerAlpha + outA * (1.0 - cornerAlpha);

                float panelA = bodyMask;
                premul = bodyRgb * panelA + premul * (1.0 - panelA);
                outA = panelA + outA * (1.0 - panelA);

                if (outA < 0.004) discard;
                fragColor = vec4(premul / outA, outA);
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
