package yos.music.player.ui.pages.settings.performance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.DynamicCoverState
import yos.music.player.data.objects.SongClimaxState
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.GroupSpacerMedium
import yos.music.player.ui.pages.settings.ListFooter
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SegmentedItem
import yos.music.player.ui.pages.settings.SelectItem
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.effects.pearmesh.isPearMeshSupported

/**
 * 「音乐播放页」设置页（Apple 式视觉预览 + 控件分组重构）。
 *
 * 顶部置放实时微缩播放页预览舞台，下方拆分为：
 * 1. 封面（双图视觉样式选择 + 动态封面开关）；
 * 2. 背景（三段胶囊切换 + 流体网格条件展开）；
 * 3. 界面元素（音量条 / 评论入口 / 高潮标记 / 状态栏）。
 *
 * 所有 [SettingsLibrary] 状态均在 [PlaybackSettingContent] 组合体内读取，避免
 * LazyColumn item 作用域缓存导致的重组遗漏。
 */
@Composable
fun PlaybackSetting(navController: NavController) =
    SettingBackground {
        val context = LocalContext.current
        val meshSupported = remember(context) { isPearMeshSupported(context) }
        Title(
            title = stringResource(id = R.string.settings_playback_title),
            onBack = {
                navController.popBackStackSafely()
            },
            titleHorizontalPadding = 34.5.dp,
            content = {
                // ---------------- 1. 封面 ----------------
                item("playback_cover") {
                    PlaybackCoverSection()
                }

                // ---------------- 2. 背景 ----------------
                item("playback_background") {
                    PlaybackBackgroundSection(meshSupported = meshSupported)
                }

                // ---------------- 3. 歌词页排版 ----------------
                item("playback_lyric_layout") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_section_lyric_layout))
                        RoundColumn {
                            LyricLayoutStyleOptions(
                                styleProvider = { SettingsLibrary.nowPlayingLyricLayoutStyle },
                                onStyleChange = { style ->
                                    SettingsLibrary.setNowPlayingLyricLayoutStyle(style)
                                }
                            )
                        }
                    }
                }

                // ---------------- 4. 界面元素 ----------------
                item("playback_controls") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_playback_section_controls))
                        RoundColumn {
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_nowplaying_show_volume_bar),
                                onClick = {
                                    SettingsLibrary.NowPlayingShowVolumeBar =
                                        !SettingsLibrary.NowPlayingShowVolumeBar
                                },
                                checkedLambda = { SettingsLibrary.NowPlayingShowVolumeBar }
                            )
                            Divider()
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_nowplaying_show_comments_entry),
                                onClick = {
                                    SettingsLibrary.NowPlayingShowCommentsEntry =
                                        !SettingsLibrary.NowPlayingShowCommentsEntry
                                },
                                checkedLambda = { SettingsLibrary.NowPlayingShowCommentsEntry }
                            )
                            Divider()
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_nowplaying_show_climax_mark),
                                onClick = {
                                    val next = !SettingsLibrary.NowPlayingShowClimaxMark
                                    SettingsLibrary.NowPlayingShowClimaxMark = next
                                    if (next) {
                                        SongClimaxState.onSettingEnabled()
                                    } else {
                                        SongClimaxState.onSettingDisabled()
                                    }
                                },
                                checkedLambda = { SettingsLibrary.NowPlayingShowClimaxMark }
                            )
                            Divider()
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_nowplaying_auto_hide_status_bar),
                                onClick = {
                                    SettingsLibrary.NowPlayingAutoHideStatusBar =
                                        !SettingsLibrary.NowPlayingAutoHideStatusBar
                                },
                                checkedLambda = { SettingsLibrary.NowPlayingAutoHideStatusBar }
                            )
                            Divider()
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_nowplaying_show_bluetooth_device_name),
                                onClick = {
                                    SettingsLibrary.NowPlayingShowBluetoothDeviceName =
                                        !SettingsLibrary.NowPlayingShowBluetoothDeviceName
                                },
                                checkedLambda = { SettingsLibrary.NowPlayingShowBluetoothDeviceName }
                            )
                        }
                        GroupSpacer()
                    }
                }
            }
        )
    }

/** 1. 封面分组（独立组合体读取 SettingsLibrary，确保动态封面展开动画即时重组）。 */
@Composable
private fun PlaybackCoverSection() {
    val dynamicCoverEnabled = SettingsLibrary.NowPlayingDynamicCover
    Column(Modifier.fillMaxWidth()) {
        ListHeader(content = stringResource(id = R.string.settings_playback_section_cover))
        RoundColumn {
            CoverStyleOptions(
                styleProvider = { SettingsLibrary.nowPlayingCoverStyle },
                onStyleChange = { style ->
                    SettingsLibrary.setNowPlayingCoverStyle(style)
                }
            )

            Divider()

            SwitchItem(
                title = stringResource(id = R.string.settings_performance_ui_nowplaying_dynamic_cover),
                onClick = {
                    SettingsLibrary.NowPlayingDynamicCover =
                        !SettingsLibrary.NowPlayingDynamicCover
                    DynamicCoverState.onSettingChanged()
                },
                checkedLambda = { SettingsLibrary.NowPlayingDynamicCover }
            )

            AnimatedVisibility(
                visible = dynamicCoverEnabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column {
                    Divider()
                    SwitchItem(
                        title = stringResource(id = R.string.settings_performance_ui_nowplaying_dynamic_cover_mobile),
                        onClick = {
                            SettingsLibrary.NowPlayingDynamicCoverMobile =
                                !SettingsLibrary.NowPlayingDynamicCoverMobile
                            DynamicCoverState.onSettingChanged()
                        },
                        checkedLambda = { SettingsLibrary.NowPlayingDynamicCoverMobile }
                    )
                }
            }
        }
    }
}

