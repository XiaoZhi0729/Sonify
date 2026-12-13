package yos.music.player.ui.pages.settings.performance.userinterface

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.kyant.capsule.ContinuousRoundedRectangle
import yos.music.player.R
import yos.music.player.code.utils.others.LauncherIconManager
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.AppIconStyle
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.GroupSpacerMedium
import yos.music.player.ui.pages.settings.ListFooter
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.theme.headline
import yos.music.player.ui.theme.headlineDark
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.mochi.mochiPressDeform

private const val ICON_CORNER_PERCENT = 23
private const val MIN_GRID_COLUMNS = 4
private const val MAX_GRID_COLUMNS = 7
private val MAX_CONTENT_WIDTH = 620.dp
private val HERO_ICON_SIZE = 92.dp
private val HERO_ICON_SIZE_SHORT = 64.dp
private val SHORT_SCREEN_HEIGHT = 480
private val GRID_PADDING = 14.dp
private val GRID_CELL_TARGET_WIDTH = 80.dp
private val COMPACT_CELL_WIDTH = 66.dp
private val MAX_TILE_ICON_SIZE = 60.dp
private val GRID_GAP = 8.dp
private val RING_INSET = 3.dp
private val RING_STROKE = 2.5.dp

/** 图标外形：平滑（连续曲率）圆角，与桌面上的图标观感一致。 */
private val iconShape: Shape = ContinuousRoundedRectangle(ICON_CORNER_PERCENT)

/**
 * 桌面图标：预览并选择图标样式，选择后立即应用到桌面。
 */
@Composable
fun AppIconSetting(navController: NavController) {
    SettingBackground {
        Title(
            title = stringResource(id = R.string.settings_app_icon_title),
            onBack = {
                navController.popBackStackSafely()
            },
            titleHorizontalPadding = 34.5.dp,
            content = {
                item("app_icon") {
                    AppIconSettingContent()
                }
            }
        )
    }
}

/**
 * 在 LazyColumn item 的自身重组作用域内读取 [SettingsLibrary] 状态，
 * 避免 `settings-datasaver-state-read-scope-trap` 导致切换后预览与选中态不重组。
 */
@Composable
private fun AppIconSettingContent() {
    val context = LocalContext.current
    val current = AppIconStyle.fromStorage(SettingsLibrary.AppIcon)
    val failedMessage = stringResource(id = R.string.settings_app_icon_failed)
    val isShortScreen = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_HEIGHT

    // 宽屏下限制内容宽度并居中，避免图标网格被拉得过稀
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = MAX_CONTENT_WIDTH)
        ) {
            GroupSpacerMedium()

            // 当前图标：大图预览 + 样式名称 + 说明
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppIconPreview(
                    style = current,
                    modifier = Modifier
                        .size(if (isShortScreen) HERO_ICON_SIZE_SHORT else HERO_ICON_SIZE)
                        .shadow(elevation = 8.dp, shape = iconShape, clip = false)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = current.displayName(),
                    fontSize = 16.5.sp,
                    lineHeight = 20.5.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = stringResource(id = R.string.settings_app_icon_current),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            GroupSpacerMedium()

            ListHeader(content = stringResource(id = R.string.settings_app_icon_header))
            RoundColumn {
                AppIconGrid(
                    current = current,
                    onSelect = { style ->
                        Vibrator.click(context)
                        if (LauncherIconManager.apply(context, style)) {
                            SettingsLibrary.AppIcon = style.storageValue
                        } else {
                            Toast.makeText(context, failedMessage, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            ListFooter(content = stringResource(id = R.string.settings_app_icon_desc))

            GroupSpacer()
        }
    }
}

@Composable
private fun AppIconGrid(
    current: AppIconStyle,
    onSelect: (AppIconStyle) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GRID_PADDING)
    ) {
        // 按目标格宽决定列数，保证每格宽度一致；窄屏至少 4 列，宽屏最多 7 列
        val columns = (maxWidth / GRID_CELL_TARGET_WIDTH)
            .toInt()
            .coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
        val cellWidth = (maxWidth - GRID_GAP * (columns - 1)) / columns
        val iconSize = (cellWidth - (RING_INSET + RING_STROKE) * 2).coerceAtMost(MAX_TILE_ICON_SIZE)
        val labelSize = if (cellWidth < COMPACT_CELL_WIDTH) 12.sp else 13.sp
        val rows = remember(columns) { AppIconStyle.entries.chunked(columns) }

        Column(verticalArrangement = Arrangement.spacedBy(GRID_GAP)) {
            rows.forEach { row ->
                val isFullRow = row.size == columns
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isFullRow) {
                        Arrangement.spacedBy(GRID_GAP)
                    } else {
                        // 末行不足时整体居中，避免图标集中在一侧
                        Arrangement.spacedBy(GRID_GAP, Alignment.CenterHorizontally)
                    },
                ) {
                    row.forEach { style ->
                        AppIconTile(
                            style = style,
                            selected = style == current,
                            iconSize = iconSize,
                            labelSize = labelSize,
                            modifier = Modifier.width(cellWidth),
                            onSelect = onSelect,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconTile(
    style: AppIconStyle,
    selected: Boolean,
    iconSize: Dp,
    labelSize: TextUnit,
    modifier: Modifier = Modifier,
    onSelect: (AppIconStyle) -> Unit,
) {
    val sel by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "appIconTileSelect"
    )
    val ringColor = MaterialTheme.colorScheme.primary
    val labelColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (!selected) {
                        onSelect(style)
                    }
                }
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(iconSize + (RING_INSET + RING_STROKE) * 2)
                .mochiPressDeform()
                .drawBehind {
                    if (sel > 0f) {
                        // 选中描边沿图标外形等距外扩，与图标圆角保持同心
                        val outset = (RING_INSET + RING_STROKE / 2).toPx() * sel
                        val side = size.minDimension - outset * 2
                        val outline = iconShape.createOutline(
                            size = Size(side, side),
                            layoutDirection = layoutDirection,
                            density = this
                        )
                        translate(outset, outset) {
                            drawOutline(
                                outline = outline,
                                color = ringColor,
                                style = Stroke(width = RING_STROKE.toPx() * sel)
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AppIconPreview(
                style = style,
                modifier = Modifier
                    .size(iconSize)
                    .shadow(elevation = 2.dp, shape = iconShape, clip = false)
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        Text(
            text = style.displayName(),
            fontSize = labelSize,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = labelColor,
        )
    }
}

/**
 * 桌面图标预览：按桌面的圆角方形裁剪框显示图标样式。
 */
@Composable
internal fun AppIconPreview(style: AppIconStyle, modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(iconShape)) {
        if (style.previewBackRes != 0) {
            PreviewLayer(painter = painterResource(id = style.previewBackRes), scale = style.previewScale)
        }
        PreviewLayer(painter = painterResource(id = style.previewFrontRes), scale = style.previewScale)
    }
}


/** 图标样式的显示名称。 */
@Composable
internal fun AppIconStyle.displayName(): String = stringResource(id = nameRes)

@Composable
private fun PreviewLayer(painter: Painter, scale: Float) {
    Image(
        painter = painter,
        contentDescription = null,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentScale = ContentScale.FillBounds,
    )
}
