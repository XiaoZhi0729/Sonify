package yos.music.player.code.systemui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Display
import android.view.MotionEvent
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.pages.NowPlayingPage
import kotlin.math.abs

/**
 * 歌词页无操作自动降 60Hz 刷新率（设置项 [SettingsLibrary.LyricIdle60Hz]）。
 *
 * 歌词页逐字扫光时钟（`LyricPositionClock`）稳态已节流到 ~60Hz，但在 90Hz/120Hz/144Hz
 * 高刷屏上窗口本身仍会维持高刷，叠加播放页常亮（`FLAG_KEEP_SCREEN_ON`）会带来额外功耗。
 * 本模块与 [StatusBarAutoHideWindowGate]、`LyricHdrWindowGate` 采用同一 Activity 级窗口门禁范式：
 *
 * - 在歌词页（[NowPlayingPage.Lyric]）且播放壳完全展开、无拖拽/过渡动画、窗口获焦、无手指按住时，
 *   持续 3 秒无操作后向窗口请求 60Hz 刷新率；
 * - 任一手指按下（`ACTION_DOWN` / `ACTION_POINTER_DOWN`）在 [MainActivity.dispatchTouchEvent]
 *   内**同步**恢复系统默认高刷，确保滑动/点击第一帧即跑满高刷；
 * - 切离歌词页、收起播放页、弹出对话框导致窗口失焦、切后台或关闭开关时立即恢复默认刷新率。
 */

internal const val LyricIdleRefreshRateDelayMs = 3_000L
internal const val LyricIdleTargetHz = 60f
private const val LyricIdleMinModeHz = 55f
private const val LyricIdleMaxModeHz = 62f
private const val LyricIdleAlreadyLowHzThreshold = 61.5f
private const val LyricIdleSeamlessToleranceHz = 1.0f

internal data class DisplayModeSnapshot(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float,
    val alternativeRefreshRates: FloatArray = FloatArray(0),
)

internal data class Idle60HzWindowRequest(
    val preferredDisplayModeId: Int,
    val preferredRefreshRate: Float,
)

/**
 * 纯函数判定：当前状态是否满足「可以开始 3 秒无操作倒计时 / 维持 60Hz」的前置条件。
 */
internal fun isLyricIdle60HzEligible(
    enabled: Boolean,
    playerExpanded: Boolean,
    onLyricPage: Boolean,
    shellTransitionActive: Boolean,
    touchDown: Boolean,
    windowFocused: Boolean,
): Boolean =
    enabled &&
        playerExpanded &&
        onLyricPage &&
        !shellTransitionActive &&
        !touchDown &&
        windowFocused

/**
 * 根据当前显示模式与设备支持的模式列表，计算降 60Hz 的窗口属性请求。
 *
 * - 若当前屏幕已处于 `<= 61.5Hz`（普通 60Hz 屏或系统已锁 60Hz），返回 `null` 表示无需改动；
 * - 若存在**同物理分辨率**、刷新率在 `55..62Hz` 内且位于 `alternativeRefreshRates` 无缝切换列表中
 *   的显示模式，同时指定 `preferredDisplayModeId` 与 `preferredRefreshRate`，兼顾各类 OEM ROM
 *   且避免非无缝切换导致的黑屏闪屏；
 * - 否则仅设置 `preferredRefreshRate = 60f`（`preferredDisplayModeId = 0`），由 SurfaceFlinger
 *   通过无缝帧率投票降至 60Hz。
 */
internal fun resolveIdle60HzWindowRequest(
    currentMode: DisplayModeSnapshot,
    supportedModes: List<DisplayModeSnapshot>,
): Idle60HzWindowRequest? {
    if (!currentMode.refreshRate.isFinite() || currentMode.refreshRate <= LyricIdleAlreadyLowHzThreshold) {
        return null
    }
    val bestSameResMode = supportedModes
        .asSequence()
        .filter { mode ->
            mode.physicalWidth == currentMode.physicalWidth &&
                mode.physicalHeight == currentMode.physicalHeight &&
                mode.refreshRate.isFinite() &&
                mode.refreshRate in LyricIdleMinModeHz..LyricIdleMaxModeHz
        }
        .minByOrNull { mode -> abs(mode.refreshRate - LyricIdleTargetHz) }

    if (bestSameResMode != null) {
        val seamless = currentMode.alternativeRefreshRates.any { altHz ->
            altHz.isFinite() && abs(altHz - bestSameResMode.refreshRate) <= LyricIdleSeamlessToleranceHz
        }
        if (seamless) {
            return Idle60HzWindowRequest(
                preferredDisplayModeId = bestSameResMode.modeId,
                preferredRefreshRate = bestSameResMode.refreshRate,
            )
        }
    }

    return Idle60HzWindowRequest(
        preferredDisplayModeId = 0,
        preferredRefreshRate = LyricIdleTargetHz,
    )
}

/**
 * 挂在 `MainActivity` 上的轻量触摸与窗口焦点跟踪器。
 *
 * 除向 Compose 门禁暴露 `touchDown` / `interactionSeq` / `windowFocused` 外，
 * 还会在 `ACTION_DOWN` / 滚轮 / 失焦时**同步**还原已被本模块锁定的 60Hz 窗口属性，
 * 消除等待下一帧重组带来的高刷恢复延迟。
 */
internal class WindowRefreshRateTouchTracker {
    var touchDown by mutableStateOf(false)
        private set

    var interactionSeq by mutableLongStateOf(0L)
        private set

    var windowFocused by mutableStateOf(true)
        private set

    private var appliedCap: Boolean = false

