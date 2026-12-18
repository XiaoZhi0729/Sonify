package yos.music.player.code

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.usb.decoder.StrictFlacAudioRenderer
import yos.music.player.usb.decoder.StrictAlacAudioRenderer
import yos.music.player.BuildConfig
import yos.music.player.code.equalizer.EqualizerRuntime
import yos.music.player.code.equalizer.TenBandEqualizerProcessor
import yos.music.player.code.livesort.LiveSortTransitionController
import yos.music.player.code.livesort.LiveSortTransitionProcessor
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.vocalsep.VocalSeparationController
import yos.music.player.code.vocalsep.VocalSeparationProcessor
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.waveform.PlaybackLevelBridge
import yos.music.player.data.waveform.PlaybackLevelMeter

/**
 * 渲染器工厂：把自定义 AudioProcessor（人声分离）装进 AudioSink，
 * 并按“音频解码器”档位决定是否/如何插入 FFmpeg 软解。
 *
 * ## 一处必须做对
 * 覆写 [buildAudioSink] 用 `setAudioProcessors` 把处理器装进 sink。
 *
 * ## FFmpeg 软解不由我们手build
 * [DefaultRenderersFactory] 在 ON / PREFER 两档会自己反射构造 FfmpegAudioRenderer
 * 并传入本 sink，所以处理器照样生效；详见 [buildAudioRenderers] 的注释。
 *
 * ## 为什么每个工厂各持一份处理器
 * 交叉淡化期间主副两台播放器同时出声，而 TFLite 的 Interpreter 不是线程安全的。
 * 每台播放器由 [playerKey] 标识，各自注册到 [VocalSeparationController]，
 * 拿到独立的处理器与独立的引擎。
 */
