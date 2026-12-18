/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import android.os.Handler;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.Util;
import androidx.media3.decoder.CryptoConfig;
import androidx.media3.exoplayer.audio.AudioRendererEventListener;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DecoderAudioRenderer;

/** ALAC renderer with no float bridge or short[] quantization of 24-bit samples. */
public final class StrictAlacAudioRenderer extends DecoderAudioRenderer<AlacDecoder> {
  public StrictAlacAudioRenderer(@Nullable Handler handler,
      @Nullable AudioRendererEventListener listener, AudioSink sink) {
    super(handler, listener, sink);
  }
  @Override public String getName() { return "SonifyStrictAlac"; }
  @Override protected int supportsFormatInternal(Format format) {
    if (!MimeTypes.AUDIO_ALAC.equals(format.sampleMimeType) || !FlacLibrary.isAvailable()) {
      return C.FORMAT_UNSUPPORTED_TYPE;
    }
    if (format.cryptoType != C.CRYPTO_TYPE_NONE) return C.FORMAT_UNSUPPORTED_DRM;
    try {
      if (format.initializationData.size() != 1) return C.FORMAT_UNSUPPORTED_SUBTYPE;
      AlacConfig config = AlacConfig.parse(format.initializationData.get(0));
      return sinkSupportsFormat(outputFormat(config))
          ? C.FORMAT_HANDLED : C.FORMAT_UNSUPPORTED_SUBTYPE;
    } catch (IllegalArgumentException malformed) {
      return C.FORMAT_UNSUPPORTED_SUBTYPE;
    }
  }
  @Override protected AlacDecoder createDecoder(Format format,
      @Nullable CryptoConfig cryptoConfig) throws AlacDecoderException {
    return new AlacDecoder(format.initializationData);
  }
  @Override protected Format getOutputFormat(AlacDecoder decoder) {
    return outputFormat(decoder.config);
  }
  private static Format outputFormat(AlacConfig config) {
    return Util.getPcmFormat(Util.getPcmEncoding(config.bits), config.channels, config.sampleRate);
  }
}
