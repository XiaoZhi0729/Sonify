package yos.music.player.ui.widgets.vinyl

import kotlin.math.exp

/** 黑胶目标稳态转速：18°/秒（约 20 秒一圈，与 Cirro 原版节奏一致）。 */
internal const val VinylTargetAngularSpeedDegPerSec = 18f

/** 启动加速时间常数（秒）：约 0.8s 平滑加速至 95% 稳态转速。 */
internal const val VinylSpinUpTauSec = 0.28f

/** 暂停滑停时间常数（秒）：约 0.6s 柔和减速停稳，保留唱盘惯性质感。 */
internal const val VinylSpinDownTauSec = 0.22f

/** 低于该角速度（°/秒）即视为完全静止，自动退出帧循环零耗电。 */
internal const val VinylStopEpsilonDegPerSec = 0.05f

internal data class VinylRotationStep(
    val angleDeg: Float,
    val velocityDegPerSec: Float,
    val settledStopped: Boolean,
)

/**
 * 单帧黑胶物理惯性步进（纯函数，可直接用于 JVM 单元测试）。
 */
internal fun stepVinylRotation(
    currentAngleDeg: Float,
    currentVelocityDegPerSec: Float,
    playing: Boolean,
    dtSec: Float,
): VinylRotationStep {
    val safeDt = dtSec.coerceIn(0f, 0.1f)
    val targetSpeed = if (playing) VinylTargetAngularSpeedDegPerSec else 0f
    val tau = if (playing) VinylSpinUpTauSec else VinylSpinDownTauSec
    val factor = if (safeDt > 0f) 1f - exp(-safeDt / tau) else 0f
    var nextVelocity = currentVelocityDegPerSec + (targetSpeed - currentVelocityDegPerSec) * factor

    val settledStopped = !playing && nextVelocity < VinylStopEpsilonDegPerSec
    if (settledStopped) {
        nextVelocity = 0f
    }

    // 使用梯形积分，避免帧率波动时角位移出现阶跃感。
    val avgVelocity = (currentVelocityDegPerSec + nextVelocity) * 0.5f
    val rawAngle = currentAngleDeg + avgVelocity * safeDt
    val wrappedAngle = ((rawAngle % 360f) + 360f) % 360f
    return VinylRotationStep(
        angleDeg = wrappedAngle,
        velocityDegPerSec = nextVelocity,
        settledStopped = settledStopped,
    )
}
