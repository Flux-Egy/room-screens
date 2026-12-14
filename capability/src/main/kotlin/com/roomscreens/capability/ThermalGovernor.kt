package com.roomscreens.capability

/**
 * Thermal degrade ladder (section 14.3, R-38).
 * Order of degradation:
 *   NONE -> HAND_15HZ -> CAM_540P -> TEX_075 -> HAND_10HZ -> PAUSE_BG_PANELS -> WARN_HOT -> SEVERE_STOP_HAND
 */
enum class ThermalStep(
    val handHz: Int,
    val cameraWidth: Int,
    val cameraHeight: Int,
    val panelTextureScale: Float,
    val pauseBackgroundVideoPanels: Boolean,
    val warnUserHot: Boolean,
    val stopHandTracking: Boolean,
) {
    NONE(30, 1280, 720, 1.0f, false, false, false),
    HAND_15HZ(15, 1280, 720, 1.0f, false, false, false),
    CAM_540P(15, 960, 540, 1.0f, false, false, false),
    TEX_075(15, 960, 540, 0.75f, false, false, false),
    HAND_10HZ(10, 960, 540, 0.75f, false, false, false),
    PAUSE_BG_PANELS(10, 960, 540, 0.75f, true, false, false),
    WARN_HOT(10, 640, 480, 0.75f, true, true, false),
    SEVERE_STOP_HAND(0, 640, 480, 0.75f, true, true, true),
}

/**
 * Maps Android PowerManager thermal status ints cleanly without Android SDK coupling in unit tests.
 */
enum class ThermalLevel(val androidCode: Int) {
    NONE(0),
    LIGHT(1),
    MODERATE(2),
    SEVERE(3),
    CRITICAL(4),
    EMERGENCY(5),
    SHUTDOWN(6),
    UNKNOWN(-1),
    ;

    companion object {
        fun fromAndroidCode(code: Int): ThermalLevel =
            entries.firstOrNull { it.androidCode == code } ?: UNKNOWN
    }
}

data class ThermalTraceEntry(
    val timestampMs: Long,
    val thermalLevel: ThermalLevel,
    val frameTimeMs: Float,
    val step: ThermalStep,
    val reason: String,
)

class ThermalGovernor(
    private val targetFrameBudgetMs: Float = 16.7f,
    private val stereoFloorBudgetMs: Float = 22.2f,
) {
    var currentStep: ThermalStep = ThermalStep.NONE
        private set
    private val trace = mutableListOf<ThermalTraceEntry>()

    fun history(): List<ThermalTraceEntry> = trace.toList()

    fun clearHistory() {
        trace.clear()
    }

    fun userReenableHandTracking(nowMs: Long, thermalLevel: ThermalLevel): ThermalStep {
        if (thermalLevel.androidCode < ThermalLevel.CRITICAL.androidCode && currentStep == ThermalStep.SEVERE_STOP_HAND) {
            transition(ThermalStep.WARN_HOT, thermalLevel, 0f, nowMs, "User manually re-enabled hand tracking")
        }
        return currentStep
    }

    fun evaluate(
        thermalLevel: ThermalLevel,
        p95FrameTimeMs: Float,
        stereoActive: Boolean,
        nowMs: Long,
    ): ThermalStep {
        val budget = if (stereoActive) stereoFloorBudgetMs else targetFrameBudgetMs
        val next = when {
            thermalLevel.androidCode >= ThermalLevel.SEVERE.androidCode -> ThermalStep.SEVERE_STOP_HAND
            thermalLevel == ThermalLevel.MODERATE -> {
                if (currentStep.ordinal < ThermalStep.WARN_HOT.ordinal) {
                    ThermalStep.entries[(currentStep.ordinal + 1).coerceAtMost(ThermalStep.WARN_HOT.ordinal)]
                } else {
                    ThermalStep.WARN_HOT
                }
            }
            thermalLevel == ThermalLevel.LIGHT || p95FrameTimeMs > budget * 1.25f -> {
                val capped = (currentStep.ordinal + 1).coerceAtMost(ThermalStep.PAUSE_BG_PANELS.ordinal)
                ThermalStep.entries[capped]
            }
            thermalLevel == ThermalLevel.NONE && p95FrameTimeMs <= budget -> {
                val recovered = (currentStep.ordinal - 1).coerceAtLeast(ThermalStep.NONE.ordinal)
                ThermalStep.entries[recovered]
            }
            else -> currentStep
        }

        if (next != currentStep) {
            val reason = when (next) {
                ThermalStep.SEVERE_STOP_HAND -> "Device thermal status is SEVERE: hand tracking paused to cool down."
                ThermalStep.WARN_HOT -> "Device is warm: consider turning off hand tracking."
                else -> "Thermal=${thermalLevel.name}, p95=${"%.1f".format(p95FrameTimeMs)}ms -> ${next.name}"
            }
            transition(next, thermalLevel, p95FrameTimeMs, nowMs, reason)
        }
        return currentStep
    }

    private fun transition(
        next: ThermalStep,
        level: ThermalLevel,
        frameMs: Float,
        nowMs: Long,
        reason: String,
    ) {
        currentStep = next
        trace.add(ThermalTraceEntry(nowMs, level, frameMs, next, reason))
    }
}
