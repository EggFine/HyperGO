package com.eggfine.hypergo.alive.scene

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import com.eggfine.hypergo.alive.gl.GlTexture
import java.io.File

/** A silent film whose frames arrive in [picture]. Needs a thread with a looper. */
internal class Film(file: File, private val fresh: () -> Unit) {
    val picture = GlTexture.film()
    val matrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    var aspect = 1200f / 2670f
        private set
    /** Whether there is anything to show yet. */
    var drawn = false
        private set
    var finished = false
        private set
    private val feed = SurfaceTexture(picture.id)
    private val surface = Surface(feed)
    private var player: MediaPlayer? = null
    var ready = false
        private set
    private var waiting = false
    /** What to do once the film is ready. */
    private var pending: (() -> Unit)? = null

    val playing: Boolean get() = ready && runCatching { player?.isPlaying }.getOrNull() == true
    val position: Long get() = if (ready) runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L else 0L

    init {
        feed.setOnFrameAvailableListener({ waiting = true; fresh() }, Handler(Looper.myLooper()!!))
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(file.path)
                setSurface(surface)
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) aspect = w.toFloat() / h }
                setOnPreparedListener { ready = true; pending?.invoke(); pending = null }
                setOnCompletionListener { finished = true; fresh() }
                setOnErrorListener { _, what, extra -> Log.w(TAG, "film error $what $extra"); ready = false; true }
                prepareAsync()
            }
        }.onFailure { Log.w(TAG, "film", it) }.getOrNull()
    }

    fun run(action: (MediaPlayer) -> Unit) {
        val player = player ?: return
        finished = false
        val safe = { runCatching { action(player) }.onFailure { Log.w(TAG, "film", it) }; Unit }
        if (ready) safe() else pending = safe
    }

    fun rest(at: Long) = run { if (it.isPlaying) it.pause(); it.seekTo(at, MediaPlayer.SEEK_CLOSEST) }

    fun startFrom(at: Long) = run { it.seekTo(at, MediaPlayer.SEEK_CLOSEST); it.start() }

    fun pause() {
        if (playing) runCatching { player?.pause() }
    }

    /** Takes over the newest frame. */
    fun update() {
        if (!waiting) return
        waiting = false
        feed.updateTexImage()
        feed.getTransformMatrix(matrix)
        drawn = true
    }

    fun release() {
        pending = null
        ready = false
        player?.release()
        player = null
        surface.release()
        feed.release()
    }

    private companion object {
        const val TAG = "HyperGoAlive"
    }
}
