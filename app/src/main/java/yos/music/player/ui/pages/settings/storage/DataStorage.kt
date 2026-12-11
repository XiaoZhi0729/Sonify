package yos.music.player.ui.pages.settings.storage

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.AppStorage
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.LabelItem
import yos.music.player.ui.pages.settings.ListFooter
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.performance.sliderAnchorCenterX
import yos.music.player.ui.widgets.basic.OptionDialog
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.liquid.YosSlider
import kotlin.math.roundToInt

/** 音频缓存上限非线性刻度（MB，末尾 0 表示无限制），与 [SettingsLibrary.AudioCacheCapMb] 配对。 */
internal val AUDIO_CAP_VALUES = listOf(
    256, 512, 1024, 2048, 5120, 10240, 20480, 51200, AppStorage.CACHE_CAP_UNLIMITED_MB
)

/** 图片缓存上限非线性刻度（MB，末尾 0 表示无限制），与 [SettingsLibrary.ImageCacheCapMb] 配对。 */
internal val IMAGE_CAP_VALUES = listOf(
    256, 512, 1024, 2048, 5120, 10240, AppStorage.CACHE_CAP_UNLIMITED_MB
)

/**
 * 把当前 MB 值映射到最接近的刻度下标：
 * - `<= 0` 严格映射到「无限制」档位；
 * - 正数只在有限档位中找最近值，防止旧小值（如 128 MB）误落到 0（无限制）。
 */
internal fun capStopIndex(values: List<Int>, mb: Int): Int {
    if (AppStorage.isUnlimitedCapMb(mb)) {
        return values.indexOfLast { AppStorage.isUnlimitedCapMb(it) }
            .takeIf { it >= 0 } ?: values.lastIndex
    }
    var best = 0
    var bestDiff = Int.MAX_VALUE
    values.forEachIndexed { index, v ->
        if (AppStorage.isUnlimitedCapMb(v)) return@forEachIndexed
        val diff = kotlin.math.abs(v - mb)
        if (diff < bestDiff) {
            bestDiff = diff
            best = index
        }
    }
    return best
}

/** 将单个刻度值（MB）格式化为可读文案（如 "256 MB"、"20 GB" 或 "无限制"）。 */
internal fun formatCapStop(mb: Int, unlimitedLabel: String): String = when {
    AppStorage.isUnlimitedCapMb(mb) -> unlimitedLabel
    mb >= 1024 && mb % 1024 == 0 -> "${mb / 1024} GB"
    else -> "$mb MB"
}

