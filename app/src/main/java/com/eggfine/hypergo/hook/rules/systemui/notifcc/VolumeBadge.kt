package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import com.eggfine.hypergo.hook.core.ReflectHelper
import kotlin.math.roundToInt

internal object VolumeBadgeLayout {
    /** Coordinates are local to a single volume column. A negative result means no safe space. */
    fun top(preferred: Int, buttonBottom: Int?, gap: Int, height: Int, iconTop: Int): Int {
        val start = maxOf(preferred, buttonBottom?.plus(gap) ?: 0)
        return if (start + height + gap <= iconTop) start else -1
    }

    fun onFill(ratio: Float, center: Float, height: Int) =
        height > 0 && center >= height * (1f - ratio.coerceIn(0f, 1f))
}

/**
 * The three-dot button belongs to the outer dialog, not the volume column. During expansion
 * the column can be reparented or translated without calling VolumeColumn.setSize again.
 */
internal class VolumeBadge(context: Context, private val nativeLabel: TextView) :
    View(context), ViewTreeObserver.OnPreDrawListener {
    private val columnBounds = Rect()
    private val controlBounds = Rect()
    private val gap = (3f * resources.displayMetrics.density).roundToInt()
    private var more: View? = null
    private var icon: View? = null
    private var ratio = 0f
    private var muted = false
    private var expandId = 0
    private var fallback = 0
    private var active = false
    private val font = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val lineHeight = (font.descent() - font.ascent()).roundToInt()
    private var value = ""
    // The glass column composites its own children. Draw above the material in the dialog's
    // overlay so the glyphs stay sharp. The zero-sized anchor never receives pointer events.
    private val label = object : Drawable() {
        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return
            canvas.drawText(value, bounds.exactCenterX(),
                bounds.exactCenterY() - (font.ascent() + font.descent()) * .5f, font)
        }
        override fun setAlpha(alpha: Int) { font.alpha = alpha }
        override fun setColorFilter(filter: ColorFilter?) { font.colorFilter = filter }
        @Deprecated("Deprecated in Android")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
    private var hostOverlay: android.view.ViewOverlay? = null

    fun bind(level: String, fill: Float, silent: Boolean, bottomIcon: View?, expanded: Boolean) {
        if (value != level) {
            value = level
            label.invalidateSelf()
        }
        ratio = fill
        muted = silent
        icon = bottomIcon
        fallback = if (expanded) 0 else (41 * resources.displayMetrics.density).roundToInt()
        if (!active) {
            active = true
            if (isAttachedToWindow) attach()
        }
        visibility = VISIBLE
        invalidate()
    }

    fun disable() {
        active = false
        detach()
        visibility = GONE
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active) attach()
    }

    override fun onDetachedFromWindow() {
        detach()
        super.onDetachedFromWindow()
    }

    private fun attach() {
        viewTreeObserver.removeOnPreDrawListener(this)
        viewTreeObserver.addOnPreDrawListener(this)
        hostOverlay = rootView.overlay.also { it.add(label) }
        if (expandId == 0) expandId = resources.getIdentifier("volume_expand_button", "id", "miui.systemui.plugin")
        var host = parent as? View
        while (host != null && more == null) {
            if (host.javaClass.simpleName == "MiuiVolumeDialogView") {
                more = ReflectHelper.invokeMethod(host, "getExpandButton") as? View
            }
            host = host.parent as? View
        }
        if (more == null && expandId != 0) more = rootView.findViewById(expandId)
    }

    private fun detach() {
        if (viewTreeObserver.isAlive) viewTreeObserver.removeOnPreDrawListener(this)
        hostOverlay?.remove(label)
        hostOverlay = null
        label.setBounds(0, 0, 0, 0)
        more = null
    }

    override fun onPreDraw(): Boolean {
        if (!active) return true
        val column = parent as? ViewGroup ?: return true
        if (!column.isShown || nativeLabel.visibility == VISIBLE ||
            !column.getGlobalVisibleRect(columnBounds) || columnBounds.isEmpty) {
            label.setBounds(0, 0, 0, 0)
            return true
        }
        val scale = column.height.toFloat() / columnBounds.height()
        val button = more
        val obstruction = when {
            button == null -> fallback.takeIf { it > 0 }
            button.alpha > .01f && button.isShown && button.getGlobalVisibleRect(controlBounds) &&
                Rect.intersects(columnBounds, controlBounds) ->
                ((controlBounds.bottom - columnBounds.top) * scale).roundToInt()
            else -> null
        }
        val bottom = icon?.takeIf { it.parent === column && it.visibility == VISIBLE && it.top > 0 }?.top ?: column.height
        val requested = (nativeLabel.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 4 * gap
        val h = (lineHeight * scale).roundToInt()
        val y = VolumeBadgeLayout.top(requested, obstruction, gap, h, bottom)
        if (y < 0 || columnBounds.width() < font.measureText(value)) {
            label.setBounds(0, 0, 0, 0)
            return true
        }
        var opacity = 1f
        var host: View? = column
        while (host != null && host !== rootView) {
            opacity *= host.alpha
            host = host.parent as? View
        }
        val dark = !muted && VolumeBadgeLayout.onFill(ratio, y + h / 2f, column.height)
        val color = if (dark) Color.argb((220 * opacity).roundToInt(), 22, 24, 28)
            else Color.argb((235 * opacity).roundToInt(), 255, 255, 255)
        if (font.color != color) {
            font.color = color
            label.invalidateSelf()
        }
        val top = columnBounds.top + (y / scale).roundToInt()
        label.setBounds(columnBounds.left, top, columnBounds.right, top + lineHeight)
        return true
    }
}
