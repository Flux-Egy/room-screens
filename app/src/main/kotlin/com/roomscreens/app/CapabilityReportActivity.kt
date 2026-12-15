package com.roomscreens.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.roomscreens.capability.CapabilityProber

/**
 * Live Capability Report screen (section 13.1) rendered in Modern Standard Arabic
 * (minimum 14sp body, 16sp buttons, 20sp title, widened containers).
 */
class CapabilityReportActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prober = CapabilityProber(this)
        val snapshot = prober.probe(
            gpuRenderer = intent.getStringExtra(EXTRA_GPU_RENDERER) ?: "غير معروف",
            glesVersion = intent.getStringExtra(EXTRA_GLES_VERSION) ?: "غير معروف",
            maxTextureSize = intent.getIntExtra(EXTRA_MAX_TEX_SIZE, 0),
            handDelegate = localizeDelegate(intent.getStringExtra(EXTRA_HAND_DELEGATE)),
            handAvgInferenceMs = intent.getFloatExtra(EXTRA_HAND_MS, -1f).takeIf { it >= 0f },
            foregroundServiceState = localizeFgs(intent.getStringExtra(EXTRA_FGS_STATE)),
            stereoEnabled = intent.getBooleanExtra(EXTRA_STEREO_ENABLED, false),
            viewerProfileName = intent.getStringExtra(EXTRA_VIEWER_PROFILE) ?: "ملف محايد غير معاير",
            viewerCalibrated = intent.getBooleanExtra(EXTRA_VIEWER_CALIBRATED, false),
            buildType = if (BuildConfig.BUILD_TYPE == "debug") "تصحيح" else "إصدار",
            versionName = BuildConfig.VERSION_NAME,
            gitCommitSha = BuildConfig.GIT_COMMIT_SHA,
            cameraLatencySummary = intent.getStringExtra("camera_latency_summary") ?: "unmeasured",
        )
        val reportText = snapshot.toArabicReport()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(0xFF141418.toInt())
            setPadding(dp(24), dp(18), dp(24), dp(18))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        val title = TextView(this).apply {
            text = getString(R.string.capability_report_title)
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 20f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val copyBtn = Button(this).apply {
            text = getString(R.string.copy_report_button)
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(dp(18), 0, dp(18), 0)
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("RoomScreensCapability", reportText))
                Toast.makeText(this@CapabilityReportActivity, R.string.copied_toast, Toast.LENGTH_SHORT).show()
            }
        }
        val closeBtn = Button(this).apply {
            text = getString(R.string.close_panel_button)
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_frosted_pill)
            setPadding(dp(18), 0, dp(18), 0)
            setOnClickListener { finish() }
        }
        val btnLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            setMargins(dp(8), 0, 0, 0)
        }
        header.addView(title)
        header.addView(copyBtn, btnLp)
        header.addView(closeBtn, btnLp)

        val body = TextView(this).apply {
            text = reportText
            setTextColor(0xFFE4ECF5.toInt())
            textSize = 14f
            setLineSpacing(dpF(4), 1.0f)
            setPadding(0, dp(8), 0, dp(16))
        }
        val scroll = ScrollView(this).apply {
            addView(body)
        }

        root.addView(header)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun localizeDelegate(raw: String?): String = when (raw) {
        null, "", "not_initialized", "disabled" -> "غير مفعل"
        "CPU" -> "المعالج المركزي"
        "GPU" -> "معالج الرسوميات"
        "missing_model" -> "ملف النموذج مفقود"
        "failed" -> "تعذر التشغيل"
        else -> raw
    }

    private fun localizeFgs(raw: String?): String = when {
        raw == null || raw == "stopped" -> "متوقفة"
        raw.startsWith("running") -> "تعمل لمشاركة الشاشة"
        else -> raw
    }

    companion object {
        const val EXTRA_GPU_RENDERER = "gpu_renderer"
        const val EXTRA_GLES_VERSION = "gles_version"
        const val EXTRA_MAX_TEX_SIZE = "max_tex_size"
        const val EXTRA_HAND_DELEGATE = "hand_delegate"
        const val EXTRA_HAND_MS = "hand_ms"
        const val EXTRA_FGS_STATE = "fgs_state"
        const val EXTRA_STEREO_ENABLED = "stereo_enabled"
        const val EXTRA_VIEWER_PROFILE = "viewer_profile"
        const val EXTRA_VIEWER_CALIBRATED = "viewer_calibrated"
    }
}
