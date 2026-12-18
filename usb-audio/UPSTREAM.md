# USB audio driver provenance

The protocol parsers, control transfers, quirks, packet/feedback helpers, isochronous engine and JNI usbfs bridge are derived from libusbdac v0.3.0, commit 7f8fcdc319c5618985feed6a30964dae3f81c44c:
https://github.com/ostrichbat2k/libusbdac

These files retain their GPL-3.0-or-later headers; see LICENSE. Sonify adaptations remove framework coupling, PCM fades, automatic fallback and sample-dropping behavior; count only real completed media frames; and fail closed on USB errors. No complete upstream Media3/Room/Timber/ABX/UI dependency is included.

MD3Music 6.5.0 was used as an architectural reference. Its application-specific AGPL modifications were not copied.
