package yos.music.player.ui.widgets.effects.pearmesh

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES30
import java.util.concurrent.atomic.AtomicReference

/**
 * 离屏单帧 PearMesh 快照渲染器：为歌词分享卡片与选词流光底图渲染稳定、同源的专辑流体渐变帧。
 * 必须在非 UI 线程调用；完整保存并恢复线程原有 EGL 上下文，不干扰播放页实时渲染。
 */
internal fun renderPearSnapshot(
    context: Context,
    artwork: Bitmap,
    blurMultiplier: Float = PearMeshState.DefaultBlurMultiplier,
): Bitmap {
    val width = 512
    val height = 768
    val previousDisplay = EGL14.eglGetCurrentDisplay()
    val previousContext = EGL14.eglGetCurrentContext()
    val previousDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
    val previousRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)
    val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    check(display != EGL14.EGL_NO_DISPLAY) { "No EGL display for PearMesh snapshot" }

    var initialized = false
    var eglContext = EGL14.EGL_NO_CONTEXT
    var surface = EGL14.EGL_NO_SURFACE
    try {
        check(EGL14.eglInitialize(display, IntArray(2), 0, IntArray(2), 1))
        initialized = true
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(
            EGL14.eglChooseConfig(
                display,
                intArrayOf(
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE,
                ),
                0,
                configs,
                0,
                1,
                count,
                0,
            ) && count[0] > 0
        ) { "No GLES 3 pbuffer config" }

        val config = checkNotNull(configs[0])
        eglContext = EGL14.eglCreateContext(
            display,
            config,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
            0,
        )
        check(eglContext != EGL14.EGL_NO_CONTEXT)

        surface = EGL14.eglCreatePbufferSurface(
            display,
            config,
            intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE),
            0,
        )
        check(surface != EGL14.EGL_NO_SURFACE)
        check(EGL14.eglMakeCurrent(display, surface, surface, eglContext))

        val state = PearMeshState(
            renderScale = 0.5f,
            blurMultiplier = blurMultiplier.coerceIn(0.65f, 1.5f),
            scrimAlpha = 0.28f,
        ).apply {
            setPulseIntensity(0f)
            setPlaybackPlaying(false)
            setArtwork(artwork)
        }
        val capture = AtomicReference<((Bitmap) -> Unit)?>()
        var result: Bitmap? = null
        PearMeshGlRenderer(
            context = context,
            initialState = state.snapshot(),
            captureCallback = capture,
            nowNanos = { 0L },
        ).use { renderer ->
            capture.set { result = it }
            // 固定静止相位，确保每次打开与导出背景构图一致且无过渡/律动残影。
            renderer.render(width, height, state.snapshot(), time = 4.375)
            check(GLES30.glGetError() == GLES30.GL_NO_ERROR) { "PearMesh snapshot GL rendering failed" }
        }
        return checkNotNull(result) { "PearMesh snapshot did not produce a frame" }
    } finally {
        if (initialized) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
        }
        if (previousDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(previousDisplay, previousDraw, previousRead, previousContext)
        } else {
            EGL14.eglReleaseThread()
        }
    }
}
