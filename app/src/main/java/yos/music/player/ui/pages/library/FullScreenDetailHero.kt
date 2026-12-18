package yos.music.player.ui.pages.library

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import yos.music.player.observeBottomChromePageScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import yos.music.player.ui.widgets.basic.recordTitleTopBand
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.utils.artist.HeroBakeCache
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import yos.music.player.ui.navigation.ArtistPageAppearance
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import yos.music.player.ui.navigation.cirro.ReportNavigationBackground
import yos.music.player.ui.navigation.DetailPaletteSeed
import yos.music.player.ui.navigation.DetailResolvedColors
import yos.music.player.ui.navigation.DetailStatusBarAppearanceEffect
import yos.music.player.ui.navigation.LocalBackdropSecondaryText
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.PageGradient
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.navigation.computeBrightCoverInDarkFactor
import yos.music.player.ui.navigation.computeHeroCoverDimAlpha
import yos.music.player.ui.navigation.detailIdentitySeed
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextSource
import yos.music.player.ui.navigation.resolveDetailColors
import yos.music.player.ui.navigation.resolveDetailStatusBarDarkIcons
import yos.music.player.ui.pages.library.artists.artistBackdropReady
import yos.music.player.ui.pages.library.artists.bakeHeroReflection
import yos.music.player.ui.pages.library.artists.computeArtistHeroStretchTransform
import yos.music.player.ui.pages.library.artists.createHeroReflectionRenderEffect
import yos.music.player.ui.pages.library.artists.drawHeroPhotoAndReflection
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageColor
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.TitleBar
import yos.music.player.ui.widgets.basic.TitleOverlayHost
import yos.music.player.ui.widgets.basic.TitleOverlayHostSlot
import yos.music.player.ui.widgets.basic.coverCacheKey
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import yos.music.player.ui.widgets.basic.hiresCoverUrl
import yos.music.player.ui.widgets.mochi.MochiRefreshIndicator
import yos.music.player.ui.widgets.mochi.MochiRefreshState
import yos.music.player.ui.widgets.mochi.mochiRefreshHold
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 详情页（歌单 / 专辑 / 排行榜）全屏 Hero 烘焙配方参数。
 *
 * 与歌手页（v17）共用同一套 AGSL 32 点黄金角渐进模糊 + API<33 金字塔回退引擎，
 * 区别仅在于几何微调：方形专辑/歌单/榜单封面上半部常含文字或图形主体，因此将起雾点
 * 略微下压至 0.74（上部 74% 保持 100% 锐利），再叠加前端多段 smoothstep 色幕渐变，
 * 实现任意封面（含深色模式下的纯白封面）到 HCT 底色的零接缝融合。
 */
internal const val CollectionHeroBakeRecipeVersion = 2
internal const val CollectionReflectionBlurStartPhotoFraction = 0.72f
internal const val CollectionReflectionFadeStartFraction = 0.45f
internal const val CollectionReflectionFadeEndFraction = 0.22f
internal const val CollectionReflectionFadePower = 1.8f
internal const val CollectionReflectionMaxBlurDp = 96f
private const val CollectionHeroBakeMaxWidthPx = 1024f
private const val CollectionHeroBakeMaxWidthLandscapePx = 1280f

private val CollectionHeroBakeGate = Mutex()

internal const val DetailHeroItemKey = "DetailHero"

/**
 * 全屏沉浸式详情页通用容器（在线歌单 / 喜爱 / 在线专辑 / 本地专辑 / 排行榜共用）。
 *
 * 视觉与工程特性：
 * - 封面出血至状态栏后方（y = 0）；竖屏手机 1:1 满宽，平板与横屏居中 1:1 + 左右 35% 镜像渐进模糊翼；
 * - 后台一次性烘焙 AGSL 渐进模糊倒影并落盘至 [HeroBakeCache]，滚动阶段零着色器开销；
 * - 下拉越界时顶部钉住等比拉伸，兼容歌单页下拉刷新；
 * - 顶栏浮层保持液态玻璃圆钮始终可读，滚过 Hero 后渐进模糊背板 + 居中折叠小标题滑入；
 * - 根据封面顶部 12% 亮度与滚动位置自动切换系统状态栏黑白图标；
 * - 向 [ArtistPageAppearance] 注册当前页面底色，与底栏胶囊/迷你播放器遮罩逐帧同步过渡。
 */
