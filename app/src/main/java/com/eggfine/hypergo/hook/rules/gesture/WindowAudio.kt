package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import com.eggfine.hypergo.hook.core.ReflectHelper

/** Temporary per-player attenuation. Do not change stream volume or the user's stored sound-assistant mix. */
internal class WindowAudio(context: Context, private val main: Handler) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val muted = mutableMapOf<Int, Int>()
    private data class Player(val proxy: Any, val uid: Int, val original: Float)
    private val players = mutableMapOf<Int, Player>()
    private val packages = mutableMapOf<Int, String>()
    private val changes = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            runCatching { applyTo(configs.orEmpty()) }
        }
    }

    fun isMuted(task: Int) = task in muted

    fun toggle(task: Int, uid: Int, pkg: String): Boolean {
        if (isMuted(task)) { release(task); return true }
        if (uid < 10000 || audio == null) return false
        return runCatching {
            if (muted.isEmpty()) audio.registerAudioPlaybackCallback(changes, main)
            muted[task] = uid
            packages[uid] = pkg
            applyTo(audio.activePlaybackConfigurations)
            true
        }.getOrElse { release(task); false }
    }

    private fun applyTo(configs: List<AudioPlaybackConfiguration>) {
        val present = mutableSetOf<Int>()
        for (c in configs) {
            val uid = ReflectHelper.invokeMethod(c, "getClientUid") as? Int ?: continue
            if (uid !in muted.values || c.audioAttributes.usage !in MEDIA) continue
            val id = ReflectHelper.invokeMethod(c, "getPlayerInterfaceId") as? Int ?: continue
            present.add(id)
            if (players[id]?.uid == uid) continue
            val proxy = ReflectHelper.invokeMethod(c, "getPlayerProxy") ?: continue
            val original = (ReflectHelper.invokeMethod(audio, "getPlayerVolume", packages[uid]) as? Float)
                ?.takeIf { it in 0f..1f } ?: 1f
            val set = ReflectHelper.findMethodExactOrR8(proxy.javaClass, "setVolume", Float::class.javaPrimitiveType!!) ?: continue
            set.invoke(proxy, 0f)
            players[id] = Player(proxy, uid, original)
        }
        restore { id, p -> id !in present || p.uid !in muted.values }
    }

    private fun restore(predicate: (Int, Player) -> Boolean) {
        players.entries.removeAll { (id, player) ->
            if (!predicate(id, player)) return@removeAll false
            ReflectHelper.invokeMethod(player.proxy, "setVolume", player.original)
            true
        }
    }

    fun release(task: Int) {
        val uid = muted.remove(task) ?: return
        if (uid !in muted.values) {
            restore { _, p -> p.uid == uid }
            packages.remove(uid)
        }
        if (muted.isEmpty()) runCatching { audio?.unregisterAudioPlaybackCallback(changes) }
    }

    fun clear() { muted.keys.toList().forEach(::release) }

    private companion object {
        val MEDIA = setOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME)
    }
}
