package yos.music.player.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlinx.coroutines.delay
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.YosMusicTheme
import yos.music.player.ui.widgets.basic.LiquidDropdownColumn
import yos.music.player.ui.widgets.basic.LiquidDropdownPlacement
import yos.music.player.ui.widgets.basic.LiquidDropdownRow
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageBackdrop
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.TitleOverlayHost
import yos.music.player.ui.widgets.basic.TitleOverlayHostSlot
import yos.music.player.ui.widgets.dropdown.LiquidDropdownLayout
import yos.music.player.ui.widgets.dropdown.LiquidMenuPipelinePrewarm
import yos.music.player.ui.widgets.dropdown.LiquidOverlayDropdownPopup
import yos.music.player.ui.widgets.dropdown.LocalDropdownDarkThemeOverride
import yos.music.player.ui.widgets.dropdown.LocalDropdownGlassEnabledOverride
import yos.music.player.ui.widgets.dropdown.TitleBarGlassMenu
import yos.music.player.ui.widgets.dropdown.dropdownTriggerAlpha
import yos.music.player.ui.widgets.dropdown.dropdownTriggerMeasure
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerState
import yos.music.player.ui.widgets.basic.LiquidDropdownLayout as LegacyLiquidDropdownLayout

/**
 * 下拉实验室（仅 debug 包）：用 `am start` 直接打开，自动或手动验证全套液态玻璃菜单。
 * 用例由 intent extra "case" 选择：
 *   popup       = ListPopup 弹窗（歌曲行⋮那类）
 *   glass       = 顶栏本体化双水滴菜单（浅色）
 *   dark        = 顶栏本体化双水滴菜单（深色）
 *   select      = 设置页 SelectItem 同构复刻（GPU Portal 原位融出）
 *   long_scroll = 15 条超长中文菜单项（验证自适应宽 + 安全区裁剪 + 流畅滚动）
 *   stacked     = 主菜单退让 + 二级堆叠子菜单（验证 recedeFraction + StackBelowAnchor）
 *   glass_off   = 关闭 BarBlurEffect 时的超轻磨砂回退（保留 21 通道弹簧与速度弹性）
 */
class DropdownLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val case = intent.getStringExtra("case") ?: "glass"
        val dark = case == "dark"
        enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
        )
        setContent {
            YosMusicTheme(darkTheme = dark) {
                DropdownLabScreen(case = case, isDark = dark)
            }
        }
    }
}