@Composable
internal fun FullScreenDetailScaffold(
    title: String,
    identityKey: String,
    coverModel: Any?,
    paletteSeed: DetailPaletteSeed?,
    resolvedColors: DetailResolvedColors,
    listState: LazyListState,
    entryId: String,
    scrimTransition: PageScrimTransition?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    fallbackIconRes: Int = R.drawable.ic_library_link_icon_songs,
    useTrackGradient: Boolean = false,
    pageGradient: PageGradient? = null,
    refreshState: MochiRefreshState? = null,
    rightBarIcon: (@Composable RowScope.() -> Unit)? = null,
    overlayContent: (@Composable BoxScope.() -> Unit)? = null,
    heroOverlayContent: @Composable ColumnScope.(
        colors: DetailResolvedColors,
        animatedBgColor: State<Color>,
        heroOverlapHeight: Dp,
    ) -> Unit,
    listContent: LazyListScope.(
        colors: DetailResolvedColors,
        animatedBgColor: State<Color>,
    ) -> Unit,
) {
    val context = LocalContext.current
    val isAppDark = isFlamingoInDarkMode()
    val themeBackground = if (isAppDark) Color.Black else Color.White

    // 封面升级到高清档（字符串 URL 走 hiresCoverUrl，本地 Uri 原样透传）
    val resolvedCoverModel: Any? = remember(coverModel) {
        when (coverModel) {
            is String -> coverModel.takeIf { it.isNotBlank() }?.let { hiresCoverUrl(it) }
            else -> coverModel
        }
    }
    val coverCacheKeyStr = remember(resolvedCoverModel) {
        resolvedCoverModel?.toString()?.takeIf { it.isNotBlank() }
    }

    var heroImageFailed by remember(coverCacheKeyStr) { mutableStateOf(false) }
    val heroDecodeFailed = remember(coverCacheKeyStr) { mutableStateOf(false) }
    val noUsableCover = resolvedCoverModel == null || heroImageFailed || heroDecodeFailed.value

    // 无封面（如空歌单或解码失败）时用稳定的 HCT 身份色，避免白板/黑板
    val identitySeed = remember(identityKey, isAppDark, noUsableCover) {
        if (noUsableCover && !resolvedColors.hasCoverSeed) {
            detailIdentitySeed(identityKey.ifBlank { title }, isAppDark)
        } else null
    }
    val effectiveColors = remember(resolvedColors, identitySeed, isAppDark) {
        if (identitySeed != null) resolveDetailColors(identitySeed, isAppDark)
        else resolvedColors
    }
    val effectiveSeed = paletteSeed ?: identitySeed

    val hasAnimatedBefore = remember(identityKey) {
        mutableStateOf(effectiveColors.hasCoverSeed)
    }
    if (effectiveColors.hasCoverSeed && !hasAnimatedBefore.value) {
        hasAnimatedBefore.value = true
    }
    val bgColorState = animateColorAsState(
        targetValue = effectiveColors.bgColor,
        animationSpec = if (hasAnimatedBefore.value) tween(550) else tween(0),
        label = "detailFullScreenBg",
    )
    val contentColor = if (useTrackGradient) {
        if (isAppDark) Color.White else Color(0xFF161616)
    } else {
        effectiveColors.contentColor
    }
    val placeholderBg = remember(isAppDark) {
        if (isAppDark) Color(0xFF141416) else Color(0xFFF5F5F7)
    }

    val scrimTargetColorState = remember(useTrackGradient, pageGradient, themeBackground) {
        derivedStateOf {
            if (useTrackGradient) {
                pageGradient?.current()?.stops?.firstOrNull() ?: themeBackground
            } else {
                bgColorState.value
            }
        }
    }

    val pageTransition = LocalPageTransitionState.current

    // 单次软件位图解码：仅用于 Hero 倒影烘焙；API 33+ 有实时硬件渐进模糊层顶住首帧，
    // 故继续错开 375ms 展开弹簧避免动画中途 CPU 抢帧；API < 33 直接后台解码以免横屏久等。
    val heroBitmap = remember(coverCacheKeyStr) { mutableStateOf<Bitmap?>(null) }
    val heroRevealed = remember(coverCacheKeyStr) {
        mutableStateOf(effectiveColors.hasCoverSeed || noUsableCover)
    }
    LaunchedEffect(coverCacheKeyStr, noUsableCover, pageTransition) {
        if (resolvedCoverModel == null || coverCacheKeyStr == null || heroImageFailed || heroDecodeFailed.value) {
            if (noUsableCover) heroRevealed.value = true
            return@LaunchedEffect
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pageTransition?.awaitNearlySettled()
        }
        val bitmap = runCatching {
            context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(resolvedCoverModel)
                    .allowHardware(false)
                    .size(1024)
                    .memoryCacheKey("detail-hero:$coverCacheKeyStr")
                    .diskCacheKey(coverCacheKeyStr)
                    .build()
            ).drawable?.toBitmap()
        }.getOrNull() ?: run {
            heroDecodeFailed.value = true
            heroRevealed.value = true
            return@LaunchedEffect
        }
        heroBitmap.value = bitmap
        heroRevealed.value = true
    }

    // 使用默认 DefaultOnDraw + reuseContent = true：将整页底色 DetailPageBackdropFill 放入录制子树内，
    // 让专辑/歌单详情页滚动时单遍录制直绘上屏，省去 2x 整页重绘开销。
    val titleBackdrop = rememberLayerBackdrop()
    val overlayHost = remember { TitleOverlayHost() }
    val secondaryTextSource = rememberBackdropSecondaryTextSource(
        metaProvider = { effectiveColors.secondaryMetaStyle() },
        bodyProvider = { effectiveColors.secondaryBodyStyle() },
    )

    CompositionLocalProvider(
        LocalContentColor provides contentColor,
        // 提供稳定的目标底色，避免 550ms 底色渐变动画每帧穿透 CompositionLocal 引发整页重组；
        // TitleBar 顶栏背景仅在滚过 55% Hero 后才出现，rememberGlasmioTitleBackdrop 已通过绘制期 State 跟随过渡。
        LocalTitlePageColor provides if (useTrackGradient) themeBackground else effectiveColors.bgColor,
        LocalTitlePageGlasmioBackdrop provides titleBackdrop,
        LocalTitleOverlayHost provides overlayHost,
        LocalBackdropSecondaryText provides if (useTrackGradient) null else secondaryTextSource,
    ) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val configuration = LocalConfiguration.current
            val isTablet = configuration.smallestScreenWidthDp >= 600
            val isLandscape = maxWidth > maxHeight
            val portraitTablet = isTablet && !isLandscape

            // Hero 几何：
            // - 手机竖屏：1:1 全宽（常规机刚好占屏高 ~45%，短屏封顶 50% 屏高保证首屏可见曲目）
            // - 平板竖屏：居中 1:1 + 左右镜像羽化翼，高度封顶 46% 屏高（上限 460dp）
            // - 横屏（手机/平板）：居中 1:1 + 左右镜像羽化翼，高度取 54% 屏高
            val heroHeight = when {
                isLandscape -> (maxHeight * 0.54f).coerceIn(200.dp, 420.dp)
                portraitTablet -> minOf(maxWidth, maxHeight * 0.46f).coerceIn(260.dp, 460.dp)
                else -> minOf(maxWidth, maxHeight * 0.50f).coerceAtLeast(220.dp)
            }
            val extendSides = isLandscape || (portraitTablet && maxWidth > heroHeight + 8.dp)
            val heroMaxWidth = maxWidth
            val bandHeight = (heroHeight * 0.52f).coerceIn(120.dp, 196.dp)
            // 标题区柔和压进 Hero 底部过渡区的重叠高度（同时保证上部 ~76% 封面完全无遮挡）
            val heroOverlapHeight = (heroHeight * 0.22f).coerceIn(64.dp, 96.dp)

            val density = LocalDensity.current
            val heroHeightPx = with(density) { heroHeight.toPx() }
            val bandHeightPx = with(density) { bandHeight.toPx() }
            val bakeWidthPx = with(density) { heroMaxWidth.toPx() }
            val maxBlurPx = with(density) { CollectionReflectionMaxBlurDp.dp.toPx() }

            val maxBakeWidthPx = if (extendSides) CollectionHeroBakeMaxWidthLandscapePx else CollectionHeroBakeMaxWidthPx
            val bakeScale = (maxBakeWidthPx / bakeWidthPx).coerceAtMost(1f)
            val bakeW = (bakeWidthPx * bakeScale).roundToInt().coerceAtLeast(1)
            val bakePhotoH = (heroHeightPx * bakeScale).roundToInt().coerceAtLeast(1)
            val bakeBandH = (bandHeightPx * bakeScale).roundToInt().coerceAtLeast(1)
            val bakeBlurPx = maxBlurPx * bakeScale
            val bakeCacheKey = remember(coverCacheKeyStr, extendSides, bakeW, bakePhotoH, bakeBandH) {
                coverCacheKeyStr?.let {
                    "col-v$CollectionHeroBakeRecipeVersion|$it|ext$extendSides|${bakeW}x${bakePhotoH}x${bakeBandH}"
                }
            }

            var bakedHero by remember(coverCacheKeyStr, extendSides) {
                mutableStateOf(bakeCacheKey?.let(HeroBakeCache::memoryGet))
            }
            var pendingHeroBake by remember(coverCacheKeyStr, extendSides) {
                mutableStateOf<ImageBitmap?>(null)
            }
            var backdropBakeSettled by remember(coverCacheKeyStr, extendSides) {
                mutableStateOf(false)
            }

            var transitionSettledForContent by remember(identityKey) {
                mutableStateOf(
                    pageTransition == null ||
                        !pageTransition.isTransitioning.value ||
                        pageTransition.isReopen
                )
            }
            LaunchedEffect(identityKey, pageTransition) {
                if (transitionSettledForContent) return@LaunchedEffect
                pageTransition?.awaitNearlySettled()
                transitionSettledForContent = true
            }

            ReportNavigationBackground(
                remember(scrimTargetColorState) {
                    ColorProducer { scrimTargetColorState.value }
                }
            )

            // 首帧同步命中卡片已有内存缓存键：确保卡片展开的前 30% 淡入阶段零闪烁直接出图，
            // 并供 API 33+ 首帧硬件渐进模糊层零复制、零解码直接复用显存位图。
            val hasCachedHiresHero = remember(coverCacheKeyStr) {
                val memCache = context.imageLoader.memoryCache
                coverCacheKeyStr != null && (
                    memCache?.get(MemoryCache.Key("detail-hero-hw:$coverCacheKeyStr")) != null ||
                        memCache?.get(MemoryCache.Key("detail-hero:$coverCacheKeyStr")) != null
                    )
            }
            val initialCachedCoverBitmap: Bitmap? = remember(coverModel, resolvedCoverModel, coverCacheKeyStr) {
                val memCache = context.imageLoader.memoryCache ?: return@remember null
                listOfNotNull(
                    coverCacheKeyStr?.let { "detail-hero-hw:$it" },
                    coverCacheKeyStr?.let { "detail-hero:$it" },
                    coverCacheKey(resolvedCoverModel, ImageQuality.RAW),
                    coverCacheKey(resolvedCoverModel, ImageQuality.HIGH),
                    coverCacheKey(coverModel, ImageQuality.HIGH),
                    coverCacheKey(resolvedCoverModel, ImageQuality.LOW),
                    coverCacheKey(coverModel, ImageQuality.LOW),
                ).firstNotNullOfOrNull { key ->
                    memCache[MemoryCache.Key(key)]?.bitmap?.takeIf { !it.isRecycled }
                }
            }
            val liveFallbackBitmap = remember(coverCacheKeyStr) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(coverModel, resolvedCoverModel, coverCacheKeyStr, noUsableCover, bakedHero, initialCachedCoverBitmap) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
                if (noUsableCover || bakedHero != null || initialCachedCoverBitmap != null || liveFallbackBitmap.value != null) {
                    return@LaunchedEffect
                }
                val requestData = coverModel ?: resolvedCoverModel
                val bmp = runCatching {
                    context.imageLoader.execute(
                        ImageRequest.Builder(context)
                            .data(requestData)
                            .allowHardware(true)
                            .size(1024)
                            .apply {
                                coverCacheKeyStr?.let { diskCacheKey(it) }
                            }
                            .build()
                    ).drawable?.toBitmap()
                }.getOrNull()
                if (bmp != null && !bmp.isRecycled) {
                    liveFallbackBitmap.value = bmp
                }
            }
            val liveHeroBitmap: Bitmap? = heroBitmap.value?.takeIf { !it.isRecycled }
                ?: liveFallbackBitmap.value?.takeIf { !it.isRecycled }
                ?: initialCachedCoverBitmap?.takeIf { !it.isRecycled }
            val useLiveHeroBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !noUsableCover &&
                bakedHero == null &&
                liveHeroBitmap != null
            val placeholderCacheKey = remember(coverModel, resolvedCoverModel, coverCacheKeyStr) {
                val memCache = context.imageLoader.memoryCache
                listOfNotNull(
                    coverCacheKeyStr?.let { "detail-hero-hw:$it" },
                    coverCacheKeyStr?.let { "detail-hero:$it" },
                    coverCacheKey(resolvedCoverModel, ImageQuality.RAW),
                    coverCacheKey(resolvedCoverModel, ImageQuality.HIGH),
                    coverCacheKey(coverModel, ImageQuality.HIGH),
                    coverCacheKey(resolvedCoverModel, ImageQuality.LOW),
                    coverCacheKey(coverModel, ImageQuality.LOW),
                ).firstOrNull { key ->
                    memCache?.get(MemoryCache.Key(key)) != null
                } ?: coverCacheKey(resolvedCoverModel, ImageQuality.HIGH)
                    ?: coverCacheKey(coverModel, ImageQuality.HIGH)
            }

            LaunchedEffect(coverCacheKeyStr, extendSides, bakeW, bakePhotoH, bakeBandH, heroBitmap.value, pageTransition) {
                if (noUsableCover) return@LaunchedEffect
                val cacheKey = bakeCacheKey ?: return@LaunchedEffect
                HeroBakeCache.memoryGet(cacheKey)?.let {
                    bakedHero = it
                    return@LaunchedEffect
                }
                // 磁盘缓存走纯 IO 线程，不碰 GPU；不等展开弹簧即可先行载入，避免冷启重访仍卡 375ms
                withContext(Dispatchers.IO) { HeroBakeCache.load(context, cacheKey) }?.let {
                    bakedHero = it
                    return@LaunchedEffect
                }
                // 仅 API 33+（已有首帧硬件渐进模糊层顶住）才将重型 HardwareRenderer 回读烘焙错开 375ms 展开弹簧
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pageTransition?.awaitNearlySettled()
                }
                val src = heroBitmap.value ?: return@LaunchedEffect
                val bakedBitmap = CollectionHeroBakeGate.withLock {
                    currentCoroutineContext().ensureActive()
                    withContext(Dispatchers.Default) {
                        try {
                            bakeHeroReflection(
                                src = src,
                                widthPx = bakeW,
                                photoHeightPx = bakePhotoH,
                                bandHeightPx = bakeBandH,
                                maxBlurRadiusPx = bakeBlurPx,
                                extendSides = extendSides,
                                blurStartPhotoFraction = CollectionReflectionBlurStartPhotoFraction,
                                fadeStartFraction = CollectionReflectionFadeStartFraction,
                                fadeEndFraction = CollectionReflectionFadeEndFraction,
                                fadePower = CollectionReflectionFadePower,
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            android.util.Log.w("DetailHero", "collection hero reflection bake failed", t)
                            null
                        }
                    }
                }
                if (bakedBitmap == null) {
                    backdropBakeSettled = true
                    return@LaunchedEffect
                }
                HeroBakeCache.put(context, cacheKey, bakedBitmap)
                val img = bakedBitmap.asImageBitmap()
                if (bakedHero == null && !listState.isScrollInProgress) {
                    bakedHero = img
                } else {
                    pendingHeroBake = img
                }
            }

            LaunchedEffect(pendingHeroBake) {
                if (pendingHeroBake == null) return@LaunchedEffect
                snapshotFlow { !listState.isScrollInProgress && detailHeroOffsetInViewport(listState) != null }
                    .first { it }
                bakedHero = pendingHeroBake ?: return@LaunchedEffect
                pendingHeroBake = null
            }

            val backdropReady = effectiveColors.hasCoverSeed ||
                bakedHero != null ||
                useLiveHeroBlur ||
                artistBackdropReady(
                    immersiveBackdrop = true,
                    avatarAbsent = noUsableCover,
                    contentResolved = heroRevealed.value,
                    bakeSettled = bakedHero != null || pendingHeroBake != null ||
                        backdropBakeSettled || heroDecodeFailed.value,
                )
            val backdropAlphaState = animateFloatAsState(
                targetValue = if (backdropReady) 1f else 0f,
                animationSpec = if (backdropReady) tween(360) else tween(0),
                label = "detailBackdropReveal",
            )

            // 注册底栏遮罩与染色（Tab 根页开启封面渐变时交由外层 PageGradientRoot 注册）
            if (!useTrackGradient && entryId.isNotBlank() && scrimTransition != null) {
                val scrimColorState = remember(placeholderBg) {
                    derivedStateOf {
                        lerp(placeholderBg, bgColorState.value, backdropAlphaState.value)
                    }
                }
                DisposableEffect(entryId, scrimColorState, scrimTransition) {
                    val registration = ArtistPageAppearance.register(
                        entryId,
                        scrimColorState,
                        scrimTransition,
                    )
                    onDispose { ArtistPageAppearance.unregister(entryId, registration) }
                }
            }

            // 滚动门限：
            // - heroScrolledOut：首帧 LazyColumn 尚未测量（visibleItemsInfo 为空）时按 firstVisibleItemIndex 判定，
            //   避免首帧误判为已滚出而跳过挂载 Hero，导致 titleBackdrop 录成纯色空墙并锁死整个转场期的玻璃效果。
            // - barBackgroundVisible：封面滚过 55% 时渐入顶栏渐进模糊背板
            // - showSmallTitle：封面底部滚过顶栏时浮现居中折叠小标题
            val heroScrolledOut = remember(listState, heroHeightPx) {
                derivedStateOf {
                    val visible = listState.layoutInfo.visibleItemsInfo
                    val heroInfo = visible.firstOrNull()?.takeIf { it.key == DetailHeroItemKey }
                    isDetailHeroScrolledOut(
                        visibleItemsEmpty = visible.isEmpty(),
                        heroItemOffset = heroInfo?.offset,
                        heroHeightPx = heroHeightPx,
                        firstVisibleItemIndex = listState.firstVisibleItemIndex,
                    )
                }
            }
            val barBackgroundVisible = remember(listState, heroHeightPx) {
                derivedStateOf {
                    if (listState.firstVisibleItemIndex > 0) true
                    else listState.firstVisibleItemScrollOffset > heroHeightPx * 0.55f
                }
            }
            val showSmallTitle = remember(listState, heroHeightPx) {
                derivedStateOf {
                    if (listState.firstVisibleItemIndex > 0) true
                    else listState.firstVisibleItemScrollOffset > heroHeightPx * 0.85f
                }
            }

            // 柔光暗房系数（仅「深色页面 + 亮封面」平滑生效，暗封面与浅色模式恒为 0）：
            // 同步驱动封面温和压光、超长丝绸渐变起笔抬高与状态栏有效亮度估算。
            val effectiveIsDark = if (useTrackGradient) isAppDark else effectiveColors.isDarkPage
            val brightDarkFactor = remember(effectiveSeed, effectiveIsDark) {
                computeBrightCoverInDarkFactor(effectiveSeed, effectiveIsDark)
            }
            val heroDimAlphaTarget = remember(brightDarkFactor) {
                computeHeroCoverDimAlpha(brightDarkFactor)
            }
            val heroDimAlphaState = animateFloatAsState(
                targetValue = heroDimAlphaTarget,
                animationSpec = tween(360),
                label = "detailHeroDimAlpha",
            )
            // 超长渐变幕几何：常规封面 58% 起笔（保护 TOP500 等居中封面文字）；
            // 深色模式亮封面柔和提前至 44% 起笔、~247dp 长行程化开，到标题行已稳托 65%~75% 底色。
            val scrimStartFraction = 0.58f - 0.14f * brightDarkFactor
            val scrimEndBandFraction = 0.18f - 0.10f * brightDarkFactor

            // 状态栏黑白图标动态同步：未滚过 Hero 看封面顶部 12% 经柔光压暗后的实际亮度，滚过后看页面底色明暗
            val statusBarDarkIcons = remember(
                effectiveSeed,
                effectiveColors.isDarkPage,
                barBackgroundVisible.value,
                useTrackGradient,
                isAppDark,
                heroDimAlphaTarget,
            ) {
                if (barBackgroundVisible.value && useTrackGradient) {
                    !isAppDark
                } else {
                    resolveDetailStatusBarDarkIcons(
                        seed = effectiveSeed,
                        isDarkPage = effectiveColors.isDarkPage,
                        scrolledPastHero = barBackgroundVisible.value,
                        isAppDark = isAppDark,
                        coverDimAlpha = heroDimAlphaTarget,
                    )
                }
            }
            DetailStatusBarAppearanceEffect(
                entryId = entryId,
                darkIcons = statusBarDarkIcons,
            )

            val heroOverscrollY = remember { mutableFloatStateOf(0f) }
            val heroScrollAlpha = rememberDetailHeroScrollAlpha(
                listState = listState,
                overscrollYState = heroOverscrollY,
                heroHeightPx = heroHeightPx,
                bandHeightPx = bandHeightPx,
            )
            val statusBarTopPx = yos.music.player.ui.widgets.basic.rawStatusBarsTopPx()
            val topBandCaptureHeight = remember(statusBarTopPx, density) {
                with(density) { statusBarTopPx.toDp() + 140.dp }
            }
            var asyncHeroLoaded by remember(coverCacheKeyStr) { mutableStateOf(false) }
            val heroBackdropSync = remember(titleBackdrop) {
                object {
                    var initialized = false
                    var lastNoUsableCover = false
                    var lastBakedHero: ImageBitmap? = null
                    var lastLiveBitmap: Bitmap? = null
                    var lastAsyncLoaded = false
                    var lastExtendSides = false
                }
            }
            val recordedContentVersion = remember(titleBackdrop) { mutableIntStateOf(0) }
            val minContentVersionForHero = remember(titleBackdrop) { mutableIntStateOf(1) }
            SideEffect {
                if (!heroBackdropSync.initialized) {
                    heroBackdropSync.initialized = true
                    heroBackdropSync.lastNoUsableCover = noUsableCover
                    heroBackdropSync.lastBakedHero = bakedHero
                    heroBackdropSync.lastLiveBitmap = liveHeroBitmap
                    heroBackdropSync.lastAsyncLoaded = asyncHeroLoaded
                    heroBackdropSync.lastExtendSides = extendSides
                } else if (
                    heroBackdropSync.lastNoUsableCover != noUsableCover ||
                    heroBackdropSync.lastBakedHero !== bakedHero ||
                    heroBackdropSync.lastLiveBitmap !== liveHeroBitmap ||
                    heroBackdropSync.lastAsyncLoaded != asyncHeroLoaded ||
                    heroBackdropSync.lastExtendSides != extendSides
                ) {
                    heroBackdropSync.lastNoUsableCover = noUsableCover
                    heroBackdropSync.lastBakedHero = bakedHero
                    heroBackdropSync.lastLiveBitmap = liveHeroBitmap
                    heroBackdropSync.lastAsyncLoaded = asyncHeroLoaded
                    heroBackdropSync.lastExtendSides = extendSides
                    val nextRequired = recordedContentVersion.intValue + 1
                    if (minContentVersionForHero.intValue < nextRequired) {
                        minContentVersionForHero.intValue = nextRequired
                    }
                }
            }
            val pageFrozen = yos.music.player.ui.navigation.cirro.LocalCirroPageFrozen.current
            val titleBackdropCaptureEnabled by remember(
                pageTransition,
                pageFrozen,
                overlayHost,
                recordedContentVersion,
                minContentVersionForHero,
            ) {
                derivedStateOf {
                    shouldEnableDetailTitleBackdrop(
                        needsFullBackdrop = overlayHost.needsFullBackdrop,
                        isTransitioning = pageTransition?.isTransitioning?.value == true || pageFrozen(),
                        backdropContentVersion = recordedContentVersion.intValue,
                        minRequiredContentVersion = minContentVersionForHero.intValue,
                    )
                }
            }
            val registeredCleanBackdrop = yos.music.player.ui.widgets.basic.rememberRegisteredActiveContentBackdrop(
                backdrop = titleBackdrop,
            )
            val topBandSource = yos.music.player.ui.widgets.basic.rememberSonifyTitleTopBandSource(backdrop = titleBackdrop)
            val titleBackdropMaxCaptureHeight by remember(overlayHost, topBandCaptureHeight, registeredCleanBackdrop) {
                derivedStateOf {
                    // 注册为纯净页面源或有展开下拉菜单时保持 Dp.Unspecified，走 LayerBackdropNode 单层 reuseContent 快路径
                    // 并覆盖底部 240dp 供底栏/迷你播放器切片采样。
                    if (registeredCleanBackdrop || overlayHost.needsFullBackdrop) Dp.Unspecified else topBandCaptureHeight
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { topBandSource.rootCoordinates[0] = it }
                    .clipToBounds()
                    .drawWithContent {
                        drawContent()
                        if (titleBackdropCaptureEnabled &&
                            recordedContentVersion.intValue < minContentVersionForHero.intValue
                        ) {
                            recordedContentVersion.intValue = minContentVersionForHero.intValue
                        }
                    }
                    .recordTitleTopBand(
                        source = topBandSource,
                        backdrop = titleBackdrop,
                        maxHeight = topBandCaptureHeight,
                        active = { titleBackdropCaptureEnabled },
                    )
                    .conditionalLayerBackdrop(
                        backdrop = titleBackdrop,
                        captureEnabled = titleBackdropCaptureEnabled,
                        maxCaptureHeight = titleBackdropMaxCaptureHeight,
                        reuseContent = true,
                    )
                    .trackBackdropPosition(titleBackdrop)
            ) {
                // 整页底色层（放入录制子树内以启用 DefaultOnDraw + reuseContent=true 单遍录制，
                // 仍由叶子绘制期读取动画色与透明度，避免 360~550ms 过渡期触发整页重组）
                DetailPageBackdropFill(
                    useTrackGradient = useTrackGradient,
                    pageGradient = pageGradient,
                    themeBackground = themeBackground,
                    bgColorState = bgColorState,
                    placeholderBg = placeholderBg,
                    alphaState = backdropAlphaState,
                )

                // 全屏 Hero 背景层（照片 + 烘焙倒影 / 无封面柔和渐变）
                if (!heroScrolledOut.value) {
                    if (noUsableCover) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .detailHeroStretchLayer(
                                    listState = listState,
                                    overscrollYState = heroOverscrollY,
                                    heroHeightPx = heroHeightPx,
                                    fadeWithViewport = true,
                                    backdropAlphaState = backdropAlphaState,
                                )
                        ) {
                            DetailFallbackHeroArtwork(
                                bgColorState = scrimTargetColorState,
                                contentColor = contentColor,
                                iconRes = fallbackIconRes,
                            )
                        }
                    } else if (bakedHero != null) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(heroHeight + bandHeight)
                                .detailHeroStretchLayer(
                                    listState = listState,
                                    overscrollYState = heroOverscrollY,
                                    heroHeightPx = heroHeightPx,
                                    offscreen = useTrackGradient,
                                )
                                .drawWithCache {
                                    val startY = heroHeightPx * scrimStartFraction
                                    val endY = (heroHeightPx + bandHeightPx * scrimEndBandFraction).coerceAtMost(size.height)
                                    val cachedMask = if (useTrackGradient) {
                                        buildHeroSmoothAlphaMaskCache(
                                            startY = startY,
                                            endY = endY,
                                            totalHeight = size.height,
                                        )
                                    } else null
                                    val cachedSolidFade = if (!useTrackGradient) {
                                        HeroSolidFadeCache(
                                            startY = startY,
                                            endY = endY,
                                            totalHeight = size.height,
                                        )
                                    } else null
                                    onDrawWithContent {
                                        val scrollA = heroScrollAlpha.value
                                        if (scrollA <= 0.001f) return@onDrawWithContent
                                        val revealAlpha = backdropAlphaState.value
                                        bakedHero?.let { bmp ->
                                            drawImage(
                                                image = bmp,
                                                alpha = scrollA * revealAlpha,
                                                dstSize = IntSize(
                                                    size.width.roundToInt().coerceAtLeast(1),
                                                    size.height.roundToInt().coerceAtLeast(1),
                                                ),
                                            )
                                        }
                                        val dimAlpha = heroDimAlphaState.value
                                        if (dimAlpha > 0.001f) {
                                            val dimTint = lerp(Color(0xFF101014), scrimTargetColorState.value, 0.45f)
                                            drawRect(
                                                color = dimTint,
                                                alpha = if (useTrackGradient) dimAlpha else dimAlpha * scrollA * revealAlpha,
                                                blendMode = if (useTrackGradient) BlendMode.SrcAtop else BlendMode.SrcOver,
                                            )
                                        }
                                        if (cachedMask != null) {
                                            drawCachedHeroSmoothAlphaMask(cachedMask)
                                        } else if (cachedSolidFade != null) {
                                            val resolvedBg = if (revealAlpha > 0.001f) {
                                                lerp(placeholderBg, bgColorState.value, revealAlpha)
                                            } else {
                                                placeholderBg
                                            }
                                            drawCachedHeroSolidFade(cachedSolidFade, resolvedBg)
                                        }
                                    }
                                }
                        )
                    } else if (useLiveHeroBlur) {
                        DetailLiveHeroBlurBox(
                            bitmap = liveHeroBitmap,
                            heroHeight = heroHeight,
                            bandHeight = bandHeight,
                            heroHeightPx = heroHeightPx,
                            bandHeightPx = bandHeightPx,
                            bakeW = bakeW,
                            bakePhotoH = bakePhotoH,
                            bakeBandH = bakeBandH,
                            bakeBlurPx = bakeBlurPx,
                            extendSides = extendSides,
                            scrimStartFraction = scrimStartFraction,
                            scrimEndBandFraction = scrimEndBandFraction,
                            useTrackGradient = useTrackGradient,
                            listState = listState,
                            heroOverscrollY = heroOverscrollY,
                            heroScrollAlpha = heroScrollAlpha,
                            backdropAlphaState = backdropAlphaState,
                            heroDimAlphaState = heroDimAlphaState,
                            bgColorState = bgColorState,
                            scrimTargetColorState = scrimTargetColorState,
                            placeholderBg = placeholderBg,
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .detailHeroStretchLayer(
                                    listState = listState,
                                    overscrollYState = heroOverscrollY,
                                    heroHeightPx = heroHeightPx,
                                    fadeWithViewport = true,
                                    offscreen = useTrackGradient,
                                )
                                .drawWithCache {
                                    val startY = heroHeightPx * scrimStartFraction
                                    val endY = heroHeightPx
                                    val cachedMask = if (useTrackGradient) {
                                        buildHeroSmoothAlphaMaskCache(
                                            startY = startY,
                                            endY = endY,
                                            totalHeight = size.height,
                                        )
                                    } else null
                                    val cachedSolidFade = if (!useTrackGradient) {
                                        HeroSolidFadeCache(
                                            startY = startY,
                                            endY = endY,
                                            totalHeight = size.height,
                                        )
                                    } else null
                                    onDrawWithContent {
                                        drawContent()
                                        val dimAlpha = heroDimAlphaState.value
                                        if (dimAlpha > 0.001f) {
                                            val dimTint = lerp(Color(0xFF101014), scrimTargetColorState.value, 0.45f)
                                            if (!useTrackGradient && extendSides && size.width > heroHeightPx) {
                                                val left = (size.width - heroHeightPx) * 0.5f
                                                drawRect(
                                                    color = dimTint,
                                                    topLeft = Offset(left, 0f),
                                                    size = Size(heroHeightPx, size.height),
                                                    alpha = dimAlpha,
                                                )
                                            } else {
                                                drawRect(
                                                    color = dimTint,
                                                    alpha = dimAlpha,
                                                    blendMode = if (useTrackGradient) BlendMode.SrcAtop else BlendMode.SrcOver,
                                                )
                                            }
                                        }
                                        if (cachedMask != null) {
                                            drawCachedHeroSmoothAlphaMask(cachedMask)
                                        } else if (cachedSolidFade != null) {
                                            val revealAlpha = backdropAlphaState.value
                                            val resolvedBg = if (revealAlpha > 0.001f) {
                                                lerp(placeholderBg, bgColorState.value, revealAlpha)
                                            } else {
                                                placeholderBg
                                            }
                                            drawCachedHeroSolidFade(cachedSolidFade, resolvedBg)
                                        }
                                    }
                                }
                        ) {
                            val loadHiresNow = transitionSettledForContent || hasCachedHiresHero
                            AsyncImage(
                                model = remember(coverModel, resolvedCoverModel, coverCacheKeyStr, placeholderCacheKey, loadHiresNow) {
                                    if (loadHiresNow) {
                                        ImageRequest.Builder(context)
                                            .data(resolvedCoverModel)
                                            .size(1024)
                                            .memoryCacheKey("detail-hero-hw:$coverCacheKeyStr")
                                            .diskCacheKey(coverCacheKeyStr)
                                            .apply {
                                                if (placeholderCacheKey != null) {
                                                    placeholderMemoryCacheKey(placeholderCacheKey)
                                                }
                                            }
                                            .build()
                                    } else {
                                        ImageRequest.Builder(context)
                                            .data(coverModel ?: resolvedCoverModel)
                                            .apply {
                                                if (placeholderCacheKey != null) {
                                                    memoryCacheKey(placeholderCacheKey)
                                                    placeholderMemoryCacheKey(placeholderCacheKey)
                                                }
                                            }
                                            .build()
                                    }
                                },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                onSuccess = { asyncHeroLoaded = true },
                                onError = { heroImageFailed = true },
                                modifier = if (extendSides) {
                                    Modifier.size(heroHeight).align(Alignment.TopCenter)
                                } else {
                                    Modifier.fillMaxSize()
                                },
                            )
                        }
                    }
                }

                // 主列表：top contentPadding = 0.dp，让 Hero 直接从 y=0 出血到状态栏后方
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical(
                            offsetObserver = { offset ->
                                heroOverscrollY.floatValue = offset
                                refreshState?.offsetObserver?.invoke(offset)
                            }
                        )
                        .observeBottomChromePageScroll(listState),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    overscrollEffect = null,
                    flingBehavior = rememberOverscrollFlingBehavior { listState },
                ) {
                    item(key = DetailHeroItemKey) {
                        val refreshMod = if (refreshState != null) Modifier.mochiRefreshHold(refreshState) else Modifier
                        Column(
                            modifier = refreshMod.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 顶部裸露清晰封面区（保留上部约 78% 封面完全不被文字遮挡）
                            Spacer(Modifier.height((heroHeight - heroOverlapHeight).coerceAtLeast(120.dp)))

                            // 标题 / 歌手 / 元信息 / 操作行 / 简介（过渡色幕已同层绘制在 Hero 背景上，
                            // 绝不出现 item 边界截断导致的色差断层）
                            Box(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .widthIn(max = 520.dp)
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .padding(top = 18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    heroOverlayContent(
                                        effectiveColors,
                                        bgColorState,
                                        heroOverlapHeight,
                                    )
                                }
                            }
                        }
                    }

                    if (transitionSettledForContent) {
                        listContent(effectiveColors, bgColorState)
                    }
                }

                // 下拉刷新指示器（如在线歌单页）
                if (refreshState != null) {
                    val indicatorColor = remember(statusBarDarkIcons) {
                        if (statusBarDarkIcons) Color(0xFF161616).copy(alpha = 0.78f)
                        else Color.White.copy(alpha = 0.85f)
                    }
                    MochiRefreshIndicator(
                        state = refreshState,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 56.dp),
                        color = indicatorColor,
                        scrollAway = {
                            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat()
                            else Float.MAX_VALUE
                        },
                    )
                }
            }

            // 覆盖层（顶栏、附加浮层、下拉菜单宿主）位于录制子树之外，安全下发 GlasmioBackdropProvider。
            // 通过 topBandSource（内置 PositionIndependentSource CanvasBackdrop）向顶栏渐进模糊与返回圆钮供源，
            // 转场/冻结/侧栏形变期实现真正 0 失效与 0 图层重绘，避免详情页 1925×2000 Offscreen 纹理逐帧失效。
            GlasmioBackdropProvider(titleBackdrop) {
                // 顶部液态玻璃栏：未滚动时按钮玻璃底常驻确保任意封面可读；滚过 Hero 后背板与小标题平滑浮现
                CompositionLocalProvider(
                    yos.music.player.ui.widgets.basic.LocalTitleTopBandSource provides topBandSource,
                ) {
                    Box(Modifier.fillMaxWidth().zIndex(1f)) {
                        TitleBar(
                            title = title,
                            onBack = onBack,
                            showSmallTitle = showSmallTitle,
                            backdrop = titleBackdrop,
                            barBackgroundVisible = barBackgroundVisible,
                            backIconTint = contentColor,
                            alwaysShowButtonGlass = true,
                            backdropContentEpoch = { minContentVersionForHero.intValue },
                            rightBarIcon = rightBarIcon,
                        )
                    }
                }

                // 页面附加浮层（如右侧 MochiIndexBar）
                overlayContent?.invoke(this)

                // 玻璃下拉菜单弹层宿主（必须在 titleBackdrop 录制层之外避免自引用）
                Box(Modifier.fillMaxSize().zIndex(2f)) {
                    TitleOverlayHostSlot(overlayHost)
                }
            }
        }
    }
}

