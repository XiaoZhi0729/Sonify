package yos.music.player.code

import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [audioCodecSelectorFor] 的单元测试：验证 `Auto` 模式下将 `audio/flac` 与 `audio/alac` 分流给 FFmpeg，
 * 普通格式原样透传，且非 `Auto` 模式或 FFmpeg 不支持对应格式时不拦截系统解码器选择。
 */
@OptIn(UnstableApi::class)
class YosRenderFactoryCodecSelectorTest {

    private class RecordingSelector : MediaCodecSelector {
        data class Call(
            val mimeType: String,
            val requiresSecureDecoder: Boolean,
            val requiresTunnelingDecoder: Boolean,
        )

        val calls = mutableListOf<Call>()

        override fun getDecoderInfos(
            mimeType: String,
            requiresSecureDecoder: Boolean,
            requiresTunnelingDecoder: Boolean,
        ): MutableList<MediaCodecInfo> {
            calls.add(Call(mimeType, requiresSecureDecoder, requiresTunnelingDecoder))
            return mutableListOf()
        }
    }

    @Test
    fun `auto mode blocks system mediacodec for flac and alac and delegates standard formats`() {
        val upstream = RecordingSelector()
        val selector = audioCodecSelectorFor(
            extensionRendererMode = DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            upstream = upstream,
            ffmpegSupportsFormat = { true },
        )

        assertTrue(selector.getDecoderInfos(MimeTypes.AUDIO_FLAC, false, false).isEmpty())
        assertTrue(selector.getDecoderInfos("AUDIO/FLAC", true, true).isEmpty())
        assertTrue(selector.getDecoderInfos(MimeTypes.AUDIO_ALAC, false, false).isEmpty())
        assertTrue(selector.getDecoderInfos("AUDIO/ALAC", true, true).isEmpty())
        assertEquals(0, upstream.calls.size)

        selector.getDecoderInfos(MimeTypes.AUDIO_MPEG, true, false)
        selector.getDecoderInfos(MimeTypes.AUDIO_AAC, false, true)
        assertEquals(
            listOf(
                RecordingSelector.Call(MimeTypes.AUDIO_MPEG, true, false),
                RecordingSelector.Call(MimeTypes.AUDIO_AAC, false, true),
            ),
            upstream.calls,
        )
    }

    @Test
    fun `auto mode only bypasses formats supported by ffmpeg`() {
        val upstream = RecordingSelector()
        val selector = audioCodecSelectorFor(
            extensionRendererMode = DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            upstream = upstream,
            ffmpegSupportsFormat = { mime -> mime == MimeTypes.AUDIO_ALAC },
        )

        assertTrue(selector.getDecoderInfos(MimeTypes.AUDIO_ALAC, false, false).isEmpty())
        selector.getDecoderInfos(MimeTypes.AUDIO_FLAC, false, false)
        assertEquals(
            listOf(RecordingSelector.Call(MimeTypes.AUDIO_FLAC, false, false)),
            upstream.calls,
        )
    }

    @Test
    fun `auto mode falls back to upstream when ffmpeg supports neither flac nor alac`() {
        val upstream = RecordingSelector()
        val selector = audioCodecSelectorFor(
            extensionRendererMode = DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            upstream = upstream,
            ffmpegSupportsFormat = { false },
        )

        assertSame(upstream, selector)
        selector.getDecoderInfos(MimeTypes.AUDIO_FLAC, false, false)
        selector.getDecoderInfos(MimeTypes.AUDIO_ALAC, false, false)
        assertEquals(
            listOf(
                RecordingSelector.Call(MimeTypes.AUDIO_FLAC, false, false),
                RecordingSelector.Call(MimeTypes.AUDIO_ALAC, false, false),
            ),
            upstream.calls,
        )
    }

    @Test
    fun `system mode returns upstream untouched without querying ffmpeg`() {
        val upstream = RecordingSelector()
        val selector = audioCodecSelectorFor(
            extensionRendererMode = DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF,
            upstream = upstream,
            ffmpegSupportsFormat = {
                throw AssertionError("ffmpegSupportsFormat should not be queried in System mode")
            },
        )

        assertSame(upstream, selector)
    }

    @Test
    fun `ffmpeg prefer mode returns upstream untouched without querying ffmpeg`() {
        val upstream = RecordingSelector()
        val selector = audioCodecSelectorFor(
            extensionRendererMode = DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER,
            upstream = upstream,
            ffmpegSupportsFormat = {
                throw AssertionError("ffmpegSupportsFormat should not be queried in FFmpeg mode")
            },
        )

        assertSame(upstream, selector)
    }
}
