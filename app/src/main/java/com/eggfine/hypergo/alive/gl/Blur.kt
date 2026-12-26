package com.eggfine.hypergo.alive.gl

import kotlin.math.ceil
import kotlin.math.max

/** Softens a picture. Strong blurs work on a smaller copy, which nobody can tell apart. */
internal class Blur(private val screen: GlMesh) {
    private val program = GlProgram(Shaders.SCREEN_VERTEX, Shaders.BLUR)
    private var across: GlTarget? = null
    private var down: GlTarget? = null

    /** [sigma] is in pixels of [source]. The result stays valid until the next call. */
    fun of(source: GlTexture, sigma: Float): GlTexture {
        if (sigma < .4f) return source
        var level = 0
        while (sigma / (1 shl level) > 4f && level < 5) level++
        val part = 1 shl level
        val width = max(1, source.width / part)
        val height = max(1, source.height / part)
        if (across?.texture?.width != width || across?.texture?.height != height) {
            free()
            across = GlTarget(width, height)
            down = GlTarget(width, height)
        }
        if (level > 0) source.shrinkable()
        val soft = sigma / part
        val reach = ceil(soft * 3f).coerceAtMost(12f)
        program.use()
        program.set("uSoft", 1f / (2f * soft * soft), reach)
        across!!.draw {
            program.texture("uPicture", source)
            program.set("uStep", 1f / width, 0f)
            program.set("uLevel", level.toFloat())
            screen.draw()
        }
        down!!.draw {
            program.texture("uPicture", across!!.texture)
            program.set("uStep", 0f, 1f / height)
            program.set("uLevel", 0f)
            screen.draw()
        }
        return down!!.texture
    }

    private fun free() {
        across?.delete()
        down?.delete()
        across = null
        down = null
    }

    fun delete() {
        free()
        program.delete()
    }
}
