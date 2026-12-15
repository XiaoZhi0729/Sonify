package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.HomeLayoutStore
import yos.music.player.data.libraries.LibraryLayoutStore
import yos.music.player.data.libraries.LocalLibraryLayoutStore
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.isFlamingoInDarkMode

/**
 * 用户界面页「自定义」卡片顶部的三板块线框缩略预览条（底栏 / 主页 / 资料库）。
 *
 * 参照 Apple 的空间示意图语言：用简化的页面微缩线框高亮“改的是屏幕上哪块区域”，
 * 下方附带实时可见数摘要，点按任意小卡直接进入对应页签。
 */
@Composable
fun LayoutCustomizationPreviewStrip(
    onOpenTab: (LayoutCustomTab) -> Unit,
) {
    val context = LocalContext.current
    val tabs = BottomBarLayoutStore.tabs.value
    val visibleTabCount = tabs.count { it.visible }

    val homeSections by HomeLayoutStore.sections
    val visibleHomeCount = homeSections.count { it.visible }

    val displayMode = SettingsLibrary.libraryDisplayMode
    val showOnlineLibrary = displayMode.showsOnline
    val showLocalLibrary = displayMode.showsLocal
    val librarySections by LibraryLayoutStore.sections
    val localLibrarySections by LocalLibraryLayoutStore.sections
    val visibleLibraryCount =
        (if (showOnlineLibrary) librarySections.count { it.visible } else 0) +
            (if (showLocalLibrary) localLibrarySections.count { it.visible } else 0)
    val totalLibraryCount =
        (if (showOnlineLibrary) librarySections.size else 0) +
            (if (showLocalLibrary) localLibrarySections.size else 0)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LayoutThumbTile(
            modifier = Modifier.weight(1f),
            tab = LayoutCustomTab.BOTTOM_BAR,
            tabCount = visibleTabCount,
            title = stringResource(id = R.string.settings_performance_ui_customize_tab_bottom_bar),
            summary = stringResource(
                id = R.string.settings_performance_ui_customize_summary_tabs,
                visibleTabCount
            ),
            onClick = {
                Vibrator.click(context)
                onOpenTab(LayoutCustomTab.BOTTOM_BAR)
            }
        )
        LayoutThumbTile(
            modifier = Modifier.weight(1f),
            tab = LayoutCustomTab.HOME,
            title = stringResource(id = R.string.settings_performance_ui_customize_tab_home),
            summary = stringResource(
                id = R.string.settings_performance_ui_customize_summary_sections,
                visibleHomeCount,
                homeSections.size
            ),
            onClick = {
                Vibrator.click(context)
                onOpenTab(LayoutCustomTab.HOME)
            }
        )
        LayoutThumbTile(
            modifier = Modifier.weight(1f),
            tab = LayoutCustomTab.LIBRARY,
            title = stringResource(id = R.string.settings_performance_ui_customize_tab_library),
            summary = stringResource(
                id = R.string.settings_performance_ui_customize_summary_sections,
                visibleLibraryCount,
                totalLibraryCount
            ),
            onClick = {
                Vibrator.click(context)
                onOpenTab(LayoutCustomTab.LIBRARY)
            }
        )
    }
}

