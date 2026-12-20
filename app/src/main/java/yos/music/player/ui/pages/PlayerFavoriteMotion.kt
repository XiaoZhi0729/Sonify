package yos.music.player.ui.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 播放页收藏星标弹性动效（对齐 MeiloX PlayerFavoriteMotion）：
 * 收藏瞬间 200ms 放大至 1.3x 后经弹簧（damping=0.6, stiffness=300）回弹归位；
 * 取消收藏或切换歌曲立即复位至 1.0x，避免残影。
 */
internal class PlayerFavoriteMotion(private val scope: CoroutineScope) {
    val scale = Animatable(1f)
    private var animation: Job? = null

    fun reset() {
        animation?.cancel()
        animation = scope.launch(start = CoroutineStart.UNDISPATCHED) { scale.snapTo(1f) }
    }

    fun dispose() {
        animation?.cancel()
    }

    fun trigger(wasFavorite: Boolean) {
        animation?.cancel()
        animation = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (wasFavorite) {
                scale.snapTo(1f)
            } else {
                scale.animateTo(1.3f, tween(durationMillis = 200))
                scale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 300f))
            }
        }
    }
}

@Composable
internal fun rememberPlayerFavoriteMotion(
    isFavorite: Boolean,
    trackKey: Any?,
): PlayerFavoriteMotion {
    val scope = rememberCoroutineScope()
    val motion = remember(trackKey, scope) { PlayerFavoriteMotion(scope) }
    LaunchedEffect(isFavorite, motion) {
        if (!isFavorite) motion.reset()
    }
    DisposableEffect(motion) {
        onDispose { motion.dispose() }
    }
    return motion
}
