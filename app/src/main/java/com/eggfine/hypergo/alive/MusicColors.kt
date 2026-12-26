package com.eggfine.hypergo.alive

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Colours for the music wallpaper: always three that go together. */
internal object MusicColors {
    /** Two colours each. The third one is mixed from them. */
    private const val PAIRS = "A1C4FDC2E9FB FFECD2FCB69F D9AFD997D9E1 F6D365FDA085 FF9A9EFAD0C4 FBC2EBA6C1EE E0C3FC8EC5FC 6A85B6BAC8E0 " +
        "A3BDED6991C7 F83600F9D423 603813B29F94 0575E6021B79 DCE35B45B649"

    private const val TRIPLES = "C6FFDDFBD786F7797D A8C0C098D0B0489060 3838607880A0B0B8D0 E8A068B04828702810 949BA6D9A38F8C4D3F " +
        "5902128C0327BF214B 5B2D00D98500814100 D0C098D89038E0B070 C8B0D0584868987898 B0B0D83020708880D0 " +
        "A8B0C06078A0203060 684030A88068B77250 704820403018B88038 B0D898D84840E88070 C87860F0C0A088A8D0 " +
        "809830406000B0C880 A8E80800600018C000 F04000E89808F0D008 F06810F8A848984800 388038285828359A35 " +
        "F86830F03838C83068 88A050406828C8D098 E09010A85000E0B050 E88860604860888098 680000A81020B05038 " +
        "F0D8E0D86058B8E0D8 501808984018D87830 F0E0E0C04010F0C868 E84010F89030F8B868 F08018F0A860B83000 " +
        "A8A858687040283818 E8B0B0B82830E87870 5880F0283888A8C0F0 704020B88038D8B870 C06840882810E0A070 " +
        "F8C0B0D8D0D8E87850 0868C8A0D0F058A8E8 A8C8F00040A088A8F0 B8D8F84890C8102870 A8B8D80840B05080D0 " +
        "88B8E05888E02088D8 88B8E05888E00000A0 A0C0D84088F00860E8 D0E0F80028506878F8 50A8F80060D880C8F8 " +
        "50A0F81868F80028F8 98C0F868A0F80860F8 8888D888C0E80898D0 C8E0F088A8C8B098A0 F08808F0C8E8B818A8 " +
        "303890F8A808D0E8F8 207808C0D0B078C038 1040C0D8E0F85878F0 60B000388000A8E028 F87040E8B070D0C8B8 " +
        "A890E0C8D0F01048E0 D0D8F8F0A8A8E83830 C0D0E87088C02050A0"

    val sets: List<IntArray> = PAIRS.split(' ').map { text ->
        val (a, b) = colors(text)
        intArrayOf(a, b, between(a, b))
    } + TRIPLES.split(' ').map { colors(it).toIntArray() }

    fun random(random: Random = Random): IntArray = sets[random.nextInt(sets.size)]

    /** Three colours for the flat look, or three pairs from dark to light for the shaded one. */
    fun shades(colors: IntArray, paired: Boolean): FloatArray {
        val out = ArrayList<Float>(18)
        for (color in colors) {
            if (paired) shift(color, .1f, -.1f).rgb().forEach(out::add)
            color.rgb().forEach(out::add)
        }
        return out.toFloatArray()
    }

    private fun colors(text: String) = text.chunked(6).map { it.toInt(16) }

    private fun between(a: Int, b: Int): Int {
        fun part(shift: Int) = (((a shr shift and 255) + (b shr shift and 255)) / 2) shl shift
        val middle = part(16) or part(8) or part(0)
        return shift(middle, .1f, if (hsl(middle)[2] > .5f) -.1f else .1f)
    }

    fun Int.rgb() = floatArrayOf((this shr 16 and 255) / 255f, (this shr 8 and 255) / 255f, (this and 255) / 255f)

    fun shift(color: Int, saturation: Float, light: Float): Int {
        val (h, s, l) = hsl(color)
        return rgb(h, (s + saturation).coerceIn(0f, 1f), (l + light).coerceIn(0f, 1f))
    }

    fun hsl(color: Int): FloatArray {
        val (r, g, b) = color.rgb()
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val span = high - low
        val light = (high + low) / 2f
        if (span < 1e-6f) return floatArrayOf(0f, 0f, light)
        val hue = when (high) {
            r -> ((g - b) / span).mod(6f)
            g -> (b - r) / span + 2f
            else -> (r - g) / span + 4f
        }
        return floatArrayOf(hue * 60f, span / (1f - abs(2f * light - 1f)), light)
    }

    fun rgb(hue: Float, saturation: Float, light: Float): Int {
        val a = saturation * min(light, 1f - light)
        fun part(n: Int): Int {
            val k = (n + hue / 30f).mod(12f)
            return ((light - a * max(-1f, min(min(k - 3f, 9f - k), 1f))) * 255f + .5f).toInt()
        }
        return part(0) shl 16 or (part(8) shl 8) or part(4)
    }
}