@Composable
private fun LayoutThumbTile(
    modifier: Modifier,
    tab: LayoutCustomTab,
    title: String,
    summary: String,
    tabCount: Int = 0,
    onClick: () -> Unit,
) {
    val dark = isFlamingoInDarkMode()
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val frameBg = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
    val frameBorder = onSurface.copy(alpha = if (dark) 0.12f else 0.08f)
    val mutedBlock = onSurface.copy(alpha = if (dark) 0.14f else 0.11f)
    val frameShape = remember { ContinuousRoundedRectangle(12.dp) }

    Column(
        modifier = modifier
            .clip(ContinuousRoundedRectangle(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .aspectRatio(0.76f)
                .clip(frameShape)
                .background(frameBg)
                .border(0.75.dp, frameBorder, frameShape),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val padX = w * 0.12f
                val contentW = w - padX * 2f

                when (tab) {
                    LayoutCustomTab.BOTTOM_BAR -> {
                        // 上方弱化内容占位，底部高亮悬浮胶囊底栏
                        drawRoundRect(
                            color = mutedBlock,
                            topLeft = Offset(padX, h * 0.14f),
                            size = Size(contentW * 0.55f, h * 0.09f),
                            cornerRadius = CornerRadius(h * 0.03f),
                        )
                        drawRoundRect(
                            color = mutedBlock,
                            topLeft = Offset(padX, h * 0.29f),
                            size = Size(contentW, h * 0.34f),
                            cornerRadius = CornerRadius(w * 0.08f),
                        )
                        val barH = h * 0.14f
                        val barY = h - padX - barH
                        drawRoundRect(
                            color = accent.copy(alpha = 0.22f),
                            topLeft = Offset(padX, barY),
                            size = Size(contentW, barH),
                            cornerRadius = CornerRadius(barH / 2f),
                        )
                        val dotSize = barH * 0.42f
                        val gap = (contentW - dotSize * tabCount) / (tabCount + 1)
                        for (i in 0 until tabCount) {
                            drawRoundRect(
                                color = if (i == 0) accent else accent.copy(alpha = 0.45f),
                                topLeft = Offset(
                                    padX + gap + i * (dotSize + gap),
                                    barY + (barH - dotSize) / 2f
                                ),
                                size = Size(dotSize, dotSize),
                                cornerRadius = CornerRadius(dotSize / 2f),
                            )
                        }
                    }

                    LayoutCustomTab.HOME -> {
                        // 主页：顶部标题 + 双排横向卡片板块高亮
                        drawRoundRect(
                            color = accent.copy(alpha = 0.85f),
                            topLeft = Offset(padX, h * 0.13f),
                            size = Size(contentW * 0.46f, h * 0.08f),
                            cornerRadius = CornerRadius(h * 0.03f),
                        )
                        val cardW = (contentW - w * 0.06f) / 2f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.28f),
                            topLeft = Offset(padX, h * 0.26f),
                            size = Size(cardW, h * 0.24f),
                            cornerRadius = CornerRadius(w * 0.07f),
                        )
                        drawRoundRect(
                            color = accent.copy(alpha = 0.20f),
                            topLeft = Offset(padX + cardW + w * 0.06f, h * 0.26f),
                            size = Size(cardW, h * 0.24f),
                            cornerRadius = CornerRadius(w * 0.07f),
                        )
                        drawRoundRect(
                            color = accent.copy(alpha = 0.34f),
                            topLeft = Offset(padX, h * 0.56f),
                            size = Size(contentW, h * 0.16f),
                            cornerRadius = CornerRadius(w * 0.06f),
                        )
                        drawRoundRect(
                            color = mutedBlock,
                            topLeft = Offset(padX, h * 0.80f),
                            size = Size(contentW, h * 0.10f),
                            cornerRadius = CornerRadius(h * 0.05f),
                        )
                    }

                    LayoutCustomTab.LIBRARY -> {
                        // 资料库：顶部双小组件 + 2x2 歌单/收藏网格高亮
                        val halfW = (contentW - w * 0.06f) / 2f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.30f),
                            topLeft = Offset(padX, h * 0.14f),
                            size = Size(halfW, h * 0.18f),
                            cornerRadius = CornerRadius(w * 0.07f),
                        )
                        drawRoundRect(
                            color = accent.copy(alpha = 0.22f),
                            topLeft = Offset(padX + halfW + w * 0.06f, h * 0.14f),
                            size = Size(halfW, h * 0.18f),
                            cornerRadius = CornerRadius(w * 0.07f),
                        )
                        val gridGap = w * 0.06f
                        val cellH = h * 0.20f
                        for (row in 0 until 2) {
                            for (col in 0 until 2) {
                                val top = h * 0.38f + row * (cellH + gridGap)
                                val left = padX + col * (halfW + gridGap)
                                drawRoundRect(
                                    color = accent.copy(alpha = if (row == 0 && col == 0) 0.42f else 0.20f),
                                    topLeft = Offset(left, top),
                                    size = Size(halfW, cellH),
                                    cornerRadius = CornerRadius(w * 0.06f),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = summary,
            fontSize = 11.5.sp,
            color = onSurface.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
