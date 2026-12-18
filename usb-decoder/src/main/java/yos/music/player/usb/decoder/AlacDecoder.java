/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import androidx.annotation.Nullable;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.decoder.SimpleDecoder;
import androidx.media3.decoder.SimpleDecoderOutputBuffer;
import java.nio.ByteBuffer;
import java.util.List;

public final class AlacDecoder
    extends SimpleDecoder<DecoderInputBuffer, SimpleDecoderOutputBuffer, AlacDecoderException> {
  final AlacConfig config;
  private final AlacDecoderJni nativeDecoder;

  AlacDecoder(List<byte[]> initializationData) throws AlacDecoderException {
    super(new DecoderInputBuffer[16], new SimpleDecoderOutputBuffer[16]);
    try {
      if (initializationData.size() != 1) throw new IllegalArgumentException("Missing ALAC cookie");
      config = AlacConfig.parse(initializationData.get(0));
    } catch (IllegalArgumentException malformed) {
      super.release();
      throw new AlacDecoderException(malformed.getMessage(), malformed);
    }
    try {
      nativeDecoder = new AlacDecoderJni(config);
    } catch (AlacDecoderException failure) {
      super.release();
      throw failure;
    }
    // Compressed frames can be larger than a 16-bit decoded frame.
    setInitialInputBufferSize(Math.max(65536, config.frameLength * config.channels * 4));
  }

  @Override public String getName() { return "SonifyIntegerAlac"; }
  @Override protected DecoderInputBuffer createInputBuffer() {
    return new DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT);
  }
  @Override protected SimpleDecoderOutputBuffer createOutputBuffer() {
    return new SimpleDecoderOutputBuffer(this::releaseOutputBuffer);
  }
  @Override protected AlacDecoderException createUnexpectedDecodeException(Throwable error) {
    return new AlacDecoderException("ALAC decoding failed", error);
  }
  @Override @Nullable protected AlacDecoderException decode(
      DecoderInputBuffer input, SimpleDecoderOutputBuffer output, boolean reset) {
    // ALAC packets are independent; no PCM history survives a seek.
    try {
      if (input.data == null) return new AlacDecoderException("Empty ALAC packet");
      ByteBuffer out = output.init(input.timeUs,
          config.frameLength * config.channels * (config.bits / 8));
      ByteBuffer packet = input.data.slice();
      int decodedBytes = nativeDecoder.decode(packet, packet.remaining(), out);
      out.position(0);
      out.limit(decodedBytes);
      return null;
    } catch (AlacDecoderException failure) {
      return failure;
    }
  }
  @Override public void release() {
    super.release();
    nativeDecoder.release();
  }
}