/**
 * 设置 > 数据与储存。
 *
 * 顶部用量卡 + 缓存分类（歌词/音频/图片/其它，各显示大小，音频/图片附"已用/上限"）+
 * 缓存上限（用户可调，下次启动生效）+ 清除全部缓存。
 * 歌词与音频可点进二级页「按歌曲挑选清理」。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DataStorage(navController: NavController) =
    SettingBackground {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val calculating = stringResource(id = R.string.settings_storage_calculating)
        val cacheCleared = stringResource(id = R.string.settings_storage_cache_cleared)
        val clearAllConfirm = stringResource(id = R.string.settings_storage_clear_cache_confirm)
        val unlimitedLabel = stringResource(id = R.string.settings_storage_cap_unlimited)

        var usage by remember { mutableStateOf<AppStorage.Usage?>(null) }
        var catSizes by remember { mutableStateOf<Map<AppStorage.Category, Long>>(emptyMap()) }
        var refreshing by remember { mutableStateOf(false) }
        var showClearAll by remember { mutableStateOf(false) }
        var pendingClear by remember { mutableStateOf<AppStorage.Category?>(null) }
        var refreshJob by remember { mutableStateOf<Job?>(null) }

        fun refresh() {
            refreshJob?.cancel()
            refreshJob = scope.launch {
                refreshing = true
                val result = withContext(Dispatchers.IO) {
                    val u = AppStorage.usage(context)
                    val sizes = AppStorage.Category.values()
                        .associateWith { AppStorage.categoryBytes(context, it) }
                    u to sizes
                }
                usage = result.first
                catSizes = result.second
                refreshing = false
            }
        }

        LaunchedEffect(Unit) { refresh() }

        // 从二级挑选页返回 / 弹窗回来时刷新大小（LaunchedEffect(Unit) 在返回时不重跑）。
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) refresh()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                refreshJob?.cancel()
            }
        }

        fun sizeText(bytes: Long?) =
            bytes?.let { AppStorage.format(context, it) } ?: calculating

        fun capText(used: Long?, cap: Long) =
            used?.let {
                context.getString(
                    R.string.settings_storage_cache_cap,
                    AppStorage.format(context, it),
                    if (cap <= 0L) unlimitedLabel else AppStorage.format(context, cap)
                )
            } ?: calculating

        Title(
            title = stringResource(id = R.string.settings_storage_data_storage),
            onBack = { navController.popBackStackSafely() },
            titleHorizontalPadding = 34.5.dp,
            onRefresh = { refresh() },
            refreshing = refreshing,
            rightBarIcon = {
                TitleBarIcon(
                    icon = Icons.Rounded.Refresh,
                    onBack = { refresh() },
                )
            },
            content = {
                item("storage") {
                    val audioCapMb = SettingsLibrary.AudioCacheCapMb
                    val imageCapMb = SettingsLibrary.ImageCacheCapMb
                    Column(Modifier.fillMaxSize()) {
                        ListHeader(stringResource(id = R.string.settings_storage_usage))
                        RoundColumn {
                            StorageUsageCard(usage = usage, calculating = calculating)
                        }

                        GroupSpacer()

                        ListHeader(stringResource(id = R.string.settings_storage_cache))
                        RoundColumn {
                            LabelItem(
                                title = stringResource(id = R.string.settings_storage_cache_lyric),
                                desc = sizeText(catSizes[AppStorage.Category.LYRIC]),
                                onClick = { navController.navigate(UI.Settings.cacheDetailRoute("lyric")) }
                            )
                            Divider()
                            LabelItem(
                                title = stringResource(id = R.string.settings_storage_cache_audio),
                                desc = capText(
                                    catSizes[AppStorage.Category.AUDIO],
                                    AppStorage.audioCapBytes(audioCapMb)
                                ),
                                onClick = { navController.navigate(UI.Settings.cacheDetailRoute("audio")) }
                            )
                            Divider()
                            LabelItem(
                                title = stringResource(id = R.string.settings_storage_cache_image),
                                desc = capText(
                                    catSizes[AppStorage.Category.IMAGE],
                                    AppStorage.imageCapBytes(imageCapMb)
                                ),
                                onClick = { pendingClear = AppStorage.Category.IMAGE }
                            )
                            Divider()
                            LabelItem(
                                title = stringResource(id = R.string.settings_storage_cache_other),
                                desc = sizeText(catSizes[AppStorage.Category.OTHER]),
                                onClick = { pendingClear = AppStorage.Category.OTHER }
                            )
                            Divider()
                            LabelItem(
                                title = stringResource(id = R.string.settings_storage_clear_cache),
                                superLink = true,
                                onClick = { showClearAll = true }
                            )
                        }

                        GroupSpacer()

                        ListHeader(stringResource(id = R.string.settings_storage_cache_limit_title))
                        RoundColumn {
                            CacheCapSliderRow(
                                iconRes = R.drawable.ic_lt_waveform,
                                iconSize = 16.dp,
                                title = stringResource(id = R.string.settings_storage_audio_cap),
                                values = AUDIO_CAP_VALUES,
                                currentMb = audioCapMb,
                                unlimitedLabel = unlimitedLabel,
                                onSelectMb = { SettingsLibrary.AudioCacheCapMb = it }
                            )
                            Divider()
                            CacheCapSliderRow(
                                iconRes = R.drawable.ic_photo,
                                iconSize = 20.dp,
                                title = stringResource(id = R.string.settings_storage_image_cap),
                                values = IMAGE_CAP_VALUES,
                                currentMb = imageCapMb,
                                unlimitedLabel = unlimitedLabel,
                                onSelectMb = { SettingsLibrary.ImageCacheCapMb = it }
                            )
                        }
                        ListFooter(stringResource(id = R.string.settings_storage_cap_restart_hint))

                        GroupSpacer()

                        val pending = pendingClear
                        if (pending != null) {
                            val name = stringResource(
                                id = when (pending) {
                                    AppStorage.Category.IMAGE -> R.string.settings_storage_cache_image
                                    else -> R.string.settings_storage_cache_other
                                }
                            )
                            OptionDialog(
                                icon = {},
                                title = name,
                                subTitle = stringResource(
                                    id = R.string.settings_storage_clear_category_confirm,
                                    name
                                ),
                                content = null,
                                positiveContent = stringResource(id = R.string.common_ok),
                                negativeContent = stringResource(id = R.string.common_cancel),
                                destructive = true,
                                onPositive = {
                                    pendingClear = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            AppStorage.clearCategory(context, pending)
                                        }
                                        refresh()
                                        Toast.makeText(context, cacheCleared, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onNegative = { pendingClear = null },
                                onDismissRequest = { pendingClear = null }
                            )
                        }

                        if (showClearAll) {
                            OptionDialog(
                                icon = {},
                                title = stringResource(id = R.string.settings_storage_clear_cache),
                                subTitle = clearAllConfirm,
                                content = null,
                                positiveContent = stringResource(id = R.string.common_ok),
                                negativeContent = stringResource(id = R.string.common_cancel),
                                destructive = true,
                                onPositive = {
                                    showClearAll = false
                                    scope.launch {
                                        withContext(Dispatchers.IO) { AppStorage.clearCaches(context) }
                                        refresh()
                                        Toast.makeText(context, cacheCleared, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onNegative = { showClearAll = false },
                                onDismissRequest = { showClearAll = false }
                            )
                        }
                    }
                }
            }
        )
    }

/** 用量卡片：分段占比条 + 图例 + 应用/用户数据/缓存/合计四行。 */
@Composable
private fun StorageUsageCard(usage: AppStorage.Usage?, calculating: String) {
    val context = LocalContext.current
    val content = MaterialTheme.colorScheme.onBackground
    val card = MaterialTheme.colorScheme.onSecondary
    val appColor = MaterialTheme.colorScheme.primary
    val dataColor = Color(0xFFFFB900)
    val cacheColor = Color(0xFF00D492)

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp, vertical = 11.dp)) {
        Spacer(Modifier.height(8.dp))
        if (usage != null && usage.totalBytes > 0) {
            StorageBar(
                appBytes = usage.appBytes,
                dataBytes = usage.dataBytes,
                cacheBytes = usage.cacheBytes,
                appColor = appColor,
                dataColor = dataColor,
                cacheColor = cacheColor,
                separator = card
            )
            Spacer(Modifier.height(12.dp))
            StorageLegend(appColor, dataColor, cacheColor, content)
            Spacer(Modifier.height(8.dp))
        }
        StorageInfoRow(
            label = stringResource(id = R.string.settings_storage_app_size),
            value = usage?.let { AppStorage.format(context, it.appBytes) } ?: calculating,
            iconRes = R.drawable.ic_mini_parcel,
            content = content
        )
        StorageInfoRow(
            label = stringResource(id = R.string.settings_storage_user_data),
            value = usage?.let { AppStorage.format(context, it.dataBytes) } ?: calculating,
            iconRes = R.drawable.ic_mini_user,
            content = content
        )
        StorageInfoRow(
            label = stringResource(id = R.string.settings_storage_cache),
            value = usage?.let { AppStorage.format(context, it.cacheBytes) } ?: calculating,
            iconRes = R.drawable.ic_mini_cache,
            content = content
        )
        StorageInfoRow(
            label = stringResource(id = R.string.settings_storage_total),
            value = usage?.let { AppStorage.format(context, it.totalBytes) } ?: calculating,
            iconRes = R.drawable.ic_mini_drive,
            content = content,
            isTotal = true
        )
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * 分段占比条：16dp 高胶囊，段间用卡片底色 2dp 分隔；缓存段最小 8dp 宽（避免过小看不见）。
 * 几何对齐 Cresto `StorageChart`。
 */
@Composable
private fun StorageBar(
    appBytes: Long,
    dataBytes: Long,
    cacheBytes: Long,
    appColor: Color,
    dataColor: Color,
    cacheColor: Color,
    separator: Color
) {
    val total = (appBytes + dataBytes + cacheBytes).toFloat()
    if (total <= 0f) return
    var barWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val minCachePx = with(density) { 8.dp.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
            .clip(RoundedCornerShape(50))
            .onSizeChanged { barWidthPx = it.width }
    ) {
        if (appBytes > 0) {
            Box(Modifier.weight(appBytes / total).fillMaxHeight().background(appColor))
        }
        if (dataBytes > 0) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(separator))
            Box(Modifier.weight(dataBytes / total).fillMaxHeight().background(dataColor))
        }
        if (cacheBytes > 0) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(separator))
            val fraction = cacheBytes / total
            val width = if (barWidthPx > 0 && fraction * barWidthPx < minCachePx) {
                minCachePx / barWidthPx
            } else {
                fraction
            }
            Box(Modifier.weight(width).fillMaxHeight().background(cacheColor))
        }
    }
}

