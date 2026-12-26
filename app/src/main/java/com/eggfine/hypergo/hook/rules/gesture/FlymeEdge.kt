package com.eggfine.hypergo.hook.rules.gesture

import com.eggfine.hypergo.hook.core.FlymeConfig
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.hypot
import kotlin.math.atan2

/** HyperOS can broadcast homekey when its launcher loses the corner stroke to our monitor. */
internal class CornerClaim {
    private var claimedAt: Long? = null

    fun mark(now: Long) { claimedAt = now }
    fun clear() { claimedAt = null }

    fun consumesClose(reason: String?, now: Long): Boolean {
        val start = claimedAt ?: return false
        clear()
        return reason == "homekey" && now - start in 0L..180L
    }
}

/** Coordinates are dp. Ignore straight swipes up, horizontal back swipes and the mBack strip. */
internal class FlymeEdge {
    enum class Kind { CORNER, INDEX }
    var right = false
        private set
    var pending: Kind? = null
        private set
    private var threshold = 50f
    private var x = 0f
    private var y = 0f

    fun begin(px: Float, py: Float, w: Float, h: Float, cfg: FlymeConfig, home: () -> Boolean): Boolean {
        right = px > w / 2
        val edge = if (right) w - px else px
        val bottom = h - py
        fun accepts(side: Int) = side == 0 || side == if (right) 2 else 1
        pending = when {
            edge < 0 || bottom < 0 || edge >= w / 2 - 60 || py < 42 -> null
            cfg.corners && accepts(cfg.cornerSide) && edge <= cfg.cornerSize && bottom <= cfg.cornerSize -> Kind.CORNER
            cfg.index && accepts(cfg.indexSide) && edge <= cfg.edgeWidth &&
                bottom > maxOf(48, cfg.cornerSize) && home() -> Kind.INDEX
            else -> null
        }
        threshold = cfg.cornerDistance.toFloat()
        x = px
        y = py
        return pending != null
    }

    fun move(px: Float, py: Float): Kind? {
        val kind = pending ?: return null
        val inward = (px - x) * if (right) -1 else 1
        val up = y - py
        val distance = hypot(inward, up)
        if (kind == Kind.CORNER && distance <= threshold) {
            if (distance >= 17 && (up < 0 || inward < 0 || min(up, inward) < .15f * distance)) cancel()
            return null
        }
        val activate = when (kind) {
            Kind.CORNER -> inward >= 9f && up >= 7f && min(inward, up) >= maxOf(inward, up) * .27f
            Kind.INDEX -> abs(up) >= 12f && abs(up) >= abs(inward) * 1.45f
        }
        if (activate || kind == Kind.CORNER || maxOf(abs(inward), abs(up)) > 21f) cancel()
        return kind.takeIf { activate }
    }

    fun cancel() { pending = null }
}

internal data class PanelPoint(val x: Float, val y: Float)

/**
 * ASAppGroupLayout of the Flyme launcher, in dp. The letter stands over a list of up to three lines that
 * follows the finger. Its five columns run away from the letters.
 */
internal class IndexGrid(
    private val width: Float, height: Float, icon: Float, private val right: Boolean, private val apps: Int, finger: Float
) {
    val column = min(icon + 16f, (width - SIDE - 4f) / 5f)
    val row = icon + 58f
    val lines = ((apps + 4) / 5).coerceAtLeast(1)
    val shown = min(min(lines, 3), ((height - HEAD - FOOT) / row).toInt()).coerceAtLeast(1)
    val top = (finger - 70f).coerceAtMost(height - HEAD - shown * row - FOOT).coerceAtLeast(0f)
    val listTop = top + HEAD
    val listBottom = listTop + shown * row
    /** How far the list can move. */
    val hidden = (lines - shown) * row
    val letter = PanelPoint(if (right) width - SIDE - 29f else SIDE + 29f, top + 25f)

    private fun x(i: Int) = (SIDE + (i % 5 + .5f) * column).let { if (right) width - it else it }
    /** The icon and its name rest at the foot of a cell. */
    fun icon(i: Int, icon: Float) = PanelPoint(x(i), listTop + (i / 5 + 1) * row - 20f - icon / 2)
    fun name(i: Int) = PanelPoint(x(i), listTop + (i / 5 + 1) * row - 8f)

    fun at(px: Float, py: Float, scroll: Float): Int {
        val along = (if (right) width - px else px) - SIDE
        if (along < 0f || along >= 5 * column || py < listTop || py >= listBottom) return -1
        val i = ((py - listTop + scroll) / row).toInt() * 5 + (along / column).toInt()
        return if (i < apps) i else -1
    }

    companion object {
        const val SIDE = 32f
        const val HEAD = 58f
        const val FOOT = 30f
    }
}

/** Icon centers in the curved corner shelf, starting at the vertical edge. */
internal fun cornerPoints(
    width: Float, height: Float, size: Float, count: Int, right: Boolean, landscape: Boolean = width > height
): List<PanelPoint> {
    // Flyme 12.7 GestureAppLauncher. Leave three degrees clear at each end on phones.
    val safe = if (landscape) 0.0 else 3.0
    val radius = min(if (landscape) 277f else 242f, min(width, height) - size * .62f).coerceAtLeast(0f)
    return List(count) { i ->
        val angle = if (landscape) 90.0 * (i + 1) / (count + 1) else safe + (90.0 - 2 * safe) * (i + .5) / count
        val radians = Math.toRadians(angle)
        val x = radius * sin(radians).toFloat()
        PanelPoint(if (right) width - x else x, height - radius * cos(radians).toFloat())
    }
}

internal fun cornerSelection(
    width: Float, height: Float, x: Float, y: Float, right: Boolean, points: List<PanelPoint>, size: Float, slop: Float
): Int {
    if (points.isEmpty()) return -1
    fun along(px: Float) = if (right) width - px else px
    val distance = hypot(along(x), height - y)
    val radius = hypot(along(points.first().x), height - points.first().y)
    val half = size / 2f + 3.25f
    if (distance < radius - half || distance > radius + half + slop) return -1
    val angle = atan2(along(x), height - y)
    val step = Math.PI.toFloat() / (4f * points.size)
    return points.indices.minByOrNull { abs(atan2(along(points[it].x), height - points[it].y) - angle) }
        ?.takeIf { abs(atan2(along(points[it].x), height - points[it].y) - angle) <= step } ?: -1
}

/** Unit step response of the 12.7 reachability spring. Time is normalized by the chosen duration. */
internal fun hoverFraction(t: Float): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    val omega = sqrt(220.0)
    val damping = .9
    val wd = omega * sqrt(1 - damping * damping)
    val time = .6 * t
    return (1 - exp(-damping * omega * time) * (cos(wd * time) + damping * omega / wd * sin(wd * time))).toFloat()
}

internal fun hoverStart(x: Float, y: Float, width: Float, height: Float, bar: Float) =
    x >= 60f && x <= width - 60f && y >= height * (5f / 6f) && y < height - bar

internal fun hoverEnd(dx: Float, dy: Float, elapsed: Long, velocityY: Float, reachedBar: Boolean) =
    reachedBar && elapsed in 0..600L && velocityY > -.4f && dy > 0 && abs(dx) < dy * 1.732051f

