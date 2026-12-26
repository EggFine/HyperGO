package com.eggfine.hypergo.alive

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.min

/** Puts an Alive wallpaper behind the lock screen and the home screen. */
class AliveWallpaperService : WallpaperService() {
    private val engines = mutableSetOf<AliveEngine>()

    override fun onCreateEngine(): Engine = AliveEngine()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        engines.forEach { it.onNight(newConfig) }
    }

    inner class AliveEngine : Engine() {
        private val settings = AliveSettings.of(this@AliveWallpaperService)
        private val stage = AliveStage(this@AliveWallpaperService)
        private val main = Handler(Looper.getMainLooper())
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private val keyguard = getSystemService(KeyguardManager::class.java)
        private val power = getSystemService(PowerManager::class.java)
        private val audio = getSystemService(AudioManager::class.java)
        private var attached = false
        private var colors: WallpaperColors? = null

        private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                "wallpaper" -> { stage.select(settings.wallpaper); follow(); loadColors() }
                "version" -> { stage.refresh(); loadColors() }
            }
        }

        private val screen = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> stage.show(AliveScene.AOD)
                    Intent.ACTION_SCREEN_ON -> stage.show(awakeScene())
                    Intent.ACTION_USER_PRESENT -> stage.show(AliveScene.UNLOCKED)
                }
            }
        }

        private val music = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                // The list changes a moment before the sound does.
                main.removeCallbacks(checkMusic)
                main.postDelayed(checkMusic, 300L)
            }
        }
        private val checkMusic = Runnable { stage.playing(audio.isMusicActive) }

        private val gravity = AliveTilt(this@AliveWallpaperService, stage)

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            engines += this
            onNight(resources.configuration)
            stage.select(settings.wallpaper)
            stage.show(if (isPreview) AliveScene.UNLOCKED else awakeScene(), animate = false)
            settings.listen(changes)
            if (!isPreview) {
                registerReceiver(screen, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }, Context.RECEIVER_NOT_EXPORTED)
            }
            loadColors()
        }

        override fun onDestroy() {
            engines -= this
            settings.ignore(changes)
            if (!isPreview) runCatching { unregisterReceiver(screen) }
            runCatching { audio.unregisterAudioPlaybackCallback(music) }
            gravity.stop()
            main.removeCallbacksAndMessages(null)
            scope.cancel()
            stage.release()
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            // The original draws at most this wide and lets the display scale it up.
            val short = min(width, height)
            if (short > RENDER_WIDTH) {
                val scale = RENDER_WIDTH.toFloat() / short
                holder.setFixedSize((width * scale).toInt(), (height * scale).toInt())
                return
            }
            if (attached) stage.detach()
            stage.attach(holder.surface, width, height)
            attached = true
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            stage.detach()
            attached = false
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            stage.visible(visible)
            if (visible && !isPreview && power.isInteractive) stage.show(awakeScene())
            follow(visible)
        }

        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            when (action) {
                "android.wallpaper.goingtosleep" -> stage.show(AliveScene.AOD)
                "android.wallpaper.wakingup" -> stage.show(awakeScene())
                "android.wallpaper.keyguardgoingaway" -> stage.show(AliveScene.UNLOCKED)
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        override fun onComputeColors(): WallpaperColors? = colors

        fun onNight(configuration: Configuration) =
            stage.dark(configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)

        private fun awakeScene() = if (keyguard.isKeyguardLocked) AliveScene.KEYGUARD else AliveScene.UNLOCKED

        /** Listens only to what the chosen wallpaper needs, and only while it is on the screen. */
        private fun follow(visible: Boolean = isVisible) {
            gravity.stop()
            runCatching { audio.unregisterAudioPlaybackCallback(music) }
            if (!visible) return
            when (settings.wallpaper.series) {
                AliveSeries.BUBBLE, AliveSeries.WORD -> gravity.start()
                AliveSeries.MUSIC -> {
                    audio.registerAudioPlaybackCallback(music, main)
                    checkMusic.run()
                }
                else -> Unit
            }
        }

        /** The system takes its accent colours from the wallpaper. */
        private fun loadColors() {
            scope.launch {
                val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                val still = AliveSnapshots.take(this@AliveWallpaperService, settings.wallpaper, AliveScene.UNLOCKED, dark, 108, 240)
                    ?: return@launch
                colors = WallpaperColors.fromBitmap(still)
                notifyColorsChanged()
            }
        }
    }

    companion object {
        private const val RENDER_WIDTH = 1080
    }
}
