package yos.music.player.ui.widgets.dropdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import io.github.neoruaa.glasmio.glass.ToolbarMenuPortal

@Stable
class DropdownTriggerState internal constructor(
    private val scope: CoroutineScope,
    internal val portalLayer: GraphicsLayer,
) {
    /** 触发区实测尺寸（px）。 */
    var size by mutableStateOf(IntSize.Zero)
        internal set

    /** 触发区已录制的实际像素尺寸，用于构造精确的 [ToolbarMenuPortal]。 */
    internal var recordedSize by mutableStateOf(Size.Zero)

    /** true = 触发区可见；展开后交由液态变形层渲染同一份源像素，退场结束立刻恢复。 */
    internal var visibleState by mutableStateOf(true)

    /** 触发内容透明度：硬切，没有半透明重影中间态。 */
    val alpha: Float get() = if (visibleState) 1f else 0f

    /** GPU 驻留的触发区像素 Portal，供液态菜单展开/收起时无缝原位融出与回弹。 */
    internal val portal: ToolbarMenuPortal?
        get() {
            val s = recordedSize
            if (s.width <= 0f || s.height <= 0f) return null
            return ToolbarMenuPortal(
                layer = portalLayer,
                sourceBounds = Rect(Offset.Zero, s),
            )
        }

    internal fun onExpanded() {
        scope.launch {
            withFrameNanos { }
            visibleState = false
        }
    }

    fun onDismissFinished() {
        visibleState = true
    }
}

@Composable
fun rememberDropdownTriggerState(expanded: Boolean): DropdownTriggerState {
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val state = remember(layer) { DropdownTriggerState(scope, layer) }
    LaunchedEffect(expanded) {
        if (expanded) state.onExpanded()
    }
    return state
}

/** 上报触发区实测尺寸（挂在触发内容外层，弹窗在它的子树里）。 */
fun Modifier.dropdownTriggerMeasure(state: DropdownTriggerState): Modifier =
    onSizeChanged { state.size = it }

/**
 * 触发内容可见性 + 实时 GPU Portal 录制：
 * 正常态直接录制进 [DropdownTriggerState.portalLayer] 再画出，几乎零额外开销；
 * 展开隐藏瞬间原图已在 GPU 中就绪，交给液态水滴无缝融出、收起末帧原子归还。
 */
fun Modifier.dropdownTriggerAlpha(state: DropdownTriggerState): Modifier =
    drawWithContent {
        if (state.visibleState) {
            if (size.width > 0f && size.height > 0f) {
                state.portalLayer.record {
                    this@drawWithContent.drawContent()
                }
                state.recordedSize = size
                drawLayer(state.portalLayer)
            } else {
                drawContent()
            }
        }
    }

/** 弹窗内容的默认最小宽度（原版 ListPopupDefaults.MinWidth）。 */
internal val DropdownMinWidth = 200.dp
