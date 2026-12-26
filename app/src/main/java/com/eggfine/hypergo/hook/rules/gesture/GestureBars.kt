package com.eggfine.hypergo.hook.rules.gesture

import android.content.Context
import android.os.Looper
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.View
import com.eggfine.hypergo.hook.core.ReflectHelper
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap

/** The gesture bars (`NavigationHandle`) of the main display. Main thread only. */
internal object GestureBars {
    const val VIEW_CLASS = "com.android.systemui.navigationbar.gestural.NavigationHandle"

    val views: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    val current: View? get() = views.firstOrNull { it.isAttachedToWindow && it.isShown && it.alpha > .1f }
        ?: views.firstOrNull { it.isAttachedToWindow }

    /** An already committed hold must not turn into a second gesture. */
    var heldSince = -1L
    @Volatile var oneHanded = false
    var panelVisible = false
    var openPanel: ((FlymeEdge.Kind) -> Unit)? = null
    var toggleHover: (() -> Unit)? = null
}

/** HyperOS can replay DOWN/UP with the same down time when the launcher redirects a tap.
 * A cancelled stream has no completed UP, so its replacement DOWN must still get through.
 */
internal class CompletedTouch {
    private var device = 0
    private var time = -1L

    fun accept(deviceId: Int, downTime: Long, up: Boolean): Boolean {
        if (downTime <= 0L) return true
        if (time == downTime && device == deviceId) return false
        if (up) {
            device = deviceId
            time = downTime
        }
        return true
    }
}

/**
 * Touches of the main display, for features that react to gestures at its lower edge.
 *
 * The window of the gesture bar gets none, as the launcher recognises the gestures. So they are watched
 * through `InputMonitorCompat`, as SystemUI does elsewhere, and only while somebody listens. The launcher
 * claims a swipe for itself, which ends it for everybody else who watches. The exception are monitors whose
 * name ends in [KEEPS_TOUCHES] (`GestureMonitorSpyWindow`, HyperOS 4.0.6.0). Main thread only.
 */
internal object GestureTouches {
    /** `GestureMonitorSpyWindow` looks for it at the end of the name. */
    private const val KEEPS_TOUCHES = "MultiTaskSwitch"

    private val listeners = LinkedHashMap<String, (MotionEvent) -> Unit>()
    private val failed = mutableSetOf<String>()
    private var monitor: Any? = null

    /** Kept, as nothing else holds on to it. */
    private var receiver: Any? = null

    /** Only called once a deliberate edge gesture has crossed both direction and distance thresholds. */
    fun claim(): Boolean {
        val input = ReflectHelper.getFieldValue<Any>(monitor, "mInputMonitor") ?: return false
        val pilfer = ReflectHelper.findMethodExactOrR8(input.javaClass, "pilferPointers") ?: return false
        return runCatching { pilfer.invoke(input) }.onFailure {
            if (failed.add("claim")) android.util.Log.w("HyperGO-Gesture", "Unable to claim gesture", it)
        }.isSuccess
    }

    /** @param listener `null` to stop listening */
    fun listen(owner: String, classLoader: ClassLoader, listener: ((MotionEvent) -> Unit)?) {
        if (listener == null) {
            listeners.remove(owner)
            if (listeners.isEmpty()) stop()
        } else {
            if (monitor == null) start(classLoader)
            listeners[owner] = listener
        }
    }

    private fun start(classLoader: ClassLoader) {
        val completed = CompletedTouch()
        val monitorCls = classLoader.loadClass("com.android.systemui.shared.system.InputMonitorCompat")
        val listenerCls = classLoader.loadClass("com.android.systemui.shared.system.InputChannelCompat\$InputEventListener")
        val listener = Proxy.newProxyInstance(classLoader, arrayOf(listenerCls)) { proxy, method, args ->
            when (method.name) {
                "onInputEvent" -> {
                    (args?.getOrNull(0) as? MotionEvent)?.let { event ->
                        if (!completed.accept(event.deviceId, event.downTime, event.actionMasked == MotionEvent.ACTION_UP)) return@let
                        for ((name, each) in listeners.entries.toList()) runCatching { each(event) }.onFailure {
                            if (failed.add(name)) android.util.Log.w("HyperGO-Gesture", "Touch callback failed: $name", it)
                        }
                    }
                    null
                }
                "equals" -> proxy === args?.getOrNull(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "GestureTouches"
                else -> null
            }
        }
        val created = monitorCls.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .newInstance("hypergo-gestures-$KEEPS_TOUCHES", Display.DEFAULT_DISPLAY)
        receiver = ReflectHelper.invokeMethod(created, "getInputReceiver", Looper.getMainLooper(), Choreographer.getInstance(), listener)
        if (receiver == null) {
            ReflectHelper.invokeMethod(created, "dispose")
            error("Gesture input receiver unavailable")
        }
        monitor = created
    }

    private fun stop() {
        ReflectHelper.invokeMethod(receiver, "dispose")
        ReflectHelper.invokeMethod(monitor, "dispose")
        receiver = null
        monitor = null
    }
}

/** How far the finger is above the lower edge of the screen. */
internal fun MotionEvent.fromBottom(context: Context): Float =
    (context.getSystemService(android.view.WindowManager::class.java)?.maximumWindowMetrics?.bounds?.height() ?: 0) - rawY
