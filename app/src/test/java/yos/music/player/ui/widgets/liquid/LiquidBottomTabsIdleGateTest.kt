package yos.music.player.ui.widgets.liquid

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidBottomTabsIdleGateTest {

    private fun check(
        solidCapsule: Boolean = false,
        containerGlassEnabled: Boolean = true,
        hiddenProducerEnabled: Boolean = true,
        tabGlassEnabled: Boolean = true,
        isPressed: Boolean = false,
        pressProgress: Float = 0f,
        velocity: Float = 0f,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        animatedValue: Float = 0f,
        currentIndex: Int = 0,
        selectedIndex: Int = 0,
        panelOffset: Float = 0f,
    ): Boolean = shouldActivateBottomTabGlassIndicator(
        solidCapsule = solidCapsule,
        containerGlassEnabled = containerGlassEnabled,
        hiddenProducerEnabled = hiddenProducerEnabled,
        tabGlassEnabled = tabGlassEnabled,
        isPressed = isPressed,
        pressProgress = pressProgress,
        velocity = velocity,
        scaleX = scaleX,
        scaleY = scaleY,
        animatedValue = animatedValue,
        currentIndex = currentIndex,
        selectedIndex = selectedIndex,
        panelOffset = panelOffset,
    )

    @Test
    fun settledLiquidGlassStaysInactiveToAvoidDuplicateGlassPass() {
        assertFalse(check(animatedValue = 0f, currentIndex = 0, selectedIndex = 0))
        assertFalse(check(animatedValue = 2f, currentIndex = 2, selectedIndex = 2))
    }

    @Test
    fun pressOrDragOrTabSwitchImmediatelyActivatesGlassIndicator() {
        // Touch-down frame 0 (even before pressProgress ticks)
        assertTrue(check(isPressed = true))
        // Pressing / releasing progress
        assertTrue(check(pressProgress = 0.05f))
        // Dragging velocity
        assertTrue(check(velocity = 0.5f))
        // Spring scaling still settling
        assertTrue(check(scaleX = 1.05f))
        assertTrue(check(scaleY = 0.96f))
        // Programmatic tab switch on frame 0 (selectedIndex changed before animatedValue moved)
        assertTrue(check(animatedValue = 0f, currentIndex = 0, selectedIndex = 2))
        // Mid-slide toward new currentIndex
        assertTrue(check(animatedValue = 1.3f, currentIndex = 2, selectedIndex = 2))
        // Rubber-band edge panel offset
        assertTrue(check(panelOffset = 2f))
    }

    @Test
    fun solidCapsuleStaysInactiveAndDebugProbesKeepOriginalPath() {
        assertFalse(check(solidCapsule = true, isPressed = true, pressProgress = 1f))
        assertTrue(check(containerGlassEnabled = false))
        assertTrue(check(hiddenProducerEnabled = false))
        assertTrue(check(tabGlassEnabled = false))
    }

    @Test
    fun liquidControlGlassActivatesOnPressOrProgressOnly() {
        assertFalse(isLiquidControlGlassActive(isPressed = false, pressProgress = 0f))
        assertFalse(isLiquidControlGlassActive(isPressed = false, pressProgress = 0.001f))
        assertTrue(isLiquidControlGlassActive(isPressed = true, pressProgress = 0f))
        assertTrue(isLiquidControlGlassActive(isPressed = false, pressProgress = 0.01f))
        assertTrue(isLiquidControlGlassActive(isPressed = true, pressProgress = 1f))
    }
}
