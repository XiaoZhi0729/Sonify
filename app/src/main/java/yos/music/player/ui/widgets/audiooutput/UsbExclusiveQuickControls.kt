package yos.music.player.ui.widgets.audiooutput

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import yos.music.player.R
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.ui.pages.settings.audio.UsbFixedVolumeConfirmation
import yos.music.player.ui.widgets.liquid.YosSwitch
import yos.music.player.ui.widgets.liquid.YosSlider
import androidx.compose.material3.Text

@Composable
internal fun UsbExclusiveQuickControls(contentColor: Color, secondaryColor: Color) {
    val context = LocalContext.current
    val state by UsbExclusiveController.state.collectAsState()
    LaunchedEffect(context) { UsbExclusiveController.init(context) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.usb_exclusive_title), color = contentColor, fontSize = 15.sp)
                Text(usbExclusiveStatusText(state), color = secondaryColor, fontSize = 12.sp)
            }
            YosSwitch(
                checked = state.enabled,
                onCheckedChange = { UsbExclusiveController.setEnabled(it) },
                checkedState = { state.enabled },
                switchHeight = 25.dp,
            )
        }
        if (state.enabled) {
            Text(
                text = state.deviceName ?: stringResource(R.string.usb_no_device),
                color = contentColor, fontSize = 14.sp,
            )
            state.outputFormat?.let {
                Text(usbPcmFormatText(it), color = secondaryColor, fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.usb_effective_volume),
                    color = secondaryColor,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text("${(state.effectiveVolume * 100f).roundToInt()}%", color = contentColor, fontSize = 12.sp)
            }
            Text(
                stringResource(
                    when (state.volumeControlPath) {
                        yos.music.player.code.usb.UsbVolumeControlPath.HARDWARE -> R.string.usb_volume_path_hardware
                        yos.music.player.code.usb.UsbVolumeControlPath.SOFTWARE -> R.string.usb_volume_path_software
                        null -> R.string.usb_volume_path_waiting
                    },
                ),
                color = secondaryColor,
                fontSize = 12.sp,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                stringResource(R.string.usb_software_volume),
                    color = secondaryColor,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Text("${(state.softwareVolume * 100f).roundToInt()}%", color = secondaryColor, fontSize = 12.sp)
            }
            YosSlider(
                value = { state.softwareVolume },
                onValueChange = UsbExclusiveController::setUsbAttenuation,
                valueRange = 0f..1f,
            )
            state.devices.forEach { device ->
                if (device.id != state.selectedDeviceId) Text(
                    text = device.name, color = contentColor, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clickable { UsbExclusiveController.selectDevice(device.id) }.padding(vertical = 8.dp),
                )
            }
            if (state.volumeControlPath == yos.music.player.code.usb.UsbVolumeControlPath.SOFTWARE && state.outputFormat != null) {
                Text(stringResource(R.string.usb_fixed_volume_hint), color = secondaryColor, fontSize = 12.sp)
            }
            Text(
                text = stringResource(R.string.usb_retry), color = contentColor, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().clickable(onClick = UsbExclusiveController::retry).padding(vertical = 10.dp),
            )
            Text(stringResource(R.string.usb_exclusive_effects_note), color = secondaryColor, fontSize = 12.sp)
        }
        usbExclusiveErrorText(state)?.let { error ->
            Text(error, color = secondaryColor, fontSize = 12.sp)
        }
    }
    UsbFixedVolumeConfirmation(state)
}
