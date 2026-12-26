package com.eggfine.hypergo.hook.rules.gesture

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import kotlin.math.pow
import java.lang.ref.WeakReference
import kotlin.math.min
import kotlin.math.roundToInt

/** Shared by the real handle and the settings sample. No system actions are performed here. */
internal class MBackButton(private val action: (View, MBackGesture.Trigger) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val gesture = MBackGesture()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pressed = WeakReference<View>(null)
    private var pointer = -1
    private var animation: ValueAnimator? = null
    private var fade: ValueAnimator? = null
    private var glow = 0f
    private var spread = 0f

    private val longPress = Runnable {
        val bar = pressed.get() ?: return@Runnable
        if (!bar.isAttachedToWindow || !bar.isShown || bar.alpha <= .1f) {
            reset()
            return@Runnable
        }
        gesture.hold(SystemClock.uptimeMillis())?.let { action(bar, it) }
    }

    fun down(bar: View, event: MotionEvent, timeout: Int = 300) {
        reset()
        pressed = WeakReference(bar)
        pointer = event.getPointerId(0)
        gesture.down(event.x, event.y, event.downTime, timeout,
            ViewConfiguration.get(bar.context).scaledTouchSlop)
        handler.postAtTime(longPress, gesture.deadline)
        animate(bar, true)
    }

    fun next(event: MotionEvent) {
        val bar = pressed.get() ?: return
        val type = event.actionMasked
        if (event.pointerCount != 1 || event.getPointerId(0) != pointer ||
            (type != MotionEvent.ACTION_MOVE && type != MotionEvent.ACTION_UP)
        ) {
            release(bar)
            return
        }
        // Even a batched move that comes back over the handle must cancel a tap once it crossed slop.
        for (i in 0 until event.historySize) gesture.move(event.getHistoricalX(i), event.getHistoricalY(i))
        if (type == MotionEvent.ACTION_UP) {
            val trigger = gesture.up(event.x, event.y, event.eventTime)
            release(bar)
            if (trigger != null) action(bar, trigger)
        } else {
            gesture.move(event.x, event.y)
            if (!gesture.waiting) release(bar)
        }
    }

    private fun release(bar: View) {
        handler.removeCallbacks(longPress)
        gesture.cancel()
        pressed.clear()
        animate(bar, false)
    }

    fun reset() {
        handler.removeCallbacks(longPress)
        gesture.cancel()
        animation?.cancel()
        animation = null
        fade?.cancel()
        fade = null
        glow = 0f
        spread = 0f
        pressed.get()?.invalidate()
        pressed.clear()
    }

    private fun animate(bar: View, down: Boolean) {
        val target = WeakReference(bar)
        if (down) {
            glow = 1f
            animation = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = MBackPill.PRESS_MS.toLong()
                interpolator = android.animation.TimeInterpolator { t -> 1f - 400f.pow(-1.4f * t) }
                addUpdateListener {
                    spread = it.animatedValue as Float
                    target.get()?.invalidate()
                }
                start()
            }
        } else {
            fade = ValueAnimator.ofFloat(glow, 0f).apply {
                duration = MBackPill.RELEASE_MS.toLong()
                interpolator = PathInterpolator(0f, 0f, .8f, 1f)
                addUpdateListener {
                    glow = it.animatedValue as Float
                    target.get()?.invalidate()
                }
                start()
            }
        }
    }

    fun draw(bar: View, canvas: Canvas, ink: Int, widthDp: Int = 80) {
        val density = bar.resources.displayMetrics.density
        val cx = bar.width * .5f
        val cy = MBackPill.centerY(bar.height.toFloat(), density)
        val half = width(bar, widthDp) / 2f
        val r = (MBackPill.HEIGHT_DP * density / 2f).roundToInt().coerceAtLeast(1).toFloat()
        if (glow > 0f && spread > 0f) {
            val max = half + density * MBackPill.HIT_MARGIN_DP
            val radius = min(cy, bar.height - cy)
            val extent = min(max, max * 1.35f * spread)
            paint.color = ink
            paint.alpha = ((if (android.graphics.Color.luminance(ink) < .5f) 25 else 51) * glow).roundToInt()
            canvas.drawRoundRect(cx - extent, cy - radius, cx + extent, cy + radius, radius, radius, paint)
        }
        paint.color = ink
        canvas.drawRoundRect(cx - half, cy - r, cx + half, cy + r, r, r, paint)
    }

    companion object {
        fun width(bar: View, widthDp: Int) =
            MBackPill.width(bar.resources.displayMetrics.density, bar.width.toFloat(), widthDp)
    }
}

/** The pill of Flyme is plain white or black. [stock] is what the system draws its bar with at this moment. */
internal fun mBackInk(stock: Int): Int {
    val light = ((stock shr 16 and 255) + (stock shr 8 and 255) + (stock and 255)) / 765f
    val tone = (((light - .3f) / .4f).coerceIn(0f, 1f) * 255).roundToInt()
    return (if (stock ushr 24 == 0) 0 else 0xff000000.toInt()) or (tone shl 16) or (tone shl 8) or tone
}