/**
 * 详情页大标题文本（全屏 Hero 过渡区统一排版）。
 */
@Composable
internal fun DetailHeroTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    val isLightText = LocalContentColor.current.luminance() > 0.5f
    Text(
        text = title,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = if (isLightText) {
            TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.22f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 8f,
                ),
            )
        } else {
            TextStyle.Default
        },
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

/**
 * 详情页次级元信息行（如「12 首 · 2025 · ALBUM」/「58 首 · PLAYLIST」/「100 首 · RANK」）。
 */
@Composable
internal fun DetailHeroMetaLine(
    text: String,
    colors: DetailResolvedColors,
    useTrackGradient: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val color = if (useTrackGradient) {
        LocalContentColor.current.copy(alpha = 0.56f)
    } else {
        colors.secondaryTextColor
    }
    Text(
        text = text,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * 详情页同色系微细分割线（替代硬编码黑/白线，消除彩色底色上的脏感）。
 */
@Composable
internal fun DetailTintedDivider(
    colors: DetailResolvedColors,
    useTrackGradient: Boolean = false,
    startPadding: Dp = 18.dp,
    endPadding: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val lineColor = if (useTrackGradient) {
        LocalContentColor.current.copy(alpha = 0.16f)
    } else {
        colors.dividerColor
    }
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = endPadding)
            .height(0.5.dp)
            .background(lineColor)
    )
}

