package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import yos.music.player.R
import yos.music.player.data.libraries.AppIconStyle
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.UI
import yos.music.player.ui.toUI
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.LabelItem
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.theme.AccentColorSource
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.SystemScreenCornerSample
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.liquid.activeBlurScale
import yos.music.player.ui.navigation.popBackStackSafely
import kotlin.math.roundToInt

@Composable
fun UserInterfaceSetting(navController: NavController) =
    SettingBackground {
        val showCornerSetDialog = remember("UserInterfaceSetting_showCornerSetDialog") {
            mutableStateOf(false)
        }
        val showCornerEntry =
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                SystemScreenCornerSample.reportsSquare
        Title(title = stringResource(id = R.string.settings_performance_ui_title),
            onBack = {
                navController.popBackStackSafely()
            },
            titleHorizontalPadding = 34.5.dp,
            content = {
                // ---------------- 主题 ----------------
                item("ui_theme") {
                    val systemInDarkTheme = isSystemInDarkTheme()
                    RoundColumn {
                        ColorModeOptions(
                            currentModeProvider = { SettingsLibrary.CustomTheme },
                            systemInDarkTheme = systemInDarkTheme,
                            onModeChange = {
                                SettingsLibrary.CustomTheme = it
                            }
                        )

                        Divider()

                        SwitchItem(
                            title = stringResource(id = R.string.settings_performance_ui_theme_auto),
                            onClick = {
                                SettingsLibrary.CustomTheme =
                                    if (SettingsLibrary.CustomTheme == "Auto") {
                                        if (systemInDarkTheme) "Dark" else "Light"
                                    } else {
                                        "Auto"
                                    }
                            },
                            checkedLambda = { SettingsLibrary.CustomTheme == "Auto" }
                        )
                    }
                }

                // ---------------- 主题色 ----------------
                item("ui_accent_color") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_performance_ui_accent_color_title))
                        RoundColumn {
                            ThemeColorCard(
                                selectedSpecProvider = { SettingsLibrary.AccentColor },
                                recentsProvider = { SettingsLibrary.AccentColorRecents },
                                sourceProvider = { AccentColorSource.fromId(SettingsLibrary.AccentColorSource) },
                                onSelectSource = { SettingsLibrary.AccentColorSource = it.id },
                                onSelectPreset = { SettingsLibrary.AccentColor = it },
                                onSelectCustom = { color ->
                                    SettingsLibrary.AccentColor = AppAccentColors.encodeCustomColor(color)
                                    SettingsLibrary.AccentColorRecents =
                                        AppAccentColors.recordRecent(SettingsLibrary.AccentColorRecents, color)
                                },
                            )

                            Divider()

                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_monet_surface_tint_title),
                                desc = stringResource(id = R.string.settings_performance_ui_monet_surface_tint_desc),
                                onClick = {
                                    SettingsLibrary.MonetSurfaceTint = !SettingsLibrary.MonetSurfaceTint
                                },
                                checkedLambda = { SettingsLibrary.MonetSurfaceTint }
                            )
                        }
                    }
                }

                // ---------------- 材质与背景 ----------------
                item("ui_surface") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_performance_ui_surface_header))
                        RoundColumn {
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_blur_effect_title),
                                onClick = {
                                    SettingsLibrary.BarBlurEffect = !SettingsLibrary.BarBlurEffect
                                },
                                checkedLambda = { SettingsLibrary.BarBlurEffect }
                            )

                            Divider()

                            LabelItem(
                                title = stringResource(id = R.string.settings_performance_ui_glass_effect_title),
                                trailingValue = {
                                    val percent = (activeBlurScale(SettingsLibrary.BarBlurEffect) * 100f).roundToInt()
                                    "$percent%"
                                }
                            ) {
                                navController.toUI(UI.Settings.GlassEffectSetting)
                            }

                            Divider()

                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_track_backdrop_gradient),
                                desc = stringResource(id = R.string.settings_performance_ui_track_backdrop_gradient_desc),
                                onClick = {
                                    SettingsLibrary.TrackBackdropGradient =
                                        !SettingsLibrary.TrackBackdropGradient
                                },
                                checkedLambda = { SettingsLibrary.TrackBackdropGradient }
                            )

                            Divider()

                            LabelItem(
                                title = stringResource(id = R.string.settings_app_icon_entry_title),
                                desc = stringResource(id = R.string.settings_app_icon_entry_desc),
                                trailingValue = {
                                    AppIconStyle.fromStorage(SettingsLibrary.AppIcon).displayName()
                                },
                                leading = {
                                    AppIconPreview(
                                        style = AppIconStyle.fromStorage(SettingsLibrary.AppIcon),
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            ) {
                                navController.toUI(UI.Settings.AppIconSetting)
                            }
                        }
                    }
                }

                // ---------------- 帧率显示 ----------------
                // 只在这里读开关；真正订阅并在运行时生效的是 MainActivity 根部的
                // FrameRateOverlayEffect，两者互不依赖，切换开关不会让本页或主页整树重组。
                item("ui_fps_overlay") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_performance_ui_fps_header))
                        RoundColumn {
                            SwitchItem(
                                title = stringResource(id = R.string.settings_performance_ui_fps_overlay_title),
                                desc = stringResource(id = R.string.settings_performance_ui_fps_overlay_desc),
                                onClick = {
                                    SettingsLibrary.FpsOverlayEnabled = !SettingsLibrary.FpsOverlayEnabled
                                },
                                checkedLambda = { SettingsLibrary.FpsOverlayEnabled }
                            )
                        }
                    }
                }

                // Android 12 以下或系统上报方角时提供手动屏幕圆角校准入口
                if (showCornerEntry) {
                    item("ui_screen_corner") {
                        Column(Modifier.fillMaxWidth()) {
                            GroupSpacer()
                            RoundColumn {
                                LabelItem(
                                    title = stringResource(id = R.string.settings_performance_ui_screen_corner_title),
                                    desc = stringResource(id = R.string.settings_performance_ui_screen_corner_desc),
                                    superLink = true
                                ) {
                                    showCornerSetDialog.value = true
                                }
                            }
                        }
                    }
                }

                // ---------------- 自定义（底栏 / 主页 / 资料库 三合一） ----------------
                item("ui_customize") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(content = stringResource(id = R.string.settings_performance_ui_customize_header))
                        RoundColumn {
                            LayoutCustomizationPreviewStrip(
                                onOpenTab = { tab ->
                                    navController.toUI(UI.Settings.layoutCustomizationRoute(tab.key))
                                }
                            )

                            Divider()

                            LabelItem(
                                title = stringResource(id = R.string.settings_performance_ui_customize_title),
                                desc = stringResource(id = R.string.settings_performance_ui_customize_desc),
                            ) {
                                navController.toUI(UI.Settings.layoutCustomizationRoute(LayoutCustomTab.BOTTOM_BAR.key))
                            }
                        }
                        GroupSpacer()
                    }
                }
            }
        )

        if (showCornerEntry && showCornerSetDialog.value) {
            ScreenCornerSetDialog {
                showCornerSetDialog.value = false
            }
        }
    }