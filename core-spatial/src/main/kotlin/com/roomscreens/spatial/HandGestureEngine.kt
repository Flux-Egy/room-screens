package com.roomscreens.spatial

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

data class LandmarkPoint(val x: Float, val y: Float, val z: Float = 0f)

data class HandGestureConfig(
    val pinchRatioThreshold: Float = 0.35f,
    val pinchReleaseRatio: Float = 0.44f,
    val palmButtonAppearMs: Long = 180L,
    val palmToggleHoldMs: Long = 600L,
    val palmToggleCooldownMs: Long = 500L,
    val pointDwellMs: Long = 250L,
    val grabReleaseTimeoutMs: Long = 400L,
    val handLostFallbackMs: Long = 1500L,
    val maxHandLostChipsPerSession: Int = 3,
    val outOfFrameHintIntervalMs: Long = 60_000L,
)

enum class HandPosture {
    NONE,
    OPEN_PALM,
    POINT,
    PINCH,
    NEUTRAL,
}

enum class HandGrabMode {
    NONE,
    HANDLE_MOVE,
    CORNER_RESIZE,
}

data class HandInteractionTarget(
    val panelId: String? = null,
    val onHandleBar: Boolean = false,
    val onCornerBracket: Boolean = false,
    val toolbarControlId: String? = null,
    val launcherIconId: String? = null,
)

data class HandGestureFrameOutput(
    val posture: HandPosture = HandPosture.NONE,
    val handVisible: Boolean = false,
    val pointerX: Float = 0.5f,
    val pointerY: Float = 0.5f,
    val isPinching: Boolean = false,
    val handleTinted: Boolean = false,
    val grabMode: HandGrabMode = HandGrabMode.NONE,
    val grabbedPanelId: String? = null,
    val moveDeltaAzimuthDeg: Float = 0f,
    val moveDeltaElevationDeg: Float = 0f,
    val moveDeltaDistanceM: Float = 0f,
    val resizeDeltaWidthDeg: Float = 0f,
    val activatedToolbarControlId: String? = null,
    val palmButtonVisible: Boolean = false,
    val palmButtonX: Float = 0.5f,
    val palmButtonY: Float = 0.5f,
    val palmButtonToggledLauncher: Boolean = false,
    val openedLauncherIconId: String? = null,
    val fallBackToGaze: Boolean = false,
    val showHandLostChip: Boolean = false,
    val showOutOfFrameHint: Boolean = false,
)

/**
 * Pure-Kotlin single-hand gesture recogniser covering G-01 through G-06,
 * tracking-loss rules, anti-flicker palm toggle debounce, and point dwell (section 7.2, R-09 to R-15).
 */
