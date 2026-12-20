package yos.music.player.ui.widgets.audiooutput

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil.imageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.google.material.hct.Hct
import me.tatarka.google.material.palettes.TonalPalette
import me.tatarka.google.material.quantize.QuantizerCelebi
import me.tatarka.google.material.score.Score
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.code.utils.player.AppVolumePolicy
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.ui.navigation.cirro.CirroCornerSpec
import yos.music.player.ui.navigation.cirro.CirroSprings
import yos.music.player.ui.pages.settings.audio.UsbFixedVolumeConfirmation
import yos.music.player.ui.widgets.mochi.LocalMochiToast
import java.util.concurrent.ConcurrentHashMap

// ---- 1:1 Cirro CoverPalette & PlayerScreen HCT tone constants ----
private const val SamplePx = 96
private const val MaxColors = 64
private const val SeedChromaCap = 45.0
private const val ScoreFallbackColor = 0xFF4285F4.toInt()

private const val BarToneDark = 12
private const val MiniContentToneDark = 90
private const val MiniVariantToneDark = 60
private const val OutputSelectedToneDark = 30
private const val PlayToneDark = 90

private val ShareListeningHeight = 56.dp

@Immutable
internal data class CirroAudioOutputColors(
    val container: ColorProducer,
    val content: ColorProducer,
    val contentVariant: ColorProducer,
    val selectedColor: ColorProducer,
    val selectedTint: ColorProducer,
)

private val tonalPaletteCache = ConcurrentHashMap<String, TonalPalette>()

/**
 * 1:1 port of Cirro's CoverPalette extraction:
 * 96px software bitmap -> QuantizerCelebi(64) -> Score.score -> Hct chroma cap (45.0) -> TonalPalette.
 */
private suspend fun extractCirroTonalPalette(context: Context, uri: Uri?): TonalPalette? {
    if (uri == null) return null
    val key = uri.toString()
    tonalPaletteCache[key]?.let { return it }

    val palette = withContext(Dispatchers.Default) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(uri)
                .size(SamplePx)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult
                ?: return@runCatching null
            val bitmap = result.drawable.toBitmap(
                width = SamplePx,
                height = SamplePx,
                config = Bitmap.Config.ARGB_8888,
            )
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val quantized = QuantizerCelebi.quantize(pixels, MaxColors)
            val ranked = Score.score(quantized, 1, ScoreFallbackColor, true)
            val chosen = ranked.firstOrNull()
            if (chosen == null || chosen == ScoreFallbackColor) {
                TonalPalette.fromHueAndChroma(0.0, 0.0)
            } else {
                val hct = Hct.fromInt(chosen)
                TonalPalette.fromHueAndChroma(hct.hue, minOf(hct.chroma, SeedChromaCap))
            }
        }.getOrNull()
    }
    if (palette != null) {
        tonalPaletteCache[key] = palette
    }
    return palette
}

@Composable
private fun rememberAnimatedColorProducer(target: Color, label: String): ColorProducer {
    val state = animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 500),
        label = label,
    )
    return remember(state) { ColorProducer { state.value } }
}

@Composable
internal fun rememberCirroAudioOutputColors(coverUri: Uri?): CirroAudioOutputColors {
    val context = LocalContext.current.applicationContext
    var palette by remember {
        mutableStateOf(coverUri?.toString()?.let { tonalPaletteCache[it] })
    }

    LaunchedEffect(coverUri) {
        palette = extractCirroTonalPalette(context, coverUri)
    }

    val neutral = remember { TonalPalette.fromHueAndChroma(0.0, 0.0) }
    val active = palette ?: neutral

    val container = rememberAnimatedColorProducer(Color(active.tone(BarToneDark)), "cirroOutputBg")
    val content = rememberAnimatedColorProducer(Color(active.tone(MiniContentToneDark)), "cirroOutputContent")
    val contentVariant = rememberAnimatedColorProducer(Color(active.tone(MiniVariantToneDark)), "cirroOutputVariant")
    val selectedColor = rememberAnimatedColorProducer(Color(active.tone(OutputSelectedToneDark)), "cirroOutputSelected")
    val selectedTint = rememberAnimatedColorProducer(Color(active.tone(PlayToneDark)), "cirroOutputSelectedTint")

    return remember(container, content, contentVariant, selectedColor, selectedTint) {
        CirroAudioOutputColors(
            container = container,
            content = content,
            contentVariant = contentVariant,
            selectedColor = selectedColor,
            selectedTint = selectedTint,
        )
    }
}

