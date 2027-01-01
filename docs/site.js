(() => {
  "use strict";

  const RELEASE_API = "https://api.github.com/repos/thedreamty/koda/releases/latest";
  const STORAGE_LANG_KEY = "koda_pages_lang";

  const FALLBACK_RELEASE = {
    tagName: "v1.1.1",
    htmlUrl: "https://github.com/thedreamty/koda/releases/tag/v1.1.1",
    body: "",
    assets: {
      "arm64-v8a": {
        url: "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-arm64-v8a.apk",
        size: 23247028
      },
      "armeabi-v7a": {
        url: "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-armeabi-v7a.apk",
        size: 18085196
      },
      "universal": {
        url: "https://github.com/thedreamty/koda/releases/download/v1.1.1/koda-v1.1.1-universal.apk",
        size: 72919090
      }
    }
  };

  const SCREENS = [
    { id: "home", src: "screenshots/home.png", altKey: "screens.home.alt" },
    { id: "player", src: "screenshots/player.png", altKey: "screens.player.alt" },
    { id: "playlists", src: "screenshots/playlists.png", altKey: "screens.playlists.alt" },
    { id: "search", src: "screenshots/search.png", altKey: "screens.search.alt" },
    { id: "settings", src: "screenshots/settings.png", altKey: "screens.settings.alt" }
  ];

  const I18N = {
    ru: {
      pageTitle: "Koda: музыкальный плеер для Android",
      skip: "Перейти к содержимому",
      "nav.aria": "Основная навигация",
      "nav.mobileAria": "Мобильная навигация",
      "nav.screens": "Экраны",
      "nav.features": "Фишки",
      "nav.download": "Скачать",
      "nav.downloadShort": "APK",
      "nav.privacy": "Приватность",
      "nav.menu": "Меню",
      "lang.aria": "Язык страницы",
      "hero.lead": "Локальный плеер для Android в стиле Material 3 Expressive: тексты с переводом, импорт плейлистов и Discord.",
      "hero.ctaDownload": "Скачать APK",
      "hero.ctaGithub": "GitHub",
      "hero.stageAria": "Скриншоты приложения Koda",
      "screens.title": "Пять экранов приложения",
      "screens.subtitle": "На скриншотах показаны демонстрационные треки и обложки.",
      "screens.tablistAria": "Экраны Koda",
      "screens.prev": "Предыдущий экран",
      "screens.next": "Следующий экран",
      "screens.home.title": "Главная",
      "screens.home.desc": "Треки, альбомы, исполнители и папки",
      "screens.home.alt": "Главный экран Koda с исполнителями и недавними треками",
      "screens.player.title": "Плеер",
      "screens.player.desc": "Визуализатор, тексты с переводом, очередь",
      "screens.player.alt": "Экран плеера Koda с визуализатором обложки и волнистым слайдером",
      "screens.playlists.title": "Библиотека",
      "screens.playlists.desc": "Любимые, Топ 100 и плейлисты",
      "screens.playlists.alt": "Раздел Библиотека с подборками Любимые, Топ 100 и плейлистами",
      "screens.search.title": "Поиск и импорт",
      "screens.search.desc": "Сервисы, ссылки и локальные файлы",
      "screens.search.alt": "Экран поиска и импорта плейлистов из сервисов и файлов",
      "screens.settings.title": "Настройки",
      "screens.settings.desc": "Тема, перевод, Discord и обложки",
      "screens.settings.alt": "Экран настроек с темой, языком, переводом и Discord Rich Presence",
      "features.title": "Внутри Koda",
      "visual.wavePauseAria": "Поставить анимацию волны на паузу",
      "visual.wavePlayAria": "Запустить анимацию волны",
      "visual.translationLabel": "Перевод текста",
      "visual.eqLabel": "Эквалайзер",
      "visual.modeBilingual": "Оригинал + перевод",
      "visual.modeTranslatedOnly": "Только перевод",
      "visual.modeOnline": "Онлайн",
      "visual.liked": "Любимые",
      "visual.likedSub": "Избранное",
      "visual.top100": "Топ 100",
      "visual.top100Sub": "Автоподборка",
      "visual.yandex": "Яндекс Музыка",
      "visual.discordListening": "Слушает Koda",
      "visual.discordTrack": "Текущий трек",
      "visual.discordArtist": "Исполнитель · Альбом",
      "features.f1.title": "Тексты, перевод и визуализатор",
      "features.f1.short": "6 источников, пословная подсветка, режимы оригинал/перевод, 5-полосный эквалайзер.",
      "features.f2.title": "Библиотека и Топ 100",
      "features.f2.short": "Честный подсчёт прослушиваний, замена файла и сохранение обложек.",
      "features.f3.title": "Импорт из сервисов и файлов",
      "features.f3.short": "Ссылки, очередь загрузки, сохранение ключей и чистка дубликатов.",
      "features.f4.title": "Discord Rich Presence",
      "features.f4.short": "Показывает текущий трек, обложку и прогресс в статусе Discord.",
      "download.title": "Скачать Koda",
      "download.subtitle": "Обновляется поверх v1.1.0 без потери данных.",
      "download.loading": "Проверяю релиз...",
      "download.ready": "Актуально с GitHub",
      "download.fallback": "Сохранённые ссылки",
      "download.refresh": "Обновить",
      "download.recommended": "Рекомендуется",
      "download.arm64Desc": "Современные смартфоны Android",
      "download.arm32Desc": "Старые 32-битные устройства",
      "download.universalDesc": "Подходит для любой архитектуры",
      "download.btn": "Скачать APK",
      "download.notesSummary": "Что нового в этой версии",
      "download.openRelease": "Открыть релиз на GitHub",
      "download.openChangelog": "Полная история изменений",
      "download.defaultNotes": "Перевод текстов песен и исправление ошибок в плеере, обложках и статистике.\n\n## Что нового\n- Перевод текстов песен прямо в плеере через меню `⋮` с режимами «Оригинал + перевод» и «Только перевод».\n- В настройках появился раздел «Перевод текста»: **онлайн**, **офлайн Google ML Kit** или свой API-ключ (**DeepL**, **Gemini**, **OpenAI**).\n\n## Исправления и улучшения\n- Обложки и отредактированные теги сохраняются при пересканировании медиатеки и папок.\n- Исправлено залипание текста на последней строчке и подсчёт прослушиваний для «Топ 100».\n- Очередь автоматически прокручивается к текущему треку.",
      "download.mbUnit": "МБ",
      "privacy.title": "Приватность",
      "privacy.p1": "Токены и API-ключи зашифрованы на устройстве",
      "privacy.p2": "Только защищённые HTTPS-соединения",
      "privacy.p3": "Проверка цифровой подписи APK перед обновлением",
      "privacy.p4": "Нет рекламы, трекеров и облачного бэкапа ключей",
      "source.title": "Открытый код",
      "source.body": "Лицензия MIT. Сборка из исходников: JDK 17+ и Android SDK 36.",
      "source.repo": "GitHub",
      "source.issues": "Багрепорты",
      "source.license": "MIT",
      "footer.aria": "Ссылки в подвале",
      "footer.releases": "Релизы",
      "footer.changelog": "История изменений",
      "footer.issues": "Багрепорты"
    },
    en: {
      pageTitle: "Koda: Android music player",
      skip: "Skip to content",
      "nav.aria": "Main navigation",
      "nav.mobileAria": "Mobile navigation",
      "nav.screens": "Screens",
      "nav.features": "Features",
      "nav.download": "Download",
      "nav.downloadShort": "APK",
      "nav.privacy": "Privacy",
      "nav.menu": "Menu",
      "lang.aria": "Page language",
      "hero.lead": "Local Android player built with Material 3 Expressive: translated lyrics, playlist import, and Discord status.",
      "hero.ctaDownload": "Download APK",
      "hero.ctaGithub": "GitHub",
      "hero.stageAria": "Koda app screenshots",
      "screens.title": "Five screens inside Koda",
      "screens.subtitle": "Screenshots use demo tracks and artwork.",
      "screens.tablistAria": "Koda screens",
      "screens.prev": "Previous screen",
      "screens.next": "Next screen",
      "screens.home.title": "Home",
      "screens.home.desc": "Tracks, albums, artists, and folders",
      "screens.home.alt": "Koda Home screen showing artists and recent tracks",
      "screens.player.title": "Player",
      "screens.player.desc": "Visualizer, translated lyrics, queue",
      "screens.player.alt": "Koda player screen with reactive artwork shape and wavy seekbar",
      "screens.playlists.title": "Library",
      "screens.playlists.desc": "Liked, Top 100, and playlists",
      "screens.playlists.alt": "Koda Library tab with Liked, Top 100, and playlists",
      "screens.search.title": "Search & import",
      "screens.search.desc": "Services, links, and local files",
      "screens.search.alt": "Koda Search and playlist import screen",
      "screens.settings.title": "Settings",
      "screens.settings.desc": "Theme, translation, Discord, and covers",
      "screens.settings.alt": "Koda Settings screen with theme, language, translation, and Discord options",
      "features.title": "Inside Koda",
      "visual.wavePauseAria": "Pause wave animation",
      "visual.wavePlayAria": "Resume wave animation",
      "visual.translationLabel": "Lyrics translation",
      "visual.eqLabel": "Equalizer",
      "visual.modeBilingual": "Original + translation",
      "visual.modeTranslatedOnly": "Translation only",
      "visual.modeOnline": "Online",
      "visual.liked": "Liked",
      "visual.likedSub": "Favorites",
      "visual.top100": "Top 100",
      "visual.top100Sub": "Auto playlist",
      "visual.yandex": "Yandex Music",
      "visual.discordListening": "Listening to Koda",
      "visual.discordTrack": "Current track",
      "visual.discordArtist": "Artist · Album",
      "features.f1.title": "Lyrics, translation & visualizer",
      "features.f1.short": "6 sources, word-by-word highlight, bilingual mode, 5-band EQ.",
      "features.f2.title": "Library & Top 100",
      "features.f2.short": "Accurate play counts, file replacement, and preserved cover art.",
      "features.f3.title": "Service & file import",
      "features.f3.short": "Links, download queue, encrypted keys, and duplicate cleanup.",
      "features.f4.title": "Discord Rich Presence",
      "features.f4.short": "Shows the current track, cover art, and progress in your Discord status.",
      "download.title": "Download Koda",
      "download.subtitle": "Installs directly over v1.1.0 without losing data.",
      "download.loading": "Checking release...",
      "download.ready": "Live from GitHub",
      "download.fallback": "Saved release links",
      "download.refresh": "Refresh",
      "download.recommended": "Recommended",
      "download.arm64Desc": "Most modern Android phones",
      "download.arm32Desc": "Older 32-bit Android devices",
      "download.universalDesc": "Works on any architecture",
      "download.btn": "Download APK",
      "download.notesSummary": "What changed in this release",
      "download.openRelease": "Open release on GitHub",
      "download.openChangelog": "Full changelog",
      "download.defaultNotes": "Lyrics translation and bug fixes across playback, covers, and stats.\n\n## What's new\n- Translate lyrics directly inside the player via `⋮` in bilingual or translation-only mode.\n- New **Lyrics translation** settings section: **online**, **offline Google ML Kit**, or your own API key (**DeepL**, **Gemini**, **OpenAI**).\n\n## Fixes & improvements\n- Custom covers and edited tags survive library and folder rescans.\n- Fixed lyrics getting stuck on the last line and accurate Top 100 play counting.\n- Queue scrolls directly to the current track when opened.",
      "download.mbUnit": "MB",
      "privacy.title": "Privacy",
      "privacy.p1": "Tokens and API keys stay encrypted on device",
      "privacy.p2": "HTTPS-only network connections",
      "privacy.p3": "APK signature check before installing updates",
      "privacy.p4": "No ads, trackers, or cloud backup of keys",
      "source.title": "Open source",
      "source.body": "MIT license. Build from source with JDK 17+ and Android SDK 36.",
      "source.repo": "GitHub",
      "source.issues": "Issues",
      "source.license": "MIT",
      "footer.aria": "Footer links",
      "footer.releases": "Releases",
      "footer.changelog": "Changelog",
      "footer.issues": "Issues"
    }
  };

  let currentLang = "ru";
  let currentScreenIndex = 1;
  let releaseState = "loading";
  let currentRelease = FALLBACK_RELEASE;

  function isTrustedGitHubUrl(url) {
    try {
      const parsed = new URL(url);
      if (parsed.protocol !== "https:") return false;
      const host = parsed.hostname.toLowerCase();
      return host === "github.com" || host.endsWith(".githubusercontent.com");
    } catch {
      return false;
    }
  }

  function formatMegabytes(bytes, lang) {
    if (!Number.isFinite(bytes) || bytes <= 0) return "";
    const mb = bytes / (1024 * 1024);
    const num = lang === "ru" ? mb.toFixed(1).replace(".", ",") : mb.toFixed(1);
    return `${num} ${I18N[lang]["download.mbUnit"]}`;
  }

  function t(key) {
    return (I18N[currentLang] && I18N[currentLang][key]) || I18N.ru[key] || key;
  }

  function updateReleaseStatusText() {
    const statusEl = document.getElementById("release-status");
    if (!statusEl) return;
    statusEl.dataset.state = releaseState;
    if (releaseState === "loading") statusEl.textContent = t("download.loading");
    else if (releaseState === "ready") statusEl.textContent = t("download.ready");
    else statusEl.textContent = t("download.fallback");
  }

  function appendInlineMarkdown(parent, text) {
    const pattern = /(\*\*[^*]+\*\*|`[^`]+`)/g;
    let lastIndex = 0;
    let match;
    while ((match = pattern.exec(text)) !== null) {
      if (match.index > lastIndex) {
        parent.appendChild(document.createTextNode(text.slice(lastIndex, match.index)));
      }
      const token = match[0];
      if (token.startsWith("**") && token.endsWith("**")) {
        const strong = document.createElement("strong");
        strong.textContent = token.slice(2, -2);
        parent.appendChild(strong);
      } else if (token.startsWith("`") && token.endsWith("`")) {
        const code = document.createElement("code");
        code.textContent = token.slice(1, -1);
        parent.appendChild(code);
      }
      lastIndex = pattern.lastIndex;
    }
    if (lastIndex < text.length) {
      parent.appendChild(document.createTextNode(text.slice(lastIndex)));
    }
  }

  function renderMarkdownNotes(container, markdown) {
    container.textContent = "";
    const lines = String(markdown || "").replace(/\r\n/g, "\n").split("\n");
    let currentList = null;
    let skippingHashesSection = false;

    const flushList = () => {
      if (currentList) {
        container.appendChild(currentList);
        currentList = null;
      }
    };

    lines.forEach((rawLine) => {
      const line = rawLine.trim();
      const headingMatch = line.match(/^#{1,4}\s+(.+)$/);
      if (headingMatch) {
        flushList();
        const headingText = headingMatch[1].trim();
        skippingHashesSection = /sha-256|проверка целостности|файлы и проверка/i.test(headingText);
        if (skippingHashesSection) return;
        const h4 = document.createElement("h4");
        appendInlineMarkdown(h4, headingText);
        container.appendChild(h4);
        return;
      }
      if (skippingHashesSection) return;
      if (!line) {
        flushList();
        return;
      }
      const listMatch = line.match(/^[-*]\s+(.+)$/);
      if (listMatch) {
        if (!currentList) currentList = document.createElement("ul");
        const li = document.createElement("li");
        appendInlineMarkdown(li, listMatch[1]);
        currentList.appendChild(li);
        return;
      }
      flushList();
      const p = document.createElement("p");
      appendInlineMarkdown(p, line);
      container.appendChild(p);
    });
    flushList();
  }

  function applyReleaseToDom() {
    const heroVer = document.getElementById("hero-version");
    const pillVer = document.getElementById("release-version");
    const releaseLink = document.getElementById("release-page-link");
    const notesContainer = document.getElementById("release-notes-content");

    if (heroVer) heroVer.textContent = currentRelease.tagName;
    if (pillVer) pillVer.textContent = currentRelease.tagName;
    if (releaseLink && isTrustedGitHubUrl(currentRelease.htmlUrl)) {
      releaseLink.href = currentRelease.htmlUrl;
    }
    if (notesContainer) {
      renderMarkdownNotes(notesContainer, currentRelease.body || t("download.defaultNotes"));
    }

    ["arm64-v8a", "armeabi-v7a", "universal"].forEach((abi) => {
      const asset = currentRelease.assets[abi];
      const linkEl = document.querySelector(`[data-link-for="${abi}"]`);
      const sizeEl = document.querySelector(`[data-size-for="${abi}"]`);
      if (asset) {
        if (linkEl && isTrustedGitHubUrl(asset.url)) linkEl.href = asset.url;
        if (sizeEl) sizeEl.textContent = formatMegabytes(asset.size, currentLang);
      }
    });

    updateReleaseStatusText();
  }

  function applyLanguage(lang) {
    currentLang = lang === "en" ? "en" : "ru";
    document.documentElement.lang = currentLang;
    document.title = t("pageTitle");

    try {
      localStorage.setItem(STORAGE_LANG_KEY, currentLang);
    } catch {
      // Ignore storage failures
    }

    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.setAttribute("aria-pressed", btn.dataset.lang === currentLang ? "true" : "false");
    });

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.dataset.i18n;
      if (key && el.id !== "release-status") el.textContent = t(key);
    });

    document.querySelectorAll("[data-i18n-aria]").forEach((el) => {
      const key = el.dataset.i18nAria;
      if (key) el.setAttribute("aria-label", t(key));
    });

    document.querySelectorAll("[data-i18n-alt]").forEach((el) => {
      const key = el.dataset.i18nAlt;
      if (key) el.setAttribute("alt", t(key));
    });

    const activeScreen = SCREENS[currentScreenIndex];
    const screenImg = document.getElementById("screen-img");
    if (screenImg && activeScreen) screenImg.setAttribute("alt", t(activeScreen.altKey));

    applyReleaseToDom();
  }

  function selectScreen(index, focusTab, animate) {
    const count = SCREENS.length;
    const prevIndex = currentScreenIndex;
    currentScreenIndex = ((index % count) + count) % count;
    const direction = index < prevIndex ? "prev" : "next";
    const screen = SCREENS[currentScreenIndex];

    const tabs = Array.from(document.querySelectorAll(".screen-tab"));
    tabs.forEach((tab) => {
      const isSelected = tab.dataset.screen === screen.id;
      tab.setAttribute("aria-selected", isSelected ? "true" : "false");
      tab.setAttribute("tabindex", isSelected ? "0" : "-1");
      if (isSelected && focusTab) tab.focus();
    });

    const panel = document.getElementById("screen-panel");
    const img = document.getElementById("screen-img");
    const counter = document.getElementById("screen-counter");

    if (panel) panel.setAttribute("aria-labelledby", `tab-${screen.id}`);
    if (counter) counter.textContent = `${currentScreenIndex + 1} / ${count}`;

    if (img) {
      const prefersReduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
      img.classList.remove("screen-enter-next", "screen-enter-prev");
      if (animate && !prefersReduced && index !== prevIndex) {
        void img.offsetWidth;
        img.src = screen.src;
        img.alt = t(screen.altKey);
        img.classList.add(direction === "prev" ? "screen-enter-prev" : "screen-enter-next");
      } else {
        img.src = screen.src;
        img.alt = t(screen.altKey);
      }
    }
  }

  function preloadScreens() {
    SCREENS.forEach((s) => {
      const pre = new Image();
      pre.src = s.src;
    });
  }

  function parseGitHubRelease(data) {
    if (!data || typeof data.tag_name !== "string" || !data.tag_name.trim()) return null;
    const assetsList = Array.isArray(data.assets) ? data.assets : [];
    const parsedAssets = {};
    const findAsset = (matcher) =>
      assetsList.find((item) => item && typeof item.name === "string" && matcher(item.name.toLowerCase()));

    const candidates = {
      "arm64-v8a": findAsset((n) => n.endsWith(".apk") && n.includes("arm64-v8a")),
      "armeabi-v7a": findAsset((n) => n.endsWith(".apk") && n.includes("armeabi-v7a")),
      "universal": findAsset(
        (n) =>
          n.endsWith(".apk") &&
          (n.includes("universal") || (!n.includes("arm64-v8a") && !n.includes("armeabi-v7a") && !n.includes("x86")))
      )
    };

    Object.keys(candidates).forEach((abi) => {
      const raw = candidates[abi];
      if (!raw || !isTrustedGitHubUrl(raw.browser_download_url)) return;
      parsedAssets[abi] = {
        url: raw.browser_download_url,
        size: Number(raw.size) || 0
      };
    });

    if (Object.keys(parsedAssets).length === 0) return null;

    return {
      tagName: data.tag_name.trim(),
      htmlUrl: isTrustedGitHubUrl(data.html_url) ? data.html_url : FALLBACK_RELEASE.htmlUrl,
      body: typeof data.body === "string" ? data.body.trim() : "",
      assets: { ...FALLBACK_RELEASE.assets, ...parsedAssets }
    };
  }

  async function fetchLatestRelease() {
    const refreshBtn = document.getElementById("refresh-release");
    releaseState = "loading";
    updateReleaseStatusText();
    if (refreshBtn) refreshBtn.disabled = true;

    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), 7000);

    try {
      const res = await fetch(RELEASE_API, {
        headers: { Accept: "application/vnd.github+json" },
        signal: controller.signal
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const json = await res.json();
      const parsed = parseGitHubRelease(json);
      if (!parsed) throw new Error("Empty APK assets");
      currentRelease = parsed;
      releaseState = "ready";
    } catch {
      currentRelease = FALLBACK_RELEASE;
      releaseState = "fallback";
    } finally {
      window.clearTimeout(timer);
      if (refreshBtn) refreshBtn.disabled = false;
      applyReleaseToDom();
    }
  }

  function setupWaveToggle() {
    const btn = document.getElementById("wave-toggle");
    const svg = document.getElementById("expressive-wave");
    if (!btn || !svg) return;
    const icon = btn.querySelector(".ms-icon");

    const syncAria = (playing) => {
      btn.setAttribute("aria-pressed", playing ? "true" : "false");
      btn.setAttribute("aria-label", t(playing ? "visual.wavePauseAria" : "visual.wavePlayAria"));
      if (icon) icon.textContent = playing ? "pause" : "play_arrow";
      svg.classList.toggle("is-paused", !playing);
    };

    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (reduced) syncAria(false);

    btn.addEventListener("click", () => {
      const nextPlaying = btn.getAttribute("aria-pressed") !== "true";
      syncAria(nextPlaying);
    });
  }

  function setupCapsuleHeader() {
    const header = document.getElementById("site-header");
    if (!header) return;
    const sync = () => {
      header.classList.toggle("is-scrolled", window.scrollY > 24);
    };
    sync();
    window.addEventListener("scroll", sync, { passive: true });
  }

  function setupScrollSpy() {
    if (!("IntersectionObserver" in window)) return;
    const links = Array.from(document.querySelectorAll(".desktop-nav a[data-nav]"));
    const sections = links
      .map((link) => document.getElementById(link.dataset.nav))
      .filter(Boolean);
    if (sections.length === 0) return;

    const setActive = (id) => {
      links.forEach((link) => {
        if (link.dataset.nav === id) link.setAttribute("aria-current", "location");
        else link.removeAttribute("aria-current");
      });
    };

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((e) => e.isIntersecting)
          .sort((a, b) => b.intersectionRatio - a.intersectionRatio)[0];
        if (visible) setActive(visible.target.id);
      },
      { rootMargin: "-35% 0px -45% 0px", threshold: [0.1, 0.35, 0.6] }
    );
    sections.forEach((sec) => observer.observe(sec));
  }

  function setupMobileMenu() {
    const toggle = document.getElementById("menu-toggle");
    const menu = document.getElementById("mobile-nav");
    if (!toggle || !menu) return;

    const setOpen = (open, restoreFocus) => {
      toggle.setAttribute("aria-expanded", open ? "true" : "false");
      menu.hidden = !open;
      if (!open && restoreFocus) toggle.focus();
    };

    toggle.addEventListener("click", () => setOpen(menu.hidden, false));
    menu.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", () => setOpen(false, false));
    });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && !menu.hidden) setOpen(false, true);
    });
    document.addEventListener("click", (event) => {
      if (menu.hidden) return;
      if (!menu.contains(event.target) && !toggle.contains(event.target)) {
        setOpen(false, false);
      }
    });
  }

  function setupReveal() {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    if (!("IntersectionObserver" in window)) return;

    const elements = Array.from(document.querySelectorAll(".reveal"));
    const vh = window.innerHeight || 900;
    elements.forEach((el) => {
      const rect = el.getBoundingClientRect();
      if (rect.top > vh * 0.96) el.classList.add("is-hidden");
    });

    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.remove("is-hidden");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.08, rootMargin: "0px 0px -20px 0px" }
    );

    elements.forEach((el) => {
      if (el.classList.contains("is-hidden")) observer.observe(el);
    });
  }

  function init() {
    let savedLang = "ru";
    try {
      const stored = localStorage.getItem(STORAGE_LANG_KEY);
      if (stored === "en" || stored === "ru") savedLang = stored;
    } catch {
      savedLang = "ru";
    }

    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const nextLang = btn.dataset.lang;
        if (nextLang && nextLang !== currentLang) applyLanguage(nextLang);
      });
    });

    const tabs = Array.from(document.querySelectorAll(".screen-tab"));
    tabs.forEach((tab, idx) => {
      tab.addEventListener("click", () => selectScreen(idx, false, true));
      tab.addEventListener("keydown", (event) => {
        let next = null;
        if (event.key === "ArrowDown" || event.key === "ArrowRight") next = idx + 1;
        else if (event.key === "ArrowUp" || event.key === "ArrowLeft") next = idx - 1;
        else if (event.key === "Home") next = 0;
        else if (event.key === "End") next = tabs.length - 1;
        if (next !== null) {
          event.preventDefault();
          selectScreen(next, true, true);
        }
      });
    });

    const prevBtn = document.getElementById("screen-prev");
    const nextBtn = document.getElementById("screen-next");
    if (prevBtn) prevBtn.addEventListener("click", () => selectScreen(currentScreenIndex - 1, false, true));
    if (nextBtn) nextBtn.addEventListener("click", () => selectScreen(currentScreenIndex + 1, false, true));

    const refreshBtn = document.getElementById("refresh-release");
    if (refreshBtn) refreshBtn.addEventListener("click", fetchLatestRelease);

    setupWaveToggle();
    setupCapsuleHeader();
    setupScrollSpy();
    setupMobileMenu();
    applyLanguage(savedLang);
    selectScreen(1, false, false);
    setupReveal();
    fetchLatestRelease();

    if ("requestIdleCallback" in window) {
      window.requestIdleCallback(preloadScreens);
    } else {
      window.setTimeout(preloadScreens, 800);
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
