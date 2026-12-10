package yos.music.player.ui.widgets

/**
 * 歌词面板的 60Hz 本地插值时钟。
 *
 * 正常播放时按帧以 `anchorPosMs + elapsedMs * speed` 顺滑推进逐字扫光，每
 * [calibrateIntervalNanos] 回读一次播放器真实位置做锚点校准；但当播放器因网络缓冲、
 * 音频断供或状态误报停在原地（连续校准周期内真实位置未前进）时，立即冻结外推、改走低频
 * 探测，避免每 250ms「往前推 250ms → 校准强拽回原地」导致歌词扫光与自动滚动抽搐。
 */
internal class LyricPositionClock(
    initialPosMs: Int = 0,
    private val calibrateIntervalNanos: Long = 250_000_000L,
    private val stallPollIntervalNanos: Long = 100_000_000L,
    private val backwardJitterToleranceMs: Int = 120,
) {
    var displayedPosMs: Int = initialPosMs
        private set

    var isStalled: Boolean = false
        private set

    private var hasAnchor: Boolean = false
    private var anchorPosMs: Int = initialPosMs
    private var anchorFrameNanos: Long = 0L
    private var lastCalibrateNanos: Long = 0L
    private var lastCalibratedPosMs: Int = initialPosMs
    private var recalibrateRequested: Boolean = true

    fun syncNow(realPosMs: Int): Int {
        displayedPosMs = realPosMs
        anchorPosMs = realPosMs
        lastCalibratedPosMs = realPosMs
        hasAnchor = false
        isStalled = false
        recalibrateRequested = true
        return displayedPosMs
    }

    fun onSeekCommitted(targetPosMs: Int): Int = syncNow(targetPosMs)

    fun shouldThrottleFrame(scrubbing: Boolean): Boolean =
        !scrubbing && !recalibrateRequested && hasAnchor

    fun tick(
        frameNanos: Long,
        scrubPosMs: Int?,
        realPosMsProvider: () -> Int,
        playbackSpeed: Float = 1f,
    ): Int {
        if (scrubPosMs != null) {
            displayedPosMs = scrubPosMs
            anchorPosMs = scrubPosMs
            lastCalibratedPosMs = scrubPosMs
            hasAnchor = false
            isStalled = false
            recalibrateRequested = true
            return displayedPosMs
        }

        if (recalibrateRequested || !hasAnchor) {
            val real = realPosMsProvider()
            anchorPosMs = real
            lastCalibratedPosMs = real
            anchorFrameNanos = frameNanos
            lastCalibrateNanos = frameNanos
            hasAnchor = true
            recalibrateRequested = false
            isStalled = false
            displayedPosMs = real
            return displayedPosMs
        }

        if (isStalled) {
            if (frameNanos - lastCalibrateNanos < stallPollIntervalNanos) {
                return displayedPosMs
            }
            val real = realPosMsProvider()
            lastCalibrateNanos = frameNanos
            if (real == lastCalibratedPosMs) {
                displayedPosMs = real
                return displayedPosMs
            }
            // 播放器真实位置重新开始推进（缓冲恢复或发生 seek），解除冻结。
            isStalled = false
            anchorPosMs = real
            lastCalibratedPosMs = real
            anchorFrameNanos = frameNanos
            displayedPosMs = real
            return displayedPosMs
        }

        if (frameNanos - lastCalibrateNanos >= calibrateIntervalNanos) {
            val real = realPosMsProvider()
            val prevCalibrated = lastCalibratedPosMs
            anchorPosMs = real
            lastCalibratedPosMs = real
            anchorFrameNanos = frameNanos
            lastCalibrateNanos = frameNanos
            displayedPosMs = when {
                real == prevCalibrated -> {
                    // 完整校准周期内真实位置毫无变化：判定时钟停摆，回位一次并冻结外推。
                    isStalled = true
                    real
                }
                real < prevCalibrated -> {
                    // 明确回跳（例如用户向后 seek 或单曲重播）：立刻跟到新位置。
                    real
                }
                real < displayedPosMs && (displayedPosMs - real) <= backwardJitterToleranceMs -> {
                    // 正常前向播放下的微小音频时钟漂移：保持单调不回退，避免触发歌词库
                    // LyricsAutoScroll 的 `time - last < -1` 误判成一次 seek。
                    displayedPosMs
                }
                else -> real
            }
            return displayedPosMs
        }

        val speed = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        val elapsedMs = (((frameNanos - anchorFrameNanos) / 1_000_000.0) * speed)
            .toInt()
            .coerceAtLeast(0)
        val interpolated = anchorPosMs + elapsedMs
        if (interpolated > displayedPosMs) {
            displayedPosMs = interpolated
        }
        return displayedPosMs
    }
}
