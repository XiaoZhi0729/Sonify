package yos.music.player.data.vocalsep

import android.content.Context
import android.os.Build
import android.os.SystemClock
import org.tensorflow.lite.Delegate
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegate
import org.tensorflow.lite.gpu.GpuDelegateFactory
import org.tensorflow.lite.nnapi.NnApiDelegate
import yos.music.player.code.utils.others.YosDiagnostics
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import kotlin.math.sin

/**
 * 人声分离模型的加载、硬件加速选择与生命周期。
 *
 * 模型随 APK 打进 assets，但首次使用时要先落到 filesDir：TFLite 的 `Interpreter`
 * 需要可 seek 的 `File`（或整块 mmap 的 ByteBuffer），assets 里是压缩流，不能直接喂。
 * 拷贝按**长度**判重，不做哈希——4.9 MB 的文件每次启动算一遍 SHA 不值得，
 * 长度变了说明换了模型，重新拷即可。
 *
 * ## 硬件加速与崩溃保护
 * 优先尝试 **GPU Delegate**（OpenCL/OpenGL ES + FP16 + 磁盘编译缓存），其次 **NNAPI**
 * （Android 10–14），最终兜底 **CPU + XNNPACK**。
 *
 * 历史教训：旧机型 GPU/NNAPI 驱动可能在 native 层构造或首次推理时直接 SIGSEGV，
 * Java 层 try/catch 拦不住。因此所有硬件后端在首次探测前都由 [VocalSepAccelGuard]
 * 同步落盘哨兵并做两遍预热 + 数值有限性 + 耗时门槛校验：
 * - 若发生 native 崩溃，下次启动自动将该后端拉黑，永不死循环崩溃；
 * - 若出现 NaN/异常或稳态耗时超过实时预算（[MAX_HW_PROBE_MS]），自动降级到下一个后端；
 * - GPU 编译产物缓存在 `codeCacheDir/vocalsep_gpu_cache`，二次启动秒开。
 *
 * 线程约定：[loadModel] 会读磁盘 + 建解释器，必须在后台/播放线程调用。
 * 返回的 [TfliteMssModel] 不是线程安全的，调用方须保证每个播放器各持一份并在释放时 [TfliteMssModel.close]。
 */
object VocalSepModels {

    private const val ASSET_DIR = "vocalsep"
    private const val MODEL_NAME = "mss-model.tflite"
    private const val GPU_CACHE_DIR = "vocalsep_gpu_cache"

    /**
     * 硬件后端预热稳态单块耗时上限（毫秒）。
     * 单块音频时长 ≈ 93 ms；若硬件推理稳态耗时 > 65 ms（多见于老旧弱 GPU 或 NNAPI 频繁 CPU 回退），
     * 说明硬件不如 XNNPACK 划算，直接放弃并降级。
     */
    private const val MAX_HW_PROBE_MS = 65L

    /** 加载成功后缓存的模型文件（避免每次切歌都去问 assets）。 */
    @Volatile
    private var cachedFile: File? = null

    /**
     * 模型是否可用（只查 assets，不解码模型）。
     *
     * 用于 UI 决定按钮是否置灰：真正的加载在 [loadModel] 里做，这里只回答"这个包带不带模型"。
     */
    fun isModelPresent(context: Context): Boolean = runCatching {
        context.assets.open("$ASSET_DIR/$MODEL_NAME").use { it.read() }
        true
    }.getOrDefault(false).also { present ->
        // 开源构建不带模型：这条能立刻把"包本身没有模型"与"模型有但加载失败"分开。
        YosDiagnostics.log(
            "VSEP_MODEL",
            "present" to present,
            "asset_bytes" to runCatching { assetLength(context) }.getOrNull(),
            "abi" to Build.SUPPORTED_ABIS.firstOrNull()
        )
    }

