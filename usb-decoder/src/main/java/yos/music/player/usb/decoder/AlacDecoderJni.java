/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import java.nio.ByteBuffer;

/** One instance per SimpleDecoder thread; release follows SimpleDecoder.release/join. */
final class AlacDecoderJni {
  private long handle;

  AlacDecoderJni(AlacConfig config) throws AlacDecoderException {
    if (!FlacLibrary.isAvailable()) throw new AlacDecoderException("USB decoders unavailable");
    handle = nativeCreate(config.cookie);
    if (handle == 0) throw new AlacDecoderException("Cannot initialize ALAC decoder");
  }

  int decode(ByteBuffer input, int length, ByteBuffer output) throws AlacDecoderException {
    if (handle == 0) throw new AlacDecoderException("ALAC decoder released");
    int bytes = nativeDecode(handle, input, length, output);
    if (bytes < 0) throw new AlacDecoderException("Malformed ALAC frame (" + bytes + ")");
    return bytes;
  }

  void release() {
    if (handle != 0) {
      nativeRelease(handle);
      handle = 0;
    }
  }

  private static native long nativeCreate(byte[] cookie);
  private static native int nativeDecode(long handle, ByteBuffer input, int length, ByteBuffer output);
  private static native void nativeRelease(long handle);
}
