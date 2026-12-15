package yos.music.player.ui.pages.settings.audio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.SegmentedItem
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.widgets.liquid.YosSlider

@Composable
internal fun AutoMixSettings() {
    val smart = SettingsLibrary.AutoMixSmart
    Column {
        SegmentedItem(
            title = stringResource(R.string.automix_method),
            desc = if (smart) stringResource(R.string.automix_network) else null,
            items = listOf(stringResource(R.string.automix_beat), stringResource(R.string.automix_fixed)),
            selectedIndexProvider = { if (smart) 0 else 1 },
            onSelectIndex = { SettingsLibrary.AutoMixSmart = it == 0 },
        )
        Divider()
        MixSlider(
            title = stringResource(if (smart) R.string.automix_fallback else R.string.settings_play_crossfade_duration),
            value = SettingsLibrary.AutoMixDuration,
            range = 3..20,
            format = { stringResource(R.string.settings_play_crossfade_sec, it) },
        ) { SettingsLibrary.AutoMixDuration = it }
        Divider()
        SegmentedItem(
            title = stringResource(R.string.automix_curve),
            items = listOf(
                stringResource(R.string.automix_power),
                stringResource(R.string.automix_smooth),
                stringResource(R.string.automix_linear),
            ),
            selectedIndexProvider = { SettingsLibrary.AutoMixCurve },
            onSelectIndex = { SettingsLibrary.AutoMixCurve = it },
        )
        if (smart) {
            val bars = listOf(4, 8, 16)
            val tail = listOf(0, 2, 4, 8)
            Divider()
            SegmentedItem(
                title = stringResource(R.string.automix_length),
                items = bars.map { stringResource(R.string.automix_bars, it) },
                selectedIndexProvider = { bars.indexOf(SettingsLibrary.AutoMixBars) },
                onSelectIndex = { SettingsLibrary.AutoMixBars = bars[it] },
            )
            Divider()
            SegmentedItem(
                title = stringResource(R.string.automix_tail),
                items = tail.map {
                    if (it == 0) stringResource(R.string.automix_off) else stringResource(R.string.automix_bars, it)
                },
                selectedIndexProvider = { tail.indexOf(SettingsLibrary.AutoMixTailBars) },
                onSelectIndex = { SettingsLibrary.AutoMixTailBars = tail[it] },
            )
            Divider()
            SwitchItem(
                title = stringResource(R.string.automix_tempo),
                checkedLambda = { SettingsLibrary.AutoMixTempo },
                onClick = { SettingsLibrary.AutoMixTempo = !SettingsLibrary.AutoMixTempo },
            )
            if (SettingsLibrary.AutoMixTempo) {
                Divider()
                MixSlider(
                    title = stringResource(R.string.automix_max_tempo),
                    value = SettingsLibrary.AutoMixMaxTempo,
                    range = 1..8,
                    format = { "$it%" },
                ) { SettingsLibrary.AutoMixMaxTempo = it }
            }
        }
    }
}

@Composable
private fun MixSlider(
    title: String,
    value: Int,
    range: IntRange,
    format: @Composable (Int) -> String,
    onCommit: (Int) -> Unit,
) {
    var current by remember(value) { mutableIntStateOf(value.coerceIn(range)) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(title, Modifier.weight(1f), fontSize = 16.5.sp)
            Text(format(current), color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
        }
        YosSlider(
            value = { current.toFloat() },
            onValueChange = { current = it.roundToInt().coerceIn(range) },
            onValueChangeFinished = { onCommit(current) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}
