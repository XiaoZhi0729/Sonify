package yos.music.player.ui.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YosLyricClockTest {

    private fun msToNanos(ms: Long): Long = ms * 1_000_000L

    @Test
    fun normalPlayback_interpolatesSmoothlyAndRecalibrates() {
        val clock = LyricPositionClock(initialPosMs = 10_000)
        var realPos = 10_000

        assertEquals(10_000, clock.tick(msToNanos(0), null, { realPos }))
        assertFalse(clock.isStalled)

        assertEquals(10_016, clock.tick(msToNanos(16), null, { realPos }))
        assertEquals(10_100, clock.tick(msToNanos(100), null, { realPos }))

        // 250ms 后真实时钟推进到 10_260
        realPos = 10_260
        assertEquals(10_260, clock.tick(msToNanos(250), null, { realPos }))
        assertFalse(clock.isStalled)
        assertEquals(10_276, clock.tick(msToNanos(266), null, { realPos }))
    }

    @Test
    fun stalledPlayback_freezesInsteadOfSawtoothJitter() {
        // 复现日志场景：卡在 196284ms 缓冲，外推 250ms 后校准发现真实位置一动不动
        val clock = LyricPositionClock(initialPosMs = 196_284)
        var realPos = 196_284

        assertEquals(196_284, clock.tick(msToNanos(0), null, { realPos }))
        assertEquals(196_434, clock.tick(msToNanos(150), null, { realPos }))

        // 第一个 250ms 校准：发现真实位置仍为 196_284，回位一次并冻结
        assertEquals(196_284, clock.tick(msToNanos(250), null, { realPos }))
        assertTrue(clock.isStalled)

        // 之后持续 2 秒的帧循环里绝不再往前推、也不再反复回拽
        for (tMs in 266L..2_250L step 16L) {
            val pos = clock.tick(msToNanos(tMs), null, { realPos })
            assertEquals("Stalled clock must stay pinned at t=${tMs}ms", 196_284, pos)
            assertTrue(clock.isStalled)
        }

        // 缓冲结束、播放器开始推进后立即解除冻结并恢复顺滑插值
        realPos = 196_352
        val resumed = clock.tick(msToNanos(2_400), null, { realPos })
        assertEquals(196_352, resumed)
        assertFalse(clock.isStalled)
        assertEquals(196_368, clock.tick(msToNanos(2_416), null, { realPos }))
    }

    @Test
    fun slightAudioClockLag_staysMonotonicWithoutFalseBackwardSeek() {
        val clock = LyricPositionClock(initialPosMs = 10_000)
        var realPos = 10_000

        clock.tick(msToNanos(0), null, { realPos })
        assertEquals(10_240, clock.tick(msToNanos(240), null, { realPos }))

        // 音频时钟慢 12ms（仍在正常前进：10_228 > 10_000），不应倒退触发 LyricsAutoScroll 的 seek
        realPos = 10_228
        assertEquals(10_240, clock.tick(msToNanos(250), null, { realPos }))
        assertFalse(clock.isStalled)
        assertEquals(10_240, clock.tick(msToNanos(258), null, { realPos }))
        assertEquals(10_248, clock.tick(msToNanos(270), null, { realPos }))
    }

    @Test
    fun genuineBackwardSeek_jumpsBackImmediately() {
        val clock = LyricPositionClock(initialPosMs = 50_000)
        var realPos = 50_000

        clock.tick(msToNanos(0), null, { realPos })
        clock.tick(msToNanos(100), null, { realPos })

        realPos = 20_000
        assertEquals(20_000, clock.tick(msToNanos(250), null, { realPos }))
        assertFalse(clock.isStalled)
    }

    @Test
    fun playbackSpeed_scalesInterpolation() {
        val clock = LyricPositionClock(initialPosMs = 1_000)
        var realPos = 1_000

        clock.tick(msToNanos(0), null, { realPos }, playbackSpeed = 1.5f)
        assertEquals(1_150, clock.tick(msToNanos(100), null, { realPos }, playbackSpeed = 1.5f))
    }

    @Test
    fun scrubbing_overridesAndRecalibratesCleanly() {
        val clock = LyricPositionClock(initialPosMs = 10_000)
        var realPos = 10_000

        clock.tick(msToNanos(0), null, { realPos })
        assertEquals(80_000, clock.tick(msToNanos(50), scrubPosMs = 80_000, realPosMsProvider = { realPos }))
        assertFalse(clock.shouldThrottleFrame(scrubbing = false))

        realPos = 80_050
        assertEquals(80_050, clock.tick(msToNanos(80), scrubPosMs = null, realPosMsProvider = { realPos }))
        assertTrue(clock.shouldThrottleFrame(scrubbing = false))
    }
}
