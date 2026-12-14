package com.roomscreens.app

import android.content.Context
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.roomscreens.inputhand.HandTrackerSettings
import com.roomscreens.spatial.HandGestureConfig
import com.roomscreens.spatial.HandPosture

/**
 * Hand tracking settings and reachability calibration helper (section 7.2, R-16).
 */
object HandSettingsDialog {

    fun show(
        context: Context,
        currentlyEnabled: Boolean,
        showSkeleton: Boolean,
        trackerSettings: HandTrackerSettings,
        gestureConfig: HandGestureConfig,
        currentPostureProvider: () -> HandPosture,
        onApply: (
            enabled: Boolean,
            showSkeleton: Boolean,
            newSettings: HandTrackerSettings,
            newConfig: HandGestureConfig,
        ) -> Unit,
    ) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }

        val reachNote = TextView(context).apply {
            text = context.getString(R.string.hand_reach_notice)
            textSize = 12f
        }
        root.addView(reachNote)

        val enableBox = CheckBox(context).apply {
            text = context.getString(R.string.hand_enable_label)
            isChecked = currentlyEnabled
        }
        val skeletonBox = CheckBox(context).apply {
            text = context.getString(R.string.hand_skeleton_label)
            isChecked = showSkeleton
        }
        val gpuBox = CheckBox(context).apply {
            text = context.getString(R.string.hand_gpu_delegate_label)
            isChecked = trackerSettings.preferGpuDelegate
        }
        root.addView(enableBox)
        root.addView(skeletonBox)
        root.addView(gpuBox)

        val confLabel = TextView(context).apply {
            text = "Detection confidence: ${(trackerSettings.minDetectionConfidence * 100).toInt()}%"
        }
        val confSeek = SeekBar(context).apply {
            max = 80
            progress = ((trackerSettings.minDetectionConfidence - 0.1f) * 100f).toInt().coerceIn(0, 80)
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        confLabel.text = "Detection confidence: ${p + 10}%"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                    override fun onStopTrackingTouch(sb: SeekBar?) = Unit
                },
            )
        }
        root.addView(confLabel)
        root.addView(confSeek)

        val pinchLabel = TextView(context).apply {
            text = "Pinch threshold ratio: ${"%.2f".format(gestureConfig.pinchRatioThreshold)}"
        }
        val pinchSeek = SeekBar(context).apply {
            max = 40
            progress = ((gestureConfig.pinchRatioThreshold - 0.20f) * 100f).toInt().coerceIn(0, 40)
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        pinchLabel.text = "Pinch threshold ratio: ${"%.2f".format(0.20f + p / 100f)}"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                    override fun onStopTrackingTouch(sb: SeekBar?) = Unit
                },
            )
        }
        root.addView(pinchLabel)
        root.addView(pinchSeek)

        AlertDialog.Builder(context)
            .setTitle(R.string.hand_settings_title)
            .setView(root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val conf = (0.10f + confSeek.progress / 100f).coerceIn(0.1f, 0.9f)
                val pinch = (0.20f + pinchSeek.progress / 100f).coerceIn(0.2f, 0.6f)
                onApply(
                    enableBox.isChecked,
                    skeletonBox.isChecked,
                    trackerSettings.copy(
                        minDetectionConfidence = conf,
                        minPresenceConfidence = conf,
                        minTrackingConfidence = conf,
                        preferGpuDelegate = gpuBox.isChecked,
                    ),
                    gestureConfig.copy(
                        pinchRatioThreshold = pinch,
                        pinchReleaseRatio = (pinch * 1.25f).coerceAtMost(0.75f),
                    ),
                )
            }
            .setNeutralButton(R.string.hand_calibration_button) { _, _ ->
                showCalibrationCheck(context, currentPostureProvider)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showCalibrationCheck(context: Context, currentPostureProvider: () -> HandPosture) {
        val seen = currentPostureProvider()
        val msg = buildString {
            appendLine(context.getString(R.string.hand_reach_notice))
            appendLine()
            appendLine("Hold an open hand at arm's length (30–60 cm), then pinch thumb & index, then point index.")
            appendLine("Current detector reading: ${seen.name}")
            appendLine("Note: single-view hand gestures are unverified inside a worn VR viewer until gate GT-1 passes on your device.")
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.hand_calibration_title)
            .setMessage(msg)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
