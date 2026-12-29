package com.tutar.viewer.ui

import android.content.Context
import android.view.View
import kotlin.math.roundToInt

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

fun View.dp(value: Int): Int = context.dp(value)
