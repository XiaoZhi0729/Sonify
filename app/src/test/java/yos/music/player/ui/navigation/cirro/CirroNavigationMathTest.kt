package yos.music.player.ui.navigation.cirro

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class CirroNavigationMathTest {

    @Test
    fun cirroSpringsMatchCirroFormula() {
        val enterTranslation = CirroSprings.smooth<Float>(durationMillis = 375, extraBounce = 0.0, visibilityThreshold = 0.001f)
        val expectedStiffness375 = (2.0 * PI / 0.375).let { it * it }.toFloat()
        assertEquals(expectedStiffness375, enterTranslation.stiffness, 1e-3f)
        assertEquals(1.0f, enterTranslation.dampingRatio, 1e-5f)

        val returnSpring = CirroSprings.smooth<Float>(durationMillis = 350, extraBounce = 0.1, visibilityThreshold = 0.0001f)
        val expectedStiffness350 = (2.0 * PI / 0.350).let { it * it }.toFloat()
        assertEquals(expectedStiffness350, returnSpring.stiffness, 1e-3f)
        assertEquals(0.9f, returnSpring.dampingRatio, 1e-5f)
    }

    @Test
    fun callerFrameSizeInterpolatesAndPreservesContinuityOnFollow() {
        val original = Size(300f, 300f)
        val target = Size(280f, 280f)
        val page = Size(1080f, 2400f)

        val atZero = navigationCallerFrameSize(original, original, page, progress = 0f, followProgress = null)
        assertEquals(300f, atZero.width, 1e-3f)
        assertEquals(300f, atZero.height, 1e-3f)

        val atOne = navigationCallerFrameSize(original, original, page, progress = 1f, followProgress = null)
        assertEquals(1080f, atOne.width, 1e-3f)
        assertEquals(2400f, atOne.height, 1e-3f)

        // 切入跟随瞬间（progress == followProgress）尺寸必须与切入前连续相等
        val followP = 0.25f
        val beforeFollow = navigationCallerFrameSize(original, original, page, progress = followP, followProgress = null)
        val atFollow = navigationCallerFrameSize(original, target, page, progress = followP, followProgress = followP)
        assertEquals(beforeFollow.width, atFollow.width, 1e-2f)
        assertEquals(beforeFollow.height, atFollow.height, 1e-2f)

        // 落回 0 时收敛到 live target 尺寸
        val endFollow = navigationCallerFrameSize(original, target, page, progress = 0f, followProgress = followP)
        assertEquals(280f, endFollow.width, 1e-3f)
        assertEquals(280f, endFollow.height, 1e-3f)
    }

    @Test
    fun callerWithinFollowDistanceChecksAllEdges() {
        val target = Rect(left = 100f, top = 200f, right = 300f, bottom = 400f) // 200x200 -> 0.25 * 200 = 50px
        val near = Rect(left = 70f, top = 160f, right = 340f, bottom = 445f)
        val far = Rect(left = 70f, top = 140f, right = 340f, bottom = 445f) // top delta = 60 > 50

        assertTrue(navigationCallerWithinFollowDistance(near, target, distance = 0.25f))
        assertFalse(navigationCallerWithinFollowDistance(far, target, distance = 0.25f))
    }

    @Test
    fun callerPresentationRecoversTranslationAndScale() {
        val hostToCaller = Matrix()
        val callerToHost = Matrix().apply {
            translate(x = 40f, y = -25f)
            scale(x = 1.05f, y = 1.05f)
        }
        val pres = navigationCallerPresentation(Offset(100f, 200f), hostToCaller, callerToHost)
        assertEquals(145f, pres.position.x, 1e-2f)
        assertEquals(185f, pres.position.y, 1e-2f)
        assertEquals(1.05f, pres.scaleX, 1e-3f)
        assertEquals(1.05f, pres.scaleY, 1e-3f)
        assertEquals(0f, pres.rotationZ, 1e-2f)
    }

    @Test
    fun continuousCurvaturePointsAreValid() {
        val points = continuousCurvatureCornerPoints(1.0, 1.0)
        assertEquals(20, points.size)
        assertTrue(points.all { it.isFinite() })
        // x0 < x1 < x2 < x3 <= x6 <= 1.0
        assertTrue(points[0] < points[2])
        assertTrue(points[2] < points[4])
        assertTrue(points[4] < points[6])
        assertEquals(0.0, points[1], 1e-9)
        assertEquals(1.0, points[18], 1e-9)
    }

    @Test
    fun backPopThrottleResetAllowsImmediateInterruptBackAfterReopen() {
        val throttle = yos.music.player.ui.navigation.BackPopThrottle(windowMs = 350L)
        assertTrue(throttle.tryAcquire(1000L))
        // 同一次返回双击仍被节流
        assertFalse(throttle.tryAcquire(1100L))
        // 重开/新入栈后重置节流，立刻再次返回不被吞掉
        throttle.reset()
        assertTrue(throttle.tryAcquire(1120L))
    }

    @Test
    fun cirroTransitionTrackerBalancesAcquireAndRelease() {
        assertFalse(CirroTransitionTracker.isCallerTransitioning)
        CirroTransitionTracker.acquire()
        CirroTransitionTracker.acquire()
        assertTrue(CirroTransitionTracker.isCallerTransitioning)
        CirroTransitionTracker.release()
        assertTrue(CirroTransitionTracker.isCallerTransitioning)
        CirroTransitionTracker.release()
        assertFalse(CirroTransitionTracker.isCallerTransitioning)
        // 多余 release 不会变成负数导致状态错乱
        CirroTransitionTracker.release()
        assertFalse(CirroTransitionTracker.isCallerTransitioning)
    }

    @Test
    fun openingNewCardAtZeroClipMatchesExactCardShapeEvenWhenSiblingUnderlayHigh() {
        val pageSize = Size(1080f, 2400f)
        val cardBounds = Rect(left = 50f, top = 300f, right = 530f, bottom = 540f) // 2:1 搜索专区卡
        val geometry = NavigationCallerGeometry(cardBounds, cardBounds.size)

        // 新卡拥有独立的 callerClipProgress = 0f（不借用中断兄弟的 underlayProgress = 0.75f）
        val frame0 = geometry.revealRect(
            pageSize = pageSize,
            progress = 0f,
            scaleProgress = 0f,
            clipProgress = 0f,
            livePosition = cardBounds.topLeft,
        )
        assertEquals(cardBounds.left, frame0.left, 1e-2f)
        assertEquals(cardBounds.top, frame0.top, 1e-2f)
        assertEquals(cardBounds.right, frame0.right, 1e-2f)
        assertEquals(cardBounds.bottom, frame0.bottom, 1e-2f)
        assertEquals(2.0f, frame0.width / frame0.height, 1e-3f)
    }

    @Test
    fun earlyBeginReturnWithPositiveOvershootDoesNotExplodePositionOrHeight() {
        val pageSize = Size(1080f, 2400f)
        val cardBounds = Rect(left = 50f, top = 300f, right = 530f, bottom = 540f)
        val geometry = NavigationCallerGeometry(cardBounds, cardBounds.size)

        // 底页已轻微缩放，导致卡片实时位置偏移
        val shiftedLivePos = Offset(80f, 340f)
        val before = geometry.revealRect(pageSize, progress = 0.01f, scaleProgress = 0.015f, clipProgress = 0.015f, livePosition = cardBounds.topLeft)
        geometry.beginReturn(
            progress = 0.01f,
            scaleProgress = 0.015f,
            clipProgress = 0.015f,
            pageSize = pageSize,
            livePosition = shiftedLivePos,
            liveTargetSize = cardBounds.size,
        )

        // 切换瞬间四边严格连续
        val atSwitch = geometry.revealRect(pageSize, progress = 0.01f, scaleProgress = 0.015f, clipProgress = 0.015f, livePosition = shiftedLivePos)
        assertEquals(before.left, atSwitch.left, 1e-2f)
        assertEquals(before.top, atSwitch.top, 1e-2f)
        assertEquals(before.right, atSwitch.right, 1e-2f)
        assertEquals(before.bottom, atSwitch.bottom, 1e-2f)

        // 正向速度惯性把 progress 冲高到 0.20（20x 于 returnStartProgress）：衰减权重有界在 [0,1]，不发生爆炸
        val overshoot = geometry.revealRect(pageSize, progress = 0.20f, scaleProgress = 0.20f, clipProgress = 0.20f, livePosition = shiftedLivePos)
        assertTrue(overshoot.left in -200f..pageSize.width)
        assertTrue(overshoot.top in -200f..pageSize.height)
        assertTrue(overshoot.width in cardBounds.width * 0.8f..pageSize.width * 1.1f)
        assertTrue(overshoot.height in cardBounds.height * 0.8f..pageSize.height * 1.1f)

        // 最终回到 0f 精确落到实时位置与真实尺寸
        val landed = geometry.revealRect(pageSize, progress = 0f, scaleProgress = 0f, clipProgress = 0f, livePosition = cardBounds.topLeft)
        assertEquals(cardBounds.left, landed.left, 1e-2f)
        assertEquals(cardBounds.top, landed.top, 1e-2f)
        assertEquals(cardBounds.width, landed.width, 1e-2f)
        assertEquals(cardBounds.height, landed.height, 1e-2f)
    }

    @Test
    fun earlyResumeOpenNearOneDoesNotExplodeOnNegativeOvershoot() {
        val pageSize = Size(1080f, 2400f)
        val cardBounds = Rect(left = 50f, top = 1600f, right = 530f, bottom = 1840f)
        val geometry = NavigationCallerGeometry(cardBounds, cardBounds.size)

        // 满屏后开始返回，并伴随列表滑动偏移
        geometry.beginReturn(1f, 1f, 1f, pageSize, cardBounds.topLeft, cardBounds.size)
        val scrolledPos = Offset(50f, 1850f)
        val before = geometry.revealRect(pageSize, progress = 0.99f, scaleProgress = 0.99f, clipProgress = 0.98f, livePosition = scrolledPos)

        // 刚返回 1% 就立刻点击重开
        geometry.resumeOpen(
            progress = 0.99f,
            scaleProgress = 0.99f,
            clipProgress = 0.98f,
            pageSize = pageSize,
            livePosition = scrolledPos,
            liveTargetSize = cardBounds.size,
            presentation = null,
        )
        val atSwitch = geometry.revealRect(pageSize, progress = 0.99f, scaleProgress = 0.99f, clipProgress = 0.98f, livePosition = scrolledPos)
        assertEquals(before.left, atSwitch.left, 1e-2f)
        assertEquals(before.top, atSwitch.top, 1e-2f)
        assertEquals(before.right, atSwitch.right, 1e-2f)
        assertEquals(before.bottom, atSwitch.bottom, 1e-2f)

        // 负向关闭惯性继续回落到 0.85：绝不把偏移放大 15x
        val dip = geometry.revealRect(pageSize, progress = 0.85f, scaleProgress = 0.85f, clipProgress = 0.85f, livePosition = scrolledPos)
        assertTrue(dip.top in -300f..600f)
        assertTrue(dip.height > pageSize.height * 0.65f)

        // 最终回到 1f 精确落满全屏
        val settled = geometry.revealRect(pageSize, progress = 1f, scaleProgress = 1f, clipProgress = 1f, livePosition = scrolledPos)
        assertEquals(0f, settled.left, 1e-2f)
        assertEquals(0f, settled.top, 1e-2f)
        assertEquals(pageSize.width, settled.width, 1e-2f)
        assertEquals(pageSize.height, settled.height, 1e-2f)
    }

    @Test
    fun resumeOpenDuringFollowPreservesPresentationScaleAndAllFourEdges() {
        val pageSize = Size(1080f, 2400f)
        val capturedBounds = Rect(left = 80f, top = 400f, right = 456f, bottom = 776f) // 0.94x 缩小的抓拍框
        val unscaledSize = Size(400f, 400f)
        val geometry = NavigationCallerGeometry(capturedBounds, unscaledSize)

        val liveAtReturn = Rect(left = 96f, top = 420f, right = 464f, bottom = 788f) // 0.92x 底页上的卡片
        geometry.beginReturn(1f, 1f, 1f, pageSize, liveAtReturn.topLeft, liveAtReturn.size)

        // 返回接近落点，切入 followCaller
        val followTarget = Rect(left = 72f, top = 392f, right = 464f, bottom = 784f)
        val beforeFollow = geometry.revealRect(pageSize, progress = 0.18f, scaleProgress = 0.16f, clipProgress = 0.20f, livePosition = followTarget.topLeft)
        geometry.enterFollow(followTarget, scaleProgress = 0.16f, clipProgress = 0.20f, pageSize = pageSize)
        val afterFollow = geometry.revealRect(pageSize, progress = 0.18f, scaleProgress = 0.16f, clipProgress = 0.20f, livePosition = followTarget.topLeft)
        assertEquals(beforeFollow.left, afterFollow.left, 1e-2f)
        assertEquals(beforeFollow.top, afterFollow.top, 1e-2f)
        assertEquals(beforeFollow.right, afterFollow.right, 1e-2f)
        assertEquals(beforeFollow.bottom, afterFollow.bottom, 1e-2f)

        // 跟随过程中 presentation 带有实时缩放（如底页缩放或按压恢复导致 scaleX=0.94, scaleY=1.03）
        val rawBeforeReopen = geometry.revealRect(pageSize, progress = 0.12f, scaleProgress = 0.11f, clipProgress = 0.14f, livePosition = followTarget.topLeft)
        val pres = NavigationCallerPresentation(
            position = Offset(rawBeforeReopen.left + 12f, rawBeforeReopen.top - 8f),
            scaleX = 0.94f,
            scaleY = 1.03f,
            rotationZ = 0f,
        )
        val expectedRendered = Rect(
            left = pres.position.x,
            top = pres.position.y,
            right = pres.position.x + rawBeforeReopen.width * pres.scaleX,
            bottom = pres.position.y + rawBeforeReopen.height * pres.scaleY,
        )

        val liveResting = Rect(left = 60f, top = 380f, right = 460f, bottom = 780f)
        geometry.resumeOpen(
            progress = 0.12f,
            scaleProgress = 0.11f,
            clipProgress = 0.14f,
            pageSize = pageSize,
            livePosition = liveResting.topLeft,
            liveTargetSize = liveResting.size,
            presentation = pres,
        )

        // 重开瞬间 presentation 归零，但四边与切换前真实渲染矩形误差 < 0.01px
        val afterReopen = geometry.revealRect(pageSize, progress = 0.12f, scaleProgress = 0.11f, clipProgress = 0.14f, livePosition = liveResting.topLeft)
        assertEquals(expectedRendered.left, afterReopen.left, 1e-2f)
        assertEquals(expectedRendered.top, afterReopen.top, 1e-2f)
        assertEquals(expectedRendered.right, afterReopen.right, 1e-2f)
        assertEquals(expectedRendered.bottom, afterReopen.bottom, 1e-2f)

        // 重开落定 1f 精确全屏
        val end = geometry.revealRect(pageSize, progress = 1f, scaleProgress = 1f, clipProgress = 1f, livePosition = liveResting.topLeft)
        assertEquals(0f, end.left, 1e-2f)
        assertEquals(0f, end.top, 1e-2f)
        assertEquals(pageSize.width, end.width, 1e-2f)
        assertEquals(pageSize.height, end.height, 1e-2f)
    }

    @Test
    fun frameSizeDoesNotExplodeWhenFollowProgressIsTiny() {
        val original = Size(480f, 240f)
        val target = Size(440f, 220f)
        val page = Size(1080f, 2400f)

        // 极小 followProgress 下负向回弹与正向打断都不应爆炸
        val bounceNeg = navigationCallerFrameSize(original, target, page, progress = -0.01f, followProgress = 0.0005f)
        val reversePos = navigationCallerFrameSize(original, target, page, progress = 0.15f, followProgress = 0.0005f)
        assertTrue(bounceNeg.width in 400f..500f)
        assertTrue(bounceNeg.height in 180f..260f)
        assertTrue(reversePos.width in 500f..700f)
        assertTrue(reversePos.height in 500f..700f)
    }

    @Test
    fun normalizeCallerCaptureBoundsFixesNonUniformPressDeform() {
        val unscaled = Size(480f, 240f) // 严格 2:1
        // 模拟 mochiPressDeform 施加 scaleX=0.99, scaleY=0.93 的非等比形变框
        val deformed = Rect(left = 100f, top = 300f, right = 100f + 480f * 0.99f, bottom = 300f + 240f * 0.93f)
        val normalized = normalizeCallerCaptureBounds(deformed, unscaled)

        assertEquals(2.0f, normalized.width / normalized.height, 1e-4f)
        assertEquals(deformed.center.x, normalized.center.x, 1e-3f)
        assertEquals(deformed.center.y, normalized.center.y, 1e-3f)

        // 正常等比底页缩放（如 0.92x）保持原样不额外改动
        val uniformScaled = Rect(left = 100f, top = 300f, right = 100f + 480f * 0.92f, bottom = 300f + 240f * 0.92f)
        assertEquals(uniformScaled, normalizeCallerCaptureBounds(uniformScaled, unscaled))
    }

    @Test
    fun boundaryVelocityDampingProtectsEndpointsAndPreservesMidFlightInertia() {
        // 中段打断保持完整物理惯性
        assertEquals(-5f, dampOpposingVelocityNearBoundary(value = 0.5f, target = 1f, velocity = -5f), 1e-4f)
        assertEquals(5f, dampOpposingVelocityNearBoundary(value = 0.5f, target = 0f, velocity = 5f), 1e-4f)
        // 贴近 0 重开时负向速度衰减，防冲穿负数压扁卡片
        assertEquals(-1f, dampOpposingVelocityNearBoundary(value = 0.03f, target = 1f, velocity = -5f, zone = 0.15f), 1e-4f)
        assertEquals(0f, dampOpposingVelocityNearBoundary(value = 0f, target = 1f, velocity = -5f, zone = 0.15f), 1e-4f)
        // 贴近 1 返回时正向速度衰减
        assertEquals(1f, dampOpposingVelocityNearBoundary(value = 0.97f, target = 0f, velocity = 5f, zone = 0.15f), 1e-4f)
        assertEquals(0f, dampOpposingVelocityNearBoundary(value = 1f, target = 0f, velocity = 5f, zone = 0.15f), 1e-4f)
    }

    @Test
    fun repeatedTenRoundInterruptCycleRemainsBoundedAndContinuous() {
        val pageSize = Size(1080f, 2400f)
        val cardBounds = Rect(left = 540f, top = 800f, right = 1020f, bottom = 1040f)
        val geometry = NavigationCallerGeometry(cardBounds, cardBounds.size)

        repeat(10) { round ->
            val pClose = 0.02f + (round % 5) * 0.18f
            val sClose = (pClose + 0.03f).coerceAtMost(1f)
            val cClose = (pClose + 0.02f).coerceAtMost(1f)
            val livePos = Offset(cardBounds.left + (round - 5) * 4f, cardBounds.top + (round % 3) * 12f)

            val beforeReturn = geometry.revealRect(pageSize, pClose, sClose, cClose, livePos)
            geometry.beginReturn(pClose, sClose, cClose, pageSize, livePos, cardBounds.size)
            val afterReturn = geometry.revealRect(pageSize, pClose, sClose, cClose, livePos)
            assertEquals(beforeReturn.left, afterReturn.left, 1e-2f)
            assertEquals(beforeReturn.top, afterReturn.top, 1e-2f)
            assertEquals(beforeReturn.right, afterReturn.right, 1e-2f)
            assertEquals(beforeReturn.bottom, afterReturn.bottom, 1e-2f)

            val pMid = (pClose * 0.5f).coerceAtLeast(0.01f)
            val midRect = geometry.revealRect(pageSize, pMid, pMid, pMid, livePos)
            assertTrue(midRect.width.isFinite() && midRect.width in 100f..pageSize.width * 1.2f)
            assertTrue(midRect.height.isFinite() && midRect.height in 100f..pageSize.height * 1.2f)

            geometry.resumeOpen(pMid, pMid, pMid, pageSize, livePos, cardBounds.size, presentation = null)
            val afterReopen = geometry.revealRect(pageSize, pMid, pMid, pMid, livePos)
            assertEquals(midRect.left, afterReopen.left, 1e-2f)
            assertEquals(midRect.top, afterReopen.top, 1e-2f)
            assertEquals(midRect.right, afterReopen.right, 1e-2f)
            assertEquals(midRect.bottom, afterReopen.bottom, 1e-2f)
        }

        val finalFull = geometry.revealRect(pageSize, 1f, 1f, 1f, cardBounds.topLeft)
        assertEquals(0f, finalFull.left, 1e-2f)
        assertEquals(0f, finalFull.top, 1e-2f)
        assertEquals(pageSize.width, finalFull.width, 1e-2f)
        assertEquals(pageSize.height, finalFull.height, 1e-2f)
    }

    @Test
    fun beginReturnFromScaledUnderlayConvergesToFullUnscaledCardEvenWithoutFollow() {
        val pageSize = Size(1080f, 2400f)
        val restingCard = Rect(left = 60f, top = 480f, right = 510f, bottom = 930f) // 450 x 450 (1.0x)
        // 底页处于 0.92x 缩小态时的视觉位置（向屏幕中心偏移且尺寸缩小 8%）
        val scaledOrigin = Offset(98.4f, 537.6f)
        val geometry = NavigationCallerGeometry(restingCard, restingCard.size)

        // 传入 1.0x unscaledSize（模拟 NavigationCallerSnapshot.liveUnscaledSize()）
        geometry.beginReturn(
            progress = 1f,
            scaleProgress = 1f,
            clipProgress = 1f,
            pageSize = pageSize,
            livePosition = scaledOrigin,
            liveTargetSize = restingCard.size,
        )

        // 底页回弹到 1.0x 后，即便尚未切入 followCaller，progress=0 仍精确落回 100% 原始尺寸与位置（无 8% 截断缝隙）
        val settled = geometry.revealRect(
            pageSize = pageSize,
            progress = 0f,
            scaleProgress = 0f,
            clipProgress = 0f,
            livePosition = restingCard.topLeft,
        )
        assertEquals(restingCard.left, settled.left, 1e-2f)
        assertEquals(restingCard.top, settled.top, 1e-2f)
        assertEquals(restingCard.right, settled.right, 1e-2f)
        assertEquals(restingCard.bottom, settled.bottom, 1e-2f)
    }

    @Test
    fun delayedFollowEnterAndParallelUnderlayShrinkStayContinuous() {
        val pageSize = Size(1080f, 2400f)
        val restingCard = Rect(left = 50f, top = 500f, right = 500f, bottom = 950f)
        val geometry = NavigationCallerGeometry(restingCard, restingCard.size)

        // 1) 在底页 0.92x 态发起返回；返回中途底页回弹到 0.98x，再因并行打开卡片 B 反向压回 0.92x
        val originAt92 = Offset(89.2f, 556f)
        geometry.beginReturn(1f, 1f, 1f, pageSize, originAt92, restingCard.size)
        assertTrue(geometry.isReturning)

        // 2) 接近落点（底页此时在 0.98x）切入 followCaller，验证切入瞬间四边严格 C0 连续
        val cardAt98 = Rect(left = 59.8f, top = 514f, right = 59.8f + 441f, bottom = 514f + 441f)
        val beforeFollow = geometry.revealRect(pageSize, 0.08f, 0.08f, 0.06f, cardAt98.topLeft)
        geometry.enterFollow(cardAt98, scaleProgress = 0.08f, clipProgress = 0.06f, pageSize = pageSize)
        assertTrue(geometry.isFollowing)
        val afterFollow = geometry.revealRect(pageSize, 0.08f, 0.08f, 0.06f, cardAt98.topLeft)
        assertEquals(beforeFollow.left, afterFollow.left, 1e-2f)
        assertEquals(beforeFollow.top, afterFollow.top, 1e-2f)
        assertEquals(beforeFollow.right, afterFollow.right, 1e-2f)
        assertEquals(beforeFollow.bottom, afterFollow.bottom, 1e-2f)

        // 3) 并行卡片 B 把底页反向压回 0.92x：利用矩阵变换计算 presentation，
        //    progress=0 时渲染框应精确落在底页 0.92x 位置的卡片 A 上，零漂移零错位
        val atZero = geometry.revealRect(pageSize, 0f, 0f, 0f, cardAt98.topLeft)
        assertEquals(cardAt98.left, atZero.left, 1e-2f)
        assertEquals(cardAt98.top, atZero.top, 1e-2f)
        assertEquals(cardAt98.width, atZero.width, 1e-2f)
        assertEquals(cardAt98.height, atZero.height, 1e-2f)

        val hostToCallerAt98 = Matrix().apply {
            translate(cardAt98.left, cardAt98.top)
            scale(0.98f, 0.98f)
            invert()
        }
        val callerToHostAt92 = Matrix().apply {
            translate(originAt92.x, originAt92.y)
            scale(0.92f, 0.92f)
        }
        val pres = navigationCallerPresentation(atZero.topLeft, hostToCallerAt98, callerToHostAt92)
        val finalRenderedW = atZero.width * pres.scaleX
        val finalRenderedH = atZero.height * pres.scaleY
        assertEquals(originAt92.x, pres.position.x, 0.5f)
        assertEquals(originAt92.y, pres.position.y, 0.5f)
        assertEquals(450f * 0.92f, finalRenderedW, 0.5f)
        assertEquals(450f * 0.92f, finalRenderedH, 0.5f)
    }

    @Test
    fun callerContentOffscreenOnlyActivatesDuringTranslucentRevealWindow() {
        assertTrue(shouldUseCallerContentOffscreen(isTransitioning = true, contentAlpha = 0f))
        assertTrue(shouldUseCallerContentOffscreen(isTransitioning = true, contentAlpha = 0.5f))
        assertTrue(shouldUseCallerContentOffscreen(isTransitioning = true, contentAlpha = 0.998f))
        // progress >= 0.3f 后 contentAlpha == 1f，不再分配第二张全屏离屏 FBO
        // 转场期（哪怕 alpha 已到 1f）仍保持 scale 之下的 1.0x 离屏纹理缓存，避免每帧分数缩放重光栅字形与封面
        assertTrue(shouldUseCallerContentOffscreen(isTransitioning = true, contentAlpha = 1f))
        // 转场落定且完全不透明后关闭离屏合成
        assertTrue(shouldUseCallerContentOffscreen(isTransitioning = false, contentAlpha = 0.5f))
        assertFalse(shouldUseCallerContentOffscreen(isTransitioning = false, contentAlpha = 1f))
    }

    @Test
    fun rectClipShapeEqualityAndOutlineClampNegativeSizes() {
        val a = CirroRectClipShape(420f, 960f)
        val b = CirroRectClipShape(420f, 960f)
        val c = CirroRectClipShape(421f, 960f)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)

        val outline = a.createOutline(Size(1080f, 2400f), LayoutDirection.Ltr, Density(3f))
        assertTrue(outline is Outline.Rectangle)
        assertEquals(Rect(0f, 0f, 420f, 960f), (outline as Outline.Rectangle).rect)

        val clamped = CirroRectClipShape(-12f, -5f, bleedPx = 3f).createOutline(
            Size(1080f, 2400f),
            LayoutDirection.Ltr,
            Density(3f),
        )
        assertEquals(Rect(0f, 0f, 0f, 0f), (clamped as Outline.Rectangle).rect)

        val withBleed = CirroRectClipShape(420f, 960f, bleedPx = 3f).createOutline(
            Size(1080f, 2400f),
            LayoutDirection.Ltr,
            Density(3f),
        )
        assertEquals(Rect(-3f, -3f, 423f, 963f), (withBleed as Outline.Rectangle).rect)
    }

    @Test
    fun keepAliveRootStaysHiddenDuringDeeperPageTransitions() {
        // Search(root) -> Artist(settled) -> Album(transitioning): active slots are Artist + Album
        val activeDeepTransition = setOf("artist", "album")
        assertTrue(isHiddenKeepAliveRootSlot(isRoot = true, slotId = "search", activeSlotIds = activeDeepTransition))
        assertFalse(isHiddenKeepAliveRootSlot(isRoot = false, slotId = "artist", activeSlotIds = activeDeepTransition))
        assertFalse(isHiddenKeepAliveRootSlot(isRoot = false, slotId = "album", activeSlotIds = activeDeepTransition))

        // Search(root) -> Artist(transitioning): Search is parent of transitioning slot, must draw
        val activeFromRoot = setOf("search", "artist")
        assertFalse(isHiddenKeepAliveRootSlot(isRoot = true, slotId = "search", activeSlotIds = activeFromRoot))

        // Search(root) settled as top
        assertFalse(isHiddenKeepAliveRootSlot(isRoot = true, slotId = "search", activeSlotIds = setOf("search")))
    }

    @Test
    fun callerUnderlayClipsDeviceCornersOnlyWhileScalingAndVisible() {
        // Underlay (e.g. Artist) scaling down for caller child (e.g. Album) -> must clip corners
        assertTrue(
            shouldClipCallerUnderlayCorners(
                isHiddenKeepAliveRoot = false,
                underlayReturnsToCaller = true,
                isSelfCallerAnimating = false,
                underlayDriverTransitioning = true,
                underlayDriverProgress = 0.4f,
            )
        )
        // Frame 0 of caller transition (isTransitioning=true, progress=0f) -> pre-clip seamlessly
        assertTrue(
            shouldClipCallerUnderlayCorners(
                isHiddenKeepAliveRoot = false,
                underlayReturnsToCaller = true,
                isSelfCallerAnimating = false,
                underlayDriverTransitioning = true,
                underlayDriverProgress = 0f,
            )
        )
        // Hidden keep-alive root must never clip/allocate offscreen
        assertFalse(
            shouldClipCallerUnderlayCorners(
                isHiddenKeepAliveRoot = true,
                underlayReturnsToCaller = true,
                isSelfCallerAnimating = false,
                underlayDriverTransitioning = true,
                underlayDriverProgress = 0.5f,
            )
        )
        // Non-caller transition or settled underlay -> disabled
        assertFalse(
            shouldClipCallerUnderlayCorners(
                isHiddenKeepAliveRoot = false,
                underlayReturnsToCaller = false,
                isSelfCallerAnimating = false,
                underlayDriverTransitioning = true,
                underlayDriverProgress = 0.5f,
            )
        )
        assertFalse(
            shouldClipCallerUnderlayCorners(
                isHiddenKeepAliveRoot = false,
                underlayReturnsToCaller = true,
                isSelfCallerAnimating = false,
                underlayDriverTransitioning = false,
                underlayDriverProgress = 0f,
            )
        )
        // Self still animating its own caller reveal -> inner caller clip handles corners
        assertFalse(
            shouldClipCallerUnderlayCorners(
                isHiddenKeepAliveRoot = false,
                underlayReturnsToCaller = true,
                isSelfCallerAnimating = true,
                underlayDriverTransitioning = true,
                underlayDriverProgress = 0.5f,
            )
        )
    }
}
