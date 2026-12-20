package yos.music.player.ui.widgets.audiooutput

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import kotlin.math.roundToInt
import yos.music.player.R
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.code.usb.UsbExclusiveState
import yos.music.player.ui.widgets.liquid.YosSlider
import yos.music.player.ui.widgets.liquid.YosSwitch
import yos.music.player.ui.widgets.mochi.mochiPressDeform

@Composable
internal fun UsbExclusiveHeaderRow(
    state: UsbExclusiveState,
    contentColor: Color,
    secondaryColor: Color,
    backdrop: GlasmioBackdrop,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = stringResource(R.string.usb_exclusive_title),
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = usbExclusiveStatusText(state),
                color = secondaryColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        YosSwitch(
            checked = state.enabled,
            onCheckedChange = { UsbExclusiveController.setEnabled(it) },
            checkedState = { state.enabled },
            switchHeight = 25.dp,
            glasmioBackdrop = backdrop,
        )
    }
}

@Composable
internal fun UsbExclusiveActiveControls(
    state: UsbExclusiveState,
    contentColor: Color,
    secondaryColor: Color,
    backdrop: GlasmioBackdrop,
) {
    val volumePercent = (state.softwareVolume * 100f).roundToInt()
    val reconnectShape = remember { Capsule() }
    val reconnectInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.usb_software_volume),
                    color = secondaryColor,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$volumePercent%",
                    color = contentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            YosSlider(
                value = { state.softwareVolume },
                onValueChange = UsbExclusiveController::setUsbAttenuation,
                valueRange = 0f..1f,
                glasmioBackdrop = backdrop,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .mochiPressDeform(scale = 0.97f)
                .clip(reconnectShape)
                .background(contentColor.copy(alpha = 0.12f))
                .clickable(
                    role = Role.Button,
                    interactionSource = reconnectInteraction,
                    indication = null,
                    onClick = UsbExclusiveController::retry,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.usb_retry),
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        usbExclusiveErrorText(state)?.let { error ->
            Text(
                text = error,
                color = secondaryColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}
