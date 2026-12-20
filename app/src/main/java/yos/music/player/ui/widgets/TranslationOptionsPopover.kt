package yos.music.player.ui.widgets

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import yos.music.player.R
import yos.music.player.code.utils.lrc.LyricCaptionAvailability
import yos.music.player.code.utils.lrc.captionMaskOf
import yos.music.player.code.utils.lrc.nextCaptionToggleState
import yos.music.player.code.utils.lrc.resolveCaptionAvailability
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.ui.pages.TranslationToggleButton
import yos.music.player.ui.widgets.basic.LiquidDropdownColumn
import yos.music.player.ui.widgets.basic.LiquidDropdownRow
import yos.music.player.ui.widgets.basic.LocalBottomOverlayHeight
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.dropdown.DropdownPanelDragSelectState
import yos.music.player.ui.widgets.dropdown.LocalDropdownDarkThemeOverride
import yos.music.player.ui.widgets.dropdown.PopupPositionProvider
import yos.music.player.ui.widgets.dropdown.PopupPositionResult
import yos.music.player.ui.widgets.dropdown.SonifyLiquidMorphMenu
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerGestureState

private val TranslationPopoverMinWidth = 200.dp
private val TranslationPopoverMaxWidth = 240.dp
private val TranslationPopoverGap = 10.dp
private val TranslationPopoverCornerRadius = 22.dp
private val TranslationPopoverRowCornerRadius = 14.dp

/**
 * 翻译选项 Popover 定位器：与触发按钮留出清晰呼吸间距，不遮挡按钮本体。
 *
 * - 竖屏底部触发：[preferAbove] = true，优先长在按钮上方（空间不足时回退到下方）；
 * - 平板横屏顶部触发：[preferAbove] = false，优先长在按钮下方（空间不足时回退到上方）。
 */
@Composable
internal fun rememberTranslationPopoverPositionProvider(
    preferAbove: Boolean,
    gap: Dp = TranslationPopoverGap,
): PopupPositionProvider {
    val density = LocalDensity.current
    val gapPx = with(density) { gap.roundToPx() }
    return remember(preferAbove, gapPx) {
        object : PopupPositionProvider {
            private val margins = PaddingValues(horizontal = 0.dp, vertical = 0.dp)

            override fun calculatePosition(
                anchorBounds: IntRect,
                windowBounds: IntRect,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
                popupMargin: IntRect,
                alignment: PopupPositionProvider.Align,
            ): PopupPositionResult {
                val resolvedAlign = when (alignment) {
                    PopupPositionProvider.Align.Start ->
                        if (layoutDirection == LayoutDirection.Ltr) PopupPositionProvider.Align.Start else PopupPositionProvider.Align.End
                    PopupPositionProvider.Align.End ->
                        if (layoutDirection == LayoutDirection.Ltr) PopupPositionProvider.Align.End else PopupPositionProvider.Align.Start
                    else -> alignment
                }
                val rawX = if (resolvedAlign == PopupPositionProvider.Align.End) {
                    anchorBounds.right - popupContentSize.width - popupMargin.right
                } else {
                    anchorBounds.left + popupMargin.left
                }

                val spaceAbove = anchorBounds.top - gapPx - windowBounds.top - popupMargin.top
                val spaceBelow = windowBounds.bottom - popupMargin.bottom - (anchorBounds.bottom + gapPx)
                val openAbove = if (preferAbove) {
                    spaceAbove >= popupContentSize.height || spaceAbove >= spaceBelow
                } else {
                    spaceBelow < popupContentSize.height && spaceAbove > spaceBelow
                }

                val rawY = if (openAbove) {
                    anchorBounds.top - gapPx - popupContentSize.height
                } else {
                    anchorBounds.bottom + gapPx
                }

                val minX = windowBounds.left + popupMargin.left
                val maxX = (windowBounds.right - popupContentSize.width - popupMargin.right).coerceAtLeast(minX)
                val minY = windowBounds.top + popupMargin.top
                val maxY = (windowBounds.bottom - popupContentSize.height - popupMargin.bottom).coerceAtLeast(minY)

                return PopupPositionResult(
                    offset = IntOffset(
                        x = rawX.coerceIn(minX, maxX),
                        y = rawY.coerceIn(minY, maxY),
                    ),
                    showBelow = !openAbove,
                    showAbove = openAbove,
                )
            }

            override fun getMargins(): PaddingValues = margins
        }
    }
}

