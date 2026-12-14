package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout

/**
 * Dual-layout on-screen keyboard in the reference frosted neutral-gray glass style
 * (03.mp4 00:28-00:30, 04.mp4 00:14-00:16; Arabic RTL default + EN layout toggle).
 */
class OnScreenKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onKeyInput: ((String) -> Unit)? = null
    var onBackspace: (() -> Unit)? = null
    var onEnter: (() -> Unit)? = null
    var onClose: (() -> Unit)? = null

    private var arabicMode: Boolean = true

    private val numberRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    private val arabicRows = listOf(
        listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج"),
        listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
        listOf("ئ", "ء", "ؤ", "ر", "لا", "ى", "ة", "و", "ز", "ظ"),
    )
    private val englishRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m", ".", "/"),
    )

    init {
        orientation = VERTICAL
        setBackgroundResource(R.drawable.bg_frosted_panel)
        setPadding(12, 10, 12, 10)
        rebuildKeys()
    }

    fun isArabicLayout(): Boolean = arabicMode

    fun toggleLayout() {
        arabicMode = !arabicMode
        rebuildKeys()
    }

    private fun rebuildKeys() {
        removeAllViews()
        layoutDirection = if (arabicMode) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
        addRow(numberRow, forceLtr = true)
        val rows = if (arabicMode) arabicRows else englishRows
        for (row in rows) {
            addRow(row, forceLtr = false)
        }
        val bottom = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_LTR
        }
        bottom.addView(makeKey(if (arabicMode) "EN" else "AR", 1.2f) { toggleLayout() })
        bottom.addView(makeKey(if (arabicMode) "مسافة" else "Space", 3.2f) { onKeyInput?.invoke(" ") })
        bottom.addView(makeKey("⌫", 1.2f) { onBackspace?.invoke() })
        bottom.addView(makeKey("↵", 1.4f) { onEnter?.invoke() })
        bottom.addView(makeKey("✕", 1.0f) { onClose?.invoke() })
        addView(bottom)
    }

    private fun addRow(keys: List<String>, forceLtr: Boolean) {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = if (forceLtr) LAYOUT_DIRECTION_LTR else if (arabicMode) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
        }
        for (k in keys) {
            row.addView(makeKey(k, 1f) { onKeyInput?.invoke(k) })
        }
        addView(row)
    }

    private fun makeKey(label: String, weight: Float, action: () -> Unit): Button {
        val keyBg = GradientDrawable().apply {
            setColor(Color.argb(140, 62, 62, 68))
            cornerRadius = 14f
            setStroke(1, Color.argb(65, 255, 255, 255))
        }
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            background = keyBg
            val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight).apply {
                setMargins(3, 3, 3, 3)
            }
            layoutParams = lp
            setPadding(4, 7, 4, 7)
            setOnClickListener { action() }
        }
    }
}
