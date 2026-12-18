/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import java.util.Arrays;

/** Validates the source ALACSpecificConfig instead of assuming a PCM16 decoder output. */
public final class AlacConfig {
  public final byte[] cookie;
  public final int frameLength;
  public final int bits;
  public final int channels;
  public final int sampleRate;

  private AlacConfig(byte[] cookie) {
    this.cookie = cookie;
    frameLength = readInt(cookie, 0);
    bits = cookie[5] & 255;
    channels = cookie[9] & 255;
    sampleRate = readInt(cookie, 20);
  }

  public static AlacConfig parse(byte[] input) {
    if (input == null) throw new IllegalArgumentException("Missing ALAC configuration");
    // Media3 normally supplies exactly 24 bytes. Also accept the explicit
    // version/flags prefix or full alac atom, never a scan for a plausible offset.
    int offset;
    if (input.length == 24) {
      offset = 0;
    } else if (input.length == 28 && readInt(input, 0) == 0) {
      offset = 4;
    } else if (input.length == 36 && readInt(input, 0) == 36
        && input[4] == 'a' && input[5] == 'l' && input[6] == 'a' && input[7] == 'c'
        && readInt(input, 8) == 0) {
      offset = 12;
    } else {
      throw new IllegalArgumentException("Unsupported ALAC configuration layout");
    }
    AlacConfig result = new AlacConfig(Arrays.copyOfRange(input, offset, offset + 24));
    if (result.frameLength <= 0 || result.frameLength > 65536
        || (result.cookie[4] & 255) != 0 || (result.cookie[8] & 255) > 31
        || !StrictSourceFormat.isSupported(result.bits, result.channels, result.sampleRate)) {
      throw new IllegalArgumentException("USB ALAC requires a 16/24-bit mono/stereo source");
    }
    return result;
  }

  private static int readInt(byte[] bytes, int offset) {
    return ((bytes[offset] & 255) << 24) | ((bytes[offset + 1] & 255) << 16)
        | ((bytes[offset + 2] & 255) << 8) | (bytes[offset + 3] & 255);
  }
}
