package com.roomscreens.spatial

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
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
        get() = if (!isCurved) 1 else ((widthDeg / 6f).toInt()).coerceIn(8, 16)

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
    var yawDeg: Float = 0f,
    var pitchDeg: Float = 0f,
    private val sensitivityDegPerPx: Float = 0.12f,
) {
    fun onDrag(dxPx: Float, dyPx: Float) {
        yawDeg = SpatialConstants.normalizeAngleDeg(yawDeg - dxPx * sensitivityDegPerPx)
        pitchDeg = (pitchDeg + dyPx * sensitivityDegPerPx).coerceIn(-80f, 80f)
    }

    fun reset() {
        yawDeg = 0f
        pitchDeg = 0f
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
    data class Hit(
        val panelId: String,
        val distance: Float,
        val u: Float,
        val v: Float,
    )

    /**
     * Intersects a ray from the origin in [rayDir] with [panel] treated as a quad tangent
     * to the viewing sphere at [panel.pose]. Returns UV in [0..1] x [0..1] if hit.
     */
    fun intersect(rayDir: Vec3, panel: PanelRecord): Hit? {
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

        // Local right and up axes on the tangent plane
        val worldUp = Vec3(0f, 1f, 0f)
        val right = normal.cross(worldUp).let {
            if (it.length() < 1e-4f) Vec3(1f, 0f, 0f) else it.normalized()
        }
        val up = right.cross(normal).normalized()

        val halfW = panel.widthMeters / 2f
        val halfH = panel.heightMeters / 2f
        val localX = rel.dot(right)
        val localY = rel.dot(up)

        if (kotlin.math.abs(localX) > halfW || kotlin.math.abs(localY) > halfH) return null
        val u = (localX + halfW) / (2f * halfW)
        val v = 1f - (localY + halfH) / (2f * halfH)
        return Hit(panel.id, t, u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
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
