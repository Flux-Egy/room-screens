package com.roomscreens.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.DrawableRes

/**
 * Dual-layout on-screen keyboard on the unified frosted chrome grid
 * with 16sp key labels and vector icons (zero Unicode glyph fallbacks).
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
        setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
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
        bottom.addView(makeKey(if (arabicMode) "إنجليزي" else "عربي", 1.4f) { toggleLayout() })
        bottom.addView(makeKey(if (arabicMode) "مسافة" else "Space", 3.0f) { onKeyInput?.invoke(" ") })
        bottom.addView(makeIconKey(R.drawable.ic_backspace, "حذف", 1.2f) { onBackspace?.invoke() })
        bottom.addView(makeIconKey(R.drawable.ic_enter, "إدخال", 1.2f) { onEnter?.invoke() })
        bottom.addView(makeIconKey(R.drawable.ic_close, "إغلاق", 1.0f) { onClose?.invoke() })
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

    private fun keyBgDrawable(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.argb(150, 56, 56, 62))
        cornerRadius = context.dpF(10)
        setStroke(1, Color.argb(75, 255, 255, 255))
    }

    private fun makeKey(label: String, weight: Float, action: () -> Unit): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            background = keyBgDrawable()
            val lp = LayoutParams(0, context.dp(44), weight).apply {
                setMargins(context.dp(3), context.dp(3), context.dp(3), context.dp(3))
            }
            layoutParams = lp
            setPadding(context.dp(4), 0, context.dp(4), 0)
            setOnClickListener { action() }
        }
    }

    private fun makeIconKey(
        @DrawableRes iconRes: Int,
        description: String,
        weight: Float,
        action: () -> Unit,
    ): ImageButton {
        return ImageButton(context).apply {
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = description
            background = keyBgDrawable()
            val lp = LayoutParams(0, context.dp(44), weight).apply {
                setMargins(context.dp(3), context.dp(3), context.dp(3), context.dp(3))
            }
            layoutParams = lp
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
            setOnClickListener { action() }
        }
    }
}