/**
 * 播放页长按翻译药丸弹出的 Apple 风格液态玻璃 Popover：
 * - 复用 [SonifyLiquidMorphMenu]（双水滴融合、临界阻尼弹簧、实时节流模糊、预测性返回与磨砂回退）；
 * - 强制深色玻璃（[LocalDropdownDarkThemeOverride]），保证浅色 App 主题下在深色播放页仍清晰可读；
 * - 点击行直接翻转全局偏好且**不自动关闭**，方便连续勾选「译文 / 音译」；
 * - 当前歌曲缺失某轨时对应行置灰不可点（附「暂无」标签），但不清空已保存的全局偏好。
 */
@Composable
internal fun TranslationOptionsPopover(
    visible: Boolean,
    anchorBounds: IntRect,
    alignment: PopupPositionProvider.Align,
    preferAbove: Boolean,
    dragSelectState: DropdownPanelDragSelectState,
    showTranslation: Boolean,
    showPhonetic: Boolean,
    availability: LyricCaptionAvailability,
    onToggleTranslation: () -> Unit,
    onTogglePhonetic: () -> Unit,
    onDismiss: () -> Unit,
) {
    val positionProvider = rememberTranslationPopoverPositionProvider(preferAbove = preferAbove)
    val translationLabel = stringResource(id = R.string.lyrics_share_toggle_translation)
    val phoneticLabel = stringResource(id = R.string.lyrics_share_toggle_phonetic)

    CompositionLocalProvider(
        LocalDropdownDarkThemeOverride provides true,
    ) {
        SonifyLiquidMorphMenu(
            show = visible,
            onDismissRequest = onDismiss,
            glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current,
            anchorBoundsInWindow = anchorBounds,
            positionProvider = positionProvider,
            alignment = alignment,
            sourceHasGlassBackground = false,
            bottomInset = LocalBottomOverlayHeight.current,
            minWidth = TranslationPopoverMinWidth,
            cornerRadius = TranslationPopoverCornerRadius,
            dragSelectState = dragSelectState,
            // 播放页背景含实时流光动画，落定后节流采样底图，面板勾选与弹簧交互仍跑满高刷
            settledRefreshIntervalMs = 33L,
        ) {
            CompositionLocalProvider(
                LocalDropdownDarkThemeOverride provides true,
            ) {
                LiquidDropdownColumn(
                    modifier = Modifier.widthIn(
                        min = TranslationPopoverMinWidth,
                        max = TranslationPopoverMaxWidth,
                    ),
                    onFitsOnScreen = { fits -> dragSelectState.fitsOnScreen = fits },
                ) {
                    LiquidDropdownRow(
                        text = translationLabel,
                        selected = showTranslation,
                        enabled = availability.hasTranslation,
                        isFirst = true,
                        cornerRadius = TranslationPopoverRowCornerRadius,
                        modifier = Modifier.semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(showTranslation)
                        },
                        onClick = onToggleTranslation,
                    )
                    LiquidDropdownRow(
                        text = phoneticLabel,
                        selected = showPhonetic,
                        enabled = availability.hasPhonetic,
                        isLast = true,
                        cornerRadius = TranslationPopoverRowCornerRadius,
                        modifier = Modifier.semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(showPhonetic)
                        },
                        onClick = onTogglePhonetic,
                    )
                }
            }
        }
    }
}

/**
 * 播放页竖屏/平板横屏共用的翻译药丸 + 长按 Popover 组合组件：
 * - 短按：智能总开关（任意一项开着 → 记忆并全关；全关 → 恢复上次组合）；
 * - 长按：弹出液态玻璃 Popover，分别勾选「译文 / 音译」（缺项置灰不可点且保留全局偏好）；
 * - 切离歌词页或控件不可用时自动收起，防止弹出层滞留。
 */
