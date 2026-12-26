package com.eggfine.hypergo.alive

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** Finds three colours of a photo that are easy to tell apart. */
internal object PhotoColors {
    private const val COUNT = 16

    /** How far apart two colours have to be, in CIE Lab. */
    private const val APART = 20f

    /** [pixels] are plain RGB values. The first colour is the most frequent one. */
    fun three(pixels: IntArray): IntArray {
        val found = palette(pixels)
        val first = found.firstOrNull() ?: 0x808080
        val second = found.firstOrNull { distance(it, first) > APART }
        val third = second?.let { two ->
            found.drop(found.indexOf(two) + 1).firstOrNull { distance(it, first) > APART && distance(it, two) > APART }
        }
        if (second != null && third != null) return intArrayOf(first, second, third)
        // A photo of a single tone gives three shades of it.
        val light = MusicColors.hsl(first)[2]
        val from = if (light > .8f) -.4f else if (light < .2f) 0f else -.2f
        return IntArray(3) { MusicColors.shift(first, 0f, from + .2f * it) }
    }

    /** The colours of the photo, the most frequent first. Boxes in colour space are halved at their middle. */
    fun palette(pixels: IntArray): List<Int> {
        if (pixels.isEmpty()) return emptyList()
        val count = HashMap<Int, Int>()
        for (pixel in pixels) count.merge(pixel shr 3 and 0x1f1f1f, 1, Int::plus)
        val boxes = arrayListOf(Box(count.entries.map { it.key to it.value }))
        while (boxes.size < COUNT) {
            val box = boxes.filter { it.colors.size > 1 }.maxByOrNull { it.volume } ?: break
            boxes.remove(box)
            boxes += box.halves()
        }
        return boxes.sortedByDescending { it.population }.map { it.average }
    }

    private class Box(val colors: List<Pair<Int, Int>>) {
        val population = colors.sumOf { it.second }
        private val spans = intArrayOf(16, 8, 0).map { shift ->
            shift to colors.maxOf { part(it.first, shift) } - colors.minOf { part(it.first, shift) }
        }
        val volume = spans.fold(1) { all, (_, span) -> all * (span + 1) }

        val average: Int get() {
            fun mean(shift: Int) = colors.sumOf { part(it.first, shift).toLong() * it.second }.toFloat() / population
            fun wide(value: Float) = (value * 255f / 31f + .5f).toInt().coerceIn(0, 255)
            return wide(mean(16)) shl 16 or (wide(mean(8)) shl 8) or wide(mean(0))
        }

        fun halves(): List<Box> {
            val shift = spans.maxBy { it.second }.first
            val sorted = colors.sortedBy { part(it.first, shift) }
            var sum = 0
            var at = 0
            while (at < sorted.size - 1) {
                sum += sorted[at++].second
                if (sum >= population / 2) break
            }
            return listOf(Box(sorted.subList(0, at)), Box(sorted.subList(at, sorted.size)))
        }

        private fun part(color: Int, shift: Int) = color shr shift and 31
    }

    fun distance(a: Int, b: Int): Float {
        val (l1, a1, b1) = lab(a)
        val (l2, a2, b2) = lab(b)
        return sqrt((l1 - l2) * (l1 - l2) + (a1 - a2) * (a1 - a2) + (b1 - b2) * (b1 - b2))
    }

    private fun lab(color: Int): FloatArray {
        fun linear(shift: Int): Float {
            val c = (color shr shift and 255) / 255f
            return if (c < .04045f) c / 12.92f else ((c + .055f) / 1.055f).pow(2.4f)
        }
        val r = linear(16)
        val g = linear(8)
        val b = linear(0)
        fun f(t: Float) = if (t > .008856f) cbrt(t) else (903.3f * t + 16f) / 116f
        val x = f((.4124f * r + .3576f * g + .1805f * b) / .95047f)
        val y = f(.2126f * r + .7152f * g + .0722f * b)
        val z = f((.0193f * r + .1192f * g + .9505f * b) / 1.08883f)
        return floatArrayOf(116f * y - 16f, 500f * (x - y), 200f * (y - z))
    }
}
