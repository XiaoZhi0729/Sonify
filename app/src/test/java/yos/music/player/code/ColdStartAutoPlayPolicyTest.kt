package yos.music.player.code

import android.media.AudioManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ColdStartAutoPlayPolicyTest {

    @Before
    fun setUp() {
        ColdStartAutoPlayCoordinator.resetForTest()
    }

    @After
    fun tearDown() {
        ColdStartAutoPlayCoordinator.resetForTest()
    }

    @Test
    fun `evaluateLaunchGate allows only fresh non-external non-onboarding launches`() {
        assertTrue(
            evaluateLaunchGate(
                isFreshActivityCreate = true,
                hasExternalAudioIntent = false,
                isOnboarding = false,
            )
        )
        assertFalse(
            evaluateLaunchGate(
                isFreshActivityCreate = false,
                hasExternalAudioIntent = false,
                isOnboarding = false,
            )
        )
        assertFalse(
            evaluateLaunchGate(
                isFreshActivityCreate = true,
                hasExternalAudioIntent = true,
                isOnboarding = false,
            )
        )
        assertFalse(
            evaluateLaunchGate(
                isFreshActivityCreate = true,
                hasExternalAudioIntent = false,
                isOnboarding = true,
            )
        )
    }

    @Test
    fun `evaluateResumeReadiness proceeds when all conditions are clean`() {
        val decision = evaluateResumeReadiness(
            enabled = true,
            isStillForeground = true,
            audioMode = AudioManager.MODE_NORMAL,
            isPlaying = false,
            playWhenReady = false,
            hasPlayedInSession = false,
            hasPendingExternalAudio = false,
            hasActiveListenTogetherRoom = false,
        )
        assertEquals(ColdStartAutoPlayDecision.Proceed, decision)
    }

    @Test
    fun `evaluateResumeReadiness skips when disabled or backgrounded`() {
        assertEquals(
            ColdStartAutoPlayDecision.Skip("disabled"),
            evaluateResumeReadiness(
                enabled = false,
                isStillForeground = true,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = false,
                playWhenReady = false,
                hasPlayedInSession = false,
                hasPendingExternalAudio = false,
                hasActiveListenTogetherRoom = false,
            )
        )
        assertEquals(
            ColdStartAutoPlayDecision.Skip("not_foreground"),
            evaluateResumeReadiness(
                enabled = true,
                isStillForeground = false,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = false,
                playWhenReady = false,
                hasPlayedInSession = false,
                hasPendingExternalAudio = false,
                hasActiveListenTogetherRoom = false,
            )
        )
    }

    @Test
    fun `evaluateResumeReadiness skips during phone call voip or ringtone`() {
        for (mode in listOf(
            AudioManager.MODE_IN_CALL,
            AudioManager.MODE_IN_COMMUNICATION,
            AudioManager.MODE_RINGTONE,
        )) {
            assertEquals(
                ColdStartAutoPlayDecision.Skip("audio_mode_$mode"),
                evaluateResumeReadiness(
                    enabled = true,
                    isStillForeground = true,
                    audioMode = mode,
                    isPlaying = false,
                    playWhenReady = false,
                    hasPlayedInSession = false,
                    hasPendingExternalAudio = false,
                    hasActiveListenTogetherRoom = false,
                )
            )
        }
    }

    @Test
    fun `evaluateResumeReadiness skips when playback already active or user acted in session`() {
        assertEquals(
            ColdStartAutoPlayDecision.Skip("already_active"),
            evaluateResumeReadiness(
                enabled = true,
                isStillForeground = true,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = true,
                playWhenReady = false,
                hasPlayedInSession = false,
                hasPendingExternalAudio = false,
                hasActiveListenTogetherRoom = false,
            )
        )
        assertEquals(
            ColdStartAutoPlayDecision.Skip("already_active"),
            evaluateResumeReadiness(
                enabled = true,
                isStillForeground = true,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = false,
                playWhenReady = true,
                hasPlayedInSession = false,
                hasPendingExternalAudio = false,
                hasActiveListenTogetherRoom = false,
            )
        )
        assertEquals(
            ColdStartAutoPlayDecision.Skip("already_active"),
            evaluateResumeReadiness(
                enabled = true,
                isStillForeground = true,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = false,
                playWhenReady = false,
                hasPlayedInSession = true,
                hasPendingExternalAudio = false,
                hasActiveListenTogetherRoom = false,
            )
        )
    }

    @Test
    fun `evaluateResumeReadiness skips on pending external audio or active listen together room`() {
        assertEquals(
            ColdStartAutoPlayDecision.Skip("pending_external_audio"),
            evaluateResumeReadiness(
                enabled = true,
                isStillForeground = true,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = false,
                playWhenReady = false,
                hasPlayedInSession = false,
                hasPendingExternalAudio = true,
                hasActiveListenTogetherRoom = false,
            )
        )
        assertEquals(
            ColdStartAutoPlayDecision.Skip("listen_together_active"),
            evaluateResumeReadiness(
                enabled = true,
                isStillForeground = true,
                audioMode = AudioManager.MODE_NORMAL,
                isPlaying = false,
                playWhenReady = false,
                hasPlayedInSession = false,
                hasPendingExternalAudio = false,
                hasActiveListenTogetherRoom = true,
            )
        )
    }

    @Test
    fun `process latch consumes only once per process`() {
        assertTrue(ColdStartAutoPlayCoordinator.tryConsumeProcessOnce())
        assertFalse(ColdStartAutoPlayCoordinator.tryConsumeProcessOnce())
        ColdStartAutoPlayCoordinator.resetForTest()
        assertTrue(ColdStartAutoPlayCoordinator.tryConsumeProcessOnce())
    }
}
