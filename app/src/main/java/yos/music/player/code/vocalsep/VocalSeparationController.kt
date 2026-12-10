package yos.music.player.code.vocalsep

import android.content.Context
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.data.vocalsep.MssEngine
import yos.music.player.data.vocalsep.VocalSepBackend
import yos.music.player.data.vocalsep.VocalSepModels
import java.util.concurrent.ConcurrentHashMap

/**
 * 人声分离的运行时中枢：管理「每个播放器一份处理器」的注册表，并广播开关与占比。
 *
 * ## 为什么按播放器注册而不是单例
 * 交叉淡化期间主副两台播放器**同时出声**，而 TFLite 的 Interpreter 不是线程安全的。
 * 每台播放器必须各自持有一份 [VocalSeparationProcessor]（含独立引擎）。
 * 注册键用播放器身份字符串（[PLAYER_PRIMARY] / [PLAYER_SECONDARY]），
 * 扶正时由服务层把副 player 的处理器换成主身份。
 *
 * ## 模型加载
 * 首次启用时才在后台线程建解释器（数百毫秒），不阻塞播放。加载失败（模型缺失 /
 * 文件损坏）会把 [available] 置 false，UI 据此置灰并提示，而不是反复重试。
 */
@UnstableApi
object VocalSeparationController {

    const val PLAYER_PRIMARY = "primary"
    const val PLAYER_SECONDARY = "secondary"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val processors = ConcurrentHashMap<String, VocalSeparationProcessor>()

    /** 处理器 → 它的引擎懒加载闭包（每个处理器独立一份引擎，绝不共享 Interpreter）。 */
    private val engineProviders = ConcurrentHashMap<String, () -> MssEngine?>()

    private val _available = MutableStateFlow(false)

    /** 模型是否可用（存在且加载成功）。UI 用它决定按钮是否可点。 */
    val available: StateFlow<Boolean> = _available.asStateFlow()

    /** 全局开关。处理器逐个 apply，保证两者同步。 */
    @Volatile
    private var enabled = false

    /** 全局工作模式。 */
    @Volatile
    private var mode = VocalSeparationMode.ACCOMPANIMENT

    /** 全局占比 0..1（原声含量；0 = 纯分轨，1 = 原声）。 */
    @Volatile
    private var ratio = 0.5f

    @Volatile
    private var appContext: Context? = null

    /** 由服务创建时注入（幂等）。 */
    fun init(context: Context) {
        appContext = context.applicationContext
        // 只查 assets 存在性，不解码模型：真正加载推迟到首次启用
        val ctx = appContext ?: return
        scope.launch {
            val present = withContext(Dispatchers.IO) { VocalSepModels.isModelPresent(ctx) }
            _available.value = present
        }
    }

    /**
     * 注册一台播放器的处理器。重复注册同一 [playerKey] 会替换旧的（扶正时用）。
     *
     * 新处理器会立即套用当前的全局开关与占比，避免"注册后要再点一次才生效"。
     */
    fun attach(playerKey: String, processor: VocalSeparationProcessor) {
        processor.setMode(mode)
        processor.setEnabled(enabled && processor.isUsable())
        processor.setRatio(ratio)
        processors[playerKey] = processor
        YosDiagnostics.log(
            "VSEP_ATTACH", "pkey" to playerKey,
            "count" to processors.size,
            "on" to enabled,
            "mode" to mode.name,
            "r" to ratio
        )
    }

    fun detach(playerKey: String) {
        processors.remove(playerKey)
        engineProviders.remove(playerKey)
    }

    /**
     * 交叉淡化扶正：副 player 成为主 player，处理器身份跟着搬过去。
     *
     * **不清引擎状态**——正在淡入的新曲必须保持分离效果，清掉会在接缝处听到
     * 一瞬间的原声。旧主 player 的处理器（已随 player 释放）直接丢掉。
     */
    fun promoteSecondaryToPrimary() {
        val secondary = processors.remove(PLAYER_SECONDARY) ?: return
        val secondaryProvider = engineProviders.remove(PLAYER_SECONDARY)
        // 旧主 player 即将被 release，它的处理器不再需要
        processors.remove(PLAYER_PRIMARY)
        engineProviders.remove(PLAYER_PRIMARY)
        processors[PLAYER_PRIMARY] = secondary
        if (secondaryProvider != null) engineProviders[PLAYER_PRIMARY] = secondaryProvider
        secondary.setMode(mode)
        secondary.setRatio(ratio)
        secondary.setEnabled(enabled && secondary.isUsable())
        // 背景律动的写入权跟着搬迁：副 sink 从此成为唯一的能量来源
        primaryPlayerKey = PLAYER_SECONDARY
    }

