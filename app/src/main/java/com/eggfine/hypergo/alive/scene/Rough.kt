package com.eggfine.hypergo.alive.scene

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Gradient noise that repeats at its borders, for the rough glass. */
internal object Rough {
    /** Fine grain: three layers, each half as large and a little weaker. */
    fun grain(size: Int): ByteArray = levels(sum(size, intArrayOf(size / 8, size / 4, size / 2), .7f, 11), .5f, .29f)

    /** Clouds: large shapes with softer and softer detail. */
    fun clouds(size: Int): ByteArray = levels(sum(size, intArrayOf(5, 10, 20, 40, 80), .5f, 23), .509f, .136f)

    private fun levels(values: FloatArray, middle: Float, spread: Float): ByteArray {
        val mean = values.average().toFloat()
        val deviation = sqrt(values.sumOf { ((it - mean) * (it - mean)).toDouble() } / values.size).toFloat().coerceAtLeast(1e-6f)
        return ByteArray(values.size) { ((middle + spread * (values[it] - mean) / deviation).coerceIn(0f, 1f) * 255f + .5f).toInt().toByte() }
    }

    private fun sum(size: Int, cells: IntArray, gain: Float, seed: Int): FloatArray {
        val out = FloatArray(size * size)
        var weight = 1f
        cells.forEachIndexed { n, count ->
            val random = Random(seed + n)
            val slope = FloatArray(count * count * 2)
            for (i in 0 until count * count) {
                val angle = random.nextFloat() * 2f * PI.toFloat()
                slope[2 * i] = cos(angle)
                slope[2 * i + 1] = sin(angle)
            }
            for (y in 0 until size) {
                val v = (y + .5f) * count / size
                val row = floor(v).toInt()
                val fy = v - row
                val sy = fade(fy)
                for (x in 0 until size) {
                    val u = (x + .5f) * count / size
                    val column = floor(u).toInt()
                    val fx = u - column
                    val sx = fade(fx)
                    fun corner(dx: Int, dy: Int): Float {
                        val i = ((row + dy) % count * count + (column + dx) % count) * 2
                        return slope[i] * (fx - dx) + slope[i + 1] * (fy - dy)
                    }
                    val top = corner(0, 0) + (corner(1, 0) - corner(0, 0)) * sx
                    val bottom = corner(0, 1) + (corner(1, 1) - corner(0, 1)) * sx
                    out[y * size + x] += weight * (top + (bottom - top) * sy)
                }
            }
            weight *= gain
        }
        return out
    }

    private fun fade(t: Float) = t * t * t * (t * (t * 6f - 15f) + 10f)
}
