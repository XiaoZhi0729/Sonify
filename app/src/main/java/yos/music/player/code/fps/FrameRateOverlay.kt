package yos.music.player.code.fps

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.TypedValue
import android.view.FrameMetrics
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import yos.music.player.data.libraries.SettingsLibrary
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil

/**
 * 实时帧率 HUD（性能敏感，改动前先读这里）。
 *
 * 为什么不用 Compose / withFrameNanos：任何挂在 Compose 帧时钟上的循环（包括只读时间的
 * 循环）都会持续向 Choreographer 预约下一帧，等于 HUD 自己逼着主窗口出帧，测出来的
 * 帧率是“HUD 撑起来的帧率”。本实现因此把采样与显示都放在主窗口之外：
 *
 * - 测量：只在开启期间向 Activity 主窗口注册 [Window.OnFrameMetricsAvailableListener]。
 *   系统本来就会为每个窗口收集 FrameMetrics，我们只是把回调抄到专用后台线程；
 *   回调里只做整数累加，不分配、不拼串、不打日志、不写任何 State。
 * - 节拍：每 500ms 结算一次，由后台线程上的单个延迟消息驱动；活跃期固定 2 次/秒，
 *   画面静止时结算一次 `-- FPS` 后不再有任何定时唤醒。
 * - 显示：HUD 是挂在 Activity 上的独立子窗口（TYPE_APPLICATION_PANEL，自带 token，
 *   无需悬浮窗权限），用原生 View 自绘。它不进入主窗口的视图树，也不进入主窗口的
 *   FrameMetrics，所以它的重绘既不会让 Compose 重组，也不会污染被测帧率。
 * - 投递：只有读数变化时才切回主线程，最多 2 次/秒，复用同一个 Runnable。
 * - 关闭 / 退后台：移除监听、丢弃消息、退出 HandlerThread、移除窗口，不保留常驻资源。
 */

private const val HUD_SAMPLE_WINDOW_MS = 500L
private const val HUD_NO_VALUE = Int.MIN_VALUE
private const val HUD_MARGIN_DP = 8f
private const val HUD_TEXT_SIZE_SP = 12f
private const val HUD_HORIZONTAL_PADDING_DP = 10f
private const val HUD_VERTICAL_PADDING_DP = 4f
private const val HUD_BACKGROUND_ALPHA = 0xB8
private const val MAX_DISPLAYED_FPS = 999

/**
 * 挂在 MainActivity 根内容末尾的轻量副作用：只有这一个 Composable 订阅开关状态，
 * 开关变化只重组它自己，不会让 MainActivity 那棵大树重组。开启且处于 STARTED 时
 * 才持有线程 / 监听 / 子窗口。
 */
@Composable
fun FrameRateOverlayEffect(window: Window) {
    val enabled = SettingsLibrary.FpsOverlayEnabled
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(window, lifecycleOwner, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val lifecycle = lifecycleOwner.lifecycle
        val controller = FrameRateOverlayController(window)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> controller.start()
                Lifecycle.Event.ON_STOP -> controller.stop()
                else -> Unit
            }
        }
        // 若生命周期已经 STARTED，addObserver 会同步补发 ON_START -> start()；
        // start()/stop() 都是幂等的。
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.stop()
        }
    }
}

/**
 * 负责 HUD 子窗口与采样器的启停。只在主线程调用 start()/stop()。
 * 每次 start() 新建窗口视图、采样线程；stop() 全部释放，不在后台留任何东西。
 */
private class FrameRateOverlayController(private val window: Window) {
    private val context: Context = window.context
    private val windowManager: WindowManager? =
        context.getSystemService(WindowManager::class.java)
    private val density: Float = context.resources.displayMetrics.density
    private val marginPx: Int = (HUD_MARGIN_DP * density).toInt()

    private var overlay: FrameRateHudView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var sampler: FrameRateSampler? = null
    private var started = false

