package com.tutar.viewer

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import com.tutar.viewer.engine.RenderThread
import com.tutar.viewer.ui.CanvasLayout
import com.tutar.viewer.ui.ModelContainerView
import com.tutar.viewer.ui.dp

/** The app's only screen: a canvas of model containers and an "Add model" button. */
class MainActivity : Activity() {

    private lateinit var renderThread: RenderThread
    private lateinit var canvas: CanvasLayout
    private lateinit var emptyHint: TextView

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
        canvas.closeAll()
        renderThread.shutdown()
        super.onDestroy()
    }

    private fun createContent(): View {
        emptyHint = TextView(this).apply {
            setText(R.string.empty_hint)
            setTextColor(getColor(R.color.text_muted))
            textSize = 16f
            gravity = Gravity.CENTER
        }
        canvas = CanvasLayout(this).apply {
            onContainerCountChanged = { count ->
                emptyHint.visibility = if (count == 0) View.VISIBLE else View.GONE
            }
        }
        val addButton = Button(this).apply {
            setText(R.string.add_model)
            setTextColor(getColor(R.color.on_accent))
            setBackgroundResource(R.drawable.bg_add_button)
            isAllCaps = false
            stateListAnimator = null
            setPadding(dp(24), 0, dp(24), 0)
            setOnClickListener { showModelList() }
        }
        return FrameLayout(this).apply {
            addView(emptyHint, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            addView(canvas, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(
                addButton,
                FrameLayout.LayoutParams(WRAP_CONTENT, dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                    .apply { bottomMargin = dp(8) },
            )
            keepClearOfSystemBars(this)
        }
    }

    private fun showModelList() {
        val models = ModelCatalog.entries
        AlertDialog.Builder(this)
            .setTitle(R.string.add_model)
            .setItems(models.map { getString(it.title) }.toTypedArray()) { _, index -> addModel(models[index]) }
            .show()
    }

    private fun addModel(model: ModelCatalog) {
        val container = ModelContainerView(this, getString(model.title), renderThread, model.assetPath)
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
