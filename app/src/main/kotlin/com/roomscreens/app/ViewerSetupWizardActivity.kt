package com.roomscreens.app

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.roomscreens.spatial.CardboardProfileParser
import com.roomscreens.spatial.ViewerPolicy
import com.roomscreens.spatial.ViewerProfile
import com.roomscreens.spatial.ViewerProfilePersistence

/**
 * 6-Step Physical Viewer Setup Wizard (section 8.2, R-28a/b, GT-1, GT-14):
 *   1. Mount & physical fit checklist (with POCO F7 worked example)
 *   2. Bright Camera Cover Check ("camera clear" vs "camera blocked")
 *   3. Hand Reach Check (30-60 cm, honest unverified viewer notice)
 *   4. Lens Profile (Cardboard QR payload, manual IPD/lens distance, or neutral uncalibrated)
 *   5. Stereo Alignment & 12-word readability check (GT-14)
 *   6. Save named viewer profile
 */
class ViewerSetupWizardActivity : AppCompatActivity() {

    private var step = 1
    private var workingProfile = ViewerProfile.NEUTRAL_UNCALIBRATED
    private var lastCoverNote = ""

    private lateinit var stepTitle: TextView
    private lateinit var stepContainer: LinearLayout
    private lateinit var backBtn: Button
    private lateinit var nextBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(11, 18, 32))
            setPadding(24, 20, 24, 20)
        }

        stepTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 19f
            setPadding(0, 0, 0, 12)
        }
        root.addView(stepTitle)

        stepContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(this).apply { addView(stepContainer) }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 12, 0, 0)
        }
        backBtn = Button(this).apply {
            text = "Back"
            setOnClickListener {
                if (step > 1) {
                    step--
                    renderStep()
                } else {
                    finish()
                }
            }
        }
        nextBtn = Button(this).apply {
            text = "Next"
            setOnClickListener {
                if (step < 6) {
                    step++
                    renderStep()
                } else {
                    saveAndFinish()
                }
            }
        }
        footer.addView(backBtn)
        footer.addView(nextBtn)
        root.addView(footer)

        setContentView(root)
        renderStep()
    }

    private fun renderStep() {
        stepContainer.removeAllViews()
        // Boost screen brightness during Step 2 Camera Cover Check (section 8.2)
        val lp = window.attributes
        lp.screenBrightness = if (step == 2) 1.0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp

        backBtn.text = if (step == 1) "Cancel" else "Back"
        nextBtn.text = if (step == 6) "Save Profile" else "Next"

        when (step) {
            1 -> renderStep1Mount()
            2 -> renderStep2CameraCover()
            3 -> renderStep3HandReach()
            4 -> renderStep4LensProfile()
            5 -> renderStep5StereoCheck()
            6 -> renderStep6Save()
        }
    }

    private fun renderStep1Mount() {
        stepTitle.text = "Step 1 / 6 — Mount & Physical Fit Check"
        addBody(
            "Seat the phone in the viewer with the rear camera facing outward. A closed-front viewer blocks the rear camera completely; the app cannot detect a covered camera automatically.",
        )
        val nameInput = addInput("Viewer model name", workingProfile.name)
        val openFrontBox = CheckBox(this).apply {
            text = "Viewer has an open front window for the rear camera"
            setTextColor(Color.WHITE)
            isChecked = workingProfile.hasOpenFront
            setOnCheckedChangeListener { _, checked ->
                workingProfile = workingProfile.copy(hasOpenFront = checked)
            }
        }
        stepContainer.addView(openFrontBox)

        val diagInput = addInput("Phone diagonal (inches, e.g. 6.83)", "6.83")
        val slotInput = addInput("Viewer published max slot (inches, e.g. 7.0)", "7.0")
        val fitResult = TextView(this).apply {
            setTextColor(Color.rgb(144, 202, 249))
            textSize = 13f
            setPadding(0, 8, 0, 8)
        }
        val checkBtn = Button(this).apply {
            text = "Check Fit"
            setOnClickListener {
                val d = diagInput.text.toString().toFloatOrNull() ?: 6.83f
                val s = slotInput.text.toString().toFloatOrNull() ?: 7.0f
                workingProfile = workingProfile.copy(
                    name = nameInput.text.toString().ifBlank { "Custom Viewer" },
                    hasOpenFront = openFrontBox.isChecked,
                )
                fitResult.text = ViewerPolicy.checkPhysicalFit(d, s, openFrontBox.isChecked)
            }
        }
        stepContainer.addView(checkBtn)
        stepContainer.addView(fitResult)
        addBody(
            "Worked fit example (not a claimed tested device): a 6.83-inch (2772x1280, 215.7 g) phone with an offset rear camera sits at the large end of common viewer slots, so camera-edge clearance must be verified in Step 2.",
        )
    }

    private fun renderStep2CameraCover() {
        stepTitle.text = "Step 2 / 6 — Camera Cover Check (High Brightness)"
        addBody(
            "Look through the viewer or at the live camera feed for black bars, viewer plastic, or a phone strap across the edges. This app uses monoscopic passthrough from a single rear camera.",
        )
        val patternView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.YELLOW
                strokeWidth = 6f
                style = Paint.Style.STROKE
            }
            private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 30f
                textAlign = Paint.Align.CENTER
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.rgb(20, 40, 68))
                canvas.drawRect(12f, 12f, width - 12f, height - 12f, p)
                canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, p)
                canvas.drawLine(width / 2f, 0f, width / 2f, height.toFloat(), p)
                canvas.drawText("Inspect all 4 corners for viewer plastic / strap obstruction", width / 2f, height / 2f - 18f, t)
            }
        }
        stepContainer.addView(patternView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 220))

        val outcomeText = TextView(this).apply {
            setTextColor(Color.rgb(255, 224, 130))
            textSize = 13f
            text = lastCoverNote
            setPadding(0, 10, 0, 10)
        }
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(
            Button(this).apply {
                text = "Camera Clear"
                setOnClickListener {
                    val outcome = ViewerPolicy.evaluateCameraCover(cameraClear = true)
                    workingProfile = workingProfile.copy(cameraClearConfirmed = true, hasOpenFront = true)
                    lastCoverNote = outcome.explanation
                    outcomeText.text = outcome.explanation
                }
            },
        )
        btnRow.addView(
            Button(this).apply {
                text = "Camera Blocked"
                setOnClickListener {
                    val outcome = ViewerPolicy.evaluateCameraCover(cameraClear = false)
                    workingProfile = workingProfile.copy(cameraClearConfirmed = false)
                    lastCoverNote = outcome.explanation
                    outcomeText.text = outcome.explanation
                }
            },
        )
        stepContainer.addView(btnRow)
        stepContainer.addView(outcomeText)
    }

    private fun renderStep3HandReach() {
        stepTitle.text = "Step 3 / 6 — Hand Reach Check"
        addBody(
            "Hand tracking sees hands inside the rear camera's field of view at roughly 30 to 60 cm in normal room light.\n" +
                "Hold an open palm at arm's length, then pinch thumb and index, then point your index finger.\n\n" +
                "Important: hand tracking inside a worn stereo viewer is UNVERIFIED until gate GT-1 passes on your device model. If the camera was marked blocked in Step 2, hand input is disabled automatically.",
        )
        addBody("Camera clear confirmed: ${workingProfile.cameraClearConfirmed}")
    }

    private fun renderStep4LensProfile() {
        stepTitle.text = "Step 4 / 6 — Lens Profile (Cardboard QR or Manual)"
        addBody("Paste a Cardboard-compatible QR URL/payload, enter lens separation and screen-to-lens distance manually, or leave neutral (marked uncalibrated).")
        val qrInput = addInput("Cardboard QR URL or JSON payload (optional)", "")
        val ipdInput = addInput("Inter-lens separation IPD (mm)", workingProfile.interLensDistanceMm.toString())
        val stlInput = addInput("Screen-to-lens distance (mm)", workingProfile.screenToLensDistanceMm.toString())
        val camOffInput = addInput("Rear camera horizontal offset from screen center (mm, 0 if unknown)", workingProfile.cameraOffsetXMm.toString())
        val status = TextView(this).apply {
            setTextColor(Color.rgb(144, 202, 249))
            textSize = 13f
        }
        val parseBtn = Button(this).apply {
            text = "Apply QR / Manual Values"
            setOnClickListener {
                val rawQr = qrInput.text.toString().trim()
                if (rawQr.isNotEmpty()) {
                    val parsed = CardboardProfileParser.parseQrPayload(rawQr)
                    if (parsed != null) {
                        workingProfile = parsed.copy(
                            hasOpenFront = workingProfile.hasOpenFront,
                            cameraClearConfirmed = workingProfile.cameraClearConfirmed,
                        )
                        ipdInput.setText(workingProfile.interLensDistanceMm.toString())
                        stlInput.setText(workingProfile.screenToLensDistanceMm.toString())
                        status.text = "Imported Cardboard profile: ${workingProfile.name} (IPD ${workingProfile.interLensDistanceMm} mm, lens ${workingProfile.screenToLensDistanceMm} mm)."
                        return@setOnClickListener
                    } else {
                        status.text = "Could not parse QR payload; using manual values instead."
                    }
                }
                val ipd = (ipdInput.text.toString().toFloatOrNull() ?: 63f).coerceIn(45f, 80f)
                val stl = (stlInput.text.toString().toFloatOrNull() ?: 42f).coerceIn(25f, 80f)
                val camOff = camOffInput.text.toString().toFloatOrNull() ?: 0f
                workingProfile = workingProfile.copy(
                    interLensDistanceMm = ipd,
                    screenToLensDistanceMm = stl,
                    cameraOffsetXMm = camOff,
                    cameraOffsetAssumedCenter = camOff == 0f,
                    calibrated = true,
                )
                status.text = "Applied manual lens profile: IPD $ipd mm, screen-to-lens $stl mm, camera offset ${if (camOff == 0f) "assumed center" else "$camOff mm"}."
            }
        }
        stepContainer.addView(parseBtn)
        stepContainer.addView(status)
    }

    private fun renderStep5StereoCheck() {
        stepTitle.text = "Step 5 / 6 — Stereo Alignment & Readability (GT-14)"
        addBody("Adjust lens separation until the left and right crosshairs fuse comfortably into a single centered mark, then check readability of the 12-word line below:")
        val alignmentView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.CYAN
                strokeWidth = 4f
            }
            private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 24f
                textAlign = Paint.Align.CENTER
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.rgb(10, 14, 24))
                val mid = width / 2f
                canvas.drawLine(mid, 0f, mid, height.toFloat(), p)
                for (cx in listOf(width * 0.25f, width * 0.75f)) {
                    val cy = height * 0.42f
                    canvas.drawLine(cx - 40f, cy, cx + 40f, cy, p)
                    canvas.drawLine(cx, cy - 40f, cx, cy + 40f, p)
                    canvas.drawText("The quick brown fox jumps", cx, height * 0.76f, t)
                    canvas.drawText("over twelve clear floating room panels", cx, height * 0.92f, t)
                }
            }
        }
        stepContainer.addView(alignmentView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 220))

        val ipdReadout = TextView(this).apply {
            setTextColor(Color.WHITE)
            text = "Current IPD: ${workingProfile.interLensDistanceMm} mm"
            setPadding(0, 8, 0, 8)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = "IPD -1 mm"
            setOnClickListener {
                workingProfile = workingProfile.copy(
                    interLensDistanceMm = (workingProfile.interLensDistanceMm - 1f).coerceIn(45f, 80f),
                    calibrated = true,
                )
                ipdReadout.text = "Current IPD: ${workingProfile.interLensDistanceMm} mm"
            }
        })
        row.addView(Button(this).apply {
            text = "IPD +1 mm"
            setOnClickListener {
                workingProfile = workingProfile.copy(
                    interLensDistanceMm = (workingProfile.interLensDistanceMm + 1f).coerceIn(45f, 80f),
                    calibrated = true,
                )
                ipdReadout.text = "Current IPD: ${workingProfile.interLensDistanceMm} mm"
            }
        })
        stepContainer.addView(ipdReadout)
        stepContainer.addView(row)
    }

    private fun renderStep6Save() {
        stepTitle.text = "Step 6 / 6 — Save Named Viewer Profile"
        val finalName = addInput("Profile Name", workingProfile.name)
        finalName.setOnFocusChangeListener { _, _ ->
            workingProfile = workingProfile.copy(name = finalName.text.toString().ifBlank { "Saved Viewer" })
        }
        addBody(
            buildString {
                appendLine("Summary:")
                appendLine("• Name: ${workingProfile.name}")
                appendLine("• IPD: ${workingProfile.interLensDistanceMm} mm")
                appendLine("• Screen-to-lens: ${workingProfile.screenToLensDistanceMm} mm")
                appendLine("• Open front: ${workingProfile.hasOpenFront}")
                appendLine("• Camera clear confirmed: ${workingProfile.cameraClearConfirmed}")
                appendLine("• Calibrated: ${workingProfile.calibrated}")
                appendLine("• Passthrough type: Monoscopic (single rear camera)")
            },
        )
    }

    private fun saveAndFinish() {
        val prefs = getSharedPreferences(PREFS_VIEWER, MODE_PRIVATE)
        val existing = runCatching {
            ViewerProfilePersistence.deserialize(prefs.getString(KEY_PROFILES, "").orEmpty())
        }.getOrDefault(emptyList()).filterNot { it.id == workingProfile.id }
        val updated = existing + workingProfile
        prefs.edit()
            .putString(KEY_PROFILES, ViewerProfilePersistence.serialize(updated))
            .putString(KEY_ACTIVE_PROFILE, ViewerProfilePersistence.serialize(listOf(workingProfile)))
            .apply()

        Toast.makeText(this, "Saved viewer profile: ${workingProfile.name}", Toast.LENGTH_SHORT).show()
        setResult(
            RESULT_OK,
            Intent().putExtra(EXTRA_PROFILE_JSON, ViewerProfilePersistence.serialize(listOf(workingProfile))),
        )
        finish()
    }

    private fun addBody(text: String) {
        stepContainer.addView(
            TextView(this).apply {
                this.text = text
                setTextColor(Color.rgb(212, 228, 245))
                textSize = 13f
                setPadding(0, 6, 0, 10)
            },
        )
    }

    private fun addInput(hint: String, initial: String): EditText {
        val et = EditText(this).apply {
            this.hint = hint
            setText(initial)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(144, 164, 174))
            setBackgroundColor(Color.rgb(28, 42, 66))
            setPadding(16, 12, 16, 12)
        }
        stepContainer.addView(et)
        return et
    }

    companion object {
        const val PREFS_VIEWER = "room_screens_viewer_profiles"
        const val KEY_PROFILES = "profiles_json"
        const val KEY_ACTIVE_PROFILE = "active_profile_json"
        const val EXTRA_PROFILE_JSON = "extra_profile_json"
    }
}
