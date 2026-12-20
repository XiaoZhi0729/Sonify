package yos.music.player.ui.pages.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.LiquidDropdownRow
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.liquid.YosSwitch
import yos.music.player.ui.widgets.mochi.MochiHapticProfile
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl
import yos.music.player.ui.widgets.dropdown.DropdownPanelDragSelectState
import yos.music.player.ui.widgets.dropdown.LiquidOverlayDropdownPopup
import yos.music.player.ui.widgets.dropdown.dropdownTriggerAlpha
import yos.music.player.ui.widgets.dropdown.dropdownTriggerGesture
import yos.music.player.ui.widgets.dropdown.dropdownTriggerMeasure
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerGestureState
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerState


@Composable
fun SelectItem(
    enabled: Boolean = true,
    enabledProvider: (() -> Boolean)? = null,
    title: String,
    desc: String? = null,
    items: List<String>,
    onValueChange: (String) -> Unit,
    value: @Composable () -> String
) {
    // 设置页 LazyColumn 的 item 作用域里把 SettingsLibrary（DataSaver 状态）当参数求值读取，
    // 写入后该作用域不重组（见 settings-datasaver-state-read-scope-trap）。所以 enabled / value
    // 都改为在本组合项体内通过 provider 读取，写入才能即时让本项重组（置灰、数值立即更新）。
    val resolvedEnabled = enabledProvider?.invoke() ?: enabled
    val resolvedValue = value()
    val expanded = remember { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    val pageBackdrop = LocalTitlePageGlasmioBackdrop.current
    val show = expanded.value && resolvedEnabled
    // 触发区（选中值 + 箭头）：弹窗从这块内容原位长成面板，展开后硬切隐藏（原版同款）
    val trigger = rememberDropdownTriggerState(show)
    // 跟手滑选：触发区与弹层共享同一份状态，长按展开后不停手就能直接滑选
    val dragSelect = remember { DropdownPanelDragSelectState() }
    val triggerGesture = rememberDropdownTriggerGestureState(dragSelect)
    val toggle: () -> Unit = {
        if (!expanded.value) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
            expanded.value = true
        } else {
            expanded.value = false
        }
    }

    // 手势挂在这一层、并让 DefaultItem 不挂点击（onClick = null 时它不添加任何手势修饰符）：
    // 两个手势节点叠在一起会互相抢事件，且 clickable 会在长按抬手时二次触发一次点击。
    // 按压遮罩自己画：手势接管后 clickable 的 indication 一并没了，
    // 不补这一层行按下就没有任何反馈（原先靠 Material 水波）。
    val pressMaskColor = if (isFlamingoInDarkMode()) Color.White.copy(alpha = 0.10f)
    else Color.Black.copy(alpha = 0.06f)
    Box(
        Modifier
            .fillMaxWidth()
            .then(
                if (resolvedEnabled) {
                    Modifier.dropdownTriggerGesture(
                        state = triggerGesture,
                        expanded = { show },
                        onTap = toggle,
                        onExpand = toggle,
                    )
                } else Modifier
            )
            .drawBehind {
                if (triggerGesture.pressed) {
                    // 与 DropdownPanelDragSelect 的命中高光同一口径（深色提白、浅色压黑）。
                    // 颜色在组合期算好（主题色是 @Composable 读的）
                    drawRect(pressMaskColor)
                }
            }
    ) {
        DefaultItem(enabled = resolvedEnabled, title = title, desc = desc, onClick = null) {
            // 弹窗必须组合在锚点节点的**直接子布局内**：ListPopupLayout 的零尺寸 Spacer
            // 读 parentLayoutCoordinates 得锚点 bounds（原版 OverlayDropdownMenu 同构）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.dropdownTriggerMeasure(trigger),
            ) {
                val valueTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                val arrowTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    // 值文字 40% 透明是本行原有观感（直接乘进颜色，避免外层 Modifier.alpha 触发 saveLayer）
                    modifier = Modifier.dropdownTriggerAlpha(trigger),
                ) {
                    Text(
                        text = resolvedValue,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = valueTextColor,
                        modifier = Modifier.widthIn(max = 152.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(id = R.drawable.arrow_up_down),
                        contentDescription = "choose",
                        modifier = Modifier.height(16.dp),
                        tint = arrowTint
                    )
                }
                LiquidOverlayDropdownPopup(
                    show = show,
                    onDismissRequest = { expanded.value = false },
                    onDismissFinished = trigger::onDismissFinished,
                    glasmioBackdrop = pageBackdrop,
                    collapseSize = trigger.size,
                    dragSelectState = dragSelect,
                    sourcePortal = trigger.portal,
                    collapseContent = {
                        DropdownValueCollapseContent(resolvedValue)
                    },
                ) {
                    items.forEachIndexed { index, item ->
                        key(item) {
                            LiquidDropdownRow(
                                text = item,
                                selected = item == resolvedValue,
                                onClick = {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onValueChange(item)
                                    expanded.value = false
                                },
                                isFirst = index == 0,
                                isLast = index == items.lastIndex,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 收起态里的「当前值 + 箭头」副本（没有 0.4 alpha 的置灰：那是弹窗外那份的语义）。 */
@Composable
private fun DropdownValueCollapseContent(value: String) {
    val valueTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val arrowTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = value,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = valueTextColor,
            modifier = Modifier.widthIn(max = 152.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            painter = painterResource(id = R.drawable.arrow_up_down),
            contentDescription = null,
            modifier = Modifier.height(16.dp),
            tint = arrowTint
        )
    }
}

@Composable
fun LabelItem(
    enabled: Boolean = true,
    title: String,
    desc: String? = null,
    trailingValue: (@Composable () -> String?)? = null,
    superLink: Boolean = false,
    showArrow: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)?
) =
    DefaultItem(
        enabled = enabled,
        title = title,
        titleHighLight = superLink,
        desc = desc,
        leading = leading,
        onClick = onClick,
        onLongClick = onLongClick
    ) {
        val valueText = trailingValue?.invoke()
        if (!valueText.isNullOrEmpty() || (!superLink && showArrow)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.widthIn(max = 160.dp),
            ) {
                if (!valueText.isNullOrEmpty()) {
                    Text(
                        text = valueText,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!superLink && showArrow) {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                }
                if (!superLink && showArrow) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_next),
                        contentDescription = title,
                        modifier = Modifier.height(11.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    )
                }
            }
        }
    }

/**
 * 分段选择设置项：适用于 2~4 个互斥选项的直接切换（遵循 Apple HIG 控件匹配原则）。
 *
 * 状态通过 [selectedIndexProvider] / [enabledProvider] 在本组合项体内读取，
 * 避免 LazyColumn item 作用域中 DataSaver 状态变更不触发局部重组。
 */
@Composable
fun SegmentedItem(
    enabled: Boolean = true,
    enabledProvider: (() -> Boolean)? = null,
    title: String,
    desc: String? = null,
    items: List<String>,
    selectedIndexProvider: @Composable () -> Int,
    onSelectIndex: (Int) -> Unit,
) {
    val resolvedEnabled = enabledProvider?.invoke() ?: enabled
    val selectedIndex = selectedIndexProvider().coerceIn(0, (items.size - 1).coerceAtLeast(0))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.5.dp, vertical = 12.dp)
            .graphicsLayer {
                if (!resolvedEnabled) {
                    alpha = 0.6f
                }
            }
    ) {
        val contentColor = LocalContentColor.current
        Text(
            text = title,
            fontSize = 16.5.sp,
            lineHeight = 20.5.sp,
            color = contentColor.copy(alpha = contentColor.alpha * 0.94f),
        )
        if (desc != null) {
            Text(
                text = desc,
                fontSize = 13.2.sp,
                lineHeight = 16.2.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        MochiSegmentedControl(
            selectedIndex = selectedIndex,
            onSelect = onSelectIndex,
            items = items,
            modifier = Modifier.fillMaxWidth(),
            enabled = resolvedEnabled,
        )
    }
}

@Composable
fun SwitchItem(
    enabled: Boolean = true,
    title: String,
    desc: String? = null,
    vibrateOnToggle: Boolean = true,
    onClick: (() -> Unit)?,
    checkedLambda: () -> Boolean
) {
    val context = LocalContext.current
    DefaultItem(enabled = enabled, title = title, desc = desc, onClick = null) {
        /*Switch(checkedLambda = checkedLambda, onValueChange = {
            if (onClick != null) {
                Vibrator.click(context)
            }
            onClick?.invoke()
        })*/

        YosSwitch(
            checked = checkedLambda(),
            onCheckedChange = { _ ->
                if (onClick != null && vibrateOnToggle) {
                    Vibrator.click(context)
                }
                onClick?.invoke()
            },
            switchHeight = 25.dp,
            checkedState = checkedLambda,
            hapticProfile = if (vibrateOnToggle) MochiHapticProfile.IosLike else MochiHapticProfile.Off,
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun DefaultItem(
    enabled: Boolean = true,
    title: String,
    titleHighLight: Boolean = false,
    desc: String? = null,
    // 行首插图位（开发者头像等）。必须放在 onClick 之前：全仓调用点都用尾随 lambda 绑 backIcon，
    // 新参数若追加在末尾会把那个 lambda 变成别的类型，编译直接炸。
    leading: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)?,
    backIcon: (@Composable () -> Unit)? = null
) {
    val startPadding = if (leading != null) 16.dp else 18.5.dp
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .then(
                when {
                    onClick == null && onLongClick == null -> Modifier
                    onLongClick == null -> Modifier.clickable(enabled = enabled, onClick = onClick!!)
                    onClick == null -> Modifier.combinedClickable(enabled = enabled, onLongClick = onLongClick) { }
                    else -> Modifier.combinedClickable(enabled = enabled, onLongClick = onLongClick) {
                        onClick()
                    }
                }
            )
            .padding(start = startPadding, end = 18.5.dp, top = 10.dp, bottom = 10.dp)
            .then(
                if (!enabled) {
                    Modifier.graphicsLayer { alpha = 0.6f }
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            Box(Modifier.padding(end = 13.dp)) {
                leading()
            }
        }
        val contentColor = LocalContentColor.current
        Column(
            Modifier
                .weight(1f)
                .align(Alignment.CenterVertically)
        ) {
            // 直接将 0.94f 透明度乘入文字色，避免外层 Column.alpha(0.94f) 为每一行设置项创建独立 saveLayer。
            if (titleHighLight) {
                val primary = MaterialTheme.colorScheme.primary
                Text(
                    text = title,
                    fontSize = 16.5.sp,
                    lineHeight = 20.5.sp,
                    // fontWeight = FontWeight.Medium,
                    color = primary.copy(alpha = primary.alpha * 0.94f)
                )
            } else {
                Text(
                    text = title,
                    fontSize = 16.5.sp,
                    lineHeight = 20.5.sp,
                    // fontWeight = FontWeight.Medium,
                    color = contentColor.copy(alpha = contentColor.alpha * 0.94f)
                )
            }

            if (desc != null) {
                Text(
                    text = desc,
                    fontSize = 13.2.sp,
                    lineHeight = 16.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(
            Modifier.padding(start = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.End
        ) {
            YosWrapper {
                backIcon?.invoke()
            }
        }
    }
}

/*
@Composable
fun Switch(
    checkedLambda: () -> Boolean,
    onValueChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    switchHeight: Dp = 28.dp,
    switchWidth: Dp = 50.dp,
    trackColor: Color = Color(0x1A333333) withNight Color(0x1AF1F1F1),
    trackColorChecked: Color = MaterialTheme.colorScheme.primary,
    thumbColor: Color = Color(0xFFFFFFFF),
    thumbColorChecked: Color = Color(0xFFFFFFFF),
    animationDuration: Int = 150
) {
    val switchPadding = (switchHeight - 14.5.dp) / 2
    val thumbSize = switchHeight - switchPadding * 2
    val thumbPosition = animateFloatAsState(
        if (checkedLambda()) 1f else 0f, spring(0.65f)
    )
    val animatedTrackColor = animateColorAsState(
        if (checkedLambda()) trackColorChecked else trackColor,
        tween(durationMillis = animationDuration)
    )
    val animatedThumbColor = animateColorAsState(
        if (checkedLambda()) thumbColorChecked else thumbColor,
        tween(durationMillis = animationDuration)
    )
    Box(
        modifier
            .size(switchWidth, switchHeight)
            .clip(RoundedCornerShape(switchHeight / 2))
            .background(animatedTrackColor.value)
            .clickable(indication = null,
                interactionSource = remember {
                    MutableInteractionSource()
                }) { onValueChange(!checkedLambda()) }
            .padding(switchPadding)
    ) {
        val density = LocalDensity.current
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    IntOffset(x = with(density) {
                        ((switchWidth - switchHeight) * thumbPosition.value)
                            .toPx()
                            .toInt()
                    }, y = 0)
                }
                .size(thumbSize)
                .clip(CircleShape)
                .background(animatedThumbColor.value)
        )
    }
}*/
