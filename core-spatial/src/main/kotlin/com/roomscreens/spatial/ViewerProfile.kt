package com.roomscreens.spatial

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

data class ViewerProfile(
    val id: String = "neutral-default",
    val name: String = "Neutral (uncalibrated)",
    val interLensDistanceMm: Float = 63.0f,
    val screenToLensDistanceMm: Float = 42.0f,
    val verticalFovDeg: Float = 62.0f,
    val hasOpenFront: Boolean = false,
    val cameraClearConfirmed: Boolean = false,
    val calibrated: Boolean = false,
    val cameraOffsetXMm: Float = 0f,
    val cameraOffsetYMm: Float = 0f,
    val cameraOffsetAssumedCenter: Boolean = true,
) {
    val halfIpdMeters: Float get() = (interLensDistanceMm / 1000f) * 0.5f

    /**
     * Normalized horizontal camera offset shift applied when projecting room/hand coordinates (section 8.3).
     */
    fun cameraShiftNormalized(screenWidthMm: Float = 155f): Float =
        if (cameraOffsetAssumedCenter || screenWidthMm <= 1f) 0f else (cameraOffsetXMm / screenWidthMm).coerceIn(-0.25f, 0.25f)

    fun canUseCameraPassthroughAndHands(): Boolean = hasOpenFront && cameraClearConfirmed

    companion object {
        val NEUTRAL_UNCALIBRATED = ViewerProfile()
    }
}

data class CameraCoverOutcome(
    val cameraClear: Boolean,
    val handTrackingAllowed: Boolean,
    val forcePanoramaEnvironment: Boolean,
    val explanation: String,
)

object ViewerPolicy {
    fun evaluateCameraCover(cameraClear: Boolean): CameraCoverOutcome {
        return if (cameraClear) {
            CameraCoverOutcome(
                cameraClear = true,
                handTrackingAllowed = true,
                forcePanoramaEnvironment = false,
                explanation = "Camera view confirmed clear. Monoscopic passthrough is available; hand control inside a viewer remains unverified until gate GT-1 passes on this device.",
            )
        } else {
            CameraCoverOutcome(
                cameraClear = false,
                handTrackingAllowed = false,
                forcePanoramaEnvironment = true,
                explanation = "Camera appears blocked by the viewer shell or strap. Hand input has been turned off and a panorama environment is selected instead.",
            )
        }
    }

    /**
     * Dimension-driven fit check (section 2.5 & 8.4). Uses measured/user-entered phone
     * dimensions rather than hardcoding model names as supported.
     */
    fun checkPhysicalFit(
        phoneDiagonalInches: Float,
        viewerMaxSlotInches: Float,
        viewerOpenFront: Boolean,
    ): String {
        val seats = phoneDiagonalInches <= viewerMaxSlotInches
        return buildString {
            append(if (seats) "Slot check: phone (${"%.2f".format(phoneDiagonalInches)}\") fits published ${"%.2f".format(viewerMaxSlotInches)}\" slot. " else "Slot check: phone (${"%.2f".format(phoneDiagonalInches)}\") exceeds published ${"%.2f".format(viewerMaxSlotInches)}\" slot. ")
            append(
                if (viewerOpenFront) {
                    "Front cover is open; run Step 2 Camera Cover Check to confirm the rear camera lens edge is unobstructed."
                } else {
                    "Closed-front viewer blocks the rear camera: passthrough and hand input cannot work; use panorama environments and gaze/controller."
                },
            )
        }
    }
}

/**
 * Decodes Cardboard-compatible viewer profile QR payloads (section 8.2 step 4).
 * Supports standard Google Cardboard base64-url protobuf payloads (`?p=...`) and JSON fallback.
 */
object CardboardProfileParser {

    fun parseQrPayload(raw: String): ViewerProfile? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // JSON profile fallback
        if (trimmed.startsWith("{")) {
            return runCatching {
                val o = JSONObject(trimmed)
                ViewerProfile(
                    id = o.optString("id", "qr-json-${System.currentTimeMillis()}"),
                    name = o.optString("name", "Imported Viewer"),
                    interLensDistanceMm = o.optDouble("ipd_mm", 63.0).toFloat().coerceIn(45f, 80f),
                    screenToLensDistanceMm = o.optDouble("screen_to_lens_mm", 42.0).toFloat().coerceIn(25f, 80f),
                    verticalFovDeg = o.optDouble("fov_deg", 62.0).toFloat().coerceIn(45f, 100f),
                    hasOpenFront = o.optBoolean("open_front", false),
                    cameraClearConfirmed = false,
                    calibrated = true,
                )
            }.getOrNull()
        }

        // Standard Cardboard URL query parameter `p=<base64url>` or raw base64url
        val encoded = extractParamP(trimmed) ?: trimmed
        val bytes = runCatching {
            val normalized = encoded.replace('-', '+').replace('_', '/')
            val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
            Base64.getDecoder().decode(padded)
        }.getOrNull() ?: return null

