package com.example.ui.render3d

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.TextureView
import java.util.ArrayDeque

/**
 * EGL 3.0 backed TextureView that renders asynchronously inside the regular Compose/View
 * RenderNode hierarchy instead of punching a separate SurfaceView layer. Eliminates Android 14–16
 * SurfaceSyncGroup transaction-ready timeouts when embedded in Jetpack Compose AndroidView.
 */
open class EglTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var rendererRef: GLSurfaceView.Renderer? = null
    private var onReleaseGlRef: (() -> Unit)? = null
    private var renderThread: GlRenderThread? = null
    private val rendererLock = Any()

    @Volatile
    private var paused = false

    @Volatile
    private var targetFrameMs = DEFAULT_TARGET_FRAME_MS

    fun setTargetFrameIntervalMs(intervalMs: Long) {
        val clamped = intervalMs.coerceIn(16L, 250L)
        val prev = targetFrameMs
        targetFrameMs = clamped
        if (clamped < prev) {
            renderThread?.wakeNow()
        }
    }

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    fun setRenderer(renderer: GLSurfaceView.Renderer, onReleaseGl: (() -> Unit)? = null) {
        rendererRef = renderer
        onReleaseGlRef = onReleaseGl
        val st = surfaceTexture
        if (isAvailable && st != null && renderThread == null) {
            startThread(st, width.coerceAtLeast(1), height.coerceAtLeast(1))
        }
    }

    open fun onPause() {
        paused = true
        renderThread?.setPaused(true)
    }

    open fun onResume() {
        paused = false
        val t = renderThread
        if (t != null) {
            t.setPaused(false)
        } else {
            val st = surfaceTexture
            if (isAvailable && st != null && rendererRef != null) {
                startThread(st, width.coerceAtLeast(1), height.coerceAtLeast(1))
            }
        }
    }

    fun queueEvent(event: Runnable) {
        renderThread?.queueEvent(event)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (rendererRef != null) {
            startThread(surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.onSurfaceSizeChanged(width.coerceAtLeast(1), height.coerceAtLeast(1))
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val t = renderThread
        renderThread = null
        if (t != null) {
            // Non-blocking shutdown: GL thread releases GL resources, EGL surface/context,
            // and the SurfaceTexture itself without ever stalling the main thread.
            t.requestExitAndReleaseSurface()
            return false
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        // Rendered frames are already composited directly by HWUI.
    }

    override fun onDetachedFromWindow() {
        val t = renderThread
        renderThread = null
        t?.requestExitAndReleaseSurface()
        super.onDetachedFromWindow()
    }

    private fun startThread(surface: SurfaceTexture, width: Int, height: Int) {
        val renderer = rendererRef ?: return
        renderThread?.requestExitAndReleaseSurface()
        val t = GlRenderThread(
            surfaceTexture = surface,
            initialWidth = width,
            initialHeight = height,
            renderer = renderer,
            onReleaseGl = onReleaseGlRef,
            rendererLock = rendererLock,
            initiallyPaused = paused,
            targetFrameMsProvider = { targetFrameMs }
        )
        renderThread = t
        t.start()
    }

    private class GlRenderThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int,
        private val renderer: GLSurfaceView.Renderer,
        private val onReleaseGl: (() -> Unit)?,
        private val rendererLock: Any,
        initiallyPaused: Boolean,
        private val targetFrameMsProvider: () -> Long
    ) : Thread("ironcrown-gl") {

        private val lock = Object()
        private val events = ArrayDeque<Runnable>()

        private var width = initialWidth
        private var height = initialHeight
        private var appliedBufferW = 0
        private var appliedBufferH = 0
        private var sizeChanged = true
        private var isPaused = initiallyPaused
        private var shouldExit = false
        private var releaseSurfaceOnExit = false

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        fun setPaused(paused: Boolean) {
            synchronized(lock) {
                isPaused = paused
                lock.notifyAll()
            }
        }

        fun wakeNow() {
            synchronized(lock) {
                lock.notifyAll()
            }
        }

        fun onSurfaceSizeChanged(newWidth: Int, newHeight: Int) {
            synchronized(lock) {
                if (width != newWidth || height != newHeight) {
                    width = newWidth
                    height = newHeight
                    sizeChanged = true
                    lock.notifyAll()
                }
            }
        }

        fun queueEvent(event: Runnable) {
            synchronized(lock) {
                if (!shouldExit) {
                    events.addLast(event)
                    lock.notifyAll()
                }
            }
        }

        fun requestExitAndReleaseSurface() {
            synchronized(lock) {
                shouldExit = true
                releaseSurfaceOnExit = true
                lock.notifyAll()
            }
        }

        override fun run() {
            try {
                priority = (NORM_PRIORITY - 3).coerceAtLeast(MIN_PRIORITY)
                // Let AndroidView attach and HWUI commit its initial SurfaceSyncGroup frame cleanly.
                synchronized(lock) {
                    if (!shouldExit) lock.wait(260L)
                }
                if (shouldExit) return
                Thread.yield()
                if (!initEgl()) return
                synchronized(rendererLock) {
                    renderer.onSurfaceCreated(null, null)
                }

                while (true) {
                    var w: Int
                    var h: Int
                    var doResize: Boolean
                    var drainedEvents: ArrayList<Runnable>? = null

                    synchronized(lock) {
                        while (!shouldExit && isPaused && events.isEmpty()) {
                            lock.wait()
                        }
                        if (shouldExit) break
                        if (events.isNotEmpty()) {
                            val list = ArrayList<Runnable>(events.size)
                            while (events.isNotEmpty()) {
                                list.add(events.removeFirst())
                            }
                            drainedEvents = list
                        }
                        w = width
                        h = height
                        doResize = sizeChanged
                        sizeChanged = false
                    }

                    if (drainedEvents != null) {
                        for (i in 0 until drainedEvents.size) {
                            try {
                                drainedEvents[i].run()
                            } catch (t: Throwable) {
                                Log.e(TAG, "Queued GL event failed", t)
                            }
                        }
                    }

                    if (doResize && appliedBufferW != 0 && (appliedBufferW != w || appliedBufferH != h)) {
                        // Yield on real window resize so wmsSync SurfaceSyncGroup finishes before FBO realloc.
                        synchronized(lock) {
                            if (!shouldExit) lock.wait(120L)
                        }
                        if (shouldExit) break
                    }

                    val frameStartNs = System.nanoTime()

                    synchronized(rendererLock) {
                        if (doResize) {
                            if (appliedBufferW != w || appliedBufferH != h) {
                                try {
                                    surfaceTexture.setDefaultBufferSize(w, h)
                                    appliedBufferW = w
                                    appliedBufferH = h
                                } catch (_: Throwable) {
                                }
                            }
                            renderer.onSurfaceChanged(null, w, h)
                        }

                        renderer.onDrawFrame(null)
                    }

                    if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                        val err = EGL14.eglGetError()
                        if (err == EGL14.EGL_CONTEXT_LOST || err == EGL14.EGL_BAD_SURFACE || err == EGL14.EGL_BAD_NATIVE_WINDOW) {
                            Log.w(TAG, "EGL swap ended with error 0x${err.toString(16)}; stopping GL thread")
                            break
                        }
                    }

                    // Cap render cadence to a fixed 30 FPS target (33 ms) so both campaign and battle
                    // stay smooth and cool, while backing off further on slow/software frames.
                    val elapsedMs = (System.nanoTime() - frameStartNs) / 1_000_000L
                    val frameCapMs = targetFrameMsProvider()
                    val remainingMs = if (elapsedMs > 40L) {
                        Thread.yield()
                        maxOf((elapsedMs / 2L).coerceIn(16L, 220L), frameCapMs - elapsedMs)
                    } else if (elapsedMs < frameCapMs) {
                        (frameCapMs - elapsedMs).coerceAtLeast(1L)
                    } else {
                        0L
                    }
                    if (remainingMs > 0L) {
                        synchronized(lock) {
                            if (!shouldExit && !isPaused && events.isEmpty() && !sizeChanged) {
                                lock.wait(remainingMs)
                            }
                        }
                    }
                }
            } catch (_: InterruptedException) {
            } catch (t: Throwable) {
                Log.e(TAG, "GL render loop crashed", t)
            } finally {
                drainEventsSafely()
                releaseGlAndEgl()
            }
        }

        private fun initEgl(): Boolean {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                Log.e(TAG, "eglGetDisplay failed")
                return false
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                Log.e(TAG, "eglInitialize failed")
                return false
            }

            val candidateConfigs = chooseEglConfigs(eglDisplay)
            if (candidateConfigs.isEmpty()) {
                Log.e(TAG, "No matching EGLConfig found for TextureView")
                return false
            }

            // TextureView already configures the initial SurfaceTexture buffer size prior to listener callback.
            appliedBufferW = width
            appliedBufferH = height

            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            var initialized = false
            for (config in candidateConfigs) {
                val ctxAttribsEs3 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
                var ctx = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribsEs3, 0)
                if (ctx == EGL14.EGL_NO_CONTEXT) {
                    val ctxAttribsEs2 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                    ctx = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribsEs2, 0)
                }
                if (ctx == EGL14.EGL_NO_CONTEXT) continue

                val surf = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, surfAttribs, 0)
                if (surf == EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroyContext(eglDisplay, ctx)
                    continue
                }
                if (!EGL14.eglMakeCurrent(eglDisplay, surf, surf, ctx)) {
                    EGL14.eglDestroySurface(eglDisplay, surf)
                    EGL14.eglDestroyContext(eglDisplay, ctx)
                    continue
                }
                eglContext = ctx
                eglSurface = surf
                initialized = true
                break
            }
            if (!initialized) {
                Log.e(TAG, "Failed to initialize EGL context/surface: 0x${EGL14.eglGetError().toString(16)}")
                return false
            }
            EGL14.eglSwapInterval(eglDisplay, 1)
            return true
        }

        private fun chooseEglConfigs(display: EGLDisplay): List<EGLConfig> {
            // Single-sampled TextureView surface avoids costly MSAA resolves and SurfaceSyncGroup stalls;
            // the 3D pipeline already renders into an offscreen linear HDR FBO with full-res FXAA 3.11.
            val candidates = arrayOf(
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 24,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_NONE
                ),
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_NONE
                )
            )
            val result = ArrayList<EGLConfig>(candidates.size)
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            for (spec in candidates) {
                if (EGL14.eglChooseConfig(display, spec, 0, configs, 0, 1, numConfig, 0) &&
                    numConfig[0] > 0 && configs[0] != null
                ) {
                    result.add(configs[0]!!)
                }
            }
            return result
        }

        private fun drainEventsSafely() {
            while (true) {
                val ev = synchronized(lock) { events.pollFirst() } ?: break
                try {
                    ev.run()
                } catch (_: Throwable) {
                }
            }
        }

        private fun releaseGlAndEgl() {
            val hasCurrent = eglDisplay != EGL14.EGL_NO_DISPLAY &&
                eglContext != EGL14.EGL_NO_CONTEXT &&
                eglSurface != EGL14.EGL_NO_SURFACE
            if (hasCurrent) {
                try {
                    EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    synchronized(rendererLock) {
                        onReleaseGl?.invoke()
                    }
                } catch (_: Throwable) {
                }
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    eglSurface = EGL14.EGL_NO_SURFACE
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                    eglContext = EGL14.EGL_NO_CONTEXT
                }
                // Do not call eglTerminate() on EGL_DEFAULT_DISPLAY because HWUI shares it.
            }
            if (releaseSurfaceOnExit) {
                try {
                    surfaceTexture.release()
                } catch (_: Throwable) {
                }
            }
        }

        private companion object {
            const val TAG = "EglTextureView"
            const val EGL_OPENGL_ES3_BIT = 0x0040
        }
    }

    private companion object {
        const val DEFAULT_TARGET_FRAME_MS = 33L
    }
}
