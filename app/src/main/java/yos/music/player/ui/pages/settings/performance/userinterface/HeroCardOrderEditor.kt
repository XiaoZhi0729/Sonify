package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.isFlamingoInDarkMode

private val HeroOrderCardHeight = 56.dp
private val HeroOrderCardGap = 10.dp
private val HeroOrderCardStep = HeroOrderCardHeight + HeroOrderCardGap
private val HeroOrderCardCorner = 18.dp

@Immutable
internal data class HeroCardOrderItem(
    val id: String,
    val title: String,
)

@Stable
private class HeroCardDragHolder {
    var active by mutableStateOf(false)
    var draggedId by mutableStateOf<String?>(null)
    var fromIndex by mutableIntStateOf(-1)
    var fingerOffsetPx by mutableFloatStateOf(0f)

    fun begin(from: Int, id: String) {
        active = true
        draggedId = id
        fromIndex = from
        fingerOffsetPx = 0f
    }

    fun end() {
        active = false
        draggedId = null
        fromIndex = -1
        fingerOffsetPx = 0f
    }
}

/**
 * 顶部三张氛围卡片的拖拽排序组件（复用 [BottomBarEditableList] 的固定外框坐标与实时让位手感）：
 * - 按住左侧拖拽手柄可即时上下拖拽；
 * - 按住卡片其余区域长按亦可拖起，不抢占外层列表滑动；
 * - 拖拽期间其余卡片弹簧让位并伴随轻触感反馈，松手零跳变落位。
 */
