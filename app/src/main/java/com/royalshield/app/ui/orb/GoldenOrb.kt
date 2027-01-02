package com.royalshield.app.ui.orb

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

internal object GoldenOrbMath {
    const val LAT_STEPS = 96
    const val LON_STEPS = 192
    const val PARTICLE_COUNT = LAT_STEPS * LON_STEPS // 18,432
    const val BASE_RADIUS = 236.0
    const val VIEW_EXTENT = 660.0
    const val HALF_EXTENT = VIEW_EXTENT / 2.0 // 330.0
    const val CYCLE_SECONDS = 8.0
    const val TWO_PI = 2.0 * PI

    fun phaseForSeconds(seconds: Double): Double {
        val wrapped = ((seconds % CYCLE_SECONDS) + CYCLE_SECONDS) % CYCLE_SECONDS
        return wrapped * (TWO_PI / CYCLE_SECONDS)
    }

    fun angularB(col: Int, y: Double, t: Double): Double =
        TWO_PI * col / LON_STEPS + 0.24 * sin(t + 3.0 * y) + 0.45 * y

    fun radialDeformation(x: Double, y: Double, z: Double, t: Double): Double =
        BASE_RADIUS * (
            1.0 +
                0.119 * sin(5.0 * x + 3.0 * y + 2.0 * z + t) * cos(4.0 * y - 3.0 * z - t) +
                0.082 * sin(5.0 * z + 4.0 * y + 2.0 * t) +
                0.061 * cos(7.0 * y - 2.0 * x - t)
            )

    fun brightness(x: Double, y: Double, z: Double, t: Double): Double =
        0.54 + 0.22 * sin(4.0 * x - 3.0 * y + 3.0 * z + t) + 0.22 * cos(5.0 * y + 3.0 * z - t)

    fun colorBandIndex(l: Double): Int = floor(15.0 * l).toInt().coerceIn(0, 15)

    fun colorRgb(j: Int): Triple<Double, Double, Double> {
        val clamped = j.coerceIn(0, 15)
        return Triple(
            255.0 / 255.0,
            (136.0 + clamped * 7.0) / 255.0,
            (15.0 + clamped * clamped * 0.63) / 255.0,
        )
    }

    fun particleAlpha(z: Double): Double = if (z < 0.0) 0.105 else 0.76 + 0.23 * z

    fun particleRadius(z: Double): Double = if (z < 0.0) 1.43 else 1.86 + 0.39 * z

    fun levitationY(t: Double): Double = 10.0 * sin(t)
}

/**
 * Native GPU-accelerated OpenGL ES 3.0 renderer for the Royal Shield Golden Orb.
 *
 * Implements the exact equations from Orbe.html:
 * - 96 x 192 = 18,432 circular particles on a deformed unit sphere
 * - Exact radial deformation, angular swirl, depth alpha/radius, 16-band gold ramp
 * - Soft radial amber glow (ellipse 362x350, #68330065) over a fully transparent background
 * - Seamless 8-second cycle, FPS-independent, zero per-frame allocations
 * - No pedestal, no stand, no outer rings, no extra overlays
 */
@Composable
fun GoldenOrb(
    modifier: Modifier = Modifier,
    fixedTimeSeconds: Float? = null,
    onClick: (() -> Unit)? = null,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val rendererHolder = remember { arrayOfNulls<GoldenOrbTextureView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val view = rendererHolder[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.setRenderActive(true)
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> view.setRenderActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            rendererHolder[0]?.releaseRenderer()
            rendererHolder[0] = null
        }
    }

    val renderView: @Composable (Modifier) -> Unit = { viewModifier ->
        AndroidView(
            modifier = viewModifier,
            factory = { ctx ->
                GoldenOrbTextureView(ctx).also { view ->
                    view.setFixedTimeSeconds(fixedTimeSeconds)
                    rendererHolder[0] = view
                }
            },
            update = { view ->
                view.setFixedTimeSeconds(fixedTimeSeconds)
            },
            onRelease = { view ->
                view.releaseRenderer()
                if (rendererHolder[0] === view) {
                    rendererHolder[0] = null
                }
            },
        )
    }

    if (onClick != null) {
        Box(
            modifier = modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Open Royal Agent",
                onClick = onClick,
            ),
            contentAlignment = Alignment.Center,
        ) {
            renderView(Modifier.fillMaxSize())
        }
    } else {
        renderView(modifier)
    }
}