    /**
     * 该 sink 是否应该驱动「背景律动」。
     *
     * 交叉淡化期间主副两台播放器**同时**调 `handleBuffer`，两边都写会让低音能量翻倍。
     * 判据不能用构造时的 playerKey 字符串——扶正后副 player 变主，但它的 sink 仍带着
     * `"secondary"`。所以用 [primaryPlayerKey] 这张动态记录：扶正时由
     * [promoteSecondaryToPrimary] 翻转为 `"secondary"`，下一次扶正再翻回来。
     *
     * 简化实现：每次扶正都在 primary/secondary 之间翻转（本项目只这两台）。
     */
    fun shouldDriveBackgroundPulse(playerKey: String): Boolean = playerKey == primaryPlayerKey

    @Volatile
    private var primaryPlayerKey: String = PLAYER_PRIMARY

    /** 该 [playerKey] 的引擎懒加载闭包（由 [yos.music.player.code.YosRenderFactory] 取用）。 */
    fun engineProviderFor(playerKey: String): () -> MssEngine? =
        engineProviders.getOrPut(playerKey) { { loadEngineSync(forceCpu = false) } }

    /** 硬件后端运行时故障时的 CPU + XNNPACK 兜底加载闭包。 */
    fun cpuFallbackProvider(): () -> MssEngine? = { loadEngineSync(forceCpu = true) }

    /** 硬件后端运行时发生持续异常或 NaN 时拉黑，避免下次重建继续踩坑。 */
    fun onHardwareFallback(backend: VocalSepBackend, reason: String) {
        val ctx = appContext ?: return
        VocalSepModels.markBackendFailed(ctx, backend, reason)
    }

    fun release() {
        processors.clear()
        engineProviders.clear()
        enabled = false
        mode = VocalSeparationMode.ACCOMPANIMENT
        ratio = 1f
        _available.value = false
    }

    fun setEnabled(value: Boolean) {
        if (value && !_available.value) {
            // 模型没就绪：先尝试加载，成功后再打开
            scope.launch { ensureModelThen(value) }
            return
        }
        enabled = value
        broadcastEnabled()
    }

    fun setMode(value: VocalSeparationMode) {
        mode = value
        processors.values.forEach { it.setMode(value) }
    }

    fun setRatio(value: Float) {
        ratio = value.coerceIn(0f, 1f)
        processors.values.forEach { it.setRatio(ratio) }
    }

    /** 换曲 / seek：清所有处理器的引擎状态（不动开关）。 */
    fun requestResetAll() {
        processors.values.forEach { it.resetEngineState() }
    }

    /** 切歌：清状态并关闭开关（产品决定：换歌自动关闭）。 */
    fun resetAndDisable() {
        enabled = false
        mode = VocalSeparationMode.ACCOMPANIMENT
        processors.values.forEach {
            it.resetEngineState()
            it.setMode(mode)
            it.setEnabled(false)
        }
    }

    fun isEnabled(): Boolean = enabled

    fun currentMode(): VocalSeparationMode = mode

    fun currentRatio(): Float = ratio

    // ---------------------------------------------------------------- 内部

    private suspend fun ensureModelThen(turnOn: Boolean) {
        val ctx = appContext ?: return
        val ok = withContext(Dispatchers.IO) {
            // 验证能建出模型（并趁机完成首次 GPU 探测与编译缓存预热），建完立刻关掉——
            // 真正推理用的引擎由处理器各自在播放线程持有
            val model = runCatching { VocalSepModels.loadModel(ctx) }.getOrNull()
            if (model == null) {
                false
            } else {
                runCatching { model.close() }
                true
            }
        }
        _available.value = ok
        if (ok && turnOn) {
            enabled = true
            broadcastEnabled()
        }
    }

    private fun broadcastEnabled() {
        // 记录"广播给了几个处理器"：若这里是 0，用户点什么都不会生效——
        // 那是"播放器还没注册处理器"与"处理器跑不起来"的分水岭。
        YosDiagnostics.log("VSEP_SETALL", "on" to enabled, "n" to processors.size)
        processors.values.forEach { p ->
            // 引擎已判故障的处理器不要被重新打开（否则每块都白跑一次失败路径）
            p.setEnabled(enabled && p.isUsable())
        }
    }

    /** 同步加载一份新引擎（调用方：处理器在播放线程上首次需要时）。 */
    private fun loadEngineSync(forceCpu: Boolean = false): MssEngine? {
        val ctx = appContext ?: return null
        val model = VocalSepModels.loadModel(ctx, forceCpu = forceCpu) ?: return null
        return runCatching { MssEngine(model) }.getOrElse {
            runCatching { model.close() }
            null
        }
    }
}