    private val decorLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        syncPosition()
    }

    /**
     * ON_START 早于 ActivityThread 把 decorView 真正挂到 WindowManager：那时
     * `decorView.windowToken` 还是 null，带 null token 的 TYPE_APPLICATION_PANEL 会被系统拒绝。
     * 所以 start() 只置位；首次开启时若窗口尚未 attach，就等 attach 回调拿到 token 再挂 HUD。
     */
    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            if (started) attach()
        }

        override fun onViewDetachedFromWindow(v: View) {
            // 宿主窗口已分离：立即收掉子窗口与采样，不把 HUD 留在一个失效的 token 上。
            detachOverlay()
        }
    }

    fun start() {
        if (started) return
        started = true
        window.decorView.addOnAttachStateChangeListener(attachListener)
        if (window.decorView.isAttachedToWindow && window.decorView.windowToken != null) {
            attach()
        }
    }

    private fun attach() {
        if (sampler != null) return
        val wm = windowManager ?: return
        val view = FrameRateHudView(context)
        val params = createLayoutParams(view)
        if (params.token == null) return
        try {
            wm.addView(view, params)
        } catch (_: RuntimeException) {
            // 例如窗口 token 尚不可用：这次不显示，不影响页面与播放。
            return
        }
        overlay = view
        layoutParams = params
        window.decorView.addOnLayoutChangeListener(decorLayoutListener)
        val next = try {
            FrameRateSampler(window) { fps -> view.setFps(fps) }
        } catch (_: RuntimeException) {
            window.decorView.removeOnLayoutChangeListener(decorLayoutListener)
            removeViewQuietly(wm, view)
            overlay = null
            layoutParams = null
            return
        }
        sampler = next
    }

    fun stop() {
        started = false
        window.decorView.removeOnAttachStateChangeListener(attachListener)
        detachOverlay()
    }

    private fun detachOverlay() {
        sampler?.stop()
        sampler = null
        val view = overlay
        if (view != null) {
            window.decorView.removeOnLayoutChangeListener(decorLayoutListener)
            windowManager?.let { removeViewQuietly(it, view) }
        }
        overlay = null
        layoutParams = null
    }

    private fun createLayoutParams(view: FrameRateHudView): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            view.pillWidth,
            view.pillHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // 子窗口必须带宿主窗口的 token；面板类型随 Activity 窗口生死，不需要悬浮窗权限。
            token = window.decorView.windowToken
            gravity = Gravity.TOP or Gravity.END
            windowAnimations = 0
            setTitle("SonifyFps")
            // 自己用 WindowMetrics 的 insets 定位，不让系统再按状态栏/导航栏二次适配。
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            val insets = currentSafeInsets()
            x = insets.right + marginPx
            y = insets.top + marginPx
        }
    }

    /** 状态栏与挖孔（含横屏侧边挖孔）占用的边距；HUD 贴右上角，只需避让 top / right。 */
    private fun currentSafeInsets(): android.graphics.Insets {
        val wm = windowManager ?: return android.graphics.Insets.NONE
        return try {
            wm.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())
        } catch (_: RuntimeException) {
            android.graphics.Insets.NONE
        }
    }

    /** 旋转 / 分屏 / 折叠展开导致宿主布局变化时重算位置；数值没变就不打扰 WindowManager。 */
    private fun syncPosition() {
        val view = overlay ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val insets = currentSafeInsets()
        val targetX = insets.right + marginPx
        val targetY = insets.top + marginPx
        if (params.x == targetX && params.y == targetY) return
        params.x = targetX
        params.y = targetY
        try {
            wm.updateViewLayout(view, params)
        } catch (_: RuntimeException) {
        }
    }

    private fun removeViewQuietly(wm: WindowManager, view: View) {
        try {
            wm.removeView(view)
        } catch (_: RuntimeException) {
        }
    }
}

/**
 * FrameMetrics 采样器：专用后台线程收帧、结算、把变化后的读数投递给主线程。
 *
 * 线程模型：
 * - [frameListener]、[tickRunnable] 只跑在 sampler 线程上，[meter]/[lastPublished]/
 *   [tickScheduled] 只被该线程访问，不需要锁。
 * - [publishRunnable] 只跑在主线程上，通过 [pendingFps] 取最新读数；[active] 阻止
 *   stop() 之后还在路上的投递去碰已经移除的视图。
 */
