package com.roomscreens.spatial

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x,
    )
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, -1f)
    }
}

data class SphericalPose(
    val azimuthDeg: Float,
    val elevationDeg: Float,
    val distanceMeters: Float,
) {
    fun toCartesian(): Vec3 {
        val az = Math.toRadians(azimuthDeg.toDouble())
        val el = Math.toRadians(elevationDeg.toDouble())
        val cosEl = cos(el)
        val x = (distanceMeters * cosEl * sin(az)).toFloat()
        val y = (distanceMeters * sin(el)).toFloat()
        val z = (-distanceMeters * cosEl * cos(az)).toFloat()
        return Vec3(x, y, z)
    }

    companion object {
        fun fromCartesian(v: Vec3): SphericalPose {
            val d = v.length().coerceAtLeast(1e-4f)
            val az = Math.toDegrees(atan2(v.x.toDouble(), (-v.z).toDouble())).toFloat()
            val el = Math.toDegrees(kotlin.math.asin((v.y / d).coerceIn(-1f, 1f).toDouble())).toFloat()
            return SphericalPose(az, el, d)
        }
    }
}

enum class PanelContentType {
    TEST_CARD,
    WEB,
    MEDIA,
    GALLERY,
    MIRROR,
    REMOTE_PC,
    GAME_BACKROOMS,
    GAME_CUBES,
    GAME_ISLAND,
}

enum class AnchorMode {
    WORLD_ROTATION,
    WORLD_ARCORE_POSITIONAL,
    RECENTERED,
    HEAD_LOCKED_DEBUG,
}

data class PanelRecord(
    val id: String,
    val title: String,
    val contentType: PanelContentType,
    val sourceUri: String = "",
    val pose: SphericalPose = SphericalPose(0f, 0f, SpatialConstants.DEFAULT_PANEL_DISTANCE_M),
    val widthDeg: Float = SpatialConstants.DEFAULT_PANEL_WIDTH_DEG,
    val aspectRatio: Float = 16f / 9f,
    val zOrder: Int = 0,
    val anchorMode: AnchorMode = AnchorMode.WORLD_ROTATION,
    val isPlaying: Boolean = false,
    val isSharedScreen: Boolean = false,
    val lastInteractiveState: String = "ready",
) {
    val heightDeg: Float get() = widthDeg / aspectRatio.coerceAtLeast(0.25f)

    val widthMeters: Float
        get() = (2.0 * pose.distanceMeters * kotlin.math.tan(Math.toRadians(widthDeg / 2.0))).toFloat()

    val heightMeters: Float
        get() = widthMeters / aspectRatio.coerceAtLeast(0.25f)

    val isCurved: Boolean get() = widthDeg >= SpatialConstants.CURVATURE_THRESHOLD_DEG

    val curveSegments: Int
        get() = if (!isCurved) 1 else 24

    val needsEnlargeHint: Boolean
        get() = contentType == PanelContentType.WEB && widthDeg < SpatialConstants.MIN_TEXT_PANEL_WIDTH_DEG
}

object SpatialConstants {
    const val DEFAULT_PANEL_DISTANCE_M = 2.0f
    const val MIN_PANEL_DISTANCE_M = 0.5f
    const val MAX_PANEL_DISTANCE_M = 5.0f
    const val DEFAULT_PANEL_WIDTH_DEG = 40f
    const val MIN_TEXT_PANEL_WIDTH_DEG = 25f
    const val MIN_PANEL_WIDTH_DEG = 16f
    const val MAX_PANEL_WIDTH_DEG = 110f
    const val CURVATURE_THRESHOLD_DEG = 60f
    const val DEFAULT_MAX_LIVE_PANELS = 6

    fun normalizeAngleDeg(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }

    fun clampDistance(distanceMeters: Float): Float =
        distanceMeters.coerceIn(MIN_PANEL_DISTANCE_M, MAX_PANEL_DISTANCE_M)

    fun clampWidthDeg(widthDeg: Float): Float =
        widthDeg.coerceIn(MIN_PANEL_WIDTH_DEG, MAX_PANEL_WIDTH_DEG)
}

