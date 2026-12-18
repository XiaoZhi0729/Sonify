package yos.music.player.ui.widgets.audiooutput

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import yos.music.player.R
import yos.music.player.code.usb.UsbExclusiveState
import yos.music.player.code.usb.UsbExclusiveStatus
import yos.music.player.code.usb.UsbPcmFormat

@Composable
fun usbExclusiveStatusText(state: UsbExclusiveState): String = stringResource(when (state.status) {
    UsbExclusiveStatus.OFF -> R.string.usb_status_off
    UsbExclusiveStatus.WAITING_DEVICE -> R.string.usb_status_waiting
    UsbExclusiveStatus.PERMISSION_REQUIRED -> R.string.usb_status_permission
    UsbExclusiveStatus.REQUESTING_PERMISSION -> R.string.usb_status_requesting
    UsbExclusiveStatus.CONNECTING -> R.string.usb_status_connecting
    UsbExclusiveStatus.READY -> R.string.usb_status_ready
    UsbExclusiveStatus.PLAYING -> R.string.usb_status_playing
    UsbExclusiveStatus.PAUSED -> R.string.usb_status_paused
    UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION -> R.string.usb_status_confirm_volume
    UsbExclusiveStatus.UNSUPPORTED -> R.string.usb_status_unsupported
    UsbExclusiveStatus.ERROR -> R.string.usb_status_error
})

@Composable
fun usbPcmFormatText(format: UsbPcmFormat?): String = if (format == null) {
    stringResource(R.string.usb_format_unknown)
} else {
    stringResource(R.string.usb_pcm_format, format.sampleRate, format.validBits, format.channels)
}

@Composable
fun usbExclusiveErrorText(state: UsbExclusiveState): String? = state.errorCode?.let { code ->
    when {
        code == "USB_PERMISSION_DENIED" -> stringResource(R.string.usb_permission_denied)
        code == "USB_PERMISSION_TIMEOUT" -> stringResource(R.string.usb_permission_timeout)
        code == "USB_DEVICE_DETACHED" -> stringResource(R.string.usb_device_disconnected)
        code == "USB_DEVICE_REQUIRED" -> stringResource(R.string.usb_no_device_hint)
        code.startsWith("USB_UNSUPPORTED") -> stringResource(R.string.usb_unsupported_detail)
        code == "USB_FIXED_VOLUME_CONFIRMATION" -> null
        else -> stringResource(R.string.usb_playback_blocked)
    }
}
