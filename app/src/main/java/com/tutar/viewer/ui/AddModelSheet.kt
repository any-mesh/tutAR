package com.tutar.viewer.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.tutar.viewer.ModelCatalog
import com.tutar.viewer.R

/** The bottom sheet listing the bundled models. */
class AddModelSheet(
    context: Context,
    private val onScreen: Set<ModelCatalog>,
    private val onPick: (ModelCatalog) -> Unit,
) : Dialog(context) {

    private val fonts = Fonts.of(context)

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(context.getColor(R.color.white))
                val r = context.dp(16).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(0, context.dp(12), 0, context.dp(16))
            addView(header())
            addView(ScrollView(context).apply {
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    ModelCatalog.entries.forEach { addView(row(it), MATCH, context.dp(80)) }
                })
            }, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { height = WRAP })
        }
        setContentView(sheet)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setGravity(Gravity.BOTTOM)
            setLayout(MATCH, WRAP)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.55f)
        }
    }

    private fun header() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(20), 0, context.dp(8), context.dp(4))
        addView(
            text(context, 22f, fonts.semiBold).apply { setText(R.string.sheet_title) },
            LinearLayout.LayoutParams(0, WRAP, 1f),
        )
        addView(ImageButton(context).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = ColorStateList.valueOf(context.getColor(R.color.ink))
            background = ripple()
            contentDescription = context.getString(R.string.close_list)
            setOnClickListener { dismiss() }
        }, context.dp(48), context.dp(48))
    }

    private fun row(model: ModelCatalog) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(20), 0, context.dp(20), 0)
        background = ripple()
        isClickable = true
        isFocusable = true
        setOnClickListener {
            dismiss()
            onPick(model)
        }

        addView(ImageView(context).apply {
            setImageResource(model.thumbnail)
            background = roundedBox(context.getColor(R.color.tray), context.dp(10).toFloat())
            clipToOutline = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, context.dp(68), context.dp(68))

        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(context, 18f, fonts.semiBold).apply { setText(model.title) })
            addView(text(context, 15f, fonts.medium, R.color.ink_soft).apply {
                text = context.getString(R.string.part_count, model.partCount)
                setPadding(0, context.dp(4), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = context.dp(16) })

        if (model in onScreen) {
            addView(text(context, 14f, fonts.semiBold, R.color.mat).apply { setText(R.string.on_screen) })
        }
    }

    private fun ripple() = RippleDrawable(ColorStateList.valueOf(0x1F0E2B28), null, ColorDrawable(-1))

    private companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
