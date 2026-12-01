package yos.music.player.data.vocalsep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VocalSepAccelGuardTest {

    private class MemoryStore : VocalSepAccelGuard.Store {
        private val map = HashMap<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putStringSync(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
        override fun clearSync() = map.clear()
    }

    @Test
    fun `candidate order prefers GPU then NNAPI then CPU`() {
        val guard = VocalSepAccelGuard(MemoryStore(), "fp1|4902660")
        assertEquals(
            listOf(VocalSepBackend.GPU, VocalSepBackend.NNAPI, VocalSepBackend.CPU_XNNPACK),
            guard.candidateOrder(gpuSupported = true, nnapiSupported = true)
        )
        assertEquals(
            listOf(VocalSepBackend.NNAPI, VocalSepBackend.CPU_XNNPACK),
            guard.candidateOrder(gpuSupported = false, nnapiSupported = true)
        )
        assertEquals(
            listOf(VocalSepBackend.CPU_XNNPACK),
            guard.candidateOrder(gpuSupported = false, nnapiSupported = false)
        )
    }

    @Test
    fun `pending probe left by native crash blacklists backend on next launch`() {
        val store = MemoryStore()

        // 首次启动：开始探测 GPU 后模拟进程 SIGSEGV 崩掉（未调用 markVerified）
        val first = VocalSepAccelGuard(store, "fp1|4902660")
        assertNull(first.recoveredFromCrashBackend)
        first.beginProbe(VocalSepBackend.GPU)

        // 下次启动：自动检测到遗留 pending，将 GPU 拉黑并跳过
        val second = VocalSepAccelGuard(store, "fp1|4902660")
        assertEquals(VocalSepBackend.GPU, second.recoveredFromCrashBackend)
        assertTrue(second.isBlacklisted(VocalSepBackend.GPU))
        assertEquals(
            listOf(VocalSepBackend.NNAPI, VocalSepBackend.CPU_XNNPACK),
            second.candidateOrder(gpuSupported = true, nnapiSupported = true)
        )
    }

    @Test
    fun `verified backend persists across sessions without re-probing`() {
        val store = MemoryStore()
        val first = VocalSepAccelGuard(store, "fp1|4902660")
        assertFalse(first.isVerified(VocalSepBackend.GPU))
        first.beginProbe(VocalSepBackend.GPU)
        first.markVerified(VocalSepBackend.GPU)

        val second = VocalSepAccelGuard(store, "fp1|4902660")
        assertNull(second.recoveredFromCrashBackend)
        assertTrue(second.isVerified(VocalSepBackend.GPU))
        assertFalse(second.isBlacklisted(VocalSepBackend.GPU))
    }

    @Test
    fun `runtime failure removes verified status and blacklists backend`() {
        val store = MemoryStore()
        val guard = VocalSepAccelGuard(store, "fp1|4902660")
        guard.beginProbe(VocalSepBackend.GPU)
        guard.markVerified(VocalSepBackend.GPU)
        assertTrue(guard.isVerified(VocalSepBackend.GPU))

        guard.markFailed(VocalSepBackend.GPU)
        assertFalse(guard.isVerified(VocalSepBackend.GPU))
        assertTrue(guard.isBlacklisted(VocalSepBackend.GPU))
        assertEquals(
            listOf(VocalSepBackend.NNAPI, VocalSepBackend.CPU_XNNPACK),
            guard.candidateOrder(gpuSupported = true, nnapiSupported = true)
        )
    }

    @Test
    fun `fingerprint change resets blacklist for OS or model updates`() {
        val store = MemoryStore()
        val oldGuard = VocalSepAccelGuard(store, "android14|4902660")
        oldGuard.markFailed(VocalSepBackend.GPU)
        assertTrue(oldGuard.isBlacklisted(VocalSepBackend.GPU))

        val newGuard = VocalSepAccelGuard(store, "android15|4902660")
        assertFalse(newGuard.isBlacklisted(VocalSepBackend.GPU))
        assertFalse(newGuard.isVerified(VocalSepBackend.GPU))
        assertEquals(
            listOf(VocalSepBackend.GPU, VocalSepBackend.CPU_XNNPACK),
            newGuard.candidateOrder(gpuSupported = true, nnapiSupported = false)
        )
    }

    @Test
    fun `CPU backend can never be blacklisted`() {
        val guard = VocalSepAccelGuard(MemoryStore(), "fp1|4902660")
        guard.markFailed(VocalSepBackend.CPU_XNNPACK)
        assertFalse(guard.isBlacklisted(VocalSepBackend.CPU_XNNPACK))
        assertTrue(guard.isVerified(VocalSepBackend.CPU_XNNPACK))
        assertEquals(
            listOf(VocalSepBackend.CPU_XNNPACK),
            guard.candidateOrder(gpuSupported = false, nnapiSupported = false)
        )
    }
}
