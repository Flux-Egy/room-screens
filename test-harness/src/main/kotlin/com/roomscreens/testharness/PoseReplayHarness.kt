package com.roomscreens.testharness

import com.roomscreens.spatial.DwellConfig
import com.roomscreens.spatial.DwellStateMachine
import com.roomscreens.spatial.HeadPose
import com.roomscreens.spatial.PanelContentType
import com.roomscreens.spatial.SceneGraph
import org.json.JSONObject

data class PoseFrame(
    val timestampMs: Long,
    val yawDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float,
    val synthesised: Boolean,
)

data class PoseReplaySummary(
    val framesProcessed: Int,
    val synthesisedInput: Boolean,
    val activations: List<Pair<Long, String>>,
    val cancellations: List<Pair<Long, String>>,
    val maxReturnYawErrorDeg: Float,
)

object PoseReplayHarness {

    fun parseJsonLines(jsonl: String): List<PoseFrame> {
        val frames = mutableListOf<PoseFrame>()
        for (raw in jsonl.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val obj = JSONObject(line)
            frames.add(
                PoseFrame(
                    timestampMs = obj.getLong("ts_ms"),
                    yawDeg = obj.getDouble("yaw_deg").toFloat(),
                    pitchDeg = obj.getDouble("pitch_deg").toFloat(),
                    rollDeg = obj.optDouble("roll_deg", 0.0).toFloat(),
                    synthesised = obj.optBoolean("synthesised", true),
                ),
            )
        }
        return frames
    }

    fun replay(
        frames: List<PoseFrame>,
        dwellDurationMs: Long = 1200L,
    ): PoseReplaySummary {
        val graph = SceneGraph()
        graph.addPanel("center-panel", "Center", PanelContentType.TEST_CARD, headPose = HeadPose(0f, 0f))
        val dwell = DwellStateMachine(DwellConfig(dwellDurationMs = dwellDurationMs, jitterGuardDeg = 0.3f))

        val activations = mutableListOf<Pair<Long, String>>()
        val cancellations = mutableListOf<Pair<Long, String>>()
        var maxReturnError = 0f

        for (frame in frames) {
            val pose = HeadPose(frame.yawDeg, frame.pitchDeg, frame.rollDeg, timestampMs = frame.timestampMs)
            val hit = graph.hitTestRay(pose.forwardRay())
            val snap = dwell.update(hit?.panelId, pose, frame.timestampMs)
            if (snap.activatedTargetId != null) {
                activations.add(frame.timestampMs to snap.activatedTargetId!!)
            }
            if (snap.cancelledTargetId != null) {
                cancellations.add(frame.timestampMs to snap.cancelledTargetId!!)
            }
            if (kotlin.math.abs(frame.yawDeg) < 0.01f && kotlin.math.abs(frame.pitchDeg) < 0.01f) {
                val rel = graph.debugRelativeAngleDeg("center-panel", pose)
                if (rel != null) {
                    val err = kotlin.math.abs(rel.first)
                    if (err > maxReturnError) maxReturnError = err
                }
            }
        }

        return PoseReplaySummary(
            framesProcessed = frames.size,
            synthesisedInput = frames.any { it.synthesised },
            activations = activations,
            cancellations = cancellations,
            maxReturnYawErrorDeg = maxReturnError,
        )
    }
}