/** 2. 背景分组（独立组合体读取 SettingsLibrary，确保流体网格参数区即时展开/收起）。 */
@Composable
private fun PlaybackBackgroundSection(meshSupported: Boolean) {
    val meshActive = SettingsLibrary.NowplayingBackgroundEffect &&
        SettingsLibrary.NowplayingBackgroundMode == SettingsLibrary.BACKGROUND_MODE_MESH &&
        meshSupported
    Column(Modifier.fillMaxWidth()) {
        GroupSpacer()
        ListHeader(content = stringResource(id = R.string.settings_playback_section_background))
        RoundColumn {
            BackgroundModeSegmentedItem(meshSupported = meshSupported)
        }

        AnimatedVisibility(
            visible = meshActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                GroupSpacerMedium()
                MeshSection()
            }
        }
    }
}

/** 背景模式三档分段选择器：关闭 | 慢速漂移 | 流体网格。 */
@Composable
private fun BackgroundModeSegmentedItem(meshSupported: Boolean) {
    val offLabel = stringResource(id = R.string.settings_performance_ui_nowplaying_background_mode_off)
    val driftLabel = stringResource(id = R.string.settings_performance_ui_nowplaying_background_mode_drift)
    val meshLabel = stringResource(id = R.string.settings_performance_ui_nowplaying_background_mode_mesh)
    val options = remember(meshSupported, offLabel, driftLabel, meshLabel) {
        if (meshSupported) listOf(offLabel, driftLabel, meshLabel)
        else listOf(offLabel, driftLabel)
    }

    SegmentedItem(
        title = stringResource(id = R.string.settings_performance_ui_nowplaying_background_effect),
        desc = stringResource(id = R.string.settings_performance_ui_nowplaying_background_mode_mesh_desc),
        items = options,
        selectedIndexProvider = {
            when {
                !SettingsLibrary.NowplayingBackgroundEffect -> 0
                SettingsLibrary.NowplayingBackgroundMode ==
                    SettingsLibrary.BACKGROUND_MODE_MESH && meshSupported -> 2
                else -> 1
            }.coerceIn(0, options.lastIndex)
        },
        onSelectIndex = { index ->
            when (options.getOrNull(index)) {
                offLabel -> {
                    SettingsLibrary.NowplayingBackgroundEffect = false
                }
                meshLabel -> {
                    SettingsLibrary.NowplayingBackgroundEffect = true
                    SettingsLibrary.NowplayingBackgroundMode =
                        SettingsLibrary.BACKGROUND_MODE_MESH
                }
                else -> {
                    SettingsLibrary.NowplayingBackgroundEffect = true
                    SettingsLibrary.NowplayingBackgroundMode =
                        SettingsLibrary.BACKGROUND_MODE_DRIFT
                }
            }
        }
    )
}

/**
 * 流体网格的全部细项：外观 / 动效 / 画质。
 * 3 档参数全部采用胶囊分段控件 [SegmentedItem] 直选，4~5 档预设保留 [SelectItem]。
 */
