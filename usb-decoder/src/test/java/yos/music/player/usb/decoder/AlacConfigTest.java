/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import static org.junit.Assert.*;
import java.nio.ByteBuffer;
import org.junit.Test;

public class AlacConfigTest {
  private static byte[] cookie(int bits, int channels, int frames) {
    byte[] bytes = new byte[24];
    ByteBuffer.wrap(bytes).putInt(frames);
    bytes[5] = (byte) bits;
    bytes[6] = 40;
    bytes[7] = 10;
    bytes[8] = 14;
    bytes[9] = (byte) channels;
    ByteBuffer.wrap(bytes).putInt(20, 96000);
    return bytes;
  }
  @Test public void exactCookieRetains24BitSourcePrecision() {
    AlacConfig config = AlacConfig.parse(cookie(24, 2, 4096));
    assertEquals(24, config.bits);
    assertEquals(2, config.channels);
    assertEquals(96000, config.sampleRate);
    assertEquals(4096, config.frameLength);
  }
  @Test public void knownContainerPrefixesNormalizeToIdenticalConfig() {
    byte[] original = cookie(16, 1, 4096);
    byte[] flags = new byte[28];
    System.arraycopy(original, 0, flags, 4, 24);
    byte[] atom = new byte[36];
    ByteBuffer.wrap(atom).putInt(36).put(new byte[]{'a', 'l', 'a', 'c'}).putInt(0).put(original);
    assertArrayEquals(original, AlacConfig.parse(flags).cookie);
    assertArrayEquals(original, AlacConfig.parse(atom).cookie);
  }
  @Test public void higherPrecisionCannotHideBehind16BitOutput() {
    for (int bits : new int[]{0, 8, 20, 32}) {
      assertThrows(IllegalArgumentException.class, () -> AlacConfig.parse(cookie(bits, 2, 4096)));
    }
  }
  @Test public void unknownLayoutAndUnsafeBufferSizesAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> AlacConfig.parse(new byte[23]));
    assertThrows(IllegalArgumentException.class, () -> AlacConfig.parse(new byte[28]));
    assertThrows(IllegalArgumentException.class, () -> AlacConfig.parse(cookie(24, 8, 4096)));
    assertThrows(IllegalArgumentException.class, () -> AlacConfig.parse(cookie(24, 2, -1)));
    assertThrows(IllegalArgumentException.class, () -> AlacConfig.parse(cookie(24, 2, 1000000)));
  }
}