@Composable
private fun DetailLiveHeroBlurBox(
    bitmap: Bitmap,
    heroHeight: Dp,
    bandHeight: Dp,
    heroHeightPx: Float,
    bandHeightPx: Float,
    bakeW: Int,
    bakePhotoH: Int,
    bakeBandH: Int,
    bakeBlurPx: Float,
    extendSides: Boolean,
    scrimStartFraction: Float,
    scrimEndBandFraction: Float,
    useTrackGradient: Boolean,
    listState: LazyListState,
    heroOverscrollY: androidx.compose.runtime.FloatState,
    heroScrollAlpha: State<Float>,
    backdropAlphaState: State<Float>,
    heroDimAlphaState: State<Float>,
    bgColorState: State<Color>,
    scrimTargetColorState: State<Color>,
    placeholderBg: Color,
) {
    // API 33+ 首帧实时硬件渐进模糊缓存层：直接复用 Coil MemoryCache 中的硬件位图，
    // 仅录制 1 次至 Offscreen GraphicsLayer（同源 AGSL 32 点渐进模糊 + 8 点去噪），
    // 零 GPU→CPU 回读、零转场逐帧着色器开销；横屏左右镜像模糊翼首帧即完整呈现，
    // 动画落稳后由 bakedHero 无缝接管并自动释放此 GraphicsLayer。
    val liveHeroLayer = rememberGraphicsLayer()
    val liveRecordState = remember(liveHeroLayer) {
        object {
            var lastBitmap: Bitmap? = null
            var lastW: Int = 0
            var lastPhotoH: Int = 0
            var lastBandH: Int = 0
            var lastExtendSides: Boolean = false
            var recorded: Boolean = false
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(heroHeight + bandHeight)
            .detailHeroStretchLayer(
                listState = listState,
                overscrollYState = heroOverscrollY,
                heroHeightPx = heroHeightPx,
                offscreen = useTrackGradient,
            )
            // RuntimeShader RenderEffect 默认无输出边界，必须显式裁剪到 Hero 自身尺寸，
            // 防止着色器向下溢出盖住列表区背景色并白耗底部区域 GPU 采样开销。
            .clipToBounds()
            .drawWithCache {
                val startY = heroHeightPx * scrimStartFraction
                val endY = (heroHeightPx + bandHeightPx * scrimEndBandFraction).coerceAtMost(size.height)
                val reflStartY = (heroHeightPx - bandHeightPx * CollectionReflectionFadeStartFraction)
                    .coerceAtLeast(0f)
                val reflEndY = (heroHeightPx + bandHeightPx * CollectionReflectionFadeEndFraction)
                    .coerceAtMost(size.height)
                val reflectionRenderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    createHeroReflectionRenderEffect(
                        widthPx = bakeW,
                        photoHeightPx = bakePhotoH,
                        bandHeightPx = bakeBandH,
                        maxBlurRadiusPx = bakeBlurPx,
                        extendSides = extendSides,
                        blurStartPhotoFraction = CollectionReflectionBlurStartPhotoFraction,
                    )
                } else null
                val cachedReflMask = if (useTrackGradient) {
                    buildHeroAlphaMaskCache(
                        startY = reflStartY,
                        endY = reflEndY,
                        totalHeight = size.height,
                        stops = HeroReflectionAlphaStops,
                    )
                } else null
                val cachedReflSolidFade = if (!useTrackGradient) {
                    HeroSolidFadeCache(
                        startY = reflStartY,
                        endY = reflEndY,
                        totalHeight = size.height,
                        fractions = HeroReflectionFadeFractions,
                    )
                } else null
                val cachedMask = if (useTrackGradient) {
                    buildHeroSmoothAlphaMaskCache(
                        startY = startY,
                        endY = endY,
                        totalHeight = size.height,
                    )
                } else null
                val cachedSolidFade = if (!useTrackGradient) {
                    HeroSolidFadeCache(
                        startY = startY,
                        endY = endY,
                        totalHeight = size.height,
                    )
                } else null
                onDrawWithContent {
                    val scrollA = heroScrollAlpha.value
                    if (scrollA <= 0.001f) return@onDrawWithContent
                    if (!bitmap.isRecycled && reflectionRenderEffect != null) {
                        val totalBakeH = bakePhotoH + bakeBandH
                        if (!liveRecordState.recorded ||
                            liveRecordState.lastBitmap !== bitmap ||
                            liveRecordState.lastW != bakeW ||
                            liveRecordState.lastPhotoH != bakePhotoH ||
                            liveRecordState.lastBandH != bakeBandH ||
                            liveRecordState.lastExtendSides != extendSides
                        ) {
                            liveHeroLayer.clip = true
                            liveHeroLayer.compositingStrategy =
                                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                            liveHeroLayer.renderEffect = reflectionRenderEffect
                            liveHeroLayer.record(IntSize(bakeW, totalBakeH)) {
                                drawIntoCanvas { canvas ->
                                    drawHeroPhotoAndReflection(
                                        canvas = canvas.nativeCanvas,
                                        src = bitmap,
                                        widthPx = bakeW,
                                        photoHeightPx = bakePhotoH,
                                        bandHeightPx = bakeBandH,
                                        extendSides = extendSides,
                                    )
                                }
                            }
                            liveRecordState.lastBitmap = bitmap
                            liveRecordState.lastW = bakeW
                            liveRecordState.lastPhotoH = bakePhotoH
                            liveRecordState.lastBandH = bakeBandH
                            liveRecordState.lastExtendSides = extendSides
                            liveRecordState.recorded = true
                        }
                        liveHeroLayer.alpha = scrollA
                        drawClippedScaledHeroLayer(
                            layer = liveHeroLayer,
                            sx = size.width / bakeW.toFloat(),
                            sy = size.height / totalBakeH.toFloat(),
                        )
                    }
                    val revealAlpha = backdropAlphaState.value
                    val resolvedBg = if (revealAlpha > 0.001f) {
                        lerp(placeholderBg, bgColorState.value, revealAlpha)
                    } else {
                        placeholderBg
                    }
                    if (cachedReflMask != null) {
                        drawCachedHeroSmoothAlphaMask(cachedReflMask)
                    } else if (cachedReflSolidFade != null) {
                        drawCachedHeroSolidFade(cachedReflSolidFade, resolvedBg)
                    }
                    val dimAlpha = heroDimAlphaState.value
                    if (dimAlpha > 0.001f) {
                        val dimTint = lerp(Color(0xFF101014), scrimTargetColorState.value, 0.45f)
                        drawRect(
                            color = dimTint,
                            alpha = if (useTrackGradient) dimAlpha else dimAlpha * scrollA,
                            blendMode = if (useTrackGradient) BlendMode.SrcAtop else BlendMode.SrcOver,
                        )
                    }
                    if (cachedMask != null) {
                        drawCachedHeroSmoothAlphaMask(cachedMask)
                    } else if (cachedSolidFade != null) {
                        drawCachedHeroSolidFade(cachedSolidFade, resolvedBg)
                    }
                }
            }
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawClippedScaledHeroLayer(
    layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    sx: Float,
    sy: Float,
) {
    val canvas = drawContext.canvas
    canvas.save()
    try {
        canvas.clipRect(0f, 0f, size.width, size.height)
        canvas.scale(sx, sy)
        drawLayer(layer)
    } finally {
        canvas.restore()
    }
}

@Composable
private fun DetailPageBackdropFill(
    useTrackGradient: Boolean,
    pageGradient: PageGradient?,
    themeBackground: Color,
    bgColorState: State<Color>,
    placeholderBg: Color,
    alphaState: State<Float>,
) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                if (useTrackGradient) {
                    val active = pageGradient?.current()
                    if (active != null) {
                        drawRect(brush = active.brush)
                    } else {
                        drawRect(color = themeBackground)
                    }
                } else {
                    drawRect(color = placeholderBg)
                    val alpha = alphaState.value
                    if (alpha > 0.001f) {
                        drawRect(color = bgColorState.value, alpha = alpha)
                    }
                }
            }
    )
}

