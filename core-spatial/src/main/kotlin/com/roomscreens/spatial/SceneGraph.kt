package com.roomscreens.spatial

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class HeadPose(
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val positionMeters: Vec3 = Vec3(0f, 0f, 0f),
    val timestampMs: Long = 0L,
) {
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

    fun angleToDeg(other: HeadPose): Float {
        val dot = forwardRay().dot(other.forwardRay()).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(dot.toDouble())).toFloat()
    }
}

enum class InputSource(val priority: Int) {
    TOUCH(4),
    HAND(3),
    GAMEPAD(2),
    GAZE(1),
}

data class ArbitrationState(
    val activeSource: InputSource = InputSource.GAZE,
    val showCentreCursor: Boolean = true,
    val announcementMessage: String? = null,
)

/**
 * Input arbitration layer (section 7.7 & 4.5).
 * Priority: explicit touch > active hand gesture > gamepad focus > head gaze.
 * Centre cursor stays visible whenever no tracked hand is actively providing a pointer.
 */
class InputArbitrator(
    private val touchHoldMs: Long = 2000L,
    private val handHoldMs: Long = 1500L,
    private val gamepadHoldMs: Long = 3000L,
) {
    private var lastTouchMs: Long = Long.MIN_VALUE
    private var lastHandMs: Long = Long.MIN_VALUE
    private var lastGamepadMs: Long = Long.MIN_VALUE
    private var currentSource: InputSource = InputSource.GAZE
    private var announcedFirstSwitch: Boolean = false

    fun reportTouch(nowMs: Long): ArbitrationState {
        lastTouchMs = nowMs
        return evaluate(nowMs)
    }

    fun reportHand(nowMs: Long): ArbitrationState {
        lastHandMs = nowMs
        return evaluate(nowMs)
    }

    fun clearHand(nowMs: Long): ArbitrationState {
        lastHandMs = Long.MIN_VALUE
        return evaluate(nowMs)
    }

    fun reportGamepad(nowMs: Long): ArbitrationState {
        lastGamepadMs = nowMs
        return evaluate(nowMs)
    }

    fun evaluate(nowMs: Long): ArbitrationState {
        val touchLive = lastTouchMs != Long.MIN_VALUE && (nowMs - lastTouchMs) <= touchHoldMs
        val handLive = lastHandMs != Long.MIN_VALUE && (nowMs - lastHandMs) <= handHoldMs
        val padLive = lastGamepadMs != Long.MIN_VALUE && (nowMs - lastGamepadMs) <= gamepadHoldMs

        val next = when {
            touchLive -> InputSource.TOUCH
            handLive -> InputSource.HAND
            padLive -> InputSource.GAMEPAD
            else -> InputSource.GAZE
        }

        val announcement = if (next != currentSource) {
            currentSource = next
            if (!announcedFirstSwitch) {
                announcedFirstSwitch = true
                "Active input: ${next.name.lowercase()}"
            } else {
                null
            }
        } else {
            null
        }

        // Section 4.5: cursor hidden only while a tracked hand is actively providing a pointer.
        val showCursor = next != InputSource.HAND
        return ArbitrationState(
            activeSource = next,
            showCentreCursor = showCursor,
            announcementMessage = announcement,
        )
    }
}

data class EdgeMarker(
    val panelId: String,
    val title: String,
    val direction: Direction,
    val angularOffsetDeg: Float,
) {
    enum class Direction { LEFT, RIGHT, UP, DOWN }
}

sealed class AddPanelResult {
    data class Added(val panel: PanelRecord) : AddPanelResult()
    data class CapReached(val maxPanels: Int, val message: String) : AddPanelResult()
}

data class EvictionResult(
    val evictedPanel: PanelRecord?,
    val notice: String?,
)

/**
 * Multi-panel spatial scene graph (sections 5.4, 6.5, 17).
 * Enforces panel distance >= 0.5m, panel cap (default 6), non-overlapping spawns,
 * rotation anchoring, recentre, arrange-in-front, and off-screen edge markers.
 */