@Composable
private fun StorageLegend(appColor: Color, dataColor: Color, cacheColor: Color, content: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        LegendItem(appColor, stringResource(id = R.string.settings_storage_app_size), content)
        Spacer(Modifier.width(16.dp))
        LegendItem(dataColor, stringResource(id = R.string.settings_storage_user_data), content)
        Spacer(Modifier.width(16.dp))
        LegendItem(cacheColor, stringResource(id = R.string.settings_storage_cache), content)
    }
}

@Composable
private fun LegendItem(color: Color, text: String, content: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            color = content.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun StorageInfoRow(
    label: String,
    value: String,
    iconRes: Int,
    content: Color,
    isTotal: Boolean = false
) {
    Row(
        modifier = Modifier.height(32.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(content),
            alpha = if (isTotal) 1f else 0.5f,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            fontSize = 16.sp,
            lineHeight = 16.sp,
            color = if (isTotal) content else content.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            text = value,
            fontSize = 16.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.End,
            color = content,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .weight(1f)
        )
    }
}

/**
 * 缓存上限页内非线性刻度滑块（用于「音频缓存上限」与「图片缓存上限」同卡成组排布）：
 * - 头部：裸 SF Symbols 风格图标（无外框）+ 标题 + 右侧裸等宽数字读数（无外框），轻量通透；
 * - 中部：`YosSlider` 离散步进（Mochi 模式自带轨道刻度点与触感吸附；液态玻璃模式补一行低对比刻度点）；
 * - 底部：仅展示首 / 中 / 尾三个参考刻度（如 256 MB · 5 GB · 无限制），并支持直接轻点快速跳转。
 */
@Composable
private fun CacheCapSliderRow(
    @DrawableRes iconRes: Int,
    iconSize: Dp,
    title: String,
    values: List<Int>,
    currentMb: Int,
    unlimitedLabel: String,
    onSelectMb: (Int) -> Unit,
) {
    if (values.size < 2) return
    val isLiquidGlass = SettingsLibrary.BarBlurEffect
    val content = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current

    val lastIndex = values.lastIndex
    val selectedIndex = capStopIndex(values, currentMb)
    val selectedMb = values[selectedIndex]
    val selectedLabel = formatCapStop(selectedMb, unlimitedLabel)
    val midIndex = lastIndex / 2

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.5.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = content.copy(alpha = 0.65f),
                    modifier = Modifier.size(iconSize),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                color = content.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            AnimatedContent(
                targetState = selectedLabel,
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
                label = "cache_cap_value_text",
            ) { label ->
                Text(
                    text = label,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = primary,
                    maxLines = 1,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        YosSlider(
            value = { selectedIndex.toFloat() },
            onValueChange = { raw ->
                val nextIndex = raw.roundToInt().coerceIn(0, lastIndex)
                if (nextIndex != selectedIndex) {
                    if (isLiquidGlass) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelectMb(values[nextIndex])
                }
            },
            valueRange = 0f..lastIndex.toFloat(),
            steps = (values.size - 2).coerceAtLeast(0),
            modifier = Modifier.fillMaxWidth(),
        )

        if (isLiquidGlass) {
            CacheCapLiquidTicks(
                stopCount = values.size,
                selectedIndex = selectedIndex,
            )
            Spacer(modifier = Modifier.height(3.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
        ) {
            CacheCapScaleAnchor(
                label = formatCapStop(values.first(), unlimitedLabel),
                active = selectedIndex == 0,
                content = content,
                modifier = Modifier.align(Alignment.CenterStart),
                onClick = {
                    if (selectedIndex != 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectMb(values.first())
                    }
                },
            )
            CacheCapScaleAnchor(
                label = formatCapStop(values[midIndex], unlimitedLabel),
                active = selectedIndex == midIndex,
                content = content,
                modifier = Modifier.align(Alignment.Center),
                onClick = {
                    if (selectedIndex != midIndex) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectMb(values[midIndex])
                    }
                },
            )
            CacheCapScaleAnchor(
                label = formatCapStop(values.last(), unlimitedLabel),
                active = selectedIndex == lastIndex,
                content = content,
                modifier = Modifier.align(Alignment.CenterEnd),
                onClick = {
                    if (selectedIndex != lastIndex) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectMb(values.last())
                    }
                },
            )
        }
    }
}

@Composable
private fun CacheCapLiquidTicks(
    stopCount: Int,
    selectedIndex: Int,
) {
    if (stopCount < 2) return
    val tickColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.24f)
    val activeColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current.density
    val lastIndex = stopCount - 1

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val cy = size.height / 2f
        for (i in 0..lastIndex) {
            val fraction = i.toFloat() / lastIndex.toFloat()
            val x = sliderAnchorCenterX(
                widthPx = size.width,
                fraction = fraction,
                isLiquidGlass = true,
                density = density,
            )
            val isActive = i == selectedIndex
            drawCircle(
                color = if (isActive) activeColor else tickColor,
                radius = if (isActive) 2.2.dp.toPx() else 1.5.dp.toPx(),
                center = Offset(x, cy),
            )
        }
    }
}

@Composable
private fun CacheCapScaleAnchor(
    label: String,
    active: Boolean,
    content: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color by animateColorAsState(
        targetValue = content.copy(alpha = if (active) 0.84f else 0.40f),
        animationSpec = tween(150),
        label = "cache_cap_anchor_color",
    )
    Text(
        text = label,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        color = color,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
    )
}
