package yos.music.player

import android.app.Application
import android.content.ComponentName
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import com.funny.data_saver.core.DataSaverConverter.registerTypeConverters
import com.google.common.util.concurrent.MoreExecutors
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.code.MediaController.mediaControl
import yos.music.player.code.MediaController.playingMusicList
import yos.music.player.code.YosPlaybackService
import yos.music.player.data.libraries.Folder
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.PlayList
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.YosStringWrapper
import yos.music.player.data.repositories.KugouRepository.withPlayableUri
import yos.music.player.data.objects.CacheSongIndex
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.widget.SonifyWidgetUpdater
import kotlin.system.exitProcess

class YosBasicApplication : Application(), ImageLoaderFactory {

    private var lastUiNightMode: Int = Configuration.UI_MODE_NIGHT_UNDEFINED
    private val appIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 全局 Coil ImageLoader：默认单例的内存缓存只占堆 25%，
     * 在资料库专辑网格 + 专辑详情 RAW 原图浏览后，主页封面会被逐出，
     * 回主页时触发批量磁盘解码 + crossfade 重放（表现为明显迟钝）。
     * 提升到 35% 增加 Home 封面在重度浏览后的存活率。
     *
     * respectCacheHeaders(false)：封面 URL 即内容标识（内容不变），而酷狗 CDN 返回的
     * 响应头（Date 远早于 max-age + Age 巨大）会把磁盘缓存判成永久过期，导致每次进
     * 歌单详情页都重新联网下载同一张封面（journal 实证每次 READ→DIRTY→CLEAN 51KB）。
     * 关闭后磁盘缓存永久有效，仅受 LRU 容量约束。
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.35)
                    .build()
            }
            // 磁盘缓存显式落 filesDir（系统"清除缓存"/存储紧张不会清），容量默认 512MB（用户可调）。
            // 未显式配置时 Coil 用 cacheDir/image_cache（2% 存储、钳制 ≤250MB），会被系统回收。
            // DiskCache.maxSize 是只读 val，只能在此建缓存时定 → 改动于下次启动生效。
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(java.io.File(filesDir, "image_cache"))
                    .maxSizeBytes(yos.music.player.data.objects.AppStorage.imageDiskCacheMaxBytes())
                    .build()
            }
            .respectCacheHeaders(false)
            .build()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            yos.music.player.data.libraries.EqualizerSettingsStore.flush()
        }
    }

    override fun onCreate() {
        // 诊断通道最先起：下面任何一步（MMKV、native server、状态预热）崩了都要留下痕迹，
        // 而 release 下 println/Log 已被 R8 剥光，YosDiagnostics 是唯一会落盘的应用侧证据。
        yos.music.player.code.utils.others.YosDiagnostics.init(this)
        yos.music.player.code.usb.UsbExclusiveController.init(this)
        Log.d("POC_TEST", "YosBasicApplication.onCreate called")

        // Native .so 预热移至 IO 线程，避免冷启动主线程同步 dlopen 阻塞首帧。
        appIoScope.launch {
            runCatching { yos.music.player.native.KugouNativeBridge }
        }

        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            e.printStackTrace()
            yos.music.player.code.utils.others.YosDiagnostics.crash(e.stackTraceToString())
            CrashActivity.startActivity(this, e.stackTraceToString())
            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(1)
        }

        // 初始化 MMKV
        MMKV.initialize(this)
        // Load before any UI edit or renderer can publish a newer configuration.
        yos.music.player.data.libraries.EqualizerSettingsStore.preload()
        // MMKV 就绪后才能安全读设置（YosDataSaver 构造即取 MMKV 实例），把诊断开关取进内存
        yos.music.player.code.utils.others.YosDiagnostics.syncEnabledFromSettings()

        // 冷启动登录态恢复：紧跟 MMKV 初始化，只读 kugou_auth，
        // 与 Rust Server 启动是两件独立的事——server 仍由 KugouApiService.ensureServer()
        // 在真正调用酷狗 API 时按需启动。此处保证任何页面组合前 isLoggedIn() 即可用。
        yos.music.player.native.KugouApiService.ensureAuthRestored()
        // 原生 server 的 dataDir 必须是本应用真实的 filesDir：Rust 侧用它持久化
        // device_info.json（dfid/mid/guid/uuid）。历史上这里没注入、且 KugouApiService
        // 内写死了旧包名 yos.music.player.oss → 该目录不可写 → 设备身份每次进程重启
        // 都重新生成 → 酷狗风控返回 errcode:20028"本次请求需要验证"（在线曲目全解析失败）。
        yos.music.player.native.KugouApiService.appFilesDir = filesDir.absolutePath

        // 预热全局 Compose 状态 object：object 内的 mutableStateOf 若首次初始化发生在
        // 某次重组（如开屏 AnimatedContent 过渡）内部，该重组被放弃时 snapshot 未 apply，
        // 后续重组读取会抛 "Reading a state that was created after the snapshot was
        // taken"。在此（主线程、任何组合之前）触碰一次，强制初始化落在全局快照上下文。
        runCatching {
            yos.music.player.data.objects.KugouAccountState.isLoggedIn
            yos.music.player.data.repositories.KugouRepository.favoriteHashes.value
            yos.music.player.data.objects.SearchObject.status.value
            yos.music.player.data.objects.DiscoveryObject.status.value
            yos.music.player.data.objects.KugouVipState.isSignedToday()
            yos.music.player.data.repositories.KugouVipRepository.AutoReceiveVip
            // 音质链路的全局状态与网络监听同样在主线程、任何组合之前预热：
            // 徽标与菜单要在首帧就能读到真实网络形态，而不是等第一次解析才知道
            yos.music.player.data.repositories.PerSongQualityIntent.version.intValue
            yos.music.player.data.repositories.NetworkObserver.version.intValue
            yos.music.player.data.repositories.KugouRepository.actualQualityVersion.intValue
            // 音质面板第五个订阅源（能力表版本）：播放即探测在 IO 线程首次触碰它就会把
            // mutableIntStateOf 创建在"未应用的快照"里，主线程随后重组读取即抛
            // "Reading a state that was created after the snapshot was taken"（真机冷启动必崩）。
            yos.music.player.data.repositories.SongQualityCapabilityStore.version.intValue
            // 本曲覆盖表现在跨重启保留了：在主线程把它读进内存，避免首帧组合时才去碰磁盘
            yos.music.player.data.repositories.PerSongQualityIntent.preload()
            // 解析地址缓存同样跨重启保留：30 分钟内重启可免去第一首的 /song/url 解析
            yos.music.player.data.repositories.KugouRepository.preloadUrlCache()
            yos.music.player.data.objects.ArtistPresentationCache.preload()
            // 资料库在线数据对象同样在主线程提前建好 State，避免 IO 预热线程先触碰
            // mutableStateOf 导致主线程首帧抛 "Reading a state that was created after the snapshot was taken"。
            yos.music.player.data.objects.FollowedArtistsObject.artists.value
            yos.music.player.data.objects.CollectedAlbumsObject.albums.value
            yos.music.player.data.objects.CollectedPlaylistsObject.entries.value
            yos.music.player.data.objects.UserPlaylistsObject.playlists.value
            // 缓存上限设置项（Int，不依赖类型转换器）：主线程先建好，避免播放线程首次读它时
            // 把 DataSaver 状态创建到非全局快照里，主线程（设置页）再读即崩。
            yos.music.player.data.libraries.SettingsLibrary.AudioCacheCapMb
            yos.music.player.data.libraries.SettingsLibrary.ImageCacheCapMb
            yos.music.player.data.libraries.SettingsLibrary.AutoPlayOnColdStart
            yos.music.player.data.libraries.SettingsLibrary.AutoPlayOnBluetoothConnect
            yos.music.player.data.libraries.SettingsLibrary.ShowLocalLibrary
            yos.music.player.data.libraries.SettingsLibrary.LibraryDisplayModeKey
            yos.music.player.data.libraries.SettingsLibrary.DefaultLibraryTabKey
            // 底栏与启动默认页：主线程先建好状态，避免冷启动首帧组合才读磁盘
            yos.music.player.data.libraries.BottomBarLayoutStore.tabs.value
            yos.music.player.data.libraries.BottomBarLayoutStore.launchTabKey.value
            // 主页板块布局：MMKV+Gson 落盘，主线程先建好状态，避免首帧组合才读磁盘
            yos.music.player.data.libraries.HomeLayoutStore.sections.value
            // 资料库板块布局：MMKV+Gson 落盘，主线程先建好状态，避免首帧组合才读磁盘
            yos.music.player.data.libraries.LibraryLayoutStore.sections.value
            yos.music.player.data.libraries.LibraryLayoutStore.heroCards.value
            yos.music.player.data.libraries.LocalLibraryLayoutStore.sections.value
            yos.music.player.data.libraries.LocalLibraryLayoutStore.heroCards.value
            yos.music.player.data.libraries.LocalLibraryLayoutStore.syncWithOnline.value
        }
        // 桌面图标：按设置校正各图标启动入口的启用状态
        yos.music.player.code.utils.others.LauncherIconManager.sync(this)
        // 主页发现流启动即预加载：不等主页组合就并行拉五个板块，骨架屏因此只闪很短一下。
        // **不加延迟**——加了就晚于主页首次组合里的 ensureFresh，预加载失去意义
        // （单飞去重后，谁先发谁生效）。请求本身在 IO 线程（KugouRepository 内部
        // withContext(IO)），与下面 registerDevice 同批发出，不占主线程。
        //
        // 刻意不做磁盘快照：每次启动都从空态开始，让骨架如实反映"这次真的在联网"。
        // 拿上次的内容顶上来会让用户误以为数据是新的，还得手动刷新才知道有没有更新。
        appIoScope.launch {
            if (!yos.music.player.native.KugouApiService.hasPersistedDeviceIdentity()) {
                runCatching { yos.music.player.native.KugouApiService.getInstance().registerDevice() }
            }
            runCatching { yos.music.player.data.objects.DiscoveryObject.ensureFresh() }
        }

        // 主页「私人电台」板块的启动预热。
        // 之前 FM 只在主页首次组合时才发请求（Discovery.kt 的 LaunchedEffect），
        // 而其余五个板块都在这里预热。FM 的请求是串行游标链（每批 ~5 首），
        // 等到 setContent 之后再起步，主页浮现到该板块时必然还在挂骨架。
        // 与 DiscoveryObject 并列启动，把这段串行 IO 挪到首帧之前。
        appIoScope.launch {
            runCatching { yos.music.player.data.objects.PersonalFmObject.ensureLoaded() }
        }

        // 资料库在线数据启动预热：歌单、关注歌手、收藏专辑、收藏歌单在首帧前就加载持久化快照并按 TTL 同步，
        // 避免切到资料库（或本地 ↔ 在线切换）时才现拉导致卡顿或空白；仅本地资料库模式下跳过。
        val preloadOnlineLibrary = runCatching {
            yos.music.player.data.libraries.SettingsLibrary.libraryDisplayMode.showsOnline
        }.getOrDefault(true)
        if (preloadOnlineLibrary) {
            appIoScope.launch {
                if (yos.music.player.native.KugouApiService.isLoggedIn()) {
                    runCatching { yos.music.player.data.objects.UserPlaylistsObject.ensureLoaded() }
                    runCatching { yos.music.player.data.objects.FollowedArtistsObject.ensureLoaded() }
                    runCatching { yos.music.player.data.objects.CollectedAlbumsObject.ensureLoaded() }
                    runCatching { yos.music.player.data.objects.CollectedPlaylistsObject.ensureLoaded() }
                }
            }
        }

        // 音频字节缓存上限：主线程读设置一次存进 OnlineAudioCache 的普通字段，缓存层后续
        // 构造时不再读 DataSaver（否则播放线程首次读设置会把状态建到非全局快照里）。
        runCatching {
            yos.music.player.code.OnlineAudioCache.applyCapMb(
                yos.music.player.data.libraries.SettingsLibrary.AudioCacheCapMb
            )
        }

        // 图片磁盘缓存旧位置在 cacheDir/image_cache，搬到 filesDir 后移至 IO 线程一次性清理。
        appIoScope.launch {
            runCatching {
                val legacyCache = java.io.File(cacheDir, "image_cache")
                if (legacyCache.exists()) legacyCache.deleteRecursively()
            }
        }

        // 音质切换要读偏好与网络形态：主进程侧提前注入应用级 Context（服务侧也会注入一次）
        yos.music.player.code.MediaController.appContext = applicationContext
        yos.music.player.data.repositories.NetworkObserver.init(this)
        yos.music.player.data.objects.DynamicCoverState.init(this)
        yos.music.player.code.BluetoothAutoPlayMonitor.init(this)
        yos.music.player.data.repositories.QualityTrace.strict =
            (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

        // 酷狗 VIP 自动签到（对齐 md3Music autoReceiveVipIfNeeded）：
        // 登录态 + 开关开启 + 本地今天未签才会发请求（本地已签则完全不拉起 Rust server）。
        // 延迟 5s 错开冷启动渲染高峰；请求体在 KugouVipRepository，20028 不做二次验证（与参考实现一致）。
        appIoScope.launch {
            runCatching { delay(5000) }
            runCatching { yos.music.player.data.repositories.KugouVipRepository.autoSignInIfNeeded() }
        }

        // 会员凭据补齐：登录响应可能不带 vip_token（付费歌因此被上游按 priv_status=0 拒绝），
        // 这里在冷启动后补一次刷新（对齐 md3Music refreshLogin）。仅"已登录且当前没有会员凭据"
        // 时才发请求，不会给每次冷启动都加一次上游调用；失败静默（登录态不受影响）。
        //
        // 注意：这条刷新的返回值**不能**用来提示"登录失效"。本移植版的 /login/token 缺 t1
        // cookie，对任何账号都回 20018；曾据此弹过"凭据已失效"，真机上正常账号被连续误报两天。
        appIoScope.launch {
            runCatching { delay(3000) }
            runCatching { yos.music.player.native.KugouApiService.refreshLoginIfMissingVip() }
        }

        val gson =
            GsonBuilder()
            //.registerTypeAdapter(Uri::class.java, UriSerializer())
            //registerTypeAdapter(Uri::class.java, UriDeserializer())
            .registerTypeAdapter(Uri::class.java, UriTypeAdapter())
            .create()

        registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, Folder::class.java) }
        )

        /*registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, ImmutableList::class.java) }
        )

        registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, ArrayList::class.java) }
        )*/

        registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, PlayList::class.java) }
        )

        registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, IntArray::class.java) }
        )

        registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, YosMediaItem::class.java) }
        )

        registerTypeConverters(
            save = { bean -> gson.toJson(bean) },
            restore = { str -> gson.fromJson(str, YosStringWrapper::class.java) }
        )

        // 缓存元数据索引（hash→歌名/歌手/封面）用到的 MusicLibrary：它的 object 初始化会读
        // DataSaver 列表，必须在上面各 registerTypeConverters 之后、且在主线程先触发一次——
        // 否则（早于转换器注册）会抛 "YosDataSaver: Cannot read []"，或让后台线程抢先初始化
        // 状态、主线程读取时抛 "Reading a state that was created after the snapshot was taken"。
        runCatching {
            val recent = yos.music.player.data.libraries.MusicLibrary.recentlyPlayed
            yos.music.player.data.objects.RecommendBlurCache.warmUp(
                this,
                recent.take(10).map { it.thumb }
            )
        }

        // 迷你播放器在 MediaSession 异步连接前就会组合；先用上次保存的条目填充标题和封面，
        // 避免首帧显示默认占位。媒体会话连接后仍按下方恢复流程校正当前条目，不会因此自动播放。
        //
        // 这一份快照同时供下面媒体控制器连接后的恢复流程复用：loadPlayStatus() 每次都要
        // 新建 Gson 并反序列化整份播放状态，同一次冷启动里读两遍纯属白付。
        val restoredPlayStatus = runCatching { MusicLibrary.loadPlayStatus() }.getOrNull()
        runCatching {
            restoredPlayStatus?.music?.let { lastMusic ->
                yos.music.player.code.MediaController.musicPlaying.value = lastMusic
                MediaViewModelObject.bitmap.value = lastMusic.thumb
            }
        }

        // 缓存元数据索引回填（只跑一次）：把存量缓存（本功能上线前已缓存的歌）用
        // 歌单/专辑首屏缓存 + 已存队列 + 最近播放补上 hash→歌名/歌手/封面，供设置页按曲清理显示歌名。
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { CacheSongIndex.backfillOnce(this@YosBasicApplication) }
        }

        // 初始化媒体控制器
        val sessionToken = SessionToken(this, ComponentName(this, YosPlaybackService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture.addListener(
            {
                mediaControl = controllerFuture.get()
                mediaControl?.let { controller ->
                    MediaViewModelObject.playbackState.intValue = controller.playbackState
                    MediaViewModelObject.shuffleModeEnabled.value = controller.shuffleModeEnabled
                    MediaViewModelObject.repeatMode.intValue = controller.repeatMode
                }

                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (yos.music.player.code.MediaController.consumePendingExternalAudio(this@YosBasicApplication)) {
                            // 冷启动由外部音频 ACTION_VIEW 拉起：优先起播外部音频，跳过历史队列恢复。
                        } else {
                            val playListData = MusicLibrary.loadPlayList()
                            // 复用上面主线程那次读取的快照；只有那次失败（null）时才回源重读。
                            val playStatusData = restoredPlayStatus ?: MusicLibrary.loadPlayStatus()

                            println("prepare 读取历史")
                            if (playListData.mainMusicList != null) {
                                println("prepare 准备调用")
                                /*launch {
                                    runCatching {
                                        // 无论设置与否，先还原
                                        val thisMainMusicList = playListData.mainMusicList
                                        mainMusicList.value = thisMainMusicList
                                        println("prepare 恢复主歌单")
                                    }
                                }*/

                                if (playStatusData.music != null) {
                                    yos.music.player.code.MediaController.prepare(
                                        playStatusData.music,
                                        playListData.playingMusicList!!,
                                        playStatusData.position,
                                        playStatusData.shuffleModeEnabled,
                                        playStatusData.repeatMode,
                                        false
                                    )
                                }

                                if (playListData.playingMusicList != null) {
                                    // 该协程在 IO 线程;state 写入须回到 Main,避免主线程
                                    // 组合/measure 中途读到换帧数据(见 PlayingList 越界崩溃)
                                    // 历史快照里有旧版「下一首」写入的 uri=null 条目：恢复时补回
                                    // kugou:// 占位符，否则恢复出来的队列与播放器时间线仍然错位。
                                    val restored = playListData.playingMusicList.map {
                                        it.withPlayableUri()
                                    }
                                    withContext(Dispatchers.Main) {
                                        playingMusicList.value = restored
                                    }
                                }
                            }
                        }

                        // 云端收藏同步：登录态已在 ensureAuthRestored() 恢复，此处同步一次酷狗
                        // 「我喜欢」（is_def=2）→ 内存 hash 集合，供心形按钮读取；
                        // 未登录时快速返回不启 server；失败仅影响收藏状态显示，不影响播放。
                        runCatching {
                            yos.music.player.data.repositories.KugouRepository.syncKugouFavorites()
                        }
                    } catch (e:Exception) {
                        e.printStackTrace()
                    } finally {
                        yos.music.player.code.PlaybackRestoreGate.markReady()
                        SonifyWidgetUpdater.requestSync(this@YosBasicApplication)
                    }
                }
            },
            MoreExecutors.directExecutor()
        )

        super.onCreate()
        lastUiNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val currentNightMode = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (currentNightMode != lastUiNightMode) {
            lastUiNightMode = currentNightMode
            SonifyWidgetUpdater.updateAllWidgetsAsync(this)
        }
    }
}


