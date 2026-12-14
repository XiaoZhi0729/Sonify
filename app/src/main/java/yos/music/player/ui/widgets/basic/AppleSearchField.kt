package yos.music.player.ui.widgets.basic

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import yos.music.player.R
import yos.music.player.ui.theme.withNight
import kotlin.math.roundToInt

/**
 * 搜索激活态形变曲线。
 *
 * 与在线歌单页的 `SearchMorphSpec`（PlaylistSearch.kt:100）同源：Flamingo 逆向得出的
 * 页面编排曲线 spring(1.2 / 800 / 0.001)。过阻尼（>1）起手利落、收尾极软，全项目的
 * 页面过渡与共享元素 morph 都用这一条。相比 tween 的匀速推进，观感是"被推出去后
 * 自然停住"，而不是"线性走完"。
 */
val SearchMorphSpec: FiniteAnimationSpec<Float> =
    spring(dampingRatio = 1.2f, stiffness = 800f, visibilityThreshold = 0.001f)

/**
 * 形变分层的错峰区间。
 *
 * 各层不同时进退：几何先走，内容后到，退场元素先雾化。这样过渡读起来有前后景深，
 * 而不是"所有东西一起淡入淡出"——后者正是观感平庸的根源。
 */
private const val IN_START = 0.32f
private const val IN_END = 0.88f
private const val OUT_BLUR_DP = 11f
private const val IN_BLUR_DP = 11f

private fun clamp01(v: Float) = if (v < 0f) 0f else if (v > 1f) 1f else v

private fun remap(fraction: Float, start: Float, end: Float): Float {
    if (end <= start) return if (fraction >= end) 1f else 0f
    return clamp01((fraction - start) / (end - start))
}

/** 进场内容的透明度：在 [IN_START, IN_END] 区间从 0 到 1。 */
fun searchContentAlpha(fraction: Float): Float = remap(fraction, IN_START, IN_END)

/** 进场内容的模糊：从失焦处对焦到清晰（11dp → 0）。 */
fun searchContentBlurDp(fraction: Float): Float =
    IN_BLUR_DP * (1f - remap(fraction, IN_START, IN_END))

/** 退场内容的模糊：前段起雾后维持（0 → 11dp）。 */
fun searchOutgoingBlurDp(fraction: Float): Float = OUT_BLUR_DP * remap(fraction, 0f, 0.75f)

/**
 * 搜索页专用的搜索输入框（Sonify Apple-Style 语言）。
 *
 * 与 [SearchTextField] 的区别：前置放大镜用项目自己的 ic_magnifying_glass、
 * 暴露 focus / container 点击回调、支持形变进度驱动。
 * 框内不放小清除键——清除与退出统一由右侧圆形 [SearchCancelButton] 两段式承接
 * （有字先清空、没字再退出）。
 */
