/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.media3.extractor.FlacStreamMetadata;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import org.junit.Test;

/** Executes the actual packaged JNI library, not a model of decoder behavior. */
public class NativeDecoderGoldenTest {
  private static byte[] asset(String name) throws Exception {
    try (InputStream stream = InstrumentationRegistry.getInstrumentation()
        .getContext().getAssets().open(name)) {
      ByteArrayOutputStream data = new ByteArrayOutputStream();
      byte[] block = new byte[8192];
      int count;
      while ((count = stream.read(block)) != -1) data.write(block, 0, count);
      return data.toByteArray();
    }
  }

  @Test public void flac16PreservesEverySampleBit() throws Exception { checkFlac(16); }
  @Test public void flac24PreservesEverySampleBit() throws Exception { checkFlac(24); }
  @Test public void alac16PreservesEverySampleBitAndPartialTail() throws Exception { checkAlac(16); }
  @Test public void alac24PreservesEverySampleBitAndPartialTail() throws Exception { checkAlac(24); }

  private void checkFlac(int bits) throws Exception {
    assertTrue("Native library must load", FlacLibrary.isAvailable());
    FlacDecoderJni decoder = new FlacDecoderJni();
    try {
      decoder.setData(ByteBuffer.wrap(asset("golden" + bits + ".flac")));
      FlacStreamMetadata metadata = decoder.decodeStreamMetadata();
      assertEquals(bits, metadata.bitsPerSample);
      assertEquals(48000, metadata.sampleRate);
      ByteArrayOutputStream result = new ByteArrayOutputStream();
      for (int packet = 0; packet < 100; packet++) {
        ByteBuffer output = ByteBuffer.allocateDirect(metadata.getMaxDecodedFrameSize());
        decoder.decodeSample(output);
        if (!output.hasRemaining()) break;
        byte[] decoded = new byte[output.remaining()];
        output.get(decoded);
        result.write(decoded);
      }
      assertArrayEquals(asset("golden" + bits + ".raw"), result.toByteArray());
    } finally {
      decoder.release();
    }
  }

  private void checkAlac(int bits) throws Exception {
    AlacConfig config = AlacConfig.parse(asset("alac" + bits + ".cookie"));
    assertEquals(bits, config.bits);
    AlacDecoderJni decoder = new AlacDecoderJni(config);
    try {
      DataInputStream packets = new DataInputStream(new ByteArrayInputStream(asset("alac" + bits + ".packets")));
      int count = packets.readInt();
      assertTrue("Fixture must include a partial final frame", count > 1);
      ByteArrayOutputStream result = new ByteArrayOutputStream();
      for (int i = 0; i < count; i++) {
        int length = packets.readInt();
        byte[] compressed = new byte[length];
        packets.readFully(compressed);
        ByteBuffer input = ByteBuffer.allocateDirect(length);
        input.put(compressed).flip();
        ByteBuffer output = ByteBuffer.allocateDirect(config.frameLength * config.channels * (bits / 8));
        int decodedBytes = decoder.decode(input, length, output);
        assertTrue(decodedBytes > 0);
        byte[] decoded = new byte[decodedBytes];
        output.get(decoded);
        result.write(decoded);
      }
      assertArrayEquals(asset("golden" + bits + ".raw"), result.toByteArray());
    } finally {
      decoder.release();
    }
  }

  @Test public void malformedAlacPartialFrameCannotExceedConfiguredBuffers() throws Exception {
    AlacConfig config = AlacConfig.parse(asset("alac24.cookie"));
    AlacDecoderJni decoder = new AlacDecoderJni(config);
    try {
      // Mono tag, zero unused bits, partial-frame flag, impossible sample count.
      ByteBuffer input = ByteBuffer.allocateDirect(16);
      input.put(new byte[]{0, 0, 16, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF});
      input.position(0);
      assertThrows(AlacDecoderException.class, () -> decoder.decode(input, 7,
          ByteBuffer.allocateDirect(config.frameLength * config.channels * 3)));
    } finally {
      decoder.release();
    }
  }
}