/*
class ImmutableListTypeAdapter<T> : JsonSerializer<ImmutableList<T>>,
    JsonDeserializer<ImmutableList<T>> {
    override fun serialize(src: ImmutableList<T>?, typeOfSrc: Type?, context: JsonSerializationContext?): JsonElement {
        return context?.serialize(src?.toList()) ?: JsonNull.INSTANCE
    }

    override fun deserialize(json: JsonElement?, typeOfT: Type?, context: JsonDeserializationContext?): ImmutableList<T> {
        val listType = object : TypeToken<List<T>>() {}.type
        val list = context?.deserialize<List<T>>(json, listType)
        return ImmutableList.copyOf(list)
    }
}*/

class UriTypeAdapter : TypeAdapter<Uri>() {
    override fun write(out: JsonWriter, value: Uri?) {
        // 以前 null 会被写成字符串 "null"（Kotlin 的 Any?.toString()），读回来变成
        // Uri.parse("null")：既不是 null 又指向不存在的文件，播放时 FileDataSource ENOENT。
        if (value == null) out.nullValue() else out.value(value.toString())
    }

    override fun read(`in`: JsonReader): Uri? {
        if (`in`.peek() == JsonToken.NULL) {
            `in`.nextNull()
            return null
        }
        val raw = `in`.nextString()
        // 兼容旧数据：历史快照里存的是字面量 "null" / 空串，一律按缺失处理。
        if (raw.isBlank() || raw == "null") return null
        return Uri.parse(raw)
    }
}

/*
class UriSerializer : JsonSerializer<Uri> {
    override fun serialize(src: Uri?, typeOfSrc: Type?, context: com.google.gson.JsonSerializationContext?): JsonElement {
        return JsonPrimitive(src.toString())
    }
}

class UriDeserializer : JsonDeserializer<Uri> {
    override fun deserialize(json: JsonElement?, typeOfT: Type?, context: com.google.gson.JsonDeserializationContext?): Uri {
        return Uri.parse(json?.asString)
    }
}*/
