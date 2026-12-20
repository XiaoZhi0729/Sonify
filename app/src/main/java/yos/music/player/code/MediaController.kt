package yos.music.player.code

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import androidx.annotation.OptIn
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.PlaybackException
import androidx.media3.common.Rating
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import cn.lyric.getter.api.API
import cn.lyric.getter.api.data.ExtraData
import cn.lyric.getter.api.tools.Tools
import com.blankj.utilcode.util.ResourceUtils.getDrawable
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.code.usb.UsbExclusiveStatus
import yos.music.player.MainActivity
import yos.music.player.R
import yos.music.player.code.MediaController.mediaControl
import yos.music.player.code.MediaController.mediaSession
import yos.music.player.code.MediaController.musicPlaying
import yos.music.player.code.MediaController.onServiceRunning
import yos.music.player.code.utils.lrc.YosLrcFactory
import yos.music.player.code.utils.lrc.YosTtmlParser
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.lrc.LyricDiskCache
import yos.music.player.code.utils.lrc.LocalLyricCache
import yos.music.player.code.utils.lrc.LyricLoadCoordinator
import yos.music.player.code.utils.lrc.LyricRenderWarmup
import yos.music.player.code.utils.lrc.LyricEntry
import yos.music.player.code.utils.lrc.LyricInfoSerializer
import yos.music.player.code.MediaController as YosControllerObject
import yos.music.player.code.livesort.LiveSortTransitionController
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.code.utils.player.CrossfadeExo
import yos.music.player.code.utils.player.LiveSortAudioAnalyzer
import yos.music.player.code.vocalsep.VocalSeparationController
import yos.music.player.code.utils.player.SessionLyricTitles
import yos.music.player.code.utils.player.FadeExo
import yos.music.player.code.utils.player.FadeExo.fadePause
import yos.music.player.code.utils.player.FadeExo.fadePlay
import yos.music.player.code.utils.player.OnlineFailureKind
import yos.music.player.code.utils.player.OnlineSkipPolicy
import yos.music.player.code.utils.player.SinglePlayQueueAction
import yos.music.player.code.utils.player.resolveSinglePlayQueueAction
import yos.music.player.code.utils.player.OnlineSkipState
import yos.music.player.code.utils.player.QueueAutoplayController
import yos.music.player.code.utils.player.ShuffleNavigationHistory
import yos.music.player.code.utils.player.buildRawQueueKeys
import yos.music.player.code.utils.player.playbackOrderIndices
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.coverCacheKey
import yos.music.player.ui.widgets.basic.hiresCoverUrl
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.MusicLibrary.toMediaItem
import yos.music.player.data.libraries.MusicLibrary.toYosMediaItem
import yos.music.player.data.libraries.PlayListV1
import yos.music.player.data.libraries.PlayStatus
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.listentogether.ListenTogetherPlayerAdapter
import yos.music.player.data.listentogether.OwnerPlayRejection
import yos.music.player.data.listentogether.shouldPromptGuestPlay
import yos.music.player.data.listentogether.toRoomSong
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.uri
import yos.music.player.data.objects.CacheSongIndex
import yos.music.player.data.objects.MainViewModelObject
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.objects.PersonalFmObject
import yos.music.player.data.repositories.CachedQualityPreference
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.IntentSource
import yos.music.player.data.repositories.KugouAuthInvalidException
import yos.music.player.data.repositories.KugouNotLoggedInException
import yos.music.player.data.repositories.KugouVerificationRequiredException
import yos.music.player.data.repositories.KugouSignatureRejectedException
import yos.music.player.data.repositories.KugouTokenRejectedException
import yos.music.player.data.repositories.NetworkKind
import yos.music.player.data.repositories.NetworkObserver
import yos.music.player.data.repositories.PlaybackRequestPurpose
import yos.music.player.data.repositories.KugouQuality
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.KugouRepository.withPlayableUri
import yos.music.player.data.repositories.ListeningGradeTracker
import yos.music.player.data.repositories.ListenReportService
import yos.music.player.data.repositories.SongPlayabilityStore
import yos.music.player.data.repositories.PerSongQualityIntent
import yos.music.player.data.repositories.QualityIntentResolver
import yos.music.player.data.repositories.QualitySwitchPolicy
import yos.music.player.data.repositories.QualityTrace
import yos.music.player.native.KugouApiService

@Stable
object MediaController {
    @Stable
    val mainMusicList: List<YosMediaItem>
        get() = MusicLibrary.songs

    @Stable
    var playingMusicList = mutableStateOf<List<YosMediaItem>?>(null)

    /**
     * 当前播放队列是否为私人FM队列（画廊/电台页 prepare 时置位）。
     * FM 队列需要"边播边补"：自动换曲接近队尾时拉新歌追加进**活动队列**
     * （普通播放页听FM也能无限续），且 PersonalFmObject 与播放队列同序增长、
     * 三端（画廊/播放页/电台页）顺序与状态同源。任何非 FM 的 prepare 重置为 false。
     */
    @Stable
    var isFmQueue = mutableStateOf(false)

    /** 当前播放队列的来源名称（如歌单名、专辑名、每日推荐等；为空时 UI 回退为「播放队列」）。 */
    @Stable
    var queueTitle = mutableStateOf<String?>(SettingsLibrary.LastQueueTitle.takeIf { it.isNotBlank() })

    /** 队列真实顺序或时间线变化的版本号，驱动播放列表页重算顺序/随机映射。 */
    @Stable
    val queueOrderVersion = mutableIntStateOf(0)

    /** 播放器当前激活曲目的原始 timeline 索引，供播放列表页稳定定位当前曲。 */
    @Stable
    val currentRawIndex = mutableIntStateOf(-1)

    internal const val CMD_SET_SHUFFLE_ORDER = "yos.music.player.SET_SHUFFLE_ORDER"
    internal const val EXTRA_SHUFFLE_ORDER = "shuffle_order"

    @Stable
    var mediaControl: MediaController? = null

    @Stable
    var musicPlaying = mutableStateOf<YosMediaItem?>(null)

    @Stable
    var mediaSession: MediaSession? = null

    private val shuffleNavigationHistory = ShuffleNavigationHistory()

    private val externalAudioLock = Any()
    private var pendingExternalAudio: ExternalAudioIntentHandler.AudioViewRequest? = null

    fun hasPendingExternalAudio(): Boolean = synchronized(externalAudioLock) {
        pendingExternalAudio != null
    }

    /**
     * 播放外部 `ACTION_VIEW` 传入的音频：
     * - 若 `mediaControl` 已连接，立即在 IO 线程解析元数据并起播。
     * - 若仍在冷启动建连中，暂存请求，由 [YosBasicApplication] 在控制器就绪后消费并跳过历史恢复。
     */
    fun playExternalAudio(context: Context, request: ExternalAudioIntentHandler.AudioViewRequest) {
        val controllerReady = synchronized(externalAudioLock) {
            if (mediaControl == null) {
                pendingExternalAudio = request
                false
            } else {
                pendingExternalAudio = null
                true
            }
        }
        if (controllerReady) {
            launchExternalAudio(context.applicationContext, request)
        }
    }

    /**
     * 消费冷启动期间暂存的外部音频请求；若无待播请求则返回 `false`。
     */
    suspend fun consumePendingExternalAudio(context: Context): Boolean {
        val request = synchronized(externalAudioLock) {
            val req = pendingExternalAudio
            pendingExternalAudio = null
            req
        } ?: return false
        val item = ExternalAudioIntentHandler.resolveExternalAudioItem(
            context.applicationContext,
            request.uri,
            request.mimeType
        )
        prepare(item, listOf(item), play = true)
        return true
    }