@OptIn(UnstableApi::class)
class YosRenderFactory(
    context: Context,
    private val playerKey: String = VocalSeparationController.PLAYER_PRIMARY,
    private val usbExclusive: Boolean = UsbExclusiveController.enabled,
) : DefaultRenderersFactory(context) {

    /**
     * 本工厂（即本播放器）专用的处理器。懒建：只有 sink 真的被装配时才需要，
     * 而引擎本身要等首次启用才加载。
     */
    private val vocalSeparationProcessor: VocalSeparationProcessor by lazy {
        VocalSeparationProcessor(
            engineProvider = VocalSeparationController.engineProviderFor(playerKey),
            onUnavailable = { reason ->
                yos.music.player.data.objects.VocalSeparationState.onEngineFailed(reason)
            },
            fallbackEngineProvider = VocalSeparationController.cpuFallbackProvider(),
            onHardwareFallback = { backend, reason ->
                VocalSeparationController.onHardwareFallback(backend, reason)
            },
        ).also { VocalSeparationController.attach(playerKey, it) }
    }

    private val liveSortTransitionProcessor: LiveSortTransitionProcessor by lazy {
        LiveSortTransitionProcessor().also {
            LiveSortTransitionController.attach(playerKey, it)
        }
    }

    // Per-stream IIR history; both decks observe the same immutable settings snapshot.
    private val equalizerProcessor by lazy { TenBandEqualizerProcessor(EqualizerRuntime::snapshot) }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        if (usbExclusive) return UsbExclusiveController.createAudioSink()
        // ## 为什么必须无条件关掉 float 输出（2026-11-01 实测确证，不是推测）
        //
        // media3 1.4.0 的 DefaultAudioSink.configure 里，自定义 AudioProcessor 只在**整数**分支
        // 被加入管线：
        //     if (shouldUseFloatOutput(pcmEncoding)) { 只加 toFloatPcmAvailableAudioProcessors }
        //     else { toInt16 + channelMapping + trimming + audioProcessorChain.getAudioProcessors() }
        // 于是只要 sink 走 float 分支，人声分离处理器就被**整条丢弃且不报错**：用户点开开关、
        // 日志里连一次 configure 都没有（实测 8 Elite Gen 5 那台机器的报告即为此形态）。
        //
        // 这个开关在本工程收益也是零：float 分支要求输入是 24/32-bit 或 float PCM
        // （Util.isEncodingHighResolutionPcm），而解码输出日常都是 16-bit，分支根本不触发——
        // 用户看到的现象就是"开了也没用"。一旦真遇到高解析 PCM 音源，它立刻变成"人声分离失效"。
        // 收益为零、触发即破坏，所以这里不采纳该设置（UI 侧同步停用，见 ExoPlayerSettings）。
        //
        // **不要**把它改回 `enableFloatOutput`：复位后本机看似正常（16-bit 不进 float 分支），
        // 只有反馈者那种会解出高解析 PCM 的机器才会坏，属于最难查的一类回归。
        val base = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(false)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            // 处理器排在静音跳过与 Sonic(倍速) 之前：倍速不会绕过分离与智能过渡 DSP
            .setAudioProcessors(arrayOf(vocalSeparationProcessor, liveSortTransitionProcessor, equalizerProcessor))
            .build()
        YosDiagnostics.log(
            "VSEP_SINK",
            "pkey" to playerKey,
            // float_req=上游请求（设置里开着就是 true），forced=实际采纳值
            "float_req" to enableFloatOutput,
            "forced" to false,
            "procs" to 3
        )
        return ProbingAudioSink(base, vocalSeparationProcessor, playerKey)
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>
    ) {
        if (usbExclusive) {
            // Lossless renderers preserve the source integer precision. Never fall back to
            // FFmpeg/System for FLAC/ALAC, since those paths may quantize to PCM16.
            out.add(StrictFlacAudioRenderer(eventHandler, eventListener, audioSink))
            out.add(StrictAlacAudioRenderer(eventHandler, eventListener, audioSink))
            val usbSelector = MediaCodecSelector { mime, secure, tunnel ->
                if (mime.equals(MimeTypes.AUDIO_FLAC, true) || mime.equals(MimeTypes.AUDIO_ALAC, true) ||
                    mime.equals(MimeTypes.AUDIO_RAW, true)) {
                    emptyList()
                } else mediaCodecSelector.getDecoderInfos(mime, secure, tunnel)
            }
            super.buildAudioRenderers(context, EXTENSION_RENDERER_MODE_OFF, usbSelector,
                false, audioSink, eventHandler, eventListener, out)
            return
        }
        // ## 这里刻意**不**自己 new FfmpegAudioRenderer（2026-11-01 字节码核对）
        //
        // 旧实现在 super 之前 add 了一个手build的 FfmpegAudioRenderer，本意是"让软解优先"，
        // 但它使 "音频解码器" 这个三档设置整条失效：
        //   MappingTrackSelector.findRenderer 只在 maxSupport **严格大于** 当前最优时换渲染器
        //   （平局保留先出现的），而 FFmpeg 与 MediaCodec 对 MP3/AAC/FLAC 等都报同样的支持
        //   等级。手build 那个永远排第 0 位，于是 Auto/FFmpeg 两档只多出一个重复实例、
        //   彼此无差别，System 档也只是少了 super 追加的那个——硬件解码从未被选中过。
        //
        // super 在 ON / PREFER 两档本来就会用反射构造 FfmpegAudioRenderer 并**传入本 sink**
        // （DefaultRenderersFactory 里走的正是 (Handler, AudioRendererEventListener, AudioSink)
        // 这个构造器），所以人声分离处理器照样在管线上；只有 OFF（System 档）才完全不装软解。
        //
        // ## 为什么 Auto 档也要把 FLAC / ALAC 分流给 FFmpeg（2026-11-19 / 2026-12-03 真机排查）
        //
        // 1. 无损 FLAC：部分 Android 设备的系统 MediaCodec FLAC 解码器会在特定帧卡死，
        //    既不输出 PCM 也不抛错，导致 ExoPlayer 在 STATE_READY ↔ STATE_BUFFERING 间以约
        //    200ms 周期无限震荡、播放键抽搐（同一份缓存切到 FFmpeg 软解并重启后无需清缓存即恢复）。
        // 2. 无损 ALAC：部分高通设备（如 c2.qti.alac.sw.decoder / c2.qti.alac.hw.decoder）会向
        //    MediaCodec 声称支持 audio/alac，但实际解码时直接抛 CodecException / IllegalStateException
        //    （ERROR_CODE_DECODING_FAILED）；而 enableDecoderFallback 只在同一 MediaCodecAudioRenderer
        //    内切换系统解码器，不会跨渲染器回退到 FfmpegAudioRenderer。
        //
        // 因此 ON（Auto）档只要确认 FFmpeg 对应解码器可用（FfmpegLibrary.supportsFormat），
        // 就对 audio/flac 与 audio/alac 返回空解码器列表，让 MediaCodecAudioRenderer 自动放弃并
        // 回落到紧随其后的 FfmpegAudioRenderer；MP3/AAC 等普通格式继续走系统解码，System/FFmpeg
        // 两档或 FFmpeg 不可用时保持原选择器不变：
        //   Auto   → ON     → 普通格式硬件优先，FLAC/ALAC 走 FFmpeg 软解，其余硬解不支持时 FFmpeg 兜底
        //   FFmpeg → PREFER → FFmpeg 在最前，软解优先（排查硬件解码怪声/无声时用）
        //   System → OFF    → 只有硬件，完全不装软解
        val effectiveSelector = audioCodecSelectorFor(extensionRendererMode, mediaCodecSelector)
        super.buildAudioRenderers(
            context,
            extensionRendererMode,
            effectiveSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out
        )
        // 记下"谁拿着哪个 sink"与 FLAC 是否分流给 FFmpeg：若实际出声的渲染器没拿我们这个 sink，
        // 处理器永远收不到 configure——这条能当场把"两套音频通路"的问题暴露出来。
        YosDiagnostics.log(
            "VSEP_REND",
            "pkey" to playerKey,
            "sink" to System.identityHashCode(audioSink),
            "mode" to extensionRendererMode,
            "flac_ff" to (effectiveSelector !== mediaCodecSelector),
            "renderers" to out.joinToString(",") { it.javaClass.simpleName }
        )
    }

    /**
     * 探测用 sink：把 ExoPlayer 真正交给音频设备的**输入格式**记下来，
     * 并在 `configure` 返回后回查处理器有没有被管线 configure。
     *
     * 这是唯一能回答"处理器到底在不在管线里"的位置——处理器自己的 `onConfigure`
     * 不执行时，它自己无法报告任何东西。
     */
    @UnstableApi
    private class ProbingAudioSink(
        delegate: AudioSink,
        private val processor: VocalSeparationProcessor,
        private val playerKey: String,
    ) : ForwardingAudioSink(delegate) {

        private var logged = false
        private var bufferLogged = false

        // ---- 背景律动分析 ----
        //
        // 只有主播放器写桥：交叉淡化期间主副两台都会走 handleBuffer，两边都写会让
        // 能量翻倍。扶正时(YosPlaybackService 把副player升为主)本实例的 playerKey
        // 随之变成 PRIMARY，写入权跟着迁移。
        private var levelConfigured = false
        private var levelEncoding = C.ENCODING_INVALID
        private var levelChannels = 0
        private var levelSampleRate = 0

        /**
         * 上一次分析过的 buffer 的媒体时间戳。
         *
         * **必须去重**：`handleBuffer` 的返回值是「是否全部消费」，AudioTrack 写不完时
         * media3 会用**同一个 buffer 再调一次**（AudioSink javadoc 明示）。不去重就会把
         * 同一批样本算两遍，能量直接翻倍。
         */
        private var lastAnalysedPtsUs = Long.MIN_VALUE

        /** 预分配的解码缓冲：在播放线程 new 数组会触发 GC。 */
        private var decoded = FloatArray(0)

        /** 诊断日志节流：最多每秒一条。 */
        private var lastLevelLogAt = 0L

        override fun configure(
            inputFormat: Format,
            specifiedBufferSize: Int,
            outputChannels: IntArray?
        ) {
            val before = processor.configureCount()
            super.configure(inputFormat, specifiedBufferSize, outputChannels)
            val after = processor.configureCount()
            YosDiagnostics.log(
                "VSEP_FMT",
                "pkey" to playerKey,
                "mime" to inputFormat.sampleMimeType,
                "pcm" to pcmName(inputFormat.pcmEncoding),
                "ch" to inputFormat.channelCount,
                "sr" to inputFormat.sampleRate,
                // confd=1 表示管线真的叫过处理器；confd=0 表示它被排除在管线外
                "confd" to (after - before),
                "total_confd" to after
            )
            logged = true

            levelEncoding = inputFormat.pcmEncoding
            levelChannels = inputFormat.channelCount.coerceAtLeast(1)
            levelSampleRate = inputFormat.sampleRate
            levelMeter.configure(levelSampleRate, levelChannels, levelEncoding)
            levelConfigured = levelMeter.supports(levelEncoding) && levelSampleRate > 0
            lastAnalysedPtsUs = Long.MIN_VALUE
        }

        override fun handleBuffer(
            buffer: java.nio.ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ): Boolean {
            if (!bufferLogged) {
                bufferLogged = true
                YosDiagnostics.log(
                    "VSEP_BUF",
                    "pkey" to playerKey,
                    "bytes" to buffer.remaining(),
                    "confd" to processor.configureCount()
                )
            }
            // Close the small mode-change window before the service swaps players. An
            // already-created normal sink must never receive more PCM with USB intent on.
            if (UsbExclusiveController.enabled) return false
            analyseIfPrimary(buffer, presentationTimeUs, encodedAccessUnitCount)
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        /**
         * 解码这一块 PCM 并喂给分析器。
         *
         * 只读 `duplicate()` 的视图，绝不触碰原 buffer 的 position —— 它的推进由
         * `super.handleBuffer` 负责（`VocalSeparationProcessor.kt:548` 同款写法）。
         * 注意 `duplicate()` 会把字节序重置成 BIG_ENDIAN，必须显式还原。
         */
        private fun analyseIfPrimary(
            buffer: java.nio.ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ) {
            if (!levelConfigured) return
            if (!VocalSeparationController.shouldDriveBackgroundPulse(playerKey)) return
            // 用户没开律动就整段跳过：分析只服务背景视觉，与播放本身无关
            if (!SettingsLibrary.NowplayingBackgroundPulse) return
            // PCM 的 encodedAccessUnitCount 恒为 1；>1 是 offload 压缩帧，不能当 PCM 解
            if (encodedAccessUnitCount != 1) return
            if (presentationTimeUs == lastAnalysedPtsUs) return
            lastAnalysedPtsUs = presentationTimeUs

            val dup = buffer.duplicate().order(buffer.order())
            val bytesPerSample = if (levelEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
            val bytesPerFrame = bytesPerSample * levelChannels
            val availableBytes = dup.remaining()
            if (availableBytes < bytesPerFrame) return
            val frames = availableBytes / bytesPerFrame
            val sampleCount = frames * levelChannels

            if (decoded.size < sampleCount) decoded = FloatArray(sampleCount)
            if (levelEncoding == C.ENCODING_PCM_FLOAT) {
                dup.asFloatBuffer().get(decoded, 0, sampleCount)
            } else {
                val shorts = dup.asShortBuffer()
                for (i in 0 until sampleCount) {
                    decoded[i] = shorts.get(i) / 32768f
                }
            }

            if (levelMeter.feed(decoded, sampleCount, System.nanoTime())) {
                val level = levelMeter.value
                PlaybackLevelBridge.write(level)
                // 诊断：只在 debug 包、且每秒最多一条。"没律动"要能区分是没数据还是数据是 0。
                if (BuildConfig.DEBUG) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastLevelLogAt >= 1_000L) {
                        lastLevelLogAt = now
                        YosDiagnostics.log(
                            "WAVE_LEVEL",
                            "pkey" to playerKey,
                            "level" to "%.3f".format(level),
                            "sr" to levelSampleRate,
                            "ch" to levelChannels,
                            "enc" to pcmName(levelEncoding)
                        )
                    }
                }
            }
        }

        /** 位深名字：日志里写数字没人愿意去查 C 常量表。 */
        private fun pcmName(encoding: Int): String = when (encoding) {
            C.ENCODING_PCM_8BIT -> "u8"
            C.ENCODING_PCM_16BIT -> "s16"
            C.ENCODING_PCM_24BIT -> "s24"
            C.ENCODING_PCM_32BIT -> "s32"
            C.ENCODING_PCM_FLOAT -> "f32"
            C.ENCODING_INVALID -> "invalid"
            else -> "?$encoding"
        }

        /** 每台播放器一个分析器实例，状态互不污染。 */
        private val levelMeter = PlaybackLevelMeter()
    }
}