    /**
     * 构建一份**新的**带硬件加速（或自动降级 CPU）的 [TfliteMssModel]（每个播放器一份）。
     *
     * @param forceCpu true 时跳过所有硬件后端，直接用 CPU + XNNPACK（供运行时降级使用）。
     */
    fun loadModel(context: Context, forceCpu: Boolean = false): TfliteMssModel? {
        val file = ensureModelFile(context) ?: return null
        val fingerprint = buildFingerprint(file)
        val guard = VocalSepAccelGuard.create(context, fingerprint)

        guard.recoveredFromCrashBackend?.let { crashed ->
            YosDiagnostics.log(
                "VSEP_ACCEL",
                "event" to "crash_blacklisted",
                "backend" to crashed.name
            )
        }

        val candidates = if (forceCpu) {
            listOf(VocalSepBackend.CPU_XNNPACK)
        } else {
            val gpuSupported = isGpuDelegateSupported()
            val nnapiSupported = isNnapiSupported()
            guard.candidateOrder(gpuSupported = gpuSupported, nnapiSupported = nnapiSupported).also {
                YosDiagnostics.log(
                    "VSEP_ACCEL",
                    "event" to "candidates",
                    "gpu_ok" to gpuSupported,
                    "nnapi_ok" to nnapiSupported,
                    "order" to it.joinToString(">") { b -> b.name }
                )
            }
        }

        for (backend in candidates) {
            val model = tryCreateBackend(context, file, backend, guard)
            if (model != null) {
                return model
            }
        }
        return null
    }

    /**
     * 运行时硬件推理发生持续异常或 NaN 时拉黑该后端，后续直接走下一个后端/CPU。
     */
    fun markBackendFailed(context: Context, backend: VocalSepBackend, reason: String) {
        if (backend == VocalSepBackend.CPU_XNNPACK) return
        val file = ensureModelFile(context) ?: return
        val guard = VocalSepAccelGuard.create(context, buildFingerprint(file))
        guard.markFailed(backend)
        YosDiagnostics.log(
            "VSEP_ACCEL",
            "event" to "runtime_blacklisted",
            "backend" to backend.name,
            "reason" to reason
        )
    }

    private fun tryCreateBackend(
        context: Context,
        file: File,
        backend: VocalSepBackend,
        guard: VocalSepAccelGuard,
    ): TfliteMssModel? {
        if (backend == VocalSepBackend.CPU_XNNPACK) {
            return createCpuModel(file)
        }

        val needsProbe = !guard.isVerified(backend)
        if (needsProbe) {
            // 同步落盘哨兵：即使下方 native 层触发 SIGSEGV，下次启动也能识别并拉黑该后端
            guard.beginProbe(backend)
        }

        var delegate: Closeable? = null
        var interpreter: Interpreter? = null
        var model: TfliteMssModel? = null
        try {
            val createdDelegate = when (backend) {
                VocalSepBackend.GPU -> createGpuDelegate(context, file)
                VocalSepBackend.NNAPI -> createNnapiDelegate()
                VocalSepBackend.CPU_XNNPACK -> null
            } ?: run {
                guard.markFailed(backend)
                return null
            }
            delegate = createdDelegate

            val options = Interpreter.Options().apply {
                addDelegate(createdDelegate)
                // 未被 delegate 接管的极少数算子仍走 XNNPACK + 适度线程数
                setUseXNNPACK(true)
                setNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4))
            }

            val t0 = SystemClock.elapsedRealtime()
            interpreter = Interpreter(file, options)
            model = TfliteMssModel(interpreter, createdDelegate, backend)
            val initMs = SystemClock.elapsedRealtime() - t0