@Composable
fun AppleSearchField(
    text: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    /** 形变进度：0 = 浏览态，1 = 搜索激活态。在绘制期读取，避免逐帧重组。 */
    fraction: () -> Float = { 0f },
    focusRequester: FocusRequester? = null,
    inputEnabled: Boolean = true,
    onContainerClick: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    trailingActionVisible: Boolean = true
) {
    var textFieldValueState by remember {
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    val syncedValue = if (textFieldValueState.text == text) {
        textFieldValueState
    } else {
        TextFieldValue(text, TextRange(text.length)).also { textFieldValueState = it }
    }
    AppleSearchField(
        value = syncedValue,
        placeholder = placeholder,
        onValueChange = { next ->
            val cleaned = sanitizeSearchFieldValue(next)
            textFieldValueState = cleaned
            if (cleaned.text != text) {
                onValueChange(cleaned.text)
            }
        },
        onSearch = onSearch,
        modifier = modifier,
        fraction = fraction,
        focusRequester = focusRequester,
        inputEnabled = inputEnabled,
        onContainerClick = onContainerClick,
        onFocusChanged = onFocusChanged,
        trailingAction = trailingAction,
        trailingActionVisible = trailingActionVisible
    )
}

@Composable
fun AppleSearchField(
    value: TextFieldValue,
    placeholder: String,
    onValueChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    /** 形变进度：0 = 浏览态，1 = 搜索激活态。在绘制期读取，避免逐帧重组。 */
    fraction: () -> Float = { 0f },
    focusRequester: FocusRequester? = null,
    inputEnabled: Boolean = true,
    onContainerClick: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    trailingActionVisible: Boolean = true
) {
    val fontSize = 17.sp
    val contentColor = MaterialTheme.colorScheme.onSurface
    val keyboardController = LocalSoftwareKeyboardController.current
    // 占位与输入共用同一套行高与居中策略，避免继承 Typography.bodyLarge 的行高/字距差异，
    // 同时避免 padding(vertical = 12.dp) 把 44dp 容器裁成 20dp 导致文字被顶偏下。
    val inputTextStyle = TextStyle(
        color = contentColor,
        fontSize = fontSize,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None
        )
    )

    // 宽度**不在这里算**：由外层 SearchFieldRow 统一分配（见该组件注释）。
    // 44dp 全胶囊几何上与 CircleShape 100% 等价（两端为完整半圆），走 Skia 硬件解析 GrRRectEffect，
    // 彻底消除 ContinuousCapsule 路径裁切在搜索页滚动/转场期间每帧 1881x110 CPU SW Mask 上传。
    val searchCapsuleShape = CircleShape
    val isDark = yos.music.player.ui.theme.isFlamingoInDarkMode()
    val containerSurface = if (yos.music.player.ui.theme.LocalMonetThemeStatus.current?.isSurfaceTintEnabled == true) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.22f else 0.14f)
    } else {
        (Color.LightGray withNight Color.DarkGray).copy(alpha = 0.25f)
    }
    val containerInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .clip(searchCapsuleShape)
            .background(containerSurface, searchCapsuleShape)
            .clickable(
                interactionSource = containerInteraction,
                indication = null,
                role = if (!inputEnabled && onContainerClick != null) Role.Button else null,
                enabled = onContainerClick != null || (inputEnabled && focusRequester != null),
                onClick = {
                    if (onContainerClick != null) {
                        onContainerClick()
                    } else if (inputEnabled && focusRequester != null) {
                        runCatching { focusRequester.requestFocus() }
                        keyboardController?.show()
                    }
                }
            )
            .semantics {
                if (!inputEnabled) {
                    contentDescription = value.text.ifEmpty { placeholder }
                }
            }
            .fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_magnifying_glass),
            contentDescription = null,
            modifier = Modifier
                .padding(start = 13.dp)
                .size(23.dp)
                .graphicsLayer {
                    alpha = 0.45f + 0.15f * clamp01(fraction())
                },
            tint = contentColor
        )
        Spacer(Modifier.width(7.dp))

        BasicTextField(
            value = value,
            onValueChange = { next ->
                onValueChange(sanitizeSearchFieldValue(next))
            },
            enabled = inputEnabled,
            singleLine = true,
            textStyle = inputTextStyle,
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .semantics {
                    if (!inputEnabled) hideFromAccessibility()
                }
                .then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester)
                    else Modifier
                )
                .then(
                    if (onFocusChanged != null) {
                        Modifier.onFocusChanged { onFocusChanged(it.isFocused) }
                    } else Modifier
                ),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = inputTextStyle.copy(color = contentColor.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
        )

        if (trailingAction != null) {
            val trailingProgress = animateFloatAsState(
                targetValue = if (trailingActionVisible) 1f else 0f,
                animationSpec = SearchMorphSpec,
                label = "search-trailing-action"
            )
            val density = LocalDensity.current
            val collapsedEndPx = with(density) { 12.dp.roundToPx() }
            val expandedWidthPx = with(density) { SearchFieldHeight.roundToPx() }

            Layout(
                content = {
                    Box(
                        modifier = Modifier
                            .size(SearchFieldHeight)
                            .graphicsLayer {
                                val p = clamp01(trailingProgress.value)
                                alpha = p
                                val scale = 0.78f + 0.22f * p
                                scaleX = scale
                                scaleY = scale
                            }
                            .semantics {
                                if (!trailingActionVisible) hideFromAccessibility()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        trailingAction()
                    }
                },
                modifier = Modifier.fillMaxHeight()
            ) { measurables, constraints ->
                val p = clamp01(trailingProgress.value)
                val heightPx = if (constraints.hasBoundedHeight) constraints.maxHeight else expandedWidthPx
                val slotWidth = (collapsedEndPx + ((expandedWidthPx - collapsedEndPx) * p).roundToInt())
                    .coerceAtLeast(collapsedEndPx)
                val placeable = measurables[0].measure(
                    Constraints.fixed(expandedWidthPx, heightPx)
                )
                layout(slotWidth, heightPx) {
                    if (p > 0.001f) {
                        placeable.placeRelative(
                            x = slotWidth - expandedWidthPx,
                            y = 0
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

/**
 * 搜索框末尾内置图标按钮（如听歌识曲麦克风）。
 *
 * 与前置放大镜共用色彩与随 [fraction] 变化的透明度曲线，视觉重心保持对称，
 * 并在按下时提供轻柔的微缩反馈；[enabled] 为 false 时完全不拦截点击，避免退场期间抢占输入光标。
 */
@Composable
fun AppleSearchFieldIconButton(
    painter: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fraction: () -> Float = { 0f },
    enabled: Boolean = true,
    iconSize: Dp = 18.dp
) {
    val contentColor = MaterialTheme.colorScheme.onSurface
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale = animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 900f),
        label = "search-trailing-press-scale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(CircleShape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painter,
            contentDescription = if (enabled) contentDescription else null,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val s = pressScale.value
                    scaleX = s
                    scaleY = s
                    alpha = if (isPressed) {
                        0.78f
                    } else {
                        0.45f + 0.15f * clamp01(fraction())
                    }
                },
            tint = contentColor
        )
    }
}

internal fun sanitizeSearchInput(raw: String): String =
    if ('\n' in raw || '\r' in raw) raw.lineSequence().joinToString(" ") else raw

internal fun sanitizeSearchFieldValue(next: TextFieldValue): TextFieldValue {
    val sanitized = sanitizeSearchInput(next.text)
    if (sanitized == next.text) return next
    val clampedSelection = TextRange(
        next.selection.start.coerceIn(0, sanitized.length),
        next.selection.end.coerceIn(0, sanitized.length)
    )
    val clampedComposition = next.composition?.let { comp ->
        val start = comp.start.coerceIn(0, sanitized.length)
        val end = comp.end.coerceIn(0, sanitized.length)
        if (start == end) null else TextRange(start, end)
    }
    return next.copy(
        text = sanitized,
        selection = clampedSelection,
        composition = clampedComposition
    )
}

/**
 * 搜索行：搜索框 + 右侧圆形图标按钮，两者宽度与位置由 [fraction] 在同一次布局里精确摆放。
 *
 * 按钮始终按完整的 [SearchCancelButtonSize] × [SearchFieldHeight] 测量（不挤压变形），
 * 随 [fraction] 从右侧平滑滑入，同时搜索框顺滑让出 [SearchCancelWidth] 宽度。
 */
@Composable
fun SearchFieldRow(
    fraction: () -> Float,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
    cancel: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val buttonSizePx = with(density) { SearchCancelButtonSize.roundToPx() }
    val gapPx = with(density) { SearchCancelGap.roundToPx() }
    val slotPx = buttonSizePx + gapPx
    val heightPx = with(density) { SearchFieldHeight.roundToPx() }

    // 搜索框与右侧按钮按 fraction 摆放；按钮滑入期间允许越过本行右边界，不做行级裁剪
    Layout(
        contents = listOf(field, cancel),
        modifier = modifier.height(SearchFieldHeight)
    ) { measurables, constraints ->
        val f = clamp01(fraction())
        val full = if (constraints.hasBoundedWidth) constraints.maxWidth else slotPx * 4
        val fieldW = (full - (slotPx * f).roundToInt()).coerceAtLeast(1)

        val fieldPlaceable = measurables[0][0].measure(Constraints.fixed(fieldW, heightPx))
        val cancelPlaceable = measurables[1][0].measure(
            Constraints.fixed(buttonSizePx, buttonSizePx)
        )
        layout(full, heightPx) {
            fieldPlaceable.placeRelative(0, 0)
            if (f > 0.001f) {
                cancelPlaceable.placeRelative(
                    x = fieldW + gapPx,
                    y = (heightPx - buttonSizePx) / 2
                )
            }
        }
    }
}

/** 搜索框高度（与右侧圆形按钮同高）。 */
val SearchFieldHeight = 44.dp

/** 右侧圆形图标按钮直径。 */
val SearchCancelButtonSize = 44.dp

/** 搜索框与右侧圆形图标按钮间距。 */
val SearchCancelGap = 10.dp

/** 右侧按钮总让位宽度（按钮直径 + 间距）。 */
val SearchCancelWidth = SearchCancelButtonSize + SearchCancelGap

/**
 * 搜索激活态右侧圆形图标按钮（Sonify 中性浅灰/半透明圆底 + 主题强调色 × 图标，尺寸与着色对齐 Cirro）。
 *
 * 交互采用两段式（由调用方决定）：框内有字时清空文字，框内无字时退出搜索。
 */
@Composable
fun SearchCancelButton(
    fraction: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasText: Boolean = false
) {
    val isVisible by remember(fraction) { derivedStateOf { clamp01(fraction()) > 0.001f } }
    val isClickable by remember(fraction) { derivedStateOf { clamp01(fraction()) > 0.45f } }
    val isDark = yos.music.player.ui.theme.isFlamingoInDarkMode()
    val surfaceColor = if (yos.music.player.ui.theme.LocalMonetThemeStatus.current?.isSurfaceTintEnabled == true) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.22f else 0.14f)
    } else {
        (Color.LightGray withNight Color.DarkGray).copy(alpha = 0.25f)
    }
    val iconTint = MaterialTheme.colorScheme.primary
    val description = stringResource(
        id = if (hasText) R.string.search_clear_input else R.string.search_close
    )

    Box(
        modifier = modifier
            .size(SearchCancelButtonSize)
            .graphicsLayer {
                val f = clamp01(fraction())
                val alpha = remap(f, 0.15f, 0.85f)
                val scale = 0.82f + 0.18f * alpha
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                if (!isVisible) hideFromAccessibility()
            }
            .clip(CircleShape)
            .background(surfaceColor, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                enabled = isClickable,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_xmark),
            contentDescription = if (isVisible) description else null,
            modifier = Modifier.size(28.dp),
            tint = iconTint
        )
    }
}