class TouchLookController(
    @Volatile var yawDeg: Float = 0f,
    @Volatile var pitchDeg: Float = 0f,
    private val sensitivityDegPerPx: Float = 0.12f,
) {
    @Volatile private var velocityYawDegPerSec: Float = 0f
    @Volatile private var velocityPitchDegPerSec: Float = 0f
    @Volatile private var dragging: Boolean = false

    val angularSpeedDegPerSec: Float
        get() = hypot(velocityYawDegPerSec.toDouble(), velocityPitchDegPerSec.toDouble()).toFloat()

    @Synchronized
    fun beginDrag() {
        dragging = true
        velocityYawDegPerSec = 0f
        velocityPitchDegPerSec = 0f
    }

    @Synchronized
    fun onDrag(dxPx: Float, dyPx: Float) {
        yawDeg = SpatialConstants.normalizeAngleDeg(yawDeg - dxPx * sensitivityDegPerPx)
        pitchDeg = (pitchDeg + dyPx * sensitivityDegPerPx).coerceIn(-80f, 80f)
    }

    @Synchronized
    fun onDragNormalized(
        dxPx: Float,
        dyPx: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        dtSec: Float = 0.016f,
    ) {
        val refPx = minOf(viewportWidthPx, viewportHeightPx).coerceAtLeast(320f)
        val degPerPx = 95f / refPx
        val dYaw = -dxPx * degPerPx
        val dPitch = dyPx * degPerPx
        yawDeg = SpatialConstants.normalizeAngleDeg(yawDeg + dYaw)
        pitchDeg = (pitchDeg + dPitch).coerceIn(-80f, 80f)

        val safeDt = dtSec.coerceIn(0.004f, 0.08f)
        val instYawVel = (dYaw / safeDt).coerceIn(-360f, 360f)
        val instPitchVel = (dPitch / safeDt).coerceIn(-240f, 240f)
        velocityYawDegPerSec = velocityYawDegPerSec * 0.45f + instYawVel * 0.55f
        velocityPitchDegPerSec = velocityPitchDegPerSec * 0.45f + instPitchVel * 0.55f
    }

    @Synchronized
    fun endDrag() {
        dragging = false
    }

    @Synchronized
    fun stopInertia() {
        velocityYawDegPerSec = 0f
        velocityPitchDegPerSec = 0f
    }

    @Synchronized
    fun stepInertia(dtSec: Float, dampingPerSec: Float = 7.5f): Boolean {
        if (dragging) return false
        if (abs(velocityYawDegPerSec) < 0.35f && abs(velocityPitchDegPerSec) < 0.35f) {
            velocityYawDegPerSec = 0f
            velocityPitchDegPerSec = 0f
            return false
        }
        val safeDt = dtSec.coerceIn(0.001f, 0.05f)
        yawDeg = SpatialConstants.normalizeAngleDeg(yawDeg + velocityYawDegPerSec * safeDt)
        val nextPitch = pitchDeg + velocityPitchDegPerSec * safeDt
        if (nextPitch <= -80f || nextPitch >= 80f) {
            pitchDeg = nextPitch.coerceIn(-80f, 80f)
            velocityPitchDegPerSec = 0f
        } else {
            pitchDeg = nextPitch
        }
        val decay = exp((-dampingPerSec * safeDt).toDouble()).toFloat()
        velocityYawDegPerSec *= decay
        velocityPitchDegPerSec *= decay
        if (abs(velocityYawDegPerSec) < 0.35f && abs(velocityPitchDegPerSec) < 0.35f) {
            velocityYawDegPerSec = 0f
            velocityPitchDegPerSec = 0f
            return false
        }
        return true
    }

    @Synchronized
    fun reset() {
        yawDeg = 0f
        pitchDeg = 0f
        velocityYawDegPerSec = 0f
        velocityPitchDegPerSec = 0f
        dragging = false
    }

    fun forwardRay(): Vec3 {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val cosP = cos(pitchRad)
        return Vec3(
            (cosP * sin(yawRad)).toFloat(),
            sin(pitchRad).toFloat(),
            (-cosP * cos(yawRad)).toFloat(),
        ).normalized()
    }
}

object RayPanelIntersection {
    enum class PanelHitZone {
        CONTENT,
        CORNER_RESIZE,
        CHROME_BAR,
        HANDLE_BAR,
    }

    data class Hit(
        val panelId: String,
        val distance: Float,
        val u: Float,
        val v: Float,
    )

    data class PanelChromeHit(
        val panelId: String,
        val zone: PanelHitZone,
        val u: Float,
        val v: Float,
        val chromeSlotIndex: Int = -1,
        val distance: Float,
        val isLeftCorner: Boolean = false,
    )

    /**
     * Intersects a ray from the origin in [rayDir] with [panel] treated as a quad tangent
     * to the viewing sphere at [panel.pose]. Returns UV in [0..1] x [0..1] if hit.
     */
    fun intersect(rayDir: Vec3, panel: PanelRecord): Hit? {
        val full = intersectExtended(rayDir, panel, maxV = 1.0f, padU = 0f) ?: return null
        return Hit(full.panelId, full.distance, full.u.coerceIn(0f, 1f), full.v)
    }