@Composable
internal fun HeroCardReorderList(
    items: List<HeroCardOrderItem>,
    resetKey: Any,
    enabled: Boolean = true,
    onReorder: (from: Int, to: Int) -> Unit,
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val cardHeightPx = with(density) { HeroOrderCardHeight.toPx() }
    val cardStepPx = with(density) { HeroOrderCardStep.toPx() }
    val handleHitWidthPx = with(density) { 64.dp.toPx() }

    val dragHolder = remember(resetKey) { HeroCardDragHolder() }
    val latestItems = rememberUpdatedState(items)
    val latestEnabled = rememberUpdatedState(enabled)
    val latestOnReorder = rememberUpdatedState(onReorder)

    val liveTargetIndex by remember(items, cardHeightPx, cardStepPx) {
        derivedStateOf {
            if (!dragHolder.active || dragHolder.fromIndex !in items.indices) {
                null
            } else {
                val originCenter = dragHolder.fromIndex * cardStepPx + cardHeightPx / 2f
                val draggedCenter = originCenter + dragHolder.fingerOffsetPx
                ((draggedCenter - cardHeightPx / 2f) / cardStepPx)
                    .let { kotlin.math.round(it).toInt() }
                    .coerceIn(0, items.lastIndex)
            }
        }
    }

    var lastHapticTarget by remember(resetKey) { mutableIntStateOf(-1) }
    LaunchedEffect(dragHolder.active, liveTargetIndex) {
        if (!dragHolder.active) {
            lastHapticTarget = -1
        } else {
            val t = liveTargetIndex ?: return@LaunchedEffect
            if (lastHapticTarget != -1 && lastHapticTarget != t) {
                Vibrator.click(context)
            }
            lastHapticTarget = t
        }
    }

    val previewOrder = remember(items, dragHolder.active, dragHolder.fromIndex, liveTargetIndex) {
        val target = liveTargetIndex
        if (dragHolder.active && target != null && dragHolder.fromIndex in items.indices && target != dragHolder.fromIndex) {
            items.toMutableList().apply {
                val moved = removeAt(dragHolder.fromIndex)
                add(target.coerceIn(0, size), moved)
            }
        } else {
            items
        }
    }

    val totalHeightDp = HeroOrderCardStep * items.size - HeroOrderCardGap
    val maxTopPx = with(density) { (totalHeightDp - HeroOrderCardHeight).toPx().coerceAtLeast(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalHeightDp)
            .pointerInput(resetKey) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled.value) return@awaitEachGesture
                    val currentItems = latestItems.value
                    val hitIndex = currentItems.indices.firstOrNull { idx ->
                        val top = idx * cardStepPx
                        down.position.y >= top && down.position.y < top + cardHeightPx
                    } ?: return@awaitEachGesture

                    val hitItem = currentItems[hitIndex]
                    val startedOnHandle = down.position.x <= handleHitWidthPx
                    val dragPointer = if (startedOnHandle) {
                        val slopChange = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                        } ?: return@awaitEachGesture
                        Vibrator.longClick(context)
                        dragHolder.begin(hitIndex, hitItem.id)
                        slopChange
                    } else {
                        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                        Vibrator.longClick(context)
                        dragHolder.begin(hitIndex, hitItem.id)
                        longPress
                    }

                    val completed = drag(dragPointer.id) { change ->
                        dragHolder.fingerOffsetPx += change.positionChange().y
                        change.consume()
                    }
                    if (completed && dragHolder.active) {
                        val resting = latestItems.value
                        if (dragHolder.fromIndex in resting.indices) {
                            val originCenter = dragHolder.fromIndex * cardStepPx + cardHeightPx / 2f
                            val draggedCenter = originCenter + dragHolder.fingerOffsetPx
                            val target = kotlin.math.round((draggedCenter - cardHeightPx / 2f) / cardStepPx)
                                .toInt()
                                .coerceIn(0, resting.lastIndex)
                            if (target != dragHolder.fromIndex) {
                                latestOnReorder.value(dragHolder.fromIndex, target)
                            }
                        }
                    }
                    dragHolder.end()
                }
            }
    ) {
        items.forEach { entry ->
            key(entry.id) {
                val isDragged = dragHolder.active && dragHolder.draggedId == entry.id
                val previewIndex = previewOrder.indexOfFirst { it.id == entry.id }.coerceAtLeast(0)
                val targetTopPx = previewIndex * cardStepPx

                val animatedTopPx by animateFloatAsState(
                    targetValue = targetTopPx,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 480f),
                    label = "heroCardSlotTop_${entry.id}"
                )
                val scale by animateFloatAsState(
                    targetValue = if (isDragged) 1.02f else 1f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
                    label = "heroCardScale_${entry.id}"
                )
                val shadowDp by animateDpAsState(
                    targetValue = if (isDragged) 14.dp else 0.dp,
                    animationSpec = tween(durationMillis = 160),
                    label = "heroCardShadow_${entry.id}"
                )

                val displayTopPx = if (isDragged) {
                    (dragHolder.fromIndex * cardStepPx + dragHolder.fingerOffsetPx)
                        .coerceIn(0f, maxTopPx)
                } else {
                    animatedTopPx
                }

                HeroCardOrderBlock(
                    title = entry.title,
                    position = previewIndex + 1,
                    shadowPx = with(density) { shadowDp.toPx() },
                    modifier = Modifier
                        .zIndex(if (isDragged) 10f else 0f)
                        .graphicsLayer {
                            translationY = displayTopPx
                            scaleX = scale
                            scaleY = scale
                        }
                )
            }
        }
    }
}

@Composable
private fun HeroCardOrderBlock(
    title: String,
    position: Int,
    shadowPx: Float,
    modifier: Modifier = Modifier,
) {
    val shape = YosRoundedCornerShape(HeroOrderCardCorner)
    val isDark = isFlamingoInDarkMode()
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val surfaceColor = MaterialTheme.colorScheme.onSecondary
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    val onSurface = MaterialTheme.colorScheme.onSurface

    val isFirst = position == 1
    val badgeBg by animateColorAsState(
        targetValue = if (isFirst) {
            primary
        } else {
            onSurface.copy(alpha = if (isDark) 0.11f else 0.08f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "heroCardBadgeBg"
    )
    val badgeFg by animateColorAsState(
        targetValue = if (isFirst) onPrimary else onSurface.copy(alpha = 0.62f),
        animationSpec = tween(durationMillis = 180),
        label = "heroCardBadgeFg"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(HeroOrderCardHeight)
            .graphicsLayer {
                shadowElevation = shadowPx
                this.shape = shape
                clip = false
            }
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_sort),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(20.dp)
                .alpha(0.4f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 17.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = onSurface,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = position.toString(),
                fontSize = 12.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = badgeFg
            )
        }
    }
}
