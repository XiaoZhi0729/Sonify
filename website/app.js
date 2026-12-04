(() => {
  'use strict';

  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
  const clamp = (v, min, max) => Math.min(max, Math.max(min, v));

  /* ------------------------------------------------------------------------
     1. Scroll-Lit Word-by-Word Manifesto
     ------------------------------------------------------------------------ */
  const stmt = $('[data-statement]');
  if (stmt) {
    const source = stmt.textContent.trim();
    let tokens = [];
    try {
      if (typeof Intl !== 'undefined' && Intl.Segmenter) {
        const seg = new Intl.Segmenter('zh-Hans', { granularity: 'word' });
        tokens = [...seg.segment(source)].map((s) => s.segment);
      }
    } catch (_) {
      /* fallback below */
    }
    if (!tokens.length) {
      tokens = source.match(/[\u4e00-\u9fff]{1,3}|[^\u4e00-\u9fff]+/g) || [source];
    }

    stmt.textContent = '';
    const words = tokens.map((tok) => {
      const span = document.createElement('span');
      span.className = 'w';
      span.textContent = tok;
      if (/玻璃|高光|封面|逐字|人声|弹簧|折射/.test(tok)) {
        span.classList.add('hl');
      }
      stmt.appendChild(span);
      return span;
    });

    if (reducedMotion.matches) {
      words.forEach((w) => w.classList.add('lit'));
    } else {
      let stmtRaf = 0;
      const lightWords = () => {
        stmtRaf = 0;
        const r = stmt.getBoundingClientRect();
        const vh = window.innerHeight || 800;
        const p = clamp((vh * 0.86 - r.top) / (vh * 0.58), 0, 1);
        const litCount = Math.round(p * words.length * 1.08);
        words.forEach((w, idx) => w.classList.toggle('lit', idx < litCount));
      };
      window.addEventListener(
        'scroll',
        () => {
          if (!stmtRaf) stmtRaf = requestAnimationFrame(lightWords);
        },
        { passive: true }
      );
      lightWords();
    }
  }

  /* ------------------------------------------------------------------------
     2. Liquid Glass Phone Player / Home Light-Dark Mode Switcher
     ------------------------------------------------------------------------ */
  const designModeBtns = $$('button[data-design-mode]');
  const designPlayerImg = $('#design-player-img');
  const designHomePicture = $('#design-home-picture');
  let designMode = 'player';

  if (designModeBtns.length && designPlayerImg && designHomePicture) {
    designModeBtns.forEach((btn) => {
      btn.addEventListener('click', () => {
        const nextMode = btn.getAttribute('data-design-mode') || 'player';
        if (nextMode === designMode) return;
        designMode = nextMode;

        designModeBtns.forEach((b) => {
          const active = b === btn;
          b.classList.toggle('is-active', active);
          b.setAttribute('aria-selected', String(active));
        });

        const showPlayer = designMode === 'player';
        designPlayerImg.hidden = !showPlayer;
        designHomePicture.hidden = showPlayer;
      });
    });
  }

  /* ------------------------------------------------------------------------
     2b. Tablet Video / Home Light-Dark Switcher & Off-Screen Video Pause
     ------------------------------------------------------------------------ */
  const tabletModeBtns = $$('button[data-tablet-mode]');
  const tabletVideo = $('#tablet-preview-video');
  const tabletVideoToggle = $('#tablet-video-toggle');
  const tabletHomePicture = $('#tablet-home-picture');
  let tabletMode = 'video';
  let userPausedVideo = reducedMotion.matches;

  function syncVideoControlUI(playing) {
    if (!tabletVideoToggle) return;
    const pauseIcon = $('.icon-pause', tabletVideoToggle);
    const playIcon = $('.icon-play', tabletVideoToggle);
    if (pauseIcon) pauseIcon.hidden = !playing;
    if (playIcon) playIcon.hidden = playing;
    tabletVideoToggle.setAttribute('aria-label', playing ? '暂停演示视频' : '播放演示视频');
  }

  if (tabletVideo && tabletModeBtns.length) {
    if (userPausedVideo) {
      tabletVideo.pause();
      syncVideoControlUI(false);
    } else {
      syncVideoControlUI(true);
    }

    tabletModeBtns.forEach((btn) => {
      btn.addEventListener('click', () => {
        const nextMode = btn.getAttribute('data-tablet-mode') || 'video';
        if (nextMode === tabletMode) return;
        tabletMode = nextMode;

        tabletModeBtns.forEach((b) => {
          const active = b === btn;
          b.classList.toggle('is-active', active);
          b.setAttribute('aria-selected', String(active));
        });

        const showVideo = tabletMode === 'video';
        tabletVideo.hidden = !showVideo;
        if (tabletVideoToggle) tabletVideoToggle.hidden = !showVideo;
        if (tabletHomePicture) tabletHomePicture.hidden = showVideo;

        if (!showVideo) {
          tabletVideo.pause();
          syncVideoControlUI(false);
        } else if (!userPausedVideo && !reducedMotion.matches) {
          tabletVideo.play().then(() => syncVideoControlUI(true)).catch(() => syncVideoControlUI(false));
        } else {
          syncVideoControlUI(false);
        }
      });
    });

    if (tabletVideoToggle) {
      tabletVideoToggle.addEventListener('click', () => {
        if (tabletVideo.paused) {
          userPausedVideo = false;
          tabletVideo.play().then(() => syncVideoControlUI(true)).catch(() => syncVideoControlUI(false));
        } else {
          userPausedVideo = true;
          tabletVideo.pause();
          syncVideoControlUI(false);
        }
      });
    }

    if ('IntersectionObserver' in window) {
      const videoObserver = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (tabletMode !== 'video') return;
            if (!entry.isIntersecting) {
              tabletVideo.pause();
              syncVideoControlUI(false);
            } else if (!userPausedVideo && !reducedMotion.matches) {
              tabletVideo.play().then(() => syncVideoControlUI(true)).catch(() => syncVideoControlUI(false));
            }
          });
        },
        { threshold: 0.2 }
      );
      videoObserver.observe(tabletVideo);
    }
  }

  /* ------------------------------------------------------------------------
     2c. 11 Preset Theme Colors Finish Switcher
     ------------------------------------------------------------------------ */
  const themeStage = $('.theme-palette-stage');
  const themeOrbs = $$('.theme-orb[data-color]');
  const themeActiveLabel = $('#theme-active-name');

  if (themeStage && themeOrbs.length) {
    themeOrbs.forEach((orb) => {
      orb.addEventListener('click', () => {
        const hex = orb.getAttribute('data-color') || '#FF453A';
        const name = orb.getAttribute('data-name') || '';
        themeStage.style.setProperty('--theme-accent', hex);
        themeOrbs.forEach((o) => {
          const active = o === orb;
          o.classList.toggle('is-active', active);
          o.setAttribute('aria-checked', String(active));
        });
        if (themeActiveLabel) {
          themeActiveLabel.textContent = `${name} · ${hex}`;
        }
      });
    });
  }

  /* ------------------------------------------------------------------------
     3. Dialog Invokers & Light-Dismiss Fallbacks (modern-web-guidance)
     ------------------------------------------------------------------------ */
  const downloadDialog = $('#download-dialog');
  const posterDialog = $('#poster-dialog');

  if (!('commandForElement' in HTMLButtonElement.prototype)) {
    $$('button[command="show-modal"][commandfor]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const target = document.getElementById(btn.getAttribute('commandfor'));
        if (target && typeof target.showModal === 'function' && !target.open) {
          target.showModal();
        }
      });
    });
  }

  if (!('closedBy' in HTMLDialogElement.prototype)) {
    $$('dialog[closedby="any"]').forEach((dialog) => {
      let pressedOutside = false;
      const isOutside = (e) => {
        const r = dialog.getBoundingClientRect();
        return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
      };
      dialog.addEventListener('pointerdown', (e) => {
        pressedOutside = e.target === dialog && isOutside(e);
      });
      dialog.addEventListener('pointerup', (e) => {
        if (pressedOutside && e.target === dialog && isOutside(e)) {
          dialog.close('backdrop');
        }
        pressedOutside = false;
      });
    });
  }

  [downloadDialog, posterDialog].forEach((dlg) => {
    if (!dlg) return;
    dlg.addEventListener('close', () => {
      dlg.returnValue = '';
    });
  });

  /* ------------------------------------------------------------------------
     4. Official Poster Lightbox
     ------------------------------------------------------------------------ */
  const posterImg = $('#poster-lightbox-img');
  const posterTitle = $('#poster-dialog-title');

  $$('.poster-card').forEach((card) => {
    card.addEventListener('click', () => {
      const src = card.getAttribute('data-poster-src');
      const title = card.getAttribute('data-poster-title') || '官方宣传海报';
      if (posterImg && src) {
        posterImg.src = src;
        posterImg.alt = title;
      }
      if (posterTitle) posterTitle.textContent = title;
      if (posterDialog && typeof posterDialog.showModal === 'function') {
        posterDialog.showModal();
      }
    });
  });

  /* ------------------------------------------------------------------------
     5. Real-Time GitHub & Gitee Release Sync + Safe Markdown Projection
     ------------------------------------------------------------------------ */
  const REPO_GITHUB_RELEASES_API = 'https://api.github.com/repos/XiaoZhi0729/Sonify/releases?per_page=8';
  const REPO_GITEE_RELEASES_API = 'https://gitee.com/api/v5/repos/XiaoZhi114514/Sonify/releases?per_page=8';
  const REPO_GITEE_MANIFEST_API = 'https://gitee.com/api/v5/repos/XiaoZhi114514/Sonify/contents/updates/latest.json';
  const REPO_GITHUB_MANIFEST_RAW = 'https://raw.githubusercontent.com/XiaoZhi0729/Sonify/master/updates/latest.json';
  const CACHE_KEY = 'sonify_live_release_cache_v1';
  const CACHE_TTL_MS = 180 * 1000;

  const FALLBACK_MANIFEST = {
    versionCode: 12,
    versionName: '0.2.6',
    publishedAt: '2026-11-22T10:15:00Z',
    apkSize: 25630038,
    sha256: '6d7bc0bdfd2f37fec9881190743562299457507de61a265ff5a6b6902d4bb51c',
    apkUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/download/v0.2.6/Sonify-v0.2.6.apk',
    mirrorApkUrls: [
      'https://gitee.com/XiaoZhi114514/Sonify/releases/download/v0.2.6/Sonify-v0.2.6.apk'
    ],
    releasePageUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.2.6',
    releaseNotes: {
      'zh-CN': [
        '自定义主题色：内置 11 种预设色彩，支持网格 / 色谱 / 滑块三模式自定义取色器。',
        '自定义底栏：支持拖动排序、显隐标签、设置启动默认页与实时预览。',
        'iOS 27 双层立体玻璃描边：深浅色模式统一应用至主壳体、底栏、顶栏按钮、下拉菜单、音乐画廊及玻璃调节面板。',
        '新增播放页自动隐藏状态栏、智能过渡（Crossfade）、ExoPlayer 解码策略切换（Auto/FFmpeg/System）及外部音频直接打开。',
        '音乐画廊支持独立背景设置与点击露出封面切歌；横屏歌词页右上角新增人声分离与翻译悬浮控制；艺人页横屏重构并新增最新发行卡片。',
        '云更新新增 Gitee 国内加速与兜底及预览版通道开关；深度优化播放页 120Hz 展开收起与暂停态零空转，修复歌词 HDR 高光实时调节。'
      ],
      'zh-TW': [
        '自訂主題色：內建 11 種預設色彩，支援網格 / 色譜 / 滑桿三模式自訂取色器。',
        '自訂底欄：支援拖曳排序、顯示/隱藏標籤、設定啟動預設頁與即時預覽。',
        'iOS 27 雙層立體玻璃描邊：深淺色模式統一套用至主殼體、底欄、頂欄按鈕、下拉選單、音樂畫廊及玻璃調節面板。',
        '新增播放頁自動隱藏狀態列、智慧過渡（Crossfade）、ExoPlayer 解碼策略切換（Auto/FFmpeg/System）及外部音訊直接開啟。',
        '音樂畫廊支援獨立背景設定與點擊露出封面切歌；橫屏歌詞頁右上角新增人聲分離與翻譯懸浮控制；藝人頁橫屏重構並新增最新發行卡片。',
        '雲端更新新增 Gitee 加速與備援及預覽版通道開關；深度最佳化播放頁 120Hz 展開收合與暫停態零空轉，修復歌詞 HDR 高光即時調節。'
      ],
      en: [
        'Custom accent color: 11 presets plus a custom color picker with Grid, Spectrum, and Sliders modes.',
        'Custom bottom bar: reorder, hide/show tabs, set default launch tab, and preview changes live.',
        'iOS 27 dual-layer glass edge rim and bevel unified across light and dark modes.',
        'Auto-hide status bar on Now Playing, Smart Crossfade with spatial/timbre FX, ExoPlayer decoder policy (Auto/FFmpeg/System), and external audio file opening.',
        'Music Gallery independent background settings & exposed cover tap-to-play, landscape lyrics floating vocal-separation/translation controls, and redesigned landscape Artist Detail hero.',
        'Gitee mirror fallback for cloud updates, preview update channel, 120Hz Now Playing expand/collapse and idle/paused performance optimizations, and HDR lyrics fixes.'
      ],
      ja: [
        'カスタムアクセントカラー：11 種類のプリセットに加え、グリッド・スペクトラム・スライダー対応のカラーピッカーを追加。',
        'カスタムボトムバー：タブの並び替え、表示/非表示、起動時デフォルトタブ設定、リアルタイムプレビューに対応。',
        'iOS 27 風の2層ガラスエッジハイライト＆ベベルをライト・ダークモード共通で各サーフェスに適用。',
        '再生画面のステータスバー自動非表示、スマートクロスフェード、ExoPlayer デコーダー選択（Auto/FFmpeg/System）、外部オーディオファイル再生を追加。',
        'ミュージックギャラリーの独立背景設定と露出カバーのタップ再生、横画面歌詞のボーカル分離・翻訳フローティング操作、アーティスト詳細の横画面レイアウトを刷新。',
        'クラウド更新の Gitee ミラーフォールバックとプレビューチャンネル、再生画面の 120Hz 展開/折りたたみと待機時負荷の最適化、HDR 歌詞の修正を実施。'
      ]
    }
  };

  const FALLBACK_RELEASES = [
    {
      tag: 'v0.2.6',
      name: 'Sonify v0.2.6',
      publishedAt: '2026-11-22T09:52:13Z',
      prerelease: false,
      githubUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.2.6',
      giteeUrl: 'https://gitee.com/XiaoZhi114514/Sonify/releases/tag/v0.2.6',
      githubApkUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/download/v0.2.6/Sonify-v0.2.6.apk',
      giteeApkUrl: 'https://gitee.com/XiaoZhi114514/Sonify/releases/download/v0.2.6/Sonify-v0.2.6.apk',
      apkSize: 25630038,
      sources: ['本地清单'],
      body: [
        '# Sonify v0.2.6 更新日志',
        '',
        '> 汇总 **v0.2.5 至 v0.2.6**（含 **v0.2.5-v2** 预览版）期间的全部新增功能、性能与体验优化及问题修复。',
        '',
        '## 新增功能',
        '',
        '### 个性化与主题外观',
        '- **自定义主题色**：内置 11 种预设色彩，支持**网格 / 色谱 / 滑块**三模式自定义取色器',
        '- **自定义底栏**：支持拖动调整底栏标签顺序、隐藏或恢复标签、设置默认启动页并实时预览',
        '- **iOS 27 双层立体玻璃描边**：深浅色模式统一应用至主壳体、底栏、顶栏按钮、下拉菜单、音乐画廊及玻璃调节面板',
        '- **播放页自动隐藏状态栏**：支持在播放页展开期间隐藏系统状态栏，画面直达屏幕顶端',
        '',
        '### 播放与音频能力',
        '- **智能过渡（Crossfade）**：分析歌曲首尾节奏能量与静音尾段，结合空间混响融合包络实现自然衔接',
        '- **ExoPlayer 解码策略切换**：新增 `Auto` / `FFmpeg` / `System` 三档解码策略',
        '- **外部音频直接打开**：支持从文件管理器或第三方应用直接通过 Sonify 播放音频',
        '',
        '### 音乐画廊、播放页与艺人页',
        '- **画廊独立设置与点击切歌**：支持静态 / 漂移 / 流体网格独立背景及点击露出封面直接切歌',
        '- **横屏歌词页悬浮控制**：右上角向下展开人声分离药丸与翻译切换按钮',
        '- **艺人页横屏重构与最新发行**：二维镜像拉伸模糊 Hero 与左右分栏歌曲分页',
        '- **云更新 Gitee 加速与预览版通道**：支持 Gitee 国内镜像优先下载与 GitHub 自动兜底'
      ].join('\n')
    },
    {
      tag: 'v0.2.5',
      name: 'Sonify v0.2.5',
      publishedAt: '2026-11-15T13:12:34Z',
      prerelease: false,
      githubUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.2.5',
      giteeUrl: 'https://gitee.com/XiaoZhi114514/Sonify/releases/tag/v0.2.5',
      githubApkUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/download/v0.2.5/Sonify-v0.2.5.apk',
      giteeApkUrl: 'https://gitee.com/XiaoZhi114514/Sonify/releases/download/v0.2.5/Sonify-v0.2.5.apk',
      apkSize: 0,
      sources: ['本地清单'],
      body: [
        '# Sonify v0.2.5 — 音乐画廊、桌面小组件与 Pear Wall',
        '',
        '- 全新四屏引导流程与玻璃质感实时预览，支持手机号验证码及扫码登录',
        '- 新增 `4×2`、`4×1`、`2×2` 三种桌面小组件；私人电台升级为四槽位「音乐画廊」',
        '- Pear Wall 流体网格背景（3 封面反向慢旋 + 6-pass 模糊）与 0%–200% 玻璃调节',
        '- 资料库接入 `MochiIndexBar` 多语言索引，搜索页按 Apple Music 结构重做'
      ].join('\n')
    },
    {
      tag: 'v0.2.4',
      name: 'Sonify v0.2.4',
      publishedAt: '2026-11-01T13:05:32Z',
      prerelease: false,
      githubUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.2.4',
      giteeUrl: 'https://gitee.com/XiaoZhi114514/Sonify/releases/tag/v0.2.4',
      githubApkUrl: '',
      giteeApkUrl: '',
      apkSize: 0,
      sources: ['本地清单'],
      body: [
        '# Sonify v0.2.4 — 实时人声分离与交互打磨',
        '',
        '- 新增人声与伴奏分离，支持比例调节并切歌自动关闭',
        '- 进度条新增「高潮起点标记」，歌单详情页支持圆钮形变搜索',
        '- 支持长按顶栏按钮滑选菜单，接入内嵌 A2 字级增强 LRC 歌词'
      ].join('\n')
    },
    {
      tag: 'v0.2.0',
      name: 'Sonify v0.2.0',
      publishedAt: '2026-10-18T11:10:55Z',
      prerelease: false,
      githubUrl: 'https://github.com/XiaoZhi0729/Sonify/releases/tag/v0.2.0',
      giteeUrl: 'https://gitee.com/XiaoZhi114514/Sonify/releases/tag/v0.2.0',
      githubApkUrl: '',
      giteeApkUrl: '',
      apkSize: 0,
      sources: ['本地清单'],
      body: [
        '# Sonify v0.2.0 — 整页卡拉 OK 歌词与听歌识曲',
        '',
        '- 整页卡拉 OK 逐字高亮、HDR 高光与景深虚化全面升级',
        '- 新增听歌识曲、播放页歌曲评论区、全屏静态封面与车载蓝牙歌词',
        '- 在线专辑与歌单改用封面提取色背景，支持音频与图片缓存明细管理'
      ].join('\n')
    }
  ];

  let currentManifest = FALLBACK_MANIFEST;
  let releaseArchive = FALLBACK_RELEASES;
  let selectedTag = 'v0.2.6';
  let currentLang = 'live';

  function normalizeTag(tag) {
    const clean = String(tag || '').trim();
    if (!clean) return '';
    return clean.startsWith('v') || clean.startsWith('V') ? `v${clean.slice(1)}` : `v${clean}`;
  }

  function safeHttpsUrl(url, fallback) {
    if (typeof url === 'string' && /^https:\/\//i.test(url.trim())) {
      return url.trim();
    }
    return fallback;
  }

  function formatIsoDate(iso) {
    const m = String(iso || '').match(/^(\d{4}-\d{2}-\d{2})/);
    return m ? m[1] : '2026-11-22';
  }

  function parseSemverParts(tag) {
    const clean = normalizeTag(tag).replace(/^v/i, '');
    const [core, pre = ''] = clean.split('-', 2);
    const nums = core.split('.').map((n) => parseInt(n, 10) || 0);
    return {
      major: nums[0] || 0,
      minor: nums[1] || 0,
      patch: nums[2] || 0,
      isPre: Boolean(pre),
      pre
    };
  }

  function compareSemverDesc(aTag, bTag) {
    const a = parseSemverParts(aTag);
    const b = parseSemverParts(bTag);
    if (a.major !== b.major) return b.major - a.major;
    if (a.minor !== b.minor) return b.minor - a.minor;
    if (a.patch !== b.patch) return b.patch - a.patch;
    if (a.isPre !== b.isPre) return a.isPre ? 1 : -1;
    return b.pre.localeCompare(a.pre);
  }

  function decodeBase64Utf8(b64) {
    const clean = String(b64 || '').replace(/\s+/g, '');
    const bin = atob(clean);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i += 1) {
      bytes[i] = bin.charCodeAt(i);
    }
    return new TextDecoder('utf-8').decode(bytes);
  }

  async function fetchJsonWithTimeout(url, timeoutMs = 7000) {
    const ctrl = new AbortController();
    const timer = window.setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const res = await fetch(url, {
        signal: ctrl.signal,
        headers: { Accept: 'application/json' }
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } finally {
      window.clearTimeout(timer);
    }
  }

  function appendInlineFormatted(parent, text) {
    const tokenRe = /(\*\*[^*]+\*\*|`[^`]+`)/g;
    let last = 0;
    let match;
    while ((match = tokenRe.exec(text)) !== null) {
      if (match.index > last) {
        parent.appendChild(document.createTextNode(text.slice(last, match.index)));
      }
      const token = match[0];
      if (token.startsWith('**') && token.endsWith('**')) {
        const strong = document.createElement('strong');
        strong.textContent = token.slice(2, -2);
        parent.appendChild(strong);
      } else if (token.startsWith('`') && token.endsWith('`')) {
        const code = document.createElement('code');
        code.textContent = token.slice(1, -1);
        parent.appendChild(code);
      }
      last = tokenRe.lastIndex;
    }
    if (last < text.length) {
      parent.appendChild(document.createTextNode(text.slice(last)));
    }
  }

  function renderSafeMarkdown(container, markdownText) {
    container.replaceChildren();
    const lines = String(markdownText || '').replace(/\r\n?/g, '\n').split('\n');
    let activeList = null;

    const flushList = () => {
      if (activeList) {
        container.appendChild(activeList);
        activeList = null;
      }
    };

    lines.forEach((rawLine) => {
      const line = rawLine.trim();
      if (!line) {
        flushList();
        return;
      }
      if (line.startsWith('### ')) {
        flushList();
        const h5 = document.createElement('h5');
        h5.className = 'rel-h3';
        appendInlineFormatted(h5, line.slice(4));
        container.appendChild(h5);
        return;
      }
      if (line.startsWith('## ')) {
        flushList();
        const h4 = document.createElement('h4');
        h4.className = 'rel-h2';
        appendInlineFormatted(h4, line.slice(3));
        container.appendChild(h4);
        return;
      }
      if (line.startsWith('# ')) {
        flushList();
        return;
      }
      if (line.startsWith('> ')) {
        flushList();
        const lead = document.createElement('p');
        lead.className = 'rel-lead';
        appendInlineFormatted(lead, line.slice(2));
        container.appendChild(lead);
        return;
      }
      if (/^[-*]\s+/.test(line)) {
        if (!activeList) {
          activeList = document.createElement('ul');
          activeList.className = 'rel-list';
        }
        const li = document.createElement('li');
        appendInlineFormatted(li, line.replace(/^[-*]\s+/, ''));
        activeList.appendChild(li);
        return;
      }
      flushList();
      const p = document.createElement('p');
      p.className = 'rel-p';
      appendInlineFormatted(p, line);
      container.appendChild(p);
    });
    flushList();
  }

  function mergeReleaseLists(giteeItems, githubItems) {
    const map = new Map();

    // Seed baseline archive so historical tabs persist even if GitHub REST API times out
    FALLBACK_RELEASES.forEach((base) => {
      map.set(base.tag, {
        ...base,
        sources: []
      });
    });

    const ingest = (items, origin) => {
      if (!Array.isArray(items)) return;
      items.forEach((item) => {
        if (!item || item.draft) return;
        const tag = normalizeTag(item.tag_name);
        if (!tag) return;
        const apkAsset = Array.isArray(item.assets)
          ? item.assets.find((a) => typeof a?.name === 'string' && a.name.toLowerCase().endsWith('.apk'))
          : null;
        const existing = map.get(tag) || {
          tag,
          name: item.name || `Sonify ${tag}`,
          publishedAt: item.published_at || item.created_at || '',
          prerelease: Boolean(item.prerelease),
          githubUrl: `https://github.com/XiaoZhi0729/Sonify/releases/tag/${encodeURIComponent(tag)}`,
          giteeUrl: `https://gitee.com/XiaoZhi114514/Sonify/releases/tag/${encodeURIComponent(tag)}`,
          githubApkUrl: '',
          giteeApkUrl: '',
          apkSize: 0,
          body: '',
          sources: []
        };

        if (!existing.sources.includes(origin)) existing.sources.push(origin);
        existing.prerelease = Boolean(item.prerelease);
        if (origin === 'GitHub' && item.html_url) {
          existing.githubUrl = safeHttpsUrl(item.html_url, existing.githubUrl);
        }
        if (item.published_at || item.created_at) {
          const nextIso = item.published_at || item.created_at;
          if (!existing.publishedAt || nextIso > existing.publishedAt) {
            existing.publishedAt = nextIso;
          }
        }
        if (apkAsset?.browser_download_url) {
          const safeUrl = safeHttpsUrl(apkAsset.browser_download_url, '');
          if (origin === 'Gitee' && safeUrl) existing.giteeApkUrl = safeUrl;
          if (origin === 'GitHub' && safeUrl) existing.githubApkUrl = safeUrl;
        }
        if (typeof apkAsset?.size === 'number' && apkAsset.size > 0) {
          existing.apkSize = apkAsset.size;
        }
        const bodyText = typeof item.body === 'string' ? item.body.trim() : '';
        if (bodyText && (existing.sources.length === 1 || bodyText.length >= existing.body.length)) {
          existing.body = bodyText;
        }
        map.set(tag, existing);
      });
    };

    ingest(giteeItems, 'Gitee');
    ingest(githubItems, 'GitHub');

    const all = Array.from(map.values());
    if (!all.length) return [];

    const stable = all.filter((r) => !r.prerelease);
    const chosen = stable.length ? stable : all;
    chosen.sort((a, b) => compareSemverDesc(a.tag, b.tag));
    return chosen.slice(0, 6);
  }

  function renderVersionPills() {
    const group = $('#changelog-ver-group');
    if (!group) return;
    group.replaceChildren();
    releaseArchive.forEach((rel) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      const active = rel.tag === selectedTag && currentLang === 'live';
      btn.className = active ? 'ver-rail-item is-active' : 'ver-rail-item';
      btn.setAttribute('role', 'tab');
      btn.setAttribute('aria-selected', String(active));
      btn.setAttribute('data-ver', rel.tag);
      btn.textContent = rel.tag;
      btn.addEventListener('click', () => {
        selectedTag = rel.tag;
        currentLang = 'live';
        syncLangTabsUI();
        renderVersionPills();
        renderReleaseView();
      });
      group.appendChild(btn);
    });
  }

  function syncLangTabsUI() {
    $$('#release-lang-group .lang-tab').forEach((btn) => {
      const active = (btn.getAttribute('data-lang') || 'live') === currentLang;
      btn.classList.toggle('is-active', active);
      btn.setAttribute('aria-selected', String(active));
    });
  }

  function renderReleaseView() {
    const card = $('#release-body-card');
    const activeVerEl = $('#releases-active-ver');
    const meta = $('#manifest-date-text');
    const ghLink = $('#release-github-link');
    const gtLink = $('#release-gitee-link');
    const latest = releaseArchive[0] || FALLBACK_RELEASES[0];
    const selected = releaseArchive.find((r) => r.tag === selectedTag) || latest;

    if (activeVerEl && selected) {
      activeVerEl.textContent = selected.tag;
    }
    if (meta && selected) {
      meta.textContent = `${formatIsoDate(selected.publishedAt)} 更新`;
    }
    if (ghLink && selected) {
      ghLink.href = safeHttpsUrl(selected.githubUrl, 'https://github.com/XiaoZhi0729/Sonify/releases');
    }
    if (gtLink && selected) {
      gtLink.href = safeHttpsUrl(selected.giteeUrl, 'https://gitee.com/XiaoZhi114514/Sonify/releases');
    }
    if (!card) return;

    if (currentLang !== 'live' && currentManifest?.releaseNotes?.[currentLang]) {
      const lines = currentManifest.releaseNotes[currentLang];
      const manifestTag = normalizeTag(currentManifest.versionName);
      if (activeVerEl) {
        activeVerEl.textContent = manifestTag;
      }
      if (meta) {
        meta.textContent = `${formatIsoDate(currentManifest.publishedAt)} 更新`;
      }
      card.replaceChildren();
      const ul = document.createElement('ul');
      ul.className = 'rel-list';
      lines.forEach((line) => {
        const li = document.createElement('li');
        li.textContent = line;
        ul.appendChild(li);
      });
      card.appendChild(ul);
      return;
    }

    if (selected?.body) {
      renderSafeMarkdown(card, selected.body);
    } else {
      card.replaceChildren();
      const p = document.createElement('p');
      p.className = 'rel-p';
      p.textContent = `Sonify ${selected?.tag || ''} 已发布，请前往 GitHub 或 Gitee 查看详细更新说明。`;
      card.appendChild(p);
    }
  }

  function projectLatestToPage(syncLabel, isLive) {
    const latest = releaseArchive[0] || FALLBACK_RELEASES[0];
    const latestTag = latest.tag || normalizeTag(currentManifest.versionName);
    const latestClean = latestTag.replace(/^v/i, '');
    const manifestMatchesLatest = String(currentManifest.versionName || '').trim() === latestClean;
    const latestDate = formatIsoDate(
      latest.publishedAt || (manifestMatchesLatest ? currentManifest.publishedAt : '')
    );

    const heroMeta = $('#hero-meta');
    if (heroMeta) {
      heroMeta.textContent = `${latestTag} · ${latestDate} 更新`;
    }

    const syncBadge = $('#live-sync-badge');
    if (syncBadge) {
      syncBadge.textContent = syncLabel;
      syncBadge.classList.toggle('is-live', Boolean(isLive));
    }

    const footerBtn = $('#footer-download-btn');
    if (footerBtn) footerBtn.textContent = `下载 ${latestTag} APK`;

    const footerVer = $('#footer-version-text');
    if (footerVer) footerVer.textContent = `Sonify ${latestTag} · GPL-3.0 开源项目`;

    const dlTitle = $('#download-dialog-title');
    if (dlTitle) dlTitle.textContent = `下载 Sonify ${latestTag}`;

    const dlSub = $('#download-dialog-sub');
    const sizeBytes = latest.apkSize || (manifestMatchesLatest ? currentManifest.apkSize : 0);
    if (dlSub) {
      const sizeText = sizeBytes ? `${(sizeBytes / (1024 * 1024)).toFixed(2)} MB` : 'APK 安装包';
      const buildText = manifestMatchesLatest && currentManifest.versionCode ? `Build ${currentManifest.versionCode} · ` : '';
      dlSub.textContent = `${buildText}${sizeText} · Android 6.0+ (arm64-v8a / armeabi-v7a)`;
    }

    const giteeEl = $('#dl-gitee-link');
    const githubEl = $('#dl-github-link');
    const relEl = $('#dl-release-page-link');
    const giteeUrl =
      latest.giteeApkUrl ||
      (manifestMatchesLatest ? currentManifest.mirrorApkUrls?.[0] : '') ||
      latest.giteeUrl;
    const githubUrl =
      latest.githubApkUrl ||
      (manifestMatchesLatest ? currentManifest.apkUrl : '') ||
      latest.githubUrl;

    if (giteeEl) giteeEl.href = safeHttpsUrl(giteeUrl, 'https://gitee.com/XiaoZhi114514/Sonify/releases');
    if (githubEl) githubEl.href = safeHttpsUrl(githubUrl, 'https://github.com/XiaoZhi0729/Sonify/releases');
    if (relEl) relEl.href = safeHttpsUrl(latest.githubUrl, 'https://github.com/XiaoZhi0729/Sonify/releases');

    const shaCode = $('#sha256-code');
    const copySha = $('#copy-sha-btn');
    if (shaCode) {
      if (manifestMatchesLatest && currentManifest.sha256) {
        shaCode.textContent = currentManifest.sha256;
        if (copySha) copySha.disabled = false;
      } else {
        shaCode.textContent = '校验码随 updates/latest.json 同步中';
        if (copySha) copySha.disabled = true;
      }
    }

    renderVersionPills();
    renderReleaseView();
  }

  $$('#release-lang-group .lang-tab').forEach((btn) => {
    btn.addEventListener('click', () => {
      currentLang = btn.getAttribute('data-lang') || 'live';
      if (currentLang !== 'live') {
        selectedTag = (releaseArchive[0] || FALLBACK_RELEASES[0]).tag;
      }
      syncLangTabsUI();
      renderVersionPills();
      renderReleaseView();
    });
  });

  async function fetchRemoteManifest() {
    const [giteeRes, githubRes] = await Promise.allSettled([
      fetchJsonWithTimeout(REPO_GITEE_MANIFEST_API, 6500),
      fetchJsonWithTimeout(REPO_GITHUB_MANIFEST_RAW, 6500)
    ]);

    const candidates = [];
    if (githubRes.status === 'fulfilled' && githubRes.value?.versionName) {
      candidates.push(githubRes.value);
    }
    if (giteeRes.status === 'fulfilled' && giteeRes.value?.content) {
      try {
        const decoded = JSON.parse(decodeBase64Utf8(giteeRes.value.content));
        if (decoded?.versionName) candidates.push(decoded);
      } catch (_) {
        /* ignore malformed base64 */
      }
    }
    if (candidates.length) {
      candidates.sort((a, b) => compareSemverDesc(a.versionName, b.versionName));
      return candidates[0];
    }

    try {
      const localJson = await fetchJsonWithTimeout('./assets/latest.json', 4000);
      if (localJson?.versionName) return localJson;
    } catch (_) {
      /* keep built-in fallback */
    }
    return null;
  }

  async function syncLiveReleases(forceRefresh = false) {
    const refreshBtn = $('#refresh-releases-btn');
    if (refreshBtn) {
      refreshBtn.disabled = true;
      refreshBtn.textContent = '同步中…';
    }

    if (!forceRefresh) {
      try {
        const cachedRaw = sessionStorage.getItem(CACHE_KEY);
        if (cachedRaw) {
          const cached = JSON.parse(cachedRaw);
          if (cached && Date.now() - cached.savedAt < CACHE_TTL_MS && Array.isArray(cached.releases) && cached.releases.length) {
            if (cached.manifest?.versionName) currentManifest = cached.manifest;
            releaseArchive = cached.releases;
            selectedTag = releaseArchive[0].tag;
            projectLatestToPage(cached.syncLabel || '已实时同步', true);
            if (refreshBtn) {
              refreshBtn.disabled = false;
              refreshBtn.textContent = '刷新';
            }
            return;
          }
        }
      } catch (_) {
        /* ignore sessionStorage errors */
      }
    }

    try {
      const [giteeRes, githubRes, manifestRes] = await Promise.allSettled([
        fetchJsonWithTimeout(REPO_GITEE_RELEASES_API, 7000),
        fetchJsonWithTimeout(REPO_GITHUB_RELEASES_API, 7000),
        fetchRemoteManifest()
      ]);

      const giteeItems = giteeRes.status === 'fulfilled' ? giteeRes.value : [];
      const githubItems = githubRes.status === 'fulfilled' ? githubRes.value : [];
      const remoteManifest = manifestRes.status === 'fulfilled' ? manifestRes.value : null;

      if (remoteManifest?.versionName) {
        currentManifest = remoteManifest;
      }

      const merged = mergeReleaseLists(giteeItems, githubItems);
      const sources = [];
      if (giteeRes.status === 'fulfilled' && Array.isArray(giteeItems) && giteeItems.length) sources.push('Gitee');
      if (githubRes.status === 'fulfilled' && Array.isArray(githubItems) && githubItems.length) sources.push('GitHub');

      if (merged.length) {
        releaseArchive = merged;
        selectedTag = merged[0].tag;
        const syncLabel = sources.length ? `已实时同步 · ${sources.join(' + ')}` : '已同步本地清单';
        try {
          sessionStorage.setItem(
            CACHE_KEY,
            JSON.stringify({ savedAt: Date.now(), releases: merged, manifest: currentManifest, syncLabel })
          );
        } catch (_) {
          /* ignore storage quota errors */
        }
        projectLatestToPage(syncLabel, sources.length > 0);
      } else {
        projectLatestToPage('离线本地清单', false);
      }
    } catch (_) {
      projectLatestToPage('离线本地清单', false);
    } finally {
      if (refreshBtn) {
        refreshBtn.disabled = false;
        refreshBtn.textContent = '刷新';
      }
    }
  }

  const refreshBtn = $('#refresh-releases-btn');
  if (refreshBtn) {
    refreshBtn.addEventListener('click', () => {
      syncLiveReleases(true);
    });
  }

  projectLatestToPage('实时同步中…', false);
  syncLiveReleases(false);

  const copyShaBtn = $('#copy-sha-btn');
  if (copyShaBtn) {
    copyShaBtn.addEventListener('click', () => {
      const code = $('#sha256-code')?.textContent || '';
      if (!code || copyShaBtn.disabled || !navigator.clipboard) return;
      navigator.clipboard.writeText(code).then(() => {
        copyShaBtn.textContent = '已复制';
        window.setTimeout(() => {
          copyShaBtn.textContent = '复制校验码';
        }, 1600);
      }).catch(() => {});
    });
  }
})();