    /**
     * Intersects a ray against the full window assembly: content quad, bottom-left and
     * bottom-right resize corner arcs, attached 6-slot bottom control bar (v in 1.0..1.145),
     * and generous ergonomic thumb grab bar (v in 1.145..1.35).
     */
    fun intersectWithChrome(rayDir: Vec3, panel: PanelRecord): PanelChromeHit? {
        val raw = intersectExtended(rayDir, panel, maxV = 1.35f, padU = 0.045f) ?: return null
        val u = raw.u
        val v = raw.v
        val clampedU = u.coerceIn(0f, 1f)
        return when {
            u in 0.84f..1.045f && v in 0.84f..1.045f -> PanelChromeHit(
                panelId = panel.id,
                zone = PanelHitZone.CORNER_RESIZE,
                u = clampedU,
                v = v,
                distance = raw.distance,
                isLeftCorner = false,
            )
            u in -0.045f..0.16f && v in 0.84f..1.045f -> PanelChromeHit(
                panelId = panel.id,
                zone = PanelHitZone.CORNER_RESIZE,
                u = clampedU,
                v = v,
                distance = raw.distance,
                isLeftCorner = true,
            )
            u in 0f..1.0f && v in 0f..1.0f -> PanelChromeHit(
                panelId = panel.id,
                zone = PanelHitZone.CONTENT,
                u = clampedU,
                v = v,
                distance = raw.distance,
            )
            v in 1.0f..1.145f && u in 0.12f..0.88f -> {
                val slot = (((clampedU - 0.14f) / 0.72f) * 6f).toInt().coerceIn(0, 5)
                PanelChromeHit(
                    panelId = panel.id,
                    zone = PanelHitZone.CHROME_BAR,
                    u = clampedU,
                    v = v,
                    chromeSlotIndex = slot,
                    distance = raw.distance,
                )
            }
            v in 1.145f..1.35f && u in 0.14f..0.86f -> PanelChromeHit(
                panelId = panel.id,
                zone = PanelHitZone.HANDLE_BAR,
                u = clampedU,
                v = v,
                distance = raw.distance,
            )
            else -> null
        }
    }

    private fun intersectExtended(rayDir: Vec3, panel: PanelRecord, maxV: Float, padU: Float = 0f): Hit? {
        val dir = rayDir.normalized()
        val center = panel.pose.toCartesian()
        // Panel faces the origin: normal points from panel center toward origin.
        val normal = (Vec3(0f, 0f, 0f) - center).normalized()
        val denom = dir.dot(normal)
        if (kotlin.math.abs(denom) < 1e-5f) return null
        val t = center.dot(normal) / denom
        if (t <= 0.1f) return null

        val hitPoint = dir * t
        val rel = hitPoint - center

        val worldUp = Vec3(0f, 1f, 0f)
        val right = worldUp.cross(normal).let {
            if (it.length() < 1e-4f) Vec3(1f, 0f, 0f) else it.normalized()
        }
        val up = normal.cross(right).normalized()

        val halfW = panel.widthMeters / 2f
        val halfH = panel.heightMeters / 2f
        val localX = rel.dot(right)
        val localY = rel.dot(up)

        val maxAbsX = halfW * (1f + 2f * padU)
        if (kotlin.math.abs(localX) > maxAbsX) return null
        val u = (localX + halfW) / (2f * halfW)
        val v = 1f - (localY + halfH) / (2f * halfH)
        if (v < 0f || v > maxV) return null
        return Hit(panel.id, t, u, v)
    }

    fun screenNdcToRay(
        ndcX: Float,
        ndcY: Float,
        aspect: Float,
        verticalFovDeg: Float,
        yawDeg: Float,
        pitchDeg: Float,
    ): Vec3 {
        val tanHalfFov = kotlin.math.tan(Math.toRadians(verticalFovDeg / 2.0)).toFloat()
        val localDir = Vec3(ndcX * aspect * tanHalfFov, ndcY * tanHalfFov, -1f).normalized()
        // Apply pitch around X, then yaw around Y (matching view matrix inverse)
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val cp = cos(pitchRad).toFloat()
        val sp = sin(pitchRad).toFloat()
        val pitched = Vec3(
            localDir.x,
            localDir.y * cp - localDir.z * sp,
            localDir.y * sp + localDir.z * cp,
        )
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val cy = cos(yawRad).toFloat()
        val sy = sin(yawRad).toFloat()
        return Vec3(
            pitched.x * cy - pitched.z * sy,
            pitched.y,
            pitched.x * sy + pitched.z * cy,
        ).normalized()
    }
}
