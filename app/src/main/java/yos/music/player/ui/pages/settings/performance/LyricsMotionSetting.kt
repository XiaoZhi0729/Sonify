package yos.music.player.ui.pages.settings.performance

import android.content.res.Configuration
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade
import com.mocharealm.accompanist.lyrics.ui.motion.LyricsMotionStyle
import kotlinx.coroutines.isActive
import yos.music.player.R
import yos.music.player.code.utils.lrc.lyricMainTextStyle
import yos.music.player.code.utils.lrc.lyricRenderStylesFromMain
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.DefaultItem
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.GroupSpacerMedium
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.LyricFollowScrollChain
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.computeLyricFocusBlurPx

@Composable
internal fun lyricsMotionStyleName(style: LyricsMotionStyle): String = stringResource(
    when (style) {
        LyricsMotionStyle.KASUMI -> R.string.lyrics_motion_gentle
        LyricsMotionStyle.LYRICS_X -> R.string.lyrics_motion_snappy
    },
)

private fun motionPreviewUsesColumns(availableWidthDp: Float): Boolean = availableWidthDp >= 600f

private fun motionPreviewHeightDp(windowHeightDp: Float, tablet: Boolean): Float = when {
    tablet -> (windowHeightDp.coerceAtLeast(0f) * 0.38f).coerceAtMost(240f)
    windowHeightDp < 600f -> (windowHeightDp.coerceAtLeast(0f) * 0.5f).coerceAtMost(300f)
    else -> 300f
}

@Composable
fun LyricMotionSetting(navController: NavController) {
    LyricsMotionSettingContent(onBack = { navController.popBackStackSafely() })
}

@Composable
internal fun LyricsMotionSettingContent(
    onBack: () -> Unit,
    clock: LyricsMotionPreviewClock = remember { LyricsMotionPreviewClock() },
) = SettingBackground {
    // The lazy item has unbounded height; use the real page viewport before entering Title.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoColumns = motionPreviewUsesColumns(maxWidth.value)
        val previewHeight = motionPreviewHeightDp(
            windowHeightDp = maxHeight.value,
            tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600,
        ).dp
        Title(
            title = stringResource(R.string.lyrics_motion_title),
            onBack = onBack,
            titleHorizontalPadding = 34.5.dp,
        ) {
            if (twoColumns) {
                item("lyrics_motion_columns") {
                    Column {
                        GroupSpacerMedium()
                        ListHeader(stringResource(R.string.lyrics_motion_preview))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .testTag("lyrics_motion_preview_column"),
                            ) {
                                LyricsMotionPreview(clock, previewHeight)
                            }
                            LyricsMotionOptionsSection(
                                clock = clock,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lyrics_motion_options_column"),
                                topSpacer = false,
                            )
                        }
                    }
                }
            } else {
                item("lyrics_motion_preview") {
                    LyricsMotionPreviewSection(
                        clock = clock,
                        height = previewHeight,
                        modifier = Modifier.testTag("lyrics_motion_preview_column"),
                    )
                }
                item("lyrics_motion_options") {
                    LyricsMotionOptionsSection(
                        clock = clock,
                        modifier = Modifier.testTag("lyrics_motion_options_column"),
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsMotionPreviewSection(
    clock: LyricsMotionPreviewClock,
    height: Dp,
    modifier: Modifier,
) {
    Column(modifier) {
        GroupSpacerMedium()
        ListHeader(stringResource(R.string.lyrics_motion_preview))
        LyricsMotionPreview(clock, height)
    }
}

@Composable
private fun LyricsMotionOptionsSection(
    clock: LyricsMotionPreviewClock,
    modifier: Modifier,
    topSpacer: Boolean = true,
) {
    Column(modifier) {
        if (topSpacer) GroupSpacerMedium()
        RoundColumn {
            Column(Modifier.selectableGroup()) {
                LyricsMotionOption(LyricsMotionStyle.KASUMI, clock)
                Divider()
                LyricsMotionOption(LyricsMotionStyle.LYRICS_X, clock)
            }
        }
        GroupSpacer()
    }
}

@Composable
private fun LyricsMotionOption(style: LyricsMotionStyle, clock: LyricsMotionPreviewClock) {
    // Read inside the actual lazy item's composition so an external reset also updates the row.
    val selected = SettingsLibrary.LyricsMotionStyle == style
    val selection = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "lyricsMotionSelection",
    )
    Box(
        Modifier
            .testTag(if (style == LyricsMotionStyle.KASUMI) "lyrics_motion_kasumi" else "lyrics_motion_lyrics_x")
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            },
    ) {
        DefaultItem(
            title = lyricsMotionStyleName(style),
            titleHighLight = selected,
            onClick = {
                SettingsLibrary.LyricsMotionStyle = style
                // Selecting the current option is still a request to replay the preview.
                clock.replay()
            },
        ) {
            Icon(
                painterResource(R.drawable.ic_ios_checkmark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        alpha = selection.value.coerceIn(0f, 1f)
                        scaleX = 0.8f + 0.2f * selection.value
                        scaleY = scaleX
                    },
            )
        }
    }
}

@Composable
private fun PreviewCardWidthCap(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val capped = ((maxWidth.value - 33f).coerceIn(0f, 600f) + 33f).coerceAtMost(maxWidth.value)
        if (capped == maxWidth.value) {
            content()
        } else {
            Box(Modifier.width(capped.dp)) { content() }
        }
    }
}

