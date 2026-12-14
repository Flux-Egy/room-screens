package com.roomscreens.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.roomscreens.capability.CapabilityProber

/**
 * Live Capability Report screen (section 13.1).
 * Every row comes from a live device probe; never reports "supported" without probing.
 */
class CapabilityReportActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prober = CapabilityProber(this)
        val snapshot = prober.probe(
            gpuRenderer = intent.getStringExtra(EXTRA_GPU_RENDERER) ?: "unknown",
            glesVersion = intent.getStringExtra(EXTRA_GLES_VERSION) ?: "unknown",
            maxTextureSize = intent.getIntExtra(EXTRA_MAX_TEX_SIZE, 0),
            handDelegate = intent.getStringExtra(EXTRA_HAND_DELEGATE) ?: "not_initialized",
            handAvgInferenceMs = intent.getFloatExtra(EXTRA_HAND_MS, -1f).takeIf { it >= 0f },
            foregroundServiceState = intent.getStringExtra(EXTRA_FGS_STATE) ?: "stopped",
            stereoEnabled = intent.getBooleanExtra(EXTRA_STEREO_ENABLED, false),
            viewerProfileName = intent.getStringExtra(EXTRA_VIEWER_PROFILE) ?: "Neutral (uncalibrated)",
            viewerCalibrated = intent.getBooleanExtra(EXTRA_VIEWER_CALIBRATED, false),
            buildType = BuildConfig.BUILD_TYPE,
            versionName = BuildConfig.VERSION_NAME,
            gitCommitSha = BuildConfig.GIT_COMMIT_SHA,
        )
        val reportText = snapshot.toPlainTextReport()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF141418.toInt())
            setPadding(24, 24, 24, 24)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val title = TextView(this).apply {
            text = getString(R.string.capability_report_title)
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 20f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val copyBtn = Button(this).apply {
            text = getString(R.string.copy_report_button)
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("RoomScreensCapability", reportText))
                Toast.makeText(this@CapabilityReportActivity, R.string.copied_toast, Toast.LENGTH_SHORT).show()
            }
        }
        val closeBtn = Button(this).apply {
            text = getString(R.string.close_panel_button)
            setOnClickListener { finish() }
        }
        header.addView(title)
        header.addView(copyBtn)
        header.addView(closeBtn)

        val body = TextView(this).apply {
            text = reportText
            setTextColor(0xFFD8E6F5.toInt())
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(0, 16, 0, 16)
        }
        val scroll = ScrollView(this).apply {
            addView(body)
        }

        root.addView(header)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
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