    fun onTouchEvent(window: Window?, ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!touchDown) touchDown = true
                interactionSeq += 1L
                restoreHighRefreshRateNow(window, reason = "touch_down")
            }

            MotionEvent.ACTION_MOVE -> {
                if (!touchDown) touchDown = true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                if (touchDown) touchDown = false
                interactionSeq += 1L
            }
        }
    }

    fun onGenericMotionEvent(window: Window?, ev: MotionEvent) {
        if (ev.actionMasked == MotionEvent.ACTION_SCROLL) {
            interactionSeq += 1L
            restoreHighRefreshRateNow(window, reason = "scroll")
        }
    }

    fun onWindowFocusChanged(window: Window?, hasFocus: Boolean) {
        windowFocused = hasFocus
        if (!hasFocus) {
            if (touchDown) touchDown = false
            restoreHighRefreshRateNow(window, reason = "focus_lost")
        } else {
            interactionSeq += 1L
        }
    }

    fun onPause(window: Window?) {
        if (touchDown) touchDown = false
        restoreHighRefreshRateNow(window, reason = "pause")
    }

    internal fun applyIdleCap(window: Window, display: Display?) {
        val current = display?.mode?.toSnapshot()
        val request = if (current != null) {
            val supported = display.supportedModes?.map { it.toSnapshot() }.orEmpty()
            resolveIdle60HzWindowRequest(current, supported)
        } else {
            null
        } ?: return

        val changed = runCatching {
            val lp = window.attributes
            if (lp.preferredDisplayModeId != request.preferredDisplayModeId ||
                lp.preferredRefreshRate != request.preferredRefreshRate
            ) {
                lp.preferredDisplayModeId = request.preferredDisplayModeId
                lp.preferredRefreshRate = request.preferredRefreshRate
                window.attributes = lp
                true
            } else {
                false
            }
        }.getOrDefault(false)

        appliedCap = true
        if (changed) {
            YosDiagnostics.log(
                "LYRIC_FPS",
                "cap60" to true,
                "modeId" to request.preferredDisplayModeId,
                "hz" to request.preferredRefreshRate,
            )
        }
    }

    internal fun restoreHighRefreshRateNow(window: Window?, reason: String) {
        if (!appliedCap) return
        appliedCap = false
        if (window == null) return
        val changed = runCatching {
            val lp = window.attributes
            if (lp.preferredDisplayModeId != 0 || lp.preferredRefreshRate != 0f) {
                lp.preferredDisplayModeId = 0
                lp.preferredRefreshRate = 0f
                window.attributes = lp
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (changed) {
            YosDiagnostics.log(
                "LYRIC_FPS",
                "cap60" to false,
                "reason" to reason,
            )
        }
    }
}

private fun Display.Mode.toSnapshot(): DisplayModeSnapshot = DisplayModeSnapshot(
    modeId = modeId,
    physicalWidth = physicalWidth,
    physicalHeight = physicalHeight,
    refreshRate = refreshRate,
    alternativeRefreshRates = alternativeRefreshRates,
)

/**
 * 歌词页无操作降 60Hz 窗口门禁。
 *
 * 独立成小 composable 节点挂在 `MainActivity` 根组合中，确保触摸、计时与设置项变更
 * 仅重组本节点，不拖累外层播放壳重组。
 */
@Composable
internal fun LyricIdleRefreshRateWindowGate(
    progress: () -> Float,
    currentPage: () -> String,
    shellTransitionActive: () -> Boolean,
    touchTracker: WindowRefreshRateTouchTracker,
) {
    val currentProgress by rememberUpdatedState(progress)
    val currentPageProvider by rememberUpdatedState(currentPage)
    val currentShellTransition by rememberUpdatedState(shellTransitionActive)

    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { currentProgress() }.collect { p ->
            expanded = if (expanded) p > 0.62f else p > 0.72f
        }
    }

    val enabled = SettingsLibrary.LyricIdle60Hz
    val onLyricPage = currentPageProvider() == NowPlayingPage.Lyric
    val transitioning = currentShellTransition()
    val touchDown = touchTracker.touchDown
    val windowFocused = touchTracker.windowFocused
    val interactionSeq = touchTracker.interactionSeq

    val eligible = isLyricIdle60HzEligible(
        enabled = enabled,
        playerExpanded = expanded,
        onLyricPage = onLyricPage,
        shellTransitionActive = transitioning,
        touchDown = touchDown,
        windowFocused = windowFocused,
    )

    var capped by remember { mutableStateOf(false) }

    LaunchedEffect(eligible, interactionSeq) {
        if (!eligible) {
            capped = false
            return@LaunchedEffect
        }
        capped = false
        delay(LyricIdleRefreshRateDelayMs)
        capped = true
    }

    LyricIdleRefreshRateWindowEffect(
        active = capped && eligible,
        touchTracker = touchTracker,
    )
}

@Composable
private fun LyricIdleRefreshRateWindowEffect(
    active: Boolean,
    touchTracker: WindowRefreshRateTouchTracker,
) {
    val view = LocalView.current
    if (view.isInEditMode) return

    DisposableEffect(view, active) {
        val window = view.context.findActivity()?.window
        if (window == null) {
            return@DisposableEffect onDispose { }
        }

        if (active) {
            val display = view.display ?: view.context.display
            touchTracker.applyIdleCap(window = window, display = display)
        } else {
            touchTracker.restoreHighRefreshRateNow(window = window, reason = "inactive")
        }

        onDispose {
            if (active) {
                touchTracker.restoreHighRefreshRateNow(window = window, reason = "dispose")
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
