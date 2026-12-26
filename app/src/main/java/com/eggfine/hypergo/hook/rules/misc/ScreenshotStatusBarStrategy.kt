package com.eggfine.hypergo.hook.rules.misc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

/** HyperOS Screenshot 1.6.3.47 already excludes the StatusBar surface for work profiles. */
class ScreenshotStatusBarStrategy : HookStrategy {
    override val id = "screenshot_status_bar"
    override val targetPackage = "com.miui.screenshot"

    override fun isEnabled(config: HookConfigStore) =
        config.moduleEnabled && config.system.utilitiesIme.hideStatusBarInScreenshots

    override fun install(
        module: XposedModule, classLoader: ClassLoader, config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val owner = ReflectHelper.loadClassOrNull(
            classLoader, "com.miui.screenshot.core.util.DisplayCapture", module
        ) ?: return emptyList()
        val capture = ReflectHelper.findMethodExactOrR8(
            owner, "captureDisplay", Context::class.java, Int::class.javaPrimitiveType!!,
            Rect::class.java, Array<String>::class.java
        )?.takeIf { Modifier.isStatic(it.modifiers) && it.returnType == Bitmap::class.java } ?: return emptyList()
        val once = ReflectHelper.findFieldOrNull(owner, "onceExcludeLayer")
            ?.takeIf { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
        return listOfNotNull(ReflectHelper.hookSafe(module, id, capture) { chain ->
            if (!isEnabled(config)) return@hookSafe chain.proceed()
            val display = chain.getArg(1) as? Int ?: return@hookSafe chain.proceed()
            val rect = chain.getArg(2)
            val extra = chain.getArg(3) as? Array<*>
            if (!isStandardScreenshot(display, rect, extra, once?.get(null))) return@hookSafe chain.proceed()
            // The host appends this list to its own exclusions. No bitmap copy, crop or change to the display.
            chain.proceed(arrayOf(chain.getArg(0), display, rect, arrayOf("StatusBar")))
        })
    }
}

// Long captures supply their own exclusion list. Partial captures use a region or a one-shot layer.
internal fun isStandardScreenshot(display: Int, rect: Any?, extra: Array<*>?, once: Any?) =
    display == 0 && rect == null && extra.isNullOrEmpty() && once == null
