/**
 * @file write_driven_output.cpp
 * @brief Unified write-driven Linux usbdevfs isochronous audio output engine.
 */

#include "write_driven_output.h"

#include <jni.h>
#include <android/log.h>
#include <cerrno>
#include <climits>
#include <cmath>
#include <cstdarg>
#include <cstdlib>
#include <cstring>
#include <new>
#include <poll.h>
#include <pthread.h>
#include <sys/eventfd.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>
#include <linux/usbdevice_fs.h>

#ifndef USBDEVFS_URB_ISO_ASAP
#define USBDEVFS_URB_ISO_ASAP 0x02
#endif

#define TAG "UsbAudioOutput"

// ── Diagnostic Ring Log ──────────────────────────────────────────────────

#define USB_LOG_LINES 300
#define USB_LOG_LINE_LEN 200
static char usbLogRing[USB_LOG_LINES][USB_LOG_LINE_LEN];
static int usbLogHead = 0;
static int usbLogCount = 0;
static pthread_mutex_t usbLogMutex = PTHREAD_MUTEX_INITIALIZER;

static void usbLog(const char *fmt, ...) {
    char line[USB_LOG_LINE_LEN];
    va_list args;
    va_start(args, fmt);
    vsnprintf(line, sizeof(line), fmt, args);
    va_end(args);
    struct timespec ts {};
    clock_gettime(CLOCK_REALTIME, &ts);
    struct tm tmBuf {};
    char stamp[16];
    strftime(stamp, sizeof(stamp), "%H:%M:%S", localtime_r(&ts.tv_sec, &tmBuf));
    pthread_mutex_lock(&usbLogMutex);
    snprintf(usbLogRing[usbLogHead], USB_LOG_LINE_LEN, "%s.%03ld %s",
             stamp, ts.tv_nsec / 1000000L, line);
    usbLogHead = (usbLogHead + 1) % USB_LOG_LINES;
    if (usbLogCount < USB_LOG_LINES) usbLogCount++;
    pthread_mutex_unlock(&usbLogMutex);
}

#define LOGI(...) do { __android_log_print(ANDROID_LOG_INFO,  TAG, __VA_ARGS__); usbLog(__VA_ARGS__); } while (0)
#define LOGW(...) do { __android_log_print(ANDROID_LOG_WARN,  TAG, __VA_ARGS__); usbLog(__VA_ARGS__); } while (0)
#define LOGE(...) do { __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__); usbLog(__VA_ARGS__); } while (0)

static int64_t monotonicMs() {
    struct timespec ts {};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1000LL + ts.tv_nsec / 1000000LL;
}

static void drainEventFd(int efd) {
    if (efd < 0) return;
    uint64_t val = 0;
    while (read(efd, &val, sizeof(val)) > 0) {
        // drain all pending wake tokens
    }
}

static void signalEventFd(int efd) {
    if (efd < 0) return;
    uint64_t one = 1;
    ssize_t ignored = write(efd, &one, sizeof(one));
    (void)ignored;
}

// ── Ring Allocation ──────────────────────────────────────────────────────

static bool allocRing(UsbAudioContext *ctx) {
    size_t urbStructSize = sizeof(struct usbdevfs_urb) +
                           static_cast<size_t>(ctx->packetsPerUrb) * sizeof(struct usbdevfs_iso_packet_desc);
    size_t bufSize = static_cast<size_t>(ctx->maxPacketSize) * static_cast<size_t>(ctx->packetsPerUrb);
    if (bufSize < USB_AUDIO_MIN_URB_BUFFER_SIZE) bufSize = USB_AUDIO_MIN_URB_BUFFER_SIZE;

    for (int i = 0; i < ctx->numUrbs; i++) {
        ctx->ring[i].urb = static_cast<struct usbdevfs_urb *>(calloc(1, urbStructSize));
        ctx->ring[i].buffer = static_cast<uint8_t *>(malloc(bufSize));
        ctx->ring[i].bufferCapacity = bufSize;
        ctx->ring[i].dataLength = 0;
        ctx->ring[i].framesInUrb = 0;
        ctx->ring[i].inFlight = false;
        if (!ctx->ring[i].urb || !ctx->ring[i].buffer) {
            LOGE("allocRing: OOM at slot %d", i);
            for (int j = 0; j <= i; j++) {
                free(ctx->ring[j].urb);
                free(ctx->ring[j].buffer);
                ctx->ring[j].urb = nullptr;
                ctx->ring[j].buffer = nullptr;
            }
            return false;
        }
    }

    ctx->residualCapacity = bufSize;
    ctx->residualBuffer = static_cast<uint8_t *>(malloc(bufSize));
    ctx->residualBytes = 0;
    if (!ctx->residualBuffer) {
        LOGE("allocRing: OOM allocating residualBuffer (%zu bytes)", bufSize);
        for (int i = 0; i < ctx->numUrbs; i++) {
            free(ctx->ring[i].urb);
            free(ctx->ring[i].buffer);
            ctx->ring[i].urb = nullptr;
            ctx->ring[i].buffer = nullptr;
        }
        return false;
    }

    ctx->ringAllocated = true;
    return true;
}

