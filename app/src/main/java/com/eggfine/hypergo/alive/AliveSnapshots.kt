package com.eggfine.hypergo.alive

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.opengl.GLES30
import android.util.Log
import android.util.LruCache
import com.eggfine.hypergo.alive.gl.GlContext
import com.eggfine.hypergo.alive.scene.Renderers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Still pictures of the wallpapers, drawn by the same code as the moving ones. */
object AliveSnapshots {
    private data class Key(val id: String, val scene: AliveScene, val dark: Boolean, val width: Int, val height: Int, val version: Int)

    private val worker = Executors.newSingleThreadExecutor { Thread(it, "HyperGoAliveStill") }.asCoroutineDispatcher()
    private val cache = object : LruCache<Key, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap) = value.byteCount
    }

    suspend fun take(
        context: Context, wallpaper: AliveWallpaper, scene: AliveScene, dark: Boolean, width: Int, height: Int
    ): Bitmap? {
        val key = Key(wallpaper.id, scene, dark, width, height, AliveSettings.of(context).version)
        cache[key]?.let { return it }
        return withContext(worker) {
            cache[key] ?: runCatching {
                if (wallpaper.series == AliveSeries.FLOWER) film(context, wallpaper, scene, width, height)
                else draw(context, wallpaper, scene, dark, width, height)
            }.onFailure { Log.w("HyperGoAlive", "still", it) }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    private fun draw(context: Context, wallpaper: AliveWallpaper, scene: AliveScene, dark: Boolean, width: Int, height: Int): Bitmap? {
        val gl = GlContext()
        try {
            if (!gl.picture(width, height)) return null
            val renderer = Renderers.create(context.applicationContext, wallpaper)
            try {
                renderer.resize(width, height)
                renderer.playing(true)
                renderer.show(scene, dark, false)
                // Early on, the relief of the profile looks most like a face.
                repeat(4) { renderer.advance(.1f, 1f) }
                GLES30.glViewport(0, 0, width, height)
                GLES30.glClearColor(0f, 0f, 0f, 1f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
                renderer.draw()
                return gl.read(width, height)
            } finally {
                renderer.delete()
            }
        } finally {
            gl.delete()
        }
    }

    private fun film(context: Context, wallpaper: AliveWallpaper, scene: AliveScene, width: Int, height: Int): Bitmap? {
        val file = OriginalFiles.flower(context, wallpaper.variant)
        if (!file.isFile) return null
        val source = MediaMetadataRetriever()
        try {
            source.setDataSource(file.path)
            val at = when (scene) { AliveScene.AOD -> 400_000L; AliveScene.KEYGUARD -> 3_700_000L; AliveScene.UNLOCKED -> 7_200_000L }
            return source.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST, width, height)
        } finally {
            source.release()
        }
    }
}