/**
 * 1:1 port of Cirro's [PlayerAudioOutputButton] trigger wrapper.
 * Wraps Sonify's AirPlay icon so tapping it morphs the icon itself into the Cirro audio output panel
 * with the attached 「一起听」 capsule above it.
 */
@Composable
fun AudioOutputButtonTrigger(
    modifier: Modifier = Modifier,
    callerContentKey: Any? = null,
    content: @Composable (openMenu: () -> Unit) -> Unit,
) {
    val coverUri = MediaViewModelObject.bitmap.value
    val colors = rememberCirroAudioOutputColors(coverUri)
    val mochiToast = LocalMochiToast.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Pre-instantiate MediaRouter2 once so opening the popup does zero Binder IPC on Frame 0.
    val prewarmedOutputs = remember(context) { AudioOutputRoutes.create(context) }

    val padding = AudioBottomPopupDefaults.Padding
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val side = (screenHeight - maxOf(statusBar, padding) - padding -
        ShareListeningHeight - AudioBottomPopupDefaults.AttachmentSpacing)
        .coerceAtLeast(1.dp)

    AudioBottomPopupTrigger(
        modifier = modifier,
        containerColor = colors.container,
        maxWidth = side,
        callerContentKey = callerContentKey,
        attachment = AudioBottomPopupAttachment { dismiss ->
            val session = ListenTogetherObject.activeSession?.takeIf { !it.closed }
            @Suppress("UNUSED_VARIABLE")
            val tick = ListenTogetherObject.sessionTick
            val inRoom = session != null
            var leaving by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .then(if (inRoom) Modifier.fillMaxWidth() else Modifier.wrapContentWidth())
                    .height(ShareListeningHeight)
                    .clip(remember { Capsule() })
                    .drawBehind { drawRect(colors.container()) }
                    .clickable(
                        role = Role.Button,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (inRoom) {
                                dismiss()
                                scope.launch {
                                    delay(200)
                                    ListenTogetherObject.openRoomHub()
                                }
                            } else if (KugouAccountState.userid.isNullOrEmpty()) {
                                dismiss()
                                if (mochiToast != null) {
                                    mochiToast.show("请先登录酷狗账号后再使用一起听")
                                } else {
                                    Toast.makeText(
                                        context,
                                        "请先登录酷狗账号后再使用一起听",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                dismiss()
                                scope.launch {
                                    delay(200)
                                    ListenTogetherObject.openCreateRoomSheet()
                                }
                            }
                        },
                    )
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_output_shareplay),
                    contentDescription = null,
                    tint = colors.content(),
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                if (inRoom && session != null) {
                    val memberText = if (session.capacity > 0) {
                        "${session.members.size}/${session.capacity}"
                    } else {
                        "${session.members.size} 人"
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = session.roomName.ifBlank { "一起听" },
                            color = colors.content(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = memberText,
                            color = colors.contentVariant(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    if (leaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.content(),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = if (session.isOwner) "解散" else "退出",
                            color = colors.selectedTint(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .clickable(
                                    enabled = !leaving,
                                    role = Role.Button,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (leaving) return@clickable
                                        leaving = true
                                        val shouldDismissRoom = session.isOwner
                                        scope.launch {
                                            try {
                                                ListenTogetherObject.exitRoom(dismiss = shouldDismissRoom)
                                                ListenTogetherObject.emitToast(
                                                    if (shouldDismissRoom) "已解散房间" else "已离开房间"
                                                )
                                                dismiss()
                                            } finally {
                                                leaving = false
                                            }
                                        }
                                    },
                                )
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                } else {
                    Text(
                        text = "一起听",
                        color = colors.content(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        menuContent = {
            PlayerAudioOutputPanel(
                outputs = prewarmedOutputs,
                coverUri = coverUri,
                colors = colors,
            )
        },
        content = content,
    )
}

@Composable
private fun PlayerAudioOutputPanel(
    outputs: AudioOutputRoutes,
    coverUri: Uri?,
    colors: CirroAudioOutputColors,
) {
    val context = LocalContext.current
    val devices by outputs.state.collectAsState()
    val usbState by UsbExclusiveController.state.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = lifecycle.isAtLeast(Lifecycle.State.STARTED)

    var bluetoothAllowed by remember(context) {
        mutableStateOf(hasOutputRoutingPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        bluetoothAllowed = hasOutputRoutingPermission(context)
    }

    LaunchedEffect(active, context) {
        if (active) bluetoothAllowed = hasOutputRoutingPermission(context)
    }
    LaunchedEffect(context) {
        UsbExclusiveController.init(context)
    }
    DisposableEffect(outputs, active, bluetoothAllowed) {
        onDispose { outputs.stop() }
    }
    LaunchedEffect(outputs, active, bluetoothAllowed) {
        if (active) {
            // Defer MediaRouter2 registration past the first animation frame to keep enter 120fps.
            kotlinx.coroutines.delay(16)
            outputs.start()
        }
    }
    LaunchedEffect(outputs, context) {
        outputs.messages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val currentSong = MediaController.musicPlaying.value
    val isPlaying = MediaViewModelObject.isPlaying.value
    val title = currentSong?.title.orEmpty()
    val artist = currentSong?.artistsName.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { paneTitle = "音频输出" }
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = coverUri ?: R.drawable.ic_nowplaying_airplay,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(remember { RoundedRectangle(10.dp) }),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.content(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = artist,
                    color = colors.contentVariant(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            PlayingOutputSpectrum(
                isPlaying = isPlaying && !LocalAudioOutputAnimating.current,
                color = colors.content,
                modifier = Modifier.size(32.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        val popupBackdrop = rememberCanvasBackdrop {
            drawRect(colors.container())
        }
        val slideOffsetPx = with(LocalDensity.current) { 10.dp.roundToPx() }

        UsbExclusiveHeaderRow(
            state = usbState,
            contentColor = colors.content(),
            secondaryColor = colors.contentVariant(),
            backdrop = popupBackdrop,
        )

        Spacer(modifier = Modifier.height(16.dp))

        AnimatedContent(
            targetState = usbState.enabled,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            transitionSpec = {
                val enterOffset = if (targetState) -slideOffsetPx else slideOffsetPx
                val exitOffset = if (targetState) slideOffsetPx else -slideOffsetPx
                val enter = fadeIn(
                    animationSpec = CirroSprings.smooth(durationMillis = 280, extraBounce = 0.0),
                ) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = CirroSprings.smooth(durationMillis = 320, extraBounce = 0.0),
                ) + slideInVertically(
                    animationSpec = CirroSprings.smooth(durationMillis = 320, extraBounce = 0.0),
                ) { enterOffset }

                val exit = fadeOut(
                    animationSpec = tween(durationMillis = 150),
                ) + scaleOut(
                    targetScale = 0.96f,
                    animationSpec = tween(durationMillis = 180),
                ) + slideOutVertically(
                    animationSpec = tween(durationMillis = 180),
                ) { exitOffset }

                (enter togetherWith exit) using SizeTransform(clip = false)
            },
            label = "audioOutputModeTransition",
        ) { usbEnabled ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (usbEnabled) {
                    UsbExclusiveActiveControls(
                        state = usbState,
                        contentColor = colors.content(),
                        secondaryColor = colors.contentVariant(),
                        backdrop = popupBackdrop,
                    )
                } else {
                    val useAppVolume = SettingsLibrary.UseAppSoftwareVolume
                    val appVolumeLevel = AppVolumePolicy.sanitizeSliderVolume(SettingsLibrary.AppSoftwareVolume)
                    devices.forEach { device ->
                        androidx.compose.runtime.key(device.id) {
                            AudioOutputRow(
                                device = device,
                                useAppVolume = useAppVolume,
                                appVolumeLevel = appVolumeLevel,
                                tint = colors.content,
                                selectedColor = colors.selectedColor,
                                selectedTint = colors.selectedTint,
                                onSelect = outputs::select,
                                onVolume = { id, level ->
                                    if (SettingsLibrary.UseAppSoftwareVolume) {
                                        AppVolumeController.setSliderVolume(level)
                                    } else {
                                        outputs.setVolume(id, level)
                                    }
                                },
                            )
                        }
                    }
                    if (!bluetoothAllowed) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable {
                                    val perms = outputRoutingPermissions()
                                    if (perms.isNotEmpty()) permissionLauncher.launch(perms)
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_output_hifispeaker),
                                contentDescription = null,
                                tint = colors.content(),
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "允许访问蓝牙设备",
                                color = colors.content(),
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        UsbFixedVolumeConfirmation(usbState)
    }
}

@Composable
private fun AudioOutputRow(
    device: AudioOutputDevice,
    useAppVolume: Boolean,
    appVolumeLevel: Float,
    tint: ColorProducer,
    selectedColor: ColorProducer,
    selectedTint: ColorProducer,
    onSelect: (String) -> Unit,
    onVolume: (String, Float) -> Unit,
) {
    val capsule = remember { Capsule() }
    val isPhone = device.kind == AudioOutputKind.Speaker
    val deviceName = if (isPhone) "手机" else device.name
    val effectiveLevel = if (useAppVolume && device.selected) appVolumeLevel else device.level
    val currentDevice by rememberUpdatedState(device)
    val currentLevel by rememberUpdatedState(effectiveLevel)
    val changeVolume by rememberUpdatedState(onVolume)

    var width by remember { mutableFloatStateOf(1f) }
    var dragging by remember(device.id) { mutableStateOf(false) }
    var dragLevel by remember(device.id) { mutableFloatStateOf(effectiveLevel) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val adjustable = if (useAppVolume) {
        device.selected
    } else {
        device.selected && device.adjustable && device.maxVolume > 0
    }

    val input = if (adjustable) {
        Modifier
            .draggable(
                state = rememberDraggableState { delta ->
                    dragLevel = (dragLevel + (if (rtl) -delta else delta) / width).coerceIn(0f, 1f)
                    changeVolume(currentDevice.id, dragLevel)
                },
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    dragLevel = currentLevel
                    dragging = true
                },
                onDragStopped = { dragging = false },
            )
            .pointerInput(device.id, rtl) {
                detectTapGestures { position ->
                    val fraction = (position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    changeVolume(currentDevice.id, if (rtl) 1f - fraction else fraction)
                }
            }
            .semantics {
                contentDescription = if (useAppVolume) "软件音量" else "${deviceName}音量"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = effectiveLevel,
                    range = 0f..1f,
                    steps = if (useAppVolume) 0 else (device.maxVolume - 1).coerceAtLeast(0),
                )
                setProgress {
                    changeVolume(device.id, it.coerceIn(0f, 1f))
                    true
                }
            }
    } else if (!device.selected) {
        Modifier.clickable(enabled = device.enabled) { onSelect(device.id) }
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .clip(capsule)
            .drawBehind {
                val color = selectedColor()
                drawRect(color, alpha = 0.25f)
                if (device.selected) {
                    val level = if (dragging) dragLevel else effectiveLevel
                    drawRect(
                        color = color,
                        topLeft = Offset(if (rtl) size.width * (1f - level) else 0f, 0f),
                        size = Size(size.width * level, size.height),
                    )
                }
            }
            .then(input)
            .semantics {
                stateDescription = if (device.selected) "当前输出" else device.kind.label
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (device.selected) selectedTint() else tint()
        Icon(
            painter = painterResource(id = device.icon),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = deviceName,
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (device.selected) {
            Icon(
                painter = painterResource(id = R.drawable.ic_output_checkmark),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun PlayingOutputSpectrum(
    isPlaying: Boolean,
    color: ColorProducer,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "cirroSpectrum")
    val b1 by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "b1",
    )
    val b2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "b2",
    )
    val b3 by transition.animateFloat(
        initialValue = 0.34f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(590, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "b3",
    )
    val activeScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(200),
        label = "spectrumActive",
    )

    Canvas(modifier = modifier) {
        val barCount = 3
        val barWidth = size.width * 0.14f
        val gap = size.width * 0.10f
        val totalW = barCount * barWidth + (barCount - 1) * gap
        val startX = (size.width - totalW) * 0.5f
        val maxH = size.height * 0.68f
        val minH = size.height * 0.15f
        val centerY = size.height * 0.5f
        val levels = floatArrayOf(b1, b2, b3)
        val c = color()

        for (i in 0 until barCount) {
            val level = levels[i] * activeScale
            val h = minH + (maxH - minH) * level
            val x = startX + i * (barWidth + gap)
            drawRoundRect(
                color = c,
                topLeft = Offset(x, centerY - h * 0.5f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
            )
        }
    }
}
