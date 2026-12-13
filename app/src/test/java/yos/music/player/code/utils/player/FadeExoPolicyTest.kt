package yos.music.player.code.utils.player

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FadeExoPolicyTest {

    @Test
    fun fadePlay_onlyReportsPlayingWhenReady() {
        assertTrue(FadeExo.shouldReportPlayingForFadePlay(Player.STATE_READY))
        assertFalse(FadeExo.shouldReportPlayingForFadePlay(Player.STATE_BUFFERING))
        assertFalse(FadeExo.shouldReportPlayingForFadePlay(Player.STATE_IDLE))
        assertFalse(FadeExo.shouldReportPlayingForFadePlay(Player.STATE_ENDED))
    }

    @Test
    fun engineSync_neverReportsPlayingDuringBufferingOrIdle() {
        assertTrue(FadeExo.shouldReportPlayingFromEngine(isPlayingNow = true, playbackState = Player.STATE_READY))
        assertFalse(FadeExo.shouldReportPlayingFromEngine(isPlayingNow = false, playbackState = Player.STATE_READY))
        assertFalse(FadeExo.shouldReportPlayingFromEngine(isPlayingNow = true, playbackState = Player.STATE_BUFFERING))
        assertFalse(FadeExo.shouldReportPlayingFromEngine(isPlayingNow = false, playbackState = Player.STATE_BUFFERING))
        assertFalse(FadeExo.shouldReportPlayingFromEngine(isPlayingNow = true, playbackState = Player.STATE_IDLE))
        assertFalse(FadeExo.shouldReportPlayingFromEngine(isPlayingNow = true, playbackState = Player.STATE_ENDED))
    }

    @Test
    fun engineSync_onlyDefersToFadeAnimatorWhileReady() {
        assertTrue(FadeExo.shouldDeferEngineSyncToFade(animatorRunning = true, playbackState = Player.STATE_READY))
        assertFalse(FadeExo.shouldDeferEngineSyncToFade(animatorRunning = false, playbackState = Player.STATE_READY))
        // 淡入 200ms 窗口内若进入缓冲/空闲/结束，不得被动画吞掉
        assertFalse(FadeExo.shouldDeferEngineSyncToFade(animatorRunning = true, playbackState = Player.STATE_BUFFERING))
        assertFalse(FadeExo.shouldDeferEngineSyncToFade(animatorRunning = true, playbackState = Player.STATE_IDLE))
        assertFalse(FadeExo.shouldDeferEngineSyncToFade(animatorRunning = true, playbackState = Player.STATE_ENDED))
    }

    @Test
    fun fadePlay_preparesOnlyWhenIdleWithNonEmptyQueue() {
        assertTrue(FadeExo.shouldPrepareBeforePlay(Player.STATE_IDLE, mediaItemCount = 1))
        assertTrue(FadeExo.shouldPrepareBeforePlay(Player.STATE_IDLE, mediaItemCount = 20))
        assertFalse(FadeExo.shouldPrepareBeforePlay(Player.STATE_IDLE, mediaItemCount = 0))
        assertFalse(FadeExo.shouldPrepareBeforePlay(Player.STATE_BUFFERING, mediaItemCount = 1))
        assertFalse(FadeExo.shouldPrepareBeforePlay(Player.STATE_READY, mediaItemCount = 1))
        assertFalse(FadeExo.shouldPrepareBeforePlay(Player.STATE_ENDED, mediaItemCount = 1))
    }
}
