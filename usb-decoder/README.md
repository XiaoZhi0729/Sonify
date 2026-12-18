# USB lossless decoders

USB-only renderers for Sonify's existing Media3 1.4.0 pipeline. Ordinary playback
keeps its current renderer configuration. Register `StrictFlacAudioRenderer` and
`StrictAlacAudioRenderer` before the ordinary renderers and exclude their MIME
types from the system/FFmpeg fallback while USB exclusive output is requested.

Both renderers gate the **source** precision before decoding: only signed 16/24-bit
mono/stereo sources are accepted. Output is interleaved integer PCM at the original
sample rate; no float normalization, dither, downmix, resampling or software gain
is used. The USB sink is responsible for lossless USB subslot packing and gapless
encoder-delay/padding trimming.

## Pinned sources and changes

* AndroidX Media3 `1.4.0`, `libraries/decoder_flac` (Apache-2.0): Java decoder and
  renderer, FLAC JNI and parser only. Packages/JNI symbols are relocated, the
  renderer rejects unknown or unsupported source precision, and decoder setup
  checks the actual STREAMINFO. `FlacExtractor` is deliberately absent to avoid
  global extractor-factory reflection changing ordinary FLAC playback.
* libFLAC `1.4.3`, commit `28e4f0528c76b296c561e922ba67d43751990599`
  (BSD-3-Clause, `src/main/cpp/vendor/flac/COPYING.Xiph`), built statically from
  source. Unused tools/examples/tests/docs are not compiled. No prebuilt `.so`.
* Apple ALAC, commit `c38887c5c5e64a4b31108733bd79ca9b2496d987`,
  https://github.com/macosforge/alac (Apache-2.0 per the root `LICENSE` and codec
  source headers). Decoder code only is compiled. The upstream archive's other
  notices are retained. Sonify adds source-format validation and bounds checks
  for partial frames before writing fixed-size buffers. JNI is newly implemented
  to return the codec's packed 16/24-bit output instead of converting to shorts.

`sonify_usb_decoders` uses a private JNI namespace, hides static codec symbols,
links the C++ runtime statically and supports 16 KiB ELF pages on both packaged
ABIs (`armeabi-v7a` and `arm64-v8a`). It does not replace the existing FFmpeg AAR.

## Validation

`./gradlew :usb-decoder:testDebugUnitTest :usb-decoder:assembleDebug`

`NativeDecoderGoldenTest` runs on Android and compares the decoded bytes of FLAC
and ALAC fixtures against known PCM16/24 (including least-significant-bit and
signed-boundary samples), plus a malformed partial frame regression. Fixtures are
regenerated with `tools/generate_golden_fixtures.py`; generation requires FFmpeg
and ffprobe and is not part of the ordinary build.