@Composable
private fun DetailFallbackHeroArtwork(
    bgColorState: State<Color>,
    contentColor: Color,
    iconRes: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val base = bgColorState.value
                val lift = if (base.luminance() > 0.45f) {
                    lerp(base, Color.White, 0.28f)
                } else {
                    lerp(base, Color.White, 0.12f)
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to lift,
                        0.68f to base,
                        1f to base,
                    )
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier
                .size(96.dp)
                .padding(bottom = 18.dp),
            tint = contentColor.copy(alpha = 0.24f),
        )
    }
}

private val HeroSmoothFadeFractions: FloatArray = FloatArray(17) { i ->
    val t = i / 16f
    (t * t * (3f - 2f * t)).coerceIn(0f, 1f)
}

internal fun evaluateReflectionSolidFadeAlpha(
    t: Float,
    fadePower: Float = CollectionReflectionFadePower,
): Float = t.coerceIn(0f, 1f).pow(fadePower).coerceIn(0f, 1f)

private val HeroReflectionFadeFractions: FloatArray = FloatArray(17) { i ->
    evaluateReflectionSolidFadeAlpha(i / 16f)
}

private val HeroReflectionAlphaStops: Array<Pair<Float, Color>> = Array(17) { i ->
    val t = i / 16f
    t to Color.Black.copy(alpha = (1f - evaluateReflectionSolidFadeAlpha(t)).coerceIn(0f, 1f))
}

