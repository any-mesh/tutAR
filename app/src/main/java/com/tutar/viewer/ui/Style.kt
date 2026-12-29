package com.tutar.viewer.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import com.tutar.viewer.R

/** The bundled fonts, each read from the APK once. */
class Fonts private constructor(context: Context) {
    val medium: Typeface = Typeface.createFromAsset(context.assets, "fonts/Barlow-Medium.ttf")
    val semiBold: Typeface = Typeface.createFromAsset(context.assets, "fonts/Barlow-SemiBold.ttf")
    val label: Typeface = Typeface.createFromAsset(context.assets, "fonts/BarlowSemiCondensed-SemiBold.ttf")

    companion object {
        private var instance: Fonts? = null

        fun of(context: Context): Fonts = instance ?: Fonts(context.applicationContext).also { instance = it }
    }
}

fun text(context: Context, sizeSp: Float, font: Typeface, color: Int = R.color.ink) = TextView(context).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    typeface = font
    setTextColor(context.getColor(color))
    includeFontPadding = false
}

fun roundedBox(color: Int, radius: Float) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius
}