private class FrameRateSampler(
    private val window: Window,
    private val onReading: (Int) -> Unit,
) {
    private val meter = FrameRateMeter()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingFps = AtomicInteger(HUD_NO_VALUE)
    private val publishPosted = AtomicBoolean(false)
    private val active = AtomicBoolean(true)

    private var lastPublished = IDLE_FPS
    private var tickScheduled = false

    private val publishRunnable = Runnable {
        publishPosted.set(false)
        val fps = pendingFps.getAndSet(HUD_NO_VALUE)
        if (fps != HUD_NO_VALUE && active.get()) onReading(fps)
    }

    // 用匿名 Runnable 而不是自引用的 lambda：Kotlin 2.4 对 `val x = Runnable { ... x ... }`
    // 会报 TYPECHECKER_HAS_RUN_INTO_RECURSIVE_PROBLEM。对象只创建一次，之后一直复用。
    private val tickRunnable: Runnable = object : Runnable {
        override fun run() {
            tickScheduled = false
            // 一个窗口只做一次取整；读数没变（包括连续静止）就不向主线程发任何消息。
            val reading = meter.takeReading()
            val fps = reading ?: IDLE_FPS
            if (fps != lastPublished) {
                lastPublished = fps
                pendingFps.set(fps)
                if (publishPosted.compareAndSet(false, true)) {
                    mainHandler.post(publishRunnable)
                }
            }
            // 有帧的窗口结束后再排一次“收尾结算”：若下一窗口一帧都没有，那次结算会把
            // 读数切回 `-- FPS` 并且不再续订；若仍有帧，新帧会被累加器收进下一窗口，
            // 这次结算照常给出新读数并继续每 500ms 一次。于是活跃期固定 2 次/秒，
            // 静止后只多醒一次就彻底安静，HUD 也不会停留在最后一帧的旧读数上。
            if (reading != null) {
                tickScheduled = true
                handler.postDelayed(this, HUD_SAMPLE_WINDOW_MS)
            }
        }
    }

    private val thread = HandlerThread("SonifyFps", Process.THREAD_PRIORITY_BACKGROUND).apply {
        start()
    }
    private val handler = Handler(thread.looper)

    private val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        if (active.get()) {
            val vsyncNanos = metrics.getMetric(FrameMetrics.VSYNC_TIMESTAMP)
            meter.record(if (vsyncNanos > 0L) vsyncNanos else System.nanoTime())
            if (!tickScheduled) {
                tickScheduled = true
                handler.postDelayed(tickRunnable, HUD_SAMPLE_WINDOW_MS)
            }
        }
    }

    init {
        try {
            window.addOnFrameMetricsAvailableListener(frameListener, handler)
        } catch (error: RuntimeException) {
            active.set(false)
            thread.quit()
            throw error
        }
    }

    /** 主线程调用；幂等。不 join 线程，避免在生命周期回调里阻塞主线程。 */
    fun stop() {
        if (!active.compareAndSet(true, false)) return
        window.removeOnFrameMetricsAvailableListener(frameListener)
        handler.removeCallbacksAndMessages(null)
        thread.quit()
        mainHandler.removeCallbacks(publishRunnable)
    }
}

/**
 * 原生自绘的帧率胶囊。宽度按最宽样本 `999 FPS` 固定，更新只 invalidate() 重绘，
 * 不重新测量布局；onDraw 与 setFps 都不分配对象（不拼 String、不建 Rect）。
 */
@SuppressLint("ViewConstructor")
private class FrameRateHudView(context: Context) : View(context) {
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.WHITE
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            HUD_TEXT_SIZE_SP,
            resources.displayMetrics,
        )
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        fontFeatureSettings = "tnum"
        textAlign = Paint.Align.CENTER
    }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(HUD_BACKGROUND_ALPHA, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val fontMetrics = textPaint.fontMetrics
    private val backgroundRect = RectF()
    private val textBuffer = CharArray(8)
    private var textLength = formatFpsText(IDLE_FPS, textBuffer)
    private var displayedFps = IDLE_FPS

    val pillHeight: Int
    val pillWidth: Int
    private val baselineY: Float

    init {
        val density = resources.displayMetrics.density
        val horizontalPadding = HUD_HORIZONTAL_PADDING_DP * density
        val verticalPadding = HUD_VERTICAL_PADDING_DP * density
        pillHeight = ceil(fontMetrics.descent - fontMetrics.ascent + verticalPadding * 2f).toInt()
        // 宽度按最宽样本 `999 FPS` 预留，而不是按初始的 `-- FPS`：否则出现三位数帧率时
        // 文字会比胶囊宽、被裁掉或偏出中心。
        val widestSample = CharArray(8)
        val widestLength = formatFpsText(MAX_DISPLAYED_FPS, widestSample)
        pillWidth = ceil(textPaint.measureText(widestSample, 0, widestLength) + horizontalPadding * 2f).toInt()
        baselineY = pillHeight / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun setFps(fps: Int) {
        if (fps == displayedFps) return
        displayedFps = fps
        textLength = formatFpsText(fps, textBuffer)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backgroundRect.set(0f, 0f, w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        val radius = height / 2f
        canvas.drawRoundRect(backgroundRect, radius, radius, backgroundPaint)
        if (textLength > 0) {
            canvas.drawText(textBuffer, 0, textLength, width / 2f, baselineY, textPaint)
        }
    }
}