class SceneGraph(
    val maxLivePanels: Int = SpatialConstants.DEFAULT_MAX_LIVE_PANELS,
    var curvatureStrength: Float = 1.0f,
) {
    private val panels = mutableListOf<PanelRecord>()
    private val lastUsedOrder = mutableListOf<String>()
    private var nextZOrder = 1
    var focusedPanelId: String? = null
        private set
    var worldYawOffsetDeg: Float = 0f
        private set

    fun listPanels(): List<PanelRecord> = panels.toList()

    fun getPanel(id: String): PanelRecord? = panels.firstOrNull { it.id == id }

    fun addPanel(
        id: String,
        title: String,
        contentType: PanelContentType,
        sourceUri: String = "",
        headPose: HeadPose = HeadPose(),
        widthDeg: Float = SpatialConstants.DEFAULT_PANEL_WIDTH_DEG,
        aspectRatio: Float = 16f / 9f,
        isSharedScreen: Boolean = false,
        anchorMode: AnchorMode = AnchorMode.WORLD_ROTATION,
    ): AddPanelResult {
        val existing = getPanel(id)
        if (existing != null) {
            focusPanel(id)
            return AddPanelResult.Added(existing)
        }
        if (panels.size >= maxLivePanels) {
            return AddPanelResult.CapReached(
                maxPanels = maxLivePanels,
                message = "Panel limit ($maxLivePanels) reached to protect memory and thermals. Close one panel first.",
            )
        }

        val spawnPose = computeNonOverlappingPose(headPose)
        val record = PanelRecord(
            id = id,
            title = title,
            contentType = contentType,
            sourceUri = sourceUri,
            pose = spawnPose,
            widthDeg = SpatialConstants.clampWidthDeg(widthDeg),
            aspectRatio = aspectRatio.coerceIn(0.4f, 3.0f),
            zOrder = nextZOrder++,
            anchorMode = anchorMode,
            isSharedScreen = isSharedScreen,
        )
        panels.add(record)
        touchLru(record.id)
        focusedPanelId = record.id
        return AddPanelResult.Added(record)
    }

    fun removePanel(id: String): Boolean {
        val removed = panels.removeAll { it.id == id }
        if (removed) {
            lastUsedOrder.remove(id)
            if (focusedPanelId == id) {
                focusedPanelId = lastUsedOrder.lastOrNull()
            }
        }
        return removed
    }

    fun focusPanel(id: String): PanelRecord? {
        val idx = panels.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = panels[idx].copy(zOrder = nextZOrder++)
        panels[idx] = updated
        focusedPanelId = id
        touchLru(id)
        return updated
    }

    fun movePanel(id: String, newAzimuthDeg: Float, newElevationDeg: Float, newDistanceM: Float? = null): PanelRecord? {
        val idx = panels.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val cur = panels[idx]
        val updated = cur.copy(
            pose = SphericalPose(
                azimuthDeg = SpatialConstants.normalizeAngleDeg(newAzimuthDeg),
                elevationDeg = newElevationDeg.coerceIn(-65f, 65f),
                distanceMeters = SpatialConstants.clampDistance(newDistanceM ?: cur.pose.distanceMeters),
            ),
        )
        panels[idx] = updated
        return updated
    }

    fun resizePanel(id: String, newWidthDeg: Float): PanelRecord? {
        val idx = panels.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = panels[idx].copy(widthDeg = SpatialConstants.clampWidthDeg(newWidthDeg))
        panels[idx] = updated
        return updated
    }

    fun resizePanelWithAspect(id: String, newWidthDeg: Float, newAspectRatio: Float? = null): PanelRecord? {
        val idx = panels.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val cur = panels[idx]
        val updated = cur.copy(
            widthDeg = SpatialConstants.clampWidthDeg(newWidthDeg),
            aspectRatio = (newAspectRatio ?: cur.aspectRatio).coerceIn(0.45f, 2.4f),
        )
        panels[idx] = updated
        return updated
    }

    fun updatePanelState(
        id: String,
        isPlaying: Boolean? = null,
        sourceUri: String? = null,
        lastInteractiveState: String? = null,
    ): PanelRecord? {
        val idx = panels.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val cur = panels[idx]
        val updated = cur.copy(
            isPlaying = isPlaying ?: cur.isPlaying,
            sourceUri = sourceUri ?: cur.sourceUri,
            lastInteractiveState = lastInteractiveState ?: cur.lastInteractiveState,
        )
        panels[idx] = updated
        return updated
    }

    /**
     * Re-centres world forward direction onto [currentHeadPose] without shifting panels relative to each other.
     */
    fun recenter(currentHeadPose: HeadPose) {
        val deltaYaw = SpatialConstants.normalizeAngleDeg(currentHeadPose.yawDeg - worldYawOffsetDeg)
        worldYawOffsetDeg = currentHeadPose.yawDeg
        for (i in panels.indices) {
            val p = panels[i]
            if (p.anchorMode != AnchorMode.HEAD_LOCKED_DEBUG) {
                panels[i] = p.copy(
                    pose = p.pose.copy(
                        azimuthDeg = SpatialConstants.normalizeAngleDeg(p.pose.azimuthDeg + deltaYaw),
                    ),
                    anchorMode = AnchorMode.RECENTERED,
                )
            }
        }
    }

    /**
     * "رتّب قدامي" (arrange in front of me): fans all open panels neatly in the forward view.
     */
    fun arrangeInFront(headPose: HeadPose) {
        if (panels.isEmpty()) return
        val spacingDeg = 44f
        val startOffset = -((panels.size - 1) * spacingDeg) / 2f
        val basePitch = headPose.pitchDeg.coerceIn(-20f, 20f)
        for (i in panels.indices) {
            val az = SpatialConstants.normalizeAngleDeg(headPose.yawDeg + startOffset + i * spacingDeg)
            panels[i] = panels[i].copy(
                pose = SphericalPose(az, basePitch, SpatialConstants.DEFAULT_PANEL_DISTANCE_M),
            )
        }
    }

    /**
     * Evicts the least recently used non-focused panel on low memory (section 17).
     */
    fun evictLeastRecentlyUsedNonFocused(): EvictionResult {
        val candidateId = lastUsedOrder.firstOrNull { it != focusedPanelId } ?: return EvictionResult(null, null)
        val panel = getPanel(candidateId) ?: return EvictionResult(null, null)
        removePanel(candidateId)
        return EvictionResult(
            evictedPanel = panel,
            notice = "Low memory: closed background panel \"${panel.title}\".",
        )
    }

    fun hitTestRay(rayDir: Vec3): RayPanelIntersection.Hit? {
        var best: RayPanelIntersection.Hit? = null
        var bestZ = Int.MIN_VALUE
        for (panel in panels) {
            val hit = RayPanelIntersection.intersect(rayDir, panel)
            if (hit != null) {
                if (best == null || panel.zOrder > bestZ || (panel.zOrder == bestZ && hit.distance < best.distance)) {
                    best = hit
                    bestZ = panel.zOrder
                }
            }
        }
        return best
    }

    /**
     * Computes edge markers for panels outside the user's current horizontal/vertical FOV (section 6.5).
     */
    fun computeOffscreenMarkers(
        headPose: HeadPose,
        horizontalFovDeg: Float = 85f,
        verticalFovDeg: Float = 62f,
    ): List<EdgeMarker> {
        val halfH = horizontalFovDeg / 2f
        val halfV = verticalFovDeg / 2f
        val out = mutableListOf<EdgeMarker>()
        for (panel in panels) {
            val dAz = SpatialConstants.normalizeAngleDeg(panel.pose.azimuthDeg - headPose.yawDeg)
            val dEl = panel.pose.elevationDeg - headPose.pitchDeg
            if (abs(dAz) > halfH || abs(dEl) > halfV) {
                val dir = if (abs(dAz) >= abs(dEl)) {
                    if (dAz < 0f) EdgeMarker.Direction.LEFT else EdgeMarker.Direction.RIGHT
                } else {
                    if (dEl > 0f) EdgeMarker.Direction.UP else EdgeMarker.Direction.DOWN
                }
                out.add(EdgeMarker(panel.id, panel.title, dir, if (abs(dAz) >= abs(dEl)) dAz else dEl))
            }
        }
        return out
    }

    /**
     * Debug angle readout for R-03: signed yaw error between current head direction and a panel.
     */
    fun debugRelativeAngleDeg(panelId: String, headPose: HeadPose): Pair<Float, Float>? {
        val p = getPanel(panelId) ?: return null
        val dAz = SpatialConstants.normalizeAngleDeg(p.pose.azimuthDeg - headPose.yawDeg)
        val dEl = p.pose.elevationDeg - headPose.pitchDeg
        return dAz to dEl
    }

    fun restorePanels(restored: List<PanelRecord>) {
        panels.clear()
        lastUsedOrder.clear()
        for (p in restored.take(maxLivePanels)) {
            panels.add(
                p.copy(
                    pose = p.pose.copy(distanceMeters = SpatialConstants.clampDistance(p.pose.distanceMeters)),
                    widthDeg = SpatialConstants.clampWidthDeg(p.widthDeg),
                ),
            )
            lastUsedOrder.add(p.id)
            if (p.zOrder >= nextZOrder) nextZOrder = p.zOrder + 1
        }
        focusedPanelId = lastUsedOrder.lastOrNull()
    }

    private fun computeNonOverlappingPose(headPose: HeadPose): SphericalPose {
        val candidateOffsets = listOf(0f, 44f, -44f, 88f, -88f, 22f, -22f)
        val baseEl = headPose.pitchDeg.coerceIn(-15f, 15f)
        for (offset in candidateOffsets) {
            val az = SpatialConstants.normalizeAngleDeg(headPose.yawDeg + offset)
            val overlaps = panels.any {
                abs(SpatialConstants.normalizeAngleDeg(it.pose.azimuthDeg - az)) < 18f &&
                    abs(it.pose.elevationDeg - baseEl) < 12f
            }
            if (!overlaps) {
                return SphericalPose(az, baseEl, SpatialConstants.DEFAULT_PANEL_DISTANCE_M)
            }
        }
        val fallbackAz = SpatialConstants.normalizeAngleDeg(headPose.yawDeg + (panels.size * 24f))
        return SphericalPose(fallbackAz, (baseEl + 8f).coerceIn(-45f, 45f), SpatialConstants.DEFAULT_PANEL_DISTANCE_M)
    }

    private fun touchLru(id: String) {
        lastUsedOrder.remove(id)
        lastUsedOrder.add(id)
    }
}

