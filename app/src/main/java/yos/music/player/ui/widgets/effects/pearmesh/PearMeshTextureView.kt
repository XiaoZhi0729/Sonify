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
    onFirstFrameRendered: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val latestState = rememberUpdatedState(state)
    val latestRenderingActive = rememberUpdatedState(renderingActive)
    val latestFirstFrame = rememberUpdatedState(onFirstFrameRendered)
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderThread = remember { AtomicReference<EglRenderThread?>(null) }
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
                isOpaque = false
                var firstFrameNotified = false
                addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                    val textureView = v as TextureView
                    syncPearMeshTextureViewResize(
                        textureView = textureView,
                        width = right - left,
                        height = bottom - top,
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
                        lastSyncedSize[0] = width
                        lastSyncedSize[1] = height
                        if (width > 0 && height > 0) {
                            surfaceTexture.setDefaultBufferSize(width, height)
                        }
                        val surface = Surface(surfaceTexture)
                        val thread = EglRenderThread(
                            context = viewContext.applicationContext,
                            surface = surface,
                            initialWidth = width,
                            initialHeight = height,
                            stateProvider = { latestState.value.snapshot() },
                            initiallyRenderingEnabled = lifecycleOwner.lifecycle.currentState
                                .isAtLeast(Lifecycle.State.RESUMED) && latestRenderingActive.value,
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

private fun syncPearMeshTextureViewResize(
    textureView: TextureView,
    width: Int,
    height: Int,
    lastSyncedSize: IntArray,
    eglThread: EglRenderThread?,
    force: Boolean = false,
) {
    if (width <= 0 || height <= 0) return
    if (!force && width == lastSyncedSize[0] && height == lastSyncedSize[1]) return
    lastSyncedSize[0] = width
    lastSyncedSize[1] = height
    textureView.surfaceTexture?.setDefaultBufferSize(width, height)
    eglThread?.resize(width, height)
    textureView.postInvalidateOnAnimation()
}
