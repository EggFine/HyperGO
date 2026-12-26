package com.eggfine.hypergo.alive

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/** What the user chose for the wallpaper. The wallpaper runs inside the app, so plain storage is enough. */
class AliveSettings private constructor(context: Context) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences("alive_wallpaper", Context.MODE_PRIVATE)

    var wallpaper: AliveWallpaper
        get() = AliveCatalog.find(prefs.getString("wallpaper", null))
        set(value) = prefs.edit().putString("wallpaper", value.id).apply()

    /** Goes up whenever a photo or a text changes, so that old pictures are not shown again. */
    val version: Int get() = prefs.getInt("version", 0)

    fun int(key: String, default: Int = 0): Int = prefs.getInt(key, default)
    fun text(key: String, default: String = ""): String = prefs.getString(key, null) ?: default

    fun change(edit: SharedPreferences.Editor.() -> Unit) =
        prefs.edit().apply(edit).putInt("version", version + 1).apply()

    fun listen(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(listener)
    fun ignore(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object {
        @Volatile
        private var instance: AliveSettings? = null

        fun of(context: Context): AliveSettings = instance ?: synchronized(this) {
            instance ?: AliveSettings(context).also { instance = it }
        }

        /** Photos and films stay on the phone and out of backups. */
        fun folder(context: Context): File = File(context.applicationContext.noBackupFilesDir, "alive").apply { mkdirs() }
    }
}
