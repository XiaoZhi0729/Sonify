/* Copyright 2026 Sonify contributors. Licensed under GPL-3.0-or-later. */
#include <jni.h>
#include <algorithm>
#include <cstdint>
#include <cstring>
#include <memory>
#include <new>
#include <vector>
#include "ALACDecoder.h"
#include "ALACBitUtilities.h"

namespace {
struct Decoder {
    ALACDecoder codec;
    std::vector<uint8_t> packet;
};
uint32_t readBe32(const uint8_t* p) {
    return (uint32_t(p[0]) << 24) | (uint32_t(p[1]) << 16) |
           (uint32_t(p[2]) << 8) | p[3];
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_yos_music_player_usb_decoder_AlacDecoderJni_nativeCreate(
        JNIEnv* env, jclass, jbyteArray cookie) {
    if (!cookie || env->GetArrayLength(cookie) != 24) return 0;
    uint8_t bytes[24];
    env->GetByteArrayRegion(cookie, 0, 24, reinterpret_cast<jbyte*>(bytes));
    if (env->ExceptionCheck()) return 0;
    const uint32_t frames = readBe32(bytes);
    const uint32_t rate = readBe32(bytes + 20);
    if (!frames || frames > 65536 || (bytes[5] != 16 && bytes[5] != 24) ||
        !bytes[9] || bytes[9] > 2 || bytes[4] != 0 || bytes[8] > 31 ||
        !rate || rate > 768000) return 0;
    std::unique_ptr<Decoder> decoder(new (std::nothrow) Decoder());
    if (!decoder || decoder->codec.Init(bytes, sizeof(bytes)) != 0) return 0;
    return reinterpret_cast<jlong>(decoder.release());
}

extern "C" JNIEXPORT jint JNICALL
Java_yos_music_player_usb_decoder_AlacDecoderJni_nativeDecode(
        JNIEnv* env, jclass, jlong handle, jobject input, jint length, jobject output) {
    auto* decoder = reinterpret_cast<Decoder*>(handle);
    auto* in = static_cast<uint8_t*>(env->GetDirectBufferAddress(input));
    auto* out = static_cast<uint8_t*>(env->GetDirectBufferAddress(output));
    if (!decoder || !in || !out || length <= 0 || length > 16 * 1024 * 1024 ||
        env->GetDirectBufferCapacity(input) < length) return -1;
    const auto& config = decoder->codec.mConfig;
    const size_t maxBytes = size_t(config.frameLength) * config.numChannels * (config.bitDepth / 8);
    if (env->GetDirectBufferCapacity(output) < static_cast<jlong>(maxBytes)) return -2;
    // Apple uses word lookahead while parsing the bitstream. Padding is not
    // visible to BitBuffer (end remains the real input length).
    try {
        decoder->packet.resize(static_cast<size_t>(length) + 64);
    } catch (const std::bad_alloc&) { return -3; }
    std::memcpy(decoder->packet.data(), in, length);
    std::memset(decoder->packet.data() + length, 0, 64);
    BitBuffer bits;
    BitBufferInit(&bits, decoder->packet.data(), length);
    uint32_t frames = 0;
    const int32_t status = decoder->codec.Decode(&bits, out,
        config.frameLength, config.numChannels, &frames);
    if (status != 0 || frames > config.frameLength) return -4;
    // The codec writes interleaved native int16 or packed little-endian int24
    // on Android. No float normalization, gain, dither or truncation occurs.
    return static_cast<jint>(frames * config.numChannels * (config.bitDepth / 8));
}

extern "C" JNIEXPORT void JNICALL
Java_yos_music_player_usb_decoder_AlacDecoderJni_nativeRelease(
        JNIEnv*, jclass, jlong handle) {
    delete reinterpret_cast<Decoder*>(handle);
}
