package yos.music.player.ui.pages.settings.audio

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.utils.others.BatteryOptimization
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.code.utils.player.CrossfadeExo
import yos.music.player.code.utils.player.CrossfadePolicy
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.repositories.IntentSource
import yos.music.player.data.repositories.KugouQuality
import yos.music.player.data.repositories.PerSongQualityIntent
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.LabelItem
import yos.music.player.ui.pages.settings.ListFooter
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SegmentedItem
import yos.music.player.ui.pages.settings.SelectItem
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title

/**
 * 合并后的「播放」设置页：整合音质、队列与历史、歌曲过渡、后台与蓝牙、ExoPlayer 音频引擎。
 *
 * 所有 [SettingsLibrary] 读取都在子组合项内部完成，避免 LazyColumn item 作用域缓存导致
 * 开关/分段切换后 UI 不即时重组。
 */
@Composable
fun PlaybackAudioSetting(navController: NavController) =
    SettingBackground {
        Title(
            title = stringResource(id = R.string.settings_play),
            onBack = { navController.popBackStackSafely() },
            titleHorizontalPadding = 34.5.dp,
            content = {
                // 1. 音质
                item("playback_audio_quality") {
                    OnlineQualitySection()
                }

                // 2. 队列与记录
                item("playback_audio_queue") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_audio_section_queue))
                        QueueAndHistorySection()
                    }
                }

                // 3. 歌曲过渡（开启后渐进式展开子参数）
                item("playback_audio_transition") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_audio_section_transition))
                        TransitionSection()
                    }
                }

                // 4. 音量
                item("playback_audio_volume") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_audio_section_volume))
                        VolumeSection()
                    }
                }

                item("playback_audio_equalizer") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        RoundColumn {
                            LabelItem(
                                title = stringResource(R.string.equalizer_title),
                                desc = stringResource(R.string.equalizer_entry_desc),
                            ) {
                                navController.navigate(UI.Settings.Equalizer) { launchSingleTop = true }
                            }
                        }
                    }
                }

                // 5. 设备与后台
                item("playback_audio_usb") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        RoundColumn {
                            LabelItem(
                                title = stringResource(R.string.usb_exclusive_title),
                                desc = stringResource(R.string.usb_exclusive_entry),
                            ) {
                                navController.navigate(UI.Settings.UsbExclusive) { launchSingleTop = true }
                            }
                        }
                    }
                }

                // 5. 设备与后台
                item("playback_audio_device") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_audio_section_device))
                        DeviceAndBackgroundSection()
                    }
                }

                // 5. 音频引擎 (ExoPlayer)
                item("playback_audio_engine") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_audio_section_engine))
                        AudioEngineSection()
                        ListFooter(content = stringResource(id = R.string.settings_playback_audio_engine_hint))
                        GroupSpacer()
                    }
                }
            }
        )
    }

@Composable
private fun OnlineQualitySection() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val qualityOptions = remember {
        listOf(
            KugouQuality.STANDARD to R.string.quality_standard,
            KugouQuality.HIGH to R.string.quality_high,
            KugouQuality.LOSSLESS to R.string.quality_lossless,
            KugouQuality.HIRES to R.string.quality_hires,
        )
    }
    val labels = qualityOptions.map { stringResource(id = it.second) }
    val labelByTier = qualityOptions.mapIndexed { index, option ->
        option.first to labels[index]
    }.toMap()
    fun tierAt(label: String): String? =
        labels.indexOf(label).takeIf { it >= 0 }?.let { qualityOptions[it].first }
    fun labelOf(tier: String): String = labelByTier[tier] ?: tier

    var noticeForSource by remember { mutableStateOf<IntentSource?>(null) }

    fun applyPreference(isWifi: Boolean, tier: String) {
        val current =
            if (isWifi) SettingsLibrary.OnlineQualityWifi
            else SettingsLibrary.OnlineQualityMobile
        if (tier == current) return
        SettingsLibrary.updateOnlineQuality(
            wifi = if (isWifi) tier else null,
            mobile = if (isWifi) null else tier
        )
        PerSongQualityIntent.clearAll()
        val governing = KugouQuality.preferenceForNetwork(context)
        if (governing.tier != tier) {
            noticeForSource = governing.source
            return
        }
        noticeForSource = null
        scope.launch { MediaController.reapplyOnlineQuality() }
    }

    ListHeader(content = stringResource(id = R.string.settings_playback_audio_section_quality))
    RoundColumn {
        SelectItem(
            title = stringResource(id = R.string.settings_audio_online_quality_wifi),
            items = labels,
            value = { labelOf(SettingsLibrary.OnlineQualityWifi) },
            onValueChange = { label ->
                tierAt(label)?.let { applyPreference(isWifi = true, tier = it) }
            }
        )

        Divider()

        SelectItem(
            title = stringResource(id = R.string.settings_audio_online_quality_mobile),
            items = labels,
            value = { labelOf(SettingsLibrary.OnlineQualityMobile) },
            onValueChange = { label ->
                tierAt(label)?.let { applyPreference(isWifi = false, tier = it) }
            }
        )
    }

    if (SettingsLibrary.OnlineQualityWifi == SettingsLibrary.OnlineQualityMobile) {
        ListFooter(content = stringResource(id = R.string.quality_pref_same_value_hint))
    }
    noticeForSource?.let { source ->
        ListFooter(
            content = stringResource(
                id = R.string.quality_pref_note_other_network,
                stringResource(
                    id = if (source == IntentSource.MOBILE_PREF)
                        R.string.settings_network_mobile_short
                    else R.string.settings_network_wifi_short
                )
            )
        )
    }
}

