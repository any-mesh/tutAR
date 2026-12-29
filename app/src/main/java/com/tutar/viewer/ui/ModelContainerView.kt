package com.tutar.viewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import com.tutar.viewer.ModelCatalog
import com.tutar.viewer.R
import com.tutar.viewer.engine.ModelScene
import com.tutar.viewer.engine.RenderThread
import com.tutar.viewer.engine.SceneController
import com.tutar.viewer.gesture.GestureTarget
import com.tutar.viewer.gesture.Mode
import com.tutar.viewer.math.BoxSize
import com.tutar.viewer.math.ContainerBounds
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A model on the canvas: title on top, the 3D area, and a button bar along the bottom.
 *
 * Moving only changes the view's translation. The TextureView is laid out at the render resolution
 * and scaled to fill the 3D area, so while pinching the last image is simply stretched; it is
 * rendered again at the new resolution when the fingers lift.
 */
@SuppressLint("ViewConstructor")
class ModelContainerView(
    context: Context,
    val model: ModelCatalog,
    private val renderThread: RenderThread,
) : FrameLayout(context), GestureTarget, TextureView.SurfaceTextureListener, ModelScene.Listener {

    var onClose: () -> Unit = {}

    override var mode = Mode.NORMAL
        private set

    /** Outer size in pixels, kept here because it is needed before the next layout pass. */
    var boxWidth = 0f
        private set
    var boxHeight = 0f
        private set

    private val name = context.getString(model.title)
    private val edge = (OUTLINE_DP * resources.displayMetrics.density).toInt() +
        (FRAME_DP * resources.displayMetrics.density).roundToInt()
    private val fonts = Fonts.of(context)
    private val controller = SceneController(renderThread)
    private val textureView = TextureView(context)
    private val labels = LabelOverlayView(context).apply { visibility = GONE }
    private val viewport = FrameLayout(context)
    private val frameStroke = GradientDrawable()
    private val hint = text(context, 13f, fonts.medium, R.color.ink_soft)
    private val status = LinearLayout(context)
    private lateinit var bounds: ContainerBounds
    private var relativeX = 0f
    private var relativeY = 0f
    private var renderWidth = 0
    private var renderHeight = 0
    private var ready = false
    private var closed = false

    private val interactionButton = toolbarButton(R.drawable.ic_rotate, toggle = true) { toggleInteraction() }
    private val labelButton = toolbarButton(R.drawable.ic_label, toggle = true) { toggleLabels() }
    private val closeButton = toolbarButton(R.drawable.ic_close, toggle = false) { onClose() }
    private val bar = LinearLayout(context)

    init {
        background = roundedBox(context.getColor(R.color.tray), dp(RADIUS_DP))
        foreground = frameDrawable()
        isClickable = false

        textureView.isOpaque = false
        textureView.surfaceTextureListener = this
        viewport.addView(textureView, LayoutParams(0, 0))
        viewport.addView(labels)
        addView(viewport, LayoutParams(MATCH, MATCH).apply {
            setMargins(edge, edge + dp(TITLE_DP), edge, edge + dp(BAR_DP))
        })

        val title = text(context, 14f, fonts.semiBold).apply {
            text = name
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        hint.setText(R.string.interaction_hint)
        hint.maxLines = 1
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(hint)
        }, LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(10), dp(12), 0) })

        status.orientation = LinearLayout.VERTICAL
        status.gravity = Gravity.CENTER_VERTICAL
        addView(status, LayoutParams(MATCH, MATCH).apply {
            setMargins(dp(14), edge + dp(TITLE_DP), dp(14), edge + dp(BAR_DP))
        })
        showLoading()

        bar.addView(interactionButton)
        bar.addView(labelButton)
        bar.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
        bar.addView(closeButton)
        addView(bar, LayoutParams(MATCH, dp(BAR_DP), Gravity.BOTTOM).apply { setMargins(edge, 0, edge, edge) })

        interactionButton.contentDescription = context.getString(R.string.rotate_and_zoom)
        labelButton.contentDescription = context.getString(R.string.part_labels)
        closeButton.contentDescription = context.getString(R.string.close_model, name)
        updateButtons()
        renderThread.open(model.assetPath, controller, this)
    }

    // --- Placement ---

    fun place(bounds: ContainerBounds, x: Float, y: Float, size: BoxSize) {
        this.bounds = bounds
        setBoxSize(size)
        translationX = bounds.clampX(x, boxWidth)
        translationY = bounds.clampY(y, boxHeight)
        applyRenderSize()
    }

    /** Remembers where the container is relative to the canvas, just before the canvas changes size. */
    fun rememberPosition() {
        relativeX = bounds.relativeX(translationX, boxWidth)
        relativeY = bounds.relativeY(translationY, boxHeight)
    }

    /** Moves to the same relative position, so containers do not pile up when the device turns. */
    fun restorePosition() {
        setBoxSize(bounds.resize(boxWidth, boxHeight, 1f))
        translationX = bounds.absoluteX(relativeX, boxWidth)
        translationY = bounds.absoluteY(relativeY, boxHeight)
        applyRenderSize()
    }

    private fun setBoxSize(size: BoxSize) {
        boxWidth = size.width
        boxHeight = size.height
        val width = size.width.roundToInt()
        val height = size.height.roundToInt()
        val params = layoutParams
        if (params == null) {
            layoutParams = LayoutParams(width, height)
        } else if (params.width != width || params.height != height) {
            params.width = width
            params.height = height
            requestLayout()
        }
        updateHint()
    }

    private fun viewportWidth() = boxWidth.roundToInt() - 2 * edge

    private fun viewportHeight() = boxHeight.roundToInt() - 2 * edge - dp(TITLE_DP) - dp(BAR_DP)

    // --- Gestures ---

    override fun moveBy(dx: Float, dy: Float) {
        translationX = bounds.clampX(translationX + dx, boxWidth)
        translationY = bounds.clampY(translationY + dy, boxHeight)
    }

    override fun resizeBy(factor: Float) {
        val oldWidth = boxWidth
        val oldHeight = boxHeight
        setBoxSize(bounds.resize(oldWidth, oldHeight, factor))
        // Grow and shrink around the centre.
        translationX = bounds.clampX(translationX + (oldWidth - boxWidth) / 2, boxWidth)
        translationY = bounds.clampY(translationY + (oldHeight - boxHeight) / 2, boxHeight)
        stretchImage()
    }

    override fun rotateBy(dx: Float, dy: Float) {
        val side = min(viewportWidth(), viewportHeight()).toFloat()
        controller.rotate(dx / side, dy / side)
    }

    override fun zoomBy(factor: Float) = controller.zoom(factor)

    override fun onGestureEnd() = applyRenderSize()

    // --- Buttons ---

    private fun toggleInteraction() {
        mode = if (mode == Mode.NORMAL) Mode.INTERACTION else Mode.NORMAL
        updateButtons()
        updateHint()
    }

    private fun toggleLabels() {
        val show = labels.visibility != VISIBLE
        labels.visibility = if (show) VISIBLE else GONE
        controller.setFit(if (show) LABEL_FIT else 1f)
        updateButtons()
    }

    private fun updateHint() {
        val show = mode == Mode.INTERACTION && boxWidth >= dp(HINT_MIN_WIDTH_DP)
        hint.visibility = if (show) VISIBLE else GONE
    }

    private fun updateButtons() {
        val interacting = mode == Mode.INTERACTION
        val frame = context.getColor(if (interacting) R.color.active else R.color.tray_bar)
        frameStroke.setStroke(dp(FRAME_DP), frame)
        bar.setBackgroundColor(frame)
        style(interactionButton, on = interacting)
        style(labelButton, on = labels.visibility == VISIBLE)
        closeButton.imageTintList = color(R.color.ink)
    }

    private fun style(button: ToggleButtonView, on: Boolean) {
        button.isEnabled = ready
        button.on = on
        button.shape.alpha = if (on) 255 else 0
        button.imageTintList = color(
            when {
                !ready -> R.color.disabled
                on -> R.color.white
                else -> R.color.ink
            },
        )
    }

    private fun color(resource: Int) = ColorStateList.valueOf(context.getColor(resource))

    private fun toolbarButton(icon: Int, toggle: Boolean, action: () -> Unit) =
        ToggleButtonView(context, toggle).apply {
            layoutParams = LinearLayout.LayoutParams(dp(BAR_DP), dp(BAR_DP))
            val inset = dp(4)
            shape.alpha = 0
            background = RippleDrawable(
                ColorStateList.valueOf(RIPPLE_COLOR),
                InsetDrawable(shape, inset),
                InsetDrawable(roundedBox(-1, dp(8).toFloat()), inset),
            )
            setPadding(0, 0, 0, 0)
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(icon)
            setOnClickListener { action() }
        }

    /** An image button that tells accessibility services whether it is on. */
    private inner class ToggleButtonView(context: Context, private val toggle: Boolean) : ImageButton(context) {
        val shape = roundedBox(context.getColor(R.color.ink), dp(8).toFloat())
        var on = false

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            if (!toggle) return
            info.className = "android.widget.ToggleButton"
            info.isCheckable = true
            @Suppress("DEPRECATION")
            info.isChecked = on
        }
    }

    /** A thin outline in the mat colour, so overlapping containers stay apart, then the frame. */
    private fun frameDrawable(): LayerDrawable {
        val outline = roundedBox(0, dp(RADIUS_DP)).apply {
            setStroke(dp(OUTLINE_DP), context.getColor(R.color.mat))
        }
        frameStroke.cornerRadius = dp(RADIUS_DP) - dp(OUTLINE_DP)
        return LayerDrawable(arrayOf(outline, frameStroke)).apply {
            val inset = dp(OUTLINE_DP).toInt()
            setLayerInset(1, inset, inset, inset, inset)
        }
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private fun GradientDrawable.setStroke(width: Float, color: Int) = setStroke(width.roundToInt(), color)

    // --- Loading and failure ---

    private fun showLoading() {
        status.addView(text(context, 15f, fonts.semiBold, R.color.ink_soft).apply {
            setText(R.string.loading)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun showFailure() {
        status.removeAllViews()
        status.addView(text(context, 17f, fonts.semiBold, R.color.error).apply { setText(R.string.load_failed) })
        status.addView(
            text(context, 15f, fonts.medium).apply { setText(R.string.load_failed_help) },
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) },
        )
    }

    // --- 3D surface ---

    fun close() {
        closed = true
        renderThread.close(controller)
    }

    /** Gives the TextureView the resolution to render at, which resizes its buffers to match. */
    private fun applyRenderSize() {
        val width = viewportWidth()
        val height = viewportHeight()
        val scale = min(1f, MAX_RENDER_SIZE.toFloat() / max(width, height))
        val targetWidth = (width * scale).roundToInt()
        val targetHeight = (height * scale).roundToInt()
        if (!closed && (targetWidth != renderWidth || targetHeight != renderHeight)) {
            renderWidth = targetWidth
            renderHeight = targetHeight
            textureView.layoutParams = LayoutParams(targetWidth, targetHeight)
        }
        stretchImage()
    }

    private fun stretchImage() {
        if (renderWidth == 0 || renderHeight == 0) return
        textureView.pivotX = 0f
        textureView.pivotY = 0f
        textureView.scaleX = viewportWidth().toFloat() / renderWidth
        textureView.scaleY = viewportHeight().toFloat() / renderHeight
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) =
        controller.setSurface(texture, width, height)

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) =
        controller.setSurface(texture, width, height)

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = labels.onFrameShown()

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        controller.releaseSurface(texture)
        // False: the render thread releases the texture when it is done with it.
        return false
    }

    // --- Render thread callbacks ---

    override fun onLabelsFound(texts: List<String>) {
        post { labels.setLabels(texts) }
    }

    override fun onModelReady() {
        post {
            ready = true
            status.visibility = GONE
            updateButtons()
        }
    }

    override fun onModelFailed() {
        post { showFailure() }
    }

    override fun onFrameRendered(anchors: FloatArray) = labels.onFrameSubmitted(anchors)

    companion object {
        const val MIN_WIDTH_DP = 158
        const val MIN_HEIGHT_DP = 180
        const val BAR_DP = 48

        /** Outline plus frame: everything inside starts this far from the edge. */
        const val EDGE_DP = 4.5f
        private const val OUTLINE_DP = 1.5f
        private const val FRAME_DP = 3f
        private const val RADIUS_DP = 12f
        private const val TITLE_DP = 26
        private const val HINT_MIN_WIDTH_DP = 230
        private const val LABEL_FIT = 0.86f
        private const val RIPPLE_COLOR = 0x330E2B28
        private const val MATCH = LayoutParams.MATCH_PARENT
        private const val WRAP = LayoutParams.WRAP_CONTENT

        /** Beyond this, extra pixels cost far more on an old GPU than they add in detail. */
        private const val MAX_RENDER_SIZE = 720
    }
}