@Composable
private fun MeshSection() {
    ListHeader(content = stringResource(id = R.string.settings_playback_section_mesh_look))

    val portraitLabels = listOf(
        stringResource(id = R.string.settings_playback_preset_calm),
        stringResource(id = R.string.settings_playback_preset_flow),
        stringResource(id = R.string.settings_playback_preset_bulge),
        stringResource(id = R.string.settings_playback_preset_stretch),
    )
    val landscapeLabels = listOf(
        stringResource(id = R.string.settings_playback_preset_calm),
        stringResource(id = R.string.settings_playback_preset_flow),
        stringResource(id = R.string.settings_playback_preset_bulge),
        stringResource(id = R.string.settings_playback_preset_stretch),
        stringResource(id = R.string.settings_playback_preset_sweep),
    )

    RoundColumn {
        SelectItem(
            title = stringResource(id = R.string.settings_playback_mesh_preset_portrait),
            items = portraitLabels,
            value = {
                val uiIndex = MeshPresetOrder.uiIndexForPreset(
                    MeshPresetOrder.PORTRAIT,
                    SettingsLibrary.NowplayingBackgroundPortraitPreset,
                )
                portraitLabels[uiIndex]
            },
            onValueChange = { selected ->
                val uiIndex = portraitLabels.indexOf(selected)
                if (uiIndex >= 0) {
                    SettingsLibrary.NowplayingBackgroundPortraitPreset =
                        MeshPresetOrder.presetForUiIndex(MeshPresetOrder.PORTRAIT, uiIndex)
                }
            }
        )
        Divider()
        SelectItem(
            title = stringResource(id = R.string.settings_playback_mesh_preset_landscape),
            items = landscapeLabels,
            value = {
                val uiIndex = MeshPresetOrder.uiIndexForPreset(
                    MeshPresetOrder.LANDSCAPE,
                    SettingsLibrary.NowplayingBackgroundLandscapePreset,
                )
                landscapeLabels[uiIndex]
            },
            onValueChange = { selected ->
                val uiIndex = landscapeLabels.indexOf(selected)
                if (uiIndex >= 0) {
                    SettingsLibrary.NowplayingBackgroundLandscapePreset =
                        MeshPresetOrder.presetForUiIndex(MeshPresetOrder.LANDSCAPE, uiIndex)
                }
            }
        )
        Divider()
        SwitchItem(
            title = stringResource(id = R.string.settings_playback_mesh_preset_random),
            onClick = {
                SettingsLibrary.NowplayingBackgroundRandomPreset =
                    !SettingsLibrary.NowplayingBackgroundRandomPreset
            },
            checkedLambda = { SettingsLibrary.NowplayingBackgroundRandomPreset }
        )
    }

    GroupSpacerMedium()

    ListHeader(content = stringResource(id = R.string.settings_playback_section_mesh_motion))

    val flowLabels = listOf(
        stringResource(id = R.string.settings_playback_flow_slow),
        stringResource(id = R.string.settings_playback_flow_standard),
        stringResource(id = R.string.settings_playback_flow_strong),
    )
    val pulseEnabled = SettingsLibrary.NowplayingBackgroundPulse
    RoundColumn {
        SegmentedItem(
            title = stringResource(id = R.string.settings_playback_flow_speed),
            items = flowLabels,
            selectedIndexProvider = {
                SettingsLibrary.NowplayingBackgroundFlowSpeed.coerceIn(0, flowLabels.lastIndex)
            },
            onSelectIndex = { index ->
                SettingsLibrary.NowplayingBackgroundFlowSpeed = index
            }
        )
        Divider()
        SwitchItem(
            title = stringResource(id = R.string.settings_performance_ui_nowplaying_background_pulse),
            onClick = {
                SettingsLibrary.NowplayingBackgroundPulse =
                    !SettingsLibrary.NowplayingBackgroundPulse
            },
            checkedLambda = { SettingsLibrary.NowplayingBackgroundPulse }
        )
        AnimatedVisibility(
            visible = pulseEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                Divider()
                PulseStrengthItem()
            }
        }
    }

    ListFooter(content = stringResource(id = R.string.settings_playback_pulse_desc))
    GroupSpacerMedium()

    ListHeader(content = stringResource(id = R.string.settings_playback_section_mesh_quality))

    val blurLabels = listOf(
        stringResource(id = R.string.settings_playback_blur_light),
        stringResource(id = R.string.settings_playback_tier_standard),
        stringResource(id = R.string.settings_playback_blur_rich),
    )
    val qualityLabels = listOf(
        stringResource(id = R.string.settings_playback_quality_saving),
        stringResource(id = R.string.settings_playback_quality_balanced),
        stringResource(id = R.string.settings_playback_quality_smooth),
    )
    RoundColumn {
        SegmentedItem(
            title = stringResource(id = R.string.settings_playback_blur_strength),
            items = blurLabels,
            selectedIndexProvider = {
                SettingsLibrary.NowplayingBackgroundBlurStrength.coerceIn(0, blurLabels.lastIndex)
            },
            onSelectIndex = { index ->
                SettingsLibrary.NowplayingBackgroundBlurStrength = index
            }
        )
        Divider()
        SegmentedItem(
            title = stringResource(id = R.string.settings_playback_render_quality),
            items = qualityLabels,
            selectedIndexProvider = {
                SettingsLibrary.NowplayingBackgroundRenderQuality.coerceIn(0, qualityLabels.lastIndex)
            },
            onSelectIndex = { index ->
                SettingsLibrary.NowplayingBackgroundRenderQuality = index
            }
        )
    }

    ListFooter(content = stringResource(id = R.string.settings_playback_quality_hint))
}

@Composable
private fun PulseStrengthItem() {
    val pulseLabels = listOf(
        stringResource(id = R.string.settings_playback_tier_soft),
        stringResource(id = R.string.settings_playback_tier_standard),
        stringResource(id = R.string.settings_playback_tier_strong),
    )
    SegmentedItem(
        title = stringResource(id = R.string.settings_performance_ui_nowplaying_background_pulse_strength),
        items = pulseLabels,
        selectedIndexProvider = {
            SettingsLibrary.NowplayingBackgroundPulseStrength.coerceIn(0, pulseLabels.lastIndex)
        },
        onSelectIndex = { index ->
            SettingsLibrary.NowplayingBackgroundPulseStrength = index
        }
    )
}
