package yos.music.player.ui.widgets.effects.pearmesh

import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Whether this device can run the PearMesh renderer at all.
 *
 * PearMesh needs OpenGL ES 3.0 (`EgL_CONTEXT_CLIENT_VERSION = 3`). The manifest declares
 * the feature as *not* required so GLES 2.0 devices are still installable; they fall back
 * to the classic drifting-cover background at runtime.
 */
internal fun isPearMeshSupported(context: Context): Boolean {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        ?: return false
    return activityManager.deviceConfigurationInfo.reqGlEsVersion >= 0x30000
}

/**
 * GLES3 texture-backed host for [EglRenderThread].
 *
 * A TextureView (not a SurfaceView) is essential here: Sonify's liquid-glass panels sample
 * the player backdrop through `Modifier.layerBackdrop`, which records the Compose display
 * list. A SurfaceView is promoted to its own SurfaceFlinger layer and would be invisible to
 * that recording, so every glass surface on the playback page would degrade to a flat panel.
 * TextureView draws its content inside the normal View draw pass, so it stays sampleable.
 */
@Composable
internal fun PearMeshBackground(
    state: PearMeshState,
    modifier: Modifier = Modifier,
    renderingActive: Boolean = true,
    renderScale: Float = PearMeshState.DefaultRenderScale,
    onFirstFrameRendered: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val latestState = rememberUpdatedState(state)
    val latestRenderingActive = rememberUpdatedState(renderingActive)
    val latestRenderScale = rememberUpdatedState(
        renderScale.coerceIn(PearMeshState.MinRenderScale, PearMeshState.MaxRenderScale)
    )
    val latestFirstFrame = rememberUpdatedState(onFirstFrameRendered)
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderThread = remember { AtomicReference<EglRenderThread?>(null) }
    val textureViewRef = remember { AtomicReference<TextureView?>(null) }
    val lastSyncedSize = remember { IntArray(2) }

    val lifecycleState = lifecycleOwner.lifecycle.currentState
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && renderingActive

    DisposableEffect(state) {
        val listener = {
            renderThread.get()?.wakeFromIdle()
            Unit
        }
        state.renderInvalidatedListener = listener
        onDispose {
            if (state.renderInvalidatedListener === listener) {
                state.renderInvalidatedListener = null
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            val enabled = lifecycleOwner.lifecycle.currentState
                .isAtLeast(Lifecycle.State.RESUMED) && latestRenderingActive.value
            renderThread.get()?.setRenderingEnabled(enabled)
            if (enabled) {
                // 退后台再回前台时，首帧绘制里 TextureView.getTextureLayer() 会把 SurfaceTexture 默认缓冲
                // 重置回 View 全尺寸；投递到首帧之后把它拉回缩放缓冲尺寸。
                textureViewRef.get()?.let { tv ->
                    tv.postOnAnimation {
                        val bufW = pearMeshBufferDimension(tv.width, latestRenderScale.value)
                        val bufH = pearMeshBufferDimension(tv.height, latestRenderScale.value)
                        if (bufW > 0 && bufH > 0) {
                            runCatching { tv.surfaceTexture?.setDefaultBufferSize(bufW, bufH) }
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            renderThread.get()?.setRenderingEnabled(false)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            TextureView(viewContext).apply {
                textureViewRef.set(this)
                // material.frag 输出恒为 alpha = 1.0，标记不透明让 HWUI 跳过全屏 Alpha 混合；
                // 首帧淡入仍由外层 Compose graphicsLayer { alpha } 控制。
                isOpaque = true
                var firstFrameNotified = false
                addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                    val textureView = v as TextureView
                    syncPearMeshTextureViewResize(
                        textureView = textureView,
                        width = right - left,
                        height = bottom - top,
                        renderScale = latestRenderScale.value,
                        lastSyncedSize = lastSyncedSize,
                        eglThread = renderThread.get(),
                    )
                }
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        firstFrameNotified = false
                        val bufW = pearMeshBufferDimension(width, latestRenderScale.value)
                        val bufH = pearMeshBufferDimension(height, latestRenderScale.value)
                        lastSyncedSize[0] = bufW
                        lastSyncedSize[1] = bufH
                        if (bufW > 0 && bufH > 0) {
                            surfaceTexture.setDefaultBufferSize(bufW, bufH)
                        }
                        val surface = Surface(surfaceTexture)
                        val thread = EglRenderThread(
                            context = viewContext.applicationContext,
                            surface = surface,
                            initialWidth = bufW,
                            initialHeight = bufH,
                            stateProvider = { latestState.value.snapshot() },
                            initiallyRenderingEnabled = lifecycleOwner.lifecycle.currentState
                                .isAtLeast(Lifecycle.State.RESUMED) && latestRenderingActive.value,
                            directOutputSurface = true,
                            onEnsureBufferSize = { w, h ->
                                if (w > 0 && h > 0) {
                                    runCatching { surfaceTexture.setDefaultBufferSize(w, h) }
                                }
                            },
                        )
                        renderThread.getAndSet(thread)?.stopAndJoin()
                        thread.start()
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        syncPearMeshTextureViewResize(
                            textureView = this@apply,
                            width = width,
                            height = height,
                            renderScale = latestRenderScale.value,
                            lastSyncedSize = lastSyncedSize,
                            eglThread = renderThread.get(),
                            force = true,
                        )
                    }

                    override fun onSurfaceTextureDestroyed(
                        surfaceTexture: SurfaceTexture,
                    ): Boolean {
                        lastSyncedSize[0] = 0
                        lastSyncedSize[1] = 0
                        renderThread.getAndSet(null)?.let { thread ->
                            thread.stopAndJoin()
                            thread.releaseSurface()
                        }
                        // We released the Surface inside the block above; the TextureView
                        // is then free to reclaim the SurfaceTexture.
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
                        if (!firstFrameNotified) {
                            firstFrameNotified = true
                            latestFirstFrame.value?.invoke()
                        }
                    }
                }
            }
        },
        update = { textureView ->
            syncPearMeshTextureViewResize(
                textureView = textureView,
                width = textureView.width,
                height = textureView.height,
                renderScale = renderScale,
                lastSyncedSize = lastSyncedSize,
                eglThread = renderThread.get(),
            )
        },
    )

    // Re-arm the render thread when visibility or lifecycle rendering gate changes.
    LaunchedEffect(resumed, renderingActive) {
        val enabled = lifecycleOwner.lifecycle.currentState
            .isAtLeast(Lifecycle.State.RESUMED) && renderingActive
        renderThread.get()?.setRenderingEnabled(enabled)
    }
}

private fun pearMeshBufferDimension(viewPx: Int, renderScale: Float): Int {
    if (viewPx <= 0) return 0
    return (viewPx * renderScale.coerceIn(PearMeshState.MinRenderScale, PearMeshState.MaxRenderScale))
        .roundToInt()
        .coerceAtLeast(1)
}

private fun syncPearMeshTextureViewResize(
    textureView: TextureView,
    width: Int,
    height: Int,
    renderScale: Float,
    lastSyncedSize: IntArray,
    eglThread: EglRenderThread?,
    force: Boolean = false,
) {
    val bufW = pearMeshBufferDimension(width, renderScale)
    val bufH = pearMeshBufferDimension(height, renderScale)
    if (bufW <= 0 || bufH <= 0) return
    if (!force && bufW == lastSyncedSize[0] && bufH == lastSyncedSize[1]) return
    lastSyncedSize[0] = bufW
    lastSyncedSize[1] = bufH
    textureView.surfaceTexture?.setDefaultBufferSize(bufW, bufH)
    eglThread?.resize(bufW, bufH)
    textureView.postInvalidateOnAnimation()
}
