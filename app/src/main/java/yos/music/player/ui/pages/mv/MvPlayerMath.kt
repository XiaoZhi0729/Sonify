package yos.music.player.ui.pages.mv

import kotlin.math.abs

/**
 * MV 全屏播放器的纯数学/物理工具（无 Android UI 依赖，可直接跑 JVM 单测）。
 *
 * 物理公式对齐 Apple WWDC *Designing Fluid Interfaces*：
 * 指数衰减动量投影 `project(v) = (v / 1000) * d / (1 - d)`，用于下滑手势松手时的
 * 惯性落点判定，避免"轻甩不关闭"或"缓慢拖拽误关闭"的割裂感。
 */
internal object MvPlayerMath {
    private const val DISMISS_DECELERATION = 0.995f
    private const val DISMISS_RATIO_THRESHOLD = 0.26f
    private const val FLICK_VELOCITY_THRESHOLD = 1100f

    /** 根据松手瞬时速度（px/s）投影自然滑行距离（px）。 */
    fun projectDistance(
        velocityPxPerSec: Float,
        decelerationRate: Float = DISMISS_DECELERATION
    ): Float {
        if (decelerationRate <= 0f || decelerationRate >= 1f) return 0f
        return (velocityPxPerSec / 1000f) * decelerationRate / (1f - decelerationRate)
    }

    /** 判定本次下滑拖拽松手后是提交关闭还是回弹复位。 */
    fun shouldCommitSwipeDismiss(
        offsetY: Float,
        velocityY: Float,
        viewportHeightPx: Float
    ): Boolean {
        if (viewportHeightPx <= 0f) return false
        if (offsetY <= 0f) return false
        // 明显上甩意图：立刻取消关闭、回弹回全屏
        if (velocityY < -400f) return false
        if (velocityY >= FLICK_VELOCITY_THRESHOLD && offsetY > viewportHeightPx * 0.05f) {
            return true
        }
        val projected = offsetY + projectDistance(velocityY)
        return projected >= viewportHeightPx * DISMISS_RATIO_THRESHOLD
    }

    /** 下滑关闭过程中的画面缩放比例（1.0f → 0.80f）。 */
    fun swipeDismissScale(offsetY: Float, viewportHeightPx: Float): Float {
        if (viewportHeightPx <= 0f) return 1f
        val progress = (offsetY / (viewportHeightPx * 0.55f)).coerceIn(0f, 1f)
        return 1f - 0.20f * progress
    }

    /** 下滑关闭过程中的背景黑幕不透明度（1.0f → 0.12f）。 */
    fun swipeDismissScrimAlpha(offsetY: Float, viewportHeightPx: Float): Float {
        if (viewportHeightPx <= 0f) return 1f
        val progress = (offsetY / (viewportHeightPx * 0.45f)).coerceIn(0f, 1f)
        return 1f - 0.88f * progress
    }

    /** 下滑关闭过程中的动态圆角半径（0dp → 28dp）。 */
    fun swipeDismissCornerDp(offsetY: Float, viewportHeightPx: Float): Float {
        if (viewportHeightPx <= 0f) return 0f
        val progress = (offsetY / (viewportHeightPx * 0.22f)).coerceIn(0f, 1f)
        return 28f * progress
    }

    /**
     * 计算 `TextureView` 的等比缩放因子 `(scaleX, scaleY)`，确保任何纵横比的视频在
     * 竖屏/横屏下都能严格保持正确比例（Fit 完整居中不裁切 / Fill 铺满无黑边）。
     */
    fun computeVideoMatrixScale(
        viewWidth: Float,
        viewHeight: Float,
        videoWidth: Float,
        videoHeight: Float,
        fillMode: Boolean
    ): Pair<Float, Float> {
        if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0f || videoHeight <= 0f) {
            return 1f to 1f
        }
        val viewAspect = viewWidth / viewHeight
        val videoAspect = videoWidth / videoHeight
        if (abs(viewAspect - videoAspect) < 0.001f) return 1f to 1f

        return if (fillMode) {
            // CenterCrop：放大较短的一侧，铺满整屏
            if (videoAspect > viewAspect) {
                (videoAspect / viewAspect) to 1f
            } else {
                1f to (viewAspect / videoAspect)
            }
        } else {
            // FitCenter：缩小较长的一侧，完整展示全部画面
            if (videoAspect > viewAspect) {
                1f to (viewAspect / videoAspect)
            } else {
                (videoAspect / viewAspect) to 1f
            }
        }
    }

    /**
     * 底部进度条相对拖动步进：不跳至手指落点坐标，而是基于当前进度叠加水平位移增量。
     */
    fun applyRelativeScrubDelta(
        currentFraction: Float,
        deltaXPx: Float,
        trackWidthPx: Float
    ): Float {
        if (trackWidthPx <= 0f) return currentFraction.coerceIn(0f, 1f)
        return (currentFraction + deltaXPx / trackWidthPx).coerceIn(0f, 1f)
    }

    /** 将字节体积格式化为人类可读的 MB 文本（用于清晰度菜单副标）。 */
    fun formatFileSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 100.0) {
            "${mb.toInt()} MB"
        } else {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }
}