static void freeRing(UsbAudioContext *ctx) {
    if (ctx->ringAllocated) {
        for (int i = 0; i < ctx->numUrbs; i++) {
            free(ctx->ring[i].urb);
            free(ctx->ring[i].buffer);
            ctx->ring[i].urb = nullptr;
            ctx->ring[i].buffer = nullptr;
            ctx->ring[i].inFlight = false;
        }
        ctx->ringAllocated = false;
    }
    free(ctx->residualBuffer);
    ctx->residualBuffer = nullptr;
    ctx->residualCapacity = 0;
    ctx->residualBytes = 0;

    free(ctx->mergeBuffer);
    ctx->mergeBuffer = nullptr;
    ctx->mergeCapacity = 0;
}

// ── Async Feedback Endpoint (Linux shift-normalized 3B/4B) ───────────────

static bool allocFeedbackUrb(UsbAudioContext *ctx) {
    size_t sz = sizeof(struct usbdevfs_urb) + sizeof(struct usbdevfs_iso_packet_desc);
    ctx->feedbackUrb = static_cast<struct usbdevfs_urb *>(calloc(1, sz));
    if (!ctx->feedbackUrb) return false;
    ctx->feedbackInFlight = false;
    memset(ctx->feedbackBuffer, 0, sizeof(ctx->feedbackBuffer));
    return true;
}

static bool submitFeedbackUrb(UsbAudioContext *ctx) {
    if (ctx->endpointFeedback <= 0 || !ctx->feedbackUrb || ctx->feedbackInFlight) {
        return false;
    }
    int fbLen = ctx->feedbackMaxPacketSize;
    if (fbLen < 3) fbLen = 3;
    if (fbLen > static_cast<int>(sizeof(ctx->feedbackBuffer))) {
        fbLen = static_cast<int>(sizeof(ctx->feedbackBuffer));
    }

    struct usbdevfs_urb *u = ctx->feedbackUrb;
    size_t sz = sizeof(struct usbdevfs_urb) + sizeof(struct usbdevfs_iso_packet_desc);
    memset(u, 0, sz);
    u->type = USBDEVFS_URB_TYPE_ISO;
    u->flags = USBDEVFS_URB_ISO_ASAP;
    u->endpoint = static_cast<unsigned char>(ctx->endpointFeedback);
    u->buffer = ctx->feedbackBuffer;
    u->buffer_length = fbLen;
    u->number_of_packets = 1;
    u->iso_frame_desc[0].length = static_cast<unsigned>(fbLen);
    u->usercontext = reinterpret_cast<void *>(static_cast<intptr_t>(-1));

    if (ioctl(ctx->fd, USBDEVFS_SUBMITURB, u) < 0) {
        LOGW("submitFeedbackUrb(ep=0x%02x, len=%d) failed errno=%d (%s)",
             ctx->endpointFeedback, fbLen, errno, strerror(errno));
        return false;
    }
    ctx->feedbackInFlight = true;
    return true;
}

/**
 * Decodes 3-byte (10.14 full-speed) or 4-byte (16.16 high-speed, or bInterval-scaled)
 * async feedback using Linux snd_usb_handle_sync_urb octave shift-normalization.
 */
static void handleFeedbackCompletion(UsbAudioContext *ctx) {
    ctx->feedbackInFlight = false;
    ctx->feedbackCount++;

    const auto &desc = ctx->feedbackUrb->iso_frame_desc[0];
    if (ctx->feedbackUrb->status == 0 && desc.status == 0 && desc.actual_length >= 3) {
        const uint8_t *fb = ctx->feedbackBuffer;
        bool threeBytes = (desc.actual_length == 3);
        uint64_t wire = 0;
        if (threeBytes) {
            wire = (static_cast<uint64_t>(fb[0]) |
                    (static_cast<uint64_t>(fb[1]) << 8) |
                    (static_cast<uint64_t>(fb[2]) << 16)) & 0x00FFFFFFULL;
        } else {
            wire = (static_cast<uint64_t>(fb[0]) |
                    (static_cast<uint64_t>(fb[1]) << 8) |
                    (static_cast<uint64_t>(fb[2]) << 16) |
                    (static_cast<uint64_t>(fb[3]) << 24)) & 0x0FFFFFFFULL;
        }

        if (wire > 0 && ctx->nominalQ16 > 0) {
            int shift = ctx->feedbackShift;
            uint64_t q16 = 0;
            if (shift == INT_MIN) {
                uint64_t v = wire;
                shift = 0;
                uint64_t lowWindow = ctx->nominalQ16 - ctx->nominalQ16 / 4;
                uint64_t highWindow = ctx->nominalQ16 + ctx->nominalQ16 / 2;
                while (v < lowWindow && shift < 16) {
                    v <<= 1;
                    shift++;
                }
                while (v > highWindow && shift > -16) {
                    v >>= 1;
                    shift--;
                }
                q16 = v;
            } else {
                q16 = (shift >= 0) ? (wire << shift) : (wire >> (-shift));
            }

            // Accept within +-2% of nominal and within endpoint maxPacketSize
            double fpp = static_cast<double>(q16) / 65536.0;
            double maxFpp = static_cast<double>(ctx->maxPacketSize / ctx->bytesPerFrame);
            if (fpp > ctx->nominalFpp * 0.98 && fpp < ctx->nominalFpp * 1.02 && fpp <= maxFpp) {
                if (ctx->feedbackShift == INT_MIN) {
                    ctx->feedbackShift = shift;
                    ctx->calibratedFpp = fpp;
                    LOGI("Feedback locked: len=%u shift=%d fpp=%.4f (%.1f Hz, nominal=%.4f)",
                         desc.actual_length, shift, fpp, fpp * ctx->packetsPerSecond, ctx->nominalFpp);
                } else {
                    // Light EMA smoothing to avoid single-packet jitter
                    ctx->calibratedFpp = ctx->calibratedFpp * 0.75 + fpp * 0.25;
                }
            } else {
                ctx->feedbackShift = INT_MIN;
            }
        }
    }

    if (ctx->running.load(std::memory_order_acquire)) {
        submitFeedbackUrb(ctx);
    }
}

