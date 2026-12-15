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
 * 6-Step Physical Viewer Setup Wizard in Modern Standard Arabic:
 *   minimum 14sp body, 16sp labels/buttons, 20sp step heading, RTL layout, generous dp padding.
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
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.rgb(20, 20, 24))
            setPadding(dp(24), dp(18), dp(24), dp(18))
        }

        stepTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(0, 0, 0, dp(12))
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
            setPadding(0, dp(12), 0, 0)
        }
        backBtn = makeButton("إلغاء") {
            if (step > 1) {
                step--
                renderStep()
            } else {
                finish()
            }
        }
        nextBtn = makeButton("التالي") {
            if (step < 6) {
                step++
                renderStep()
            } else {
                saveAndFinish()
            }
        }
        val btnLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            setMargins(dp(8), 0, dp(8), 0)
        }
        footer.addView(backBtn, btnLp)
        footer.addView(nextBtn, btnLp)
        root.addView(footer)

        setContentView(root)
        renderStep()
    }

    private fun renderStep() {
        stepContainer.removeAllViews()
        val lp = window.attributes
        lp.screenBrightness = if (step == 2) 1.0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp

        backBtn.text = if (step == 1) "إلغاء" else "السابق"
        nextBtn.text = if (step == 6) "حفظ الملف" else "التالي"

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
        stepTitle.text = "الخطوة ١ من ٦ — تثبيت الهاتف وفحص الملاءمة"
        addBody(
            "ثبّت الهاتف داخل النظارة مع توجيه الكاميرا الخلفية للخارج. النظارة ذات الواجهة المغلقة تحجب الكاميرا كلياً، ولا يستطيع التطبيق اكتشاف الحجب تلقائياً.",
        )
        val nameInput = addInput("اسم طراز النظارة", "نظارة قياسية")
        val openFrontBox = CheckBox(this).apply {
            text = "النظارة تحتوي على فتحة أمامية للكاميرا الخلفية"
            textSize = 15f
            setTextColor(Color.WHITE)
            isChecked = workingProfile.hasOpenFront
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnCheckedChangeListener { _, checked ->
                workingProfile = workingProfile.copy(hasOpenFront = checked)
            }
        }
        stepContainer.addView(openFrontBox)

        val diagInput = addInput("قطر شاشة الهاتف بالبوصة (مثال: 6.83)", "6.83")
        val slotInput = addInput("أقصى مقاس لحامل النظارة بالبوصة (مثال: 7.0)", "7.0")
        val fitResult = TextView(this).apply {
            setTextColor(Color.rgb(144, 202, 249))
            textSize = 14f
            setPadding(0, dp(4), 0, dp(4))
        }
        val checkBtn = makeButton("فحص الملاءمة") {
            val d = diagInput.text.toString().toFloatOrNull() ?: 6.83f
            val s = slotInput.text.toString().toFloatOrNull() ?: 7.0f
            workingProfile = workingProfile.copy(
                name = nameInput.text.toString().ifBlank { "نظارة مخصصة" },
                hasOpenFront = openFrontBox.isChecked,
            )
            fitResult.text = if (!openFrontBox.isChecked) {
                "الواجهة الأمامية مغلقة: الكاميرا الخلفية محجوبة، لذلك يتوقف تتبع اليد ويتم استخدام بيئة بديلة."
            } else if (d > s) {
                "الهاتف ($d بوصة) أكبر من سعة حامل النظارة المعلنة ($s بوصة)."
            } else {
                "المقاس ملائم نظرياً، ويجب تأكيد خلوّ الكاميرا من العوائق في الخطوة الثانية."
            }
            ViewerPolicy.checkPhysicalFit(d, s, openFrontBox.isChecked)
        }
        checkBtn.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(42),
        )
        stepContainer.addView(checkBtn)
        stepContainer.addView(fitResult)
        addBody(
            "مثال عملي للملاءمة: هاتف بشاشة ٦٫٨٣ بوصة وكاميرا خلفية جانبية يقع عند الحد الكبير لمعظم حوامل النظارات، لذا يجب فحص حافة الكاميرا في الخطوة التالية.",
        )
    }

    private fun renderStep2CameraCover() {
        stepTitle.text = "الخطوة ٢ من ٦ — فحص عوائق الكاميرا (سطوع عالٍ)"
        addBody(
            "انظر عبر النظارة أو إلى صورة الكاميرا المباشرة للتأكد من عدم وجود أشرطة سوداء أو أجزاء من إطار النظارة أمام العدسة. يعتمد هذا العرض على كاميرا خلفية واحدة فقط.",
        )
        val patternView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.YELLOW
                strokeWidth = dpF(2)
                style = Paint.Style.STROKE
            }
            private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = dpF(16)
                textAlign = Paint.Align.CENTER
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.rgb(28, 28, 32))
                canvas.drawRect(8f, 8f, width - 8f, height - 8f, p)
                canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, p)
                canvas.drawLine(width / 2f, 0f, width / 2f, height.toFloat(), p)
                canvas.drawText("تأكد من خلو الزوايا الأربع من أي عائق أمام العدسة", width / 2f, height / 2f - dpF(12), t)
            }
        }
        stepContainer.addView(patternView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)))

        val outcomeText = TextView(this).apply {
            setTextColor(Color.rgb(255, 224, 130))
            textSize = 14f
            text = lastCoverNote
            setPadding(0, dp(10), 0, dp(10))
        }
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            setMargins(0, dp(8), dp(12), dp(4))
        }
        btnRow.addView(
            makeButton("الكاميرا مكشوفة") {
                ViewerPolicy.evaluateCameraCover(cameraClear = true)
                workingProfile = workingProfile.copy(cameraClearConfirmed = true, hasOpenFront = true)
                lastCoverNote = "تم تأكيد وضوح الكاميرا الخلفية؛ يمكنك اختبار تتبع اليد في الخطوة التالية."
                outcomeText.text = lastCoverNote
            },
            btnLp,
        )
        btnRow.addView(
            makeButton("الكاميرا محجوبة") {
                ViewerPolicy.evaluateCameraCover(cameraClear = false)
                workingProfile = workingProfile.copy(cameraClearConfirmed = false)
                lastCoverNote = "تم تسجيل حجب الكاميرا: تم إيقاف تتبع اليد واستخدام بيئة بديلة مع النظر وذراع التحكم."
                outcomeText.text = lastCoverNote
            },
            btnLp,
        )
        stepContainer.addView(btnRow)
        stepContainer.addView(outcomeText)
    }

    private fun renderStep3HandReach() {
        stepTitle.text = "الخطوة ٣ من ٦ — فحص مدى تتبع اليد"
        addBody(
            "يرى نظام التتبع يديك داخل مجال الكاميرا الخلفية على مسافة ٣٠ إلى ٦٠ سم في إضاءة غرفة عادية.\n" +
                "افتح كفك على طول الذراع، ثم اقرص بالإبهام والسبابة، ثم أشر بإصبع السبابة.\n\n" +
                "تنبيه: عمل تتبع اليد أثناء ارتداء النظارة غير مُثبت حتى يجتاز الاختبار العملي على طراز جهازك. إذا حُجبت الكاميرا في الخطوة السابقة فسيُوقف تتبع اليد تلقائياً.",
        )
        val clearWord = if (workingProfile.cameraClearConfirmed) "نعم" else "لا"
        addBody("تأكيد خلوّ الكاميرا من العوائق: $clearWord")
    }

    private fun renderStep4LensProfile() {
        stepTitle.text = "الخطوة ٤ من ٦ — ملف العدسات (رمز الاستجابة أو إدخال يدوي)"
        addBody("الصق رابط أو نص رمز الاستجابة لملف النظارة، أو أدخل المسافة بين العدستين وبعد الشاشة يدوياً، أو اتركه غير معاير.")
        val qrInput = addInput("رابط أو بيانات رمز الاستجابة للنظارة (اختياري)", "")
        val ipdInput = addInput("المسافة بين العدستين بالمليمتر", workingProfile.interLensDistanceMm.toString())
        val stlInput = addInput("المسافة من الشاشة إلى العدسة بالمليمتر", workingProfile.screenToLensDistanceMm.toString())
        val camOffInput = addInput("إزاحة الكاميرا الخلفية عن المنتصف بالمليمتر (٠ إذا غير معروف)", workingProfile.cameraOffsetXMm.toString())
        val status = TextView(this).apply {
            setTextColor(Color.rgb(144, 202, 249))
            textSize = 14f
            setPadding(0, dp(8), 0, dp(8))
        }
        val parseBtn = makeButton("تطبيق قيم العدسات") {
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
                    status.text = "تم استيراد ملف العدسات: المسافة بين العدستين ${workingProfile.interLensDistanceMm} مم، وبعد العدسة ${workingProfile.screenToLensDistanceMm} مم."
                    return@makeButton
                } else {
                    status.text = "تعذّر تحليل رمز الاستجابة؛ سيتم اعتماد القيم اليدوية."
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
            status.text = "تم تطبيق القيم اليدوية: المسافة بين العدستين $ipd مم، وبعد الشاشة $stl مم."
        }
        stepContainer.addView(parseBtn)
        stepContainer.addView(status)
    }

    private fun renderStep5StereoCheck() {
        stepTitle.text = "الخطوة ٥ من ٦ — محاذاة العرض المزدوج وقراءة النص"
        addBody("اضبط المسافة بين العدستين حتى تندمج علامتا المنتصف بشكل مريح، ثم تحقق من وضوح قراءة السطر التالي:")
        val alignmentView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.CYAN
                strokeWidth = dpF(2)
            }
            private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = dpF(14)
                textAlign = Paint.Align.CENTER
            }
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.rgb(16, 16, 20))
                val mid = width / 2f
                canvas.drawLine(mid, 0f, mid, height.toFloat(), p)
                for (cx in listOf(width * 0.25f, width * 0.75f)) {
                    val cy = height * 0.40f
                    canvas.drawLine(cx - dpF(20), cy, cx + dpF(20), cy, p)
                    canvas.drawLine(cx, cy - dpF(20), cx, cy + dpF(20), p)
                    canvas.drawText("تظهر اللوحات العائمة بوضوح أمام غرفتك", cx, height * 0.76f, t)
                    canvas.drawText("عند ضبط العدسات بصورة سليمة ومريحة", cx, height * 0.92f, t)
                }
            }
        }
        stepContainer.addView(alignmentView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(150)))

        val ipdReadout = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            text = "المسافة الحالية بين العدستين: ${workingProfile.interLensDistanceMm} مم"
            setPadding(0, dp(8), 0, dp(8))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply {
            setMargins(0, dp(4), dp(12), dp(4))
        }
        row.addView(
            makeButton("إنقاص ١ مم") {
                workingProfile = workingProfile.copy(
                    interLensDistanceMm = (workingProfile.interLensDistanceMm - 1f).coerceIn(45f, 80f),
                    calibrated = true,
                )
                ipdReadout.text = "المسافة الحالية بين العدستين: ${workingProfile.interLensDistanceMm} مم"
            },
            btnLp,
        )
        row.addView(
            makeButton("زيادة ١ مم") {
                workingProfile = workingProfile.copy(
                    interLensDistanceMm = (workingProfile.interLensDistanceMm + 1f).coerceIn(45f, 80f),
                    calibrated = true,
                )
                ipdReadout.text = "المسافة الحالية بين العدستين: ${workingProfile.interLensDistanceMm} مم"
            },
            btnLp,
        )
        stepContainer.addView(ipdReadout)
        stepContainer.addView(row)
    }

    private fun renderStep6Save() {
        stepTitle.text = "الخطوة ٦ من ٦ — حفظ ملف النظارة"
        val finalName = addInput("اسم ملف النظارة", if (workingProfile.calibrated) workingProfile.name else "نظارة محفوظة")
        finalName.setOnFocusChangeListener { _, _ ->
            workingProfile = workingProfile.copy(name = finalName.text.toString().ifBlank { "نظارة محفوظة" })
        }
        fun yn(v: Boolean) = if (v) "نعم" else "لا"
        addBody(
            buildString {
                appendLine("ملخص الإعداد:")
                appendLine("• الاسم: ${workingProfile.name}")
                appendLine("• المسافة بين العدستين: ${workingProfile.interLensDistanceMm} مم")
                appendLine("• المسافة من الشاشة إلى العدسة: ${workingProfile.screenToLensDistanceMm} مم")
                appendLine("• فتحة أمامية للكاميرا: ${yn(workingProfile.hasOpenFront)}")
                appendLine("• الكاميرا مكشوفة: ${yn(workingProfile.cameraClearConfirmed)}")
                appendLine("• تمت المعايرة: ${yn(workingProfile.calibrated)}")
                appendLine("• نوع العرض المباشر: أحادي العدسة من الكاميرا الخلفية")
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

        Toast.makeText(this, "تم حفظ ملف النظارة: ${workingProfile.name}", Toast.LENGTH_SHORT).show()
        setResult(
            RESULT_OK,
            Intent().putExtra(EXTRA_PROFILE_JSON, ViewerProfilePersistence.serialize(listOf(workingProfile))),
        )
        finish()
    }

    private fun makeButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 16f
        setTextColor(Color.WHITE)
        setBackgroundResource(R.drawable.bg_frosted_pill)
        setPadding(dp(20), dp(6), dp(20), dp(6))
        setOnClickListener { onClick() }
    }

    private fun addBody(text: String) {
        stepContainer.addView(
            TextView(this).apply {
                this.text = text
                setTextColor(Color.rgb(220, 232, 245))
                textSize = 14f
                setPadding(0, dp(2), 0, dp(3))
            },
        )
    }

    private fun addInput(hint: String, initial: String): EditText {
        val et = EditText(this).apply {
            this.hint = hint
            setText(initial)
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(160, 175, 190))
            setBackgroundResource(R.drawable.bg_frosted_panel)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                setMargins(0, dp(2), 0, dp(2))
            }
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