@Composable
private fun QueueAndHistorySection() {
    val searchSingleShort = stringResource(id = R.string.settings_play_search_click_single_short)
    val searchReplaceShort = stringResource(id = R.string.settings_play_search_click_replace_short)
    val searchOptions = listOf(searchSingleShort, searchReplaceShort)

    RoundColumn {
        SegmentedItem(
            title = stringResource(id = R.string.settings_play_search_click_action),
            desc = stringResource(id = R.string.settings_play_search_click_action_desc),
            items = searchOptions,
            selectedIndexProvider = {
                if (SettingsLibrary.isSearchClickPlaySingle()) 0 else 1
            },
            onSelectIndex = { index ->
                SettingsLibrary.SearchResultClickAction =
                    if (index == 1) {
                        SettingsLibrary.SEARCH_CLICK_REPLACE_QUEUE
                    } else {
                        SettingsLibrary.SEARCH_CLICK_PLAY_SINGLE
                    }
            }
        )

        Divider()

        SwitchItem(
            title = stringResource(id = R.string.settings_play_history),
            desc = stringResource(id = R.string.settings_play_history_desc),
            onClick = {
                SettingsLibrary.ListenHistory = !SettingsLibrary.ListenHistory
            },
            checkedLambda = { SettingsLibrary.ListenHistory }
        )
    }
}

