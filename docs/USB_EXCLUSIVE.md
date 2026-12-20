# USB exclusive output

USB exclusive output sends decoded PCM through Android USB Host permissions and
native usbfs isochronous transfers, without an AudioTrack or AudioFlinger mixer.
The feature is off by default. Enable it from Playback and audio → USB Exclusive
Output, or from the player output panel.

## Behavior

- Supported lossless sources: integer 16/24-bit WAV, FLAC and ALAC, mono/stereo.
  MP3/AAC use decoded PCM; this does not make a lossy source lossless.
- The source sample rate and channel count must be supported by the device. No
  resampling, channel mixing, dither or bit-depth reduction occurs. Packing into
  a wider USB subslot preserves the sample value and is not a higher-resolution source.
- USB enablement is persisted as intent. Missing devices, permission failures,
  unsupported formats and transport faults pause playback instead of falling back
  to the phone speaker. Reattaching a device does not start playback automatically.
- Equalizer, vocal separation, crossfade/AutoMix, fades and speed
  changes are bypassed without overwriting stored preferences. MV playback asks
  the user to leave exclusive mode explicitly.
- The playback-page volume slider and physical volume keys always control Android's
  media volume. USB attenuation is a separate multiplier. Effective output is
  media volume × USB attenuation. Verified DAC hardware volume is used when
  available. Otherwise the effective level is applied to PCM, with gain changes
  ramped across audio frames. 100% attenuation adds no reduction and 0% mutes.
  This does not amplify clipped source audio.
- On stream open, the current Android media volume is read again and DAC gain is
  synchronized before PCM is allowed to reach the device. The Android USB audio
  kernel driver is handed off again immediately before the first isochronous
  stream starts, covering devices whose system-driver binding finishes after attach.
- Output-mode changes are serialized. Returning to ordinary playback waits for
  the exclusive USB interfaces to be released, and a stop timeout is retried
  before the player switches output.
- The USB panel shows effective output volume and whether DAC hardware gain or PCM
  attenuation currently controls it. Fixed-volume devices require acknowledgement
  before playback can begin.

## Architecture

`usb-audio` owns permissions, device discovery, protocol negotiation, streaming,
PCM packing and state. Its `UsbExclusiveController` publishes a StateFlow and the
service attaches host callbacks; UI does not own USB connections. `UsbAudioSink`
implements the Media3 backpressure, position, flush and EOS contract.

`usb-decoder` contains dedicated integer FLAC/ALAC renderers. It does not register
an extension FlacExtractor or replace the existing FFmpeg AAR. All added native
libraries build for arm64-v8a and armeabi-v7a with 16 KiB page alignment and private
codec symbols. The ordinary playback factory retains its existing processors.

The application switches players through the existing MediaSession and keeps the
queue and listening position. A single USB owner and generation checks prevent
permission callbacks, old buffers and shutdown work from reopening a closed stream.

The upstream USB implementation is pinned at libusbdac v0.3.0, commit
`7f8fcdc319c5618985feed6a30964dae3f81c44c`. MD3Music was studied for integration,
but its automatic fallback, PCM16 ALAC output, lossy conversion, queue-drop and
whole-device reset behavior are not used. Upstream licenses and source pins are
included with the modules.

## Verification

Run `:usb-audio:testDebugUnitTest :usb-decoder:testDebugUnitTest` for protocol,
transport, PCM-packing and decoder-configuration checks, then run
`:app:assembleDebug` for the integrated application. A matching sample-rate label
alone is not proof of bit-exact output.

Hardware acceptance additionally requires a digital USB-C headset and a UAC2 DAC:
test 44.1/48/96 kHz switching, short-track tails, seek, pause/resume, permission
cancellation, background disconnect, replug, app shutdown, other apps regaining
the device, hardware and simulated volume, and one hour of screen-off playback. Async-feedback
devices require corresponding hardware testing. Unknown or unsupported clock
topologies must be rejected rather than guessed.

Diagnostics can be copied/exported from the USB page and are included in the
application diagnostic report. They describe device capabilities, negotiated
formats and transport state, without song URLs or authentication tokens.

## 手动验收

