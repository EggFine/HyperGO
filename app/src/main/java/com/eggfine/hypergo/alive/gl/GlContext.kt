package com.eggfine.hypergo.alive.gl

import android.graphics.Bitmap
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One GL context with at most one surface. Lives on a single thread. */
internal class GlContext {
    private val display: EGLDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private var surface: EGLSurface = EGL_NO_SURFACE

    val ready: Boolean get() = surface != EGL_NO_SURFACE

    init {
        val version = IntArray(2)
        check(eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
        config = choose(4) ?: choose(0) ?: error("no EGL config")
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE), 0)
        check(context != EGL_NO_CONTEXT) { "eglCreateContext " + eglGetError() }
    }

    private fun choose(samples: Int): EGLConfig? {
        val wanted = intArrayOf(
            EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL_SURFACE_TYPE, EGL_WINDOW_BIT or EGL_PBUFFER_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 16,
            EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL_SAMPLES, samples, EGL_NONE
        )
        val found = arrayOfNulls<EGLConfig>(32)
        val count = IntArray(1)
        if (!eglChooseConfig(display, wanted, 0, found, 0, found.size, count, 0)) return null
        // Without alpha where possible: the picture is always opaque.
        val value = IntArray(1)
        return found.take(count[0]).filterNotNull().minByOrNull {
            eglGetConfigAttrib(display, it, EGL_ALPHA_SIZE, value, 0)
            value[0]
        }
    }

    fun window(target: Surface): Boolean = enter(eglCreateWindowSurface(display, config, target, intArrayOf(EGL_NONE), 0))

    fun picture(width: Int, height: Int): Boolean =
        enter(eglCreatePbufferSurface(display, config, intArrayOf(EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE), 0))

    private fun enter(next: EGLSurface?): Boolean {
        leave()
        if (next == null || next == EGL_NO_SURFACE) return false
        surface = next
        if (eglMakeCurrent(display, next, next, context)) return true
        leave()
        return false
    }

    fun leave() {
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface)
        surface = EGL_NO_SURFACE
    }

    fun swap(): Boolean = eglSwapBuffers(display, surface)

    fun delete() {
        leave()
        eglDestroyContext(display, context)
        eglReleaseThread()
        eglTerminate(display)
    }

    /** What was just drawn into a [picture]. */
    fun read(width: Int, height: Int): Bitmap {
        val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
        val line = ByteArray(width * 4)
        val flipped = ByteBuffer.allocateDirect(width * height * 4)
        for (row in height - 1 downTo 0) {
            pixels.position(row * line.size)
            pixels.get(line)
            for (i in 3 until line.size step 4) line[i] = -1
            flipped.put(line)
        }
        flipped.position(0)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(flipped) }
    }
}