class HandGestureEngine(
    var config: HandGestureConfig = HandGestureConfig(),
) {
    private var lastHandSeenMs: Long = Long.MIN_VALUE
    private var pinching: Boolean = false
    private var grabMode: HandGrabMode = HandGrabMode.NONE
    private var grabbedPanelId: String? = null
    private var prevPinchX: Float = 0.5f
    private var prevPinchY: Float = 0.5f
    private var prevHandScale: Float = 0.25f

    private var openPalmSinceMs: Long = Long.MIN_VALUE
    private var palmActivatedForCurrentHold: Boolean = false
    private var lastPalmToggleMs: Long = Long.MIN_VALUE

    private var pointedIconId: String? = null
    private var pointEnterMs: Long = Long.MIN_VALUE
    private var pointFiredForCurrentIcon: Boolean = false

    private var handLostChipCount: Int = 0
    private var handLostReportedForCurrentGap: Boolean = false
    private var lastOutOfFrameHintMs: Long = Long.MIN_VALUE

    fun reset() {
        lastHandSeenMs = Long.MIN_VALUE
        pinching = false
        grabMode = HandGrabMode.NONE
        grabbedPanelId = null
        openPalmSinceMs = Long.MIN_VALUE
        palmActivatedForCurrentHold = false
        pointedIconId = null
        pointEnterMs = Long.MIN_VALUE
        pointFiredForCurrentIcon = false
        handLostReportedForCurrentGap = false
    }

    fun update(
        landmarks: List<LandmarkPoint>?,
        nowMs: Long,
        target: HandInteractionTarget = HandInteractionTarget(),
    ): HandGestureFrameOutput {
        if (landmarks == null || landmarks.size < 21) {
            return handleMissingHand(nowMs)
        }

        lastHandSeenMs = nowMs
        handLostReportedForCurrentGap = false

        val wrist = landmarks[0]
        val thumbTip = landmarks[4]
        val indexTip = landmarks[8]
        val middleTip = landmarks[12]

        val handScale = dist2D(wrist, middleTip).coerceAtLeast(0.05f)
        val pinchRatio = dist2D(thumbTip, indexTip) / handScale

        val wasPinching = pinching
        pinching = if (wasPinching) {
            pinchRatio <= config.pinchReleaseRatio
        } else {
            pinchRatio <= config.pinchRatioThreshold
        }

        val indexExt = isFingerExtended(landmarks, tip = 8, pip = 6, mcp = 5)
        val middleExt = isFingerExtended(landmarks, tip = 12, pip = 10, mcp = 9)
        val ringExt = isFingerExtended(landmarks, tip = 16, pip = 14, mcp = 13)
        val pinkyExt = isFingerExtended(landmarks, tip = 20, pip = 18, mcp = 17)
        val thumbExt = dist2D(thumbTip, landmarks[5]) > handScale * 0.28f

        val fingertipsSpread =
            dist2D(landmarks[8], landmarks[12]) > handScale * 0.12f &&
                dist2D(landmarks[12], landmarks[16]) > handScale * 0.10f

        val isOpenPalm = !pinching && thumbExt && indexExt && middleExt && ringExt && pinkyExt && fingertipsSpread
        val isPoint = !pinching && indexExt && !middleExt && !ringExt && !pinkyExt

        val posture = when {
            pinching -> HandPosture.PINCH
            isOpenPalm -> HandPosture.OPEN_PALM
            isPoint -> HandPosture.POINT
            else -> HandPosture.NEUTRAL
        }

        val pointerX = if (pinching) (thumbTip.x + indexTip.x) * 0.5f else indexTip.x
        val pointerY = if (pinching) (thumbTip.y + indexTip.y) * 0.5f else indexTip.y

        // Out-of-frame hint (section 17: once per minute)
        val nearEdge = wrist.x < 0.06f || wrist.x > 0.94f || wrist.y < 0.06f || wrist.y > 0.94f
        val showOutHint = if (nearEdge && (lastOutOfFrameHintMs == Long.MIN_VALUE || (nowMs - lastOutOfFrameHintMs) >= config.outOfFrameHintIntervalMs)) {
            lastOutOfFrameHintMs = nowMs
            true
        } else {
            false
        }

        // G-01 / G-02 / G-05 / G-06: Pinch interactions
        var moveAz = 0f
        var moveEl = 0f
        var moveDist = 0f
        var resizeW = 0f
        var activatedToolbar: String? = null

        if (pinching && !wasPinching) {
            prevPinchX = pointerX
            prevPinchY = pointerY
            prevHandScale = handScale
            when {
                target.toolbarControlId != null -> {
                    activatedToolbar = target.toolbarControlId
                    grabMode = HandGrabMode.NONE
                    grabbedPanelId = null
                }
                target.onCornerBracket && target.panelId != null -> {
                    grabMode = HandGrabMode.CORNER_RESIZE
                    grabbedPanelId = target.panelId
                }
                target.onHandleBar && target.panelId != null -> {
                    grabMode = HandGrabMode.HANDLE_MOVE
                    grabbedPanelId = target.panelId
                }
                else -> {
                    grabMode = HandGrabMode.NONE
                    grabbedPanelId = null
                }
            }
        } else if (pinching && wasPinching) {
            val dx = pointerX - prevPinchX
            val dy = pointerY - prevPinchY
            val dScale = handScale - prevHandScale
            if (grabMode == HandGrabMode.HANDLE_MOVE) {
                moveAz = dx * 90f
                moveEl = -dy * 65f
                // Coarse, damped monocular depth step (section 7.2)
                moveDist = if (abs(dScale) > 0.03f) (-dScale * 1.5f).coerceIn(-0.15f, 0.15f) else 0f
            } else if (grabMode == HandGrabMode.CORNER_RESIZE) {
                // Outward drag (right/down) grows panel, inward shrinks
                resizeW = (dx + dy * 0.5f) * 140f
            }
            prevPinchX = pointerX
            prevPinchY = pointerY
            prevHandScale = handScale
        } else {
            grabMode = HandGrabMode.NONE
            grabbedPanelId = null
        }

        // G-03: Open palm button + anti-flicker debounce (500 ms cooldown, 600 ms explicit steady hold; never self-toggles)
        var palmVisible = false
        var palmToggled = false
        if (isOpenPalm) {
            if (openPalmSinceMs == Long.MIN_VALUE) {
                openPalmSinceMs = nowMs
                palmActivatedForCurrentHold = false
            }
            val holdMs = nowMs - openPalmSinceMs
            palmVisible = holdMs >= config.palmButtonAppearMs
            val cooldownClear = lastPalmToggleMs == Long.MIN_VALUE || (nowMs - lastPalmToggleMs) >= config.palmToggleCooldownMs
            if (!palmActivatedForCurrentHold && cooldownClear && holdMs >= config.palmToggleHoldMs) {
                palmActivatedForCurrentHold = true
                lastPalmToggleMs = nowMs
                palmToggled = true
            }
        } else {
            openPalmSinceMs = Long.MIN_VALUE
            palmActivatedForCurrentHold = false
        }

        // G-04: Point at launcher icon with 250 ms dwell & strict single-icon isolation
        var openedIcon: String? = null
        if (isPoint && target.launcherIconId != null) {
            if (pointedIconId != target.launcherIconId) {
                pointedIconId = target.launcherIconId
                pointEnterMs = nowMs
                pointFiredForCurrentIcon = false
            } else if (!pointFiredForCurrentIcon && (nowMs - pointEnterMs) >= config.pointDwellMs) {
                pointFiredForCurrentIcon = true
                openedIcon = target.launcherIconId
            }
        } else {
            pointedIconId = null
            pointEnterMs = Long.MIN_VALUE
            pointFiredForCurrentIcon = false
        }

        return HandGestureFrameOutput(
            posture = posture,
            handVisible = true,
            pointerX = pointerX.coerceIn(0f, 1f),
            pointerY = pointerY.coerceIn(0f, 1f),
            isPinching = pinching,
            handleTinted = grabMode == HandGrabMode.HANDLE_MOVE,
            grabMode = grabMode,
            grabbedPanelId = grabbedPanelId,
            moveDeltaAzimuthDeg = moveAz,
            moveDeltaElevationDeg = moveEl,
            moveDeltaDistanceM = moveDist,
            resizeDeltaWidthDeg = resizeW,
            activatedToolbarControlId = activatedToolbar,
            palmButtonVisible = palmVisible,
            palmButtonX = (wrist.x + 0.08f).coerceIn(0.05f, 0.95f),
            palmButtonY = (wrist.y - 0.05f).coerceIn(0.05f, 0.95f),
            palmButtonToggledLauncher = palmToggled,
            openedLauncherIconId = openedIcon,
            fallBackToGaze = false,
            showHandLostChip = false,
            showOutOfFrameHint = showOutHint,
        )
    }

    private fun handleMissingHand(nowMs: Long): HandGestureFrameOutput {
        val elapsed = if (lastHandSeenMs == Long.MIN_VALUE) Long.MAX_VALUE else (nowMs - lastHandSeenMs)
        if (elapsed >= config.grabReleaseTimeoutMs) {
            pinching = false
            grabMode = HandGrabMode.NONE
            grabbedPanelId = null
        }
        openPalmSinceMs = Long.MIN_VALUE
        palmActivatedForCurrentHold = false
        pointedIconId = null
        pointEnterMs = Long.MIN_VALUE
        pointFiredForCurrentIcon = false

        val fallBack = elapsed >= config.handLostFallbackMs
        var showChip = false
        if (fallBack && lastHandSeenMs != Long.MIN_VALUE && !handLostReportedForCurrentGap) {
            handLostReportedForCurrentGap = true
            if (handLostChipCount < config.maxHandLostChipsPerSession) {
                handLostChipCount++
                showChip = true
            }
        }
        return HandGestureFrameOutput(
            posture = HandPosture.NONE,
            handVisible = false,
            grabMode = grabMode,
            grabbedPanelId = grabbedPanelId,
            fallBackToGaze = fallBack,
            showHandLostChip = showChip,
        )
    }

    private fun isFingerExtended(lm: List<LandmarkPoint>, tip: Int, pip: Int, mcp: Int): Boolean {
        val wrist = lm[0]
        val dTip = dist2D(wrist, lm[tip])
        val dPip = dist2D(wrist, lm[pip])
        val dMcp = dist2D(wrist, lm[mcp])
        return dTip > dPip * 1.06f && dPip > dMcp * 1.02f
    }

    private fun dist2D(a: LandmarkPoint, b: LandmarkPoint): Float =
        hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    companion object {
        fun dist3D(a: LandmarkPoint, b: LandmarkPoint): Float {
            val dx = a.x - b.x
            val dy = a.y - b.y
            val dz = a.z - b.z
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
    }
}
