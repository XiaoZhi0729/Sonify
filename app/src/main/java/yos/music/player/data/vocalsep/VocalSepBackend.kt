package yos.music.player.data.vocalsep

import android.content.Context
import android.content.SharedPreferences

/**
 * 人声分离推理后端。
 *
 * 优先级由高到低：GPU → NNAPI → CPU + XNNPACK。
 * [CPU_XNNPACK] 是兜底后端，永远不会被熔断拉黑。
 */
enum class VocalSepBackend {
    GPU,
    NNAPI,
    CPU_XNNPACK,
}

/**
 * 硬件加速器的崩溃熔断哨兵（Circuit Breaker）。
 *
 * ## 为什么必须有持久化哨兵
 * 部分 Android 设备的 GPU / NNAPI 驱动会在 native 层的 delegate 构造或首次推理时
 * 直接触发 SIGSEGV / SIGABRT，Java 层的 `try/catch` 无法拦截，进程会立即消失。
 *
 * ## 工作机制
 * 1. 探测某个硬件后端前，先**同步落盘**（`commit()`）`pending = backend.name`；
 * 2. 若进程在 native 探测阶段崩掉，下次启动调用 [reconcilePendingCrash] 会发现
 *    遗留的 `pending`，立刻将该后端拉黑并清掉 `pending`，避免反复崩溃循环；
 * 3. 若探测 + 预热 + 数值校验全部通过，调用 [markVerified] 清掉 `pending` 并记入已验证集合；
 * 4. 所有状态绑定到 [fingerprint]（系统版本指纹 + 模型文件长度）：系统 OTA 升级或更换模型后
 *    自动清零重新探测，不会把已修复的驱动永久锁死在 CPU。
 */
class VocalSepAccelGuard(
    private val store: Store,
    private val fingerprint: String,
) {
    interface Store {
        fun getString(key: String): String?
        fun putStringSync(key: String, value: String?)
        fun clearSync()
    }

    companion object {
        private const val PREF_NAME = "vocalsep_accel_guard"
        private const val KEY_FINGERPRINT = "fingerprint"
        private const val KEY_PENDING = "pending_backend"
        private const val KEY_BLACKLIST = "blacklisted_backends"
        private const val KEY_VERIFIED = "verified_backends"

        fun create(context: Context, fingerprint: String): VocalSepAccelGuard {
            val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            return VocalSepAccelGuard(SharedPreferencesStore(prefs), fingerprint)
        }
    }

    init {
        ensureFingerprint()
        reconcilePendingCrash()
    }

    /** 探测前是否发现上次未完成的硬件探测（即发生过 native 崩溃）。 */
    var recoveredFromCrashBackend: VocalSepBackend? = null
        private set

    /**
     * 按优先级返回当前可尝试的后端列表，末尾恒为 [VocalSepBackend.CPU_XNNPACK]。
     */
    fun candidateOrder(gpuSupported: Boolean, nnapiSupported: Boolean): List<VocalSepBackend> {
        val blacklisted = readSet(KEY_BLACKLIST)
        val result = ArrayList<VocalSepBackend>(3)
        if (gpuSupported && VocalSepBackend.GPU !in blacklisted) {
            result.add(VocalSepBackend.GPU)
        }
        if (nnapiSupported && VocalSepBackend.NNAPI !in blacklisted) {
            result.add(VocalSepBackend.NNAPI)
        }
        result.add(VocalSepBackend.CPU_XNNPACK)
        return result
    }

    fun isVerified(backend: VocalSepBackend): Boolean {
        if (backend == VocalSepBackend.CPU_XNNPACK) return true
        return backend in readSet(KEY_VERIFIED)
    }

    fun isBlacklisted(backend: VocalSepBackend): Boolean {
        if (backend == VocalSepBackend.CPU_XNNPACK) return false
        return backend in readSet(KEY_BLACKLIST)
    }

    /** 进入 native 探测前同步写入哨兵。 */
    fun beginProbe(backend: VocalSepBackend) {
        if (backend == VocalSepBackend.CPU_XNNPACK) return
        store.putStringSync(KEY_PENDING, backend.name)
    }

    /** 探测与预热校验通过，解除哨兵并记录已验证。 */
    fun markVerified(backend: VocalSepBackend) {
        if (backend == VocalSepBackend.CPU_XNNPACK) return
        store.putStringSync(KEY_PENDING, null)
        val verified = readSet(KEY_VERIFIED).toMutableSet()
        verified.add(backend)
        writeSet(KEY_VERIFIED, verified)
    }

    /** 探测异常 / 预热 NaN / 超慢 / 运行时持续失败：解除哨兵并拉黑该后端。 */
    fun markFailed(backend: VocalSepBackend) {
        if (backend == VocalSepBackend.CPU_XNNPACK) return
        store.putStringSync(KEY_PENDING, null)
        val verified = readSet(KEY_VERIFIED).toMutableSet()
        if (verified.remove(backend)) {
            writeSet(KEY_VERIFIED, verified)
        }
        val blacklisted = readSet(KEY_BLACKLIST).toMutableSet()
        blacklisted.add(backend)
        writeSet(KEY_BLACKLIST, blacklisted)
    }

    private fun ensureFingerprint() {
        val saved = store.getString(KEY_FINGERPRINT)
        if (saved != fingerprint) {
            store.clearSync()
            store.putStringSync(KEY_FINGERPRINT, fingerprint)
        }
    }

    private fun reconcilePendingCrash() {
        val pendingName = store.getString(KEY_PENDING) ?: return
        val pending = runCatching { VocalSepBackend.valueOf(pendingName) }.getOrNull()
        store.putStringSync(KEY_PENDING, null)
        if (pending != null && pending != VocalSepBackend.CPU_XNNPACK) {
            recoveredFromCrashBackend = pending
            val blacklisted = readSet(KEY_BLACKLIST).toMutableSet()
            blacklisted.add(pending)
            writeSet(KEY_BLACKLIST, blacklisted)
        }
    }

    private fun readSet(key: String): Set<VocalSepBackend> {
        val raw = store.getString(key).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',')
            .mapNotNull { token -> runCatching { VocalSepBackend.valueOf(token.trim()) }.getOrNull() }
            .toSet()
    }

    private fun writeSet(key: String, values: Set<VocalSepBackend>) {
        val serialized = if (values.isEmpty()) null else values.joinToString(",") { it.name }
        store.putStringSync(key, serialized)
    }

    private class SharedPreferencesStore(private val prefs: SharedPreferences) : Store {
        override fun getString(key: String): String? = prefs.getString(key, null)

        override fun putStringSync(key: String, value: String?) {
            prefs.edit().apply {
                if (value == null) remove(key) else putString(key, value)
            }.commit()
        }

        override fun clearSync() {
            prefs.edit().clear().commit()
        }
    }
}