private class GoldenOrbTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainChoreographer: Choreographer = Choreographer.getInstance()
    private var renderThread: HandlerThread? = null
    private var renderHandler: Handler? = null
    private var glEngine: GoldenOrbGlEngine? = null

    private val renderBusy = AtomicBoolean(false)

    @Volatile
    private var renderActive: Boolean = true

    @Volatile
    private var surfaceAvailable: Boolean = false

    @Volatile
    private var surfaceWidth: Int = 0

    @Volatile
    private var surfaceHeight: Int = 0

    @Volatile
    private var fixedTimeSeconds: Float? = null

    @Volatile
    private var pendingPhase: Float = 0f

    private var frameScheduled: Boolean = false
    private var released: Boolean = false
    private var startFrameNanos: Long = 0L

    private val drawRunnable = Runnable {
        try {
            if (!released && surfaceAvailable && renderActive) {
                glEngine?.drawFrame(surfaceWidth, surfaceHeight, pendingPhase)
            }
        } finally {
            renderBusy.set(false)
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frameScheduled = false
            if (released || !surfaceAvailable || !renderActive) return
            if (startFrameNanos == 0L) startFrameNanos = frameTimeNanos

            val pinned = fixedTimeSeconds
            val seconds = pinned?.toDouble()
                ?: ((frameTimeNanos - startFrameNanos).coerceAtLeast(0L) / 1_000_000_000.0)
            pendingPhase = GoldenOrbMath.phaseForSeconds(seconds).toFloat()

            val handler = renderHandler
            if (handler != null && renderBusy.compareAndSet(false, true)) {
                handler.post(drawRunnable)
            }

            if (pinned == null && renderActive && surfaceAvailable && !released) {
                scheduleNextFrameOnMain()
            }
        }
    }

    init {
        isOpaque = false
        isClickable = false
        isFocusable = false
        surfaceTextureListener = this
    }

    fun setFixedTimeSeconds(seconds: Float?) {
        val changed = fixedTimeSeconds != seconds
        fixedTimeSeconds = seconds
        if (changed && surfaceAvailable && renderActive && !released) {
            mainHandler.post { scheduleNextFrameOnMain() }
        }
    }

    fun setRenderActive(active: Boolean) {
        renderActive = active
        if (released) return
        mainHandler.post {
            if (active && surfaceAvailable && !released) {
                startFrameNanos = 0L
                scheduleNextFrameOnMain()
            } else if (!active && frameScheduled) {
                mainChoreographer.removeFrameCallback(frameCallback)
                frameScheduled = false
            }
        }
    }

    private fun scheduleNextFrameOnMain() {
        if (frameScheduled || released || !surfaceAvailable || !renderActive) return
        frameScheduled = true
        mainChoreographer.postFrameCallback(frameCallback)
    }

    private fun ensureThread(): Handler {
        val existing = renderHandler
        if (existing != null) return existing
        val thread = HandlerThread("RoyalGoldenOrbGL").apply { start() }
        val handler = Handler(thread.looper)
        renderThread = thread
        renderHandler = handler
        return handler
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (released) return
        surfaceAvailable = true
        surfaceWidth = width
        surfaceHeight = height
        startFrameNanos = 0L
        ensureThread().post {
            if (released) return@post
            val engine = GoldenOrbGlEngine()
            if (engine.init(surface)) {
                glEngine = engine
                mainHandler.post {
                    if (renderActive && surfaceAvailable && !released) {
                        scheduleNextFrameOnMain()
                    }
                }
            } else {
                Log.e(TAG, "Failed to initialize OpenGL ES 3.0 GoldenOrb renderer")
                engine.release()
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        if (fixedTimeSeconds != null && surfaceAvailable && renderActive && !released) {
            mainHandler.post { scheduleNextFrameOnMain() }
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        surfaceAvailable = false
        mainHandler.post {
            if (frameScheduled) {
                mainChoreographer.removeFrameCallback(frameCallback)
                frameScheduled = false
            }
        }
        val handler = renderHandler
        if (handler != null) {
            val done = java.util.concurrent.CountDownLatch(1)
            handler.post {
                glEngine?.release()
                glEngine = null
                done.countDown()
            }
            try {
                done.await(500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun releaseRenderer() {
        if (released) return
        released = true
        renderActive = false
        surfaceAvailable = false
        mainHandler.post {
            if (frameScheduled) {
                mainChoreographer.removeFrameCallback(frameCallback)
                frameScheduled = false
            }
        }
        val handler = renderHandler
        val thread = renderThread
        renderHandler = null
        renderThread = null
        if (handler != null) {
            handler.post {
                glEngine?.release()
                glEngine = null
                thread?.quitSafely()
            }
        } else {
            thread?.quitSafely()
        }
    }

    companion object {
        private const val TAG = "GoldenOrbGL"
    }
}

private class GoldenOrbGlEngine {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var glowProgram: Int = 0
    private var glowVao: Int = 0
    private var glowVbo: Int = 0
    private var glowTimeLoc: Int = -1
    private var glowAspectLoc: Int = -1

    private var particleProgram: Int = 0
    private var particleVao: Int = 0
    private var particleVbo: Int = 0
    private var timeUniformLoc: Int = -1
    private var scaleUniformLoc: Int = -1
    private var aspectUniformLoc: Int = -1

    private var initialized: Boolean = false

    fun init(surfaceTexture: SurfaceTexture): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 0,
            EGL14.EGL_STENCIL_SIZE, 0,
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] == 0 ||
            configs[0] == null
        ) {
            return false
        }
        val config = configs[0]!!

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL14.EGL_NONE,
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) return false

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, surfaceAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) return false

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return false

        glowProgram = createProgram(GLOW_VERTEX_SHADER, GLOW_FRAGMENT_SHADER)
        particleProgram = createProgram(PARTICLE_VERTEX_SHADER, PARTICLE_FRAGMENT_SHADER)
        if (glowProgram == 0 || particleProgram == 0) return false

        glowTimeLoc = GLES30.glGetUniformLocation(glowProgram, "uTime")
        glowAspectLoc = GLES30.glGetUniformLocation(glowProgram, "uAspect")

        timeUniformLoc = GLES30.glGetUniformLocation(particleProgram, "uTime")
        scaleUniformLoc = GLES30.glGetUniformLocation(particleProgram, "uPointScale")
        aspectUniformLoc = GLES30.glGetUniformLocation(particleProgram, "uAspect")

        uploadStaticGlowQuad()
        uploadStaticParticleGrid()

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        // Additive RGB ('lighter') with bounded premultiplied-safe alpha for transparent compositing.
        GLES30.glBlendFuncSeparate(
            GLES30.GL_SRC_ALPHA,
            GLES30.GL_ONE,
            GLES30.GL_ONE,
            GLES30.GL_ONE_MINUS_SRC_ALPHA,
        )
        initialized = true
        return true
    }

    private fun uploadStaticGlowQuad() {
        val quad = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )
        val buffer: FloatBuffer = ByteBuffer
            .allocateDirect(quad.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(quad)
        buffer.position(0)

        val vaoIds = IntArray(1)
        val vboIds = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoIds, 0)
        GLES30.glGenBuffers(1, vboIds, 0)
        glowVao = vaoIds[0]
        glowVbo = vboIds[0]

        GLES30.glBindVertexArray(glowVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, glowVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.size * 4, buffer, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun uploadStaticParticleGrid() {
        val count = GoldenOrbMath.PARTICLE_COUNT
        val grid = FloatArray(count * 2)
        var offset = 0
        for (i in 0 until GoldenOrbMath.LAT_STEPS) {
            val row = i.toFloat()
            for (k in 0 until GoldenOrbMath.LON_STEPS) {
                grid[offset++] = row
                grid[offset++] = k.toFloat()
            }
        }
        val buffer: FloatBuffer = ByteBuffer
            .allocateDirect(grid.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(grid)
        buffer.position(0)

        val vaoIds = IntArray(1)
        val vboIds = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoIds, 0)
        GLES30.glGenBuffers(1, vboIds, 0)
        particleVao = vaoIds[0]
        particleVbo = vboIds[0]

        GLES30.glBindVertexArray(particleVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, particleVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, grid.size * 4, buffer, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glBindVertexArray(0)
    }

    fun drawFrame(width: Int, height: Int, phase: Float) {
        if (!initialized || width <= 0 || height <= 0) return
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return

        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val minDim = if (width < height) width.toFloat() else height.toFloat()
        val scale = minDim / GoldenOrbMath.VIEW_EXTENT.toFloat()
        val aspectX = if (width > height) height.toFloat() / width.toFloat() else 1f
        val aspectY = if (height > width) width.toFloat() / height.toFloat() else 1f

        // Pass 1: exact ambient radial glow(0, 0, 362, 350, '#68330065') translated by (0, 10*sin(t)).
        GLES30.glUseProgram(glowProgram)
        GLES30.glUniform1f(glowTimeLoc, phase)
        GLES30.glUniform2f(glowAspectLoc, aspectX, aspectY)
        GLES30.glBindVertexArray(glowVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Pass 2: exact 96 x 192 = 18,432 circular particles.
        GLES30.glUseProgram(particleProgram)
        GLES30.glUniform1f(timeUniformLoc, phase)
        GLES30.glUniform1f(scaleUniformLoc, scale)
        GLES30.glUniform2f(aspectUniformLoc, aspectX, aspectY)
        GLES30.glBindVertexArray(particleVao)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, GoldenOrbMath.PARTICLE_COUNT)
        GLES30.glBindVertexArray(0)

        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    fun release() {
        initialized = false
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (glowVbo != 0) {
                GLES30.glDeleteBuffers(1, intArrayOf(glowVbo), 0)
                glowVbo = 0
            }
            if (glowVao != 0) {
                GLES30.glDeleteVertexArrays(1, intArrayOf(glowVao), 0)
                glowVao = 0
            }
            if (glowProgram != 0) {
                GLES30.glDeleteProgram(glowProgram)
                glowProgram = 0
            }
            if (particleVbo != 0) {
                GLES30.glDeleteBuffers(1, intArrayOf(particleVbo), 0)
                particleVbo = 0
            }
            if (particleVao != 0) {
                GLES30.glDeleteVertexArrays(1, intArrayOf(particleVao), 0)
                particleVao = 0
            }
            if (particleProgram != 0) {
                GLES30.glDeleteProgram(particleProgram)
                particleProgram = 0
            }
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        if (vs == 0) return 0
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (fs == 0) {
            GLES30.glDeleteShader(vs)
            return 0
        }
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link failed: ${GLES30.glGetProgramInfoLog(prog)}")
            GLES30.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile failed: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val TAG = "GoldenOrbGL"
        private const val EGL_OPENGL_ES3_BIT = 0x0040

        private val GLOW_VERTEX_SHADER = """
            #version 300 es
            precision highp float;

            layout(location = 0) in vec2 aPos;
            uniform float uTime;
            uniform vec2 uAspect;
            out vec2 vOrbCoord;

            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                // Convert NDC back to Orbe.html logical units (660x660, Y inverted, translated by 10*sin(t)).
                vec2 logic = (aPos / max(uAspect, vec2(0.001))) * 330.0;
                vOrbCoord = vec2(logic.x, -logic.y - 10.0 * sin(uTime));
            }
        """.trimIndent()

        private val GLOW_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;

            in vec2 vOrbCoord;
            out vec4 fragColor;

            void main() {
                float d = length(vec2(vOrbCoord.x / 362.0, vOrbCoord.y / 350.0));
                if (d >= 1.0) discard;
                float a = (1.0 - d) * (101.0 / 255.0);
                // #68330065
                fragColor = vec4(104.0 / 255.0, 51.0 / 255.0, 0.0, a);
            }
        """.trimIndent()

        private val PARTICLE_VERTEX_SHADER = """
            #version 300 es
            precision highp float;

            layout(location = 0) in vec2 aGrid;
            uniform float uTime;
            uniform float uPointScale;
            uniform vec2 uAspect;

            out vec3 vColor;
            out float vAlpha;

            const float PI = 3.14159265359;
            const float TWO_PI = 6.28318530718;

            void main() {
                float a = PI * (aGrid.x + 0.5) / 96.0;
                float y = cos(a);
                float s = sin(a);
                float b = TWO_PI * aGrid.y / 192.0 + 0.24 * sin(uTime + 3.0 * y) + 0.45 * y;
                float x = s * cos(b);
                float z = s * sin(b);

                float r = 236.0 * (
                    1.0
                    + 0.119 * sin(5.0 * x + 3.0 * y + 2.0 * z + uTime) * cos(4.0 * y - 3.0 * z - uTime)
                    + 0.082 * sin(5.0 * z + 4.0 * y + 2.0 * uTime)
                    + 0.061 * cos(7.0 * y - 2.0 * x - uTime)
                );

                float l = 0.54
                    + 0.22 * sin(4.0 * x - 3.0 * y + 3.0 * z + uTime)
                    + 0.22 * cos(5.0 * y + 3.0 * z - uTime);

                float X = x * r;
                float Y = -(y * r + 10.0 * sin(uTime));

                // Exact Orbe.html projection: 660x660 logical units centered at (0, 0).
                vec2 ndc = vec2(X, Y) / 330.0;
                gl_Position = vec4(ndc * uAspect, 0.0, 1.0);

                // Exact Orbe.html radius & diameter: arc radius = (z < 0 ? 1.43 : 1.86 + 0.39 * z).
                float radius = (z < 0.0) ? 1.43 : (1.86 + 0.39 * z);
                gl_PointSize = max(1.5, 2.0 * radius * uPointScale);

                // Exact Orbe.html depth alpha.
                vAlpha = (z < 0.0) ? 0.105 : (0.76 + 0.23 * z);

                // Exact Orbe.html 16-band metallic gold-amber-champagne palette.
                float j = clamp(floor(15.0 * l), 0.0, 15.0);
                vColor = vec3(
                    1.0,
                    (136.0 + j * 7.0) / 255.0,
                    (15.0 + j * j * 0.63) / 255.0
                );
            }
        """.trimIndent()

        private val PARTICLE_FRAGMENT_SHADER = """
            #version 300 es
            precision mediump float;

            in vec3 vColor;
            in float vAlpha;
            out vec4 fragColor;

            void main() {
                vec2 p = gl_PointCoord - vec2(0.5);
                float dist = length(p);
                if (dist > 0.5) discard;
                float aa = 1.0 - smoothstep(0.36, 0.5, dist);
                fragColor = vec4(vColor, vAlpha * aa);
            }
        """.trimIndent()
    }
}