@Composable
private fun TransitionSection() {
    val crossfadeEnabled = SettingsLibrary.CrossfadeEnabled
    val modes = listOf(
        SettingsLibrary.CROSSFADE_MODE_SMOOTH,
        SettingsLibrary.CROSSFADE_MODE_SMART,
        SettingsLibrary.CROSSFADE_MODE_AUTOMIX,
    )

    val smoothModeLabel = stringResource(id = R.string.settings_play_crossfade_mode_smooth)
    val smartModeLabel = stringResource(id = R.string.settings_play_crossfade_mode_smart)
    val modeOptions = listOf(
        smoothModeLabel, smartModeLabel, stringResource(R.string.settings_play_crossfade_mode_automix)
    )

    val fxLabels = listOf(
        stringResource(id = R.string.settings_playback_tier_soft),
        stringResource(id = R.string.settings_playback_tier_standard),
        stringResource(id = R.string.settings_playback_blur_rich),
    )

    val crossfadeSeconds = CrossfadePolicy.DurationOptionsSec
    val crossfadeLabels = crossfadeSeconds.map {
        stringResource(id = R.string.settings_play_crossfade_sec, it)
    }

    RoundColumn {
        SwitchItem(
            title = stringResource(id = R.string.settings_play_crossfade),
            desc = stringResource(id = R.string.settings_play_crossfade_desc),
            onClick = {
                SettingsLibrary.CrossfadeEnabled = !SettingsLibrary.CrossfadeEnabled
                if (!SettingsLibrary.CrossfadeEnabled) CrossfadeExo.abort("setting_off")
            },
            checkedLambda = { SettingsLibrary.CrossfadeEnabled }
        )

        AnimatedVisibility(
            visible = crossfadeEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                Divider()

                SegmentedItem(
                    title = stringResource(id = R.string.settings_play_crossfade_mode),
                    desc = stringResource(id = R.string.settings_play_crossfade_mode_desc),
                    items = modeOptions,
                    selectedIndexProvider = {
                        modes.indexOf(SettingsLibrary.CrossfadeMode).coerceAtLeast(0)
                    },
                    onSelectIndex = { index ->
                        val nextMode = modes[index]
                        if (SettingsLibrary.CrossfadeMode != nextMode) {
                            SettingsLibrary.CrossfadeMode = nextMode
                            CrossfadeExo.abort("mode_changed")
                        }
                    }
                )

                Divider()

                AnimatedContent(
                    targetState = SettingsLibrary.CrossfadeMode,
                    label = "crossfadeModeDetail"
                ) { mode ->
                    if (mode == SettingsLibrary.CROSSFADE_MODE_AUTOMIX) {
                        AutoMixSettings()
                    } else if (mode == SettingsLibrary.CROSSFADE_MODE_SMART) {
                        SegmentedItem(
                            title = stringResource(id = R.string.settings_play_smart_fx_intensity),
                            items = fxLabels,
                            selectedIndexProvider = {
                                SettingsLibrary.SmartTransitionFxIntensity.coerceIn(0, fxLabels.lastIndex)
                            },
                            onSelectIndex = { index ->
                                SettingsLibrary.SmartTransitionFxIntensity = index
                            }
                        )
                    } else {
                        SelectItem(
                            title = stringResource(id = R.string.settings_play_crossfade_duration),
                            items = crossfadeLabels,
                            value = {
                                stringResource(
                                    id = R.string.settings_play_crossfade_sec,
                                    SettingsLibrary.CrossfadeDuration.toIntOrNull()
                                        ?: CrossfadePolicy.DEFAULT_DURATION_SEC
                                )
                            },
                            onValueChange = { label ->
                                crossfadeSeconds.getOrNull(crossfadeLabels.indexOf(label))
                                    ?.let { SettingsLibrary.CrossfadeDuration = it.toString() }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeSection() {
    RoundColumn {
        SwitchItem(
            title = stringResource(id = R.string.settings_play_app_software_volume),
            desc = stringResource(id = R.string.settings_play_app_software_volume_desc),
            onClick = {
                AppVolumeController.setUseAppSoftwareVolume(!SettingsLibrary.UseAppSoftwareVolume)
            },
            checkedLambda = { SettingsLibrary.UseAppSoftwareVolume }
        )
    }
}

@Composable
private fun DeviceAndBackgroundSection() {
    RoundColumn {
        SwitchItem(
            title = stringResource(id = R.string.settings_play_auto_play_on_cold_start),
            desc = stringResource(id = R.string.settings_play_auto_play_on_cold_start_desc),
            onClick = {
                SettingsLibrary.AutoPlayOnColdStart =
                    !SettingsLibrary.AutoPlayOnColdStart
            },
            checkedLambda = { SettingsLibrary.AutoPlayOnColdStart }
        )

        Divider()

        SwitchItem(
            title = stringResource(id = R.string.settings_play_auto_play_on_bluetooth_connect),
            desc = stringResource(id = R.string.settings_play_auto_play_on_bluetooth_connect_desc),
            onClick = {
                SettingsLibrary.AutoPlayOnBluetoothConnect =
                    !SettingsLibrary.AutoPlayOnBluetoothConnect
            },
            checkedLambda = { SettingsLibrary.AutoPlayOnBluetoothConnect }
        )

        Divider()

        BatteryOptimizationItem()
    }
}

@Composable
private fun AudioEngineSection() {
    val context = LocalContext.current
    val codecOptions = listOf("Auto", "FFmpeg", "System")

    RoundColumn {
        SwitchItem(
            title = stringResource(id = R.string.settings_audio_exoplayer_behaviors_audio_attributes),
            desc = stringResource(id = R.string.settings_audio_exoplayer_behaviors_audio_attributes_desc),
            onClick = {
                SettingsLibrary.AudioAttributes = !SettingsLibrary.AudioAttributes
            },
            checkedLambda = { SettingsLibrary.AudioAttributes }
        )

        Divider()

        SegmentedItem(
            title = stringResource(id = R.string.settings_audio_exoplayer_decode_codec),
            desc = stringResource(id = R.string.settings_audio_exoplayer_decode_codec_desc),
            items = codecOptions,
            selectedIndexProvider = {
                codecOptions.indexOf(SettingsLibrary.Codec).takeIf { it >= 0 } ?: 0
            },
            onSelectIndex = { index ->
                val next = codecOptions[index]
                if (next != SettingsLibrary.Codec) {
                    SettingsLibrary.Codec = next
                    Toast.makeText(
                        context,
                        context.getString(R.string.settings_audio_exoplayer_decode_codec_restart_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        Divider()

        SwitchItem(
            title = stringResource(id = R.string.settings_audio_exoplayer_decode_hardware_audio_track_playback_params),
            onClick = {
                SettingsLibrary.HardwareAudioTrackPlayBackParams =
                    !SettingsLibrary.HardwareAudioTrackPlayBackParams
            },
            checkedLambda = { SettingsLibrary.HardwareAudioTrackPlayBackParams }
        )
    }
}

@Composable
private fun BatteryOptimizationItem() {
    val context = LocalContext.current
    val ignoring = remember { mutableStateOf(BatteryOptimization.isIgnoringBatteryOptimization(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoring.value = BatteryOptimization.isIgnoringBatteryOptimization(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LabelItem(
        title = stringResource(id = R.string.settings_performance_battery_title),
        desc = stringResource(
            id = if (ignoring.value) R.string.settings_performance_battery_desc_on
            else R.string.settings_performance_battery_desc_off
        ),
        superLink = false
    ) {
        BatteryOptimization.requestIgnore(context)
    }
}
