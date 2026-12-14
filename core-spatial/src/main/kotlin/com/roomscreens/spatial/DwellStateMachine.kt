package com.roomscreens.spatial

data class DwellConfig(
    val dwellDurationMs: Long = 1200L,
    val jitterGuardDeg: Float = 0.3f,
) {
    init {
        require(dwellDurationMs in 600L..3000L) { "dwellDurationMs must be within 600..3000 ms" }
        require(jitterGuardDeg >= 0f) { "jitterGuardDeg must be non-negative" }
    }
}

data class DwellSnapshot(
    val highlightedTargetId: String? = null,
    val progress: Float = 0f,
    val activatedTargetId: String? = null,
    val cancelledTargetId: String? = null,
)

class DwellStateMachine(
    var config: DwellConfig = DwellConfig(),
) {
    private var currentTargetId: String? = null
    private var enterTimestampMs: Long = 0L
    private var anchorPose: HeadPose? = null
    private var firedForCurrentStay: Boolean = false

    fun update(
        targetId: String?,
        headPose: HeadPose,
        nowMs: Long,
    ): DwellSnapshot {
        val activeId = currentTargetId
        val effectiveTargetId = if (targetId == null && activeId != null && anchorPose != null) {
            val angularDrift = headPose.angleToDeg(anchorPose!!)
            if (angularDrift <= config.jitterGuardDeg) activeId else null
        } else {
            targetId
        }

        if (effectiveTargetId == null) {
            val cancelled = if (activeId != null && !firedForCurrentStay) activeId else null
            reset()
            return DwellSnapshot(null, 0f, null, cancelled)
        }

        if (effectiveTargetId != activeId) {
            val cancelled = if (activeId != null && !firedForCurrentStay) activeId else null
            currentTargetId = effectiveTargetId
            enterTimestampMs = nowMs
            anchorPose = headPose
            firedForCurrentStay = false
            return DwellSnapshot(effectiveTargetId, 0f, null, cancelled)
        }

        if (targetId == effectiveTargetId) {
            anchorPose = headPose
        }

        if (firedForCurrentStay) {
            return DwellSnapshot(effectiveTargetId, 1f, null, null)
        }

        val elapsed = (nowMs - enterTimestampMs).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / config.dwellDurationMs.toFloat()).coerceIn(0f, 1f)
        return if (elapsed >= config.dwellDurationMs) {
            firedForCurrentStay = true
            DwellSnapshot(effectiveTargetId, 1f, effectiveTargetId, null)
        } else {
            DwellSnapshot(effectiveTargetId, progress, null, null)
        }
    }

    fun reset() {
        currentTargetId = null
        enterTimestampMs = 0L
        anchorPose = null
        firedForCurrentStay = false
    }
}
