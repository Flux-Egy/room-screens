package com.roomscreens.app

import android.content.Context
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.roomscreens.inputhand.HandTrackerSettings
import com.roomscreens.spatial.HandGestureConfig
import com.roomscreens.spatial.HandPosture

/**
 * Hand tracking settings and reachability calibration helper in Modern Standard Arabic
 * (minimum 14sp body text, 16sp labels, widened container).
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
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(context.dp(24), context.dp(16), context.dp(24), context.dp(8))
        }

        val reachNote = TextView(context).apply {
            text = context.getString(R.string.hand_reach_notice)
            textSize = 14f
            setPadding(0, 0, 0, context.dp(12))
        }
        root.addView(reachNote)

        val enableBox = CheckBox(context).apply {
            text = context.getString(R.string.hand_enable_label)
            textSize = 16f
            isChecked = currentlyEnabled
        }
        val skeletonBox = CheckBox(context).apply {
            text = context.getString(R.string.hand_skeleton_label)
            textSize = 16f
            isChecked = showSkeleton
        }
        val gpuBox = CheckBox(context).apply {
            text = context.getString(R.string.hand_gpu_delegate_label)
            textSize = 16f
            isChecked = trackerSettings.preferGpuDelegate
        }
        root.addView(enableBox)
        root.addView(skeletonBox)
        root.addView(gpuBox)

        val confLabel = TextView(context).apply {
            text = "عتبة ثقة الكشف: ${(trackerSettings.minDetectionConfidence * 100).toInt()}٪"
            textSize = 16f
            setPadding(0, context.dp(12), 0, context.dp(4))
        }
        val confSeek = SeekBar(context).apply {
            max = 80
            progress = ((trackerSettings.minDetectionConfidence - 0.1f) * 100f).toInt().coerceIn(0, 80)
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        confLabel.text = "عتبة ثقة الكشف: ${p + 10}٪"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                    override fun onStopTrackingTouch(sb: SeekBar?) = Unit
                },
            )
        }
        root.addView(confLabel)
        root.addView(confSeek)

        val pinchLabel = TextView(context).apply {
            text = "نسبة مسافة القرص: ${"%.2f".format(gestureConfig.pinchRatioThreshold)}"
            textSize = 16f
            setPadding(0, context.dp(12), 0, context.dp(4))
        }
        val pinchSeek = SeekBar(context).apply {
            max = 40
            progress = ((gestureConfig.pinchRatioThreshold - 0.20f) * 100f).toInt().coerceIn(0, 40)
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        pinchLabel.text = "نسبة مسافة القرص: ${"%.2f".format(0.20f + p / 100f)}"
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
            .setPositiveButton("موافق") { _, _ ->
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
            .setNegativeButton("إلغاء", null)
            .show()
    }

    fun showCalibrationCheck(context: Context, currentPostureProvider: () -> HandPosture) {
        val seen = when (currentPostureProvider()) {
            HandPosture.NONE -> "لا توجد يد ظاهرة"
            HandPosture.OPEN_PALM -> "كف مفتوح"
            HandPosture.POINT -> "إشارة بالسبابة"
            HandPosture.PINCH -> "قرص بالإبهام والسبابة"
            HandPosture.NEUTRAL -> "وضعية يد أخرى"
        }
        val msg = buildString {
            appendLine(context.getString(R.string.hand_reach_notice))
            appendLine()
            appendLine("افتح كفك على مسافة ٣٠ إلى ٦٠ سم، ثم اقرص بالإبهام والسبابة، ثم أشر بالسبابة.")
            appendLine("القراءة الحالية للكاشف: $seen")
            appendLine("ملاحظة: إيماءات اليد داخل النظارة المجسّمة غير مُتحقق منها حتى يجتاز الاختبار الميداني على جهازك.")
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.hand_calibration_title)
            .setMessage(msg)
            .setPositiveButton("موافق", null)
            .show()
    }
}