// ── ISO URB Submission & Reap ────────────────────────────────────────────

static int findFreeSlot(UsbAudioContext *ctx) {
    for (int i = 0; i < ctx->numUrbs; i++) {
        int idx = (ctx->submitIdx + i) % ctx->numUrbs;
        if (!ctx->ring[idx].inFlight) {
            return idx;
        }
    }
    return -1;
}

static int findSlotForUrb(UsbAudioContext *ctx, const struct usbdevfs_urb *reaped) {
    intptr_t hint = reinterpret_cast<intptr_t>(reaped->usercontext);
    if (hint >= 0 && hint < ctx->numUrbs && ctx->ring[hint].urb == reaped) {
        return static_cast<int>(hint);
    }
    for (int i = 0; i < ctx->numUrbs; i++) {
        if (ctx->ring[i].urb == reaped) {
            return i;
        }
    }
    return -1;
}

static int submitRingUrb(UsbAudioContext *ctx, int slotIdx, const int *pktSizes,
                         int numPackets, int totalBytes, int totalFrames) {
    UrbSlot *slot = &ctx->ring[slotIdx];
    struct usbdevfs_urb *u = slot->urb;

    size_t clearSize = sizeof(struct usbdevfs_urb) +
                       static_cast<size_t>(ctx->packetsPerUrb) * sizeof(struct usbdevfs_iso_packet_desc);
    memset(u, 0, clearSize);

    u->type = USBDEVFS_URB_TYPE_ISO;
    u->flags = USBDEVFS_URB_ISO_ASAP;
    u->endpoint = static_cast<unsigned char>(ctx->endpointOut);
    u->buffer = slot->buffer;
    u->buffer_length = totalBytes;
    u->number_of_packets = numPackets;
    u->usercontext = reinterpret_cast<void *>(static_cast<intptr_t>(slotIdx));
    for (int i = 0; i < numPackets; i++) {
        u->iso_frame_desc[i].length = static_cast<unsigned>(pktSizes[i]);
    }

    slot->dataLength = totalBytes;
    slot->framesInUrb = totalFrames;

    int ret = ioctl(ctx->fd, USBDEVFS_SUBMITURB, u);
    if (ret < 0) {
        LOGE("SUBMITURB failed slot=%d ep=0x%02x bytes=%d pkts=%d errno=%d (%s)",
             slotIdx, ctx->endpointOut, totalBytes, numPackets, errno, strerror(errno));
        return -1;
    }

    slot->inFlight = true;
    ctx->submitIdx = (slotIdx + 1) % ctx->numUrbs;
    ctx->urbsInFlight++;
    ctx->totalUrbsSubmitted.fetch_add(1, std::memory_order_relaxed);
    ctx->framesSubmitted.fetch_add(totalFrames, std::memory_order_release);
    return 0;
}

static int processReapedAudioUrb(UsbAudioContext *ctx, struct usbdevfs_urb *reaped) {
    int slotIdx = findSlotForUrb(ctx, reaped);
    if (slotIdx < 0) {
        // Stale completion from a prior stream on the same fd; ignore safely.
        return 1;
    }

    UrbSlot *slot = &ctx->ring[slotIdx];
    int completedFrames = slot->framesInUrb;
    if (slot->inFlight) {
        slot->inFlight = false;
        if (ctx->urbsInFlight > 0) ctx->urbsInFlight--;
    }
    slot->framesInUrb = 0;
    ctx->totalUrbsReaped.fetch_add(1, std::memory_order_relaxed);

    if (reaped->status == -ENODEV || reaped->status == -ESHUTDOWN) {
        LOGE("Reaped audio URB slot=%d fatal status=%d", slotIdx, reaped->status);
        ctx->reapErrors.fetch_add(1, std::memory_order_relaxed);
        return -1;
    }

    int bad = 0;
    int64_t shortB = 0;
    int np = reaped->number_of_packets;
    if (np > ctx->packetsPerUrb) np = ctx->packetsPerUrb;
    for (int p = 0; p < np; p++) {
        const auto &d = reaped->iso_frame_desc[p];
        if (d.status != 0 || d.actual_length != d.length) {
            bad++;
            if (d.length > d.actual_length) {
                shortB += static_cast<int64_t>(d.length - d.actual_length);
            }
        }
    }
    if (bad > 0) {
        ctx->badPackets.fetch_add(bad, std::memory_order_relaxed);
        ctx->shortBytes.fetch_add(shortB, std::memory_order_relaxed);
    }

    // Credit frames ONLY when the URB actually completed (not cancelled via DISCARDURB)
    if (reaped->status == 0) {
        ctx->framesCompleted.fetch_add(completedFrames, std::memory_order_release);
    }
    return 0;
}

