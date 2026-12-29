package com.tutar.viewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.tutar.viewer.R
import com.tutar.viewer.engine.ModelScene
import com.tutar.viewer.engine.RenderThread
import com.tutar.viewer.engine.SceneController
import com.tutar.viewer.gesture.GestureTarget
import com.tutar.viewer.gesture.Mode
import com.tutar.viewer.math.ContainerBounds
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A model on the canvas: a fixed-height toolbar with three buttons above a square 3D area.
 *
 * Moving only changes the view's translation. The TextureView is laid out at the render resolution
 * and scaled to fill the 3D area, so while pinching the last image is simply stretched; it is
 * rendered again at the new resolution when the fingers lift.
 */
@SuppressLint("ViewConstructor")
class ModelContainerView(
    context: Context,
    private val title: String,
    private val renderThread: RenderThread,
    assetPath: String,
) : FrameLayout(context), GestureTarget, TextureView.SurfaceTextureListener, ModelScene.Listener {

    var onClose: () -> Unit = {}

    override var mode = Mode.NORMAL
        private set

    /** Side of the square 3D area, in pixels. */
    var contentSize = 0f
        private set

    private val controller = SceneController(renderThread)
    private val textureView = TextureView(context)
    private val labels = LabelOverlayView(context).apply { visibility = GONE }
    private val spinner = ProgressBar(context)
    private val card = GradientDrawable().apply { setColor(context.getColor(R.color.card)) }
    private lateinit var bounds: ContainerBounds
    private var relativeX = 0f
    private var relativeY = 0f
    private var renderSize = 0
    private var closed = false

    private val interactionButton = toolbarButton(R.drawable.ic_rotate) { toggleInteraction() }
    private val labelButton = toolbarButton(R.drawable.ic_label) { toggleLabels() }
    private val closeButton = toolbarButton(R.drawable.ic_close) { onClose() }

    init {
        background = card
        isClickable = false
        textureView.isOpaque = true
        textureView.surfaceTextureListener = this
        // Hidden until the first frame, so the card shows through instead of black.
        textureView.alpha = 0f

        val inset = dp(BORDER_DP)
        val content = FrameLayout(context).apply {
            addView(textureView, LayoutParams(0, 0))
            addView(labels)
            addView(spinner, LayoutParams(dp(36), dp(36), Gravity.CENTER))
        }
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            setMargins(inset, dp(TOOLBAR_DP), inset, 2 * inset)
        })
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            addView(interactionButton)
            addView(labelButton)
            addView(closeButton)
        }, LayoutParams(LayoutParams.MATCH_PARENT, dp(TOOLBAR_DP)))

        updateButtons()
        renderThread.open(assetPath, controller, this)
    }

    // --- Placement ---

    fun place(bounds: ContainerBounds, x: Float, y: Float, size: Float) {
        this.bounds = bounds
        setContentSize(bounds.clampSize(size))
        translationX = bounds.clampX(x, contentSize)
        translationY = bounds.clampY(y, contentSize)
        applyRenderSize()
    }

    /** Remembers where the container is relative to the canvas, just before the canvas changes size. */
    fun rememberPosition() {
        relativeX = bounds.relativeX(translationX, contentSize)
        relativeY = bounds.relativeY(translationY, contentSize)
    }

    /** Moves to the same relative position, so containers do not pile up when the device turns. */
    fun restorePosition() {
        setContentSize(bounds.clampSize(contentSize))
        translationX = bounds.absoluteX(relativeX, contentSize)
        translationY = bounds.absoluteY(relativeY, contentSize)
        applyRenderSize()
    }

    private fun setContentSize(size: Float) {
        contentSize = size
        applyContentSize()
    }

    private fun applyContentSize() {
        val width = contentSize.roundToInt()
        val height = width + dp(TOOLBAR_DP)
        val params = layoutParams
        if (params == null) {
            layoutParams = LayoutParams(width, height)
        } else if (params.width != width) {
            params.width = width
            params.height = height
            requestLayout()
        }
    }

    // --- Gestures ---

    override fun moveBy(dx: Float, dy: Float) {
        translationX = bounds.clampX(translationX + dx, contentSize)
        translationY = bounds.clampY(translationY + dy, contentSize)
    }

    override fun resizeBy(factor: Float) {
        val old = contentSize
        val new = bounds.clampSize(old * factor)
        // Grow and shrink around the centre.
        contentSize = new
        applyContentSize()
        translationX = bounds.clampX(translationX + (old - new) / 2, new)
        translationY = bounds.clampY(translationY + (old - new) / 2, new)
        stretchImage()
    }

    override fun rotateBy(dx: Float, dy: Float) = controller.rotate(dx / contentSize, dy / contentSize)

    override fun zoomBy(factor: Float) = controller.zoom(factor)

    override fun onGestureEnd() = applyRenderSize()

    // --- Buttons ---

    private fun toggleInteraction() {
        mode = if (mode == Mode.NORMAL) Mode.INTERACTION else Mode.NORMAL
        updateButtons()
    }

    private fun toggleLabels() {
        labels.visibility = if (labels.visibility == VISIBLE) GONE else VISIBLE
        updateButtons()
    }

    private fun updateButtons() {
        val interacting = mode == Mode.INTERACTION
        val labelsShown = labels.visibility == VISIBLE
        setActive(interactionButton, interacting)
        setActive(labelButton, labelsShown)
        interactionButton.contentDescription =
            context.getString(if (interacting) R.string.interaction_stop else R.string.interaction_start, title)
        labelButton.contentDescription =
            context.getString(if (labelsShown) R.string.labels_hide else R.string.labels_show, title)
        closeButton.contentDescription = context.getString(R.string.close_model, title)
        card.setStroke(dp(BORDER_DP), context.getColor(if (interacting) R.color.accent else R.color.card_border))
    }

    private fun setActive(button: ImageButton, active: Boolean) {
        button.isActivated = active
        val color = context.getColor(if (active) R.color.accent else R.color.text)
        button.imageTintList = ColorStateList.valueOf(color)
    }

    private fun toolbarButton(icon: Int, action: () -> Unit) = ImageButton(context).apply {
        layoutParams = LinearLayout.LayoutParams(dp(BUTTON_DP), dp(BUTTON_DP))
        background = RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), null, null)
        scaleType = ImageView.ScaleType.CENTER
        setImageResource(icon)
        setOnClickListener { action() }
    }

    // --- 3D surface ---

    fun close() {
        closed = true
        renderThread.close(controller)
    }

    /** Gives the TextureView the resolution to render at, which resizes its buffers to match. */
    private fun applyRenderSize() {
        val size = min(areaSize(), MAX_RENDER_SIZE)
        if (!closed && size != renderSize) {
            renderSize = size
            textureView.layoutParams = LayoutParams(size, size)
        }
        stretchImage()
    }

    private fun stretchImage() {
        if (renderSize == 0) return
        val scale = areaSize().toFloat() / renderSize
        textureView.pivotX = 0f
        textureView.pivotY = 0f
        textureView.scaleX = scale
        textureView.scaleY = scale
    }

    /** Side of the 3D area inside the border. */
    private fun areaSize() = contentSize.roundToInt() - 2 * dp(BORDER_DP)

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
            spinner.visibility = GONE
            textureView.alpha = 1f
        }
    }

    override fun onModelFailed() {
        post {
            spinner.visibility = GONE
            addView(TextView(context).apply {
                setText(R.string.load_failed)
                setTextColor(context.getColor(R.color.text_muted))
                gravity = Gravity.CENTER
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { topMargin = dp(TOOLBAR_DP) })
        }
    }

    override fun onFrameRendered(anchors: FloatArray) = labels.onFrameSubmitted(anchors)

    companion object {
        const val TOOLBAR_DP = 48

        /** Just wide enough for the three buttons. */
        const val MIN_SIZE_DP = 148
        private const val BUTTON_DP = 48
        private const val BORDER_DP = 2
        private const val RIPPLE_COLOR = 0x40FFFFFF

        /** Beyond this, extra pixels cost far more on an old GPU than they add in detail. */
        private const val MAX_RENDER_SIZE = 720
    }
}
