package com.roomscreens.app

import android.content.Context
import android.util.TypedValue
import kotlin.math.roundToInt

/**
 * Converts density-independent pixels cleanly so layouts render at uniform
 * optical sizes across all screen densities (including 520 dpi displays).
 */
fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    ).roundToInt()

fun Context.dpF(value: Int): Float =
    TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    )