/**
 * Wait for and reap one audio URB using poll(POLLOUT | POLLERR | POLLHUP) + eventfd.
 * Linux usbdevfs signals completed URBs with POLLOUT (never POLLIN).
 *
 * @param respectWakeFd  If true, abort immediately when wakeEventFd is signalled (stop/flush).
 * @return  0 = audio URB reaped
 *         -1 = fatal I/O / disconnect error
 *         -2 = timeout
 *         -3 = cancelled via wakeEventFd / running=false
 */
static int reapOneAudioUrb(UsbAudioContext *ctx, int timeoutMs, bool respectWakeFd) {
    const int64_t deadlineMs = monotonicMs() + timeoutMs;

    while (true) {
        // First drain any already-completed URB without syscall overhead of poll()
        while (true) {
            struct usbdevfs_urb *c = nullptr;
            int ret = ioctl(ctx->fd, USBDEVFS_REAPURBNDELAY, &c);
            if (ret == 0 && c != nullptr) {
                if (c == ctx->feedbackUrb) {
                    handleFeedbackCompletion(ctx);
                    continue;
                }
                int res = processReapedAudioUrb(ctx, c);
                if (res == 0) return 0;   // audio URB reaped
                if (res < 0) return -1;   // fatal status
                continue;                 // stale URB from previous session, keep reaping
            }
            if (ret < 0) {
                int err = errno;
                if (err == EAGAIN) break;
                if (err == EINTR) continue;
                LOGE("REAPURBNDELAY failed errno=%d (%s)", err, strerror(err));
                ctx->reapErrors.fetch_add(1, std::memory_order_relaxed);
                return -1;
            }
            break;
        }

        if (respectWakeFd && !ctx->running.load(std::memory_order_acquire)) {
            return -3;
        }

        int64_t remain = deadlineMs - monotonicMs();
        if (remain <= 0) return -2;

        struct pollfd pfds[2] {};
        pfds[0].fd = ctx->fd;
        pfds[0].events = POLLOUT; // Linux usbdev_poll signals async_completed with EPOLLOUT
        nfds_t nfds = 1;
        if (respectWakeFd && ctx->wakeEventFd >= 0) {
            pfds[1].fd = ctx->wakeEventFd;
            pfds[1].events = POLLIN;
            nfds = 2;
        }

        int pr = poll(pfds, nfds, static_cast<int>(remain));
        if (pr < 0) {
            if (errno == EINTR) continue;
            LOGE("poll failed errno=%d (%s)", errno, strerror(errno));
            return -1;
        }
        if (pr == 0) return -2;

        if (nfds == 2 && (pfds[1].revents & POLLIN)) {
            drainEventFd(ctx->wakeEventFd);
            return -3;
        }
        if (pfds[0].revents & (POLLERR | POLLHUP | POLLNVAL)) {
            LOGE("poll(usbfs) device disconnected revents=0x%x", pfds[0].revents);
            ctx->reapErrors.fetch_add(1, std::memory_order_relaxed);
            return -1;
        }
        // POLLOUT ready -> loop back to REAPURBNDELAY
    }
}

/**
 * Drain all in-flight audio and feedback URBs.
 * @param discardImmediately  true for seek/stop (fast cancel); false for clean pause/EOS tail.
 */
static int drainAllUrbs(UsbAudioContext *ctx, bool discardImmediately) {
    int drained = 0;
    int initialInFlight = ctx->urbsInFlight;

    // 1. Discard feedback URB first so it won't keep resubmitting
    if (ctx->feedbackInFlight && ctx->feedbackUrb) {
        ioctl(ctx->fd, USBDEVFS_DISCARDURB, ctx->feedbackUrb);
        int64_t fbDeadline = monotonicMs() + 50;
        while (ctx->feedbackInFlight && monotonicMs() < fbDeadline) {
            struct usbdevfs_urb *c = nullptr;
            int ret = ioctl(ctx->fd, USBDEVFS_REAPURBNDELAY, &c);
            if (ret == 0 && c != nullptr) {
                if (c == ctx->feedbackUrb) {
                    ctx->feedbackInFlight = false;
                    break;
                }
                if (processReapedAudioUrb(ctx, c) == 0) drained++;
            } else if (ret < 0 && errno != EAGAIN && errno != EINTR) {
                ctx->feedbackInFlight = false;
                break;
            } else {
                struct pollfd pfd { ctx->fd, POLLOUT, 0 };
                poll(&pfd, 1, 10);
            }
        }
        ctx->feedbackInFlight = false;
    }

    // 2. Optionally reap audio URBs naturally (clean pause / EOS tail)
    if (!discardImmediately) {
        while (ctx->urbsInFlight > 0) {
            int r = reapOneAudioUrb(ctx, 200, false);
            if (r == 0) {
                drained++;
            } else {
                break;
            }
        }
    }

    // 3. Discard any remaining in-flight URBs and reap all cancellations
    if (ctx->urbsInFlight > 0) {
        int discarded = 0;
        for (int i = 0; i < ctx->numUrbs; i++) {
            if (ctx->ring[i].inFlight && ctx->ring[i].urb) {
                ioctl(ctx->fd, USBDEVFS_DISCARDURB, ctx->ring[i].urb);
                discarded++;
            }
        }
        int64_t deadline = monotonicMs() + 300;
        while (ctx->urbsInFlight > 0 && monotonicMs() < deadline) {
            int r = reapOneAudioUrb(ctx, 50, false);
            if (r == 0) {
                drained++;
            } else if (r == -1) {
                break;
            }
        }
        if (ctx->urbsInFlight > 0) {
            LOGW("drainAllUrbs: %d URBs remained after discard=%d drained=%d",
                 ctx->urbsInFlight, discarded, drained);
        }
    }

    // 4. Flush any stray completion already queued on the fd
    for (int i = 0; i < 16; i++) {
        struct usbdevfs_urb *c = nullptr;
        if (ioctl(ctx->fd, USBDEVFS_REAPURBNDELAY, &c) == 0 && c != nullptr) {
            drained++;
        } else {
            break;
        }
    }

    for (int i = 0; i < ctx->numUrbs; i++) {
        ctx->ring[i].inFlight = false;
        ctx->ring[i].framesInUrb = 0;
    }
    ctx->urbsInFlight = 0;
    ctx->submitIdx = 0;

    if (initialInFlight > 0) {
        LOGI("drainAllUrbs(discard=%d): drained=%d/%d completed=%lld",
             discardImmediately ? 1 : 0, drained, initialInFlight,
             static_cast<long long>(ctx->framesCompleted.load()));
    }
    return drained;
}