@Composable
private fun LyricsMotionPreview(clock: LyricsMotionPreviewClock, viewportHeight: Dp) {
    PreviewPlaybackEffect(clock)
    val style = SettingsLibrary.LyricsMotionStyle
    val foreground = MaterialTheme.colorScheme.onSurface
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val isTabletLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE &&
        config.smallestScreenWidthDp >= 600
    val (focusBlurDeltaPx, focusBlurMaxPx) = computeLyricFocusBlurPx(
        density = density,
        isTabletLandscape = isTabletLandscape,
    )
    val baseMainStyle = lyricMainTextStyle(isLandscape = false)
    val fontScale = SettingsLibrary.LyricFontScale.coerceIn(0.8f, 1.2f)
    val previewMainStyle = baseMainStyle.copy(
        fontSize = 26.sp * fontScale,
        lineHeight = 33.sp * fontScale,
    )
    val renderStyles = remember(previewMainStyle, fontScale) {
        lyricRenderStylesFromMain(
            normal = previewMainStyle,
            subTextSize = 15,
            scale = fontScale,
        )
    }
    val gentleScrollChain = remember { LyricsScrollChain() }
    val showTranslation = SettingsLibrary.NowPlayingTranslation
    val showPhonetic = SettingsLibrary.LyricShowPhonetic
    val useBlur = SettingsLibrary.LyricBlurEffect
    val lineBalance = SettingsLibrary.LyricLineBalance

    PreviewCardWidthCap {
        RoundColumn {
            // A replay owns a fresh preview scroll session; the player's session is never keyed here.
            key(clock.generation) {
                val listState = rememberLyricsLazyListState()
                KaraokeLyricsView(
                    listState = listState,
                    lyrics = lyricsMotionPreviewSyncedLyrics,
                    currentPosition = { clock.positionMs },
                    onLineClicked = { line -> clock.seek(line.start) },
                    onLinePressed = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewportHeight)
                        .padding(horizontal = 20.dp)
                        .testTag("lyrics_motion_preview"),
                    normalLineTextStyle = renderStyles.normal,
                    translationTextStyle = renderStyles.translation,
                    accompanimentLineTextStyle = renderStyles.accompaniment,
                    phoneticTextStyle = renderStyles.phonetic,
                    textColor = foreground,
                    blendMode = BlendMode.SrcOver,
                    useBlurEffect = useBlur,
                    blurDelta = focusBlurDeltaPx,
                    maxBlurRadius = focusBlurMaxPx,
                    showTranslation = showTranslation,
                    showPhonetic = showPhonetic,
                    anchor = LyricsAnchor.Fraction(0.32f),
                    topFade = LyricsFade.ToAnchor(16.dp),
                    bottomFade = LyricsFade.Fraction(0.5f),
                    itemSpacing = 18.dp,
                    scrollAnimationSpec = tween(650, easing = FastOutSlowInEasing),
                    scrollChain = if (style == LyricsMotionStyle.KASUMI) {
                        gentleScrollChain
                    } else {
                        LyricFollowScrollChain
                    },
                    autoScrollResumeDelayMillis = 500,
                    motionProfile = style.profile,
                    lineBalance = lineBalance,
                )
            }
            PreviewControls(clock)
        }
    }
}

/** Lives with the lazy preview card: an offscreen card must not keep requesting frames. */
@Composable
private fun PreviewPlaybackEffect(clock: LyricsMotionPreviewClock) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(clock, lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            clock.setActive(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }
        lifecycle.addObserver(observer)
        clock.setActive(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose {
            lifecycle.removeObserver(observer)
            clock.setActive(false)
        }
    }
    val generation = clock.generation
    LaunchedEffect(clock, clock.active, clock.playing, generation) {
        while (isActive && clock.active && clock.playing) {
            withFrameNanos { clock.onFrame(it, generation) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewControls(clock: LyricsMotionPreviewClock) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PreviewControl(
            label = stringResource(if (clock.playing) R.string.lyrics_motion_pause else R.string.lyrics_motion_play),
            icon = if (clock.playing) R.drawable.ic_nowplaying_pause else R.drawable.ic_nowplaying_play,
            tag = "lyrics_motion_play_pause",
            onClick = clock::togglePlaying,
        )
        PreviewControl(
            label = stringResource(R.string.lyrics_motion_replay),
            icon = R.drawable.ic_lyrics_motion_replay,
            tag = "lyrics_motion_replay",
            onClick = clock::replay,
        )
    }
}

@Composable
private fun PreviewControl(label: String, icon: Int, tag: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 600f),
        label = "lyricsPreviewControlPress",
    )
    val isDark = isFlamingoInDarkMode()
    val containerColor = MaterialTheme.colorScheme.onBackground.copy(
        alpha = if (isDark) 0.11f else 0.08f,
    )
    val contentColor = MaterialTheme.colorScheme.onBackground
    Row(
        Modifier
            .testTag(tag)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .height(48.dp)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(
            targetState = icon,
            animationSpec = tween(180, easing = FastOutSlowInEasing),
            label = "lyricsPreviewControlIcon",
        ) { iconRes ->
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .size(18.dp)
                    .testTag("${tag}_icon"),
            )
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 15.sp,
        )
    }
}