        return parseCardboardProtobuf(bytes)
    }

    private fun extractParamP(url: String): String? {
        val qIdx = url.indexOf("?p=").takeIf { it >= 0 } ?: url.indexOf("&p=").takeIf { it >= 0 } ?: return null
        val start = qIdx + 3
        val end = url.indexOf('&', start).takeIf { it >= 0 } ?: url.length
        return url.substring(start, end)
    }

    /**
     * Minimal protobuf wire-format reader for Cardboard DeviceParams:
     *   field 1 (len-delim): vendor (string)
     *   field 2 (len-delim): model (string)
     *   field 3 (fixed32):   screen_to_lens_distance (float, meters)
     *   field 4 (fixed32):   inter_lens_distance (float, meters)
     */
    private fun parseCardboardProtobuf(bytes: ByteArray): ViewerProfile? {
        var idx = 0
        var vendor = ""
        var model = ""
        var screenToLensM: Float? = null
        var interLensM: Float? = null

        while (idx < bytes.size) {
            val tag = readVarint(bytes, idx) ?: break
            idx = tag.second
            val fieldNum = (tag.first ushr 3).toInt()
            val wireType = (tag.first and 0x7L).toInt()
            when (wireType) {
                0 -> { // varint
                    val v = readVarint(bytes, idx) ?: break
                    idx = v.second
                }
                1 -> { // 64-bit
                    if (idx + 8 > bytes.size) break
                    idx += 8
                }
                2 -> { // length-delimited
                    val lenPair = readVarint(bytes, idx) ?: break
                    idx = lenPair.second
                    val len = lenPair.first.toInt()
                    if (len < 0 || idx + len > bytes.size) break
                    val str = String(bytes, idx, len, Charsets.UTF_8)
                    if (fieldNum == 1) vendor = str
                    if (fieldNum == 2) model = str
                    idx += len
                }
                5 -> { // 32-bit float
                    if (idx + 4 > bytes.size) break
                    val bits = (bytes[idx].toInt() and 0xFF) or
                        ((bytes[idx + 1].toInt() and 0xFF) shl 8) or
                        ((bytes[idx + 2].toInt() and 0xFF) shl 16) or
                        ((bytes[idx + 3].toInt() and 0xFF) shl 24)
                    val f = Float.fromBits(bits)
                    if (fieldNum == 3 && f in 0.02f..0.12f) screenToLensM = f
                    if (fieldNum == 4 && f in 0.04f..0.09f) interLensM = f
                    idx += 4
                }
                else -> break
            }
        }

        if (vendor.isBlank() && model.isBlank() && screenToLensM == null && interLensM == null) {
            return null
        }
        val displayName = listOf(vendor, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Cardboard QR Viewer" }
        return ViewerProfile(
            id = "cb-${displayName.lowercase().replace(Regex("[^a-z0-9]+"), "-")}",
            name = displayName,
            interLensDistanceMm = ((interLensM ?: 0.063f) * 1000f).coerceIn(45f, 80f),
            screenToLensDistanceMm = ((screenToLensM ?: 0.042f) * 1000f).coerceIn(25f, 80f),
            calibrated = true,
        )
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int>? {
        var idx = start
        var shift = 0
        var result = 0L
        while (idx < bytes.size && shift < 64) {
            val b = bytes[idx++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to idx
            shift += 7
        }
        return null
    }
}

object ViewerProfilePersistence {
    fun serialize(profiles: List<ViewerProfile>): String {
        val arr = JSONArray()
        for (p in profiles) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("interLensDistanceMm", p.interLensDistanceMm.toDouble())
                    put("screenToLensDistanceMm", p.screenToLensDistanceMm.toDouble())
                    put("verticalFovDeg", p.verticalFovDeg.toDouble())
                    put("hasOpenFront", p.hasOpenFront)
                    put("cameraClearConfirmed", p.cameraClearConfirmed)
                    put("calibrated", p.calibrated)
                    put("cameraOffsetXMm", p.cameraOffsetXMm.toDouble())
                    put("cameraOffsetYMm", p.cameraOffsetYMm.toDouble())
                    put("cameraOffsetAssumedCenter", p.cameraOffsetAssumedCenter)
                },
            )
        }
        return arr.toString()
    }

    fun deserialize(jsonText: String): List<ViewerProfile> {
        if (jsonText.isBlank()) return emptyList()
        val arr = JSONArray(jsonText)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            ViewerProfile(
                id = o.optString("id", "profile-$i"),
                name = o.optString("name", "Viewer"),
                interLensDistanceMm = o.optDouble("interLensDistanceMm", 63.0).toFloat().coerceIn(45f, 80f),
                screenToLensDistanceMm = o.optDouble("screenToLensDistanceMm", 42.0).toFloat().coerceIn(25f, 80f),
                verticalFovDeg = o.optDouble("verticalFovDeg", 62.0).toFloat().coerceIn(45f, 100f),
                hasOpenFront = o.optBoolean("hasOpenFront", false),
                cameraClearConfirmed = o.optBoolean("cameraClearConfirmed", false),
                calibrated = o.optBoolean("calibrated", false),
                cameraOffsetXMm = o.optDouble("cameraOffsetXMm", 0.0).toFloat(),
                cameraOffsetYMm = o.optDouble("cameraOffsetYMm", 0.0).toFloat(),
                cameraOffsetAssumedCenter = o.optBoolean("cameraOffsetAssumedCenter", true),
            )
        }
    }
}