// ── Write-Driven Packed PCM Submission ───────────────────────────────────

static bool submitPackedPcm(UsbAudioContext *ctx, const uint8_t *pcmData, int totalBytes) {
    if (!ctx || !ctx->running.load(std::memory_order_acquire) || totalBytes <= 0) {
        return ctx && ctx->running.load(std::memory_order_acquire);
    }

    const uint8_t *data = pcmData;
    int dataLen = totalBytes;

    if (ctx->residualBytes > 0) {
        size_t needed = static_cast<size_t>(ctx->residualBytes) + static_cast<size_t>(totalBytes);
        if (ctx->mergeCapacity < needed) {
            uint8_t *grown = static_cast<uint8_t *>(realloc(ctx->mergeBuffer, needed));
            if (!grown) {
                LOGE("submitPackedPcm: OOM growing mergeBuffer to %zu", needed);
                return false;
            }
            ctx->mergeBuffer = grown;
            ctx->mergeCapacity = needed;
        }
        memcpy(ctx->mergeBuffer, ctx->residualBuffer, static_cast<size_t>(ctx->residualBytes));
        memcpy(ctx->mergeBuffer + ctx->residualBytes, pcmData, static_cast<size_t>(totalBytes));
        data = ctx->mergeBuffer;
        dataLen = static_cast<int>(needed);
        ctx->residualBytes = 0;
    }

    const int maxFramesPerPacket = ctx->maxPacketSize / ctx->bytesPerFrame;
    if (maxFramesPerPacket <= 0) {
        LOGE("submitPackedPcm: invalid maxPacketSize=%d for bytesPerFrame=%d",
             ctx->maxPacketSize, ctx->bytesPerFrame);
        ctx->fatalError.store(true, std::memory_order_release);
        ctx->running.store(false, std::memory_order_release);
        return false;
    }

    int offset = 0;
    int pktSizes[USB_AUDIO_MAX_PACKETS_PER_URB];

    while (offset < dataLen && ctx->running.load(std::memory_order_acquire)) {
        // Save accumulator before planning this URB so short-URB deferral has ZERO phase drift
        const double savedAccumulator = ctx->frameAccumulator;
        const double fpp = ctx->calibratedFpp;

        int numPackets = 0;
        int urbBytes = 0;
        int urbFrames = 0;

        for (int p = 0; p < ctx->packetsPerUrb; p++) {
            int remaining = dataLen - offset - urbBytes;
            if (remaining <= 0) break;

            ctx->frameAccumulator += fpp;
            int frames = static_cast<int>(ctx->frameAccumulator);
            ctx->frameAccumulator -= frames;

            if (frames < 1) frames = 1;
            if (frames > maxFramesPerPacket) {
                ctx->frameAccumulator += static_cast<double>(frames - maxFramesPerPacket);
                frames = maxFramesPerPacket;
            }
            int pktBytes = frames * ctx->bytesPerFrame;
            if (pktBytes > remaining) {
                // Not enough PCM for a full packet; defer entire partial URB to next write
                break;
            }

            pktSizes[p] = pktBytes;
            urbBytes += pktBytes;
            urbFrames += frames;
            numPackets++;
        }

        // Never submit short URBs (< full packetsPerUrb): hold leftover in residualBuffer
        if (numPackets < ctx->packetsPerUrb || urbBytes <= 0) {
            ctx->frameAccumulator = savedAccumulator;
            break;
        }

        // Backpressure: wait for an in-flight URB to complete when ring is full
        if (ctx->urbsInFlight >= ctx->numUrbs) {
            int r = reapOneAudioUrb(ctx, 500, true);
            if (r == -3) {
                // Clean stop or flush wakeup; not an error
                ctx->frameAccumulator = savedAccumulator;
                return true;
            }
            if (r < 0) {
                LOGE("submitPackedPcm: reap failed (%d), inflight=%d submitted=%lld reaped=%lld",
                     r, ctx->urbsInFlight,
                     static_cast<long long>(ctx->totalUrbsSubmitted.load()),
                     static_cast<long long>(ctx->totalUrbsReaped.load()));
                ctx->fatalError.store(true, std::memory_order_release);
                ctx->running.store(false, std::memory_order_release);
                drainAllUrbs(ctx, true);
                return false;
            }
        }

        int slotIdx = findFreeSlot(ctx);
        if (slotIdx < 0) {
            LOGE("submitPackedPcm: no free URB slot (inflight=%d/%d)", ctx->urbsInFlight, ctx->numUrbs);
            ctx->fatalError.store(true, std::memory_order_release);
            ctx->running.store(false, std::memory_order_release);
            return false;
        }

        UrbSlot *slot = &ctx->ring[slotIdx];
        if (static_cast<size_t>(urbBytes) > slot->bufferCapacity) {
            LOGE("submitPackedPcm: urbBytes=%d exceeds slot capacity=%zu", urbBytes, slot->bufferCapacity);
            ctx->fatalError.store(true, std::memory_order_release);
            ctx->running.store(false, std::memory_order_release);
            return false;
        }
        memcpy(slot->buffer, data + offset, static_cast<size_t>(urbBytes));

        if (submitRingUrb(ctx, slotIdx, pktSizes, numPackets, urbBytes, urbFrames) < 0) {
            ctx->fatalError.store(true, std::memory_order_release);
            ctx->running.store(false, std::memory_order_release);
            drainAllUrbs(ctx, true);
            return false;
        }

        offset += urbBytes;
    }

    int leftover = dataLen - offset;
    if (leftover > 0 && ctx->running.load(std::memory_order_acquire)) {
        if (static_cast<size_t>(leftover) <= ctx->residualCapacity) {
            memcpy(ctx->residualBuffer, data + offset, static_cast<size_t>(leftover));
            ctx->residualBytes = leftover;
        } else {
            LOGW("submitPackedPcm: dropping oversized leftover %d > %zu", leftover, ctx->residualCapacity);
        }
    }
    return !ctx->fatalError.load(std::memory_order_acquire);
}

