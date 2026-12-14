package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout

/**
 * Dual-layout on-screen keyboard: Arabic (SHOWN: F-15) and English (INFERRED: R-24).
 * Includes number row, space ("مسافة" / "Space"), EN/AR layout toggle, backspace, and Enter.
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
        setBackgroundColor(Color.argb(235, 14, 22, 36))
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
        addRow(numberRow)
        val rows = if (arabicMode) arabicRows else englishRows
        for (row in rows) {
            addRow(row)
        }
        val bottom = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        bottom.addView(makeKey(if (arabicMode) "EN" else "AR", 1.2f) { toggleLayout() })
        bottom.addView(makeKey(if (arabicMode) "مسافة" else "Space", 3.2f) { onKeyInput?.invoke(" ") })
        bottom.addView(makeKey("⌫", 1.2f) { onBackspace?.invoke() })
        bottom.addView(makeKey("↵", 1.4f) { onEnter?.invoke() })
        bottom.addView(makeKey("✕", 1.0f) { onClose?.invoke() })
        addView(bottom)
    }

    private fun addRow(keys: List<String>) {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        for (k in keys) {
            row.addView(makeKey(k, 1f) { onKeyInput?.invoke(k) })
        }
        addView(row)
    }

    private fun makeKey(label: String, weight: Float, action: () -> Unit): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(34, 48, 72))
            val lp = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight).apply {
                setMargins(3, 3, 3, 3)
            }
            layoutParams = lp
            setPadding(4, 8, 4, 8)
            setOnClickListener { action() }
        }
    }
}