@Composable
private fun SelectLabCase(expanded: Boolean, onDismiss: () -> Unit) {
    val trigger = rememberDropdownTriggerState(expanded)
    Box(Modifier.padding(top = 140.dp, start = 24.dp, end = 24.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.85f))
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("淡入淡出时长", fontSize = 16.sp, color = Color.Black)
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.dropdownTriggerMeasure(trigger),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .alpha(0.55f)
                            .dropdownTriggerAlpha(trigger),
                    ) {
                        Text("6 秒", fontSize = 15.sp, color = Color.Black)
                        Spacer(Modifier.width(8.dp))
                        Text("⇅", fontSize = 16.sp, color = Color.Black)
                    }
                    LiquidOverlayDropdownPopup(
                        show = expanded,
                        onDismissRequest = onDismiss,
                        onDismissFinished = trigger::onDismissFinished,
                        glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current,
                        collapseSize = trigger.size,
                        sourcePortal = trigger.portal,
                    ) {
                        listOf("3 秒", "6 秒", "9 秒", "12 秒").forEachIndexed { index, item ->
                            LiquidDropdownRow(
                                text = item,
                                selected = item == "6 秒",
                                onClick = onDismiss,
                                isFirst = index == 0,
                                isLast = index == 3,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StackedLabCase(
    expanded: Boolean,
    childExpanded: Boolean,
    onDismissAll: () -> Unit,
    onDismissChild: () -> Unit,
    onOpenChild: () -> Unit,
) {
    val backdrop = LocalTitlePageGlasmioBackdrop.current
    val recede by animateFloatAsState(
        targetValue = if (childExpanded) 1f else 0f,
        animationSpec = tween(220),
        label = "labRecede",
    )
    var anchorBounds by remember { mutableStateOf(IntRect.Zero) }
    var rowAnchorBounds by remember { mutableStateOf(IntRect.Zero) }
    Box(Modifier.padding(top = 120.dp, start = 220.dp)) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.8f))
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    anchorBounds = IntRect(
                        pos.x.toInt(),
                        pos.y.toInt(),
                        pos.x.toInt() + coords.size.width,
                        pos.y.toInt() + coords.size.height,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("⋮", fontSize = 20.sp, color = Color.Black)
            LegacyLiquidDropdownLayout(
                expanded = expanded,
                anchorBounds = anchorBounds,
                onDismissRequest = onDismissAll,
                glasmioBackdrop = backdrop,
                recedeFraction = { recede },
                zIndex = 1f,
            ) {
                LiquidDropdownColumn {
                    Box(
                        modifier = Modifier.onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            rowAnchorBounds = IntRect(
                                pos.x.toInt(),
                                pos.y.toInt(),
                                pos.x.toInt() + coords.size.width,
                                pos.y.toInt() + coords.size.height,
                            )
                        },
                    ) {
                        LiquidDropdownRow(text = "播放速度（打开二级）", selected = false, onClick = onOpenChild, isFirst = true)
                    }
                    LiquidDropdownRow(text = "添加到歌单", selected = false, onClick = onDismissAll)
                    LiquidDropdownRow(text = "查看专辑详情", selected = false, onClick = onDismissAll, isLast = true)
                }
            }
            LegacyLiquidDropdownLayout(
                expanded = childExpanded,
                anchorBounds = if (rowAnchorBounds != IntRect.Zero) rowAnchorBounds else anchorBounds,
                onDismissRequest = onDismissChild,
                glasmioBackdrop = backdrop,
                placement = LiquidDropdownPlacement.StackBelowAnchor,
                zIndex = 2f,
            ) {
                LiquidDropdownColumn {
                    listOf("0.75x", "1.0x 标准", "1.25x", "1.5x", "2.0x").forEachIndexed { idx, label ->
                        LiquidDropdownRow(
                            text = label,
                            selected = idx == 1,
                            onClick = onDismissChild,
                            isFirst = idx == 0,
                            isLast = idx == 4,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameTimeHud(
    case: String,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
) {
    var fps by remember { mutableIntStateOf(0) }
    var worstMs by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var frames = 0
        var windowStart = withFrameNanos { it }
        var lastFrame = windowStart
        var maxDeltaMs = 0f
        while (true) {
            val now = withFrameNanos { it }
            val deltaMs = (now - lastFrame) / 1_000_000f
            if (deltaMs > maxDeltaMs) maxDeltaMs = deltaMs
            lastFrame = now
            frames++
            if (now - windowStart >= 500_000_000L) {
                fps = (frames * 1_000_000_000L / (now - windowStart)).toInt()
                worstMs = maxDeltaMs
                frames = 0
                maxDeltaMs = 0f
                windowStart = now
            }
        }
    }
    Row(
        modifier = modifier
            .padding(bottom = 38.dp, start = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "case=$case  ${fps}fps  max=${"%.1f".format(worstMs)}ms",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = if (expanded) "[收起]" else "[展开]",
            color = Color(0xFF7DD3FC),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DropdownLabScreen(case: String, isDark: Boolean) {
    val bgBrush = if (isDark) {
        Brush.linearGradient(
            listOf(Color(0xFF0F172A), Color(0xFF3B1D5E), Color(0xFF0E4D64), Color(0xFF1F2937)),
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFFFF6B6B), Color(0xFFFFD166), Color(0xFF4ECDC4), Color(0xFF457B9D)),
        )
    }
    val backdrop = rememberLayerBackdrop()

    CompositionLocalProvider(
        LocalTitlePageGlasmioBackdrop provides backdrop,
        LocalTitlePageBackdrop provides null,
        LocalDropdownDarkThemeOverride provides isDark,
        LocalDropdownGlassEnabledOverride provides (case != "glass_off"),
    ) {
        val host = remember { TitleOverlayHost() }
        CompositionLocalProvider(LocalTitleOverlayHost provides host) {
            Box(Modifier.fillMaxSize()) {
                // 背景内容层：彩色条纹 + 卡片文字，清晰呈现液态玻璃的边缘折射与色散效果
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .trackBackdropPosition(backdrop)
                        .background(bgBrush)
                        .padding(top = 110.dp, start = 20.dp, end = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    repeat(6) { idx ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isDark) Color.White.copy(alpha = 0.10f)
                                    else Color.White.copy(alpha = 0.72f),
                                )
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                        ) {
                            Column {
                                Text(
                                    text = "Sonify 液态玻璃折射参照卡片 #${idx + 1}",
                                    color = if (isDark) Color.White else Color(0xFF111827),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "观察边缘高光、双水滴桥接与背景折射清晰度",
                                    color = if (isDark) Color.White.copy(0.7f) else Color(0xFF374151),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }

                var expanded by remember { mutableStateOf(false) }
                var childExpanded by remember { mutableStateOf(false) }
                LaunchedEffect(case) {
                    delay(750)
                    expanded = true
                    if (case == "stacked") {
                        delay(550)
                        childExpanded = true
                    }
                }

                GlasmioBackdropProvider(backdrop) {
                when (case) {
                    "select" -> SelectLabCase(expanded = expanded, onDismiss = { expanded = false })
                    "popup" -> Column(Modifier.padding(top = 120.dp, start = 40.dp)) {
                        Box(Modifier.size(40.dp, 40.dp)) {
                            LiquidDropdownLayout(
                                expanded = expanded,
                                onDismissRequest = { expanded = false },
                                glasmioBackdrop = backdrop,
                                collapseSize = IntSize(130, 130),
                            ) {
                                LiquidDropdownColumn {
                                    LiquidDropdownRow(text = "下一首播放", selected = true, onClick = { expanded = false }, isFirst = true)
                                    LiquidDropdownRow(text = "收藏到我喜欢的音乐", selected = false, onClick = { expanded = false })
                                    LiquidDropdownRow(text = "下载无损音质（FLAC）", selected = false, onClick = { expanded = false }, isLast = true)
                                }
                            }
                        }
                    }
                    "long_scroll" -> {
                        TitleBarGlassMenu(
                            expanded = expanded,
                            onExpand = { expanded = true },
                            onDismiss = { expanded = false },
                            triggerIcon = Icons.Rounded.MoreHoriz,
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 54.dp, end = 14.dp),
                        ) {
                            val items = listOf(
                                "立即播放全部曲目",
                                "添加到正在播放队列末尾",
                                "按专辑发行年份从新到旧排序",
                                "批量下载当前歌单的高解析度音频",
                                "切换歌词双语译文显示模式",
                                "开启睡眠定时自动淡出停止",
                                "均衡器与全景空间音效设置",
                                "导出歌单曲目列表到剪贴板",
                                "同步云端歌单封面与元数据",
                                "匹配无损音频源并自动替换",
                                "隐藏本歌单内的纯音乐伴奏",
                                "编辑歌单名称与个性化简介",
                                "设为离线缓存优先保留目录",
                                "分享歌单口令与精美海报图",
                                "清空已失效的本地关联曲目",
                            )
                            items.forEachIndexed { idx, label ->
                                LiquidDropdownRow(
                                    text = label,
                                    selected = idx == 2,
                                    onClick = { expanded = false },
                                    isFirst = idx == 0,
                                    isLast = idx == items.lastIndex,
                                )
                            }
                        }
                    }
                    "stacked" -> StackedLabCase(
                        expanded = expanded,
                        childExpanded = childExpanded,
                        onDismissAll = {
                            childExpanded = false
                            expanded = false
                        },
                        onDismissChild = { childExpanded = false },
                        onOpenChild = { childExpanded = true },
                    )
                    else -> {
                        TitleBarGlassMenu(
                            expanded = expanded,
                            onExpand = { expanded = true },
                            onDismiss = { expanded = false },
                            triggerIcon = Icons.Rounded.MoreHoriz,
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 54.dp, end = 14.dp),
                        ) {
                            LiquidDropdownRow(text = "随机播放全部", selected = true, onClick = { expanded = false }, isFirst = true)
                            LiquidDropdownRow(text = "按最近添加排序", selected = false, onClick = { expanded = false })
                            LiquidDropdownRow(text = "批量编辑歌曲", selected = false, onClick = { expanded = false })
                            LiquidDropdownRow(text = "歌单详情与设置", selected = false, onClick = { expanded = false }, isLast = true)
                        }
                    }
                }

                FrameTimeHud(
                    case = case,
                    expanded = expanded,
                    modifier = Modifier.align(Alignment.BottomStart),
                    onToggle = {
                        if (expanded) {
                            childExpanded = false
                            expanded = false
                        } else {
                            expanded = true
                        }
                    },
                )

                TitleOverlayHostSlot(host)
                LiquidMenuPipelinePrewarm()
                }
            }
        }
    }
}
