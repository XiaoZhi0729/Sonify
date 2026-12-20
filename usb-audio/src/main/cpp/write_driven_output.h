/**
 * @file write_driven_output.h
 * @brief Unified production write-driven USB Audio isochronous transport over Linux usbdevfs.
 *
 * Key invariants:
 * - Zero double-conversion: callers pass PCM already packed to exact USB subslot bytes.
 * - True bus pacing: packetsPerSecond / packetsPerUrb / numUrbs derived from real USB speed + bInterval.
 * - Zero busy-spinning: uses poll(POLLOUT | POLLERR | POLLHUP) + eventfd for instant stop/flush wakeup.
 * - Honest position: framesCompleted increments ONLY when a URB is actually reaped without cancellation.
 * - Zero per-write heap churn: ring buffers, residual buffer, and merge buffer are pre-allocated/reused.
 */

#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <linux/usbdevice_fs.h>

#define USB_AUDIO_MAX_URBS 96
#define USB_AUDIO_MAX_PACKETS_PER_URB 64
#define USB_AUDIO_MIN_URB_BUFFER_SIZE 4096

struct UrbSlot {
    struct usbdevfs_urb *urb;
    uint8_t *buffer;
    size_t bufferCapacity;
    int dataLength;
    int framesInUrb;
    bool inFlight;
};

struct UsbAudioContext {
    int fd;
    int interfaceId;
    int endpointOut;
    int endpointFeedback;
    int32_t sampleRate;
    int32_t channelCount;
    int32_t subslotBytes;
    int32_t bytesPerFrame;
    int32_t maxPacketSize;
    int32_t feedbackMaxPacketSize;
    int32_t packetsPerSecond;
    int32_t packetsPerUrb;
    int32_t numUrbs;

    int wakeEventFd;

    std::atomic<bool> running;
    std::atomic<bool> fatalError;
    std::atomic<int64_t> framesSubmitted;
    std::atomic<int64_t> framesCompleted;
    std::atomic<int64_t> totalUrbsSubmitted;
    std::atomic<int64_t> totalUrbsReaped;
    std::atomic<int64_t> reapErrors;
    std::atomic<int64_t> badPackets;
    std::atomic<int64_t> shortBytes;

    // Pre-allocated URB ring
    UrbSlot ring[USB_AUDIO_MAX_URBS];
    int submitIdx;
    int urbsInFlight;
    bool ringAllocated;

    // Fractional packet-size accumulator (frames per ISO packet)
    double frameAccumulator;
    double nominalFpp;
    double calibratedFpp;
    uint64_t nominalQ16;
    int feedbackShift;
    int64_t feedbackCount;

    // Residual bytes that did not fill a complete URB (reused, zero per-call malloc)
    uint8_t *residualBuffer;
    size_t residualCapacity;
    int residualBytes;

    // Scratch merge buffer for prepending residualBytes (grown on demand, freed on destroy)
    uint8_t *mergeBuffer;
    size_t mergeCapacity;

    // Continuous async feedback URB
    struct usbdevfs_urb *feedbackUrb;
    uint8_t feedbackBuffer[8];
    bool feedbackInFlight;
};
