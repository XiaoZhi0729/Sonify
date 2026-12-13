package yos.music.player.code.utils.player

/**
 * Pure volume policy for Sonify's optional in-app software volume mode.
 *
 * Keeps math, sanitization, and perceptual curve mapping free of Android framework
 * dependencies so unit tests can verify every edge case directly.
 */
object AppVolumePolicy {
    const val DEFAULT_SLIDER_VOLUME: Float = 1.0f

    /**
     * Clamps a slider fraction into [0f, 1f], guarding against NaN / Infinity.
     */
    fun sanitizeSliderVolume(
        value: Float,
        fallback: Float = DEFAULT_SLIDER_VOLUME,
    ): Float = if (value.isFinite()) value.coerceIn(0f, 1f) else fallback.coerceIn(0f, 1f)

    /**
     * Maps normalized slider position [0f, 1f] to ExoPlayer linear PCM gain [0f, 1f]
     * using a quadratic perceptual curve (x²):
     * - 0.0 -> 0.0 (true mute)
     * - 0.5 -> 0.25 (-12 dB, natural perceptual midpoint)
     * - 1.0 -> 1.0 (0 dB, bit-exact unity gain)
     */
    fun sliderToGain(sliderFraction: Float): Float {
        val clamped = sanitizeSliderVolume(sliderFraction, fallback = 0f)
        return (clamped * clamped).coerceIn(0f, 1f)
    }

    /**
     * Returns the effective master gain applied to players:
     * - When in-app software volume is OFF, always returns 1.0f (unity gain).
     * - When ON, returns the perceptual gain for [sliderFraction].
     */
    fun effectiveMasterGain(
        useAppSoftwareVolume: Boolean,
        sliderFraction: Float,
    ): Float = if (!useAppSoftwareVolume) 1.0f else sliderToGain(sliderFraction)

    /**
     * Multiplies a normalized transition/fade envelope [0f, 1f] by [masterGain] [0f, 1f],
     * guaranteeing a finite result in [0f, 1f].
     */
    fun scaleVolume(
        normalizedEnvelope: Float,
        masterGain: Float,
    ): Float {
        val env = if (normalizedEnvelope.isFinite()) normalizedEnvelope.coerceIn(0f, 1f) else 0f
        val gain = if (masterGain.isFinite()) masterGain.coerceIn(0f, 1f) else 1f
        return (env * gain).coerceIn(0f, 1f)
    }
}
