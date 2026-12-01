package yos.music.player.ui.widgets.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 封面交互动效活跃窗口（[isCoverArtworkEffectActive]）的边界验证。
 *
 * 重点钉死两类真机踩过的坑：
 * 1. 松手欠阻尼弹簧会冲过头进入负数（如 -0.16f），必须用绝对值判活跃，否则提前切层会截断回弹；
 * 2. 描边高光与 800ms 涟漪必须在按压/倾角归零后继续保持活跃，防止飞行途中高光与亮环被中途掐灭。
 */
class CoverArtworkEffectStateTest {

    @Test
    fun `all idle returns false`() {
        assertFalse(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `pressed with zero animatables returns true`() {
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = true,
                press = 0f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `positive press above deadzone returns true`() {
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0.01f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `negative spring overshoot returns true`() {
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = false,
                press = -0.16f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `press within deadzone returns false`() {
        assertFalse(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0.0004f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
        assertFalse(
            isCoverArtworkEffectActive(
                pressed = false,
                press = -0.0004f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `nonzero tilt returns true`() {
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0f,
                tiltX = -1.5f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = false
            )
        )
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0f,
                tiltX = 0f,
                tiltY = 2.0f,
                glow = 0f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `active glow above threshold returns true and below returns false`() {
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0.05f,
                hasRipples = false
            )
        )
        assertFalse(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0.002f,
                hasRipples = false
            )
        )
    }

    @Test
    fun `active ripples returns true even when press tilt and glow are zero`() {
        assertTrue(
            isCoverArtworkEffectActive(
                pressed = false,
                press = 0f,
                tiltX = 0f,
                tiltY = 0f,
                glow = 0f,
                hasRipples = true
            )
        )
    }

    @Test
    fun `rim scale keeps full width at 1x and prevents hairline collapse on small cover`() {
        assertEquals(1f, coverArtworkRimScale(1f), 1e-6f)
        assertTrue(coverArtworkRimScale(0.19f) > 0.65f)
        assertEquals(0.6f, coverArtworkRimScale(-0.5f), 1e-6f)
        assertEquals(1f, coverArtworkRimScale(1.5f), 1e-6f)
    }
}
