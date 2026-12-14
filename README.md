<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="app/src/main/res/drawable-nodpi/sonify_banner_dark.jpg" />
  <source media="(prefers-color-scheme: light)" srcset="app/src/main/res/drawable-nodpi/sonify_banner_light.jpg" />
  <img src="app/src/main/res/drawable-nodpi/sonify_banner_light.jpg" width="680" alt="Sonify" />
</picture>

# Sonify

<p>
  <strong>一款液态玻璃质感的 Android 音乐播放器</strong><br />
  Jetpack Compose + Glasmio 液态玻璃引擎 + Media3 播放内核，支持酷狗在线曲库与本地资料库，深度适配手机与平板双端。
</p>

[![License](https://img.shields.io/badge/License-GPL--3.0-blue)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%2012%2B-green)](https://github.com/XiaoZhi0729/Sonify/releases)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-red)](https://developer.android.com/jetpack/compose)

<p>
  <a href="https://sonify.de5.net/">官网</a> ·
  <a href="https://github.com/XiaoZhi0729/Sonify/releases">GitHub Releases</a> ·
  <a href="https://gitee.com/XiaoZhi114514/Sonify/releases">Gitee 国内镜像</a> ·
  <a href="#-功能特性">功能特性</a> ·
  <a href="#-平板与横屏预览">平板预览</a> ·
  <a href="#-构建与测试">构建指南</a> ·
  <a href="#-架构速览">架构速览</a> ·
  <a href="#-致谢">致谢</a>
</p>

<p>
  <img src="docs/screenshots/home_phone.jpg" width="220" alt="Sonify 主页" />
  <img src="docs/screenshots/player_cover.jpg" width="220" alt="Sonify 播放页" />
  <img src="docs/screenshots/player_lyrics.jpg" width="220" alt="Sonify 歌词页" />
</p>

</div>

---

## 📦 下载与版本说明

前往 [**Sonify 官网**](https://sonify.de5.net/)、[**GitHub Releases**](https://github.com/XiaoZhi0729/Sonify/releases) 或国内镜像 [**Gitee Releases**](https://gitee.com/XiaoZhi114514/Sonify/releases) 下载最新 APK 安装包。

- **最新正式版**：[**Sonify v0.2.9**](https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.2.9)
- **最新预览版**：[**Sonify v0.3.0-preview2**](https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.3.0-preview2)（全面迁移至 `glasmio-ui 0.1.6` 液态玻璃引擎与三模导航，裁剪未使用图标分片后体积约 ~34.9 MB）
- **更新日志**：[v0.3.0-preview2](docs/CHANGELOG_v0.3.0-preview2.md) · [v0.3.0-preview](docs/CHANGELOG_v0.3.0-preview.md) · [v0.2.9](docs/CHANGELOG_v0.2.9.md) · [v0.2.8](docs/CHANGELOG_v0.2.8.md) · [v0.2.7](docs/CHANGELOG_v0.2.7.md) · [v0.2.6](docs/CHANGELOG_v0.2.6.md)

> **系统要求**：当前主分支（`v0.3.0-preview` 及以上）需要 **Android 12（API 31）** 及以上；`v0.2.9` 及更早正式版支持 Android 6.0（API 23）及以上。小米 / Redmi（HyperOS）设备建议在「省电策略」中设为无限制并允许自启动，否则息屏后播放可能被冻结。
>
> **应用内更新**：v0.1.1 起可在「设置 → 关于 → 检查更新」获取后续版本（支持开启「接收预览版更新」；Gitee 主源加速 + GitHub 兜底），下载后核对大小、SHA-256、包名、版本与签名身份，仅在用户确认后安装。
>
> 项目仍处于测试阶段，遇到问题欢迎提 [Issue](https://github.com/XiaoZhi0729/Sonify/issues) 反馈。

---

## ✨ 功能特性

- **液态玻璃 UI 与主题定制** — 全面基于 `Glasmio`（`glasmio-ui 0.1.6`）原生液态玻璃管线（可分离高斯模糊、GPU 缓存 G3 连续圆角与无损 120Hz 背景录制），支持玻璃扩散度调节、级联下拉菜单与 iOS 27 风格弹窗；支持自定义主题色（11 种预设与网格 / 色谱 / 滑块取色器）、界面莫奈染色、18 款自定义桌面图标即时切换，以及「自定义布局」（底栏、主页与资料库板块排序显隐、底栏滑动收缩与独立搜索按钮）。
- **播放页与视觉动效** — 支持 Pear Wall 流体网格、黑胶唱片 / 居中卡片 / 全屏铺满三种封面样式、专辑动态封面、静态 / 漂移背景与封面取色渐变，支持歌名/歌手跑马灯与播放页自动隐藏状态栏，带来沉浸式全屏观感。
- **在线曲库、MV 与一起听** — 酷狗音源搜索（最佳结果 + 歌曲 / 艺人 / 专辑 / 音乐视频分区）、编辑精选专区、精选歌单、每日推荐、VIP 专属与小众宝藏、音乐画廊（四槽位环形轮转）、听歌识曲与歌曲评论区；内置全屏液态玻璃 MV 播放器（270P–1080P 清晰度、手势调节与倍速）与「一起听」房间；支持手机号验证码与二维码扫码登录、在线艺人详情、个人歌单管理及本地漫游 / 本地每日推荐。
- **专业音频与智能播放** — 标准到超高音质自由切换（带探测与失败自动回退）、智能过渡（Crossfade 节拍与能量分析融合）、ExoPlayer 解码策略切换（Auto / FFmpeg / System，支持 ALAC 软解）、实时人声分离（TFLite 推理 + GPU / NNAPI 硬件加速与崩溃熔断保护）、应用内独立软件音量、连接蓝牙 / 冷启动自动播放、外部音频直接打开、倍速播放与睡眠定时器。
- **歌词体验** — 整页卡拉 OK 逐字高亮、翻译与音译/罗马音同显、对唱分栏、两种歌词页排版（「经典顶部」与「底部信息」）、歌词动画风格切换（柔和 / 迅捷）、HDR 高光调节、可变字体无极字重、高潮起点标记与 1080p/2K 歌词分享卡片，支持状态栏歌词（Hook 方案）及车载蓝牙歌词。
- **多端适配与桌面小组件** — 深度适配手机竖屏、横屏与平板三模导航（顶部 TabBar / 可折叠侧边栏变形与横屏分栏播放）；提供 4×2、4×1、2×2 三种桌面小组件；资料库支持全部 / 仅在线 / 仅本地显示模式、歌曲行左右滑动快捷操作、MochiIndexBar 多语言字母索引与全场景排序。
- **后台播放与缓存管理** — 基于 Media3 / MediaSession 的稳定后台播放与线控支持；支持音频与歌词缓存明细查看、筛选、多选清理及非线性上限调节。

---

## 📷 平板与横屏预览

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/home_tablet.jpg" alt="平板横屏主页" /></td>
    <td width="50%"><img src="docs/screenshots/player_tablet.jpg" alt="平板横屏播放分栏" /></td>
  </tr>
  <tr>
    <td align="center"><sub>平板横屏主页（顶部 TabBar + 三列推荐）</sub></td>
    <td align="center"><sub>平板横屏播放分栏（黑胶模式 + 逐字歌词）</sub></td>
  </tr>
</table>

---

## 🚀 构建与测试

仓库自带 Gradle wrapper（Gradle 9.3.1），需要 **JDK 17+** 与 Android Studio（`compileSdk 37`、`minSdk 31`、`targetSdk 34`）。Windows PowerShell 下把 `./gradlew` 换成 `.\gradlew.bat`，多命令用 `;` 分隔而非 `&&`。

```powershell
# 运行全部 JVM 单元测试（app 与 overscroll_core 两个模块）
./gradlew test

# 只跑 app 模块的 debug 单元测试
./gradlew :app:testDebugUnitTest

# 组装调试包（产物在 app/build/outputs/apk/debug/）
./gradlew assembleDebug
```

单元测试位于 `app/src/test/java/yos/music/player/`，以数据层与纯逻辑为主（音质解析链、歌词加载、导航、UI 几何等），可完全在 JVM 上运行，无需连接设备。

> 说明：`release` 构建类型已启用混淆与资源收缩（`minifyEnabled` / `shrinkResources`），但仓库不包含签名配置；签名与发布流程属于本地发布环节。

---

## 🏗️ 架构速览

单 Activity 架构，UI 全部使用 Jetpack Compose，播放内核基于 AndroidX Media3。

- 应用模块 `:app`，`applicationId` 为 `com.sonify.music`；另有回弹滚动库 `:overscroll_core`
- Gradle 根工程名 `Flamingo` 为历史遗留内部标识，与对外名称 Sonify 不冲突

| 职责 | 入口 | 位置（`app/src/main/java/yos/music/player/` 下） |
|---|---|---|
| 媒体控制（播放/队列/音质切换的单一事实源） | `object MediaController` | `code/MediaController.kt` |
| 在线曲库仓库 | `object KugouRepository` | `data/repositories/KugouRepository.kt` |
| 音质切换策略（纯函数，表格驱动 JVM 单测覆盖） | `object QualitySwitchPolicy` | `data/repositories/QualitySwitchPolicy.kt` |
| 主要 UI 页面 | `Home`、`NowPlaying`、`NowPlayingLandscape` 及 `discovery` / `gallery` / `library` / `listentogether` / `mv` / `recognition` / `search` / `comments` / `settings` 子目录 | `ui/pages/` |

欢迎 Issue 与 PR。提交前请先运行 `./gradlew test` 确认单测通过。

---

## 🤝 致谢

本项目是以下两个开源项目的「缝合」产物，在此向两位上游作者致谢：

| 项目 | 说明 |
|---|---|
| [MD3 Music](https://github.com/zzyoxml/md3Music) | 基于 Material Design 3 的本地/在线音乐播放器，本项目在线播放能力的上游 |
| [Flamingo (FlamingoSank)](https://github.com/Yos-X/FlamingoSank) | 本项目的上游基底 |

部分界面、效果、算法与素材来自下列项目的**逐行移植**或改写，在此向原作者致谢：

| 项目 | 说明 | 许可 |
|---|---|---|
| [Cresto / Glasense](https://github.com/nevodev) | 居中玻璃弹窗、材质与动效的设计及实现来源 | Apache-2.0 |
| [Pear Wall](https://github.com/Nevodev/Pear-Wall) | 流体网格播放背景（网格形变、多重模糊、镜头预设）。修改说明见 `app/src/main/assets/licenses/pear-wall-NOTICE.txt` | Apache-2.0 |
| [Lyricify Backgrounds](https://github.com/WXRIW/Lyricify-Backgrounds) | Pear Wall 的网格控制点预设与观感上游 | Apache-2.0 |
| [NexioSchedule](https://github.com/HaoZai000/NexioSchedule) | 顶栏玻璃圆钮、液态玻璃下拉弹层、渐进模糊顶栏 | AGPL-3.0 |
| [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | 液态玻璃滑块、自适应亮度采样 | Apache-2.0 |
| [ComposeOverscroll](https://github.com/Cormor/ComposeOverscroll) | 列表越界回弹（`overscroll_core` 模块） | GPL-3.0 |
| [Cirro](https://github.com/Nevodev/Cirro) | 连续卡片缩放导航引擎、弹簧动效、封面取色算法、音频输出切换面板与黑胶唱片模式 | PolyForm Noncommercial 1.0.0 |
| Kasumi | 歌词页底部播放控件自动隐藏、显隐动效、底部羽化遮罩与柔和歌词动画曲线 | — |
| [LiveSort](https://github.com/LuN3cy/LiveSort) | 智能过渡（Crossfade）音频首尾特征分析（BPM 节拍、RMS 能量与静音尾段识别） | — |
| [GZ Media Vinyl Visualizer Library](https://www.gzna.com/vinyl-visualizer/library/) | 黑胶唱片盘面纹理素材（详见 `app/src/main/assets/vinyl/README.md`） | 见来源页 |
| [Tailwind CSS](https://github.com/tailwindlabs/tailwindcss) | 玻璃对话框的配色取值。见 `app/src/main/assets/licenses/cresto-THIRD_PARTY_NOTICES.md` | MIT |

同时感谢以下开源库：

[Jetpack Compose](https://developer.android.com/jetpack/compose) ·
[Media3 / ExoPlayer](https://github.com/androidx/media3) ·
[Media3 FFmpeg 扩展](https://github.com/androidx/media/tree/release/libraries/decoder_ffmpeg)（音频软解） ·
[Coil](https://github.com/coil-kt/coil) ·
[Accompanist](https://github.com/google/accompanist) ·
[Accompanist Lyrics](https://github.com/6xingyv/accompanist-lyrics-ui)（歌词渲染，本项目打补丁修改并内置于 `libs/maven`） ·
Glasmio（`io.github.neoruaa.glasmio:glasmio-ui:0.1.6`，液态玻璃引擎、G3 连续圆角与三模导航组件） ·
[Shapes](https://github.com/Kyant0/Shapes)（连续曲率圆角） ·
[Cupertino](https://github.com/alexzhirkevich/cupertino) ·
[ComposeDataSaver](https://github.com/FunnySaltyFish/ComposeDataSaver) ·
[ConfettiKit](https://github.com/vinceglb/ConfettiKit) ·
[AndroidUtilCode](https://github.com/Blankj/AndroidUtilCode) ·
[AndroidX Palette](https://developer.android.com/jetpack/androidx/releases/palette) ·
[Material Color Utilities](https://github.com/evant/material-color-utilities) ·
[MMKV](https://github.com/Tencent/MMKV) ·
[OkHttp](https://github.com/square/okhttp) ·
[Gson](https://github.com/google/gson) ·
[TinyPinyin](https://github.com/promeG/TinyPinyin) ·
[TensorFlow Lite](https://github.com/tensorflow/tensorflow)（人声分离推理） ·
[TagLib](https://github.com/Kyant0/taglib) ·
[libPhonograph](https://github.com/FoedusProgramme/libPhonograph)（本地音乐库扫描） ·
[Lyric Getter API](https://github.com/xiaowine/Lyric-Getter-Api) ·
[mochi-compose](https://github.com/feice11/mochi-compose)（HDR 高光）

---

## 📈 Star 趋势

<a href="https://www.star-history.com/#XiaoZhi0729/Sonify&Date">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=XiaoZhi0729/Sonify&type=Date&theme=dark" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=XiaoZhi0729/Sonify&type=Date" />
   <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=XiaoZhi0729/Sonify&type=Date" />
 </picture>
</a>

---

## 📄 License 与免责声明

本项目基于 [GPL-3.0](LICENSE) 协议开源。

本项目与酷狗官方无任何关联；在线音源能力基于公开接口实现，仅供学习与技术交流使用，请支持正版音乐。使用本项目产生的任何问题由使用者自行承担。