/**
 * 纯底色页（非渐变背景）专用 `SrcOver` 溶出画刷缓存：
 * 与离屏 `DstIn` 数学上逐像素等价，省掉 1280×1945 全宽 `CompositingStrategy.Offscreen` FBO，
 * 并按底色值缓存 Brush 避免每帧分配数组与 Skia Shader。
 */
private class HeroSolidFadeCache(
    startY: Float,
    endY: Float,
    val totalHeight: Float,
    private val fractions: FloatArray = HeroSmoothFadeFractions,
) {
    val safeStart: Float = startY.coerceIn(0f, totalHeight)
    val safeEnd: Float = endY.coerceIn(safeStart + 1f, totalHeight.coerceAtLeast(safeStart + 1f))
    private var lastColor: Color = Color.Unspecified
    private var cachedBrush: Brush? = null

    fun brushFor(bgColor: Color): Brush {
        val existing = cachedBrush
        if (existing != null && bgColor == lastColor) return existing
        val denom = (fractions.size - 1).coerceAtLeast(1).toFloat()
        val stops = Array(fractions.size) { i ->
            val t = i / denom
            t to bgColor.copy(alpha = fractions[i])
        }
        val created = Brush.verticalGradient(
            colorStops = stops,
            startY = safeStart,
            endY = safeEnd,
        )
        lastColor = bgColor
        cachedBrush = created
        return created
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCachedHeroSolidFade(
    cache: HeroSolidFadeCache,
    bgColor: Color,
) {
    drawRect(
        brush = cache.brushFor(bgColor),
        topLeft = Offset(0f, cache.safeStart),
        size = Size(size.width, (cache.safeEnd - cache.safeStart).coerceAtLeast(0f)),
    )
    if (cache.totalHeight > cache.safeEnd - 1f) {
        val solidTop = (cache.safeEnd - 1f).coerceAtLeast(0f)
        drawRect(
            color = bgColor,
            topLeft = Offset(0f, solidTop),
            size = Size(size.width, (cache.totalHeight - solidTop + 1f).coerceAtLeast(0f)),
        )
    }
}

private val HeroSmoothAlphaStops: Array<Pair<Float, Color>> = Array(17) { i ->
    val t = i / 16f
    val smooth = t * t * (3f - 2f * t)
    t to Color.Black.copy(alpha = (1f - smooth).coerceIn(0f, 1f))
}

private class HeroSmoothAlphaMaskCache(
    val safeStart: Float,
    val safeEnd: Float,
    val totalHeight: Float,
    val brush: Brush,
)

private fun buildHeroSmoothAlphaMaskCache(
    startY: Float,
    endY: Float,
    totalHeight: Float,
): HeroSmoothAlphaMaskCache = buildHeroAlphaMaskCache(
    startY = startY,
    endY = endY,
    totalHeight = totalHeight,
    stops = HeroSmoothAlphaStops,
)

private fun buildHeroAlphaMaskCache(
    startY: Float,
    endY: Float,
    totalHeight: Float,
    stops: Array<Pair<Float, Color>>,
): HeroSmoothAlphaMaskCache {
    val safeStart = startY.coerceIn(0f, totalHeight)
    val safeEnd = endY.coerceIn(safeStart + 1f, totalHeight.coerceAtLeast(safeStart + 1f))
    val brush = Brush.verticalGradient(
        colorStops = stops,
        startY = safeStart,
        endY = safeEnd,
    )
    return HeroSmoothAlphaMaskCache(
        safeStart = safeStart,
        safeEnd = safeEnd,
        totalHeight = totalHeight,
        brush = brush,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCachedHeroSmoothAlphaMask(
    cache: HeroSmoothAlphaMaskCache,
) {
    drawRect(
        brush = cache.brush,
        topLeft = Offset(0f, cache.safeStart),
        size = Size(size.width, (cache.safeEnd - cache.safeStart).coerceAtLeast(0f)),
        blendMode = BlendMode.DstIn,
    )
    if (cache.totalHeight > cache.safeEnd - 1f) {
        val clearTop = (cache.safeEnd - 1f).coerceAtLeast(0f)
        drawRect(
            color = Color.Transparent,
            topLeft = Offset(0f, clearTop),
            size = Size(size.width, (cache.totalHeight - clearTop + 1f).coerceAtLeast(0f)),
            blendMode = BlendMode.DstIn,
        )
    }
}

/**
 * 离屏层内施加的 16 段 smoothstep（`t²(3-2t)`）透明溶出遮罩（[BlendMode.DstIn]）：
 * - `[0, startY)` 保持 100% 原始（或轻柔压光后）封面清晰度；
 * - `[startY, endY]` 沿 smoothstep 曲线把封面/倒影平滑淡出至 0% 透明；
 * - `[endY, totalHeight]` 彻底清零 alpha，让底层 [DetailPageBackdropFill]（无论是纯 HCT 底色，
 *   还是「我喜欢」开启封面取色背景后的整页纵向渐变）逐像素无缝显露，绝不产生任何断色或接缝。
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroSmoothAlphaMask(
    startY: Float,
    endY: Float,
    totalHeight: Float,
) {
    drawCachedHeroSmoothAlphaMask(
        buildHeroSmoothAlphaMaskCache(
            startY = startY,
            endY = endY,
            totalHeight = totalHeight,
        )
    )
}

internal fun isDetailHeroScrolledOut(
    visibleItemsEmpty: Boolean,
    heroItemOffset: Int?,
    heroHeightPx: Float,
    firstVisibleItemIndex: Int,
): Boolean {
    if (visibleItemsEmpty) return firstVisibleItemIndex > 0
    return heroItemOffset == null || heroItemOffset + heroHeightPx <= 0f
}

internal fun shouldEnableDetailTitleBackdrop(
    needsFullBackdrop: Boolean,
    isTransitioning: Boolean,
    backdropContentVersion: Int,
    minRequiredContentVersion: Int,
): Boolean = needsFullBackdrop ||
    !isTransitioning ||
    backdropContentVersion < minRequiredContentVersion

private fun detailHeroOffsetInViewport(listState: LazyListState): Int? {
    val visible = listState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) {
        return if (listState.firstVisibleItemIndex == 0) -listState.firstVisibleItemScrollOffset else null
    }
    return visible.firstOrNull()?.takeIf { it.key == DetailHeroItemKey }?.offset
}

/**
 * Keep pixel-by-pixel scrolling in the translation layer. The artwork drawing only needs to
 * invalidate once its clamped fade actually changes, including the live blur fallback.
 */
@Composable
internal fun rememberDetailHeroScrollAlpha(
    listState: LazyListState,
    overscrollYState: androidx.compose.runtime.FloatState,
    heroHeightPx: Float,
    bandHeightPx: Float,
): State<Float> = remember(listState, overscrollYState, heroHeightPx, bandHeightPx) {
    derivedStateOf(structuralEqualityPolicy()) {
        detailHeroScrollAlpha(listState, overscrollYState, heroHeightPx, bandHeightPx)
    }
}

internal fun detailHeroScrollAlpha(
    listState: LazyListState,
    overscrollYState: androidx.compose.runtime.FloatState,
    heroHeightPx: Float,
    bandHeightPx: Float,
): Float {
    val o = detailHeroOffsetInViewport(listState)
    val effectiveO = o?.let { it + overscrollYState.floatValue.coerceAtMost(0f) }
    return if (effectiveO == null) 0f
    else (((effectiveO + heroHeightPx) / bandHeightPx).coerceIn(0f, 1f))
}

private fun Modifier.detailHeroStretchLayer(
    listState: LazyListState,
    overscrollYState: androidx.compose.runtime.FloatState,
    heroHeightPx: Float,
    fadeWithViewport: Boolean = false,
    backdropAlphaState: State<Float>? = null,
    offscreen: Boolean = false,
): Modifier = graphicsLayer {
    val o = detailHeroOffsetInViewport(listState)
    val t = computeArtistHeroStretchTransform(o, overscrollYState.floatValue, heroHeightPx)
    transformOrigin = TransformOrigin(0.5f, 0f)
    translationY = t.translationY
    scaleX = t.scale
    scaleY = t.scale
    if (offscreen) {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    if (fadeWithViewport) {
        alpha = if (o == null) 0f else (backdropAlphaState?.value ?: 1f)
    }
}
