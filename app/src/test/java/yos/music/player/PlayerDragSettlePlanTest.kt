package yos.music.player

import org.junit.Assert.*
import org.junit.Test

/**
 * 播放器外壳拖拽松手落位决策（MainActivity.resolvePlayerDragSettlePlan）。
 *
 * 重点回归场景：小窗模式下从展开态向下拖出窗口外，dragOffsetY 被钳制到 0，
 * 但拖拽全程未修改底层 offsetY（仍停在 anchor）。此时绝不能走空转短路，
 * 否则松手把 dragActive 置 false 会瞬间回读旧 offsetY，导致播放页闪现回来。
 */
class PlayerDragSettlePlanTest {
    private val anchor = 700f
    private val velocityThreshold = 900f

    @Test fun expandedDraggedAllTheWayToCollapsedDoesNotShortCircuit() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = 0f,
            currentOffsetPx = anchor,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = 0f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(0f, plan.targetProgress, 0.001f)
        assertFalse("offsetY 仍停在展开端，绝不能空转短路", plan.shortCircuitIdle)
        assertTrue("拖拽终点已贴死在收起端，无需再跑弹簧动画", plan.skipSpringAnimation)
    }

    @Test fun collapsedDraggedAllTheWayToExpandedDoesNotShortCircuit() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = anchor,
            currentOffsetPx = 0f,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = 0f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(1f, plan.targetProgress, 0.001f)
        assertFalse("offsetY 仍停在收起端，绝不能空转短路", plan.shortCircuitIdle)
        assertTrue("拖拽终点已贴死在展开端，无需再跑弹簧动画", plan.skipSpringAnimation)
    }

    @Test fun interruptedMidAnimationDraggedToEndpointDoesNotShortCircuit() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = 0f,
            currentOffsetPx = anchor * 0.5f,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = -1200f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(0f, plan.targetProgress, 0.001f)
        assertFalse(plan.shortCircuitIdle)
        assertTrue(plan.skipSpringAnimation)
    }

    @Test fun idlePullAtCollapsedStillShortCircuits() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = 0f,
            currentOffsetPx = 0f,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = -200f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(0f, plan.targetProgress, 0.001f)
        assertTrue("起终点都在收起端，应继续空转短路避免材质闪烁", plan.shortCircuitIdle)
        assertTrue(plan.skipSpringAnimation)
    }

    @Test fun idlePullAtExpandedStillShortCircuitsWhenAnchorMatches() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = anchor,
            currentOffsetPx = anchor,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = 200f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(1f, plan.targetProgress, 0.001f)
        assertTrue("起终点都在展开端且锚点一致，应空转短路", plan.shortCircuitIdle)
        assertTrue(plan.skipSpringAnimation)
    }

    @Test fun expandedEndpointWithDriftedAnchorDoesNotShortCircuit() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = anchor,
            currentOffsetPx = anchor - 40f,
            anchorPx = anchor,
            committedAnchorPx = anchor - 40f,
            releaseVelocity = 0f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(1f, plan.targetProgress, 0.001f)
        assertFalse("锚点发生漂移时必须同步 offsetY 与快照锚点", plan.shortCircuitIdle)
        assertTrue(plan.skipSpringAnimation)
    }

    @Test fun inWindowPartialDragDownAnimatesToCollapsed() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = 80f,
            currentOffsetPx = anchor,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = -100f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(0f, plan.targetProgress, 0.001f)
        assertFalse(plan.shortCircuitIdle)
        assertFalse("尚未贴死在 0，需要跑收起弹簧动画", plan.skipSpringAnimation)
    }

    @Test fun upwardFlingFromCollapsedEndpointExpandsWithSpring() {
        val plan = resolvePlayerDragSettlePlan(
            finalOffsetPx = 0f,
            currentOffsetPx = 0f,
            anchorPx = anchor,
            committedAnchorPx = anchor,
            releaseVelocity = velocityThreshold + 300f,
            velocityThreshold = velocityThreshold,
        )
        assertEquals(1f, plan.targetProgress, 0.001f)
        assertFalse(plan.shortCircuitIdle)
        assertFalse(plan.skipSpringAnimation)
    }
}