1. 安装本次 APK，先暂停音乐，再插入 USB-C 耳机。进入「设置 → 播放与音频 →
   USB 独占输出」，开启开关并允许 Android 弹出的 USB 访问授权。再验证一次
   「USB 已插入且普通输出正在播放时才开启独占」，应自动切换，无需点击重新连接。
2. 检查设备是否出现在列表。如果一直显示等待设备，耳机可能使用模拟 USB-C
   接线，或手机未开启 OTG。模拟耳机不能使用这个功能。
3. 如果显示固定音量，先取下耳机并确认外接设备安全后再继续。播放页音量条和实体
   音量键调整 Android 媒体音量，USB 衰减作为额外倍率。面板显示有效音量及当前控制路径。
4. 手动播放一首常听的在线歌曲，再播放本地 WAV、FLAC 或 ALAC（有哪种就测哪种）。
   检查状态为「正在通过 USB 直连播放」，且解码 PCM 与 USB 输出的采样率、声道数一致。
   16 位样本装入 24 位输出容器属于无损扩展，不代表音源变成高解析音频。
5. 测暂停/继续、拖动进度、上一首/下一首、播放页音量条、实体音量键和 USB 衰减，
   确认连接瞬间没有音量突升，音量按媒体音量与 USB 衰减的乘积生效，再测切后台和锁屏后继续播放。
6. 播放中拔掉耳机：应立即暂停，手机扬声器不能接着响。重新插入后应保持暂停，
   由你再次点击播放。
7. 取消一次 USB 授权，再点「重新连接」重新授权。歌曲格式不支持时应保持暂停；
   部分耳机仅支持 48 kHz，遇到 44.1 kHz 歌曲暂停属于首版的预期限制。
8. 保持 USB 设备插入并关闭 USB 独占，检查普通播放立即恢复且无需重新插拔，
   原先的音效、倍速和软件音量设置仍保留。

失败时，在 USB 页面点击「导出诊断信息」，同时记录手机型号、耳机型号、歌曲格式
和具体操作。当前尚未完成实体 USB 耳机/DAC 的传输验收。

## 统一生产架构（2026-12-20）

- **协议与协商层**：由 `UsbNegotiator` + `UsbAudioController` 统一负责完整 UAC 1.0 / 2.0 / 3.0 拓扑解析、多配置扫描、时钟源配置与等待锁定、Feature Unit 解静音与带 `RES` 步进对齐的硬件音量范围（UAC1 `GET_MIN/MAX/RES` 与 UAC2/3 `RANGE`）。
- **单一 Native Write-Driven ISO 传输层**：`write_driven_output.cpp`（`libwritedriven`）接收由 `UsbPcmPacking` 一次性打包到目标 `subslotSize` 的 PCM（杜绝重复打包），严格依据真实总线速度（`USBDEVFS_GET_SPEED`）与端点 `bInterval` 分包，使用 `poll(POLLOUT | POLLERR | POLLHUP)` + `eventfd` 零轮询阻塞唤醒，仅在内核实际 reap 完成 URB 时累加 `framesCompleted`（杜绝无声进度虚跑与回弹），并内置 Linux 同款 3B/4B 移位自适应异步反馈解码。
- **感知对数音量曲线与安全保护**：采用与 Android `STREAM_MUSIC` 听感一致的三次幂 / dB 音量曲线（50% ≈ `-18 dB`，10% ≈ `-60 dB`，强制 `0 dB` 封顶不放大）。DAC 硬件音量可覆盖区间内 PCM 保持 `1.0` Bit-Perfect 直通；超出 DAC 硬件下限时由 PCM 软件衰减无缝补足极低音量段。同时通过广播 + `ContentObserver` 双路监听系统媒体音量。
- **非破坏性 Seek / 暂停**：Seek 仅排空在飞 URB 与重置计数，不再拆毁并重枚举 USB 设备；普通暂停不重建 `ExoPlayer`，保障在线流与本地无损的无缝续播。
- **可选自适应兼容模式**：默认严格直通（Strict Bit-Exact）；设置页提供可选「自适应兼容模式」，在设备不支持歌曲采样率/位深（如仅 48 kHz 的 Type-C 耳机）时自动启用 Kaiser 窗 Sinc 重采样与 TPDF 抖动，并在 UI 清晰标识直通或重采样状态。
