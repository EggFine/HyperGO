package com.eggfine.hypergo.alive.scene

import android.content.Context
import com.eggfine.hypergo.alive.AliveSeries
import com.eggfine.hypergo.alive.AliveWallpaper
import com.eggfine.hypergo.alive.MusicColors
import com.eggfine.hypergo.alive.OriginalFiles

internal object Renderers {
    /** Needs a current GL context. */
    fun create(context: Context, wallpaper: AliveWallpaper): AliveRenderer {
        val variant = wallpaper.variant
        return when (wallpaper.series) {
            AliveSeries.COSMIC -> CosmicRenderer(SceneBook.of(context).scenes("cosmic", variant))
            AliveSeries.PHOENIX -> PhoenixRenderer(SceneBook.of(context).scenes("phoenix", variant))
            AliveSeries.BUBBLE -> BubbleRenderer(SceneBook.of(context).bubble(variant))
            AliveSeries.MUSIC -> MusicRenderer(variant) { MusicColors.shades(MusicColors.random(), variant != 2) }
            AliveSeries.FLOWER -> FilmRenderer(OriginalFiles.flower(context, variant))
            AliveSeries.PHOTO -> PhotoRenderer(context, PhotoSetup.of(context))
            AliveSeries.WORD -> WordRenderer(context, WordSetup.of(context))
        }
    }
}
