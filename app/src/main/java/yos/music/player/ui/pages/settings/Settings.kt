package yos.music.player.ui.pages.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.data.libraries.LibraryDisplayMode
import yos.music.player.data.libraries.LibrarySourceChoice
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.KugouProfileState
import yos.music.player.data.objects.KugouVipState
import yos.music.player.data.repositories.KugouProfileRepository
import yos.music.player.data.repositories.KugouQuality
import yos.music.player.data.repositories.KugouVipRepository
import yos.music.player.ui.UI
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.toUI
import yos.music.player.ui.widgets.basic.AvatarSharpeningTransformation
import yos.music.player.ui.widgets.basic.OptionDialog
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.Title
import java.util.Locale
import yos.music.player.ui.navigation.popBackStackSafely

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Settings(navController: NavController) =
    SettingBackground {
        val context = LocalContext.current
        val showResetConfirm = remember { mutableStateOf(false) }
        val isLoggedIn = KugouAccountState.isLoggedIn
        val accountUserid = KugouAccountState.userid
        LaunchedEffect(isLoggedIn, accountUserid) {
            if (isLoggedIn) {
                KugouProfileRepository.ensureLoaded()
                if (KugouVipState.vipDetail == null) {
                    KugouVipRepository.refreshVipDetail()
                }
            }
        }
        Title(title = stringResource(id = R.string.page_settings_title),
            onBack = {
                navController.popBackStackSafely()
            },
            titleHorizontalPadding = 34.5.dp,
            content = {
                // 按分组拆成独立 LazyColumn item，让屏外卡片/开关可被裁剪回收，
                // 避免整页在顶栏/底栏玻璃采样条带中被重复回放。
                item("settings_account") {
                    // 酷狗账号横幅卡（Apple 设置页顶部账号卡风格：左头像、右名称与签到/会员状态）。
                    SettingsAccountCard(
                        onClick = { navController.toUI(UI.Settings.KugouLogin) }
                    )
                }

                item("settings_library") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(stringResource(id = R.string.page_library_title))
                        RoundColumn {
                            SwitchItem(
                                title = stringResource(id = R.string.settings_library_use_new_library),
                                onClick = {
                                    SettingsLibrary.UseNewLibrary =
                                        !SettingsLibrary.UseNewLibrary
                                },
                                checkedLambda = { SettingsLibrary.UseNewLibrary }
                            )

                            Divider()
                            val displayModeOptions = listOf(
                                LibraryDisplayMode.BOTH,
                                LibraryDisplayMode.ONLINE_ONLY,
                                LibraryDisplayMode.LOCAL_ONLY,
                            )
                            SegmentedItem(
                                title = stringResource(id = R.string.settings_library_display_mode_title),
                                desc = stringResource(id = R.string.settings_library_display_mode_desc),
                                items = listOf(
                                    stringResource(id = R.string.settings_library_display_mode_both),
                                    stringResource(id = R.string.settings_library_display_mode_online_only),
                                    stringResource(id = R.string.settings_library_display_mode_local_only),
                                ),
                                selectedIndexProvider = {
                                    displayModeOptions.indexOf(SettingsLibrary.libraryDisplayMode)
                                        .coerceAtLeast(0)
                                },
                                onSelectIndex = { idx ->
                                    displayModeOptions.getOrNull(idx)?.let { mode ->
                                        SettingsLibrary.setLibraryDisplayMode(mode)
                                    }
                                }
                            )

                            if (SettingsLibrary.UseNewLibrary && SettingsLibrary.libraryDisplayMode == LibraryDisplayMode.BOTH) {
                                Divider()
                                val defaultTabOptions = listOf(
                                    LibrarySourceChoice.ONLINE,
                                    LibrarySourceChoice.LOCAL,
                                )
                                SegmentedItem(
                                    title = stringResource(id = R.string.settings_library_default_tab_title),
                                    desc = stringResource(id = R.string.settings_library_default_tab_desc),
                                    items = listOf(
                                        stringResource(id = R.string.library_tab_online),
                                        stringResource(id = R.string.library_tab_local),
                                    ),
                                    selectedIndexProvider = {
                                        defaultTabOptions.indexOf(SettingsLibrary.defaultLibrarySource)
                                            .coerceAtLeast(0)
                                    },
                                    onSelectIndex = { idx ->
                                        defaultTabOptions.getOrNull(idx)?.let { source ->
                                            SettingsLibrary.setDefaultLibrarySource(source)
                                        }
                                    }
                                )
                            }

                            Divider()
                            SwitchItem(
                                title = stringResource(id = R.string.settings_library_refresh_everytime),
                                onClick = {
                                    SettingsLibrary.RefreshEveryTime =
                                        !SettingsLibrary.RefreshEveryTime
                                },
                                checkedLambda = { SettingsLibrary.RefreshEveryTime }
                            )

                            Divider()
                            LabelItem(title = stringResource(id = R.string.settings_library_overview)) {
                                navController.toUI(UI.Settings.LibraryOverview)
                            }

                            // 「刷新本地媒体库」是一组动作里的一项，和上面三个设置项同属本地资料库，
                            // 不再另起一张只有一行的卡（两张卡相贴会凹出两道弧线）。
                            Divider()
                            val scope = rememberCoroutineScope()
                            LabelItem(
                                title = stringResource(id = R.string.settings_library_refresh_now),
                                superLink = true
                            ) {
                                scope.launch(Dispatchers.Main) {
                                    var toast = Toast.makeText(
                                        context,
                                        R.string.tip_scanning,
                                        Toast.LENGTH_SHORT
                                    )
                                    toast.show()
                                    withContext(Dispatchers.IO) {
                                        MusicLibrary.scanMedia(context)
                                    }
                                    toast.cancel()
                                    val size = MediaController.mainMusicList.size
                                    if (size == 0) {
                                        toast = Toast.makeText(
                                            context,
                                            R.string.tip_no_song,
                                            Toast.LENGTH_SHORT
                                        )
                                    } else {
                                        val msg =
                                            context.getString(R.string.tip_scan_finished, size)
                                        toast = Toast.makeText(context, msg, Toast.LENGTH_SHORT)
                                    }
                                    toast.show()
                                }
                            }
                        }
                    }
                }

                item("settings_play") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        // 播放设置：合并原播放行为、在线音质、ExoPlayer 为统一二级页入口
                        RoundColumn {
                            LabelItem(
                                title = stringResource(id = R.string.settings_play),
                                trailingValue = {
                                    val tier = KugouQuality.preferenceForNetwork(context).tier
                                    val labelRes = when (tier) {
                                        KugouQuality.STANDARD -> R.string.quality_standard
                                        KugouQuality.HIGH -> R.string.quality_high
                                        KugouQuality.LOSSLESS -> R.string.quality_lossless
                                        KugouQuality.HIRES -> R.string.quality_hires
                                        else -> null
                                    }
                                    labelRes?.let { stringResource(id = it) } ?: tier
                                }
                            ) {
                                navController.toUI(UI.Settings.PlaybackAudioSetting)
                            }
                        }
                    }
                }

                item("settings_performance") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(stringResource(id = R.string.settings_performance))
                        RoundColumn {
                            LabelItem(
                                title = stringResource(id = R.string.settings_performance_ui_title),
                                trailingValue = {
                                    when (SettingsLibrary.CustomTheme) {
                                        "Dark" -> stringResource(id = R.string.settings_performance_ui_theme_dark)
                                        "Light" -> stringResource(id = R.string.settings_performance_ui_theme_light)
                                        else -> stringResource(id = R.string.settings_performance_ui_theme_summary_auto)
                                    }
                                }
                            ) {
                                navController.toUI(UI.Settings.UserInterfaceSetting)
                            }
                            Divider()
                            LabelItem(title = stringResource(id = R.string.settings_playback_title)) {
                                navController.toUI(UI.Settings.PlaybackSetting)
                            }
                            Divider()
                            LabelItem(title = stringResource(id = R.string.settings_performance_lyric_title)) {
                                navController.toUI(UI.Settings.LyricSetting)
                            }
                            Divider()
                            LabelItem(title = stringResource(id = R.string.settings_performance_notification_title)) {
                                navController.toUI(UI.Settings.NotificationSetting)
                            }
                        }
                    }
                }

                item("settings_general") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        ListHeader(stringResource(id = R.string.settings_general))
                        RoundColumn {
                            SwitchItem(
                                title = stringResource(id = R.string.settings_general_haptics_title),
                                desc = stringResource(id = R.string.settings_general_haptics_desc),
                                vibrateOnToggle = false,
                                onClick = {
                                    val newValue = !SettingsLibrary.HapticsEnabled
                                    SettingsLibrary.HapticsEnabled = newValue
                                    if (newValue) {
                                        Vibrator.click(context)
                                    }
                                },
                                checkedLambda = { SettingsLibrary.HapticsEnabled }
                            )
                            Divider()
                            LabelItem(title = stringResource(id = R.string.settings_storage_data_storage)) {
                                navController.toUI(UI.Settings.DataStorage)
                            }
                            Divider()
                            LabelItem(
                                title = stringResource(id = R.string.settings_others_about),
                                // desc = stringResource(id = R.string.settings_others_about_desc)
                            ) {
                                navController.toUI(UI.Settings.About)
                            }
                            Divider()
                            LabelItem(title = stringResource(id = R.string.settings_others_donate)) {
                                navController.toUI(UI.Settings.DonateSupport)
                            }
                        }
                    }
                }

                item("settings_diagnostics") {
                    Column(Modifier.fillMaxWidth()) {
                        GroupSpacer()
                        // 诊断组：只读的解码器清单 + 落盘开关 + 导出报告，三件事都是"出了问题才来翻"，
                        // 不该和「关于/储存」这种日常入口混在同一张卡里。
                        ListHeader(stringResource(id = R.string.settings_diagnostics))
                        RoundColumn {
                            // 设备编解码器清单：纯只读诊断（列的是系统全部 audio/video codec），
                            // 放在「音频解码器」页会被误以为能改，所以归到诊断这一组。
                            LabelItem(title = stringResource(id = R.string.settings_audio_exoplayer_support_mediacodec)) {
                                navController.toUI(UI.Settings.MediaCodec)
                            }
                            Divider()
                            DiagLogSwitchItem()
                            Divider()
                            DiagExportItem()
                        }
                    }
                }

                item("settings_reset") {
                    Column(Modifier.fillMaxWidth()) {
                        // 一键重置所有设置为默认值（登录凭证在独立 MMKV，不受影响）
                        GroupSpacerMedium()
                        RoundColumn {
                            LabelItem(
                                title = stringResource(id = R.string.settings_others_reset),
                                superLink = true
                            ) {
                                showResetConfirm.value = true
                            }
                        }
                    }
                }
            })

        if (showResetConfirm.value) {
            OptionDialog(
                icon = {},
                title = stringResource(id = R.string.settings_others_reset),
                subTitle = stringResource(id = R.string.settings_others_reset_confirm) +
                    "\n\n" + stringResource(R.string.equalizer_reset_settings_note),
                content = null,
                positiveContent = stringResource(id = R.string.settings_others_reset),
                negativeContent = stringResource(id = R.string.common_cancel),
                destructive = true,
                onPositive = {
                    showResetConfirm.value = false
                    SettingsLibrary.resetAllToDefaults()
                    // 这个开关也存放在 settings MMKV，但声明在 KugouVipRepository，就地复位
                    KugouVipRepository.AutoReceiveVip = true
                    // 诊断模块读的是内存副本，不同步就会"重置了还在按旧值写/不写"
                    YosDiagnostics.setLoggingEnabled(SettingsLibrary.DiagLogEnabled)
                    YosDiagnostics.setColorOsLyricDiagEnabled(SettingsLibrary.ColorOsLyricDiagEnabled)
                    // 同步复原正在播放的软件音量增益（避免重置后仍停留在旧增益）
                    AppVolumeController.syncPlayersAfterReset()
                    Toast.makeText(
                        context,
                        R.string.settings_others_reset_done,
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onNegative = { showResetConfirm.value = false },
                onDismissRequest = { showResetConfirm.value = false }
            )
        }
    }


/**
 * 设置页顶部酷狗账号横幅卡（Apple 设置页顶部账号卡布局：左圆形头像，右名称 + 签到/会员状态）。
 */
@Composable
private fun SettingsAccountCard(onClick: () -> Unit) {
    val context = LocalContext.current
    val isLoggedIn = KugouAccountState.isLoggedIn
    val userid = KugouAccountState.userid
    val avatarUrl = KugouProfileState.avatarUrl
    val vipDetail = KugouVipState.vipDetail
    val nickname = KugouProfileState.nickname?.takeIf { it.isNotBlank() }
        ?: vipDetail?.nickname?.takeIf { it.isNotBlank() }

    val titleText = if (isLoggedIn) {
        nickname ?: userid ?: stringResource(id = R.string.settings_online_kugou_account)
    } else {
        stringResource(id = R.string.settings_online_kugou_account)
    }

    val subtitleText: String
    val subtitleColor: Color
    if (!isLoggedIn) {
        subtitleText = stringResource(id = R.string.kugou_account_banner_not_logged_in)
        subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
    } else if (KugouAccountState.credentialsRejected) {
        subtitleText = stringResource(id = R.string.kugou_login_credentials_rejected) +
            " · " + stringResource(id = R.string.kugou_login_credentials_rejected_desc)
        subtitleColor = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
    } else {
        val signInText = stringResource(
            id = if (KugouVipState.isTodaySigned()) R.string.kugou_vip_signed_today
            else R.string.kugou_vip_not_signed_today
        )
        val vipText = when {
            vipDetail != null && !vipDetail.conceptExpireTime.isNullOrBlank() ->
                stringResource(id = R.string.kugou_vip_concept_member)
            vipDetail != null && !vipDetail.listenExpireTime.isNullOrBlank() ->
                stringResource(id = R.string.kugou_vip_listen_member)
            vipDetail?.isVip == true || (vipDetail == null && KugouAccountState.hasVipToken) ->
                stringResource(id = R.string.kugou_vip_member_active)
            else ->
                stringResource(id = R.string.kugou_vip_member_not_active)
        }
        subtitleText = "$signInText · $vipText"
        subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
    }

    RoundColumn {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 18.5.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsAccountAvatar(
                isLoggedIn = isLoggedIn,
                nickname = nickname,
                userid = userid,
                avatarUrl = avatarUrl,
                context = context
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.94f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    fontSize = 13.2.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = subtitleColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_action_next),
                contentDescription = titleText,
                modifier = Modifier.height(11.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
private fun SettingsAccountAvatar(
    isLoggedIn: Boolean,
    nickname: String?,
    userid: String?,
    avatarUrl: String?,
    context: Context
) {
    val initial = remember(nickname, userid) {
        val raw = nickname?.trim()?.takeIf { it.isNotEmpty() }
            ?: userid?.trim()?.takeIf { it.isNotEmpty() }
            ?: "K"
        raw.first().uppercaseChar().toString()
    }
    var avatarFailed by remember(avatarUrl) { mutableStateOf(false) }
    val showAvatar = isLoggedIn && !avatarUrl.isNullOrBlank() && !avatarFailed
    val loggedOutBg = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)

    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .then(
                if (isLoggedIn) {
                    Modifier.background(Brush.linearGradient(listOf(Color(0xFF2B2D42), Color(0xFF5C677D))))
                } else {
                    Modifier.background(loggedOutBg)
                }
            )
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isLoggedIn) {
            Text(
                text = initial,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (showAvatar) {
                AsyncImage(
                    model = remember(avatarUrl) {
                        ImageRequest.Builder(context)
                            .data(avatarUrl)
                            .crossfade(true)
                            .allowHardware(false)
                            .precision(Precision.EXACT)
                            .size(400)
                            .transformations(AvatarSharpeningTransformation)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    onError = { avatarFailed = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * 诊断日志落盘开关。关掉只是不再写新行，已落盘的历史仍可导出
 * （否则一关就自断了正要查的那段取证，见 SettingsLibrary.DiagLogEnabled）。
 */
@Composable
private fun DiagLogSwitchItem() {
    SwitchItem(
        title = stringResource(id = R.string.settings_others_diag_title),
        desc = stringResource(id = R.string.settings_others_diag_desc),
        onClick = {
            val newValue = !SettingsLibrary.DiagLogEnabled
            SettingsLibrary.DiagLogEnabled = newValue
            // 诊断模块读的是内存副本，不同步就会"关了还在写 / 开了还是不写"
            YosDiagnostics.setLoggingEnabled(newValue)
        },
        checkedLambda = { SettingsLibrary.DiagLogEnabled }
    )
}

/**
 * 一键导出诊断报告：排空写队列落盘 → 生成单文件报告（策略快照 + 关键事件 + 日志尾部）
 * → 拉起系统分享面板。读尾部几千行放 IO 线程；行尾实时显示已落盘字节数，
 * 避免"点了以后到底有没有在记"这种无法自检的按钮。
 */
@Composable
private fun DiagExportItem() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = remember { mutableStateOf(false) }
    val stats = remember { mutableStateOf(YosDiagnostics.stats(context)) }
    LabelItem(
        title = stringResource(id = R.string.settings_others_diag_export),
        desc = if (busy.value) stringResource(id = R.string.diag_export_busy)
        else stringResource(id = R.string.diag_export_size, humanSize(stats.value.first)),
        superLink = false
    ) {
        if (busy.value) return@LabelItem
        busy.value = true
        scope.launch {
            val report = withContext(Dispatchers.IO) {
                runCatching { YosDiagnostics.export(context) }.getOrNull()
            }
            busy.value = false
            stats.value = YosDiagnostics.stats(context)
            if (report == null) {
                Toast.makeText(
                    context,
                    R.string.diag_export_fail,
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val uri = YosDiagnostics.shareUri(context, report)
            if (uri == null) {
                // FileProvider 拿不到 uri（目录不在白名单）：至少告诉用户文件在哪，adb 仍可直接拉
                Toast.makeText(context, context.getString(R.string.diag_export_path, report.parent), Toast.LENGTH_LONG).show()
                return@launch
            }
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            safeStartActivity(
                context,
                Intent.createChooser(send, context.getString(R.string.settings_others_diag_export)),
                null
            )
        }
    }
}

private fun humanSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

fun safeStartActivity(context: Context, intent: Intent, options: Bundle?) {
    if (intent.resolveActivity(context.packageManager) != null) {
        ContextCompat.startActivity(context, intent, options)
    } else {
        Toast.makeText(
            context,
            context.getString(R.string.tip_intent_resolve_failed),
            Toast.LENGTH_SHORT
        ).show()
    }
}

fun startWeb(url: String, context: Context) {
    try {
        val uri: Uri =
            Uri.parse(url)
        val intent = Intent(Intent.ACTION_VIEW, uri)
        safeStartActivity(context, intent, null)
    } catch (_: Exception) {
    }
}
