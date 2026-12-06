package yos.music.player.ui.widgets.vinyl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.Painter

internal const val VinylLabelFraction = 0.37f

internal fun vinylCoverKey(data: Any?): String = when (data) {
    null -> ""
    else -> data.toString()
}

internal class VinylAppearance(
    val coverKey: String,
    val match: VinylMatch?,
    val color: Int?,
)

/**
 * 播放壳全局共享的黑胶唱片渲染与旋转状态。
 *
 * 挂在 `MainActivity` 播放壳顶层并通过 [LocalPlayerVinylState] 注入给：
 * 底部迷你条（26dp/40dp）、外壳单封面形变层 `CoverMorphLayer`、竖屏大封面 `Album`、
 * 顶栏 69dp `PlayingBar`、横屏/平板 `NowPlayingLandscape` 及设置页实时预览。
 *
 * 所有消费方共用同一 [rotation] 状态（仅在 `DrawScope` / `graphicsLayer` 中读取，零重组），
 * 确保展开/收起、切歌词、切歌全程旋转角度与彩胶材质严格连续。
 */
@Stable
internal class PlayerVinylArtworkState {
    val rotation = mutableFloatStateOf(0f)
    var angularVelocity: Float = 0f

    var appearance by mutableStateOf<VinylAppearance?>(null)
    var currentCoverKey by mutableStateOf("")

    private val thumbOrder = ArrayDeque<String>()
    private val expandedOrder = ArrayDeque<String>()

    private val thumbPainters = mutableStateMapOf<String, Painter>()
    private val expandedPainters = mutableStateMapOf<String, Painter>()

    var latestThumbPainter by mutableStateOf<Painter?>(null)
        private set
    var latestExpandedPainter by mutableStateOf<Painter?>(null)
        private set

    val placeholderPainter: Painter = PlayerVinylPlaceholderPainter(rotation)

    fun publishThumb(coverKey: String, painter: Painter) {
        thumbPainters[coverKey] = painter
        latestThumbPainter = painter
        trackSlot(thumbOrder, thumbPainters, coverKey)
    }

    fun publishExpanded(coverKey: String, painter: Painter) {
        expandedPainters[coverKey] = painter
        latestExpandedPainter = painter
        trackSlot(expandedOrder, expandedPainters, coverKey)
    }

    fun painterFor(data: Any?, highRes: Boolean): Painter {
        val key = vinylCoverKey(data)
        if (key.isEmpty()) {
            return if (highRes) {
                expandedPainters[""] ?: thumbPainters[""] ?: placeholderPainter
            } else {
                thumbPainters[""] ?: expandedPainters[""] ?: placeholderPainter
            }
        }
        return if (highRes) {
            expandedPainters[key]
                ?: thumbPainters[key]
                ?: latestExpandedPainter
                ?: latestThumbPainter
                ?: placeholderPainter
        } else {
            thumbPainters[key]
                ?: expandedPainters[key]
                ?: latestThumbPainter
                ?: latestExpandedPainter
                ?: placeholderPainter
        }
    }

    private fun trackSlot(
        order: ArrayDeque<String>,
        map: MutableMap<String, Painter>,
        key: String,
    ) {
        order.remove(key)
        order.addLast(key)
        while (order.size > MaxRetainedSlots) {
            val evicted = order.removeFirst()
            if (evicted != currentCoverKey) {
                map.remove(evicted)
            }
        }
    }

    private companion object {
        const val MaxRetainedSlots = 3
    }
}

internal val LocalPlayerVinylState = compositionLocalOf<PlayerVinylArtworkState?> { null }