    private fun launchExternalAudio(
        appContext: Context,
        request: ExternalAudioIntentHandler.AudioViewRequest
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            val item = ExternalAudioIntentHandler.resolveExternalAudioItem(
                appContext,
                request.uri,
                request.mimeType
            )
            prepare(item, listOf(item), play = true)
        }
    }

    /** 队列编辑后等待 controller 时间线回推的上限；超时只记诊断，不判失败。 */
    private const val QUEUE_APPLY_TIMEOUT_MS = 300L

    /**
     * UI 动作：重备并续播当前曲（风控提示里的「重试」）。
     *
     * 错误态下光 `play()` 不会重新加载，必须 `prepare()`；同时先清掉失败锁存，
     * 否则刚重备就被上一轮预算判成"又失败"，直接进 STOP。
     */
    fun retryCurrentPlayback(reason: String) {
        OnlineSkipState.onUserIntent(reason)
        runCatching { mediaControl?.fadePlay() }
        runCatching { mediaControl?.prepare() }
    }

    /** UI 动作：验证通过后继续播当前曲（清退避预算，视为账号级失败已解除）。 */
    fun resumeAfterVerified() {
        OnlineSkipState.reset("verified")
        runCatching { mediaControl?.fadePlay() }
        runCatching { mediaControl?.prepare() }
    }

    /**
     * 服务侧转场回调同步随机路径游标：手动 seek 后确认位置，自然播放/外部命令
     * 若偏离路径则以实际曲目重锚。非随机模式直接清空。
     */
    internal fun syncShuffleHistory(controller: Player?, mediaId: String?) {
        if (controller?.shuffleModeEnabled != true) {
            shuffleNavigationHistory.clear()
            return
        }
        shuffleNavigationHistory.observe(
            (0 until controller.mediaItemCount).mapNotNull { controller.getMediaItemAt(it).mediaId },
            mediaId
        )
    }

    /** 随机关闭：手动切歌回到 Media3 原语义，旧轮次路径不再有意义。 */
    internal fun clearShuffleHistory() = shuffleNavigationHistory.clear()

    // ---------- 倍速播放 ----------

    /**
     * 设置播放倍速并持久化。mediaControl 的调用须主线程；
     * 服务侧在 onCreate 时应用持久化值，跨进程重启保持用户选择。
     */
    fun applyPlaybackSpeed(speed: Double) {
        if (UsbExclusiveController.enabled) return
        SettingsLibrary.PlaybackSpeed = speed
        // 倍速一变，已在途的过渡曲线长度就错了（窗口按倍速折算）：作废，下一次重新起
        CrossfadeExo.abort("speed")
        CoroutineScope(Dispatchers.Main).launch {
            mediaControl?.setPlaybackSpeed(speed.toFloat())
        }
    }

    // ---------- 在线音质 ----------

    /**
     * 应用级 Context：由 Application 与播放服务 onCreate 注入。
     * 切档时要读偏好与网络形态；未注入时（理论上不会：能切档说明已在播放）
     * 退回"只记意图、不强制重解析"，绝不拿 null 当"按 WiFi 档"的借口。
     */
    @Volatile
    var appContext: android.content.Context? = null

    /** 当前在线曲的 hash（本地曲 / 未开播 / 无占位符时 null）。 */
    fun currentOnlineHash(): String? =
        musicPlaying.value?.uri
            ?.takeIf { it.scheme == KugouRepository.PLACEHOLDER_SCHEME }
            ?.lastPathSegment

    /** 上一次切换的协程 Job：新意图取消旧探测（采用最新意图，不排队也不防抖）。 */
    private var qualitySwitchJob: Job? = null

    /** 冷启动暂不播放时在后台轻量预取当前在线曲目的音质事实，避免音质胶囊卡在 "..."。 */
    private var idleQualityPrefetchJob: Job? = null

    /**
     * 在不调用 `ExoPlayer.prepare()` 的前提下预取当前在线曲目的音质事实：
     * - 优先检查本地整首缓存（零网络），命中则直接写入 [KugouRepository.recordCachedPlayback]；
     * - 否则以 [PlaybackRequestPurpose.QUALITY_PROBE] 走一次轻量解析（同时预热 `urlCache` 与能力表）；
     * - 失败（离线无缓存/未登录等）时仅在仍为当前曲目且尚无事实时标记 [QualityVerdict.UNKNOWN]，不弹错误、不跳歌。
     */
    fun prefetchIdleOnlineQuality(hash: String) {
        val normalizedHash = hash.lowercase()
        if (KugouRepository.factOf(normalizedHash) != null) return
        val ctx = appContext ?: return
        idleQualityPrefetchJob?.cancel()
        idleQualityPrefetchJob = CoroutineScope(Dispatchers.IO).launch {
            if (KugouRepository.factOf(normalizedHash) != null) return@launch
            val decision = QualityIntentResolver.resolve(normalizedHash, ctx)
            val cacheFacts = runCatching { OnlineAudioCache.cacheFactsOf(ctx, normalizedHash) }
                .getOrDefault(OnlineAudioCache.CacheFacts.EMPTY)
            val upgrade = if (
                decision.source == IntentSource.MOBILE_PREF &&
                NetworkObserver.kind(ctx) == NetworkKind.METERED
            ) {
                runCatching {
                    CachedQualityPreference.choose(
                        intentTier = decision.tier,
                        durationMs = CacheSongIndex.durationOf(normalizedHash),
                        cachedBytes = { tier -> cacheFacts.cachedBytes[tier] ?: 0L },
                        fullyCached = { tier -> tier in cacheFacts.fullyCached },
                        estimateTotal = KugouQuality::estimateTotalBytes
                    )
                }.getOrNull()
            } else {
                null
            }
            if (upgrade != null && upgrade.fullyCached) {
                KugouRepository.recordCachedPlayback(
                    normalizedHash,
                    decision.tier,
                    decision.source,
                    upgrade.tier
                )
                return@launch
            }
            if (decision.tier in cacheFacts.fullyCached) {
                KugouRepository.recordCachedPlayback(
                    normalizedHash,
                    decision.tier,
                    decision.source,
                    decision.tier
                )
                return@launch
            }
            val targetTier = upgrade?.tier ?: decision.tier
            try {
                KugouRepository.resolvePlayUrlDetailedBlocking(
                    normalizedHash,
                    targetTier,
                    decision.source,
                    PlaybackRequestPurpose.QUALITY_PROBE
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                if (currentOnlineHash()?.equals(normalizedHash, ignoreCase = true) == true) {
                    KugouRepository.markFactUnknownIfAbsent(
                        normalizedHash,
                        decision.tier,
                        decision.source
                    )
                }
            }
        }
    }

    /**
     * 播放页/更多菜单选档：**只作用于本首**，不触碰设置页的 WiFi/流量偏好（A4/A5）。
     *
     * 历史上这里把 WiFi 与流量两档一并写死：用户以为在改"这一首"，实际永久改掉了
     * 全局分设且不可撤销——两处设置冲突的全部来源。
     *
     * 两条早退保证零无谓中断（A3）：
     *  ① 意图未变 → 不发解析、不重建媒体周期；
     *  ② 新档实际拿到的仍是同一规格 → 只记结论，不重开（用户不该为"没有变化的选择"听到一次卡顿）。
     * 探测失败 → 撤销刚写入的覆盖并保留现场（A2：不跳歌、不留错误的"以后都试高档"）。
     */
    fun requestQualityForCurrentSong(tier: String) {
        val hash = currentOnlineHash() ?: return
        val normalized = KugouQuality.parse(tier) ?: return
        // 不用时间窗口防抖：新意图直接取消旧探测（下面 cancel），幂等且不会错过最后一次点击
        qualitySwitchJob?.cancel()

        if (QualitySwitchPolicy.before(
                target = normalized,
                pending = KugouRepository.pendingTierOf(hash),
                factIntent = KugouRepository.factOf(hash)?.intentTier,
                override = PerSongQualityIntent.overrideOf(hash)
            ) == QualitySwitchPolicy.Before.NOOP_INTENT_UNCHANGED
        ) {
            // 早退 ①：用户点了当前已生效（或正在切过去）的那一档——什么都不做，
            // 理由由菜单里那一行的结论 chip 说明，不需要重新跑一次解析
            QualityTrace.log("SWITCH_NOOP", "hash" to hash, "tier" to normalized, "why" to "intent_unchanged")
            return
        }
        val previousOverride = PerSongQualityIntent.overrideOf(hash)
        val previousPlayingTier = KugouRepository.actualQualityOf(hash)
        PerSongQualityIntent.setOverride(hash, normalized)
        qualitySwitchJob = CoroutineScope(Dispatchers.Main).launch {
            switchTo(
                hash,
                QualityIntentResolver.Decision(normalized, IntentSource.PER_SONG),
                previousPlayingTier
            ) { restored ->
                // 探测失败：回滚本曲覆盖，别让一次失败的选择绑架后续所有播放
                if (restored) {
                    if (previousOverride == null) PerSongQualityIntent.clearOverride(hash)
                    else PerSongQualityIntent.setOverride(hash, previousOverride)
                }
            }
        }
    }

    /**
     * 音质切换的唯一提交路径：先探测（不动现场）→ 有变化才重建媒体周期。
     * [onFailureRollback] 在探测失败时回调（供调用方回滚自己的意图写入）。
     */
    private suspend fun switchTo(
        hash: String,
        decision: QualityIntentResolver.Decision,
        previousPlayingTier: String?,
        onFailureRollback: (Boolean) -> Unit = {}
    ) {
        QualityTrace.userSwitchCount++
        // 显式意图：作废本曲负缓存、丢掉高于目标的缓存（A2），但保留事实与其余 URL
        // 缓存（不闪空、不丢兜底弹药）
        KugouRepository.prepareForExplicitSwitch(hash, decision.tier)
        val fact = withContext(Dispatchers.IO) {
            KugouRepository.probeForSwitch(hash, decision)
        }
        when (QualitySwitchPolicy.after(
            probeFailed = fact == null,
            obtained = fact?.playingTier,
            previousPlaying = previousPlayingTier
        )) {
            // 探测失败：回滚用户刚写的意图，现场不动
            QualitySwitchPolicy.After.ROLLBACK -> onFailureRollback(true)

            // 早退 ②：拿到的还是同一个规格 → 不重开
            QualitySwitchPolicy.After.NO_RELOAD -> {
                KugouRepository.clearPending(hash)
                QualityTrace.log(
                    "SWITCH_NO_RELOAD", "hash" to hash, "tier" to decision.tier,
                    "stamped" to fact?.playingTier
                )
            }

            // 确有变化：恰好一次重开（进度与播放态由提交路径保持）
            QualitySwitchPolicy.After.COMMIT_RELOAD -> {
                QualityTrace.userSwitchCausedReload++
                commitReload()
            }
        }
    }

    /**
     * 设置页偏好变更后的立即生效：仍走同一条"先探测、有变化才重开"的事务路径。
     * 直接返回（本地曲、未开播、无队列）时不做任何事。
     */
    suspend fun reapplyOnlineQuality() {
        val hash = currentOnlineHash() ?: return
        val decision = appContext?.let { QualityIntentResolver.resolve(hash, it) } ?: return
        switchTo(hash, decision, KugouRepository.actualQualityOf(hash))
    }

    // ---------- 睡眠定时器 ----------

    /** 睡眠定时器剩余秒数（0=未启用）；每秒回流的响应式状态，UI 直接订阅。 */
    val sleepTimerRemainingSeconds = mutableIntStateOf(0)

    private var sleepTimerJob: Job? = null

    /** "播完当前曲再暂停"到点后挂的一次性监听；触发或手动取消后即注销。 */
    private var sleepEndListener: Player.Listener? = null

    /**
     * 启动睡眠定时器：到点仅暂停播放（不清队列，对齐上游 md3Music）。
     * 挂 object 而非 Compose/Activity——后台播放时 UI 层协程不可靠；
     * 剩余时间按绝对截止时刻换算（每 250ms 校准，不受单个 delay 漂移影响）；
     * 进程被杀定时自然消失（与上游行为一致）。
     */
    fun startSleepTimer(minutes: Int) {
        YosDiagnostics.log("SLEEP_START", "minutes" to minutes)
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        // 重设定时同时作废上一轮到点后可能仍在等待的"播完再暂停"检查点
        stopSleepEndWatcher()
        if (minutes <= 0) {
            sleepTimerRemainingSeconds.intValue = 0
            return
        }
        val deadlineMs = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerJob = CoroutineScope(Dispatchers.Main).launch {
            while (true) {
                val remainMs = deadlineMs - System.currentTimeMillis()
                if (remainMs <= 0) break
                sleepTimerRemainingSeconds.intValue = ((remainMs + 999) / 1000).toInt()
                delay(250)
            }
            sleepTimerRemainingSeconds.intValue = 0
            sleepTimerJob = null
            onSleepTimerElapsed()
        }
    }

    /**
     * 到点动作。开关关：立即淡出暂停（原行为）。
     * 开关开：不立即暂停，挂一个一次性检查点等当前曲自然播完再淡出暂停；
     * 期间用户手动切歌/清除队列（非自然推进）只作废旧检查点、不再暂停，
     * 保证只在"到达设定时间且未手动取消"的场景下生效，不干扰队列其他操作。
     *
     * 挂上检查点的同时必须挂起平滑过渡：这两条语义直接对立——"播完就停"要的是
     * 这一首结束后的安静，而过渡做的事就是把下一首的前几秒淡入进来放完。不挂闩的话，
     * abort 只能拦当前一轮，150ms 后引擎会重新预告一条新的，现象就是"下一首响了 5 秒才停"。
     */
    private fun onSleepTimerElapsed() {
        YosDiagnostics.log("SLEEP_FIRED", "finishCurrent" to SettingsLibrary.EnableFinishCurrentSongBeforePause)
        val controller = mediaControl ?: return
        if (!SettingsLibrary.EnableFinishCurrentSongBeforePause) {
            runCatching { controller.fadePause() }
            return
        }
        stopSleepEndWatcher()
        // 放在 stopSleepEndWatcher 之后：那里会把上一轮的闩解开，本行重新挂上
        CrossfadeExo.suspend("sleep_finish_current")
        val finishingMediaId = controller.currentMediaItem?.mediaId
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Rebinding an output restores this same item and must retain the sleep hold.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                    finishingMediaId != null && mediaItem?.mediaId == finishingMediaId
                ) return
                // 当前曲自然播完：含进下一首（AUTO）与单曲循环播完这一遍（REPEAT），
                // 两者都算"这首听完了"，到点就该停；手动切歌（SEEK/PLAYLIST_CHANGED）
                // 不作暂停，只作废检查点。
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    runCatching { mediaControl?.fadePause() }
                }
                stopSleepEndWatcher()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // 单曲/队末自然结束（无下一首可进）
                if (playbackState == Player.STATE_ENDED) {
                    runCatching { mediaControl?.fadePause() }
                    stopSleepEndWatcher()
                }
            }
        }
        sleepEndListener = listener
        runCatching { controller.addListener(listener) }
    }

    /**
     * 注销"播完当前曲再暂停"的一次性监听（触发后、或重设/手动取消定时器时调用）。
     * internal：播放服务在重备（[OnlineSkipState] 的退避重试）前也要作废它——
     * `prepare()` 会产生一次 REPEAT 过渡，不作废就会把刚自愈成功的歌误判成"播完了"而暂停。
     */
    internal fun stopSleepEndWatcher() {
        val listener = sleepEndListener ?: return
        runCatching { mediaControl?.removeListener(listener) }
        sleepEndListener = null
        // 检查点不在了（已触发/被取消）就恢复过渡：下一首自然播完时该淡还是淡
        CrossfadeExo.resume("sleep_finish_current")
    }

    fun cancelSleepTimer() {
        YosDiagnostics.log("SLEEP_STOP")
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerRemainingSeconds.intValue = 0
        // 到点后处于"等当前曲播完"的窗口内时，手动取消一并作废该检查点
        stopSleepEndWatcher()
    }

    // ---------- 播放队列编辑 ----------

    /**
     * 队列编辑后的三同步：Media3 timeline（权威顺序）→ playingMusicList 快照 → MMKV 持久化。
     * 快照与 timeline 失位会导致点击切歌索引错位，任何队列变更后必须调用。
     * 持久化条件与 prepare 保持一致（无条件落盘）：本地库为空的设备（如无本地音乐的平板）
     * 也必须持久化队列，否则编辑后重启丢队列。
     */
    private suspend fun syncQueueSnapshot(extra: YosMediaItem? = null) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        val timeline = controller.currentTimeline
        // 发布条目不携带自有 extras（见 MusicLibrary.toMediaItem），timeline 读回的
        // 重建值缺时长等字段：按 mediaId 与编辑前的队列快照合并取完整条目。
        // 再退一步查库：车载蓝牙歌词会把条目 title 改写成歌词行，快照缺失时
        // 直接用 rebuilt 会把这个临时标题持久化进队列。
        // extra 是刚插入、快照和库里都还没有的条目（如搜索结果里的歌）。
        val known = playingMusicList.value.orEmpty().associateBy { it.mediaId }
            .toMutableMap()
            .apply { extra?.mediaId?.let { put(it, extra) } }
        val library = MusicLibrary.songs.associateBy { it.mediaId }
        val newList = if (timeline.isEmpty) emptyList()
        else (0 until timeline.windowCount).map { i ->
            val rebuilt = timeline.getWindow(i, Timeline.Window()).mediaItem.toYosMediaItem()
            // 归一化后落盘：历史快照里的 uri=null 条目（旧版「下一首」原样入队）就此自愈，
            // 否则重启恢复时仍会把不可播条目塞回队列。
            (known[rebuilt.mediaId] ?: library[rebuilt.mediaId] ?: rebuilt).withPlayableUri()
        }
        playingMusicList.value = newList
        currentRawIndex.intValue = controller.currentMediaItemIndex
        queueOrderVersion.intValue++
        QueueAutoplayController.onQueueEntriesChanged(buildRawQueueKeys(newList))
        MusicLibrary.updatePlayList(PlayListV1(mainMusicList, newList))
    }

    /**
     * 读取当前播放器真实的播放顺序索引（顺序模式下为 `0 until n`，随机模式下为 Media3 实际随机顺序）。
     */
    fun currentPlaybackOrder(): List<Int> {
        val list = playingMusicList.value.orEmpty()
        if (list.isEmpty()) return emptyList()
        val controller = mediaControl ?: return list.indices.toList()
        val indices = runCatching { controller.playbackOrderIndices() }.getOrNull()
        return if (indices != null && indices.size == list.size) indices else list.indices.toList()
    }

    /** 随机模式下拖拽重排：通过自定义会话命令直接改写底层 ExoPlayer 的 ShuffleOrder。 */
    suspend fun setShuffleOrder(order: IntArray) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        if (order.isEmpty() || order.size != controller.mediaItemCount) return@withContext
        CrossfadeExo.abort("queue_shuffle_move")
        val args = Bundle().apply { putIntArray(EXTRA_SHUFFLE_ORDER, order) }
        controller.sendCustomCommand(SessionCommand(CMD_SET_SHUFFLE_ORDER, Bundle.EMPTY), args)
        queueOrderVersion.intValue++
    }

    /** 清空历史记录：移除当前曲之前（按真实播放顺序）的全部已播曲目，不影响当前曲与待播列表。 */
    suspend fun clearQueueHistory() = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        val order = currentPlaybackOrder()
        val curRaw = controller.currentMediaItemIndex
        val curPos = order.indexOf(curRaw)
        if (curPos <= 0) return@withContext
        val toRemove = order.take(curPos)
            .filter { it in 0 until controller.mediaItemCount }
            .sortedDescending()
        if (toRemove.isEmpty()) return@withContext
        CrossfadeExo.abort("queue_clear_history")
        toRemove.forEach { controller.removeMediaItem(it) }
        syncQueueSnapshot()
    }

    /** 在当前队列中直接跳播到指定原始索引（避免走 prepare 的全表比对）。 */
    suspend fun seekToQueueRawIndex(rawIndex: Int) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        val list = playingMusicList.value.orEmpty()
        if (rawIndex !in 0 until controller.mediaItemCount) return@withContext
        CrossfadeExo.abort("queue_seek")
        list.getOrNull(rawIndex)?.let { ensureOnlineLyric(it) }
        controller.seekToDefaultPosition(rawIndex)
        controller.fadePlay()
        currentRawIndex.intValue = rawIndex
        queueOrderVersion.intValue++
    }

    /**
     * 向活动播放队列**队尾**追加条目（不打断播放）：Media3 `addMediaItems` 不触碰
     * currentPosition/playWhenReady。FM 补货专用——拉到的新批同序进队列，
     * 快照经 [syncQueueSnapshot] 三同步（timeline → playingMusicList → MMKV）。
     * FM 队列 prepare 时 shuffle 恒为 false，无随机乱序插入问题。
     */
    suspend fun appendToQueue(items: List<YosMediaItem>) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        if (items.isEmpty()) return@withContext
        controller.addMediaItems(
            controller.mediaItemCount,
            items.map { it.withPlayableUri().toMediaItem() }
        )
        syncQueueSnapshot()
        YosDiagnostics.log("FM_APPEND", "n" to items.size, "q" to controller.mediaItemCount)
    }

    /** 队列内拖拽重排（Media3 原生 moveMediaItem，随机顺序由 Media3 自管不受影响）。 */
    suspend fun moveQueueItem(from: Int, to: Int) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        val count = controller.mediaItemCount
        if (from !in 0 until count || to !in 0 until count || from == to) return@withContext
        // 重排会改动"下一首"是谁，副 player 里备好的那首可能就是错的：直接作废，不赌
        CrossfadeExo.abort("queue_move")
        YosDiagnostics.log("SRC", "fn" to "moveQueueItem")
        controller.moveMediaItem(from, to)
        syncQueueSnapshot()
    }

    /** 「下一首播放」的结果；菜单按它选文案，不再靠"有没有抛异常"判断。 */
    enum class PlayNextOutcome { Added, Cancelled, StartedPlayback, Failed }

    /** 「最后播放」的结果。 */
    enum class PlayLastOutcome { Added, StartedPlayback, Failed }

    /** 队列操作的单步撤销记录（供滑动提示胶囊「撤销」按钮恢复）。 */
    sealed class QueueUndoAction {
        data class RemoveInserted(
            val mediaId: String,
            val preferredIndex: Int,
            val fromTail: Boolean = false,
        ) : QueueUndoAction()

        data class MoveBack(
            val mediaId: String,
            val fromIndex: Int,
            val toIndex: Int,
        ) : QueueUndoAction()
    }

    /**
     * 「下一首播放」：把歌曲排到当前曲之后；如果它已经是下一首且 [toggleIfAlreadyNext] 为 true，
     * 再点一次则取消——**从播放列表里移除「下一首」这个位置上的条目**（不是按 mediaId 另找一首）。
     *
     * 三处必须显式处理：
     * - 随机关闭：Media3 的 shuffle order 与时间线索引互相独立，`addMediaItem(index)`
     *   只分配时间线索引，新歌在 shuffle order 里仍是随机位置，不能保证成为"下一首"；
     *   与项目「任何播放入口必须显式关随机」的既有约定一致。
     * - 单曲循环改列表循环：否则当前曲播完会重播自己，违背"下一首播放"。
     * - 队列编辑走 controller 的直连 API（与队列页拖拽 `moveQueueItem` 同一条路），
     *   不绕自定义 session command：那条路要多一次异步往返，事后校验一旦有时序偏差
     *   就只能抛异常，界面上表现为"添加失败"，而队列其实可能已经改对了。
     */
    suspend fun playNext(
        source: YosMediaItem,
        toggleIfAlreadyNext: Boolean = true,
    ): PlayNextOutcome = playNextWithUndo(source, toggleIfAlreadyNext).first

    suspend fun playNextWithUndo(
        source: YosMediaItem,
        toggleIfAlreadyNext: Boolean = false,
    ): Pair<PlayNextOutcome, QueueUndoAction?> {
        // 菜单拿到的是列表行的展示条目（uri=null）：入队前补回 kugou:// 占位符，
        // 否则播到它必报 FileDataSource ENOENT，还会把快照和时间线搞错位。
        val item = source.withPlayableUri()
        return try {
            withContext(Dispatchers.Main) { playNextOnMain(item, toggleIfAlreadyNext) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            // 之前调用方用 runCatching 把异常整个吞掉，几种完全不同的失败在界面上长得一模一样。
            YosDiagnostics.log("PLAY_NEXT_FAIL", "mediaId" to item.mediaId, "err" to error.toString())
            PlayNextOutcome.Failed to null
        }
    }

    private suspend fun playNextOnMain(
        item: YosMediaItem,
        toggleIfAlreadyNext: Boolean,
    ): Pair<PlayNextOutcome, QueueUndoAction?> =
        withContext(Dispatchers.Main) {
            val controller = mediaControl ?: return@withContext PlayNextOutcome.Failed to null
            val mediaId = item.mediaId ?: return@withContext PlayNextOutcome.Failed to null
            if (controller.mediaItemCount == 0) {
                // 队列为空没有"下一首"，直接起播
                prepare(item, listOf(item))
                return@withContext PlayNextOutcome.StartedPlayback to null
            }
            // 插入会改变"下一首"是谁，副 player 预取的那首作废
            CrossfadeExo.abort("play_next")
            if (controller.shuffleModeEnabled) controller.shuffleModeEnabled = false
            if (controller.repeatMode == REPEAT_MODE_ONE) controller.repeatMode = REPEAT_MODE_ALL
            YosDiagnostics.log("SRC", "fn" to "playNext", "mediaId" to mediaId)

            val currentIndex = controller.currentMediaItemIndex
            if (currentIndex == C.INDEX_UNSET) return@withContext PlayNextOutcome.Failed to null
            val nextIndex = currentIndex + 1
            val nextMediaId = if (nextIndex < controller.mediaItemCount) {
                controller.getMediaItemAt(nextIndex).mediaId
            } else null

            // 已经是下一首：菜单里再点一次 = 取消；左/右滑手势（toggleIfAlreadyNext=false）保持其在队首不取消。
            if (nextMediaId == mediaId) {
                if (!toggleIfAlreadyNext) return@withContext PlayNextOutcome.Added to null
                val countBefore = controller.mediaItemCount
                controller.removeMediaItem(nextIndex)
                awaitQueueApplied(controller) { it.mediaItemCount < countBefore }
                syncQueueSnapshot()
                return@withContext PlayNextOutcome.Cancelled to null
            }

            val existingIndex = (0 until controller.mediaItemCount).firstOrNull {
                controller.getMediaItemAt(it).mediaId == mediaId
            }
            if (existingIndex != null && existingIndex != currentIndex) {
                // 移到当前曲之后：from<current 时当前曲会左移一位，目标位置取 current
                val to = if (existingIndex < currentIndex) currentIndex else currentIndex + 1
                controller.moveMediaItem(existingIndex, to)
                awaitNextIs(controller, mediaId)
                syncQueueSnapshot()
                return@withContext PlayNextOutcome.Added to QueueUndoAction.MoveBack(mediaId, to, existingIndex)
            }

            // 不在队列，或就是当前曲（插副本实现"再播一次"）
            val insertIndex = nextIndex.coerceIn(0, controller.mediaItemCount)
            controller.addMediaItem(insertIndex, item.toMediaItem())
            awaitNextIs(controller, mediaId)
            // 快照按 mediaId 合并；新条目只有这里手里有完整字段
            syncQueueSnapshot(extra = item)
            PlayNextOutcome.Added to QueueUndoAction.RemoveInserted(mediaId, insertIndex, fromTail = false)
        }

    /**
     * 「最后播放」：把歌曲追加到当前播放队列的末尾（若队列为空则直接起播）。
     */
    suspend fun playLast(source: YosMediaItem): PlayLastOutcome = playLastWithUndo(source).first

    suspend fun playLastWithUndo(source: YosMediaItem): Pair<PlayLastOutcome, QueueUndoAction?> {
        val item = source.withPlayableUri()
        return try {
            withContext(Dispatchers.Main) { playLastOnMain(item) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            YosDiagnostics.log("PLAY_LAST_FAIL", "mediaId" to item.mediaId, "err" to error.toString())
            PlayLastOutcome.Failed to null
        }
    }

    private suspend fun playLastOnMain(item: YosMediaItem): Pair<PlayLastOutcome, QueueUndoAction?> =
        withContext(Dispatchers.Main) {
            val controller = mediaControl ?: return@withContext PlayLastOutcome.Failed to null
            val mediaId = item.mediaId ?: return@withContext PlayLastOutcome.Failed to null
            if (controller.mediaItemCount == 0) {
                prepare(item, listOf(item))
                return@withContext PlayLastOutcome.StartedPlayback to null
            }
            if (controller.repeatMode == REPEAT_MODE_ONE) controller.repeatMode = REPEAT_MODE_ALL
            YosDiagnostics.log("SRC", "fn" to "playLast", "mediaId" to mediaId)
            val countBefore = controller.mediaItemCount
            controller.addMediaItem(countBefore, item.toMediaItem())
            awaitQueueApplied(controller) { it.mediaItemCount > countBefore }
            syncQueueSnapshot(extra = item)
            PlayLastOutcome.Added to QueueUndoAction.RemoveInserted(mediaId, countBefore, fromTail = true)
        }

    /**
     * 仅将单曲加入当前播放队列并立即播放（不替换原有队列）。
     *
     * - 队列为空：直接以该单曲建单曲队列并起播；
     * - 歌曲已在当前队列：直接跳到该曲原位置播放（不重复插入、不打乱原队列顺序）；
     * - 歌曲不在当前队列：插入到当前播放曲之后（播完后顺接原队列下一首），先同步快照再跳转起播。
     */
    suspend fun playSingleInQueue(source: YosMediaItem, bypassRoomGuard: Boolean = false) {
        val item = source.withPlayableUri()
        if (!bypassRoomGuard) {
            val session = ListenTogetherObject.activeSession
            if (session != null && !session.closed) {
                if (session.isOwner) {
                    when (session.ownerPlaySong(item)) {
                        OwnerPlayRejection.HANDLED_BY_ROOM -> return
                        OwnerPlayRejection.NOT_IN_ROOM -> {
                            ListenTogetherObject.emitToast("一起听中，请先在房间内将歌曲加入歌单")
                            return
                        }
                        OwnerPlayRejection.NO_ROOM -> Unit
                    }
                } else if (shouldPromptGuestPlay(
                        inRoom = true,
                        isOwner = false,
                        isTakeoverTarget = session.isRoomTakeoverPlaybackActive || session.isRoomTakeoverTarget(item),
                    )
                ) {
                    val roomSong = item.toRoomSong()
                    withContext(Dispatchers.Main) {
                        ListenTogetherObject.showGuestPlayPrompt(
                            title = item.title.orEmpty(),
                            artist = item.artists.orEmpty(),
                            orderableSong = roomSong.takeIf { it.hash.isNotEmpty() },
                            onConfirmLeaveAndPlay = {
                                CoroutineScope(Dispatchers.Main).launch {
                                    ListenTogetherObject.exitRoom(dismiss = false, restorePreviousPlayback = false)
                                    playSingleInQueue(item, bypassRoomGuard = true)
                                }
                            },
                        )
                    }
                    return
                }
            }
        }
        withContext(Dispatchers.Main) {
            val controller = mediaControl ?: return@withContext
            val count = controller.mediaItemCount
            val queueIds = List(count) { idx -> controller.getMediaItemAt(idx).mediaId }
            when (val action = resolveSinglePlayQueueAction(queueIds, controller.currentMediaItemIndex, item.mediaId)) {
                SinglePlayQueueAction.PrepareSingle -> {
                    prepare(item, listOf(item))
                }

                is SinglePlayQueueAction.SeekExisting -> {
                    CrossfadeExo.abort("play_single_in_queue")
                    OnlineSkipState.onUserIntent("play_single_in_queue")
                    YosDiagnostics.log(
                        "SRC",
                        "fn" to "playSingleInQueue",
                        "op" to "seek_existing",
                        "mediaId" to item.mediaId,
                        "idx" to action.index
                    )
                    ensureOnlineLyric(item)
                    controller.seekToDefaultPosition(action.index)
                    if (controller.playbackState == Player.STATE_IDLE ||
                        controller.playbackState == Player.STATE_ENDED
                    ) {
                        controller.prepare()
                    }
                    controller.fadePlay()
                }

                is SinglePlayQueueAction.InsertAndSeek -> {
                    CrossfadeExo.abort("play_single_in_queue")
                    OnlineSkipState.onUserIntent("play_single_in_queue")
                    val countBefore = controller.mediaItemCount
                    val insertIndex = action.insertIndex.coerceIn(0, countBefore)
                    YosDiagnostics.log(
                        "SRC",
                        "fn" to "playSingleInQueue",
                        "op" to "insert",
                        "mediaId" to item.mediaId,
                        "idx" to insertIndex
                    )
                    controller.addMediaItem(insertIndex, item.toMediaItem())
                    val applied = awaitQueueApplied(controller) { it.mediaItemCount > countBefore }
                    // 先把完整元数据写入 playingMusicList 再切歌，避免 handleTrackSwitched 回退到缺字段的重建条目
                    syncQueueSnapshot(extra = item)
                    ensureOnlineLyric(item)
                    val afterCount = controller.mediaItemCount
                    val targetIndex = when {
                        insertIndex in 0 until afterCount &&
                            item.mediaId != null &&
                            controller.getMediaItemAt(insertIndex).mediaId == item.mediaId -> insertIndex
                        item.mediaId != null ->
                            (0 until afterCount).firstOrNull {
                                controller.getMediaItemAt(it).mediaId == item.mediaId
                            }
                        applied && insertIndex in 0 until afterCount -> insertIndex
                        else -> null
                    }
                    if (targetIndex == null) {
                        YosDiagnostics.log(
                            "PLAY_SINGLE_LATE",
                            "mediaId" to item.mediaId,
                            "q" to afterCount
                        )
                        return@withContext
                    }
                    controller.seekToDefaultPosition(targetIndex)
                    if (controller.playbackState == Player.STATE_IDLE ||
                        controller.playbackState == Player.STATE_ENDED
                    ) {
                        controller.prepare()
                    }
                    controller.fadePlay()
                }
            }
        }
    }

    /** 撤销一次「下一首播放」或「最后播放」入队操作。 */
    suspend fun undoQueueAction(action: QueueUndoAction) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        val count = controller.mediaItemCount
        if (count == 0) return@withContext
        CrossfadeExo.abort("queue_undo")
        when (action) {
            is QueueUndoAction.RemoveInserted -> {
                val currentIdx = controller.currentMediaItemIndex
                val targetIdx = when {
                    action.preferredIndex in 0 until count &&
                        action.preferredIndex != currentIdx &&
                        controller.getMediaItemAt(action.preferredIndex).mediaId == action.mediaId ->
                        action.preferredIndex
                    action.fromTail ->
                        (count - 1 downTo 0).firstOrNull {
                            it != currentIdx && controller.getMediaItemAt(it).mediaId == action.mediaId
                        }
                    else ->
                        (0 until count).firstOrNull {
                            it != currentIdx && controller.getMediaItemAt(it).mediaId == action.mediaId
                        }
                } ?: return@withContext
                controller.removeMediaItem(targetIdx)
                awaitQueueApplied(controller) { it.mediaItemCount < count }
                syncQueueSnapshot()
            }
            is QueueUndoAction.MoveBack -> {
                val curIdx = if (action.fromIndex in 0 until count &&
                    controller.getMediaItemAt(action.fromIndex).mediaId == action.mediaId
                ) {
                    action.fromIndex
                } else {
                    (0 until count).firstOrNull { controller.getMediaItemAt(it).mediaId == action.mediaId }
                } ?: return@withContext
                val destIdx = action.toIndex.coerceIn(0, count - 1)
                if (curIdx != destIdx) {
                    controller.moveMediaItem(curIdx, destIdx)
                    syncQueueSnapshot()
                }
            }
        }
    }

    private fun MediaController.nextMediaId(): String? {
        val index = getNextMediaItemIndex()
        return if (index == C.INDEX_UNSET) null else getMediaItemAt(index).mediaId
    }

    private suspend fun awaitNextIs(controller: MediaController, mediaId: String) {
        awaitQueueApplied(controller) { it.nextMediaId() == mediaId }
    }

    /**
     * 队列编辑是异步会话命令：controller 的时间线要等会话回推后才更新，立刻读会拿到旧值。
     * 这里只等一个有限窗口再同步快照；超时也照常继续——等待只用来对齐快照，**不作为失败**。
     */
    private suspend fun awaitQueueApplied(
        controller: MediaController,
        predicate: (MediaController) -> Boolean,
    ): Boolean {
        var waited = 0L
        while (true) {
            if (predicate(controller)) return true
            if (waited >= QUEUE_APPLY_TIMEOUT_MS) break
            delay(10)
            waited += 10
        }
        YosDiagnostics.log("QUEUE_EDIT_LATE", "waited" to QUEUE_APPLY_TIMEOUT_MS)
        return false
    }

    /**
     * 多选删除（索引自大向小删避免位移）。删除当前播放曲时 Media3 自动切到相邻曲；
     * 删空后播放器进入空闲，快照同步为空列表。
     */
    suspend fun removeQueueItems(indices: Collection<Int>) = withContext(Dispatchers.Main) {
        val controller = mediaControl ?: return@withContext
        // 同上：删到目的那首就会突然换曲，不如退回硬切
        CrossfadeExo.abort("queue_remove")
        YosDiagnostics.log("SRC", "fn" to "removeQueueItems", "n" to indices.size)
        indices
            .filter { it in 0 until controller.mediaItemCount }
            .sortedDescending()
            .forEach { controller.removeMediaItem(it) }
        syncQueueSnapshot()
    }

    /**
     * 在指定索引插回一首歌（用于队列左滑移除后的撤销恢复）。
     */
    suspend fun insertQueueItem(index: Int, source: YosMediaItem) = withContext(Dispatchers.Main) {
        val item = source.withPlayableUri()
        val controller = mediaControl ?: return@withContext
        if (controller.mediaItemCount == 0) {
            prepare(item, listOf(item))
            return@withContext
        }
        CrossfadeExo.abort("queue_restore")
        YosDiagnostics.log("SRC", "fn" to "insertQueueItem", "index" to index, "mediaId" to item.mediaId)
        val countBefore = controller.mediaItemCount
        val targetIndex = index.coerceIn(0, countBefore)
        controller.addMediaItem(targetIndex, item.toMediaItem())
        awaitQueueApplied(controller) { it.mediaItemCount > countBefore }
        syncQueueSnapshot(extra = item)
    }

    /**
     * 队列排序（破坏性重排，对齐上游 sortPlaylist 语义）：当前曲按 mediaId 重新定位并保留进度。
     */
    suspend fun sortQueue(comparator: Comparator<YosMediaItem>, descending: Boolean = false) =
        withContext(Dispatchers.Main) {
            val controller = mediaControl ?: return@withContext
            val current = playingMusicList.value ?: return@withContext
            val currentMediaId = controller.currentMediaItem?.mediaId
            // 排序是整时线重建，副 player 手里那首与新顺序不再对应
            CrossfadeExo.abort("queue_sort")
            YosDiagnostics.log("SRC", "fn" to "sortQueue")
            val sorted = if (descending) current.sortedWith(comparator.reversed())
            else current.sortedWith(comparator)
            val newIndex = sorted.indexOfFirst { it.mediaId == currentMediaId }.coerceAtLeast(0)
            controller.setMediaItems(sorted.map { it.toMediaItem() }, newIndex, controller.currentPosition)
            controller.prepare()
            syncQueueSnapshot()
        }

    // ---------- 手动切歌（唯一入口） ----------

    /**
     * 播放页/迷你条/横屏「上一首」「下一首」的唯一入口。两件事一起解决：
     *
     *  ① 埋点：按下即记 `SRC fn=ui_next`（带当时索引/队列长度/播放态）。此前手动传输命令在日志
     *     里完全隐形（只探得到 session 侧的外部命令），“切歌没反应”只能靠“PREPARE 之外的
     *     reason=2”间接反推，永远分不清“没发出 / 被吞 / 发出后被打回”。
     *  ② 恢复：source error 后播放器停在 IDLE，此时 `seekToNextMediaItem()` 只移动索引、不触发
     *     加载——用户视角就是“按了完全没反应”（真机日志实证：SKIP_LIMIT 锁死后按区间无任何
     *     TRANSITION）。IDLE 下必须补 `prepare()+play()`，与错误跳歌兜底同一套三行。
     *
     * 耳机/通知栏的 NEXT 由 MediaSession 内部直接打到底层 player，进不了本入口，
     * 靠 `TRANSITION` 行区分来源。
     */
    fun userSkipNext() = skipInternal(forward = true)

    /** 见 [userSkipNext]。 */
    fun userSkipPrevious() = skipInternal(forward = false)

    internal data class TrackSwipeSnapshot(
        val capturedIndex: Int,
        val capturedMediaId: String?,
        val previous: YosMediaItem?,
        val current: YosMediaItem,
        val next: YosMediaItem?,
    )

    internal fun canUserControlSkip(): Boolean {
        val session = ListenTogetherObject.activeSession ?: return true
        return session.closed || session.isOwner || session.playbackDetached
    }

    internal fun captureTrackSwipeSnapshot(current: YosMediaItem): TrackSwipeSnapshot {
        val controller = mediaControl
        if (controller == null || !canUserControlSkip()) {
            return TrackSwipeSnapshot(
                capturedIndex = -1,
                capturedMediaId = current.mediaId,
                previous = null,
                current = current,
                next = null,
            )
        }
        val capturedIndex = runCatching { controller.currentMediaItemIndex }.getOrDefault(C.INDEX_UNSET)
        val capturedMediaId = runCatching { controller.currentMediaItem?.mediaId }.getOrNull() ?: current.mediaId
        fun neighbor(forward: Boolean): YosMediaItem? {
            val targetIndex = resolveSwipeTargetIndex(controller, forward) ?: return null
            val item = runCatching { controller.getMediaItemAt(targetIndex) }.getOrNull() ?: return null
            return resolveYosMediaItem(item)
        }
        return TrackSwipeSnapshot(
            capturedIndex = capturedIndex,
            capturedMediaId = capturedMediaId,
            previous = neighbor(forward = false),
            current = current,
            next = neighbor(forward = true),
        )
    }

    internal fun resolveSwipeTarget(forward: Boolean): Pair<Int, String?>? {
        if (!canUserControlSkip()) return null
        val controller = mediaControl ?: return null
        val index = resolveSwipeTargetIndex(controller, forward) ?: return null
        val mediaId = runCatching { controller.getMediaItemAt(index).mediaId }.getOrNull()
        return index to mediaId
    }

    private fun resolveSwipeTargetIndex(controller: Player, forward: Boolean): Int? {
        val count = runCatching { controller.mediaItemCount }.getOrDefault(0)
        val currentIndex = runCatching { controller.currentMediaItemIndex }.getOrDefault(C.INDEX_UNSET)
        if (count <= 1 || currentIndex !in 0 until count) return null
        val candidateIndex = if (runCatching { controller.shuffleModeEnabled }.getOrDefault(false)) {
            val queueIds = (0 until count).mapNotNull {
                runCatching { controller.getMediaItemAt(it).mediaId }.getOrNull()
            }
            val currentId = runCatching { controller.currentMediaItem?.mediaId }.getOrNull()
                ?: return null
            val targetId = if (forward) {
                shuffleNavigationHistory.peekNext(queueIds, currentId)
            } else {
                shuffleNavigationHistory.peekPrevious(queueIds, currentId)
            } ?: return null
            (0 until count).firstOrNull {
                runCatching { controller.getMediaItemAt(it).mediaId }.getOrNull() == targetId
            } ?: return null
        } else {
            if (forward) {
                runCatching { controller.nextMediaItemIndex }.getOrDefault(C.INDEX_UNSET)
            } else {
                runCatching { controller.previousMediaItemIndex }.getOrDefault(C.INDEX_UNSET)
            }
        }
        if (candidateIndex == C.INDEX_UNSET || candidateIndex == currentIndex || candidateIndex !in 0 until count) {
            return null
        }
        return candidateIndex
    }

    private fun resolveYosMediaItem(item: MediaItem): YosMediaItem =
        playingMusicList.value?.firstOrNull { it.mediaId == item.mediaId }
            ?: MusicLibrary.songs.firstOrNull { it.mediaId == item.mediaId }
            ?: item.toYosMediaItem()

    private fun skipInternal(forward: Boolean) {
        val fn = if (forward) "ui_next" else "ui_prev"
        if (Looper.myLooper() == Looper.getMainLooper()) skipOnMain(fn, forward) else
            CoroutineScope(Dispatchers.Main).launch { skipOnMain(fn, forward) }
    }

    /** media3 的 MediaController 禁止跨线程访问（verifyApplicationThread 直接抛），统一回主线程。 */
    private fun skipOnMain(fn: String, forward: Boolean) {
        val session = ListenTogetherObject.activeSession
        if (session != null && !session.closed) {
            if (session.isOwner) {
                if (session.ownerSkip(forward)) return
            } else if (!session.playbackDetached) {
                ListenTogetherObject.emitToast("正在跟随房主听歌，切歌由房主控制")
                return
            }
        }
        val controller = mediaControl
        if (controller == null) {
            // 控制器没连上时什么都不做也要留痕：这就是“没发出”那一档
            YosDiagnostics.log("SRC", "fn" to fn, "why" to "no_controller")
            return
        }
        val state = runCatching { controller.playbackState }.getOrDefault(-1)
        val beforeIndex = runCatching { controller.currentMediaItemIndex }.getOrDefault(-1)
        val beforeId = runCatching { controller.currentMediaItem?.mediaId }.getOrNull()
        val rearm = state == Player.STATE_IDLE
        YosDiagnostics.log(
            "SRC",
            "phase" to "before",
            "fn" to fn,
            "idx" to beforeIndex,
            "q" to runCatching { controller.mediaItemCount }.getOrDefault(-1),
            "mediaId" to beforeId,
            "state" to YosDiagnostics.stateLabel(state),
            "pwr" to runCatching { controller.playWhenReady }.getOrDefault(false),
            "playing" to runCatching { controller.isPlaying }.getOrDefault(false),
            "shuffle" to runCatching { controller.shuffleModeEnabled }.getOrDefault(false),
            "repeat" to runCatching { controller.repeatMode }.getOrDefault(-1),
            "hasPrev" to runCatching { controller.hasPreviousMediaItem() }.getOrDefault(false),
            "hasNext" to runCatching { controller.hasNextMediaItem() }.getOrDefault(false),
            "rearm" to rearm
        )
        // 手动切歌是显式意图：作废上一轮的失败锁存（否则新队列第一首一失败就"达上限"）
        OnlineSkipState.onUserIntent(fn)
        runCatching {
            if (controller.shuffleModeEnabled && controller.mediaItemCount > 1) {
                val queueIds = (0 until controller.mediaItemCount).mapNotNull {
                    controller.getMediaItemAt(it).mediaId
                }
                val currentId = controller.currentMediaItem?.mediaId
                val targetId = if (currentId == null) null else if (forward) {
                    shuffleNavigationHistory.next(queueIds, currentId)
                } else {
                    shuffleNavigationHistory.previous(queueIds, currentId)
                }
                val targetIndex = targetId?.let { id ->
                    (0 until controller.mediaItemCount).firstOrNull {
                        controller.getMediaItemAt(it).mediaId == id
                    }
                }
                if (targetIndex != null) {
                    YosDiagnostics.log(
                        "SRC", "fn" to fn, "phase" to "shuffle_target",
                        "targetId" to targetId, "targetIdx" to targetIndex
                    )
                    CrossfadeExo.abort("shuffle_manual_skip")
                    // 与 seekToNext/PreviousMediaItem 一致：从目标曲默认位置起播
                    controller.seekToDefaultPosition(targetIndex)
                }
            } else {
                shuffleNavigationHistory.clear()
                if (forward) controller.seekToNextMediaItem() else controller.seekToPreviousMediaItem()
            }
            if (rearm) {
                controller.fadePlay()
                controller.prepare()
            }
            YosDiagnostics.log(
                "SRC",
                "phase" to "after",
                "fn" to fn,
                "idx" to runCatching { controller.currentMediaItemIndex }.getOrDefault(-1),
                "q" to runCatching { controller.mediaItemCount }.getOrDefault(-1),
                "mediaId" to runCatching { controller.currentMediaItem?.mediaId }.getOrNull(),
                "state" to YosDiagnostics.stateLabel(
                    runCatching { controller.playbackState }.getOrDefault(-1)
                ),
                "pwr" to runCatching { controller.playWhenReady }.getOrDefault(false),
                "playing" to runCatching { controller.isPlaying }.getOrDefault(false),
                "shuffle" to runCatching { controller.shuffleModeEnabled }.getOrDefault(false),
                "repeat" to runCatching { controller.repeatMode }.getOrDefault(-1),
                "rearm" to rearm
            )
        }.onFailure { e ->
            YosDiagnostics.log(
                "SRC_ERR", "fn" to fn, "errClass" to e.javaClass.simpleName,
                "why" to (e.message ?: e.toString())
            )
        }
        // 重备是“不是自然播完”的推进：副 player 里备着的可能正是那首坏曲
        if (rearm) CrossfadeExo.abort("user_skip_rearm")
    }

    fun onServiceRunning() {
        ListenTogetherObject.attachPlayer(ListenTogetherPlayerAdapter)
        ListenTogetherObject.tryRestoreSessionOnLaunch()
        val handler by lazy { Handler(Looper.getMainLooper()) }
        val lyricAPI by lazy { API() }
        var lastLyric: LyricEntry? = null
        /** LYRIC_IDX 埋点的去重游标：只在派生出的行号真的变化时才记一条。 */
        var lastLoggedLyricIndex = Int.MIN_VALUE
        val base64 = Tools.drawableToBase64(getDrawable(R.drawable.flamingo_icon_notification)!!)
        var statusBarLyricEnabled: Boolean
        var hooked = false

        val checkHookStatusRunnable = object : Runnable {
            override fun run() {
                hooked = lyricAPI.hasEnable
                SettingsLibrary.StatusBarLyricHooked = hooked
                handler.postDelayed(this, 350)
            }
        }

        val updateLyricsRunnable = object : Runnable {
            override fun run() {
                runCatching {
                    var currentLyricIndex: Int
                    var isPlaying: Boolean?
                    var liveTime: Long

                    handler.post {
                        isPlaying = mediaControl?.isPlaying

                        runCatching {
                            currentLyricIndex = MainViewModelObject.syncLyricIndex.intValue

                            // 拖动进度条期间由拖动方写入歌词索引，这里不要用播放器位置覆盖
                            if (isPlaying == true && MainViewModelObject.scrubPositionMs.value == null) {
                                liveTime = (mediaControl?.currentPosition ?: 0) +
                                    SettingsLibrary.LyricTimingOffset

                                val lrcEntries = MediaViewModelObject.lrcEntries.value

                                val nextIndex = lrcEntries.indexOfFirst { line ->
                                    line.startTime >= liveTime
                                }

                                // 行索引埋点：只在"算出来的行"发生变化时记一条。
                                // 用户报的"歌词在两行之间反复来回"此前完全无日志——屏幕上的行
                                // 与通知栏标题都由这里派生，不记就分不清是位置在抖、时间戳撞车，
                                // 还是两行 startTime 相等导致 indexOfFirst 在边界上翻面。
                                runCatching {
                                    val computed = if (nextIndex == -1) {
                                        lrcEntries.size - 1
                                    } else (nextIndex - 1)
                                    if (computed != lastLoggedLyricIndex) {
                                        lastLoggedLyricIndex = computed
                                        YosDiagnostics.log(
                                            "LYRIC_IDX",
                                            "i" to computed,
                                            "n" to lrcEntries.size,
                                            "live" to liveTime,
                                            "pos" to (mediaControl?.currentPosition ?: -1),
                                            "off" to SettingsLibrary.LyricTimingOffset,
                                            "st" to lrcEntries.getOrNull(computed)?.startTime,
                                            "next" to lrcEntries.getOrNull(computed + 1)?.startTime,
                                            "prev" to lrcEntries.getOrNull(computed - 1)?.startTime,
                                            "txt" to lrcEntries.getOrNull(computed)
                                                ?.mainLyric?.joinToString("") { it.second }
                                                ?.take(12)
                                        )
                                    }
                                }

                                val sendLyric = fun() {
                                    try {
                                        MainViewModelObject.syncLyricIndex.intValue =
                                            currentLyricIndex
                                        statusBarLyricEnabled =
                                            SettingsLibrary.StatusBarLyricEnabled


                                        val line = lrcEntries[currentLyricIndex]
                                        if (line == lastLyric) {
                                            return
                                        }

                                        val lyric = StringBuffer("")
                                        line.mainLyric.forEach { char ->
                                            lyric.append(char.second)
                                        }

                                        val lyricResult = lyric.toString()

                                        if (statusBarLyricEnabled && hooked) {
                                            lyricAPI.sendLyric(
                                                lyricResult,
                                                extra = ExtraData().apply {
                                                    customIcon = true
                                                    base64Icon = base64
                                                }
                                            )
                                        }

                                        // YosPlaybackService().sendLyricTicker(lyricResult)

                                        lastLyric = line
                                    } catch (_: Exception) {
                                    }
                                }

                                if (nextIndex != -1) {
                                    if (nextIndex - 1 != currentLyricIndex) {
                                        currentLyricIndex = nextIndex - 1
                                    }
                                    if (currentLyricIndex != -1) {
                                        sendLyric()
                                    }
                                } else if (currentLyricIndex != lrcEntries.size - 1) {
                                    currentLyricIndex = lrcEntries.size - 1
                                    if (currentLyricIndex != -1) {
                                        sendLyric()
                                    }
                                }
                            }
                        }

                        // 通知栏歌词：不放在上面的 isPlaying 门控里——暂停后通知栏仍应停在
                        // 当前行，且开关关闭时要能自愈回歌名。本段的判据是
                        // 「目标标题 ≠ 会话条目标题」，重复读取只做一次比较，无副作用。
                        runCatching {
                            val currentMediaId = musicPlaying.value?.mediaId
                            val entries = MediaViewModelObject.lrcEntries.value
                            // 歌词归属门禁：切歌瞬间旧的 lrcEntries 还没清空，不加这道
                            // 校验就会把上一首的歌词推给通知栏
                            val owned = currentMediaId != null &&
                                MediaViewModelObject.lyricMediaId.value == currentMediaId
                            val lineIndex = when {
                                !owned || entries.isEmpty() -> -1
                                isPlaying == true &&
                                    MainViewModelObject.scrubPositionMs.value == null -> {
                                    val liveTime = (mediaControl?.currentPosition ?: 0) +
                                        SettingsLibrary.LyricTimingOffset
                                    entries.indexOfLast { it.startTime <= liveTime }
                                }
                                // 暂停时停在最后一行（拖动进度条期间同步刷新）
                                else -> MainViewModelObject.syncLyricIndex.intValue
                            }
                            val line = entries.getOrNull(lineIndex)
                                ?.mainLyric?.joinToString("") { it.second }
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() }
                            setSessionLyricLine(line)
                        }
                    }

                    handler.postDelayed(this, 70)
                }
            }
        }

        CoroutineScope(Dispatchers.IO).launch {
            handler.post(checkHookStatusRunnable)
            handler.post(updateLyricsRunnable)
        }
    }



    suspend fun prepare(
        music: YosMediaItem,
        thisMusicList: List<YosMediaItem>,
        position: Long = 0L,
        shuffleModeEnabled: Boolean = false,
        repeatMode: Int = REPEAT_MODE_ALL,
        play: Boolean = true,
        fmQueue: Boolean = false,
        bypassRoomGuard: Boolean = false,
        queueTitle: String? = null,
    ) {
        if (!bypassRoomGuard && play) {
            val session = ListenTogetherObject.activeSession
            if (session != null && !session.closed) {
                if (session.isOwner) {
                    when (session.ownerPlaySong(music)) {
                        OwnerPlayRejection.HANDLED_BY_ROOM -> return
                        OwnerPlayRejection.NOT_IN_ROOM -> {
                            ListenTogetherObject.emitToast("一起听中，请先在房间内将歌曲加入歌单")
                            return
                        }
                        OwnerPlayRejection.NO_ROOM -> Unit
                    }
                } else if (shouldPromptGuestPlay(
                        inRoom = true,
                        isOwner = false,
                        isTakeoverTarget = session.isRoomTakeoverPlaybackActive || session.isRoomTakeoverTarget(music),
                    )
                ) {
                    val roomSong = music.toRoomSong()
                    withContext(Dispatchers.Main) {
                        ListenTogetherObject.showGuestPlayPrompt(
                            title = music.title.orEmpty(),
                            artist = music.artists.orEmpty(),
                            orderableSong = roomSong.takeIf { it.hash.isNotEmpty() },
                            onConfirmLeaveAndPlay = {
                                CoroutineScope(Dispatchers.Main).launch {
                                    ListenTogetherObject.exitRoom(dismiss = false, restorePreviousPlayback = false)
                                    prepare(
                                        music = music,
                                        thisMusicList = thisMusicList,
                                        position = position,
                                        shuffleModeEnabled = shuffleModeEnabled,
                                        repeatMode = repeatMode,
                                        play = true,
                                        fmQueue = fmQueue,
                                        bypassRoomGuard = true,
                                        queueTitle = queueTitle,
                                    )
                                }
                            },
                        )
                    }
                    return
                }
            }
        }
        println("prepare $music")
        isFmQueue.value = fmQueue
        // 到点恢复/用户手动开播都走这里：记下 play 与起始进度，才能把"为什么没声音"
        // 与"根本没去播"区分开（println 在 release 会被剥，这行不会）
        YosDiagnostics.log("PREPARE", "mediaId" to music.mediaId, "play" to play, "pos" to position)
        // 用户主动开播（点任意一首歌、恢复上次播放）：一切在途的平滑过渡作废——本功能
        // 只服务"自然播完自动进下一首"，手动路径一律硬切
        CrossfadeExo.abort("prepare")
        // 用户显式意图同样作废跳歌锁存：不清就会把"上一轮整队列失败"的计数算到新队列上，
        // 新队列第一首一失败就直接落进"达上限"分支（真机：用户重新点歌也救不回来）
        OnlineSkipState.onUserIntent("user_prepare")
        // 旧版「下一首」把 uri=null 的展示条目直接写进了队列（并持久化）：这里统一补回
        // kugou:// 占位符，否则这些条目既播不了（FileDataSource ENOENT）又会让快照与
        // 播放器时间线错位。归一化后的列表照常落盘，自带自愈。
        val normalizedList = if (thisMusicList.any { it.uri == null }) {
            thisMusicList.map { it.withPlayableUri() }
        } else thisMusicList
        if (normalizedList != playingMusicList.value) {

            var index = 0

            val itemList = normalizedList.mapIndexed { thisIndex, it ->
                // 按 mediaId 定位：展示条目的 uri 可能是 null，用 uri 比较会把
                // 所有 uri=null 的条目都当成同一首（首页命中谁就跳到谁）。
                val sameSong = if (it.mediaId != null) {
                    it.mediaId == music.mediaId
                } else {
                    it.uri != null && it.uri == music.uri
                }
                if (sameSong) index = thisIndex

                it.toMediaItem()
            }


            val targetItem = normalizedList.getOrNull(index) ?: music
            val isOnlineTarget = isOnlineMedia(targetItem.mediaId) ||
                targetItem.uri?.scheme == KugouRepository.PLACEHOLDER_SCHEME

            withContext(Dispatchers.Main) {
                val wasEmpty = playingMusicList.value == null
                QueueAutoplayController.onQueueReplaced()
                val resolvedTitle = queueTitle?.trim()?.takeIf { it.isNotEmpty() }
                    ?: if (fmQueue) "私人电台" else null
                this@MediaController.queueTitle.value = resolvedTitle
                SettingsLibrary.LastQueueTitle = resolvedTitle.orEmpty()
                // 必须在 Main 线程写入:IO 线程写 snapshot state 会让主线程
                // measure 中的 LazyColumn 当帧读到新列表,而 key 快照还是旧的(越界崩溃)；
                // 且先于 setMediaItems 写入，确保 onMediaItemTransition 回调里能命中完整条目。
                playingMusicList.value = normalizedList
                currentRawIndex.intValue = index
                queueOrderVersion.intValue++
                mediaControl?.setMediaItems(itemList, index, position)
                if (!play && wasEmpty) {
                    mediaControl?.shuffleModeEnabled = shuffleModeEnabled
                    mediaControl?.repeatMode = repeatMode
                    mediaControl?.let { YosPlaybackService().setCustomButtons(it) }
                }
                if (play) {
                    idleQualityPrefetchJob?.cancel()
                    // 先把 playWhenReady 置 true 再 prepare：否则瞬间失败（如未登录/负缓存）
                    // 会以 playWhenReady=false 抵达 onPlayerError，被当成后台预载静默吞掉。
                    mediaControl?.fadePlay()
                    mediaControl?.prepare()
                } else if (OnlineSkipPolicy.shouldEagerPrepareOnLoad(play = false, isOnline = isOnlineTarget)) {
                    mediaControl?.prepare()
                } else if (isOnlineTarget) {
                    targetItem.uri?.lastPathSegment?.let { prefetchIdleOnlineQuality(it) }
                }
            }

            println("prepare 调用切列表")

            // 播放列表切换事件
            println("prepare 尝试保存播放列表")
            if (mainMusicList != null && playingMusicList.value != null) {
                println("prepare 保存播放列表")
                MusicLibrary.updatePlayList(
                    PlayListV1(
                        mainMusicList,
                        playingMusicList.value
                    )
                )
            }

        } else {
            println("prepare 调用非切列表")
            // 队列页点击走这里：索引必须按 mediaId 在**同一份**列表里定位。
            // 展示条目 uri 可能为 null，用 equals 兜底只在没有 mediaId 时才有意义。
            val index = normalizedList.indexOfFirst {
                it.mediaId != null && it.mediaId == music.mediaId
            }.takeIf { it >= 0 } ?: normalizedList.indexOf(music)
            if (index < 0) {
                // 不在当前队列里（列表与快照失配的残留状态）：重建队列比 seek(-1) 安全
                YosDiagnostics.log(
                    "PREPARE_MISS",
                    "mediaId" to music.mediaId,
                    "q" to normalizedList.size
                )
                return@prepare
            }
            ensureOnlineLyric(music)
            withContext(Dispatchers.Main) {
                if (!queueTitle.isNullOrBlank()) {
                    val trimmed = queueTitle.trim()
                    this@MediaController.queueTitle.value = trimmed
                    SettingsLibrary.LastQueueTitle = trimmed
                }
                mediaControl?.seekToDefaultPosition(index)
                mediaControl?.fadePlay()
                currentRawIndex.intValue = index
                queueOrderVersion.intValue++
            }
        }
    }

    /**
     * 提交重建：对当前在线歌曲按已记录的意图重新解析并续播（已由 [switchTo] 探测过，
     * 此处命中 URL 缓存、不再发网络请求）。
     *
     * ## 为什么只替换当前条目，而不是重建整表（11-12 真机定位）
     *
     * 旧实现是 `setMediaItems(全表, index, position) + prepare()`。它在**无损格式**上
     * 会稳定复现"切档后没声音、位置反复回跳"：
     *
     *  - `prepare()` 让数据源从 0 重新 open（日志可见 `OPEN_START pos=0`）。FLAC 的
     *    `SeekMap` 依赖 STREAMINFO 里的 total_samples / 帧索引；《不用说抱歉》Hi-Res 档
     *    这份头的估计值与稳态码率不符，于是 media3 退回"平均码率线性估算"。
     *  - 估算出的字节偏移不落在 frame 边界上 ⇒ 解码器搜不到同步头 ⇒ 不出帧 ⇒ 无声；
     *    而播放器状态机仍报 READY，于是 pos 停在几个固定值上反复抖（真机 13 秒）。
     *  - 每次 `setMediaItems` 还会让整条时间线失效，一次切档就等于把所有条目重建一遍。
     *
     * 只替换当前条目（`replaceMediaItem`）不触碰整张表，位置也由 media3 从同一
     * MediaSource 内延续——但**仍然会重新 open**，所以下面显式把进度再对齐一次。
     */
    private suspend fun commitReload() {
        val current = musicPlaying.value ?: return
        val uri = current.uri ?: return
        if (uri.scheme != KugouRepository.PLACEHOLDER_SCHEME) return
        val list = playingMusicList.value ?: return
        if (list.isEmpty()) return
        val controller = mediaControl ?: return
        // 重建媒体周期会把主 player 拉回重新 open，进度与副 player 手里那段对不上：先退出过渡
        CrossfadeExo.abort("quality_reload")
        YosDiagnostics.log("SRC", "fn" to "commitReload")
        withContext(Dispatchers.Main) {
            val index = controller.currentMediaItemIndex
            val position = controller.currentPosition
            val playWhenReady = controller.playWhenReady
            val wasIdle = controller.playbackState == Player.STATE_IDLE
            // 重建后在 READY 时按绝对毫秒重新定位：这次 seek 走的是**新解析出来的**
            // SeekMap，比在旧源上 seek 更可靠；失败也不影响播放（最多回到 0）。
            controller.setMediaItems(list.map { it.toMediaItem() }, index, position)
            if (!wasIdle || playWhenReady) {
                controller.prepare()
            }
            // setMediaItems 的 startPosition 对无损 FLAC 不总被采纳（帧对齐会向前回退），
            // 这里不再二次 seek：二次 seek 会把刚建好的缓冲再打掉一次，反而更糟。
            // 播放态由 setMediaItems 保留，显式恢复一次以防重建把 playWhenReady 打回 false。
            if (playWhenReady) controller.play()
            YosDiagnostics.log(
                "RELOAD", "idx" to index, "pos" to position, "pwr" to playWhenReady,
                "q" to controller.mediaItemCount
            )
        }
    }

    fun onCase(mediaItem: YosMediaItem) {
        CoroutineScope(Dispatchers.IO).launch {
            refresh(mediaItem)
        }
    }

    /** 最近一次预加载封面的 URI，同一首只入队一次。 */
    private var lastPreloadedCoverThumb: Uri? = null

    /**
     * 下一首封面预加载：当前曲开始播放时就预解码下一首封面进内存缓存，
     * 切歌瞬间 AsyncImage 直接命中，不闪占位图。
     * 请求参数必须与 ShadowImageWithCache 的大封面（RAW）完全一致——
     * 显示侧用了显式 memoryCacheKey，尺寸/精度不同就拿不到同一个缓存键
     * （键统一由 ShadowImage.kt 的 coverCacheKey 生成："$thumb|RAW" 槽）。
     * 下一首走 Player.getNextMediaItemIndex()，与真实播放推进（随机/循环）一致。
     */
    fun preloadNextCover(player: Player, context: Context) {
        try {
            if (player.repeatMode == REPEAT_MODE_ONE) return
            if (!player.hasNextMediaItem()) return
            val nextItem = player.getMediaItemAt(player.getNextMediaItemIndex())
            val thumb = nextItem.mediaMetadata.artworkUri ?: return
            if (thumb == player.currentMediaItem?.mediaMetadata?.artworkUri) return
            if (thumb == lastPreloadedCoverThumb) return
            lastPreloadedCoverThumb = thumb

            val request = if (SettingsLibrary.NowplayingStaticFullScreenAlbum) {
                yos.music.player.ui.widgets.effects.progressiveblur
                    .buildProgressiveCoverImageRequest(context, hiresCoverUrl(thumb))
            } else {
                ImageRequest.Builder(context)
                    // 必须与显示侧同一份高清 URL：缓存键由 URL 派生，档位不同就等于没预热
                    // （显示侧解析 1080、这里预热 400，切歌时仍要重新下载+解码）。
                    .data(hiresCoverUrl(thumb))
                    .size(Size.ORIGINAL)
                    .precision(Precision.EXACT)
                    .memoryCacheKey(coverCacheKey(hiresCoverUrl(thumb), ImageQuality.RAW))
                    .allowHardware(true)
                    .build()
            }
            context.imageLoader.enqueue(request)
            println("封面预加载 $thumb")
        } catch (_: Exception) {
        }
    }

    private var refreshJob: CompletableJob? = null

    private val lyricCoordinator = LyricLoadCoordinator()
    private val lyricParseLock = Any()

    /** 最近一次预取歌词的 mediaId：同一首只预取一次（循环/跳过会反复拿到同一个「下一首」）。 */
    private var lastPrefetchedLyricId: String? = null

    /**
     * 翻译兜底重取的每会话去重：缓存命中无翻译的歌每会话只后台重取一次。
     * 酷狗确实没有翻译的歌不会在每次播放时反复打接口。
     */
    private val translationRefreshAttempted =
        java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    /**
     * 下一首歌词预取：当前曲一开始播放，就在后台把下一首的歌词数据取好并预排版。
     *
     * 目的：用户切歌后立刻打开歌词页也能直接有字，而不是等网络 + 排版。
     * 与 [preloadNextCover] 同一时机、同一档位选择（`getNextMediaItemIndex()` 与真实推进一致）。
     *
     * 红线：预取**只写** [LyricLoadCoordinator] 内存缓存与排版缓存，
     * 绝不写 [MediaViewModelObject]（那会把当前正在显示的歌的歌词换成别的歌）。
     */
    fun prefetchNextLyric(player: Player) {
        try {
            if (player.repeatMode == REPEAT_MODE_ONE) return
            if (!player.hasNextMediaItem()) return
            val nextItem = player.getMediaItemAt(player.getNextMediaItemIndex())
            val mediaId = nextItem.mediaId ?: return
            if (!isOnlineMedia(mediaId)) return
            if (mediaId == player.currentMediaItem?.mediaId) return
            if (mediaId == lastPrefetchedLyricId) return
            if (lyricCoordinator.cached(mediaId) != null) return
            if (lyricCoordinator.isInFlight(mediaId)) return
            lastPrefetchedLyricId = mediaId

            val hash = mediaId.removePrefix("kugou-online-")
            CoroutineScope(Dispatchers.IO).launch {
                // 让出起播窗口：切歌瞬间要出封面、起音源、跑上报
                delay(LYRIC_PRELOAD_DELAY_MS)
                val context = appContext
                val cached = context?.let { LyricDiskCache.read(it, hash) }
                val result: Result<LyricDiskCache.CachedLyrics> = if (cached != null) {
                    Result.success(cached)
                } else {
                    runCatching { fetchAndCacheLyrics(hash) }
                }
                result.onSuccess { lyrics ->
                    val payload = parseOnlineLyrics(mediaId, lyrics)
                    lyricCoordinator.prewarm(mediaId, payload)
                    LyricRenderWarmup.onLyricsPublished(
                        context = context,
                        mediaIdKey = mediaId,
                        entries = payload.entries,
                        otherSideForLines = payload.otherSideForLines,
                        reason = "prefetch_next",
                    )
                    YosDiagnostics.log(
                        "LYRIC_PRELOAD",
                        "id" to mediaId,
                        "lines" to payload.entries.size,
                        "disk" to (cached != null)
                    )
                }.onFailure { error ->
                    // 失败不锁存：下次切歌/回到这首还能再试一次
                    if (lastPrefetchedLyricId == mediaId) lastPrefetchedLyricId = null
                    YosDiagnostics.log(
                        "LYRIC_PRELOAD",
                        "id" to mediaId,
                        "ok" to false,
                        "why" to (error.message ?: error.toString())
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    private val lyricHandler = Handler(Looper.getMainLooper())
    private const val LYRIC_PUBLISH_MAX_RETRIES = 5
    private const val LYRIC_PUBLISH_RETRY_INTERVAL_MS = 800L

    /** 下一首歌词预取的延迟：避开切歌瞬间的封面/音源/上报竞态。 */
    private const val LYRIC_PRELOAD_DELAY_MS = 1200L

    private fun isOnlineMedia(mediaId: String?): Boolean =
        mediaId?.startsWith("kugou-online-") == true

    /**
     * 歌词帧与切歌元数据提交的最小间隔：OPlus 锁屏的防抖会丢弃同曲紧邻的第二次提交，
     * 缓存命中等场景下歌词就绪可能贴着切歌提交，统一延后再发（对锁定窗口的保守估计）。
     */
    private const val LYRIC_PUBLISH_INITIAL_DELAY_MS = 700L

    /**
     * 把歌词以 LyricInfo 协议写入当前媒体条目的元数据 extras，随 MediaSession 发布给系统，
     * 供 HyperLyric（小米超级岛）与 ColorOS 锁屏歌词等组件读取。
     *
     * 发布统一投递主线程执行（media3 MediaController 禁止跨线程访问）；当前条目尚未就绪
     * （控制器未连上/切歌未落地）时定时重试，歌词先于播放态就绪不再被静默丢弃
     * （对齐 MD3Music 的"推送先于首次元数据发布不得丢弃"兜底）。
     */
    fun publishSuperIslandLyric(mediaId: String?, entries: List<LyricEntry>) {
        if (mediaId == null) return
        YosDiagnostics.log(
            "LYRIC_REQ", "id" to mediaId, "lines" to entries.size,
            "raw" to entries.any { it.mainLyric.size >= 3 },
            "delay" to LYRIC_PUBLISH_INITIAL_DELAY_MS
        )
        requestLyricPublish(mediaId, entries, delayMs = LYRIC_PUBLISH_INITIAL_DELAY_MS)
    }

    /** 待发布目标：mediaId 为 null 表示清理当前条目；entries 为 null 表示移除歌词键。 */
    private var lyricPublishTarget: Pair<String?, List<LyricEntry>?>? = null
    private var lyricPublishRunnable: Runnable? = null
    private var lyricPublishAttempts = 0

    /**
     * 会话代次（LyricInfo 协议 §5）：仅在真实换曲（mediaId 变化）时递增，同曲重推不递增，
     * 供消费端拒绝同会话过期 payload。
     */
    private var lyricSessionGeneration = 0
    private var lyricGenerationMediaId: String? = null

    private fun lyricGenerationFor(mediaId: String): Int {
        if (mediaId != lyricGenerationMediaId) {
            lyricGenerationMediaId = mediaId
            lyricSessionGeneration++
        }
        return lyricSessionGeneration
    }

    // ---------- 通知栏歌词 ----------
    //
    // 通知栏、锁屏、车机 AVRCP 与系统媒体控件读的都是同一条 MediaSession 的
    // MediaMetadata（title/artist/album/封面），没有专用歌词通道：把当前歌词行写进
    // title、artist 改成「歌手 - 歌名」，四处就一起变成歌词。与音频走不走蓝牙无关。
    // media3 1.4.0 的 replaceMediaItem 在 URI 未变时走 updateMediaSourcesWithMediaItems
    // 原位更新，不重建 MediaSource、不重新 prepare、不重置进度、不触发
    // onMediaItemTransition——所以逐行改写不会打到换曲逻辑（历史上报/歌词重置）。

    /** 逐行提交的最小间隔：位置抖动会让同一行反复触发，合并窗口内只提交一次。 */
    private const val LYRIC_MIN_COMMIT_INTERVAL_MS = 300L

    /** 待下发的当前歌词行；null 表示恢复真实歌名。 */
    private var sessionLyricLine: String? = null
    private var sessionLyricCommitAt = 0L
    private var sessionLyricPending: Runnable? = null

    /**
     * 会话标题当前是否被本功能改写过。没有这个状态就不能安全地按「标题与原始值不一致」
     * 去纠偏：功能关闭时若 musicPlaying 与条目本就有别的差异，每 70ms 的 ticker 会把
     * 不相干的标题差异当成待纠正的漂移，静默改写别人正在维护的元数据。
     */
    private var sessionTitleRewritten = false

    private fun sessionLyricActive(): Boolean = SettingsLibrary.NotificationLyricEnabled

    private fun sessionLyricDesiredLine(): String? =
        if (sessionLyricActive()) sessionLyricLine?.takeIf { it.isNotBlank() } else null

    /**
     * 会话标题的目标值；null 表示**不要碰标题**。
     *
     * 只有两种情况允许改写：通知栏歌词正在生效（写当前行），或本功能此前改写过、现在
     * 需要复原（写回原始歌名）。功能从未介入时一律返回 null——元数据标题归其它链路管，
     * 这里不能因为 musicPlaying 与条目有任何差异就顺手覆盖。
     */
    private fun desiredSessionTitle(original: YosMediaItem?): String? {
        SessionLyricTitles.titleFor(sessionLyricDesiredLine())?.let { return it }
        return if (sessionTitleRewritten) original?.title else null
    }

    /** 歌词生效时 artist 让位给「歌手 - 歌名」，把曲名保留在副标题里可见。 */
    private fun desiredSessionArtist(original: YosMediaItem?): String? {
        val line = sessionLyricDesiredLine()
        if (line == null) return if (sessionTitleRewritten) original?.artists else null
        return SessionLyricTitles.artistFor(original?.title, original?.artists, line)
    }

    private fun sessionTitleMatches(item: MediaItem, original: YosMediaItem?): Boolean {
        val desiredTitle = desiredSessionTitle(original)
        if (desiredTitle != null && item.mediaMetadata.title?.toString() != desiredTitle) return false
        val desiredArtist = desiredSessionArtist(original)
        if (desiredArtist != null && item.mediaMetadata.artist?.toString() != desiredArtist) return false
        return true
    }

    /**
     * 下发当前歌词行（null = 恢复真实歌名）。由服务侧 70ms ticker 与设置页调用。
     *
     * 判据是「目标标题与实际会话条目标题不一致」而不是「行变了」：音质切换、队列排序都会
     * 用原始 YosMediaItem 重建条目把标题还原成歌名，按行去重会导致通知栏停在歌名直到下一行。
     */
    fun setSessionLyricLine(line: String?) {
        sessionLyricLine = line
        // 功能未激活、且本功能从未改写过会话标题：绝不触碰会话。ticker 是 70ms 一次的，
        // 不加这道门禁会把与本功能无关的元数据差异当成漂移反复纠正。
        if (!sessionLyricActive() && !sessionTitleRewritten) return
        val controller = mediaControl ?: return
        val item = controller.currentMediaItem ?: return
        if (!sessionMediaMatches(item)) return
        val original = musicPlaying.value ?: return
        if (sessionTitleMatches(item, original)) {
            // 会话已处于目标状态：按目标是不是歌词行同步标记，供关闭后自愈
            sessionTitleRewritten = sessionLyricDesiredLine() != null
            return
        }
        scheduleSessionLyricCommit()
    }

    /** 关闭开关：立即恢复真实歌名，不等下一行。 */
    fun clearSessionLyric() {
        setSessionLyricLine(null)
    }

    /** 切歌时丢弃在途的当前行与已排队的提交（不动会话，避免把旧歌名写到新条目上）。 */
    internal fun resetSessionLyricTracking() {
        sessionLyricPending?.let { lyricHandler.removeCallbacks(it) }
        sessionLyricPending = null
        sessionLyricLine = null
    }

    /**
     * 会话条目与当前播放曲是否同一首。切歌/音质重建的窗口里条目可能已经换新而
     * [musicPlaying] 还是旧的（或反之），此时以任何一侧的标题去写另一侧都会写错。
     */
    private fun sessionMediaMatches(item: MediaItem): Boolean =
        item.mediaId != null && item.mediaId == musicPlaying.value?.mediaId

    private fun scheduleSessionLyricCommit() {
        if (sessionLyricPending != null) return
        val sinceLast = SystemClock.uptimeMillis() - sessionLyricCommitAt
        val delay = (LYRIC_MIN_COMMIT_INTERVAL_MS - sinceLast).coerceAtLeast(0L)
        val run = Runnable { runSessionLyricCommit() }
        sessionLyricPending = run
        lyricHandler.postDelayed(run, delay)
    }

    private fun runSessionLyricCommit() {
        sessionLyricPending = null
        runCatching {
            val controller = mediaControl ?: return
            val index = controller.currentMediaItemIndex
            if (index == C.INDEX_UNSET) return
            val item = controller.getMediaItemAt(index)
            if (!sessionMediaMatches(item)) return
            val original = musicPlaying.value
            if (sessionTitleMatches(item, original)) return
            val targetTitle = desiredSessionTitle(original)
            val targetArtist = desiredSessionArtist(original)
            // 两个目标都是 null 表示没有可写的目标（例如原始条目本身无标题），不要提交空操作
            if (targetTitle == null && targetArtist == null) return
            val metadataBuilder = item.mediaMetadata.buildUpon()
            // artist 可能本就是 null（无歌手信息的本地文件），此时只写标题
            targetTitle?.let { metadataBuilder.setTitle(it) }
            targetArtist?.let { metadataBuilder.setArtist(it) }
            // 只改 title/artist：extras 由 buildUpon 原样带过去，不重编码整首歌词，
            // 避免每行几十 KB 走一次 Binder。
            controller.replaceMediaItem(
                index,
                item.buildUpon().setMediaMetadata(metadataBuilder.build()).build()
            )
            sessionLyricCommitAt = SystemClock.uptimeMillis()
            sessionTitleRewritten = sessionLyricDesiredLine() != null
            YosDiagnostics.log(
                "LYRIC_SESSION",
                "id" to item.mediaId,
                "line" to desiredSessionTitle(original),
                "restore" to (sessionLyricDesiredLine() == null)
            )
        }.onFailure { e ->
            YosDiagnostics.log("LYRIC_SESSION_ERR", "why" to e.toString())
        }
    }

    /**
     * 会话 extras 构造：lyricInfo（ColorOS 锁屏/超级岛）+ Vivo 车机的整段 LRC 通道。
     *
     * Vivo 铁律（md3Music 真机实测）：没有歌词时这几个键必须**不存在**，写空值或
     * 「无歌词」状态会让车机永久退回单行显示；`support_event` 每次 metadata 更新都要带。
     */
    private object SessionExtras {
        private const val UCAR_LYRICS_WHOLE = "ucar.media.metadata.LYRICS_WHOLE"
        private const val UCAR_LYRICS_STATUS = "ucar.media.metadata.LYRICS_STATUS"
        private const val VMM_SUPPORT_EVENT = "vivomusicmix.media.metadata.support_event"

        /** 车机侧 LRC 长度上限：超长整段不如不给（Binder 与车机解析都吃不消）。 */
        private const val MAX_UCAR_LRC_CHARS = 100_000

        fun build(payload: String): Bundle = Bundle().apply {
            putString(LyricInfoSerializer.EXTRAS_KEY, payload)
            val whole = LyricInfoSerializer.wholeLrc(payload)
            if (whole != null && whole.length <= MAX_UCAR_LRC_CHARS) {
                putString(UCAR_LYRICS_WHOLE, whole)
                putLong(UCAR_LYRICS_STATUS, 0L)
                putLong(VMM_SUPPORT_EVENT, 31L)
            }
        }
    }

    private fun requestLyricPublish(mediaId: String?, entries: List<LyricEntry>?, delayMs: Long = 0L) {
        lyricHandler.post {
            lyricPublishRunnable?.let { lyricHandler.removeCallbacks(it) }
            lyricPublishTarget = mediaId to entries
            lyricPublishAttempts = 0
            if (delayMs > 0L) {
                val run = Runnable { runLyricPublish() }
                lyricPublishRunnable = run
                lyricHandler.postDelayed(run, delayMs)
            } else {
                runLyricPublish()
            }
        }
    }

    private fun runLyricPublish() {
        val target = lyricPublishTarget ?: return
        val (mediaId, entries) = target
        // 歌曲已切走：放弃旧目标（新一轮请求会覆盖 pending），不做无意义重试。
        if (mediaId != null && musicPlaying.value?.mediaId != mediaId) {
            YosDiagnostics.log(
                "LYRIC_STALE", "target" to mediaId, "now" to musicPlaying.value?.mediaId
            )
            lyricPublishTarget = null
            return
        }
        val generation = if (mediaId != null) lyricGenerationFor(mediaId) else 0
        if (lyricPublishAttempts > 0) {
            YosDiagnostics.log("LYRIC_RETRY", "id" to mediaId, "attempt" to lyricPublishAttempts)
        }
        val settled = updateSuperIslandExtra(mediaId, generation) { item ->
            if (entries == null) null
            else LyricInfoSerializer.encode(
                // 身份字段取原始条目：发布条目的 title/artist 可能被「车载蓝牙歌词」
                // 改写成当前歌词行，拿它当歌名会把歌词写进 payload，且 trackKey 逐行变化。
                songName = musicPlaying.value?.title.orEmpty(),
                artist = musicPlaying.value?.artists.orEmpty(),
                album = musicPlaying.value?.album,
                songId = item.mediaId,
                entries = entries,
                sessionGeneration = generation
            )
        }
        if (settled || lyricPublishAttempts >= LYRIC_PUBLISH_MAX_RETRIES) {
            if (!settled) {
                YosDiagnostics.log("LYRIC_GIVEUP", "id" to mediaId, "attempts" to lyricPublishAttempts)
            }
            lyricPublishTarget = null
            return
        }
        lyricPublishAttempts++
        val run = Runnable { runLyricPublish() }
        lyricPublishRunnable = run
        lyricHandler.postDelayed(run, LYRIC_PUBLISH_RETRY_INTERVAL_MS)
    }

    /**
     * @return true 表示目标已终结（已发布/已清理/内容无变化），false 表示条目未就绪需重试。
     */
    private fun updateSuperIslandExtra(
        mediaId: String?,
        generation: Int,
        encode: (MediaItem) -> String?
    ): Boolean {
        try {
            val controller = mediaControl ?: run {
                YosDiagnostics.log("LYRIC_NOREADY", "why" to "no_controller", "id" to mediaId)
                return false
            }
            val index = controller.currentMediaItemIndex
            if (index == C.INDEX_UNSET) {
                YosDiagnostics.log("LYRIC_NOREADY", "why" to "no_index", "id" to mediaId)
                return false
            }
            val item = controller.getMediaItemAt(index)
            if (mediaId != null && item.mediaId != mediaId) {
                YosDiagnostics.log(
                    "LYRIC_NOREADY", "why" to "mismatch", "id" to mediaId, "item" to item.mediaId
                )
                return false
            }

            val json = encode(item)
            val oldExtras = item.mediaMetadata.extras
            val oldValue = oldExtras?.getString(LyricInfoSerializer.EXTRAS_KEY)
            // 身份一律取原始条目：发布条目的 title/artist 可能已被车载蓝牙歌词改写成歌词行。
            val original = musicPlaying.value
            val desiredTitle = desiredSessionTitle(original)
            val desiredArtist = desiredSessionArtist(original)
            val titleChanged =
                (desiredTitle != null && item.mediaMetadata.title?.toString() != desiredTitle) ||
                    (desiredArtist != null && item.mediaMetadata.artist?.toString() != desiredArtist)

            if (json == null && oldValue == null) {
                if (!titleChanged) {
                    YosDiagnostics.log("LYRIC_SKIP", "id" to item.mediaId, "why" to "no_content")
                    return true
                }
            } else if (json == oldValue && !titleChanged) {
                YosDiagnostics.log("LYRIC_SKIP", "id" to item.mediaId, "why" to "same")
                return true
            }

            // OPlus 锁屏对同曲紧邻两次元数据提交会丢弃第二次（防抖，MD3Music 真机实证
            // "within debounce period, ignore"），而 media3 的 MediaMetadata.equals 对
            // extras 只比 null 与非 null、不比内容（1.4.0 起如此）——所以每次向锁屏
            // 发布只允许一次 replaceMediaItem，且 extras 必须走 null→非 null 才能触发
            // framework 重发布（发布条目的自有 extras 已剥离，见 MusicLibrary.toMediaItem）。
            // 旧 extras 非空（残留 lyricInfo）时先清空一帧：清理目标到此终结；写入目标
            // 交给重试循环在 800ms 后以 null→非 null 单帧补写，避开防抖窗口。
            // 例外：蓝牙歌词此刻也在改写标题，equals 已因 title 变化判不等，直接单帧
            // 提交即可——两段式会让车机看到一帧被清空 title 的中间态，还多花 800ms。
            if (oldExtras != null && !titleChanged) {
                val clearedMetadata = item.mediaMetadata.buildUpon().setExtras(null).build()
                controller.replaceMediaItem(index, item.buildUpon().setMediaMetadata(clearedMetadata).build())
                YosDiagnostics.log(
                    "LYRIC_CLEAR", "id" to item.mediaId, "rewrite" to (json != null),
                    "oldLen" to oldValue?.length
                )
                return json == null
            }

            val metadataBuilder = item.mediaMetadata.buildUpon()
                .setExtras(if (json != null) SessionExtras.build(json) else null)
            desiredTitle?.let { metadataBuilder.setTitle(it) }
            desiredArtist?.let { metadataBuilder.setArtist(it) }
            controller.replaceMediaItem(
                index,
                item.buildUpon().setMediaMetadata(metadataBuilder.build()).build()
            )
            YosDiagnostics.log(
                "LYRIC_ADD", "id" to item.mediaId, "gen" to generation,
                "len" to json?.length, "title" to item.mediaMetadata.title,
                "artist" to item.mediaMetadata.artist
            )
            // 500ms 后回读条目 extras：确认 app 侧链路完整（锁屏仍无词时区分
            // "应用没发"与"系统侧拦截"的关键证据）
            val verifyId = item.mediaId
            lyricHandler.postDelayed({
                runCatching {
                    val c = mediaControl ?: return@postDelayed
                    val cur = c.currentMediaItem ?: return@postDelayed
                    val ex = cur.mediaMetadata.extras
                    val v = ex?.getString(LyricInfoSerializer.EXTRAS_KEY)
                    YosDiagnostics.log(
                        "LYRIC_VERIFY", "id" to cur.mediaId, "match" to (cur.mediaId == verifyId),
                        "ok" to (v != null), "len" to (v?.length ?: 0), "extrasKeys" to ex?.keySet()?.size
                    )
                }
            }, 500)
            return true
        } catch (e: Exception) {
            YosDiagnostics.log("LYRIC_ERR", "id" to mediaId, "why" to e.toString())
            return false
        }
    }

    private fun publishLyricPayload(mediaId: String, payload: LyricLoadCoordinator.Payload) {
        MediaViewModelObject.lrcEntries.value = payload.entries
        MediaViewModelObject.otherSideForLines.clear()
        MediaViewModelObject.otherSideForLines.addAll(payload.otherSideForLines)
        MediaViewModelObject.syncedLyrics.value = payload.syncedLyrics
        MediaViewModelObject.lyricMediaId.value = mediaId
        MediaViewModelObject.lyricLoading.value = false
        publishSuperIslandLyric(mediaId, payload.entries)
        // 数据刚就绪即后台预排版：用户打开歌词页时排版已完成，不再现场测量（打开卡顿根因）
        LyricRenderWarmup.onLyricsPublished(
            context = appContext,
            mediaIdKey = mediaId,
            entries = payload.entries,
            otherSideForLines = payload.otherSideForLines,
            reason = "publish",
            syncedLyrics = payload.syncedLyrics,
        )
    }

    private fun clearLyricFor(mediaId: String) {
        MediaViewModelObject.lrcEntries.value = emptyList()
        MediaViewModelObject.otherSideForLines.clear()
        MediaViewModelObject.syncedLyrics.value = null
        MediaViewModelObject.lyricMediaId.value = mediaId
        MediaViewModelObject.lyricLoading.value = true
    }

    /** Loads online lyrics once per mediaId and publishes only the current request. */
    private fun ensureOnlineLyric(music: YosMediaItem) {
        val mediaId = music.mediaId ?: return
        if (!isOnlineMedia(mediaId)) return

        when (val selection = lyricCoordinator.select(mediaId)) {
            is LyricLoadCoordinator.Selection.Cached -> {
                publishLyricPayload(mediaId, selection.payload)
                MainViewModelObject.syncLyricIndex.intValue = -1
            }

            is LyricLoadCoordinator.Selection.InFlight -> {
                if (MediaViewModelObject.lyricMediaId.value != mediaId) {
                    clearLyricFor(mediaId)
                }
            }

            is LyricLoadCoordinator.Selection.Load -> {
                clearLyricFor(mediaId)
                val hash = mediaId.removePrefix("kugou-online-")
                // 解析/缓存链任何未捕获异常都降级为「无歌词」，不杀进程
                val handler = CoroutineExceptionHandler { _, error ->
                    YosDiagnostics.log(
                        "LYRIC_JOB_CRASH",
                        "id" to mediaId,
                        "err" to (error.message ?: error.toString())
                    )
                    MediaViewModelObject.lyricLoading.value = false
                }
                CoroutineScope(Dispatchers.IO + handler).launch {
                    val request = selection.request
                    // 三级加载：磁盘命中直接上屏（零网络）；未命中走网络，成功后异步写盘。
                    val context = appContext
                    val cached = context?.let { LyricDiskCache.read(it, hash) }
                val result: Result<LyricDiskCache.CachedLyrics> = if (cached != null) {
                    // 磁盘命中但无翻译：先用缓存上屏不打断播放，后台兜底重取一次
                    if (cached.translation.isNullOrBlank() &&
                        translationRefreshAttempted.add(mediaId)
                    ) {
                        refreshLyricTranslation(mediaId, hash)
                    }
                    Result.success(cached)
                } else {
                    runCatching { fetchAndCacheLyrics(hash) }
                }
                result.onSuccess { lyrics ->
                    val parsed = parseOnlineLyrics(mediaId, lyrics)
                    val current = lyricCoordinator.complete(request, parsed)
                    if (current && musicPlaying.value?.mediaId == mediaId) {
                        publishLyricPayload(mediaId, parsed)
                        MainViewModelObject.syncLyricIndex.intValue = -1
                    }
                    if (cached != null) YosDiagnostics.log("LYRIC_DISK_HIT", "id" to mediaId)
                        println(
                            "在线歌词加载完成 mediaId=$mediaId lines=${parsed.entries.size} " +
                                "disk=${cached != null} current=$current"
                        )
                    }.onFailure { error ->
                        val current = lyricCoordinator.fail(request)
                        if (current && musicPlaying.value?.mediaId == mediaId) {
                            MediaViewModelObject.lyricLoading.value = false
                        }
                        println("在线歌词加载失败 mediaId=$mediaId current=$current: ${error.message}")
                    }
                }
            }
        }
    }

    /**
     * 网络取歌词并落盘（主加载与预取共用）。KRC 子请求重试后仍失败（krcFetchFailed）时
     * **跳过写盘**：那次结果的 KRC/翻译可能残缺，落盘会把瞬时失败固化成永久"无翻译"
     * 的负缓存；不落盘则下次播放未命中磁盘自然重取。上屏不受影响（翻译可能仍来自 LRC 响应）。
     */
    private suspend fun fetchAndCacheLyrics(hash: String): LyricDiskCache.CachedLyrics {
        val lyrics = KugouRepository.getLyrics(hash).getOrThrow()
        val dto = LyricDiskCache.CachedLyrics(
            lrc = lyrics.lrc,
            krc = lyrics.krc,
            translation = lyrics.translation,
            romanization = lyrics.romanization
        )
        if (lyrics.krcFetchFailed) {
            YosDiagnostics.log("LYRIC_KRC_FETCH_FAILED", "id" to hash)
        } else {
            appContext?.let {
                LyricDiskCache.write(it, hash, dto.lrc, dto.krc, dto.translation, dto.romanization)
            }
        }
        return dto
    }

    /**
     * 磁盘缓存命中但 translation 为空的兜底：旧版本/某次残缺请求落盘的条目无法区分
     * "本来没翻译"与"请求失败"，先用无翻译缓存上屏，这里后台再取一次完整结果，
     * 取到翻译则覆盖磁盘并热更当前显示（仅当这首歌仍是当前曲且歌词页仍在显示它）。
     */
    private fun refreshLyricTranslation(mediaId: String, hash: String) {
        if (lyricCoordinator.isInFlight(mediaId)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { fetchAndCacheLyrics(hash) }.onSuccess { dto ->
                if (dto.translation.isNullOrBlank()) return@onSuccess
                val parsed = parseOnlineLyrics(mediaId, dto)
                lyricCoordinator.prewarm(mediaId, parsed)
                if (!lyricCoordinator.isInFlight(mediaId) &&
                    musicPlaying.value?.mediaId == mediaId &&
                    MediaViewModelObject.lyricMediaId.value == mediaId
                ) {
                    publishLyricPayload(mediaId, parsed)
                    MainViewModelObject.syncLyricIndex.intValue = -1
                    YosDiagnostics.log("LYRIC_TRANSLATION_REFRESHED", "id" to mediaId)
                }
            }
        }
    }

    /**
     * 在线歌词解析唯一入口：网络与磁盘两条路径共用，保证响应一致性（同输入逐位同输出）。
     *
     * [YosLrcFactory] 解析时会把 otherSideForLines 直接写进全局（对唱/RTL 对齐标记），
     * 所以这里解析前快照、解析后原样还原：预取「下一首」时会走到这里，若让它的解析结果
     * 留在全局，正在显示的那首歌的对齐标记会被别的歌覆盖。
     */
    /**
     * 本地/内嵌歌词统一解析入口：自动嗅探 TTML（优先），解析失败或非 TTML 时回退 LRC/纯文本。
     * 与 [parseOnlineLyrics] 共用 [lyricParseLock]，避免 IO 线程解析污染全局 `otherSideForLines`。
     */
    internal fun parseLocalLyrics(
        rawContent: String,
        totalDurationMs: Long,
    ): LyricLoadCoordinator.Payload {
        if (YosTtmlParser.isTtml(rawContent)) {
            val parsedTtml = runCatching { YosTtmlParser.parse(rawContent) }.getOrNull()
            return if (parsedTtml != null) {
                LyricLoadCoordinator.Payload(
                    entries = parsedTtml.entries,
                    otherSideForLines = parsedTtml.otherSideForLines,
                    syncedLyrics = parsedTtml.syncedLyrics,
                )
            } else {
                // TTML 识别命中但解析失败（如标签损坏/截断）时直接返回空歌词，
                // 绝不回退给纯文本时间轴合成——整段单行 XML 塞进逐字排版会撑爆内存。
                LyricLoadCoordinator.Payload(
                    entries = emptyList(),
                    otherSideForLines = emptyList(),
                    syncedLyrics = null,
                )
            }
        }
        return synchronized(lyricParseLock) {
            val restore = MediaViewModelObject.otherSideForLines.toList()
            try {
                val entries = YosLrcFactory().formatLrcEntriesWithFallback(rawContent, totalDurationMs)
                LyricLoadCoordinator.Payload(
                    entries = entries,
                    otherSideForLines = MediaViewModelObject.otherSideForLines.toList(),
                    syncedLyrics = null,
                )
            } finally {
                MediaViewModelObject.otherSideForLines.clear()
                MediaViewModelObject.otherSideForLines.addAll(restore)
            }
        }
    }

    private fun parseOnlineLyrics(
        mediaId: String,
        lyrics: LyricDiskCache.CachedLyrics
    ): LyricLoadCoordinator.Payload = synchronized(lyricParseLock) {
        val restore = MediaViewModelObject.otherSideForLines.toList()
        try {
            parseOnlineLyricsLocked(mediaId, lyrics)
        } finally {
            MediaViewModelObject.otherSideForLines.clear()
            MediaViewModelObject.otherSideForLines.addAll(restore)
        }
    }

    private fun parseOnlineLyricsLocked(
        mediaId: String,
        lyrics: LyricDiskCache.CachedLyrics
    ): LyricLoadCoordinator.Payload {
        val krcResult = lyrics.krc?.let { krc ->
            runCatching { YosLrcFactory().formatKrcEntries(krc, lyrics.translation) }
        }
        val krcEntries = krcResult?.getOrNull()
        return if (krcEntries != null && krcEntries.isNotEmpty()) {
            println("在线歌词使用 KRC 逐字 mediaId=$mediaId lines=${krcEntries.size}")
            LyricLoadCoordinator.Payload(
                entries = krcEntries,
                otherSideForLines = MediaViewModelObject.otherSideForLines.toList()
            )
        } else {
            val reason = when {
                lyrics.krc == null -> "krc_missing"
                krcResult?.exceptionOrNull() != null ->
                    "krc_parse_error=${krcResult.exceptionOrNull()?.javaClass?.simpleName}"
                else -> "krc_empty"
            }
            println("在线歌词回退 LRC mediaId=$mediaId reason=$reason")
            val lrcEntries = YosLrcFactory().formatLrcEntries(lyrics.lrc.orEmpty(), lyrics.translation)
            LyricLoadCoordinator.Payload(
                entries = lrcEntries,
                otherSideForLines = MediaViewModelObject.otherSideForLines.toList()
            )
        }
    }

    private fun refresh(music: YosMediaItem) {
        refreshJob?.cancel()
        refreshJob = Job()

        val scope = CoroutineScope(Dispatchers.IO + refreshJob!!)

        musicPlaying.value = music
        // 封面 Uri 必须在**同一个快照**里翻新：它曾经单独起一个协程写，于是切歌瞬间
        // 有一个"标题已是新歌、封面还是旧图"的窗口，播放页的大封面与背景各自从这两个
        // 状态取值，切歌过渡因此不同帧。现在两个状态同帧翻新，切歌过渡的唯一真相源
        // （`MediaViewModelObject.bitmap`）也就是背景的真相源。
        MediaViewModelObject.bitmap.value = music.thumb
        appContext?.let { yos.music.player.widget.SonifyWidgetUpdater.requestSync(it) }
        println("prepare 刷新UI状态 $music")

        scope.launch {
            println(musicPlaying.value)
        }

        scope.launch {
            MainViewModelObject.syncLyricIndex.intValue = -1
        }

        // 在线歌词由协调器加载；切歌时取消旧请求，但成功结果仍按 mediaId 缓存。
        scope.launch {
            ensureOnlineLyric(music)
        }
    }
}

class YosPlaybackService : MediaSessionService() {
    private val notificationID = 1145
    private val channelID = "YosMediaControllerChannelV2"

    // ---------- Crossfade 扶正（promote）状态 ----------
    // currentPlayer 是音频真相（真 ExoPlayer 实例），forwardingPlayer 是 MediaSession
    // 绑定的会话外壳。副 player 扶正时两者整体换引用：音频流不断，只换管理层。
    private var currentPlayer: ExoPlayer? = null
    private var forwardingPlayer: ForwardingPlayer? = null
    private var lyriconProviderController: LyriconProviderController? = null
    private var sessionAudioAttributes: AudioAttributes? = null
    private var primaryPlayerBuilder: (() -> ExoPlayer)? = null
    private var secondaryPlayerBuilder: (() -> ExoPlayer)? = null
    private var usbPlayRequested = false
    private var usbNeedsRebuild = false
    private var applyingUsbPause = false
    private var switchingOutput = false
    private data class PendingOutputChange(val enabled: Boolean, val resumeOverride: Boolean?)
    private var pendingOutputChange: PendingOutputChange? = null
    private var serviceDestroyed = false
    private var usbFocusHeld = false
    private var usbFocusRequest: AudioFocusRequest? = null
    private val usbHandler = Handler(Looper.getMainLooper())


    /** 应用侧大监听器：onCreate 里创建并挂到外壳上，扶正时随外壳迁移到新 player。 */
    private var playbackListener: Player.Listener? = null

    /**
     * 播放历史上报去重：服务生命周期内已报过的 "userid|mediaId" 集合（同一首在同账号下不重复报）。
     * 键里带 userid：同一服务内切换账号后，旧账号报过的歌要为新账号重报一次
     * （服务生命周期长于账号会话，不带 userid 会漏报新账号）。
     */
    private val playHistoryUploaded = mutableSetOf<String>()

    /** 听歌时长心跳循环：随服务生命周期启停（防重建叠加导致计时翻倍）。 */
    private var gradeHeartbeatJob: Job? = null

    /** 人声分离模型可用性的收集协程（服务重建时先取消旧的，防叠加）。 */
    private var vocalSepAvailabilityJob: Job? = null

    /** 通知栏「收藏」按钮的自定义命令（与模式命令同为裸串标识，不参与本地化）。 */
    private val favoriteToggle = "favorite_toggle"

    /** 通知栏「播放模式」按钮的自定义命令；四态共用一颗键，见 [NotificationPlaybackMode]。 */
    private val playbackMode = "playback_mode"

    /**
     * 通知栏收藏动作的协程作用域：onCreate 建、onDestroy 取消，与其它服务级 Job 同写法。
     * 主线程，与三处既有 UI 收藏调用点同口径（仓库内部自己把取歌单那步切到 IO）。
     * 可空是为了让 UI 侧那些临时 `YosPlaybackService()` 实例（只为调 setCustomButtons）
     * 不白造作用域。
     */
    private var notificationFavoriteScope: CoroutineScope? = null

    /** 通知栏按钮的刷新观察（收藏态/随机/循环任一变化即重建自定义按钮）。 */
    private var notificationButtonsJob: Job? = null

    /** 桌面小组件的播放状态与队列观察。 */
    private var widgetObserverJob: Job? = null

    companion object {
        private const val FLAG_ALWAYS_SHOW_TICKER = 0x1000000
        private const val FLAG_ONLY_UPDATE_TICKER = 0x2000000
    }

    @OptIn(UnstableApi::class)
    private fun setCustomButtons(player: ForwardingPlayer) {
        applyCustomButtons(
            shuffleModeEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
    }

    fun setCustomButtons(player: MediaController) {
        applyCustomButtons(
            shuffleModeEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
    }

    /**
     * 通知栏两个自定义按钮的唯一实现（两个重载只负责把各自播放器外壳的两路状态取出来）。
     *
     * 按钮从三颗变两颗的原因：媒体通知在 ⏮▶⏭ 之后只剩两个动作位，原先随机、循环各占一颗
     * 就满了，收藏没有位置。现在把随机与循环合并成一颗四态模式键（[NotificationPlaybackMode]），
     * 腾出的那一位给收藏。顺序是「收藏在前、模式在后」——收藏顶替原来随机所在的左侧位置。
     *
     * 收藏图标的状态取自 [FavoriteRepository.isFavorite]（同步读内存集合，不发网络），
     * 当前曲取 [MediaController.musicPlaying]——服务侧没有别的当前曲来源。
     *
     * **本函数会被未 attach 的临时实例调用**（UI 侧写的是 `YosPlaybackService().setCustomButtons(...)`），
     * 那种实例没有 Context，所以这里绝不能出现 `getString()` 或任何依赖 `this` 的调用：
     * displayName 只是命令标识，沿用裸串即可。
     */
    @OptIn(UnstableApi::class)
    private fun buildCustomButtons(
        shuffleModeEnabled: Boolean,
        repeatMode: Int
    ): ImmutableList<CommandButton> {
        if (!SettingsLibrary.NotificationEnableIcon) {
            return ImmutableList.of()
        }
        val useSmallerIcon = SettingsLibrary.NotificationSmallerIcon

        val favorited = musicPlaying.value
            ?.let { FavoriteRepository.isFavorite(it) }
            ?: false
        val favoriteIcon =
            when {
                favorited && useSmallerIcon -> R.drawable.ic_mini_notification_heart
                favorited -> R.drawable.ic_notification_heart
                useSmallerIcon -> R.drawable.ic_mini_notification_heart_off
                else -> R.drawable.ic_notification_heart_off
            }
        val favoriteButton = CommandButton.Builder()
            .setIconResId(favoriteIcon)
            .setDisplayName(favoriteToggle)
            .setSessionCommand(SessionCommand(favoriteToggle, Bundle()))
            .build()

        val mode = notificationModeOf(shuffleModeEnabled, repeatMode)
        val modeIcon =
            when (mode) {
                NotificationPlaybackMode.SHUFFLE ->
                    if (useSmallerIcon) R.drawable.ic_mini_shuffle else R.drawable.ic_shuffle

                NotificationPlaybackMode.REPEAT_ONE ->
                    if (useSmallerIcon) R.drawable.ic_mini_repeat_one else R.drawable.ic_repeat_one

                NotificationPlaybackMode.REPEAT_ALL ->
                    if (useSmallerIcon) R.drawable.ic_mini_repeat else R.drawable.ic_repeat

                NotificationPlaybackMode.ORDER ->
                    if (useSmallerIcon) R.drawable.ic_mini_repeat_off else R.drawable.ic_repeat_off
            }
        val modeButton = CommandButton.Builder()
            .setIconResId(modeIcon)
            .setDisplayName(playbackMode)
            .setSessionCommand(SessionCommand(playbackMode, Bundle()))
            .build()

        return ImmutableList.of(favoriteButton, modeButton)
    }

    @OptIn(UnstableApi::class)
    private fun applyCustomButtons(shuffleModeEnabled: Boolean, repeatMode: Int) {
        mediaSession?.setCustomLayout(buildCustomButtons(shuffleModeEnabled, repeatMode))
    }

    /**
     * 把当前曲的收藏态同步到活动 [MediaItem.mediaMetadata] 的 [HeartRating]（`METADATA_KEY_USER_RATING`）。
     *
     * ColorOS 媒体控制中心/锁屏卡片左侧收藏槽通过 `OplusMediaDataManagerStrategy.getHeartAction`
     * 读取 `USER_RATING`（`hasHeartFromRating`）并按需渲染实心/空心爱心。
     * 若当前条目的 `userRating` 已经与目标一致则直接跳过，不触发多余的 `replaceMediaItem`，
     * 避免撞上 OPlus 锁屏歌词防抖窗口；更新时经 `buildUpon()` 原样保留 `extras`（含 `lyricInfo`）与标题。
     */
    private fun syncCurrentItemUserRating(favorited: Boolean) {
        val fp = forwardingPlayer ?: return
        val expectedMediaId = musicPlaying.value?.mediaId ?: return
        val idx = fp.currentMediaItemIndex
        if (idx == C.INDEX_UNSET || idx >= fp.mediaItemCount) return
        val item = fp.currentMediaItem ?: return
        if (item.mediaId != expectedMediaId) return
        val desired = HeartRating(favorited)
        if (item.mediaMetadata.userRating == desired && item.mediaMetadata.overallRating == desired) return
        val updatedMetadata = item.mediaMetadata.buildUpon()
            .setUserRating(desired)
            .setOverallRating(desired)
            .build()
        fp.replaceMediaItem(idx, item.buildUpon().setMediaMetadata(updatedMetadata).build())
    }

    /**
     * 把 [nextNotificationMode] 算出的目标态落到播放器上。
     *
     * 四态里除 SHUFFLE 外都要把 shuffle 关掉：合并键的前提是「同一时刻只有一种模式生效」，
     * 否则会出现「随机 + 单曲循环」这种通知栏无法用一个图标表达的组合。
     */
    private fun applyNotificationMode(target: NotificationPlaybackMode, p: Player) {
        when (target) {
            NotificationPlaybackMode.ORDER -> {
                p.shuffleModeEnabled = false
                p.repeatMode = REPEAT_MODE_OFF
            }

            NotificationPlaybackMode.REPEAT_ALL -> {
                p.shuffleModeEnabled = false
                p.repeatMode = REPEAT_MODE_ALL
            }

            NotificationPlaybackMode.REPEAT_ONE -> {
                p.shuffleModeEnabled = false
                p.repeatMode = REPEAT_MODE_ONE
            }

            NotificationPlaybackMode.SHUFFLE -> {
                p.shuffleModeEnabled = true
                p.repeatMode = REPEAT_MODE_OFF
            }
        }
    }

    /**
     * 通知栏收藏键的动作：同步判当前态 → 走 [applyNotificationFavorite]。
     */
    private fun toggleNotificationFavorite() {
        val song = musicPlaying.value ?: return
        applyNotificationFavorite(song, desiredFavorited = !FavoriteRepository.isFavorite(song))
    }

    /**
     * 通知栏自定义收藏键与系统 `onSetRating`（ColorOS 原生爱心等）共用的收藏写入入口。
     *
     * 协程跑在主线程：与三处既有 UI 收藏调用点（NowPlaying / 画廊 / 歌单菜单）口径一致，
     * [FavoriteRepository] 内部只把真正取歌单的那步切到 IO，其余都是快照读写。
     * 失败要 Toast 出原因（未登录、上游拒绝），并靠仓库自身的乐观回滚把自定义图标与
     * `USER_RATING` 同步退回去。
     */
    private fun applyNotificationFavorite(
        song: yos.music.player.data.libraries.YosMediaItem,
        desiredFavorited: Boolean
    ) {
        val scope = notificationFavoriteScope ?: return
        if (FavoriteRepository.isFavorite(song) == desiredFavorited) {
            syncCurrentItemUserRating(desiredFavorited)
            forwardingPlayer?.let { setCustomButtons(it) }
            return
        }
        scope.launch {
            val result =
                if (desiredFavorited) {
                    FavoriteRepository.addFavorite(song)
                } else {
                    FavoriteRepository.removeFavorite(song)
                }
            result.onFailure { e ->
                Toast.makeText(
                    this@YosPlaybackService,
                    e.message ?: "收藏失败",
                    Toast.LENGTH_SHORT
                ).show()
            }
            // 仓库状态在成功/回滚后都可能变化，手动补刷自定义按钮与 HeartRating，不依赖观察协程时序
            val actualFavorited = musicPlaying.value
                ?.let { FavoriteRepository.isFavorite(it) }
                ?: false
            syncCurrentItemUserRating(actualFavorited)
            forwardingPlayer?.let { setCustomButtons(it) }
        }
    }

    private fun handleSessionSetRating(
        controller: MediaSession.ControllerInfo,
        mediaId: String?,
        rating: Rating
    ): ListenableFuture<SessionResult> {
        YosDiagnostics.log(
            "SVC_CMD",
            "cmd" to "setRating",
            "from" to controller.packageName,
            "id" to mediaId,
            "rating" to rating.toString()
        )
        val song = musicPlaying.value
            ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
        if (!mediaId.isNullOrEmpty() && song.mediaId != mediaId) {
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
        }
        val targetFavorited = resolveHeartRatingTarget(
            rating = rating,
            currentlyFavorited = FavoriteRepository.isFavorite(song)
        ) ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        applyNotificationFavorite(song, desiredFavorited = targetFavorited)
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    /**
     * 订阅「通知栏两颗自定义按钮 + 系统 HeartRating 元数据该长什么样」的输入，变了就同步。
     *
     * 这是旧实现的一个真实缺陷的补丁：以前只在建服务、点随机/循环、改设置时刷按钮，
     * 于是**切歌不会刷新**（上一首的收藏态一直挂在那一首上），在播放页/画廊/歌单菜单里
     * 收藏也不会刷新（通知栏那颗心还是旧的）。
     *
     * 四个输入都是 Compose 快照态，所以用 `snapshotFlow` 而不是轮询：
     *   - `musicPlaying.mediaId`：切到先前已入队的曲目时也校验其 `userRating` 是否过期
     *   - 收藏集合本身：`FavoriteRepository.isFavorite` 内部读的
     *     `KugouRepository.favoriteHashes` / `FavPlayListLibrary.favPlayList` 都在快照里，
     *     在别处收藏也会让这里发射
     *   - `MediaViewModelObject` 的随机/循环：由 Player.Listener 从真实播放器回流，
     *     不走 `currentPlayer`（那不是快照态，读它不会被追踪）
     *
     * `distinctUntilChanged` 是必须的：`isFavorite` 每次求值都会新建集合比较结果，
     * 没有它会在每次快照变更（比如进度、歌词）时都重建一遍通知栏按钮。
     */
    private fun startNotificationButtonsObserver() {
        notificationButtonsJob?.cancel()
        notificationButtonsJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            var lastButtons: Triple<Boolean, Boolean, Int>? = null
            snapshotFlow {
                val song = musicPlaying.value
                Pair(
                    song?.mediaId,
                    Triple(
                        song?.let { FavoriteRepository.isFavorite(it) } ?: false,
                        MediaViewModelObject.shuffleModeEnabled.value,
                        MediaViewModelObject.repeatMode.intValue
                    )
                )
            }
                .distinctUntilChanged()
                .collect { (_, buttons) ->
                    syncCurrentItemUserRating(buttons.first)
                    if (buttons != lastButtons) {
                        lastButtons = buttons
                        forwardingPlayer?.let { fp -> setCustomButtons(fp) }
                    }
                }
        }
    }

    private fun startWidgetObserver() {
        widgetObserverJob?.cancel()
        yos.music.player.widget.SonifyWidgetUpdater.requestSync(applicationContext)
        widgetObserverJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            snapshotFlow {
                val track = musicPlaying.value
                val queue = yos.music.player.code.MediaController.playingMusicList.value
                listOf(
                    track?.mediaId,
                    track?.uri?.toString(),
                    track?.title,
                    track?.artists,
                    track?.thumb?.toString(),
                    MediaViewModelObject.isPlaying.value,
                    MediaViewModelObject.shuffleModeEnabled.value,
                    MediaViewModelObject.repeatMode.intValue,
                    queue?.size ?: 0,
                    queue?.firstOrNull()?.mediaId,
                )
            }
                .distinctUntilChanged()
                .collectLatest {
                    yos.music.player.widget.SonifyWidgetUpdater.requestSync(applicationContext)
                }
        }
    }

    /*fun sendLyricTicker(lyric: String) {
        val notification = NotificationCompat.Builder(this, channelID).apply {
            setTicker(lyric)
            setSmallIcon(R.drawable.flamingo_icon_notification)
        }.build().also {
            it.extras.putInt("ticker_icon", R.drawable.flamingo_icon_notification)
            it.extras.putBoolean("ticker_icon_switch", true)
            it.flags = it.flags.or(FLAG_ALWAYS_SHOW_TICKER).or(FLAG_ONLY_UPDATE_TICKER)
        }

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        NotificationManagerCompat.from(this).notify(notificationID, notification)
    }*/

    private var saveJob: Job? = null

    fun saveDataWithDelay() {
        saveJob?.cancel()
        saveJob = CoroutineScope(Dispatchers.IO).launch {
            delay(200)
            withContext(Dispatchers.Main) {
                saveData()
            }
        }
    }

    private fun saveData() {
        println("持久化 尝试保存播放状态")
        if (musicPlaying.value != null && mediaControl != null) {
            println("持久化 保存播放状态")
            MusicLibrary.updatePlayStatus(
                PlayStatus(
                    musicPlaying.value,
                    mediaControl?.currentPosition ?: 0,
                    mediaControl?.shuffleModeEnabled ?: false,
                    mediaControl?.repeatMode ?: REPEAT_MODE_ALL
                )
            )
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        UsbExclusiveController.init(applicationContext)
        // 音质切换需要读偏好与网络形态：服务创建时注入应用级 Context（幂等）
        yos.music.player.code.MediaController.appContext = applicationContext
        yos.music.player.data.repositories.NetworkObserver.init(applicationContext)
        // 人声分离：注入 Context 并探测模型是否可用（只查 assets，不解码模型）。
        // 模型可用性变化会推到 VocalSeparationState.available，UI 据此置灰按钮。
        VocalSeparationController.init(applicationContext)
        // 模型探测在后台线程完成，把结果同步进 Compose 状态（UI 只读 VocalSeparationState）
        vocalSepAvailabilityJob?.cancel()
        vocalSepAvailabilityJob = CoroutineScope(Dispatchers.Main).launch {
            VocalSeparationController.available.collect { present ->
                yos.music.player.data.objects.VocalSeparationState.updateAvailability(present)
            }
        }
        val audioAttributes: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        sessionAudioAttributes = audioAttributes
        // 主/副 player 共用这一套解码配置：过渡窗口里新曲必须与正在播的这曲走同一条解码
        // 路径，否则"切个歌顺便换了渲染器"会听出音色差
        //
        // playerKey 决定人声分离处理器的归属：主副各持一份（TFLite 的 Interpreter
        // 不是线程安全的，而交叉淡化期间两台 player 会同时出声）。
        fun renderFactory(playerKey: String): DefaultRenderersFactory =
            YosRenderFactory(this, playerKey)
                .setEnableAudioFloatOutput(
                    SettingsLibrary.AudioFloatOutput
                )
                .setEnableDecoderFallback(true)
                .setEnableAudioTrackPlaybackParams(
                    SettingsLibrary.HardwareAudioTrackPlayBackParams
                )
                .setExtensionRendererMode(
                    // 三档语义（2026-11-01 修正）：以前 Auto 指向 PREFER，而 YosRenderFactory
                    // 又自己把手build 的 FFmpeg 排在第一位，导致三档全都走软解（详见
                    // YosRenderFactory.buildAudioRenderers 的注释）。现在软解由
                    // DefaultRenderersFactory 自己插，档位才真正对应行为：
                    //   Auto   = ON   → 普通格式硬件优先，FLAC 走 FFmpeg 软解避开系统解码器卡死，其余硬解不支持时 FFmpeg 兜底
                    //   FFmpeg = PREFER → 软解优先（用于排查硬件解码出的怪声/无声）
                    //   System = OFF  → 只用硬件
                    when (SettingsLibrary.Codec) {
                        "Auto" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                        "System" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                        else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                    }
                )
        // 主/副 player 各持一份（LoadControl 不能跨 player 共享实例）。
        // 两个目标必须一起抬：只抬时间没用——media3 还有一层"字节预算"，音频默认约 12.5MB，
        // 无损曲目约 12.5MB 只够 60~105 秒，会先卡住。故时间 50s→90s、字节 12.5MB→32MB，
        // 双管齐下把前向储备真正做深，扛住更长的网络/代理断流；起播/断点阈值保持默认，
        // 避免"停了更久才恢复"。副 player（crossfade 预取下一首）吃到同一份红利。
        fun loadControl(): DefaultLoadControl =
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 50_000,
                    /* maxBufferMs = */ 90_000,
                    /* bufferForPlaybackMs = */ 2_500,
                    /* bufferForPlaybackAfterRebufferMs = */ 5_000
                )
                .setTargetBufferBytes(32 * 1024 * 1024)
                .build()
        primaryPlayerBuilder = {
            ExoPlayer.Builder(this, renderFactory(VocalSeparationController.PLAYER_PRIMARY))
                .setAudioAttributes(audioAttributes, SettingsLibrary.AudioAttributes && !UsbExclusiveController.enabled)
                .setLoadControl(loadControl())
                .setHandleAudioBecomingNoisy(!UsbExclusiveController.enabled)
                .setMediaSourceFactory(buildKugouMediaSourceFactory(this))
                .build().also {
                    it.setWakeMode(C.WAKE_MODE_LOCAL)
                    it.volume = AppVolumeController.currentMasterGain()
                    if (!UsbExclusiveController.enabled) {
                        it.setPlaybackSpeed(SettingsLibrary.PlaybackSpeed.toFloat())
                    }
                }
        }
        val player = primaryPlayerBuilder!!.invoke()
        // 熄屏续播的 CPU 保障：不设的话是默认 WAKE_MODE_NONE，熄屏后系统可以随时冻结本进程
        //（11-03 真机事故：冻结 40 分钟，连诊断心跳都停写）。LOCAL 而不是 NETWORK——
        // 纯音频不需要 WifiLock，NETWORK 会额外持一把早已废弃的高性能 Wi-Fi 锁。
        player.setWakeMode(C.WAKE_MODE_LOCAL)
        player.volume = AppVolumeController.currentMasterGain()
        currentPlayer = player
        AppVolumeController.attachAudioPlayerProvider { currentPlayer }

        // ---------- 歌曲平滑过渡（Crossfade） ----------
        // 副 player 只在过渡窗口里发声，且不申请音频焦点（handleAudioFocus=false：它一旦去
        // 抢焦点，主 player 会被抑制，重叠就变成"两边都没声"），也不接 MediaSession——
        // 通知栏、锁屏、歌词、音质逻辑全部仍以主 player 为准。
        // 淡化结束时不做任何 seek：副 player 携带完整队列克隆被就地扶正（promoteSecondary），
        // 音频流从头到尾同一条 AudioTrack，接缝在音频层面不存在。
        secondaryPlayerBuilder = {
            check(!UsbExclusiveController.enabled) { "USB exclusive output has a single owner" }
            lateinit var secondary: ExoPlayer
            secondary = ExoPlayer.Builder(this, renderFactory(VocalSeparationController.PLAYER_SECONDARY))
                .setAudioAttributes(audioAttributes, false)
                .setLoadControl(loadControl())
                .setHandleAudioBecomingNoisy(true)
                .setMediaSourceFactory(buildKugouMediaSourceFactory(this) {
                    if (currentPlayer === secondary) PlaybackRequestPurpose.PLAYBACK
                    else PlaybackRequestPurpose.CROSSFADE_PREFETCH
                })
                .build().also { it.setWakeMode(C.WAKE_MODE_LOCAL) }
            secondary
        }
        attachCrossfadeTo(player)

        forwardingPlayer = makeForwardingPlayer(player)
        // 在线跳歌的计数/退避不在这里：挂在 listener 字段上会在 Crossfade 扶正时被连带迁移，
        // 且"只在 READY 清零"使其在 IDLE 错误态下永远回不了零（详见 OnlineSkipState）
        val listener = object : Player.Listener {

                override fun onTracksChanged(tracks: Tracks) {
                    if (UsbExclusiveController.enabled) {
                        tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                            ?.let { group ->
                                val selected = (0 until group.length).firstOrNull(group::isTrackSelected) ?: 0
                                UsbExclusiveController.reportSourceFormat(group.getTrackFormat(selected))
                            }
                    }
                    // 抽到 handleTracksChanged：扶正后副 player 不会再有 tracks 事件，
                    // promote 事务需要手动补发同一套处理
                    currentPlayer?.let { runCatching { handleTracksChanged(it, tracks) } }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    // 换曲 = 上一次拦截的上下文已失效；但队列重建/重备**同一首**也会派发
                    // transition（reason=PLAYLIST_CHANGED），那种不能把说明框收掉。
                    yos.music.player.data.objects.PlaybackBlockState.clearIfOtherTrack(mediaItem?.mediaId)
                    // 人声分离换曲保持开启：跨曲目仅清上一首流式推理缓冲，不自动关闭伴唱模式
                    yos.music.player.data.objects.VocalSeparationState.onTrackChanged(mediaItem?.mediaId)
                    // 抽到 handleTrackSwitched：扶正后副 player 不会再有 transition 事件，
                    // promote 事务需要手动补发同一套处理
                    handleTrackSwitched(mediaItem, reason)
                    println("更新 $mediaItem")
                    super.onMediaItemTransition(mediaItem, reason)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    super.onPlaybackStateChanged(playbackState)
                    val p = currentPlayer
                    MediaViewModelObject.playbackState.intValue = playbackState
                    if (playbackState != Player.STATE_READY) {
                        // 进 BUFFERING/IDLE/ENDED 时立刻收敛 FadeExo 目标态，防止缓冲期间谎报在播
                        FadeExo.syncFromEngine(
                            isPlayingNow = false,
                            playbackState = playbackState
                        )
                    }
                    // 自然播完：state 走 ENDED 且随后才有 media item transition。在这里
                    // 结账，段的结束原因才能如实标成「完整播放」而不是被切歌路径一律
                    // 记成「切换下一首」（旧实现只有切歌结账，end 的 state 永远错）。
                    if (playbackState == Player.STATE_ENDED) {
                        ListenReportService.onSongEnded(
                            yos.music.player.code.utils.player.PlaybackEndReason.COMPLETED
                        )
                        val session = ListenTogetherObject.activeSession
                        val endedItem = yos.music.player.code.MediaController.musicPlaying.value
                        if (session != null && !session.closed && session.isOwner && endedItem != null) {
                            session.ownerHandleSongCompleted(endedItem)
                        }
                    }
                    YosDiagnostics.log(
                        "STATE",
                        "s" to YosDiagnostics.stateLabel(playbackState),
                        "pos" to p?.currentPosition,
                        "buf" to p?.bufferedPosition,
                        "idx" to p?.currentMediaItemIndex,
                        "q" to p?.mediaItemCount,
                        "mediaId" to p?.currentMediaItem?.mediaId,
                        "pwr" to p?.playWhenReady,
                        "playing" to p?.isPlaying,
                        "shuffle" to p?.shuffleModeEnabled,
                        "repeat" to p?.repeatMode
                    )
                }

                override fun onPlayerError(error: PlaybackException) {
                    super.onPlayerError(error)
                    val p = currentPlayer ?: return
                    if (UsbExclusiveController.enabled) {
                        // USB/decode failures must never trigger online auto-skip/quality downgrade.
                        UsbExclusiveController.reportPlaybackError(error.localizedMessage ?: error.errorCodeName)
                        pauseUsbPlayback("player_error", clearIntent = true)
                        return
                    }
                    // 先把完整现场落盘（错误码 + 因果链头 + 媒体），再走原有的跳歌策略：
                    // 下面那些 println 在 release 全部会被 R8 剥掉，当初就是靠它们查不出东西的
                    val errorCause = generateSequence<Throwable>(error) { it.cause }
                        .joinToString("<") { it.javaClass.simpleName }
                    YosDiagnostics.log(
                        "PLAY_ERROR",
                        "code" to error.errorCodeName,
                        "mediaId" to p.currentMediaItem?.mediaId,
                        "chain" to errorCause,
                        "buf" to p.bufferedPosition,
                        "pwr" to p.playWhenReady
                    )
                    if (!OnlineSkipPolicy.shouldReactToPlayerError(p.playWhenReady)) {
                        // 用户并未请求播放（例如冷启动恢复、暂停态重载等后台预载失败）：
                        // 绝不弹“网络异常”提示，也不跳歌、不排自动重播，静默停在当前曲待用户点播。
                        FadeExo.cancelOnError()
                        YosDiagnostics.log(
                            "PLAY_ERROR_SUPPRESSED",
                            "why" to "not_playing",
                            "code" to error.errorCodeName,
                            "mediaId" to p.currentMediaItem?.mediaId
                        )
                        return
                    }
                    // 在线歌曲 URL 解析/加载失败：按失败**类型**分别处理——逐首拦截时
                    // 跳下一首是对的，整账号鉴权失效时跳多少首都一样，应挂起退避而不是数满 10 首。
                    val failedItem = p.currentMediaItem
                    if (failedItem?.mediaId?.startsWith("kugou-online-") == true) {
                        // 错误态下 hasNextMediaItem() 恒 false，改用队列索引判断是否还有下一首
                        val hasNext = if (p.repeatMode == REPEAT_MODE_ALL) {
                            p.mediaItemCount > 1
                        } else {
                            p.currentMediaItemIndex < p.mediaItemCount - 1
                        }
                        val kind = classifyOnlineFailure(error)
                        val reason = userReasonOf(error, kind)
                        if (kind == OnlineFailureKind.VERIFICATION_REQUIRED) {
                            // 只写全局状态（说明弹窗 + 播放页胶囊都读它）；验证动作交给 UI
                            raisePlaybackBlock(error)
                        }
                        when (OnlineSkipState.decide(kind, hasNext, KugouRepository.isAuthInvalidWindow())) {
                            OnlineSkipPolicy.Decision.SKIP_NEXT ->
                                skipPastUnplayable(failedItem, reason)

                            OnlineSkipPolicy.Decision.HOLD_AND_RETRY ->
                                holdForRetry(reason)

                            OnlineSkipPolicy.Decision.STOP ->
                                if (kind == OnlineFailureKind.NOT_LOGGED_IN) {
                                    stopNotLoggedIn(reason)
                                } else {
                                    stopAutoSkip(reason)
                                }
                        }
                    } else {
                        FadeExo.cancelOnError()
                        val msg = when (error.errorCode) {
                            PlaybackException.ERROR_CODE_DECODING_FAILED,
                            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                                "音频解码失败，可尝试在设置中切换 FFmpeg 解码器"
                            else -> "无法播放当前音频"
                        }
                        Toast.makeText(this@YosPlaybackService, msg, Toast.LENGTH_SHORT).show()
                    }
                }

                /*override fun onIsPlayingChanged(isPlaying: Boolean) {
                    saveData()
                    super.onIsPlayingChanged(isPlaying)
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    saveData()
                    super.onRepeatModeChanged(repeatMode)
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    saveData()
                    super.onShuffleModeEnabledChanged(shuffleModeEnabled)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState != Player.STATE_BUFFERING) {
                        saveData()
                    }
                    super.onPlaybackStateChanged(playbackState)
                }*/

                override fun onRepeatModeChanged(repeatMode: Int) {
                    super.onRepeatModeChanged(repeatMode)
                    // 循环/随机变化会让副 player 克隆的队列语义失真：过渡窗口内直接作废
                    CrossfadeExo.abort("repeat_mode")
                    MediaViewModelObject.repeatMode.intValue = repeatMode
                    yos.music.player.widget.SonifyWidgetUpdater.requestSync(applicationContext)
                    val session = ListenTogetherObject.activeSession
                    if (session != null && !session.closed && session.isOwner && !ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                        session.ownerSetPlayMode(ListenTogetherPlayerAdapter.playModeForRoom())
                    }
                }

                override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                    super.onTimelineChanged(timeline, reason)
                    currentPlayer?.let { p ->
                        yos.music.player.code.MediaController.currentRawIndex.intValue = p.currentMediaItemIndex
                    }
                    yos.music.player.code.MediaController.queueOrderVersion.intValue++
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    super.onShuffleModeEnabledChanged(shuffleModeEnabled)
                    CrossfadeExo.abort("shuffle_mode")
                    // 随机关闭后手动切歌回到 Media3 原语义：旧轮次路径不再有意义
                    if (!shuffleModeEnabled) yos.music.player.code.MediaController.clearShuffleHistory()
                    MediaViewModelObject.shuffleModeEnabled.value = shuffleModeEnabled
                    yos.music.player.code.MediaController.queueOrderVersion.intValue++
                    yos.music.player.widget.SonifyWidgetUpdater.requestSync(applicationContext)
                    val session = ListenTogetherObject.activeSession
                    if (session != null && !session.closed && session.isOwner && !ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                        session.ownerSetPlayMode(ListenTogetherPlayerAdapter.playModeForRoom())
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    super.onIsPlayingChanged(isPlaying)
                    if (isPlaying) {
                        yos.music.player.widget.SonifyWidgetState.hasPlayedInSession = true
                        OnlineSkipState.reset("playing")
                        // 真的出声了 = 拦截已解除（也可能只是换了一首能播的）：收掉提示
                        yos.music.player.data.objects.PlaybackBlockState.clear()
                        // 真的出声了 = 凭据显然还有效：撤掉"登录已失效"的误报
                        //（该状态只在 /song/url 回 token 拒绝时置位，可能是瞬时判定）。
                        yos.music.player.data.objects.KugouAccountState.onPlaybackSucceeded()
                    }
                    val engineState = currentPlayer?.playbackState ?: Player.STATE_IDLE
                    MediaViewModelObject.playbackState.intValue = engineState
                    // 引擎真态回写：同时收敛 targetStatus 与 isPlaying（READY 下淡变进行中不覆盖）。
                    // 淡变之外引擎自己变了（自然播完、出错、缓冲卡住、被外部暂停），targetStatus 会停在
                    // 旧值，ForwardingPlayer.isPlaying() 就长期谎报——STATE_LIE 记录的就是这个。
                    FadeExo.syncFromEngine(
                        isPlayingNow = isPlaying,
                        playbackState = engineState
                    )
                    MediaViewModelObject.isPlaying.value =
                        FadeExo.shouldReportPlayingFromEngine(isPlaying, engineState)
                    yos.music.player.widget.SonifyWidgetUpdater.requestSync(applicationContext)
                    pushListeningOnline(isPlaying, currentPlayer?.currentMediaItem?.mediaId)
                    // CSCC 计时器：暂停停表、恢复续跑（实际播放毫秒）。
                    // 带上当前条目的身份，供「ENDED 后重播」补建计时段——那种路径没有
                    // media item transition，不带就整段不被计时。
                    val csccMediaId = currentPlayer?.currentMediaItem?.mediaId
                    yos.music.player.data.repositories.ListenReportService.onPlayingChanged(
                        playing = isPlaying,
                        songId = csccMediaId,
                        mixsongid = csccMediaId
                            ?.takeIf { it.startsWith("kugou-online-") }
                            ?.removePrefix("kugou-online-")
                            ?.let { KugouRepository.songIdentityFor(it)?.mixsongId }
                            ?.takeIf { it > 0L }
                            ?.toString()
                    )
                    YosDiagnostics.log(
                        "ISPLAYING",
                        "v" to isPlaying,
                        "state" to YosDiagnostics.stateLabel(currentPlayer?.playbackState ?: Player.STATE_IDLE),
                        "sup" to (currentPlayer?.playbackSuppressionReason ?: -1)
                    )
                }

                /** 拖动进度：CSCC 计时器先结算再起表，seek 跳变不计入时长。 */
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int
                ) {
                    super.onPositionDiscontinuity(oldPosition, newPosition, reason)
                    // SEEK 埋点：此前这条分支一句话都不写，"唱到一半没声、进度自己往回跳"
                    // 在日志上只能看到随之而来的 BUFFERING/OPEN_START，谁发起的完全空白
                    // （两次真机取证都卡在这里）。delta 为负说明位置倒退，是"回跳"的确证。
                    YosDiagnostics.log(
                        "SEEK",
                        "old" to oldPosition.positionMs,
                        "new" to newPosition.positionMs,
                        "d" to (newPosition.positionMs - oldPosition.positionMs),
                        "oldIdx" to oldPosition.mediaItemIndex,
                        "newIdx" to newPosition.mediaItemIndex,
                        "reason" to reason,
                        "state" to YosDiagnostics.stateLabel(
                            currentPlayer?.playbackState ?: Player.STATE_IDLE
                        ),
                        "pwr" to runCatching { currentPlayer?.playWhenReady }.getOrDefault(false),
                        "playing" to runCatching { currentPlayer?.isPlaying }.getOrDefault(false),
                        "scrub" to MainViewModelObject.scrubPositionMs.value
                    )
                    if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                        yos.music.player.data.repositories.ListenReportService.onSeek()
                        // seek 后引擎的流式状态全部失效（carry / OLA 尾量 / 28 路状态），
                        // 必须清掉重来，否则会残留上一位置的混响尾巴。开关不动。
                        VocalSeparationController.requestResetAll()
                        if (!ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                            val session = ListenTogetherObject.activeSession
                            if (session != null && !session.closed) {
                                if (session.isOwner) {
                                    session.ownerSeek(newPosition.positionMs)
                                } else {
                                    session.detachBySeek()
                                }
                            }
                        }
                    }
                }

                /**
                 * 焦点被瞬态抑制时 playWhenReady 仍为 true 但不进声——正是"进度在走却没声音"
                 * 的形态。不记这一条就分不开"被别的 app 抢焦点"与"引擎自杀"。
                 */
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (UsbExclusiveController.enabled && !playWhenReady && !switchingOutput && !applyingUsbPause && !serviceDestroyed) {
                        pauseUsbPlayback("engine_paused", clearIntent = true)
                        return
                    }
                    if (UsbExclusiveController.enabled && playWhenReady && !switchingOutput) {
                        usbPlayRequested = true
                        if (!UsbExclusiveController.beforePlay()) {
                            pauseUsbEngine()
                        } else if (!requestUsbFocus()) {
                            pauseUsbPlayback("focus_denied", clearIntent = true)
                            UsbExclusiveController.reportPlaybackError(getString(R.string.usb_focus_denied))
                        } else {
                            UsbExclusiveController.setPlaybackAuthorized(true)
                        }
                    }
                }

                override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                    super.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)
                    YosDiagnostics.log("SUPPRESSION", "r" to playbackSuppressionReason)
                }

                override fun onEvents(player: Player, events: Player.Events) {
                    super.onEvents(player, events)

                    if (events.containsAny(
                            Player.EVENT_PLAY_WHEN_READY_CHANGED,
                            Player.EVENT_PLAYBACK_STATE_CHANGED,
                            Player.EVENT_MEDIA_ITEM_TRANSITION,
                            Player.EVENT_REPEAT_MODE_CHANGED,
                            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED
                        )
                    ) {
                        saveDataWithDelay()
                    }
                }

            }
        playbackListener = listener
        forwardingPlayer!!.addListener(listener)
        lyriconProviderController = LyriconProviderController(this).also {
            it.start(forwardingPlayer!!)
        }

        // ---------- 听歌时长心跳上报（对照 md3Music，计时口径已修正） ----------
        // 每 30s 喂一次 ListeningGradeTracker。是否在线播放由播放器回调经
        // ListeningGradeTracker.setListeningOnline 推送（对齐 md3Music PlayerProvider），
        // 心跳只读该镜像，不在 IO 线程直读 Compose 快照态（musicPlaying/isPlaying）。
        // 计时在 setListeningOnline 的边沿打墙钟点、由心跳结算：播放 25s 就暂停只记 25s，
        // 不再按整拍 30s 硬记（旧实现单次收听误差可达 ±30s）。
        // 循环挂服务生命周期：服务销毁必须停，否则系统回收重建后会叠加第二个
        // 循环，同一秒被计两次、时长翻倍多报。
        gradeHeartbeatJob?.cancel()
        gradeHeartbeatJob = CoroutineScope(Dispatchers.IO).launch {
            while (true) {
                delay(30_000L)
                runCatching {
                    ListeningGradeTracker.onHeartbeat(intervalSec = 30)
                }
            }
        }

        /*val repeatButton = CommandButton.Builder()
            .setIconResId(android.R.drawable.ic_media_rew)
            .setSessionCommand(SessionCommand(SAVE_TO_FAVORITES, Bundle()))
            .build()*/

        @Suppress("DEPRECATION")
        class YosMediaSessionCallback : MediaSession.Callback {
            // ——诊断探针：外部 controller（通知栏/语音助手/车机/蓝牙耳机）能直接
            // stop/pause/改队列，是"无错静默停播"的头号盲区；全部只记日志不改行为。
            // 与 TLMUT/SRC 探针合用：SVC_CMD 缺席而 TLMUT 在场 → app 内路径；
            // SVC_CMD 在场 → 外部命令，from 直接点名发包应用。
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                YosDiagnostics.log("SVC_CMD", "cmd" to "connect", "from" to controller.packageName)
                    val sessionCommands =
                        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(SessionCommand(playbackMode, Bundle.EMPTY))
                        .add(SessionCommand(favoriteToggle, Bundle.EMPTY))
                        .add(SessionCommand(yos.music.player.code.MediaController.CMD_SET_SHUFFLE_ORDER, Bundle.EMPTY))
                        .build()

                val resultBuilder = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                forwardingPlayer?.let { fp ->
                    resultBuilder.setCustomLayout(
                        buildCustomButtons(
                            shuffleModeEnabled = fp.shuffleModeEnabled,
                            repeatMode = fp.repeatMode
                        )
                    )
                }
                return resultBuilder.build()
            }

            override fun onSetRating(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                rating: Rating
            ): ListenableFuture<SessionResult> {
                return handleSessionSetRating(controller = controller, mediaId = null, rating = rating)
            }

            override fun onSetRating(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaId: String,
                rating: Rating
            ): ListenableFuture<SessionResult> {
                return handleSessionSetRating(controller = controller, mediaId = mediaId, rating = rating)
            }

            override fun onSetMediaItems(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: List<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                YosDiagnostics.log(
                    "SVC_CMD", "cmd" to "setMediaItems",
                    "from" to controller.packageName, "n" to mediaItems.size
                )
                return super.onSetMediaItems(session, controller, mediaItems, startIndex, startPositionMs)
            }

            override fun onAddMediaItems(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: List<MediaItem>
            ): ListenableFuture<List<MediaItem>> {
                YosDiagnostics.log(
                    "SVC_CMD", "cmd" to "addMediaItems",
                    "from" to controller.packageName, "n" to mediaItems.size
                )
                return super.onAddMediaItems(session, controller, mediaItems)
            }

            // 注：1.4.0 的 MediaSession.Callback 没有 onPlay/onPause/onStop 钩子，
            // 传输类命令不经过 callback；但它最终必打到底层 player 状态机 →
            // STATE 探针的"IDLE 且无 TLMUT/SRC/PLAY_ERROR 邻近行"形态即可判外源 stop。

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                val p = currentPlayer
                when (customCommand.customAction) {
                    // 合并后的模式键：四态推进。目标态由纯函数算，写入统一走
                    // applyNotificationMode，保证「显示什么」与「写什么」永远成对。
                    playbackMode -> {
                        if (p != null) {
                            applyNotificationMode(
                                nextNotificationMode(p.shuffleModeEnabled, p.repeatMode),
                                p
                            )
                            forwardingPlayer?.let { setCustomButtons(it) }
                        }
                    }

                    // 收藏键：异步（在线曲要走云端），图标刷新由 toggleNotificationFavorite
                    // 内部在完成/回滚后再补一次。
                    favoriteToggle -> toggleNotificationFavorite()

                    // 随机模式下拖拽重排：同步改写底层 ExoPlayer 的 ShuffleOrder
                    yos.music.player.code.MediaController.CMD_SET_SHUFFLE_ORDER -> {
                        val order = args.getIntArray(yos.music.player.code.MediaController.EXTRA_SHUFFLE_ORDER)
                        if (p != null && order != null && order.size == p.mediaItemCount) {
                            p.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, 0L))
                            yos.music.player.code.MediaController.queueOrderVersion.intValue++
                        }
                    }

                    else -> return super.onCustomCommand(session, controller, customCommand, args)
                }
                return Futures.immediateFuture(
                    SessionResult(SessionResult.RESULT_SUCCESS)
                )
            }
            /*override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent
            ): Boolean {
                val keyEvent = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                if (keyEvent != null) {
                    when (keyEvent.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY -> {
                            player.fadePlay()
                        }

                        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            player.fadePause()
                        }

                        KeyEvent.KEYCODE_MEDIA_NEXT -> {
                            player.seekToNextMediaItem()
                        }

                        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                            player.seekToPreviousMediaItem()
                        }
                    }
                }
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }*/
        }

        mediaSession =
            MediaSession
                .Builder(this, forwardingPlayer!!)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                )
                .setShowPlayButtonIfPlaybackIsSuppressed(true)
                .setCallback(YosMediaSessionCallback())
                .build()
        /*
                val mediaButtonReceiver = ComponentName(this, MediaButtonReceiver::class.java)
                val mediaButtonIntent = Intent(Intent.ACTION_MEDIA_BUTTON)
                mediaButtonIntent.component = mediaButtonReceiver
                val pendingIntent = PendingIntent.getBroadcast(this, 0, mediaButtonIntent, PendingIntent.FLAG_UPDATE_CURRENT)
                mediaSession.setMediaButtonReceiver(pendingIntent)
        */

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Sonify Media Control"
            val descriptionText = "Sonify Media Control Notification Channel"
            // 渠道重要性创建后不可改：熄屏播放中断的根因是 OEM 省电冻结，无声（NONE）渠道
            // 会让前台服务存在感极低；V2 渠道用 LOW（不发声但正常展示），并清理旧渠道。
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(channelID, name, importance).apply {
                description = descriptionText
                enableVibration(false)
                vibrationPattern = longArrayOf(0)
                setSound(null, null)
            }
            val notificationManager: NotificationManager =
                ContextCompat.getSystemService(
                    this,
                    NotificationManager::class.java
                ) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            notificationManager.deleteNotificationChannel("YosMediaControllerChannel")
        }

        val notificationProvider =
            DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(notificationID)
                .setChannelId(channelID)
                .build()

        /*DefaultMediaNotificationProvider(
            this,
            {
                notificationID
            },
            channelID,
            notificationID
        )*/

        notificationProvider.setSmallIcon(R.drawable.flamingo_icon_notification)

        this.setMediaNotificationProvider(notificationProvider)

        setCustomButtons(forwardingPlayer!!)
        notificationFavoriteScope?.cancel()
        notificationFavoriteScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        startNotificationButtonsObserver()
        startWidgetObserver()

        YosDiagnostics.log("SVC_CREATE", "player" to player.javaClass.simpleName)
        // 心跳读原始 player（真相），不读 ForwardingPlayer：后者的 isPlaying() 被重写成
        // FadeExo.targetStatus != 0，拿它做心跳会把"谎报的在播"当成事实
        YosDiagnostics.attachPlayback(this, player)

        // ---------- 在线失败的退避重备动作 ----------
        // 锁存（HOLD_AND_RETRY）到点只做一件事：把当前条目重新 prepare。不改索引、不改队列，
        // 所以用户看到的还是同一首歌；上游恢复（真机那次 illegal_key 持续 5 分钟后自愈）即自动续播，
        // 不需要用户杀进程重开或回列表重新点歌。
        OnlineSkipState.attach {
            val fp = forwardingPlayer
            when {
                fp == null -> YosDiagnostics.log("SKIP_REARM_SKIP", "why" to "no_player")
                !fp.playWhenReady ->
                    YosDiagnostics.log("SKIP_REARM_SKIP", "why" to "not_playing")
                // 已经自己在播了（用户动过、或上一轮重试已成功）：什么都不做
                fp.playbackState == Player.STATE_READY && fp.isPlaying ->
                    YosDiagnostics.log("SKIP_REARM_SKIP", "why" to "already_playing")

                else -> {
                    CrossfadeExo.abort("skip_rearm")
                    runCatching {
                        fp.play()
                        fp.prepare()
                    }
                }
            }
        }

        UsbExclusiveController.attachHost(
            onModeChanged = { enabled ->
                if (!serviceDestroyed) rebuildForOutput(enabled)
            },
            onPlaybackBlocked = { reason ->
                if (!serviceDestroyed) {
                    val confirming = UsbExclusiveController.state.value.status == UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION
                    pauseUsbPlayback(reason, clearIntent = !confirming)
                }
            },
            onPlaybackReady = {
                if (!serviceDestroyed && UsbExclusiveController.enabled && usbPlayRequested) requestUsbPlayback()
            },
        )
        onServiceRunning()
    }

    /**
     * 把一次播放失败归到 [OnlineFailureKind]。顺序有意为之：
     *  1. 鉴权失效优先——它是整账号层面的，误判成"网络抖动"就会退避重试、把同一个 502 刷成屏；
     *  2. 取消/中断排在网络之前——切歌时 ExoPlayer 会中断 Loader 线程，那层 IOException 不是
     *     失败证据（KugouResolvingDataSource 对此已专门区分，这里不能又把它算回来）。
     */
    private fun classifyOnlineFailure(error: PlaybackException): OnlineFailureKind {
        val chain = generateSequence<Throwable>(error) { it.cause }.toList()
        return when {
            chain.any { it is KugouNotLoggedInException } -> OnlineFailureKind.NOT_LOGGED_IN
            chain.any { it is KugouAuthInvalidException } -> OnlineFailureKind.AUTH_INVALID
            chain.any { it is KugouVerificationRequiredException } -> OnlineFailureKind.VERIFICATION_REQUIRED
            chain.any { it is KugouSignatureRejectedException } -> OnlineFailureKind.SIGNATURE_REJECTED
            chain.any { it is KugouTokenRejectedException } -> OnlineFailureKind.TOKEN_REJECTED
            chain.any { it is KugouRepository.KugouPlayBlockedException } -> OnlineFailureKind.BLOCKED
            chain.any {
                it is InterruptedException ||
                    (it is kotlinx.coroutines.CancellationException &&
                            it !is kotlinx.coroutines.TimeoutCancellationException)
            } -> OnlineFailureKind.OTHER
            chain.any {
                it is java.net.SocketTimeoutException ||
                    it is java.io.InterruptedIOException ||
                    it is kotlinx.coroutines.TimeoutCancellationException
            } -> OnlineFailureKind.TIMEOUT
            chain.any { it is java.io.IOException } -> OnlineFailureKind.NETWORK
            else -> OnlineFailureKind.OTHER
        }
    }

    /**
     * 用户可见原因：鉴权失效点名"重新登录"；网络/超时给一句人话——绝不把内部报错串
     * （如 "Timed out waiting for 10000 ms"）漏给用户；确凿拒播用上游给的字段级原因。
     */
    private fun userReasonOf(error: PlaybackException, kind: OnlineFailureKind): String = when (kind) {
        OnlineFailureKind.NOT_LOGGED_IN -> "未登录账号，请先登录后播放"
        OnlineFailureKind.AUTH_INVALID -> "登录凭据已失效，请重新登录账号"
        // 20028 可能是"登录凭据被拒"的包装（/login/token 同时回 20018）。若冷启动刷新
        // 已经确证过凭据被拒，就别再说"稍后自动重试"——那句话会让用户一直等。
        OnlineFailureKind.VERIFICATION_REQUIRED ->
            if (yos.music.player.data.objects.KugouAccountState.credentialsRejected)
                "登录凭据已失效，请重新登录账号"
            else "播放请求需要验证，暂时无法获取播放地址"
        OnlineFailureKind.SIGNATURE_REJECTED -> "播放验证异常，稍后重试"
        OnlineFailureKind.TOKEN_REJECTED -> "播放凭据暂未被接受，稍后重试"
        OnlineFailureKind.TIMEOUT -> "网络超时"
        OnlineFailureKind.NETWORK -> "网络异常"
        OnlineFailureKind.BLOCKED -> generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<KugouRepository.KugouPlayBlockedException>()
            .firstOrNull()?.userReason ?: "暂无可用音源"
        OnlineFailureKind.OTHER -> "播放失败"
    }

    /**
     * 20028 被风控：这里只"举手"，**不**自己弹验证。
     *
     * 说明弹窗与播放页胶囊都由 [yos.music.player.data.objects.PlaybackBlockState] 驱动，
     * 验证动作在 UI 协程里执行——绝不能在 Media3 Loader 线程上等用户拖滑块。
     *
     * 三种验证入口按可信度降级：eventid（可直接换验证码）→ edt（拿它试一试）→ 无入口
     * （只能重新登录/重试）。
     */
    private fun raisePlaybackBlock(error: PlaybackException) {
        val cause = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<yos.music.player.data.repositories.KugouVerificationRequiredException>()
            .firstOrNull() ?: return
        val challenge = when {
            !cause.eventId.isNullOrEmpty() -> yos.music.player.data.objects.PlaybackBlockState.Challenge.EventId
            !cause.edt.isNullOrEmpty() -> yos.music.player.data.objects.PlaybackBlockState.Challenge.EdtFallback
            else -> yos.music.player.data.objects.PlaybackBlockState.Challenge.None
        }
        val item = currentPlayer?.currentMediaItem
        val auto = yos.music.player.data.objects.PlaybackBlockState.raise(
            mediaId = item?.mediaId,
            // 歌名取原始条目：会话条目的 title 已被通知栏歌词改写成当前歌词行
            title = musicPlaying.value?.title,
            challenge = challenge,
            eventId = cause.eventId,
            edt = cause.edt,
            now = android.os.SystemClock.elapsedRealtime()
        )
        YosDiagnostics.log(
            "VERIFY_BLOCK",
            "mediaId" to item?.mediaId,
            "challenge" to when (challenge) {
                yos.music.player.data.objects.PlaybackBlockState.Challenge.EventId -> "eventid"
                yos.music.player.data.objects.PlaybackBlockState.Challenge.EdtFallback -> "edt"
                yos.music.player.data.objects.PlaybackBlockState.Challenge.None -> "none"
            },
            "auto" to auto
        )
        // 冷却中不再弹窗，但用户在后台/锁屏时也要知道为什么没声
        if (auto) Toast.makeText(this, "播放被风控拦截，点开查看处理方式", Toast.LENGTH_SHORT).show()
    }

    /** 跳下一首：非阻塞告知歌名与原因；错误态下光 seek 不触发加载，必须 prepare+play。 */
    private fun skipPastUnplayable(failedItem: MediaItem, reason: String) {
        YosDiagnostics.log("SKIP_TO_NEXT", "attempt" to OnlineSkipState.failureCount())
        // 失败跳歌属于"不是自然播完"：副 player 里备着的可能正是这首坏曲
        CrossfadeExo.abort("error_skip")
        // 歌名取原始条目：会话条目的 title 已被通知栏歌词改写成当前歌词行
        val original = musicPlaying.value?.takeIf { it.mediaId == failedItem.mediaId }
        val title = original?.title?.takeIf { it.isNotEmpty() }
            ?: failedItem.mediaMetadata.title?.toString()?.takeIf { it.isNotEmpty() }
        val toastMsg =
            if (title != null) "《$title》$reason，已跳到下一首" else "$reason，已跳到下一首"
        Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
        forwardingPlayer?.seekToNextMediaItem()
        forwardingPlayer?.prepare()
        forwardingPlayer?.play()
    }

    /**
     * 挂起等退避：不改索引、不改队列（重备由 [OnlineSkipState.attach] 注入的回调执行）。
     * 同时作废"播完再暂停"检查点——重备的 prepare() 会产生一次 REPEAT 过渡，而那个检查点
     * 正是按 AUTO/REPEAT 判"播完了"的，不作废就会把刚自愈回来的歌暂停掉。
     */
    private fun holdForRetry(reason: String) {
        runCatching { YosControllerObject.stopSleepEndWatcher() }
        Toast.makeText(this, "连续无法播放：$reason，稍后自动重试", Toast.LENGTH_SHORT).show()
    }

    /** 未登录时直接提示登录并停住，不走"连续多首无法播放/自动跳过"文案。 */
    private fun stopNotLoggedIn(reason: String) {
        Toast.makeText(this, reason, Toast.LENGTH_SHORT).show()
    }

    /**
     * 彻底停住（没有可跳目标，或退避轮次用尽）。事件名沿用 SKIP_LIMIT：它与"静默停一整晚"
     * 是同一个用户可感知现象，历史报告全部靠它检索，改名等于把检索面抹掉。
     */
    private fun stopAutoSkip(reason: String) {
        YosDiagnostics.log(
            "SKIP_LIMIT",
            "attempt" to OnlineSkipState.failureCount(),
            "round" to OnlineSkipState.retryRounds(),
            "why" to reason
        )
        Toast.makeText(
            this,
            "连续多首无法播放（$reason），已停止自动跳过",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun attachCrossfadeTo(player: ExoPlayer) {
        CrossfadeExo.attach(player, secondaryBuilder = {
            check(!UsbExclusiveController.enabled)
            secondaryPlayerBuilder!!.invoke()
        }, onPromote = ::promoteSecondary)
        if (UsbExclusiveController.enabled) CrossfadeExo.suspend("usb_exclusive")
        else CrossfadeExo.resume("usb_exclusive")
        CrossfadeExo.start()
    }

    /** Switching the output is a playback transaction; ordinary output is never a fallback. */
    @OptIn(UnstableApi::class)
    private fun rebuildForOutput(enabled: Boolean, resumeOverride: Boolean? = null) {
        if (serviceDestroyed) return
        if (switchingOutput) {
            pendingOutputChange = PendingOutputChange(enabled, resumeOverride)
            return
        }
        val old = currentPlayer ?: return
        val items = (0 until old.mediaItemCount).map(old::getMediaItemAt)
        val index = old.currentMediaItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        val position = old.currentPosition.coerceAtLeast(0L)
        val resume = resumeOverride ?: old.playWhenReady
        val repeat = old.repeatMode
        val shuffle = old.shuffleModeEnabled
        val order = playbackShuffleOrder(old.currentTimeline, items.size)
        switchingOutput = true
        var switched = false
        try {
            OnlineSkipState.cancelRearm("output_changed")
            FadeExo.cancelForOutputChange()
            CrossfadeExo.abort("output_changed")
            CrossfadeExo.release(preserveSuspensions = true)
            old.pause()
            playbackListener?.let { forwardingPlayer?.removeListener(it) }
            old.release()
            VocalSeparationController.release()
            LiveSortTransitionController.release()
            UsbExclusiveController.releaseStream("output_changed", releaseToSystem = !enabled)
            abandonUsbFocus()
            val next = primaryPlayerBuilder!!.invoke()
            currentPlayer = next
            val wrapper = makeForwardingPlayer(next)
            forwardingPlayer = wrapper
            playbackListener?.let(wrapper::addListener)
            next.repeatMode = repeat
            next.shuffleModeEnabled = shuffle
            if (items.isNotEmpty()) {
                next.setMediaItems(items, index, position)
                next.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, 0L))
            }
            // Publish a restored queue to controllers; avoid an intermediate empty session.
            mediaSession?.setPlayer(wrapper)
            attachCrossfadeTo(next)
            usbNeedsRebuild = false
            usbPlayRequested = enabled && resume
            YosDiagnostics.attachPlayback(this, next)
            syncUiSnapshot(next)
            setCustomButtons(wrapper)
            if (items.isNotEmpty()) next.prepare()
            switched = true
        } catch (error: Exception) {
            usbPlayRequested = false
            UsbExclusiveController.reportPlaybackError(error.localizedMessage ?: "Output switch failed")
            YosDiagnostics.log("USB_SWITCH_FAILED", "reason" to error.toString())
        } finally {
            switchingOutput = false
        }
        val pendingChange = pendingOutputChange
        if (pendingChange != null) {
            pendingOutputChange = null
            if (pendingChange.enabled == UsbExclusiveController.enabled) {
                rebuildForOutput(pendingChange.enabled, pendingChange.resumeOverride ?: resume)
            }
            return
        }
        if (switched && resume && (currentPlayer?.mediaItemCount ?: 0) > 0) {
            if (enabled) {
                requestUsbPlayback()
            } else {
                val expected = currentPlayer ?: return
                resumeNormalPlaybackWhenUsbRouteReady(
                    expectedPlayer = expected,
                    deadlineMs = android.os.SystemClock.elapsedRealtime() + 350L,
                )
            }
        }
    }

    /**
     * When leaving USB exclusive mode while a USB audio device is still attached, Linux
     * `snd-usb-audio` and Android's `UsbAlsaManager` take ~80-200ms to expose the USB
     * headset route again. Poll briefly (non-blocking) so normal playback resumes directly
     * onto the USB headset instead of leaking to the speaker or mismatched route.
     */
    private fun resumeNormalPlaybackWhenUsbRouteReady(expectedPlayer: ExoPlayer, deadlineMs: Long) {
        if (serviceDestroyed || switchingOutput || UsbExclusiveController.enabled || currentPlayer !== expectedPlayer) return
        val usbAttached = UsbExclusiveController.hasConnectedPlaybackDevice()
        if (!usbAttached || hasAndroidUsbAudioOutputRoute() || android.os.SystemClock.elapsedRealtime() >= deadlineMs) {
            expectedPlayer.fadePlay()
            return
        }
        usbHandler.postDelayed(
            { resumeNormalPlaybackWhenUsbRouteReady(expectedPlayer, deadlineMs) },
            40L,
        )
    }

    private fun hasAndroidUsbAudioOutputRoute(): Boolean {
        val audio = getSystemService(AudioManager::class.java) ?: return false
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { info ->
            info.type == AudioDeviceInfo.TYPE_USB_HEADSET || info.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
    }

    private fun playbackShuffleOrder(timeline: Timeline, count: Int): IntArray {
        if (timeline.windowCount != count || count == 0) return IntArray(count) { it }
        val indices = ArrayList<Int>(count)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && indices.size < count && index !in indices) {
            indices.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        return if (indices.size == count) indices.toIntArray() else IntArray(count) { it }
    }

    private fun requestUsbPlayback() {
        if (!UsbExclusiveController.enabled || !usbPlayRequested || serviceDestroyed || switchingOutput) return
        if (usbNeedsRebuild) {
            rebuildForOutput(enabled = true, resumeOverride = true)
            return
        }
        val player = currentPlayer ?: return
        if (!UsbExclusiveController.beforePlay()) {
            pauseUsbEngine()
            return
        }
        if (!requestUsbFocus()) {
            pauseUsbPlayback("focus_denied", clearIntent = true)
            UsbExclusiveController.reportPlaybackError(getString(R.string.usb_focus_denied))
            Toast.makeText(this, getString(R.string.usb_focus_denied), Toast.LENGTH_SHORT).show()
            return
        }
        UsbExclusiveController.setPlaybackAuthorized(true)
        player.volume = 1f
        player.playbackParameters = PlaybackParameters.DEFAULT
        player.skipSilenceEnabled = false
        player.play()
        if (FadeExo.shouldPrepareBeforePlay(player.playbackState, player.mediaItemCount)) player.prepare()
    }

    private fun pauseUsbPlayback(reason: String, clearIntent: Boolean) {
        UsbExclusiveController.setPlaybackAuthorized(false)
        if (clearIntent) usbPlayRequested = false
        OnlineSkipState.cancelRearm("usb_$reason")
        FadeExo.cancelOnError()
        pauseUsbEngine()
        // Keep the USB session & ExoPlayer alive across normal user pauses/focus losses so
        // resuming is instant and online streams don't reload or jump position. Only release
        // and mark for rebuild on fatal errors, detach, stop, or device/mode changes.
        val isNormalPause = reason in setOf("user_pause", "engine_paused", "focus_lost", "focus_denied")
        if (!isNormalPause && UsbExclusiveController.state.value.status != UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION) {
            UsbExclusiveController.releaseStream(reason)
            usbNeedsRebuild = true
        }
        abandonUsbFocus()
    }

    private fun pauseUsbEngine() {
        UsbExclusiveController.setPlaybackAuthorized(false)
        applyingUsbPause = true
        try { currentPlayer?.pause() } finally { applyingUsbPause = false }
    }

    private fun requestUsbFocus(): Boolean {
        if (usbFocusHeld) return true
        val audio = getSystemService(AudioManager::class.java)
        val request = usbFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setWillPauseWhenDucked(true)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener({ change ->
                if (change != AudioManager.AUDIOFOCUS_GAIN && UsbExclusiveController.enabled) {
                    pauseUsbPlayback("focus_lost", clearIntent = true)
                    Toast.makeText(this, getString(R.string.usb_focus_lost), Toast.LENGTH_SHORT).show()
                }
            }, usbHandler).build().also { usbFocusRequest = it }
        usbFocusHeld = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return usbFocusHeld
    }

    private fun abandonUsbFocus() {
        if (!usbFocusHeld) return
        usbFocusHeld = false
        usbFocusRequest?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
    }

    /**
     * 会话外壳工厂：play/pause 走淡入淡出，isPlaying 用 FadeExo 的目标态平滑系统亮度图标，
     * stop/prepare 挂诊断探针。扶正时对副 player 重建一个同等外壳。
     */
    private fun makeForwardingPlayer(p: ExoPlayer): ForwardingPlayer =
        object : ForwardingPlayer(p) {
            override fun play() {
                if (UsbExclusiveController.enabled) {
                    usbPlayRequested = true
                    requestUsbPlayback()
                    return
                }
                if (FadeExo.shouldPrepareBeforePlay(p.playbackState, p.mediaItemCount)) {
                    // 从 IDLE（冷启动延迟加载或出错停住）主动起播：清掉上一轮失败锁存与退避计数
                    OnlineSkipState.onUserIntent("play_from_idle")
                }
                if (!ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                    val session = ListenTogetherObject.activeSession
                    if (session != null && !session.closed) {
                        if (session.isOwner) {
                            p.fadePlay()
                            session.ownerSetPlaying(true)
                            return
                        } else {
                            val dur = p.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            val targetMs = session.computeGuestResumeTargetMs(maxDurationMs = dur)
                            if (targetMs != null) {
                                ListenTogetherPlayerAdapter.runWithSuppressedRoomNotify {
                                    p.seekTo(targetMs)
                                    p.fadePlay()
                                }
                                session.guestResume(alreadySeekedToMs = targetMs)
                                return
                            }
                            p.fadePlay()
                            session.guestResume()
                            return
                        }
                    }
                }
                p.fadePlay()
            }

            // ——诊断探针（只记录不改行为）——
            // stop()/prepare() 是能把"播到一半、缓冲充足"的播放器直接打成 IDLE 的
            // 仅有两个常规入口（真错误会另有 PLAY_ERROR）。会话外部 controller（通知
            // 栏/语音/车机/耳机）与 app 内音质重建、队列排序最终都落到这里；
            // 归因靠邻近的 SRC/TLMUT 行，缺省即"外源"。排查"无错静默停播"的唯一目击点。
            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (playWhenReady) play() else pause()
            }

            override fun setPlaybackSpeed(speed: Float) {
                if (UsbExclusiveController.enabled) p.setPlaybackSpeed(1f) else super.setPlaybackSpeed(speed)
            }

            override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
                p.playbackParameters = if (UsbExclusiveController.enabled) PlaybackParameters.DEFAULT else playbackParameters
            }

            override fun setVolume(volume: Float) {
                if (UsbExclusiveController.enabled) {
                    // Player/fade gain is not the user's persistent USB attenuation control.
                    p.volume = 1f
                } else super.setVolume(volume)
            }

            override fun stop() {
                if (UsbExclusiveController.enabled) pauseUsbPlayback("user_stop", clearIntent = true)
                YosDiagnostics.log("TLMUT", "op" to "stop", "th" to Thread.currentThread().name)
                super.stop()
            }

            override fun prepare() {
                YosDiagnostics.log("TLMUT", "op" to "prepare", "th" to Thread.currentThread().name)
                super.prepare()
            }

            override fun seekTo(positionMs: Long) {
                if (!ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                    val session = ListenTogetherObject.activeSession
                    if (session != null && !session.closed && !session.isOwner) {
                        return
                    }
                }
                super.seekTo(positionMs)
            }

            override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
                if (!ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                    val session = ListenTogetherObject.activeSession
                    if (session != null && !session.closed && !session.isOwner) {
                        return
                    }
                }
                super.seekTo(mediaItemIndex, positionMs)
            }

            override fun pause() {
                if (UsbExclusiveController.enabled) {
                    pauseUsbPlayback("user_pause", clearIntent = true)
                }
                OnlineSkipState.cancelRearm("user_pause")
                p.fadePause()
                if (!ListenTogetherPlayerAdapter.isRoomNotifySuppressed()) {
                    val session = ListenTogetherObject.activeSession
                    if (session != null && !session.closed) {
                        if (session.isOwner) {
                            session.ownerSetPlaying(false)
                        } else {
                            session.guestPause()
                        }
                    }
                }
            }

            /**
             * 200ms 淡入淡出期间 p.isPlaying() 会先假 false，通知栏/系统亮度图标跟着抖，
             * 所以这里拿 FadeExo 的目标态顶着。
             *
             * 但仅在引擎处于 READY 时允许淡变目标态兜底；进了 IDLE/BUFFERING/ENDED 就必须报 false：
             * 否则界面一直显示"在播"而实际位置冻住，不仅造成 STATE_LIE 假播，还会触发歌词插值时钟
             * 每 250ms 向前外推再被拽回原地抽搐。
             */
            override fun isPlaying(): Boolean =
                if (UsbExclusiveController.enabled) p.isPlaying
                else FadeExo.targetStatus != 0 && p.playbackState == Player.STATE_READY
        }

    /**
     * Crossfade 扶正事务（由 CrossfadeExo 在 ramp 结束时回调，主线程）：
     * 把仍在发声的副 player 就地升为主 player。音频流全程不断——无 seek、无换音源，
     * 换的只是会话绑定/监听器/焦点，接缝在音频层面不存在。
     *
     * 契约：setPlayer（会话重绑）之前的步骤失败要抛出，CrossfadeExo 会回退硬切；
     * 会话重绑之后绝不抛出（不可回退点），收尾步骤各自 runCatching。
     */
    private fun promoteSecondary(secondary: ExoPlayer) {
        val old = currentPlayer ?: throw IllegalStateException("promote without primary")
        val attrs = sessionAudioAttributes ?: throw IllegalStateException("promote without attrs")

        // ① 摘除旧 player 上的应用监听器：接下来焦点交接会让它暂停，不能再触发 UI 事件
        val listener = playbackListener
        if (listener != null) forwardingPlayer?.removeListener(listener)
        // ② 焦点交接：副 player 预取期不抢焦点，此刻以主 player 身份接管
        //    （旧 player 收到焦点丢失而暂停——它已无人监听、音量为 0、即将释放）
        //    第二个参数是 handleAudioFocus，必须跟主 player 建厂时用的同一个设置值：
        //    以前写死 true，导致用户关掉「音频焦点」后只要发生一次自动淡入切歌，
        //    焦点控制就悄悄回来了（设置项在下次重启前形同虚设）。
        check(!UsbExclusiveController.enabled) { "Cannot promote a secondary deck while USB exclusive is enabled" }
        secondary.setAudioAttributes(attrs, SettingsLibrary.AudioAttributes)
        if (!CrossfadeExo.isContinuingSmartRelease()) {
            secondary.volume = AppVolumeController.currentMasterGain()
        }
        // ③ 重建会话外壳并迁移监听器/诊断心跳
        val newForwarding = makeForwardingPlayer(secondary)
        if (listener != null) newForwarding.addListener(listener)
        YosDiagnostics.attachPlayback(this, secondary)
        // ④ 会话重绑：从此刻起 controller/通知栏/UI 全部跟随副 player —— 不可回退点
        val session = mediaSession ?: throw IllegalStateException("promote without session")
        // AutoMix 可能正好遇到旧播放器的曲末暂停。新播放器已经在播放，
        // 绑定时不会再发一次 isPlaying 回调，需先同步会话外壳读取的目标态。
        if (CrossfadeExo.isAutoMixing()) {
            FadeExo.syncFromEngine(secondary.isPlaying, secondary.playbackState)
        }
        session.setPlayer(newForwarding)
        forwardingPlayer = newForwarding
        currentPlayer = secondary
        lyriconProviderController?.attachPlayer(newForwarding)
        runCatching { setCustomButtons(newForwarding) }
        // ④' 人声分离与 LiveSort 智能过渡处理器身份随播放器搬迁（不清引擎状态：正在淡入的
        //     新曲必须保持分离与过渡滤波释放效果，否则接缝处会突变）
        runCatching { VocalSeparationController.promoteSecondaryToPrimary() }
        runCatching {
            yos.music.player.data.objects.VocalSeparationState.syncTrackId(
                secondary.currentMediaItem?.mediaId
            )
        }
        runCatching { LiveSortTransitionController.promoteSecondaryToPrimary() }
        // ⑤ 收尾：释放旧 player；补发换曲事件（副 player 本来就在播，不会再有 transition/tracks
        //    通知，歌词/最近播放/音质探测/封面预载必须手动补跑，且顺序与自然换曲一致）
        runCatching { old.release() }
        runCatching { syncUiSnapshot(secondary) }
        runCatching {
            handleTrackSwitched(secondary.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            handleTracksChanged(secondary, secondary.currentTracks)
        }
        YosDiagnostics.log("XFADE_SERVICE_PROMOTE", "idx" to secondary.currentMediaItemIndex)
    }

    /** 扶正后用新 player 的状态快照刷新 UI 全局态，防止迁移窗口内丢增量事件。 */
    private fun syncUiSnapshot(p: ExoPlayer) {
        MediaViewModelObject.playbackState.intValue = p.playbackState
        MediaViewModelObject.isPlaying.value = p.isPlaying
        MediaViewModelObject.repeatMode.intValue = p.repeatMode
        MediaViewModelObject.shuffleModeEnabled.value = p.shuffleModeEnabled
        // 扶正窗口内监听器刚迁移，onIsPlayingChanged 可能不补发，这里显式补一次在线态推送
        pushListeningOnline(p.isPlaying && p.playbackState != Player.STATE_IDLE, p.currentMediaItem?.mediaId)
    }

    /**
     * 听歌时长上报复用：把「正在播在线歌」推给 [ListeningGradeTracker]（对齐 md3Music
     * PlayerProvider 推送）。这是 tracker 的唯一在线态来源——刻意不在心跳线程直读
     * Compose 快照态。仅当 isPlaying 且当前条目是 kugou-online-<hash> 才算在线。
     */
    private fun pushListeningOnline(isPlaying: Boolean, mediaId: String?) {
        // isOnlineMedia 是 object MediaController 的私有成员，服务类内按既有写法内联同判定
        ListeningGradeTracker.setListeningOnline(isPlaying && mediaId?.startsWith("kugou-online-") == true)
    }

    /**
     * 换曲处理（onMediaItemTransition 的主体）：歌词重置、当前曲状态、最近播放、
     * 封面预载、在线档位探测。扶正时手动补调，与自然换曲走同一份代码。
     */
    private fun handleTrackSwitched(mediaItem: MediaItem?, transitionReason: Int) {
        yos.music.player.code.MediaController.syncShuffleHistory(mediaControl, mediaItem?.mediaId)
        YosDiagnostics.log(
            "TRANSITION",
            "mediaId" to mediaItem?.mediaId,
            "idx" to currentPlayer?.currentMediaItemIndex,
            "q" to currentPlayer?.mediaItemCount,
            "state" to currentPlayer?.let { YosDiagnostics.stateLabel(it.playbackState) },
            "shuffle" to currentPlayer?.shuffleModeEnabled,
            "repeat" to currentPlayer?.repeatMode,
            // 直记 media3 原值：本版本的 reason 常量集与旧 ExoPlayer 不一致（没有
            // UNKNOWN/MANUAL），拿记忆里的表去翻译会把 auto/repeat 说成别的
            "reason" to transitionReason
        )
        currentPlayer?.let { player ->
            yos.music.player.code.MediaController.currentRawIndex.intValue = player.currentMediaItemIndex
            yos.music.player.code.MediaController.queueOrderVersion.intValue++
        }
        // FM 队列边播边补：换曲接近队尾即拉新批追加进**活动队列**——普通播放页
        // 听 FM 也能无限续（不再"播完 prepare 时的 20 首就停"）。是否补、补多少
        // 由 PersonalFmObject 内部判（剩余 < 阈值才拉，自带节流守卫）。
        if (yos.music.player.code.MediaController.isFmQueue.value) {
            currentPlayer?.let { player ->
                val idx = player.currentMediaItemIndex
                CoroutineScope(Dispatchers.IO).launch {
                    PersonalFmObject.ensureQueueAhead(idx)
                }
            }
        } else if (QueueAutoplayController.enabled.value) {
            currentPlayer?.let { player ->
                val order = player.playbackOrderIndices()
                val curPos = order.indexOf(player.currentMediaItemIndex)
                val remaining = if (curPos >= 0) (order.size - 1 - curPos).coerceAtLeast(0) else 0
                val track = mediaItem?.mediaId?.let { id ->
                    yos.music.player.code.MediaController.playingMusicList.value?.firstOrNull { it.mediaId == id }
                } ?: yos.music.player.code.MediaController.musicPlaying.value
                QueueAutoplayController.onTrackPositionChanged(remaining, track)
            }
        }
        // 换曲瞬间清掉上一首的实测规格：这两个值是全局态且只在 handleTracksChanged 里
        // 更新，不清就会在切歌窗口里拿旧曲的码率/采样率给新曲判档（闪一下别的值）。
        MediaViewModelObject.bitrate.intValue = 0
        MediaViewModelObject.samplingRate.intValue = 0
        // 通知栏歌词：新歌的歌词还没加载，先丢弃上一首的当前行，不让它被推到通知栏；
        // 这里只清状态不写会话——此刻 musicPlaying 还停在上一首，写回会张冠李戴。
        yos.music.player.code.MediaController.resetSessionLyricTracking()
        if (mediaItem == null) {
            yos.music.player.data.objects.DynamicCoverState.onTrackChanged(null)
        }
        mediaItem?.let { item ->
            // 发布条目不携带自有 extras（见 MusicLibrary.toMediaItem）：当前曲的完整
            // YosMediaItem（时长/日期等）按 mediaId 从队列快照取，快照缺失再查库，
            // 最后才退回重建值——重建值可能带着车载蓝牙歌词写进条目的临时标题。
            val yosItem = yos.music.player.code.MediaController.playingMusicList.value
                ?.firstOrNull { it.mediaId == item.mediaId }
                ?: MusicLibrary.songs.firstOrNull { it.mediaId == item.mediaId }
                ?: item.toYosMediaItem()
            yos.music.player.code.MediaController.onCase(yosItem)
            MusicLibrary.recordRecentlyPlayed(yosItem)
            // 缓存元数据索引：切歌时记下 hash→歌名/歌手/封面，供设置页「按歌曲清理缓存」显示歌名。
            // 与 recordRecentlyPlayed 同点位（同为一次 MMKV 写入），独立于「播放历史」开关。
            yos.music.player.data.objects.CacheSongIndex.record(yosItem)
            // 高潮片段：进度条标记的数据源。与 CacheSongIndex.record 同点位——命中磁盘
            // 缓存时只是一次 MMKV 读，未命中才起后台请求；本地曲直接清空不发请求。
            yos.music.player.data.objects.SongClimaxState.onTrackChanged(yosItem.mediaId)
            // 专辑动态封面：探测/读取本地缓存与 /album/dycover；本地曲与关闭开关时立即清空。
            yos.music.player.data.objects.DynamicCoverState.onTrackChanged(yosItem.mediaId)
            // 换曲即刷新在线态镜像：isPlaying 由播放器真正态取（onIsPlayingChanged 也会推）
            pushListeningOnline(
                currentPlayer?.isPlaying ?: MediaViewModelObject.isPlaying.value,
                item.mediaId
            )
            // CSCC 真实播放事件（对齐 md3Music _handleListenReportSongChange）：
            // 切歌边沿先结账上一首 end，再开新段 start。仅在线歌且有 mxid 才走。
            val csccHash = item.mediaId?.removePrefix("kugou-online-")
            val csccMxid = csccHash?.let { KugouRepository.songIdentityFor(it)?.mixsongId } ?: 0L
            if (item.mediaId?.startsWith("kugou-online-") == true && csccMxid > 0) {
                ListenReportService.onSongStarted(
                    songId = item.mediaId,
                    mixsongid = csccMxid.toString(),
                    playing = currentPlayer?.isPlaying ?: MediaViewModelObject.isPlaying.value
                )
            } else {
                // 非在线歌/无 mxid：结束上一段（切到本地歌也要结账）
                ListenReportService.onSongEnded(yos.music.player.code.utils.player.PlaybackEndReason.SWITCHED)
            }

            // 播放历史上报（对照 md3Music _maybeUploadPlayHistory）：在线歌开播即报一次，
            // mxid 取解析时登记的身份表（songIdentityFor），查不到就记一条可落盘告警
            // （release 也保留，用于定位是哪条入队路径漏登记）；best-effort，不影响播放。
            // 受「上传听歌时长」开关统一管。
            val switchedMediaId = item.mediaId
            val uploadUserid = KugouApiService.userid
            val uploadKey = "$uploadUserid|$switchedMediaId"
            if (switchedMediaId?.startsWith("kugou-online-") == true &&
                !playHistoryUploaded.contains(uploadKey) &&
                SettingsLibrary.UploadListeningDuration &&
                KugouApiService.isLoggedIn()
            ) {
                playHistoryUploaded.add(uploadKey)
                CoroutineScope(Dispatchers.IO).launch {
                    val hash = switchedMediaId.removePrefix("kugou-online-")
                    val mxid = KugouRepository.songIdentityFor(hash)?.mixsongId ?: 0L
                    if (mxid <= 0) {
                        YosDiagnostics.log("PLAYHIST_SKIP", "reason" to "no_mxid", "hash" to hash)
                        Log.d("PLAYHIST_UPLOAD", "skip: no mxid for $hash")
                        return@launch
                    }
                    KugouApiService.getInstance()
                        .uploadPlayHistory(mxid, ot = System.currentTimeMillis() / 1000L)
                        .fold(
                            onSuccess = { json ->
                                YosDiagnostics.log(
                                    "PLAYHIST_UPLOAD",
                                    "mxid" to mxid,
                                    "hash" to hash,
                                    "status" to json.optInt("status"),
                                    "err" to json.optInt("error_code")
                                )
                                Log.d(
                                    "PLAYHIST_UPLOAD",
                                    "mxid=$mxid status=${json.optInt("status")} error_code=${json.optInt("error_code")}"
                                )
                            },
                            onFailure = { e ->
                                YosDiagnostics.log(
                                    "PLAYHIST_UPLOAD",
                                    "mxid" to mxid,
                                    "hash" to hash,
                                    "ok" to false,
                                    "why" to (e.message ?: e.toString())
                                )
                                Log.w("PLAYHIST_UPLOAD", "mxid=$mxid failed: ${e.message}")
                            }
                        )
                }
            }
        }
        currentPlayer?.let {
            yos.music.player.code.MediaController.preloadNextCover(it, applicationContext)
            // 下一首歌词预取：切歌后直接打开歌词页也有字（不写 UI 状态，只填缓存）
            yos.music.player.code.MediaController.prefetchNextLyric(it)

            val smartEnabled = SettingsLibrary.CrossfadeEnabled && SettingsLibrary.isSmartCrossfade()
            val curDuration = it.duration.takeIf { d -> d > 0L } ?: 0L
            LiveSortTransitionController.bindTrack(
                LiveSortTransitionController.PLAYER_PRIMARY,
                mediaItem?.mediaId,
                curDuration,
                smartEnabled,
            )
            if (smartEnabled) {
                LiveSortAudioAnalyzer.ensureAnalyzedAsync(applicationContext, mediaItem)
                if (it.hasNextMediaItem()) {
                    val nextIdx = it.getNextMediaItemIndex()
                    if (nextIdx != C.INDEX_UNSET && nextIdx != it.currentMediaItemIndex) {
                        LiveSortAudioAnalyzer.ensureAnalyzedAsync(
                            applicationContext,
                            it.getMediaItemAt(nextIdx),
                        )
                    }
                }
            }
        }

        // 播放即探测：换曲后立刻把这首歌的档位阶梯问一轮（单调阶梯，通常一个
        // 请求就定完），结论写进能力表。用户打开面板时就能看到哪些档拿不到，
        // 而不是逐档点下去试探。本地文件无档位概念，跳过。
        mediaItem?.localConfiguration?.uri
            ?.takeIf { it.scheme == KugouRepository.PLACEHOLDER_SCHEME }
            ?.lastPathSegment?.let { probeHash ->
                CoroutineScope(Dispatchers.IO).launch {
                    KugouRepository.probeAllQualities(probeHash)
                }
            }
    }

    /** 轨道处理（onTracksChanged 的主体）：歌词加载 + 实测规格 + 在线档位交叉校验。 */
    private fun handleTracksChanged(p: Player, tracks: Tracks) {
        runCatching {
            if (tracks.isEmpty) return

            val mediaId = p.currentMediaItem?.mediaId
            val path = p.currentMediaItem?.uri

            val thisPath = path?.path

            println("质量分析 内置实现获取")
            var samplingRate = 0
            var bitrate = 0
            var haveJOC = false

            for (i in tracks.groups) {
                for (j in 0 until i.length) {
                    if (!i.isTrackSelected(j)) continue
                    val trackFormat = i.getTrackFormat(j)
                    samplingRate = trackFormat.sampleRate
                    bitrate = trackFormat.bitrate / 1000
                    haveJOC =
                        trackFormat.sampleMimeType?.contains("-joc", ignoreCase = true)
                            ?: false
                    break
                }
            }

            yos.music.player.code.equalizer.EqualizerRuntime.updateSampleRate(samplingRate)

            if (!mediaId.orEmpty().startsWith("kugou-online-")) {
                // 同一首已经装载完成就不再重来：播放器会对同一曲多次派发 onTracksChanged
                // （缓冲/换音轨都会），无条件清空会闪一次「歌词未就绪」再重新读盘。
                val alreadyLoaded = mediaId != null &&
                    MediaViewModelObject.lyricMediaId.value == mediaId &&
                    MediaViewModelObject.lrcEntries.value.isNotEmpty()
                // 外挂歌词按 .ttml > .lrc 优先解析，缓存键同时纳入音频与外挂文件 mtime，
                // 避免后续同目录补放 .ttml/.lrc 时命中旧缓存。
                val sidecarFile = thisPath?.let { AudioMetadataUtils.findSidecarLyricFile(it) }
                val localKey = thisPath?.let { fp ->
                    val mtime = runCatching { java.io.File(fp).lastModified() }.getOrDefault(0L)
                    val sidecarPart = sidecarFile?.let { f ->
                        val sidecarMtime = runCatching { f.lastModified() }.getOrDefault(0L)
                        "${f.path}@$sidecarMtime"
                    } ?: "embedded"
                    "$fp@$mtime|$sidecarPart"
                }
                val cachedLocal = if (alreadyLoaded) null else localKey?.let { LocalLyricCache.get(it) }
                if (alreadyLoaded) {
                    // 数据在手，只需补一次预热（可能上次进程没热过）
                    LyricRenderWarmup.onLyricsPublished(
                        context = yos.music.player.code.MediaController.appContext,
                        mediaIdKey = mediaId.orEmpty(),
                        entries = MediaViewModelObject.lrcEntries.value,
                        otherSideForLines = MediaViewModelObject.otherSideForLines.toList(),
                        reason = "local_already",
                        syncedLyrics = MediaViewModelObject.syncedLyrics.value,
                    )
                } else if (cachedLocal != null) {
                    MediaViewModelObject.lrcEntries.value = cachedLocal.entries
                    MediaViewModelObject.otherSideForLines.clear()
                    MediaViewModelObject.otherSideForLines.addAll(cachedLocal.otherSideForLines)
                    MediaViewModelObject.syncedLyrics.value = cachedLocal.syncedLyrics
                    MediaViewModelObject.lyricMediaId.value = mediaId
                    MediaViewModelObject.lyricLoading.value = false
                    YosControllerObject.publishSuperIslandLyric(mediaId, cachedLocal.entries)
                    LyricRenderWarmup.onLyricsPublished(
                        context = yos.music.player.code.MediaController.appContext,
                        mediaIdKey = mediaId.orEmpty(),
                        entries = cachedLocal.entries,
                        otherSideForLines = cachedLocal.otherSideForLines,
                        reason = "local_memory",
                        syncedLyrics = cachedLocal.syncedLyrics,
                    )
                } else {
                    // 本地歌词优先级：同名 .ttml > 同名 .lrc > 音频内嵌歌词（M4A ©lyr / MP3 USLT / FLAC，含内嵌 TTML 自动嗅探）。
                    // TagLib 与 XML 解析是磁盘/CPU 工作，放 IO 线程；发布前回主线程校验 mediaId 防串歌。
                    val durationMs = p.duration.takeIf { it > 0 } ?: 0L
                    MediaViewModelObject.lrcEntries.value = emptyList()
                    MediaViewModelObject.otherSideForLines.clear()
                    MediaViewModelObject.syncedLyrics.value = null
                    MediaViewModelObject.lyricLoading.value = true
                    CoroutineScope(Dispatchers.IO).launch {
                        val rawContent = runCatching {
                            val fromSidecar = sidecarFile?.let { file ->
                                println("读取本地歌词：${file.path}")
                                AudioMetadataUtils.loadLrcFile(this@YosPlaybackService, file.path)
                            }
                            fromSidecar?.takeIf { it.isNotBlank() } ?: run {
                                if (thisPath != null) println("未找到同名 .ttml/.lrc，尝试读取内嵌歌词")
                                thisPath?.let { AudioMetadataUtils.loadEmbeddedLyric(it) }
                            }
                        }.getOrNull().orEmpty()

                        // player.duration 在部分轨道上仍是 UNSET，用 TagLib 读文件时长兜底
                        val totalDurationMs = if (durationMs > 0) durationMs
                        else thisPath?.let { AudioMetadataUtils.getAudioLengthMs(it) } ?: 0L

                        val payload = YosControllerObject.parseLocalLyrics(rawContent, totalDurationMs)
                        localKey?.let { LocalLyricCache.put(it, payload) }

                        withContext(Dispatchers.Main) {
                            if (p.currentMediaItem?.mediaId == mediaId) {
                                MediaViewModelObject.lrcEntries.value = payload.entries
                                MediaViewModelObject.otherSideForLines.clear()
                                MediaViewModelObject.otherSideForLines.addAll(payload.otherSideForLines)
                                MediaViewModelObject.syncedLyrics.value = payload.syncedLyrics
                                MediaViewModelObject.lyricMediaId.value = mediaId
                                MediaViewModelObject.lyricLoading.value = false
                                YosControllerObject.publishSuperIslandLyric(mediaId, payload.entries)
                                LyricRenderWarmup.onLyricsPublished(
                                    context = yos.music.player.code.MediaController.appContext,
                                    mediaIdKey = mediaId.orEmpty(),
                                    entries = payload.entries,
                                    otherSideForLines = payload.otherSideForLines,
                                    reason = "local_disk",
                                    syncedLyrics = payload.syncedLyrics,
                                )
                            }
                        }
                    }
                }
            }

            if (thisPath != null && !mediaId.orEmpty().startsWith("kugou-online-")) {
                // MediaViewModelObject.isDolby.value = thisPath.endsWith(".m4a")
                // 改为 JOC 判断

                if (samplingRate == 0 || bitrate == 0) {
                    val audioInfo = AudioMetadataUtils.getQualityInfos(thisPath)
                    if (samplingRate == 0) {
                        samplingRate = audioInfo.second
                    } else {
                        bitrate = audioInfo.first
                    }
                }
            }

            MediaViewModelObject.isDolby.value = haveJOC
            MediaViewModelObject.samplingRate.intValue = samplingRate
            MediaViewModelObject.bitrate.intValue = bitrate

            // 在线曲：把解码器观测档作为交叉校验证据记入事实表（只计指标、
            // 不推翻服务端回写值——在线流 bitrate 常为 -1，拿它推翻声明会造大面
            // 积假"未知"）。本地文件不受音质概念影响，不记事实。
            if (mediaId?.startsWith("kugou-online-") == true) {
                KugouRepository.recordObservedTier(
                    mediaId.removePrefix("kugou-online-"),
                    KugouQuality.tierFromSpec(bitrate, samplingRate)
                )
            }

            println("质量分析 采样率：${MediaViewModelObject.samplingRate.intValue}，比特率：${MediaViewModelObject.bitrate.intValue}")
        }
    }

    override fun onDestroy() {
        serviceDestroyed = true
        usbPlayRequested = false
        usbHandler.removeCallbacksAndMessages(null)
        UsbExclusiveController.detachHost()
        abandonUsbFocus()
        primaryPlayerBuilder = null
        secondaryPlayerBuilder = null
        YosDiagnostics.log("SVC_DESTROY")
        YosDiagnostics.attachPlayback(this, null)
        gradeHeartbeatJob?.cancel()
        gradeHeartbeatJob = null
        vocalSepAvailabilityJob?.cancel()
        vocalSepAvailabilityJob = null
        // 通知栏按钮的观察与收藏协程同样随服务结束：不取消的话服务重建后会叠加第二个
        // 观察者，同一份状态变化触发两轮 setCustomLayout（通知栏闪烁）
        notificationButtonsJob?.cancel()
        notificationButtonsJob = null
        widgetObserverJob?.cancel()
        widgetObserverJob = null
        yos.music.player.widget.SonifyWidgetState.hasPlayedInSession = false
        yos.music.player.widget.SonifyWidgetUpdater.updateAllWidgetsAsync(
            applicationContext,
            forceEmpty = true,
        )
        notificationFavoriteScope?.cancel()
        notificationFavoriteScope = null
        // 人声分离与智能过渡：处理器与引擎随 player 一起释放，这里只清注册表
        runCatching { VocalSeparationController.release() }
        runCatching { LiveSortTransitionController.release() }
        runCatching { yos.music.player.data.objects.VocalSeparationState.updateAvailability(false) }
        // 先拆跳歌退避：它往主线程 Handler 上挂了重备任务，回调里要碰 player，
        // 放在 session 释放之后执行就会打到已 release 的播放器
        OnlineSkipState.detach()
        // 先退过渡：它持有副 player（独立于会话），放在 session 释放前后都会漏，显式收尾
        CrossfadeExo.release()
        AppVolumeController.detachAudioPlayerProvider()
        lyriconProviderController?.destroy()
        lyriconProviderController = null
        mediaSession?.run {
            // player 是会话外壳（ForwardingPlayer），release 透传到当前真 player——
            // 无论是否发生过扶正，释放的都是音频真相那一侧
            player.release()
            release()
            mediaSession = null
        }
        currentPlayer = null
        forwardingPlayer = null
        playbackListener = null
        super.onDestroy()
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession? = mediaSession
}

