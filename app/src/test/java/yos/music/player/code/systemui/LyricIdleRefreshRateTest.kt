package yos.music.player.code.systemui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricIdleRefreshRateTest {

    @Test
    fun eligible_onlyWhenAllConditionsSatisfied() {
        assertTrue(
            isLyricIdle60HzEligible(
                enabled = true,
                playerExpanded = true,
                onLyricPage = true,
                shellTransitionActive = false,
                touchDown = false,
                windowFocused = true,
            )
        )
    }

    @Test
    fun eligible_falseWhenAnyGuardFails() {
        assertFalse(
            isLyricIdle60HzEligible(
                enabled = false,
                playerExpanded = true,
                onLyricPage = true,
                shellTransitionActive = false,
                touchDown = false,
                windowFocused = true,
            )
        )
        assertFalse(
            isLyricIdle60HzEligible(
                enabled = true,
                playerExpanded = false,
                onLyricPage = true,
                shellTransitionActive = false,
                touchDown = false,
                windowFocused = true,
            )
        )
        assertFalse(
            isLyricIdle60HzEligible(
                enabled = true,
                playerExpanded = true,
                onLyricPage = false,
                shellTransitionActive = false,
                touchDown = false,
                windowFocused = true,
            )
        )
        assertFalse(
            isLyricIdle60HzEligible(
                enabled = true,
                playerExpanded = true,
                onLyricPage = true,
                shellTransitionActive = true,
                touchDown = false,
                windowFocused = true,
            )
        )
        assertFalse(
            isLyricIdle60HzEligible(
                enabled = true,
                playerExpanded = true,
                onLyricPage = true,
                shellTransitionActive = false,
                touchDown = true,
                windowFocused = true,
            )
        )
        assertFalse(
            isLyricIdle60HzEligible(
                enabled = true,
                playerExpanded = true,
                onLyricPage = true,
                shellTransitionActive = false,
                touchDown = false,
                windowFocused = false,
            )
        )
    }

    @Test
    fun resolveRequest_returnsNullWhenDisplayOnlySupports60Hz() {
        val current60 = DisplayModeSnapshot(
            modeId = 1,
            physicalWidth = 1080,
            physicalHeight = 2400,
            refreshRate = 60.0f,
            alternativeRefreshRates = floatArrayOf(),
        )
        assertNull(resolveIdle60HzWindowRequest(current60, listOf(current60)))
    }

    @Test
    fun resolveRequest_stillLocks60HzWhenHighRefreshPanelTemporarilyAt60Hz() {
        val current60 = DisplayModeSnapshot(
            modeId = 3,
            physicalWidth = 1280,
            physicalHeight = 2772,
            refreshRate = 60.000004f,
            alternativeRefreshRates = floatArrayOf(90.0f, 120.00001f),
        )
        val mode90 = DisplayModeSnapshot(
            modeId = 2,
            physicalWidth = 1280,
            physicalHeight = 2772,
            refreshRate = 90.0f,
            alternativeRefreshRates = floatArrayOf(60.000004f, 120.00001f),
        )
        val request = resolveIdle60HzWindowRequest(current60, listOf(mode90, current60))
        assertNotNull(request)
        assertEquals(3, request!!.preferredDisplayModeId)
        assertEquals(60.000004f, request.preferredRefreshRate, 0.001f)
    }

    @Test
    fun resolveRequest_picksSameResolutionSeamless60HzMode() {
        val current120 = DisplayModeSnapshot(
            modeId = 2,
            physicalWidth = 1220,
            physicalHeight = 2712,
            refreshRate = 120.0f,
            alternativeRefreshRates = floatArrayOf(60.0f, 90.0f),
        )
        val sameRes60 = DisplayModeSnapshot(
            modeId = 1,
            physicalWidth = 1220,
            physicalHeight = 2712,
            refreshRate = 60.0f,
        )
        val diffRes60 = DisplayModeSnapshot(
            modeId = 9,
            physicalWidth = 1080,
            physicalHeight = 2400,
            refreshRate = 60.0f,
        )

        val request = resolveIdle60HzWindowRequest(
            currentMode = current120,
            supportedModes = listOf(diffRes60, current120, sameRes60),
        )
        assertNotNull(request)
        assertEquals(1, request!!.preferredDisplayModeId)
        assertEquals(60.0f, request.preferredRefreshRate, 0.001f)
    }

    @Test
    fun resolveRequest_ignoresDifferentResolution60HzModeAndFallsBackToRefreshRateVote() {
        val current120 = DisplayModeSnapshot(
            modeId = 2,
            physicalWidth = 1440,
            physicalHeight = 3200,
            refreshRate = 120.0f,
            alternativeRefreshRates = floatArrayOf(60.0f),
        )
        val diffRes60 = DisplayModeSnapshot(
            modeId = 5,
            physicalWidth = 1080,
            physicalHeight = 2400,
            refreshRate = 60.0f,
        )

        val request = resolveIdle60HzWindowRequest(
            currentMode = current120,
            supportedModes = listOf(current120, diffRes60),
        )
        assertNotNull(request)
        assertEquals(0, request!!.preferredDisplayModeId)
        assertEquals(60.0f, request.preferredRefreshRate, 0.001f)
    }

    @Test
    fun resolveRequest_avoidsNonSeamlessModeSwitchAndUsesPreferredRefreshRateOnly() {
        val current120 = DisplayModeSnapshot(
            modeId = 2,
            physicalWidth = 1080,
            physicalHeight = 2400,
            refreshRate = 120.0f,
            alternativeRefreshRates = floatArrayOf(), // 60Hz 不在无缝切换列表里
        )
        val sameRes60 = DisplayModeSnapshot(
            modeId = 1,
            physicalWidth = 1080,
            physicalHeight = 2400,
            refreshRate = 60.0f,
        )

        val request = resolveIdle60HzWindowRequest(
            currentMode = current120,
            supportedModes = listOf(current120, sameRes60),
        )
        assertNotNull(request)
        assertEquals(0, request!!.preferredDisplayModeId)
        assertEquals(60.0f, request.preferredRefreshRate, 0.001f)
    }

    @Test
    fun resolveRequest_ltpoSingleModeFallsBackToPreferredRefreshRate() {
        val current120 = DisplayModeSnapshot(
            modeId = 1,
            physicalWidth = 1200,
            physicalHeight = 2670,
            refreshRate = 120.0f,
            alternativeRefreshRates = floatArrayOf(),
        )

        val request = resolveIdle60HzWindowRequest(
            currentMode = current120,
            supportedModes = listOf(current120),
        )
        assertNotNull(request)
        assertEquals(0, request!!.preferredDisplayModeId)
        assertEquals(60.0f, request.preferredRefreshRate, 0.001f)
    }
}