@Composable
internal fun TranslationToggleWithPopover(
    translation: MutableState<Boolean>,
    enabled: Boolean,
    menuOpen: MutableState<Boolean>,
    alignment: PopupPositionProvider.Align,
    preferAbove: Boolean,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dragSelectState = remember { DropdownPanelDragSelectState() }
    val triggerGesture = rememberDropdownTriggerGestureState(dragSelectState)
    var anchorBounds by remember { mutableStateOf(IntRect.Zero) }
    val everOpened = remember { booleanArrayOf(false) }
    if (menuOpen.value) everOpened[0] = true

    LaunchedEffect(enabled) {
        if (!enabled && menuOpen.value) {
            menuOpen.value = false
        }
    }

    val currentLrcEntries = MediaViewModelObject.lrcEntries.value
    val currentSyncedLyrics = MediaViewModelObject.syncedLyrics.value
    val availability = remember(currentLrcEntries, currentSyncedLyrics) {
        resolveCaptionAvailability(currentLrcEntries, currentSyncedLyrics)
    }
    val showTranslation = translation.value
    val showPhonetic = SettingsLibrary.LyricShowPhonetic
    val effectiveLit = (showTranslation && availability.hasTranslation) ||
        (showPhonetic && availability.hasPhonetic)

    val buttonDesc = stringResource(id = R.string.lyric_caption_button_desc)
    val stateDesc = when {
        showTranslation && showPhonetic -> stringResource(id = R.string.lyric_caption_state_both)
        showTranslation -> stringResource(id = R.string.lyric_caption_state_translation)
        showPhonetic -> stringResource(id = R.string.lyric_caption_state_phonetic)
        else -> stringResource(id = R.string.lyric_caption_state_off)
    }

    TranslationToggleButton(
        translation = translation,
        enabled = enabled,
        isActive = effectiveLit,
        isMenuOpen = { menuOpen.value },
        triggerGesture = triggerGesture,
        contentDescription = buttonDesc,
        stateDescription = stateDesc,
        modifier = modifier.onGloballyPositioned { coords ->
            val pos = coords.positionInWindow()
            val bounds = IntRect(
                left = pos.x.toInt(),
                top = pos.y.toInt(),
                right = pos.x.toInt() + coords.size.width,
                bottom = pos.y.toInt() + coords.size.height,
            )
            if (bounds.width > 0 && bounds.height > 0 && bounds != anchorBounds) {
                anchorBounds = bounds
            }
        },
        onLongPress = {
            Vibrator.longClick(context)
            menuOpen.value = true
            onInteraction()
        },
        onPress = {
            val next = nextCaptionToggleState(
                showTranslation = SettingsLibrary.NowPlayingTranslation,
                showPhonetic = SettingsLibrary.LyricShowPhonetic,
                lastActiveMask = SettingsLibrary.LyricLastCaptionMask,
            )
            Vibrator.click(context)
            SettingsLibrary.NowPlayingTranslation = next.showTranslation
            SettingsLibrary.LyricShowPhonetic = next.showPhonetic
            SettingsLibrary.LyricLastCaptionMask = next.lastActiveMask
            translation.value = next.showTranslation
            onInteraction()
        },
    )

    if (everOpened[0]) {
        TranslationOptionsPopover(
            visible = menuOpen.value,
            anchorBounds = anchorBounds,
            alignment = alignment,
            preferAbove = preferAbove,
            dragSelectState = dragSelectState,
            showTranslation = showTranslation,
            showPhonetic = showPhonetic,
            availability = availability,
            onToggleTranslation = {
                Vibrator.click(context)
                val nextTrans = !SettingsLibrary.NowPlayingTranslation
                SettingsLibrary.NowPlayingTranslation = nextTrans
                translation.value = nextTrans
                val mask = captionMaskOf(nextTrans, SettingsLibrary.LyricShowPhonetic)
                if (mask != 0) SettingsLibrary.LyricLastCaptionMask = mask
                onInteraction()
            },
            onTogglePhonetic = {
                Vibrator.click(context)
                val nextPhonetic = !SettingsLibrary.LyricShowPhonetic
                SettingsLibrary.LyricShowPhonetic = nextPhonetic
                val mask = captionMaskOf(SettingsLibrary.NowPlayingTranslation, nextPhonetic)
                if (mask != 0) SettingsLibrary.LyricLastCaptionMask = mask
                onInteraction()
            },
            onDismiss = {
                menuOpen.value = false
                onInteraction()
            },
        )
    }
}
