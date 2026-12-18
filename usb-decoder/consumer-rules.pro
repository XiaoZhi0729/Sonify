# Both JNI entry points and the callback names used from native must survive R8.
-keep class yos.music.player.usb.decoder.FlacDecoderJni { *; }
-keep class yos.music.player.usb.decoder.AlacDecoderJni { *; }
-keep class androidx.media3.extractor.FlacStreamMetadata { public <init>(...); }
-keep class androidx.media3.extractor.metadata.flac.PictureFrame { public <init>(...); }
