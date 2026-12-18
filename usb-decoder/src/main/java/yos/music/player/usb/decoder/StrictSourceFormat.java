/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

/** Source precision gate, checked before any native decoder or PCM conversion. */
public final class StrictSourceFormat {
  private StrictSourceFormat() {}

  public static boolean isSupported(int bits, int channels, int sampleRate) {
    return (bits == 16 || bits == 24) && (channels == 1 || channels == 2)
        && sampleRate > 0 && sampleRate <= 768000;
  }
}