/**
 * Persistence and schema migration for saved panel layouts (sections 5.4 & 18.1).
 */
object LayoutPersistence {
    const val CURRENT_SCHEMA_VERSION = 1

    fun serialize(panels: List<PanelRecord>): String {
        val root = JSONObject()
        root.put("schemaVersion", CURRENT_SCHEMA_VERSION)
        val arr = JSONArray()
        for (p in panels) {
            val o = JSONObject()
            o.put("id", p.id)
            o.put("title", p.title)
            o.put("contentType", p.contentType.name)
            o.put("sourceUri", p.sourceUri)
            o.put("azimuthDeg", p.pose.azimuthDeg.toDouble())
            o.put("elevationDeg", p.pose.elevationDeg.toDouble())
            o.put("distanceMeters", p.pose.distanceMeters.toDouble())
            o.put("widthDeg", p.widthDeg.toDouble())
            o.put("aspectRatio", p.aspectRatio.toDouble())
            o.put("zOrder", p.zOrder)
            o.put("anchorMode", p.anchorMode.name)
            o.put("isSharedScreen", p.isSharedScreen)
            o.put("lastInteractiveState", p.lastInteractiveState)
            arr.put(o)
        }
        root.put("panels", arr)
        return root.toString()
    }

    fun deserialize(jsonText: String): List<PanelRecord> {
        if (jsonText.isBlank()) return emptyList()
        val root = JSONObject(jsonText)
        val version = root.optInt("schemaVersion", 0)
        val migrated = if (version < CURRENT_SCHEMA_VERSION) migrateV0ToV1(root) else root
        val arr = migrated.optJSONArray("panels") ?: return emptyList()
        val result = mutableListOf<PanelRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val type = runCatching { PanelContentType.valueOf(o.optString("contentType", "TEST_CARD")) }
                .getOrDefault(PanelContentType.TEST_CARD)
            val anchor = runCatching { AnchorMode.valueOf(o.optString("anchorMode", "WORLD_ROTATION")) }
                .getOrDefault(AnchorMode.WORLD_ROTATION)
            result.add(
                PanelRecord(
                    id = o.optString("id", "panel-$i"),
                    title = o.optString("title", "Panel"),
                    contentType = type,
                    sourceUri = o.optString("sourceUri", ""),
                    pose = SphericalPose(
                        azimuthDeg = o.optDouble("azimuthDeg", 0.0).toFloat(),
                        elevationDeg = o.optDouble("elevationDeg", 0.0).toFloat(),
                        distanceMeters = SpatialConstants.clampDistance(
                            o.optDouble("distanceMeters", SpatialConstants.DEFAULT_PANEL_DISTANCE_M.toDouble()).toFloat(),
                        ),
                    ),
                    widthDeg = SpatialConstants.clampWidthDeg(
                        o.optDouble("widthDeg", SpatialConstants.DEFAULT_PANEL_WIDTH_DEG.toDouble()).toFloat(),
                    ),
                    aspectRatio = o.optDouble("aspectRatio", 16.0 / 9.0).toFloat().coerceIn(0.4f, 3.0f),
                    zOrder = o.optInt("zOrder", i),
                    anchorMode = anchor,
                    isSharedScreen = o.optBoolean("isSharedScreen", false),
                    lastInteractiveState = o.optString("lastInteractiveState", "restored"),
                ),
            )
        }
        return result
    }

    private fun migrateV0ToV1(legacy: JSONObject): JSONObject {
        val out = JSONObject()
        out.put("schemaVersion", CURRENT_SCHEMA_VERSION)
        val legacyPanels = legacy.optJSONArray("items") ?: legacy.optJSONArray("panels") ?: JSONArray()
        val migratedPanels = JSONArray()
        for (i in 0 until legacyPanels.length()) {
            val item = legacyPanels.optJSONObject(i) ?: continue
            val p = JSONObject()
            p.put("id", item.optString("id", "migrated-$i"))
            p.put("title", item.optString("title", "Panel"))
            p.put("contentType", item.optString("type", item.optString("contentType", "TEST_CARD")))
            p.put("sourceUri", item.optString("url", item.optString("sourceUri", "")))
            p.put("azimuthDeg", item.optDouble("yaw", item.optDouble("azimuthDeg", 0.0)))
            p.put("elevationDeg", item.optDouble("pitch", item.optDouble("elevationDeg", 0.0)))
            p.put("distanceMeters", item.optDouble("distance", item.optDouble("distanceMeters", 2.0)))
            p.put("widthDeg", item.optDouble("widthDeg", 40.0))
            p.put("aspectRatio", item.optDouble("aspectRatio", 16.0 / 9.0))
            p.put("zOrder", item.optInt("zOrder", i))
            p.put("anchorMode", "WORLD_ROTATION")
            migratedPanels.put(p)
        }
        out.put("panels", migratedPanels)
        return out
    }
}
