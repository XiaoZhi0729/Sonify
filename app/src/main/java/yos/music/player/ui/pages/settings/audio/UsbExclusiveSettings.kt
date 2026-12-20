package yos.music.player.ui.pages.settings.audio

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import yos.music.player.R
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.code.usb.UsbExclusiveState
import yos.music.player.code.usb.UsbExclusiveStatus
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.LabelItem
import yos.music.player.ui.pages.settings.ListFooter
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.audiooutput.usbExclusiveErrorText
import yos.music.player.ui.widgets.audiooutput.usbExclusiveStatusText
import yos.music.player.ui.widgets.audiooutput.usbOutputFormatWithBadgeText
import yos.music.player.ui.widgets.audiooutput.usbPcmFormatText
import yos.music.player.ui.widgets.audiooutput.usbVolumeDisplayText
import yos.music.player.ui.widgets.liquid.YosSlider

@Composable
fun UsbExclusiveSettings(navController: NavController) {
    val context = LocalContext.current
    val state by UsbExclusiveController.state.collectAsState()
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf(false) }
    val savedMessage = stringResource(R.string.usb_diagnostics_saved)
    val failedMessage = stringResource(R.string.usb_diagnostics_failed)
    val saveDiagnostics = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val report = UsbExclusiveController.exportDiagnostics()
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(report) }
                }.isSuccess
            }
            Toast.makeText(context, if (saved) savedMessage else failedMessage, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(context) {
        UsbExclusiveController.init(context)
        UsbExclusiveController.refreshSystemVolumeNow()
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                    UsbExclusiveController.refreshSystemVolumeNow()
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    val statusText = usbExclusiveStatusText(state)
    val connecting = state.status == UsbExclusiveStatus.CONNECTING

    SettingBackground {
        Title(
            title = stringResource(R.string.usb_exclusive_title),
            onBack = { navController.popBackStackSafely() },
            titleHorizontalPadding = 34.5.dp,
            onRefresh = UsbExclusiveController::refreshDevices,
            refreshing = connecting,
            rightBarIcon = {
                TitleBarIcon(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.usb_refresh_devices),
                    onBack = UsbExclusiveController::refreshDevices,
                )
            },
        ) {
            item("usb-mode") {
                RoundColumn {
                    SwitchItem(
                        title = stringResource(R.string.usb_exclusive_title),
                        desc = stringResource(R.string.usb_exclusive_description),
                        onClick = { UsbExclusiveController.setEnabled(!state.enabled) },
                        checkedLambda = { state.enabled },
                    )
                    Divider()
                    LabelItem(title = statusText, desc = state.deviceName, showArrow = false, onClick = null)
                }
                ListFooter(stringResource(R.string.usb_exclusive_effects_note))
            }
            item("usb-adaptive") {
                GroupSpacer()
                RoundColumn {
                    SwitchItem(
                        title = stringResource(R.string.usb_adaptive_title),
                        desc = stringResource(R.string.usb_adaptive_desc),
                        checkedLambda = { state.adaptiveCompatibility },
                        onClick = { UsbExclusiveController.setAdaptiveCompatibility(!state.adaptiveCompatibility) },
                    )
                }
                ListFooter(stringResource(R.string.usb_adaptive_footer))
            }
            item("usb-devices") {
                GroupSpacer()
                ListHeader(stringResource(R.string.usb_devices))
                RoundColumn {
                    if (state.devices.isEmpty()) {
                        LabelItem(
                            title = stringResource(R.string.usb_no_device),
                            desc = stringResource(R.string.usb_no_device_hint),
                            showArrow = false,
                            onClick = null,
                        )
                    } else state.devices.forEachIndexed { index, device ->
                        if (index > 0) Divider()
                        LabelItem(
                            title = device.name,
                            desc = if (device.id == state.selectedDeviceId) stringResource(R.string.usb_selected_device)
                                else stringResource(R.string.usb_select_device),
                            showArrow = false,
                            onClick = { UsbExclusiveController.selectDevice(device.id) },
                        )
                    }
                    if (state.enabled) {
                        Divider()
                        LabelItem(title = stringResource(R.string.usb_retry), showArrow = false, onClick = UsbExclusiveController::retry)
                    }
                }
                usbExclusiveErrorText(state)?.let { ListFooter(it) }
            }
            item("usb-format") {
                GroupSpacer()
                ListHeader(stringResource(R.string.usb_format_chain))
                RoundColumn {
                    LabelItem(
                        title = stringResource(R.string.usb_source_format),
                        desc = state.sourceFormat ?: stringResource(R.string.usb_format_unknown),
                        showArrow = false, onClick = null,
                    )
                    Divider()
                    LabelItem(title = stringResource(R.string.usb_decoded_format), desc = usbPcmFormatText(state.decodedFormat), showArrow = false, onClick = null)
                    Divider()
                    LabelItem(title = stringResource(R.string.usb_output_format), desc = usbOutputFormatWithBadgeText(state), showArrow = false, onClick = null)
                }
                ListFooter(stringResource(R.string.usb_format_note))
            }
            item("usb-volume") {
                GroupSpacer()
                ListHeader(stringResource(R.string.usb_effective_volume))
                RoundColumn {
                    LabelItem(
                        title = usbVolumeDisplayText(state),
                        desc = stringResource(
                            when (state.volumeControlPath) {
                                yos.music.player.code.usb.UsbVolumeControlPath.HARDWARE -> R.string.usb_volume_path_hardware
                                yos.music.player.code.usb.UsbVolumeControlPath.SOFTWARE -> R.string.usb_volume_path_software
                                null -> R.string.usb_volume_path_waiting
                            },
                        ),
                        showArrow = false,
                        onClick = null,
                    )
                }
            }
            item("usb-software-volume") {
                GroupSpacer()
                ListHeader(stringResource(R.string.usb_software_volume))
                RoundColumn {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp, vertical = 14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.usb_software_volume),
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${(state.softwareVolume * 100f).roundToInt()}%",
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                            )
                        }
                        YosSlider(
                            value = { state.softwareVolume },
                            onValueChange = UsbExclusiveController::setUsbAttenuation,
                            valueRange = 0f..1f,
                        )
                    }
                }
                ListFooter(stringResource(R.string.usb_software_volume_hint))
            }
            item("usb-diagnostics") {
                GroupSpacer()
                ListHeader(stringResource(R.string.usb_diagnostics))
                RoundColumn {
                    LabelItem(
                        title = stringResource(if (details) R.string.usb_hide_details else R.string.usb_show_details),
                        showArrow = false, onClick = { details = !details },
                    )
                    if (details) {
                        Text(
                            text = UsbExclusiveController.exportDiagnostics(),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                            fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 18.5.dp, vertical = 12.dp),
                        )
                    }
                    Divider()
                    LabelItem(title = stringResource(R.string.usb_copy_diagnostics), showArrow = false, onClick = {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                            ClipData.newPlainText("USB audio", UsbExclusiveController.exportDiagnostics()),
                        )
                    })
                    Divider()
                    LabelItem(title = stringResource(R.string.usb_save_diagnostics), showArrow = false, onClick = {
                        saveDiagnostics.launch("sonify-usb-diagnostics.txt")
                    })
                }
            }
        }
    }
    UsbFixedVolumeConfirmation(state)
}

@Composable
fun UsbFixedVolumeConfirmation(state: UsbExclusiveState) {
    var dismissed by remember(state.status) { mutableStateOf(false) }
    if (state.status == UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION && !dismissed) {
        SonifyDialog(
            title = stringResource(R.string.usb_fixed_volume),
            message = stringResource(R.string.usb_fixed_volume_confirmation),
            onDismissRequest = { dismissed = true },
            positiveContent = stringResource(R.string.usb_volume_continue),
            onPositive = { UsbExclusiveController.acknowledgeFixedVolume() },
            negativeContent = stringResource(R.string.usb_volume_cancel),
            onNegative = { dismissed = true },
        )
    }
}