            if (needsProbe) {
                val steadyMs = runProbeAndValidate(model)
                if (steadyMs < 0L) {
                    model.close()
                    guard.markFailed(backend)
                    YosDiagnostics.log(
                        "VSEP_ACCEL",
                        "event" to "probe_non_finite",
                        "backend" to backend.name,
                        "init_ms" to initMs
                    )
                    return null
                }
                if (steadyMs > MAX_HW_PROBE_MS) {
                    model.close()
                    guard.markFailed(backend)
                    YosDiagnostics.log(
                        "VSEP_ACCEL",
                        "event" to "probe_too_slow",
                        "backend" to backend.name,
                        "init_ms" to initMs,
                        "steady_ms" to steadyMs
                    )
                    return null
                }
                guard.markVerified(backend)
                YosDiagnostics.log(
                    "VSEP_ACCEL",
                    "event" to "verified",
                    "backend" to backend.name,
                    "init_ms" to initMs,
                    "steady_ms" to steadyMs
                )
            } else {
                YosDiagnostics.log(
                    "VSEP_ACCEL",
                    "event" to "loaded",
                    "backend" to backend.name,
                    "init_ms" to initMs
                )
            }
            return model
        } catch (t: Throwable) {
            if (model != null) {
                runCatching { model.close() }
            } else {
                runCatching { interpreter?.close() }
                runCatching { delegate?.close() }
            }
            guard.markFailed(backend)
            YosDiagnostics.log(
                "VSEP_ACCEL",
                "event" to "init_failed",
                "backend" to backend.name,
                "type" to t.javaClass.simpleName,
                "msg" to runCatching { t.message }.getOrNull()
            )
            return null
        }
    }

    private fun createCpuModel(file: File): TfliteMssModel? = runCatching {
        val t0 = SystemClock.elapsedRealtime()
        val options = Interpreter.Options().apply {
            setUseXNNPACK(true)
            // 留一半核给解码/UI：推理单块预算 93 ms，实测 4–15 ms，够用且不抢主线程
            setNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6))
        }
        val interpreter = Interpreter(file, options)
        val initMs = SystemClock.elapsedRealtime() - t0
        YosDiagnostics.log(
            "VSEP_ACCEL",
            "event" to "loaded",
            "backend" to VocalSepBackend.CPU_XNNPACK.name,
            "init_ms" to initMs
        )
        TfliteMssModel(interpreter, null, VocalSepBackend.CPU_XNNPACK)
    }.onFailure { t ->
        YosDiagnostics.log(
            "VSEP_ERR", "what" to "model_load",
            "type" to t.javaClass.simpleName,
            "msg" to runCatching { t.message }.getOrNull(),
            "model_len" to runCatching { cachedFile?.length() }.getOrNull()
        )
    }.getOrNull()

    /**
     * 不再仅依赖 `CompatibilityList.isDelegateSupportedOnThisDevice`：
     * TFLite 2.16.1 内置的 GPU 白名单停留在 2024 年，会把 Adreno 825/830 等新款旗舰 GPU
     * 误判为不支持。Android 8.0+ (API 26+) 统一放行进入 [VocalSepAccelGuard] 崩溃熔断探测。
     */
    private fun isGpuDelegateSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    /**
     * Android 10–14 (API 29–34) 支持 `useNnapiCpu = false` 且 NNAPI 未废弃；
     * API < 29 驱动碎片化严重且无 CPU 回退开关，API 35+ 官方已废弃 NNAPI。
     */
    private fun isNnapiSupported(): Boolean = Build.VERSION.SDK_INT in 29..34

    private fun createGpuDelegate(context: Context, file: File): Delegate {
        val options = runCatching {
            CompatibilityList().use { compat ->
                if (compat.isDelegateSupportedOnThisDevice) {
                    compat.bestOptionsForThisDevice
                } else {
                    GpuDelegateFactory.Options()
                }
            }
        }.getOrElse { GpuDelegateFactory.Options() }
        options.setInferencePreference(
            GpuDelegateFactory.Options.INFERENCE_PREFERENCE_SUSTAINED_SPEED
        )
        // FP16 推理在移动 GPU 上吞吐翻倍且带宽减半；数值安全性由两遍非零预热校验把关
        options.setPrecisionLossAllowed(true)

        val cacheDir = File(context.codeCacheDir, GPU_CACHE_DIR)
        if (cacheDir.exists() || cacheDir.mkdirs()) {
            val token = "mss_${file.length()}"
            options.setSerializationParams(cacheDir.absolutePath, token)
        }
        return GpuDelegate(options)
    }

    private fun createNnapiDelegate(): Delegate {
        val options = NnApiDelegate.Options().apply {
            setExecutionPreference(NnApiDelegate.Options.EXECUTION_PREFERENCE_SUSTAINED_SPEED)
            setAllowFp16(true)
            setUseNnapiCpu(false)
        }
        return NnApiDelegate(options)
    }

    /**
     * 对首次探测的硬件模型做两遍非零输入预热：
     * - 第 1 遍触发驱动 JIT/管线暖机，并验证驱动不崩溃；
     * - 第 2 遍测量稳态推理耗时并校验输出与 28 路状态全部为有限数（防 FP16 溢出 NaN）。
     *
     * @return 第 2 遍耗时（毫秒）；若发现 NaN/Infinity 返回 -1L。
     */
    private fun runProbeAndValidate(model: TfliteMssModel): Long {
        val specIn = FloatArray(TfliteMssModel.SPECTRUM_IN_SIZE) { i ->
            (0.05 * sin(i * 0.013)).toFloat()
        }
        val specOut = FloatArray(TfliteMssModel.SPECTRUM_OUT_SIZE)
        val states = Array(model.stateSizes.size) { i -> FloatArray(model.stateSizes[i]) }

        // 第 1 遍：暖机
        model.run(specIn, states, specOut)

        // 第 2 遍：稳态计时 + 数值校验
        val t0 = SystemClock.elapsedRealtime()
        model.run(specIn, states, specOut)
        val steadyMs = SystemClock.elapsedRealtime() - t0

        for (v in specOut) {
            if (!v.isFinite()) return -1L
        }
        for (st in states) {
            for (v in st) {
                if (!v.isFinite()) return -1L
            }
        }
        return steadyMs
    }

    private fun buildFingerprint(file: File): String =
        "${Build.FINGERPRINT}|${file.length()}"

    /** assets → filesDir 拷贝；已存在且长度一致则直接复用。 */
    private fun ensureModelFile(context: Context): File? {
        cachedFile?.let { if (it.exists()) return it }
        val dir = File(context.filesDir, ASSET_DIR)
        val target = File(dir, MODEL_NAME)
        synchronized(this) {
            cachedFile?.let { if (it.exists()) return it }
            val assetLength = assetLength(context) ?: return null
            if (target.exists() && target.length() == assetLength) {
                cachedFile = target
                return target
            }
            if (!dir.exists() && !dir.mkdirs()) return null
            runCatching {
                context.assets.open("$ASSET_DIR/$MODEL_NAME").use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(1 shl 16)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }.onFailure {
                // 半截文件必须删掉，否则下次启动长度不符又会走进这条路径且留下脏数据
                target.delete()
                return null
            }
            cachedFile = target
            return target
        }
    }

    /**
     * assets 里模型的原长。
     *
     * `openFd` 只在未压缩资源上可用（build.gradle 已把 `tflite` 加进 noCompress）；
     * 万一某次构建漏了那条配置，退回 `available()` —— 对压缩资源它返回的也是解压后长度。
     * 两条都拿不到就当作模型不可用，绝不猜一个长度去覆盖已有文件。
     */
    private fun assetLength(context: Context): Long? {
        runCatching {
            context.assets.openFd("$ASSET_DIR/$MODEL_NAME").use { return it.length }
        }
        return runCatching {
            context.assets.open("$ASSET_DIR/$MODEL_NAME").use { it.available().toLong() }
        }.getOrNull()
    }
}
