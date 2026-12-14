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
import com.roomscreens.spatial.PanelRecord
import com.roomscreens.spatial.RayPanelIntersection
import com.roomscreens.spatial.TouchLookController
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class SpatialRenderer(
    private val onCameraSurfaceReady: (SurfaceTexture) -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile var cameraBackgroundEnabled: Boolean = false
    @Volatile var stereoEnabled: Boolean = false
    @Volatile var verticalFovDeg: Float = 62f
    @Volatile var activePanels: List<PanelRecord> = emptyList()
    @Volatile var highlightedPanelId: String? = null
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
    private var panelProgram = 0

    private var cameraTextureId = 0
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

    fun updatePanelBitmap(panelId: String, bitmap: Bitmap) {
        pendingBitmaps[panelId] = bitmap
    }

    fun hitTestScreenTap(xPx: Float, yPx: Float): RayPanelIntersection.Hit? {
        if (viewportWidth <= 0 || viewportHeight <= 0) return null
        val ndcX = (2f * xPx / viewportWidth) - 1f
        val ndcY = 1f - (2f * yPx / viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val ray = RayPanelIntersection.screenNdcToRay(
            ndcX = ndcX,
            ndcY = ndcY,
            aspect = aspect,
            verticalFovDeg = verticalFovDeg,
            yawDeg = touchLook.yawDeg,
            pitchDeg = touchLook.pitchDeg,
        )
        var best: RayPanelIntersection.Hit? = null
        for (panel in activePanels) {
            val hit = RayPanelIntersection.intersect(ray, panel)
            if (hit != null && (best == null || hit.distance < best.distance)) {
                best = hit
            }
        }
        return best
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.05f, 0.08f, 0.14f, 1f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        gpuRendererString = GLES30.glGetString(GLES30.GL_RENDERER) ?: "unknown"
        glesVersionString = GLES30.glGetString(GLES30.GL_VERSION) ?: "unknown"
        val maxTex = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTex, 0)
        maxTextureSize = maxTex[0]

        oesProgram = buildProgram(BG_VERTEX_SHADER, OES_FRAGMENT_SHADER)
        gradientProgram = buildProgram(BG_VERTEX_SHADER, GRADIENT_FRAGMENT_SHADER)
        panelProgram = buildProgram(PANEL_VERTEX_SHADER, PANEL_FRAGMENT_SHADER)

        cameraTextureId = createExternalTexture()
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

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        renderEye(0, 0, viewportWidth, viewportHeight, eyeOffsetX = 0f)
    }

    private fun renderEye(vpX: Int, vpY: Int, vpW: Int, vpH: Int, eyeOffsetX: Float) {
        GLES30.glViewport(vpX, vpY, vpW, vpH)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        if (cameraBackgroundEnabled) {
            drawCameraBackground()
        } else {
            drawGradientBackground()
        }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        val aspect = vpW.toFloat() / vpH.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, verticalFovDeg, aspect, 0.1f, 50f)

        val lookRay = touchLook.forwardRay()
        Matrix.setLookAtM(
            viewMatrix,
            0,
            eyeOffsetX, 0f, 0f,
            eyeOffsetX + lookRay.x, lookRay.y, lookRay.z,
            0f, 1f, 0f,
        )
        Matrix.multiplyMM(vpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

        for (panel in activePanels.sortedBy { it.zOrder }) {
            drawPanel(panel)
        }
    }

    private fun drawCameraBackground() {
        GLES30.glUseProgram(oesProgram)
        val posLoc = GLES30.glGetAttribLocation(oesProgram, "aPosition")
        val uvLoc = GLES30.glGetAttribLocation(oesProgram, "aTexCoord")
        val matLoc = GLES30.glGetUniformLocation(oesProgram, "uStMatrix")
        val texLoc = GLES30.glGetUniformLocation(oesProgram, "uCameraTex")

        GLES30.glUniformMatrix4fv(matLoc, 1, false, stMatrix, 0)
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
        val mesh = buildPanelMesh(panel)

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

    private fun buildPanelMesh(panel: PanelRecord): FloatArray {
        val segments = panel.curveSegments
        val data = FloatArray((segments + 1) * 2 * 5)
        val r = panel.pose.distanceMeters
        val centerAz = Math.toRadians(panel.pose.azimuthDeg.toDouble())
        val centerEl = Math.toRadians(panel.pose.elevationDeg.toDouble())
        val halfW = panel.widthMeters / 2f
        val halfH = panel.heightMeters / 2f
        val widthRad = Math.toRadians(panel.widthDeg.toDouble())

        var idx = 0
        for (i in 0..segments) {
            val u = i.toFloat() / segments.toFloat()
            val xLocal = (u - 0.5f) * 2f * halfW
            val px: Float
            val pz: Float
            if (panel.isCurved) {
                val az = centerAz + (u - 0.5f) * widthRad
                px = (r * cos(centerEl) * sin(az)).toFloat()
                pz = (-r * cos(centerEl) * cos(az)).toFloat()
            } else {
                val cx = (r * cos(centerEl) * sin(centerAz)).toFloat()
                val cz = (-r * cos(centerEl) * cos(centerAz)).toFloat()
                val rightX = cos(centerAz).toFloat()
                val rightZ = sin(centerAz).toFloat()
                px = cx + xLocal * rightX
                pz = cz + xLocal * rightZ
            }
            val cy = (r * sin(centerEl)).toFloat()

            // Top vertex (v = 0)
            data[idx++] = px
            data[idx++] = cy + halfH
            data[idx++] = pz
            data[idx++] = u
            data[idx++] = 0f

            // Bottom vertex (v = 1)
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
        ): Bitmap {
            val w = 768
            val h = 432
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isHighlighted) Color.argb(235, 30, 58, 95) else Color.argb(225, 18, 28, 44)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = if (isHighlighted) Color.rgb(96, 195, 255) else Color.rgb(120, 145, 180)
            }
            val rect = RectF(10f, 10f, w - 10f, h - 10f)
            canvas.drawRoundRect(rect, 28f, 28f, bgPaint)
            canvas.drawRoundRect(rect, 28f, 28f, borderPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 44f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(210, 225, 240)
                textSize = 30f
            }
            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            }
            canvas.drawText(title, 48f, 110f, titlePaint)
            canvas.drawText(subtitle, 48f, 185f, bodyPaint)
            canvas.drawText("Taps: $tapCount", 48f, 265f, bodyPaint)
            canvas.drawRoundRect(RectF(w * 0.34f, h - 34f, w * 0.66f, h - 20f), 7f, 7f, handlePaint)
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
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec2 uv = (uStMatrix * vec4(vTexCoord, 0.0, 1.0)).xy;
                fragColor = texture(uCameraTex, uv);
            }
        """

        private const val GRADIENT_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec3 bottom = vec3(0.06, 0.09, 0.16);
                vec3 top = vec3(0.14, 0.22, 0.36);
                fragColor = vec4(mix(bottom, top, vTexCoord.y), 1.0);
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
    }
}
