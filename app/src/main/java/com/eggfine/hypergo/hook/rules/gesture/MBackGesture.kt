package com.eggfine.hypergo.hook.rules.gesture

import kotlin.math.min

/** No pressure or contact-size heuristics. One down can produce at most one action. */
internal class MBackGesture {
    enum class Trigger { TAP, HOLD }

    var waiting = false
        private set
    var deadline = 0L
        private set
    private var x = 0f
    private var y = 0f
    private var slopSquared = 0f

    fun down(x: Float, y: Float, time: Long, timeout: Int, slop: Int) {
        this.x = x
        this.y = y
        deadline = time + timeout
        slopSquared = slop.toFloat() * slop
        waiting = true
    }

    fun move(x: Float, y: Float) {
        val dx = x - this.x
        val dy = y - this.y
        if (dx * dx + dy * dy > slopSquared) cancel()
    }

    fun hold(now: Long): Trigger? {
        if (!waiting || now < deadline) return null
        cancel()
        return Trigger.HOLD
    }

    fun up(x: Float, y: Float, time: Long): Trigger? {
        move(x, y)
        if (!waiting) return null
        cancel()
        // An UP can be delivered ahead of an overdue timer on a busy UI thread.
        return if (time >= deadline) Trigger.HOLD else Trigger.TAP
    }

    fun cancel() { waiting = false }
}

/** Dimensions shared by the SystemUI handle, its input region and the settings preview. */
internal object MBackPill {
    // Flyme 12.7 uses a 90dp target with 5dp padding at each end.
    const val HEIGHT_DP = 3f
    const val BOTTOM_CENTER_DP = 12.5f
    const val HIT_HEIGHT_DP = 25f
    const val HIT_MARGIN_DP = 5f
    const val PRESS_MS = 350
    const val RELEASE_MS = 450

    fun width(density: Float, available: Float, dp: Int = 80) = min(available, density * dp)
    fun centerY(height: Float, density: Float) = height - min(BOTTOM_CENTER_DP * density, height / 2f)
}