/**
 * 为 `Auto` 档（[DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON]）分流 FLAC / ALAC 解码器。
 *
 * 当 FFmpeg 对应解码器确认可用（[ffmpegSupportsFormat] 为真）时，对 `audio/flac` 与 `audio/alac`
 * 返回空列表，让 Media3 跳过系统 `MediaCodecAudioRenderer`（规避系统解码器卡死及高通
 * `c2.qti.alac.*` 抛 `CodecException` 的问题）并自动回退到紧随其后的 `FfmpegAudioRenderer`；
 * 其余格式原样透传给 [upstream]，`System` / `FFmpeg` 两档或 FFmpeg 不可用时不做拦截。
 */
@OptIn(UnstableApi::class)
internal fun audioCodecSelectorFor(
    extensionRendererMode: Int,
    upstream: MediaCodecSelector,
    ffmpegSupportsFormat: (String) -> Boolean = { mimeType ->
        runCatching { FfmpegLibrary.supportsFormat(mimeType) }.getOrDefault(false)
    },
): MediaCodecSelector {
    if (extensionRendererMode != DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON) {
        return upstream
    }
    val bypassFlac = ffmpegSupportsFormat(MimeTypes.AUDIO_FLAC)
    val bypassAlac = ffmpegSupportsFormat(MimeTypes.AUDIO_ALAC)
    if (!bypassFlac && !bypassAlac) {
        return upstream
    }
    return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val shouldBypass =
            (bypassFlac && mimeType.equals(MimeTypes.AUDIO_FLAC, ignoreCase = true)) ||
                (bypassAlac && mimeType.equals(MimeTypes.AUDIO_ALAC, ignoreCase = true))
        if (shouldBypass) {
            emptyList()
        } else {
            upstream.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        }
    }
}
