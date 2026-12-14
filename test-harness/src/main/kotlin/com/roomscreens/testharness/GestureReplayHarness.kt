package com.roomscreens.testharness

import com.roomscreens.spatial.HandGestureConfig
import com.roomscreens.spatial.HandGestureEngine
import com.roomscreens.spatial.HandInteractionTarget
import com.roomscreens.spatial.LandmarkPoint
import org.json.JSONObject

data class GestureFrame(
    val timestampMs: Long,
    val synthesised: Boolean,
    val landmarks: List<LandmarkPoint>?,
    val target: HandInteractionTarget,
)

data class GestureReplayResult(
    val frames: Int,
    val synthesisedInput: Boolean,
    val pinchFrames: Int,
    val handleTintedFrames: Int,
    val totalMoveAzimuthDeg: Float,
    val totalResizeWidthDeg: Float,
    val palmVisibleFrames: Int,
    val palmToggleCount: Int,
    val openedIcons: List<String>,
)

object GestureReplayHarness {

    fun parseJsonLines(jsonl: String): List<GestureFrame> {
        val out = mutableListOf<GestureFrame>()
        for (raw in jsonl.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val o = JSONObject(line)
            val lmArr = o.optJSONArray("landmarks")
            val pts = if (lmArr != null) {
                List(lmArr.length()) { i ->
                    val p = lmArr.getJSONArray(i)
                    LandmarkPoint(
                        p.getDouble(0).toFloat(),
                        p.getDouble(1).toFloat(),
                        p.optDouble(2, 0.0).toFloat(),
                    )
                }
            } else {
                null
            }
            val tObj = o.optJSONObject("target")
            val target = HandInteractionTarget(
                panelId = tObj?.optString("panel_id")?.takeIf { it.isNotEmpty() },
                onHandleBar = tObj?.optBoolean("on_handle_bar", false) ?: false,
                onCornerBracket = tObj?.optBoolean("on_corner_bracket", false) ?: false,
                toolbarControlId = tObj?.optString("toolbar_control_id")?.takeIf { it.isNotEmpty() },
                launcherIconId = tObj?.optString("launcher_icon_id")?.takeIf { it.isNotEmpty() && it != "null" },
            )
            out.add(
                GestureFrame(
                    timestampMs = o.getLong("ts_ms"),
                    synthesised = o.optBoolean("synthesised", true),
                    landmarks = pts,
                    target = target,
                ),
            )
        }
        return out
    }

    fun replay(frames: List<GestureFrame>, config: HandGestureConfig = HandGestureConfig()): GestureReplayResult {
        val engine = HandGestureEngine(config)
        var pinchFrames = 0
        var tintedFrames = 0
        var totalAz = 0f
        var totalResize = 0f
        var palmVisible = 0
        var palmToggles = 0
        val opened = mutableListOf<String>()

        for (f in frames) {
            val res = engine.update(f.landmarks, f.timestampMs, f.target)
            if (res.isPinching) pinchFrames++
            if (res.handleTinted) tintedFrames++
            totalAz += res.moveDeltaAzimuthDeg
            totalResize += res.resizeDeltaWidthDeg
            if (res.palmButtonVisible) palmVisible++
            if (res.palmButtonToggledLauncher) palmToggles++
            if (res.openedLauncherIconId != null) opened.add(res.openedLauncherIconId!!)
        }

        return GestureReplayResult(
            frames = frames.size,
            synthesisedInput = frames.any { it.synthesised },
            pinchFrames = pinchFrames,
            handleTintedFrames = tintedFrames,
            totalMoveAzimuthDeg = totalAz,
            totalResizeWidthDeg = totalResize,
            palmVisibleFrames = palmVisible,
            palmToggleCount = palmToggles,
            openedIcons = opened,
        )
    }
}
