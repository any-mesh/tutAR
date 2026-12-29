package com.tutar.viewer

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tutar.viewer.engine.RenderThread
import com.tutar.viewer.ui.AddModelSheet
import com.tutar.viewer.ui.CanvasLayout
import com.tutar.viewer.ui.Fonts
import com.tutar.viewer.ui.GridDrawable
import com.tutar.viewer.ui.ModelContainerView
import com.tutar.viewer.ui.dp
import com.tutar.viewer.ui.roundedBox
import com.tutar.viewer.ui.text

/** The app's only screen: a canvas of model containers and an "Add model" button. */
class MainActivity : Activity() {

    private lateinit var renderThread: RenderThread
    private lateinit var canvas: CanvasLayout
    private lateinit var firstLaunch: View
    private lateinit var addButton: View
    private var sheet: AddModelSheet? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderThread = RenderThread(applicationContext)
        setContentView(createContent())
    }

    override fun onStart() {
        super.onStart()
        renderThread.resume()
    }

    override fun onStop() {
        renderThread.pause()
        super.onStop()
    }

    override fun onDestroy() {
        sheet?.dismiss()
        canvas.closeAll()
        renderThread.shutdown()
        super.onDestroy()
    }

    private fun createContent(): View {
        firstLaunch = createFirstLaunch()
        addButton = createAddButton(R.color.ink, R.color.white).apply { visibility = View.GONE }
        canvas = CanvasLayout(this).apply {
            onContainerCountChanged = { count ->
                firstLaunch.visibility = if (count == 0) View.VISIBLE else View.GONE
                addButton.visibility = if (count == 0) View.GONE else View.VISIBLE
            }
            onDraggingChanged = { dragging ->
                // Invisible rather than gone: nothing needs to be laid out again.
                if (addButton.visibility != View.GONE) {
                    addButton.visibility = if (dragging) View.INVISIBLE else View.VISIBLE
                }
            }
        }
        return FrameLayout(this).apply {
            background = GridDrawable(context)
            // The canvas is on top, so containers can cover the button but never the other way round.
            addView(
                addButton,
                FrameLayout.LayoutParams(WRAP_CONTENT, dp(56), Gravity.BOTTOM or Gravity.END)
                    .apply { setMargins(0, 0, dp(16), dp(16)) },
            )
            addView(
                firstLaunch,
                FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER_VERTICAL)
                    .apply { setMargins(dp(32), 0, dp(32), 0) },
            )
            addView(canvas, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            keepClearOfSystemBars(this)
        }
    }

    private fun createFirstLaunch() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val fonts = Fonts.of(context)
        addView(text(context, 34f, fonts.semiBold, R.color.white).apply { setText(R.string.first_title) })
        addView(
            text(context, 17f, fonts.medium, R.color.on_mat_soft).apply {
                setText(R.string.first_help)
                setLineSpacing(0f, 1.2f)
            },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) },
        )
        addView(
            createAddButton(R.color.white, R.color.ink),
            LinearLayout.LayoutParams(WRAP_CONTENT, dp(56)).apply { topMargin = dp(24) },
        )
    }

    private fun createAddButton(fill: Int, content: Int): TextView =
        text(this, 17f, Fonts.of(this).semiBold, content).apply {
            setText(R.string.add_model)
            gravity = Gravity.CENTER_VERTICAL
            val shape = roundedBox(getColor(fill), dp(12).toFloat())
            background = RippleDrawable(ColorStateList.valueOf(0x40808080), shape, null)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(getColor(content))
            compoundDrawablePadding = dp(10)
            setPadding(dp(16), 0, dp(22), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { showModelList() }
        }

    private fun showModelList() {
        if (sheet?.isShowing == true) return
        sheet = AddModelSheet(this, canvas.modelsOnScreen, ::addModel).also { it.show() }
    }

    private fun addModel(model: ModelCatalog) {
        val container = ModelContainerView(this, model, renderThread)
        container.onClose = { canvas.close(container) }
        canvas.add(container)
    }

    private fun keepClearOfSystemBars(root: View) {
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom,
                )
            }
            insets
        }
    }
}
