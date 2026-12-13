package yos.music.player.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import kotlinx.coroutines.delay
import yos.music.player.ui.widgets.audiooutput.LocalAudioOutputPopupHost

internal const val PlayerControlAutoHideDelayMs = 2_500L

internal enum class PlayerControlAutoHideAction {
    NoOp,
    ShowAndClearManualHide,
    ShowIfNotManuallyHidden,
    ScheduleHide,
}

/**
 * Pure decision function for [PlayerControlAutoHide], extracted for deterministic JVM testing.
 *
 * Rules (ported from Kasumi and extended with Sonify's BottomHeader / audio-output guards):
 * - Hidden player: never mutate state or start timers.
 * - Landscape / keepVisible (tablet landscape or BottomHeader lyric layout) / non-lyric page:
 *   always reveal and clear manual hide flag.
 * - Paused on lyric page: reveal an idle-hidden panel, but respect an explicit manual lyric drag.
 * - Playing on lyric page: schedule 2.5s auto-hide only when visible and not busy/interacting.
 */
internal fun resolvePlayerControlAutoHideAction(
    visible: Boolean,
    lyricsPage: Boolean,
    playing: Boolean,
    landscape: Boolean,
    interacting: Boolean,
    playerVisible: Boolean,
    keepVisible: Boolean,
    manuallyHidden: Boolean,
    audioOutputExpanded: Boolean = false,
): PlayerControlAutoHideAction {
    if (!playerVisible) return PlayerControlAutoHideAction.NoOp
    if (landscape || keepVisible || !lyricsPage) {
        return PlayerControlAutoHideAction.ShowAndClearManualHide
    }
    if (!playing) {
        return if (!manuallyHidden) {
            PlayerControlAutoHideAction.ShowIfNotManuallyHidden
        } else {
            PlayerControlAutoHideAction.NoOp
        }
    }
    if (!visible || interacting || audioOutputExpanded) {
        return PlayerControlAutoHideAction.NoOp
    }
    return PlayerControlAutoHideAction.ScheduleHide
}

/**
 * Isolated auto-hide driver for portrait lyric controls.
 *
 * Keeps reads of [playing], [interacting], [lastInteractionMs], and
 * [LocalAudioOutputPopupHost.current.expanded] strictly inside its own RecomposeScope so
 * timer resets and popup state transitions never recompose the outer `NowPlaying` tree.
 */
@Composable
internal fun PlayerControlAutoHide(
    visible: MutableState<Boolean>,
    lyricsPage: Boolean,
    playing: () -> Boolean,
    landscape: Boolean,
    interacting: () -> Boolean,
    lastInteractionMs: () -> Long,
    playerVisible: Boolean = true,
    keepVisible: Boolean = false,
    manualLyricsHidden: MutableState<Boolean>? = null,
) {
    val isVisible = visible.value
    val isPlaying = playing()
    val isInteracting = interacting()
    val interactionTimestamp = lastInteractionMs()
    val manuallyHidden = manualLyricsHidden?.value == true
    val audioOutputExpanded = LocalAudioOutputPopupHost.current?.expanded == true

    LaunchedEffect(
        isVisible,
        lyricsPage,
        isPlaying,
        landscape,
        isInteracting,
        interactionTimestamp,
        playerVisible,
        keepVisible,
        manuallyHidden,
        audioOutputExpanded,
    ) {
        if (!playerVisible) return@LaunchedEffect
        if (isVisible && manualLyricsHidden?.value == true) {
            manualLyricsHidden.value = false
        }
        when (
            resolvePlayerControlAutoHideAction(
                visible = isVisible,
                lyricsPage = lyricsPage,
                playing = isPlaying,
                landscape = landscape,
                interacting = isInteracting,
                playerVisible = playerVisible,
                keepVisible = keepVisible,
                manuallyHidden = manuallyHidden,
                audioOutputExpanded = audioOutputExpanded,
            )
        ) {
            PlayerControlAutoHideAction.NoOp -> Unit
            PlayerControlAutoHideAction.ShowAndClearManualHide -> {
                if (manualLyricsHidden?.value == true) manualLyricsHidden.value = false
                if (!visible.value) visible.value = true
            }
            PlayerControlAutoHideAction.ShowIfNotManuallyHidden -> {
                if (manualLyricsHidden?.value != true && !visible.value) {
                    visible.value = true
                }
            }
            PlayerControlAutoHideAction.ScheduleHide -> {
                delay(PlayerControlAutoHideDelayMs)
                visible.value = false
            }
        }
    }
}
