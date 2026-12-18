/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
package yos.music.player.usb.decoder;

import androidx.media3.decoder.DecoderException;

public final class AlacDecoderException extends DecoderException {
  AlacDecoderException(String message) { super(message); }
  AlacDecoderException(String message, Throwable cause) { super(message, cause); }
}