// ── JNI Entry Points ─────────────────────────────────────────────────────

extern "C" {

JNIEXPORT jlong JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeCreate(
        JNIEnv *, jobject,
        jint fd, jint interfaceId, jint endpointOut, jint endpointFeedback,
        jint sampleRate, jint channelCount, jint subslotBytes,
        jint maxPacketSize, jint feedbackMaxPacketSize,
        jint packetsPerSecond, jint packetsPerUrb, jint numUrbs) {
    if (fd < 0 || sampleRate <= 0 || channelCount <= 0 || subslotBytes < 2 || subslotBytes > 4 ||
        maxPacketSize <= 0 || packetsPerSecond <= 0) {
        LOGE("nativeCreate: invalid args fd=%d rate=%d ch=%d subslot=%d maxPkt=%d pps=%d",
             fd, sampleRate, channelCount, subslotBytes, maxPacketSize, packetsPerSecond);
        return 0;
    }

    int clampedPkts = packetsPerUrb;
    if (clampedPkts < 1) clampedPkts = 1;
    if (clampedPkts > USB_AUDIO_MAX_PACKETS_PER_URB) clampedPkts = USB_AUDIO_MAX_PACKETS_PER_URB;

    int clampedUrbs = numUrbs;
    if (clampedUrbs < 2) clampedUrbs = 2;
    if (clampedUrbs > USB_AUDIO_MAX_URBS) clampedUrbs = USB_AUDIO_MAX_URBS;

    auto *ctx = new(std::nothrow) UsbAudioContext();
    if (!ctx) return 0;
    memset(ctx, 0, sizeof(UsbAudioContext));

    ctx->fd = fd;
    ctx->interfaceId = interfaceId;
    ctx->endpointOut = endpointOut;
    ctx->endpointFeedback = endpointFeedback;
    ctx->sampleRate = sampleRate;
    ctx->channelCount = channelCount;
    ctx->subslotBytes = subslotBytes;
    ctx->bytesPerFrame = channelCount * subslotBytes;
    ctx->maxPacketSize = maxPacketSize;
    ctx->feedbackMaxPacketSize = feedbackMaxPacketSize > 0 ? feedbackMaxPacketSize : (packetsPerSecond > 1000 ? 4 : 3);
    ctx->packetsPerSecond = packetsPerSecond;
    ctx->packetsPerUrb = clampedPkts;
    ctx->numUrbs = clampedUrbs;

    ctx->wakeEventFd = eventfd(0, EFD_NONBLOCK | EFD_CLOEXEC);
    ctx->running.store(false);
    ctx->fatalError.store(false);
    ctx->framesSubmitted.store(0);
    ctx->framesCompleted.store(0);
    ctx->totalUrbsSubmitted.store(0);
    ctx->totalUrbsReaped.store(0);
    ctx->reapErrors.store(0);
    ctx->badPackets.store(0);
    ctx->shortBytes.store(0);

    ctx->nominalFpp = static_cast<double>(sampleRate) / static_cast<double>(packetsPerSecond);
    ctx->calibratedFpp = ctx->nominalFpp;
    ctx->nominalQ16 = ((static_cast<uint64_t>(sampleRate) << 16) + static_cast<uint64_t>(packetsPerSecond / 2)) /
                      static_cast<uint64_t>(packetsPerSecond);
    ctx->feedbackShift = INT_MIN;
    ctx->feedbackCount = 0;

    if (!allocRing(ctx) || !allocFeedbackUrb(ctx)) {
        if (ctx->wakeEventFd >= 0) close(ctx->wakeEventFd);
        free(ctx->feedbackUrb);
        freeRing(ctx);
        delete ctx;
        return 0;
    }

    LOGI("Create: fd=%d ep=0x%02x fb=0x%02x(%dB) rate=%d ch=%d subslot=%d maxPkt=%d pps=%d ring=%dx%dpkt",
         fd, endpointOut, endpointFeedback, ctx->feedbackMaxPacketSize,
         sampleRate, channelCount, subslotBytes, maxPacketSize,
         packetsPerSecond, clampedUrbs, clampedPkts);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jboolean JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeStart(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return JNI_FALSE;

    drainEventFd(ctx->wakeEventFd);
    ctx->fatalError.store(false, std::memory_order_release);
    ctx->framesSubmitted.store(0, std::memory_order_release);
    ctx->framesCompleted.store(0, std::memory_order_release);
    ctx->submitIdx = 0;
    ctx->urbsInFlight = 0;
    ctx->frameAccumulator = 0.0;
    ctx->calibratedFpp = ctx->nominalFpp;
    ctx->feedbackShift = INT_MIN;
    ctx->residualBytes = 0;
    ctx->running.store(true, std::memory_order_release);

    if (ctx->endpointFeedback > 0) {
        submitFeedbackUrb(ctx);
    }

    LOGI("Start: rate=%d pps=%d fpp=%.4f ring=%dx%dpkt fb=%s",
         ctx->sampleRate, ctx->packetsPerSecond, ctx->nominalFpp,
         ctx->numUrbs, ctx->packetsPerUrb,
         ctx->feedbackInFlight ? "active" : "none");
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeWritePacked(
        JNIEnv *env, jobject, jlong h, jbyteArray pcm, jint offset, jint length) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx || !ctx->running.load(std::memory_order_acquire)) return JNI_FALSE;
    if (length <= 0 || offset < 0) return JNI_TRUE;

    jsize arrLen = env->GetArrayLength(pcm);
    if (offset + length > arrLen) return JNI_FALSE;

    jbyte *raw = env->GetByteArrayElements(pcm, nullptr);
    if (!raw) return JNI_FALSE;

    bool ok = submitPackedPcm(ctx, reinterpret_cast<const uint8_t *>(raw + offset), length);
    env->ReleaseByteArrayElements(pcm, raw, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeWakeForStop(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return;
    ctx->running.store(false, std::memory_order_release);
    signalEventFd(ctx->wakeEventFd);
}

JNIEXPORT void JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeWakeOnly(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return;
    signalEventFd(ctx->wakeEventFd);
}

/**
 * Pause drain: called ONLY from the streaming thread when pausing.
 * Lets in-flight URBs complete naturally (zero pop), clears partial URB residual,
 * and preserves framesCompleted/framesSubmitted for seamless resume.
 */
JNIEXPORT jint JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeDrainForPause(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return 0;
    int drained = drainAllUrbs(ctx, false);
    ctx->residualBytes = 0;
    ctx->frameAccumulator = 0.0;
    drainEventFd(ctx->wakeEventFd);
    return drained;
}

/**
 * Resume after pause: called ONLY from the streaming thread before feeding new PCM.
 */
JNIEXPORT void JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeResumeFromPause(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return;
    drainEventFd(ctx->wakeEventFd);
    if (ctx->running.load(std::memory_order_acquire) && ctx->endpointFeedback > 0 && !ctx->feedbackInFlight) {
        submitFeedbackUrb(ctx);
    }
}

/**
 * Seek / flush drain: called ONLY from the streaming thread.
 * Fast-discards in-flight URBs, resets counters & residual, keeps USB interface/clock alive!
 */
JNIEXPORT jint JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeFlushAndDrain(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return 0;
    int drained = drainAllUrbs(ctx, true);
    ctx->frameAccumulator = 0.0;
    ctx->residualBytes = 0;
    ctx->framesSubmitted.store(0, std::memory_order_release);
    ctx->framesCompleted.store(0, std::memory_order_release);
    drainEventFd(ctx->wakeEventFd);
    if (ctx->running.load(std::memory_order_acquire) && ctx->endpointFeedback > 0 && !ctx->feedbackInFlight) {
        submitFeedbackUrb(ctx);
    }
    return drained;
}

/**
 * Drain remaining URBs naturally at End-Of-Stream (called from streaming thread).
 */
JNIEXPORT jint JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeDrainEos(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return 0;
    int drained = drainAllUrbs(ctx, false);
    ctx->residualBytes = 0;
    return drained;
}

JNIEXPORT void JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeDestroy(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return;
    ctx->running.store(false, std::memory_order_release);
    signalEventFd(ctx->wakeEventFd);
    if (ctx->urbsInFlight > 0 || ctx->feedbackInFlight) {
        drainAllUrbs(ctx, true);
    }
    if (ctx->wakeEventFd >= 0) {
        close(ctx->wakeEventFd);
        ctx->wakeEventFd = -1;
    }
    freeRing(ctx);
    free(ctx->feedbackUrb);
    ctx->feedbackUrb = nullptr;
    LOGI("Destroy: submitted=%lld completed=%lld urbs=%lld/%lld badPkt=%lld",
         static_cast<long long>(ctx->framesSubmitted.load()),
         static_cast<long long>(ctx->framesCompleted.load()),
         static_cast<long long>(ctx->totalUrbsSubmitted.load()),
         static_cast<long long>(ctx->totalUrbsReaped.load()),
         static_cast<long long>(ctx->badPackets.load()));
    delete ctx;
}

JNIEXPORT jboolean JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeIsHealthy(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return JNI_FALSE;
    return (!ctx->fatalError.load(std::memory_order_acquire)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeGetFramesCompleted(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return 0;
    return static_cast<jlong>(ctx->framesCompleted.load(std::memory_order_acquire));
}

JNIEXPORT jlong JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeGetFramesSubmitted(JNIEnv *, jobject, jlong h) {
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (!ctx) return 0;
    return static_cast<jlong>(ctx->framesSubmitted.load(std::memory_order_acquire));
}

JNIEXPORT jlongArray JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeGetStats(JNIEnv *env, jobject, jlong h) {
    jlongArray arr = env->NewLongArray(7);
    if (!arr) return nullptr;
    jlong vals[7] = {0, 0, 0, 0, 0, 0, 0};
    auto *ctx = reinterpret_cast<UsbAudioContext *>(h);
    if (ctx) {
        vals[0] = ctx->totalUrbsSubmitted.load(std::memory_order_relaxed);
        vals[1] = ctx->totalUrbsReaped.load(std::memory_order_relaxed);
        vals[2] = ctx->reapErrors.load(std::memory_order_relaxed);
        vals[3] = ctx->badPackets.load(std::memory_order_relaxed);
        vals[4] = ctx->shortBytes.load(std::memory_order_relaxed);
        vals[5] = ctx->feedbackCount;
        vals[6] = static_cast<jlong>(llround(ctx->calibratedFpp * ctx->packetsPerSecond));
    }
    env->SetLongArrayRegion(arr, 0, 7, vals);
    return arr;
}

JNIEXPORT jstring JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeGetRecentLogs(JNIEnv *env, jclass) {
    pthread_mutex_lock(&usbLogMutex);
    size_t total = 1;
    for (int k = 0; k < usbLogCount; k++) {
        int idx = (usbLogHead - usbLogCount + k + USB_LOG_LINES) % USB_LOG_LINES;
        total += strlen(usbLogRing[idx]) + 1;
    }
    char *buf = static_cast<char *>(malloc(total));
    if (buf) {
        buf[0] = '\0';
        for (int k = 0; k < usbLogCount; k++) {
            int idx = (usbLogHead - usbLogCount + k + USB_LOG_LINES) % USB_LOG_LINES;
            strcat(buf, usbLogRing[idx]);
            strcat(buf, "\n");
        }
    }
    pthread_mutex_unlock(&usbLogMutex);
    jstring result = env->NewStringUTF(buf ? buf : "");
    free(buf);
    return result;
}

/**
 * Fallback kernel handoff: SETCONFIGURATION(0) -> SETCONFIGURATION(current) to force
 * snd-usb-audio driver re-bind ONLY when releasing the USB device back to Android
 * (never called on seek/pause).
 */
JNIEXPORT jint JNICALL
Java_org_ostrichbat2k_usbdac_writedriven_UsbAudioStream_nativeUsbReconfigure(
        JNIEnv *, jclass, jint fd) {
    struct usbdevfs_ctrltransfer ctrl {};
    ctrl.bRequestType = 0x80;
    ctrl.bRequest = 0x08; // GET_CONFIGURATION
    ctrl.wLength = 1;
    ctrl.timeout = 1000;
    uint8_t currentConfig = 0;
    ctrl.data = &currentConfig;
    if (ioctl(fd, USBDEVFS_CONTROL, &ctrl) < 0 || currentConfig == 0) {
        currentConfig = 1;
    }

    for (int ifno = 0; ifno < 8; ifno++) {
        struct usbdevfs_ioctl cmd {};
        cmd.ifno = ifno;
        cmd.ioctl_code = USBDEVFS_DISCONNECT;
        ioctl(fd, USBDEVFS_IOCTL, &cmd);
    }
    usleep(100000);

    int c0 = 0;
    int r0 = -1;
    for (int attempt = 0; attempt < 3; attempt++) {
        r0 = ioctl(fd, USBDEVFS_SETCONFIGURATION, &c0);
        if (r0 >= 0) break;
        if (errno == EBUSY) usleep(250000); else break;
    }
    if (r0 < 0) {
        LOGW("nativeUsbReconfigure: SETCONFIGURATION(0) errno=%d", errno);
        return r0;
    }
    int c1 = currentConfig;
    int r1 = ioctl(fd, USBDEVFS_SETCONFIGURATION, &c1);
    LOGI("nativeUsbReconfigure: config=%d ret=%d", currentConfig, r1);
    return r1;
}

} // extern "C"
