package yos.music.player.code.utils.player

import android.os.Handler
import android.os.Looper
import androidx.media3.exoplayer.ExoPlayer
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.code.usb.UsbExclusiveController

/**
 * Coordinates Sonify's optional in-app software volume across the audio service,
 * FadeExo, CrossfadeExo, and reactive UI controls (NowPlaying, MV, AudioOutputPanel).
 */
object AppVolumeController {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var audioPlayerProvider: (() -> ExoPlayer?)? = null

    fun currentSliderVolume(): Float =
        if (UsbExclusiveController.enabled) UsbExclusiveController.state.value.softwareVolume
        else AppVolumePolicy.sanitizeSliderVolume(SettingsLibrary.AppSoftwareVolume)

    fun currentMasterGain(): Float =
        if (UsbExclusiveController.enabled) 1f else AppVolumePolicy.effectiveMasterGain(
            useAppSoftwareVolume = SettingsLibrary.UseAppSoftwareVolume,
            sliderFraction = SettingsLibrary.AppSoftwareVolume,
        )

    fun attachAudioPlayerProvider(provider: () -> ExoPlayer?) {
        audioPlayerProvider = provider
        applyToAudioEngine()
    }

    fun detachAudioPlayerProvider() {
        audioPlayerProvider = null
    }

    fun setUseAppSoftwareVolume(enabled: Boolean) {
        if (SettingsLibrary.UseAppSoftwareVolume != enabled) {
            SettingsLibrary.UseAppSoftwareVolume = enabled
        }
        applyToAudioEngine()
    }

    fun setSliderVolume(sliderFraction: Float) {
        if (UsbExclusiveController.enabled) {
            UsbExclusiveController.setUsbAttenuation(sliderFraction)
            return
        }
        val clamped = AppVolumePolicy.sanitizeSliderVolume(sliderFraction, fallback = 0f)
        if (SettingsLibrary.AppSoftwareVolume != clamped) {
            SettingsLibrary.AppSoftwareVolume = clamped
        }
        if (SettingsLibrary.UseAppSoftwareVolume) {
            applyToAudioEngine()
        }
    }

    /**
     * Re-applies master gain (1.0f after defaults reset) to active players.
     */
    fun syncPlayersAfterReset() {
        applyToAudioEngine()
    }

    private fun applyToAudioEngine() {
        val task = Runnable {
            if (CrossfadeExo.isTransitionVolumeActive()) {
                CrossfadeExo.reapplyMasterGain()
                return@Runnable
            }
            val player = audioPlayerProvider?.invoke() ?: return@Runnable
            FadeExo.reapplyMasterGain(player)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run()
        } else {
            mainHandler.post(task)
        }
    }
}
