package com.eggfine.hypergo.alive.gl

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Points and triangles without any GL call, so tests can check them. */
internal class Shape(val position: FloatArray, val coord: FloatArray?, val index: ShortArray) {
    fun mesh() = GlMesh(position, coord, index)
}

internal object Shapes {
    /** The whole screen. The coordinate starts at the bottom left. */
    fun screen() = Shape(
        floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f),
        floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), shortArrayOf(0, 1, 2, 2, 3, 0)
    )

    /**
     * A ball of radius 1 whose pole looks along +z, open where [reach] ends (in radians from the
     * pole). [map] gives the texture coordinate from the distance to the pole and the direction.
     */
    fun ball(rings: Int, sides: Int, reach: Float = PI.toFloat(), map: ((Float, Float) -> Pair<Float, Float>)? = null): Shape {
        val points = (rings + 1) * (sides + 1)
        val position = FloatArray(points * 3)
        val coord = map?.let { FloatArray(points * 2) }
        var p = 0
        var c = 0
        for (ring in 0..rings) {
            val far = reach * ring / rings
            for (side in 0..sides) {
                val turn = 2f * PI.toFloat() * side / sides
                position[p++] = sin(far) * cos(turn)
                position[p++] = sin(far) * sin(turn)
                position[p++] = cos(far)
                if (coord != null) {
                    val (u, v) = map(far, turn)
                    coord[c++] = u
                    coord[c++] = v
                }
            }
        }
        val index = ShortArray(rings * sides * 6)
        var i = 0
        for (ring in 0 until rings) for (side in 0 until sides) {
            val a = ring * (sides + 1) + side
            val b = a + sides + 1
            for (n in intArrayOf(a, b, b + 1, b + 1, a + 1, a)) index[i++] = n.toShort()
        }
        return Shape(position, coord, index)
    }

    /** A flat strip of [columns] points per edge, centred on the origin. */
    fun strip(columns: Int, width: Float, height: Float): Shape {
        val position = FloatArray(columns * 6)
        val coord = FloatArray(columns * 4)
        for (i in 0 until columns) for (row in 0..1) {
            val n = i * 2 + row
            val x = i / (columns - 1f)
            position[n * 3] = (x - .5f) * width
            position[n * 3 + 1] = (row - .5f) * height
            coord[n * 2] = x
            coord[n * 2 + 1] = row.toFloat()
        }
        val index = ShortArray((columns - 1) * 6)
        for (i in 0 until columns - 1) {
            val a = i * 2
            intArrayOf(a, a + 2, a + 3, a + 3, a + 1, a).forEachIndexed { k, n -> index[i * 6 + k] = n.toShort() }
        }
        return Shape(position, coord, index)
    }
}
