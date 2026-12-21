/* SPD Stream Hub 2.0 — Transparent Chat Overlay Client (/ws/chat) */
(function () {
  "use strict";

  const SVG_NS = "http://www.w3.org/2000/svg";
  const MAX_BUFFER = 60;
  const FADE_TRANSITION_MS = 620;

  const CROWN_URLS = {
    gold: "/static/assets/crowns/crown.png",
    silver: "/static/assets/crowns/crown_silver.png",
    bronze: "/static/assets/crowns/crown_bronze.png",
    heat: "/static/assets/crowns/crown_heat.png",
  };

  const DEFAULT_PLATFORM_COLORS = {
    twitch: "#9146ff",
    youtube: "#ff4e45",
    tiktok: "#fe2c55",
  };

  const USER_COLOR_PALETTE = [
    "#ff7b72",
    "#ffa657",
    "#f2cc60",
    "#7ee787",
    "#56d4dd",
    "#79c0ff",
    "#d2a8ff",
    "#ff9bce",
    "#a5d6ff",
    "#f7c768",
  ];

  const DEFAULT_CONFIG = {
    shared: {
      font_family: "SPD Pixel",
      custom_font_family: "",
      text_color: "#f4f6fb",
      line_height: 1.35,
      message_gap_px: 6,
      message_bg_color: "#0d1117",
      message_radius_px: 6,
      animation: "slide",
      text_outline_mode: "thin",
      text_outline_color: "#000000",
      drop_shadow_mode: "pixel",
      drop_shadow_color: "#000000",
      show_platform_icons: true,
      platform_icon_color_mode: "brand",
      username_color_mode: "user",
      custom_username_color: "#f2b749",
      platform_colors: { ...DEFAULT_PLATFORM_COLORS },
      use_role_colors: false,
      broadcaster_color: "#f2b749",
      mod_color: "#34d399",
      sub_color: "#60a5fa",
      show_role_badges: true,
      show_crowns: true,
      show_emotes: true,
      yt_emote_prefix: "",
      commands_mode: "whitelist",
      command_whitelist: [],
      bot_replies_mode: "whitelist",
      reply_whitelist: [],
      show_donations: true,
      show_follows: true,
      show_first_words: true,
      custom_css: "",
    },
    slots: {
      main: {
        fade_sec: 0,
        font_size_px: 16,
        max_messages: 30,
        align: "left",
        direction: "bottom-up",
        message_bg_opacity: 0.0,
        platforms: { twitch: true, youtube: true, tiktok: true },
      },
      vertical: {
        fade_sec: 20,
        font_size_px: 18,
        max_messages: 12,
        align: "left",
        direction: "bottom-up",
        message_bg_opacity: 0.0,
        platforms: { twitch: true, youtube: true, tiktok: true },
      },
    },
  };

  const DONATION_KINDS = new Set([
    "donation",
    "gift",
    "tiktok_gift",
    "superchat",
    "supersticker",
    "youtube_jewels",
    "bits",
    "cheer",
    "sub",
    "resub",
    "giftsub",
    "member",
    "membership",
    "youtube_member",
    "youtube_membership",
    "kofi",
    "tip",
    "twitch_sub",
    "twitch_resub",
    "twitch_giftsub",
    "twitch_cheer",
  ]);

  const FOLLOW_KINDS = new Set([
    "follow",
    "tiktok_follow",
    "twitch_follow",
    "youtube_follow",
  ]);

  const params = new URLSearchParams(window.location.search);
  const slotName = (params.get("slot") || "main").toLowerCase() === "vertical" ? "vertical" : "main";

  const rootEl = document.getElementById("chatRoot");
  const listEl = document.getElementById("chatList");
  const customStyleEl = document.getElementById("customOverlayCss");
  if (rootEl) rootEl.dataset.slot = slotName;

  let config = mergeConfig(DEFAULT_CONFIG, {});
  let crownsMap = {};
  let ytEmotesMap = new Map();
  let rawEntries = []; // { type: "chat_message"|"chat_event", item, arrivedAt, expired, key }
  let seenIds = new Set();
  let renderedNodes = new Map(); // key -> { el, fadeTimer, removeTimer }
  let entrySeq = 0;
  let ws = null;
  let reconnectDelay = 1000;
  let reconnectTimer = null;

  /* ---------------- Helpers ---------------- */
  function mergeConfig(base, incoming) {
    const src = incoming && typeof incoming === "object" ? incoming : {};
    const bShared = base.shared || DEFAULT_CONFIG.shared;
    const iShared = src.shared && typeof src.shared === "object" ? src.shared : {};
    const bSlots = base.slots || DEFAULT_CONFIG.slots;
    const iSlots = src.slots && typeof src.slots === "object" ? src.slots : {};

    function mergeSlot(defSlot, inSlot) {
      const s = inSlot && typeof inSlot === "object" ? inSlot : {};
      return {
        ...defSlot,
        ...s,
        platforms: {
          ...(defSlot.platforms || { twitch: true, youtube: true, tiktok: true }),
          ...(s.platforms && typeof s.platforms === "object" ? s.platforms : {}),
        },
      };
    }

    return {
      shared: {
        ...bShared,
        ...iShared,
        platform_colors: {
          ...DEFAULT_PLATFORM_COLORS,
          ...(bShared.platform_colors || {}),
          ...(iShared.platform_colors && typeof iShared.platform_colors === "object"
            ? iShared.platform_colors
            : {}),
        },
        command_whitelist: normalizeList(
          iShared.command_whitelist !== undefined ? iShared.command_whitelist : bShared.command_whitelist
        ),
        reply_whitelist: normalizeList(
          iShared.reply_whitelist !== undefined ? iShared.reply_whitelist : bShared.reply_whitelist
        ),
      },
      slots: {
        main: mergeSlot(bSlots.main || DEFAULT_CONFIG.slots.main, iSlots.main),
        vertical: mergeSlot(bSlots.vertical || DEFAULT_CONFIG.slots.vertical, iSlots.vertical),
      },
    };
  }

  function getSlotConfig() {
    return (config.slots && config.slots[slotName]) || DEFAULT_CONFIG.slots[slotName];
  }

  function normalizeCmd(value) {
    return String(value || "")
      .trim()
      .toLowerCase()
      .replace(/^!+/, "");
  }

  function normalizeList(list) {
    if (!Array.isArray(list)) return [];
    const seen = new Set();
    const out = [];
    for (const raw of list) {
      const v = normalizeCmd(raw);
      if (v && !seen.has(v)) {
        seen.add(v);
        out.push(v);
      }
    }
    return out;
  }

  function safeImageUrl(url) {
    if (typeof url !== "string") return "";
    const trimmed = url.trim();
    if (!trimmed) return "";
    if (trimmed.startsWith("/static/")) return trimmed;
    if (/^https:\/\//i.test(trimmed)) return trimmed;
    return "";
  }

  function isSafeColor(val) {
    if (typeof val !== "string") return false;
    const t = val.trim();
    return /^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$/.test(t);
  }

  function hexToRgba(hex, opacity) {
    const a = Math.max(0, Math.min(1, Number(opacity) || 0));
    if (!isSafeColor(hex)) return `rgba(13, 17, 23, ${a})`;
    let clean = hex.trim().slice(1);
    if (clean.length === 3) {
      clean = clean[0] + clean[0] + clean[1] + clean[1] + clean[2] + clean[2];
    }
    const r = parseInt(clean.slice(0, 2), 16);
    const g = parseInt(clean.slice(2, 4), 16);
    const b = parseInt(clean.slice(4, 6), 16);
    return `rgba(${r}, ${g}, ${b}, ${a})`;
  }

  function sanitizeFontName(name) {
    return String(name || "")
      .replace(/[;{}<>\\"]/g, "")
      .trim()
      .slice(0, 80);
  }

  function resolveFontStack(shared) {
    const fam = String(shared.font_family || "SPD Pixel");
    if (fam === "System Sans") {
      return '"Segoe UI", system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    }
    if (fam === "Monospace") {
      return 'ui-monospace, Consolas, "Cascadia Code", monospace';
    }
    if (fam === "Custom") {
      const custom = sanitizeFontName(shared.custom_font_family);
      if (custom) return `"${custom}", "Segoe UI", system-ui, sans-serif`;
    }
    return '"SPD Pixel", "Courier New", monospace';
  }

  function buildTextShadow(shared) {
    const shadows = [];
    const outlineMode = String(shared.text_outline_mode || "none").toLowerCase();
    const outlineColor = isSafeColor(shared.text_outline_color) ? shared.text_outline_color : "#000000";
    let outlinePx = 0;

    if (outlineMode === "thin") {
      outlinePx = 1;
      addRing(shadows, 1, outlineColor);
    } else if (outlineMode === "medium") {
      outlinePx = 2;
      addRing(shadows, 1, outlineColor);
      addRing(shadows, 2, outlineColor);
    } else if (outlineMode === "thick") {
      outlinePx = 3;
      addRing(shadows, 1, outlineColor);
      addRing(shadows, 2, outlineColor);
      addRing(shadows, 3, outlineColor);
    }

    const shadowMode = String(shared.drop_shadow_mode || "none").toLowerCase();
    const shadowColor = isSafeColor(shared.drop_shadow_color) ? shared.drop_shadow_color : "#000000";
    if (shadowMode === "pixel") {
      const off = outlinePx > 0 ? outlinePx + 1 : 2;
      shadows.push(`${off}px ${off}px 0 ${shadowColor}`);
    } else if (shadowMode === "soft") {
      shadows.push(`0 ${Math.max(2, outlinePx + 1)}px 6px ${shadowColor}`);
    } else if (shadowMode === "strong") {
      shadows.push(`0 ${Math.max(2, outlinePx + 1)}px 6px ${shadowColor}`);
      shadows.push(`0 ${Math.max(3, outlinePx + 2)}px 12px ${shadowColor}`);
    }

    return shadows.length ? shadows.join(", ") : "none";
  }

  function addRing(arr, r, color) {
    const dirs = [
      [-1, 0],
      [1, 0],
      [0, -1],
      [0, 1],
      [-1, -1],
      [1, -1],
      [-1, 1],
      [1, 1],
    ];
    for (const [dx, dy] of dirs) {
      arr.push(`${dx * r}px ${dy * r}px 0 ${color}`);
    }
  }

  function hashString(str) {
    let h = 2166136261;
    const s = String(str || "");
    for (let i = 0; i < s.length; i++) {
      h ^= s.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return h >>> 0;
  }

  function resolveUsernameColor(item, shared) {
    const plat = String(item.platform || "").toLowerCase();
    if (shared.use_role_colors) {
      if (item.is_broadcaster && isSafeColor(shared.broadcaster_color)) return shared.broadcaster_color;
      if (item.is_mod && isSafeColor(shared.mod_color)) return shared.mod_color;
      if (item.is_subscriber && isSafeColor(shared.sub_color)) return shared.sub_color;
    }

    const mode = String(shared.username_color_mode || "user").toLowerCase();
    if (mode === "platform") {
      const pColors = shared.platform_colors || DEFAULT_PLATFORM_COLORS;
      const pc = pColors[plat] || DEFAULT_PLATFORM_COLORS[plat];
      if (isSafeColor(pc)) return pc;
    } else if (mode === "custom") {
      if (isSafeColor(shared.custom_username_color)) return shared.custom_username_color;
    }

    if (isSafeColor(item.user_color)) return item.user_color;
    const idx = hashString(item.username || item.display_name || "user") % USER_COLOR_PALETTE.length;
    return USER_COLOR_PALETTE[idx];
  }

  /* ---------------- SVG Icon Builders (no innerHTML) ---------------- */
  function createSvg(viewBox, cls) {
    const svg = document.createElementNS(SVG_NS, "svg");
    svg.setAttribute("viewBox", viewBox);
    svg.setAttribute("class", cls);
    svg.setAttribute("aria-hidden", "true");
    return svg;
  }

  function svgPath(svg, d, fill) {
    const p = document.createElementNS(SVG_NS, "path");
    p.setAttribute("d", d);
    p.setAttribute("fill", fill);
    svg.appendChild(p);
    return p;
  }

  function createPlatformIcon(platform, shared) {
    const plat = String(platform || "").toLowerCase();
    const mono = shared.platform_icon_color_mode === "monochrome";
    const pColors = shared.platform_colors || DEFAULT_PLATFORM_COLORS;

    if (plat === "twitch") {
      const svg = createSvg("0 0 24 24", "chat-plat-icon plat-twitch");
      const color = mono ? "currentColor" : (isSafeColor(pColors.twitch) ? pColors.twitch : "#9146ff");
      svgPath(svg, "M4 2L2 6v14h5v3h3l3-3h4l5-5V2H4zm16 12l-3 3h-5l-3 3v-3H5V4h15v10z", color);
      svgPath(svg, "M15 7h2v5h-2zM10 7h2v5h-2z", color);
      return svg;
    }
    if (plat === "youtube") {
      const svg = createSvg("0 0 24 24", "chat-plat-icon plat-youtube");
      const color = mono ? "currentColor" : (isSafeColor(pColors.youtube) ? pColors.youtube : "#ff4e45");
      svgPath(
        svg,
        "M23 7.2a3 3 0 0 0-2.1-2.1C19 4.6 12 4.6 12 4.6s-7 0-8.9.5A3 3 0 0 0 1 7.2 31 31 0 0 0 .5 12 31 31 0 0 0 1 16.8a3 3 0 0 0 2.1 2.1c1.9.5 8.9.5 8.9.5s7 0 8.9-.5a3 3 0 0 0 2.1-2.1A31 31 0 0 0 23.5 12 31 31 0 0 0 23 7.2z",
        color
      );
      svgPath(svg, "M9.8 15.2V8.8l5.8 3.2-5.8 3.2z", mono ? "#000000" : "#ffffff");
      return svg;
    }
    if (plat === "tiktok") {
      const svg = createSvg("0 0 24 24", "chat-plat-icon plat-tiktok");
      const d =
        "M16.5 3c.5 2.4 2 4.1 4.5 4.4v3.2c-1.7 0-3.2-.5-4.5-1.4v6.1a6 6 0 1 1-5.2-6v3.3a2.8 2.8 0 1 0 2 2.7V3h3.2z";
      if (mono) {
        svgPath(svg, d, "currentColor");
      } else {
        const cyan = document.createElementNS(SVG_NS, "path");
        cyan.setAttribute("d", d);
        cyan.setAttribute("fill", "#25f4ee");
        cyan.setAttribute("transform", "translate(-0.7, -0.5)");
        svg.appendChild(cyan);

        const pink = document.createElementNS(SVG_NS, "path");
        pink.setAttribute("d", d);
        pink.setAttribute("fill", isSafeColor(pColors.tiktok) ? pColors.tiktok : "#fe2c55");
        pink.setAttribute("transform", "translate(0.7, 0.5)");
        svg.appendChild(pink);

        svgPath(svg, d, "#ffffff");
      }
      return svg;
    }
    return null;
  }

  function createFallbackRoleIcon(role) {
    if (role === "broadcaster") {
      const svg = createSvg("0 0 16 16", "chat-role-icon role-broadcaster");
      svgPath(svg, "M2 12L1 5l4 3 3-5 3 5 4-3-1 7H2zm0 1h12v2H2v-2z", "#f2b749");
      return svg;
    }
    if (role === "mod") {
      const svg = createSvg("0 0 16 16", "chat-role-icon role-mod");
      svgPath(svg, "M8 1L2 3.5v4.3c0 3.5 2.6 6.2 6 7.2 3.4-1 6-3.7 6-7.2V3.5L8 1zm0 2.4L12 5v2.8c0 2.3-1.6 4.2-4 5.1-2.4-.9-4-2.8-4-5.1V5l4-1.6z", "#34d399");
      return svg;
    }
    if (role === "sub") {
      const svg = createSvg("0 0 16 16", "chat-role-icon role-sub");
      svgPath(svg, "M8 1.5l2 4.1 4.5.6-3.3 3.2.8 4.5L8 11.7l-4 2.2.8-4.5L1.5 6.2 6 5.6 8 1.5z", "#60a5fa");
      return svg;
    }
    return null;
  }

  /* ---------------- Filtering & Visibility ---------------- */
  function evaluateChatMessage(item, shared, slotCfg) {
    const plat = String(item.platform || "").toLowerCase();
    if (plat && slotCfg.platforms && slotCfg.platforms[plat] === false) {
      return { visible: false, dimmed: false };
    }

    if (item.is_bot) {
      const botMode = String(shared.bot_replies_mode || "whitelist").toLowerCase();
      if (botMode === "show") return { visible: true, dimmed: false };
      const replyCmd = normalizeCmd(item.reply_cmd);
      const allowed = new Set(normalizeList(shared.reply_whitelist));
      return { visible: Boolean(replyCmd && allowed.has(replyCmd)), dimmed: false };
    }

    if (item.is_command) {
      const cmdMode = String(shared.commands_mode || "whitelist").toLowerCase();
      if (cmdMode === "show") return { visible: true, dimmed: false };
      if (cmdMode === "dim") return { visible: true, dimmed: true };
      const cmdName = normalizeCmd(item.command_name || extractCommandName(item.message));
      const allowed = new Set(normalizeList(shared.command_whitelist));
      return { visible: Boolean(cmdName && allowed.has(cmdName)), dimmed: false };
    }

    return { visible: true, dimmed: false };
  }

  function extractCommandName(text) {
    const trimmed = String(text || "").trim();
    if (!trimmed.startsWith("!")) return "";
    const first = trimmed.slice(1).split(/\s+/)[0] || "";
    return normalizeCmd(first);
  }

  function evaluateChatEvent(item, shared, slotCfg) {
    const plat = String(item.platform || "").toLowerCase();
    if (plat && slotCfg.platforms && Object.prototype.hasOwnProperty.call(slotCfg.platforms, plat)) {
      if (slotCfg.platforms[plat] === false) return false;
    }
    const kind = String(item.kind || "").toLowerCase();
    if (kind === "first_words") {
      return shared.show_first_words !== false;
    }
    if (FOLLOW_KINDS.has(kind)) {
      return shared.show_follows !== false;
    }
    if (DONATION_KINDS.has(kind)) {
      return shared.show_donations !== false;
    }
    return shared.show_donations !== false;
  }

  /* ---------------- Emotes & Crowns ---------------- */
  function setYtEmotes(list) {
    const next = new Map();
    if (Array.isArray(list)) {
      for (const em of list) {
        if (!em || typeof em !== "object") continue;
        const name = String(em.name || "").trim();
        const url = safeImageUrl(em.url);
        if (name && url) {
          next.set(name.toLowerCase(), { name, url });
        }
      }
    }
    ytEmotesMap = next;
  }

  function getUserCrowns(item) {
    const uname = String(item.username || "").trim().toLowerCase();
    const live = uname && Array.isArray(crownsMap[uname]) ? crownsMap[uname] : null;
    if (live && live.length > 0) return live;
    if (Array.isArray(item.crowns) && item.crowns.length > 0) return item.crowns;
    return [];
  }

  function createEmoteImg(name, url) {
    const img = document.createElement("img");
    img.className = "chat-emote";
    img.src = url;
    img.alt = name || "emote";
    img.title = name || "";
    img.decoding = "async";
    return img;
  }

  function appendTextWithNamedEmotes(container, segmentText, namedMap, prefixLower) {
    if (!segmentText) return;
    if (ytEmotesMap.size === 0 && namedMap.size === 0) {
      container.appendChild(document.createTextNode(segmentText));
      return;
    }

    // Match :shortcode: tokens first against ytEmotesMap (with optional prefix).
    const colonRe = /:([A-Za-z0-9_+-]+):/g;
    let lastIdx = 0;
    let match;
    while ((match = colonRe.exec(segmentText)) !== null) {
      const tokenRaw = match[1];
      const tokenLower = tokenRaw.toLowerCase();
      let emote = ytEmotesMap.get(tokenLower) || namedMap.get(tokenLower);
      if (!emote && prefixLower && tokenLower.startsWith(prefixLower)) {
        const stripped = tokenLower.slice(prefixLower.length);
        if (stripped) emote = ytEmotesMap.get(stripped);
      }
      if (emote) {
        if (match.index > lastIdx) {
          appendPlainOrNamedWordEmotes(container, segmentText.slice(lastIdx, match.index), namedMap);
        }
        container.appendChild(createEmoteImg(`:${emote.name}:`, emote.url));
        lastIdx = match.index + match[0].length;
      }
    }
    if (lastIdx < segmentText.length) {
      appendPlainOrNamedWordEmotes(container, segmentText.slice(lastIdx), namedMap);
    }
  }

  function appendPlainOrNamedWordEmotes(container, text, namedMap) {
    if (!text) return;
    if (namedMap.size === 0) {
      container.appendChild(document.createTextNode(text));
      return;
    }
    // Split preserving whitespace so unindexed Twitch/TikTok emote names still render.
    const parts = text.split(/(\s+)/);
    for (const part of parts) {
      if (!part) continue;
      if (/^\s+$/.test(part)) {
        container.appendChild(document.createTextNode(part));
        continue;
      }
      const em = namedMap.get(part.toLowerCase());
      if (em) {
        container.appendChild(createEmoteImg(em.name, em.url));
      } else {
        container.appendChild(document.createTextNode(part));
      }
    }
  }

  function appendMessageContent(container, text, item, shared) {
    const raw = String(text ?? "");
    if (!shared.show_emotes) {
      container.appendChild(document.createTextNode(raw));
      return;
    }

    const prefixLower = String(shared.yt_emote_prefix || "").trim().toLowerCase();
    const emotes = Array.isArray(item.emotes) ? item.emotes : [];
    const indexed = [];
    const namedMap = new Map();

    for (const em of emotes) {
      if (!em || typeof em !== "object") continue;
      const url = safeImageUrl(em.url);
      if (!url) continue;
      const name = String(em.name || "emote");
      const hasStart = Number.isInteger(em.start) && em.start >= 0;
      const hasEnd = Number.isInteger(em.end) && em.end >= em.start;
      if (hasStart && hasEnd && em.start < raw.length) {
        let endExcl = em.end;
        const sliceExcl = raw.slice(em.start, em.end);
        const sliceIncl = raw.slice(em.start, em.end + 1);
        if (name && sliceExcl === name) {
          endExcl = em.end;
        } else if (name && sliceIncl === name) {
          endExcl = em.end + 1;
        } else if (em.end < raw.length && em.end - em.start < name.length) {
          endExcl = em.end + 1;
        } else if (em.end === em.start) {
          endExcl = em.end + 1;
        } else {
          endExcl = Math.min(raw.length, em.end + 1);
        }
        indexed.push({ start: em.start, end: Math.min(raw.length, endExcl), name, url });
      } else if (name) {
        namedMap.set(name.toLowerCase(), { name, url });
      }
    }

    if (indexed.length === 0) {
      appendTextWithNamedEmotes(container, raw, namedMap, prefixLower);
      return;
    }

    indexed.sort((a, b) => a.start - b.start || b.end - a.end);
    let cursor = 0;
    for (const span of indexed) {
      if (span.start < cursor) continue;
      if (span.start > cursor) {
        appendTextWithNamedEmotes(container, raw.slice(cursor, span.start), namedMap, prefixLower);
      }
      container.appendChild(createEmoteImg(span.name, span.url));
      cursor = span.end;
    }
    if (cursor < raw.length) {
      appendTextWithNamedEmotes(container, raw.slice(cursor), namedMap, prefixLower);
    }
  }

  /* ---------------- DOM Builders (no innerHTML) ---------------- */
  function appendPrefix(parent, item, shared) {
    const prefix = document.createElement("span");
    prefix.className = "chat-prefix";

    if (shared.show_platform_icons !== false) {
      const icon = createPlatformIcon(item.platform, shared);
      if (icon) prefix.appendChild(icon);
    }

    if (shared.show_role_badges !== false) {
      let hadImageBadge = false;
      const badges = Array.isArray(item.badges) ? item.badges : [];
      for (const b of badges) {
        if (!b || typeof b !== "object") continue;
        const bUrl = safeImageUrl(b.url);
        if (!bUrl) continue;
        const img = document.createElement("img");
        img.className = "chat-badge-img";
        img.src = bUrl;
        img.alt = String(b.name || "badge");
        img.title = String(b.name || "");
        img.decoding = "async";
        prefix.appendChild(img);
        hadImageBadge = true;
      }

      const memberUrl = safeImageUrl(item.member_badge_url);
      if (memberUrl) {
        const mImg = document.createElement("img");
        mImg.className = "chat-member-badge";
        mImg.src = memberUrl;
        mImg.alt = "Member";
        mImg.title = "YouTube Member";
        mImg.decoding = "async";
        prefix.appendChild(mImg);
        hadImageBadge = true;
      }

      if (!hadImageBadge && !item.is_bot) {
        if (item.is_broadcaster) {
          const icon = createFallbackRoleIcon("broadcaster");
          if (icon) prefix.appendChild(icon);
        } else if (item.is_mod) {
          const icon = createFallbackRoleIcon("mod");
          if (icon) prefix.appendChild(icon);
        } else if (item.is_subscriber) {
          const icon = createFallbackRoleIcon("sub");
          if (icon) prefix.appendChild(icon);
        }
      }
    }

    if (shared.show_crowns !== false) {
      const crowns = getUserCrowns(item);
      for (const c of crowns) {
        const cKey = String(c || "").toLowerCase();
        const cUrl = CROWN_URLS[cKey];
        if (!cUrl) continue;
        const cImg = document.createElement("img");
        cImg.className = "chat-crown-img";
        cImg.src = cUrl;
        cImg.alt = `${cKey} crown`;
        cImg.title = `Bestiary ${cKey} crown`;
        cImg.decoding = "async";
        prefix.appendChild(cImg);
      }
    }

    if (prefix.childNodes.length > 0) {
      parent.appendChild(prefix);
    }
  }

  function buildChatMessageElement(item, shared, dimmed, animate) {
    const row = document.createElement("div");
    const anim = animate ? String(shared.animation || "slide").toLowerCase() : "none";
    row.className = `chat-entry chat-msg anim-${anim}${dimmed ? " is-dimmed" : ""}`;
    if (item.is_bot) row.classList.add("is-bot");
    if (item.is_command) row.classList.add("is-command");

    appendPrefix(row, item, shared);

    if (item.is_bot) {
      const botTag = document.createElement("span");
      botTag.className = "chat-bot-tag";
      botTag.textContent = "BOT";
      row.appendChild(botTag);
    }

    const userSpan = document.createElement("span");
    userSpan.className = "chat-username";
    userSpan.style.color = resolveUsernameColor(item, shared);
    userSpan.textContent = String(item.display_name || item.username || "Viewer");
    row.appendChild(userSpan);

    const sep = document.createElement("span");
    sep.className = "chat-sep";
    sep.textContent = ":";
    row.appendChild(sep);

    const body = document.createElement("span");
    body.className = "chat-body";
    appendMessageContent(body, item.message, item, shared);
    row.appendChild(body);

    return row;
  }

  function formatEventTag(kind) {
    const k = String(kind || "").toLowerCase();
    if (k === "first_words") return "FIRST";
    if (FOLLOW_KINDS.has(k)) return "FOLLOW";
    if (k === "tiktok_gift" || k === "gift") return "GIFT";
    if (k === "superchat" || k === "supersticker") return "SUPER";
    if (k === "youtube_jewels") return "JEWELS";
    if (k === "bits" || k === "cheer" || k === "twitch_cheer") return "BITS";
    if (k.includes("member")) return "MEMBER";
    if (k.includes("sub")) return "SUB";
    return "EVENT";
  }

  function buildChatEventElement(item, shared, animate) {
    const kind = String(item.kind || "event").toLowerCase().replace(/[^a-z0-9_-]/g, "");
    const anim = animate ? String(shared.animation || "slide").toLowerCase() : "none";
    const row = document.createElement("div");
    row.className = `chat-entry chat-event kind-${kind} anim-${anim}`;

    const line = document.createElement("span");
    line.className = "chat-event-line";

    if (shared.show_platform_icons !== false) {
      const icon = createPlatformIcon(item.platform, shared);
      if (icon) line.appendChild(icon);
    }

    const tag = document.createElement("span");
    tag.className = "chat-event-tag";
    tag.textContent = formatEventTag(kind);
    line.appendChild(tag);

    if (shared.show_crowns !== false) {
      const crowns = getUserCrowns(item);
      for (const c of crowns) {
        const cKey = String(c || "").toLowerCase();
        const cUrl = CROWN_URLS[cKey];
        if (!cUrl) continue;
        const cImg = document.createElement("img");
        cImg.className = "chat-crown-img";
        cImg.src = cUrl;
        cImg.alt = `${cKey} crown`;
        cImg.decoding = "async";
        line.appendChild(cImg);
      }
    }

    if (item.amount_display) {
      const amt = document.createElement("span");
      amt.className = "chat-event-amount";
      amt.textContent = String(item.amount_display);
      line.appendChild(amt);
    }

    if (item.title) {
      const title = document.createElement("span");
      title.className = "chat-event-title";
      title.textContent = String(item.title);
      line.appendChild(title);
    } else if (item.username) {
      const user = document.createElement("span");
      user.className = "chat-username";
      user.style.color = resolveUsernameColor(item, shared);
      user.textContent = String(item.username);
      line.appendChild(user);
    }

    if (item.subtitle) {
      const sub = document.createElement("span");
      sub.className = "chat-event-subtitle";
      sub.textContent = ` ${String(item.subtitle)}`;
      line.appendChild(sub);
    }

    if (item.message) {
      const sep = document.createElement("span");
      sep.className = "chat-sep";
      sep.textContent = " —";
      line.appendChild(sep);

      const msg = document.createElement("span");
      msg.className = "chat-event-msg";
      appendMessageContent(msg, item.message, item, shared);
      line.appendChild(msg);
    }

    row.appendChild(line);
    return row;
  }

  /* ---------------- Styling & Lifecycle ---------------- */
  function applyStyles() {
    if (!rootEl) return;
    const shared = config.shared || DEFAULT_CONFIG.shared;
    const slotCfg = getSlotConfig();

    const style = rootEl.style;
    style.setProperty("--chat-font", resolveFontStack(shared));
    style.setProperty("--chat-font-size", `${Math.max(8, Math.min(72, Number(slotCfg.font_size_px) || 16))}px`);
    style.setProperty("--chat-line-height", String(Math.max(1.0, Math.min(2.6, Number(shared.line_height) || 1.35))));
    style.setProperty("--chat-text-color", isSafeColor(shared.text_color) ? shared.text_color : "#f4f6fb");
    style.setProperty("--chat-gap", `${Math.max(0, Math.min(40, Number(shared.message_gap_px) || 0))}px`);

    const bgOpacity = Math.max(0, Math.min(1, Number(slotCfg.message_bg_opacity) || 0));
    style.setProperty("--chat-msg-bg", hexToRgba(shared.message_bg_color || "#0d1117", bgOpacity));
    style.setProperty("--chat-msg-radius", `${Math.max(0, Math.min(32, Number(shared.message_radius_px) || 0))}px`);
    if (bgOpacity > 0.01) {
      style.setProperty("--chat-msg-pad-y", "3px");
      style.setProperty("--chat-msg-pad-x", "8px");
    } else {
      style.setProperty("--chat-msg-pad-y", "0px");
      style.setProperty("--chat-msg-pad-x", "0px");
    }

    style.setProperty("--chat-text-shadow", buildTextShadow(shared));

    const align = ["left", "center", "right"].includes(slotCfg.align) ? slotCfg.align : "left";
    const dir = slotCfg.direction === "top-down" ? "top-down" : "bottom-up";
    rootEl.classList.remove("align-left", "align-center", "align-right", "dir-bottom-up", "dir-top-down");
    rootEl.classList.add(`align-${align}`, `dir-${dir}`);

    if (customStyleEl) {
      customStyleEl.textContent = String(shared.custom_css || "");
    }
  }

  function clearTimersFor(nodeRec) {
    if (!nodeRec) return;
    if (nodeRec.fadeTimer) clearTimeout(nodeRec.fadeTimer);
    if (nodeRec.removeTimer) clearTimeout(nodeRec.removeTimer);
    nodeRec.fadeTimer = null;
    nodeRec.removeTimer = null;
  }

  function scheduleFade(entry, nodeRec) {
    clearTimersFor(nodeRec);
    const fadeSec = Number(getSlotConfig().fade_sec) || 0;
    if (fadeSec <= 0) {
      nodeRec.el.classList.remove("is-fading");
      return;
    }
    const elapsedMs = Date.now() - entry.arrivedAt;
    const remainingMs = fadeSec * 1000 - elapsedMs;
    if (remainingMs <= 0) {
      entry.expired = true;
      nodeRec.el.remove();
      renderedNodes.delete(entry.key);
      return;
    }
    nodeRec.fadeTimer = setTimeout(() => {
      nodeRec.el.classList.add("is-fading");
      nodeRec.removeTimer = setTimeout(() => {
        entry.expired = true;
        nodeRec.el.remove();
        renderedNodes.delete(entry.key);
      }, FADE_TRANSITION_MS);
    }, remainingMs);
  }

  function rebuildAll(animateNewOnly) {
    applyStyles();
    if (!listEl) return;

    const shared = config.shared || DEFAULT_CONFIG.shared;
    const slotCfg = getSlotConfig();
    const maxMsg = Math.max(1, Math.min(200, Number(slotCfg.max_messages) || 20));
    const fadeSec = Number(slotCfg.fade_sec) || 0;
    const now = Date.now();

    for (const rec of renderedNodes.values()) {
      clearTimersFor(rec);
    }
    renderedNodes.clear();
    listEl.replaceChildren();

    const visibleEntries = [];
    for (const entry of rawEntries) {
      if (fadeSec > 0 && entry.expired) continue;
      if (fadeSec > 0 && now - entry.arrivedAt >= fadeSec * 1000) {
        entry.expired = true;
        continue;
      }
      if (entry.type === "chat_message") {
        const res = evaluateChatMessage(entry.item, shared, slotCfg);
        if (res.visible) visibleEntries.push({ entry, dimmed: res.dimmed });
      } else if (entry.type === "chat_event") {
        if (evaluateChatEvent(entry.item, shared, slotCfg)) {
          visibleEntries.push({ entry, dimmed: false });
        }
      }
    }

    const slice = visibleEntries.slice(-maxMsg);
    for (const { entry, dimmed } of slice) {
      const el =
        entry.type === "chat_message"
          ? buildChatMessageElement(entry.item, shared, dimmed, Boolean(animateNewOnly && false))
          : buildChatEventElement(entry.item, shared, false);
      listEl.appendChild(el);
      const rec = { el, fadeTimer: null, removeTimer: null };
      renderedNodes.set(entry.key, rec);
      scheduleFade(entry, rec);
    }
  }

  function clearChat() {
    for (const rec of renderedNodes.values()) {
      clearTimersFor(rec);
    }
    renderedNodes.clear();
    rawEntries = [];
    seenIds.clear();
    if (listEl) listEl.replaceChildren();
  }

  function ingestEntry(type, item, opts) {
    if (!item || typeof item !== "object") return;
    const isHistory = Boolean(opts && opts.history);
    const id = item.id ? String(item.id) : "";
    if (id && seenIds.has(id)) return;
    if (id) seenIds.add(id);

    const key = id || `e_${++entrySeq}`;
    const arrivedAt = isHistory ? Date.now() : Date.now();
    const entry = { type, item, arrivedAt, expired: false, key };
    rawEntries.push(entry);
    if (rawEntries.length > MAX_BUFFER) {
      const dropped = rawEntries.shift();
      if (dropped) {
        const rec = renderedNodes.get(dropped.key);
        if (rec) {
          clearTimersFor(rec);
          rec.el.remove();
          renderedNodes.delete(dropped.key);
        }
      }
    }

    if (isHistory) return; // Caller calls rebuildAll() once after loading history.

    const shared = config.shared || DEFAULT_CONFIG.shared;
    const slotCfg = getSlotConfig();
    let el = null;
    if (type === "chat_message") {
      const res = evaluateChatMessage(item, shared, slotCfg);
      if (!res.visible) return;
      el = buildChatMessageElement(item, shared, res.dimmed, true);
    } else if (type === "chat_event") {
      if (!evaluateChatEvent(item, shared, slotCfg)) return;
      el = buildChatEventElement(item, shared, true);
    }
    if (!el || !listEl) return;

    listEl.appendChild(el);
    const rec = { el, fadeTimer: null, removeTimer: null };
    renderedNodes.set(key, rec);
    scheduleFade(entry, rec);

    // Enforce max_messages cap in DOM
    const maxMsg = Math.max(1, Math.min(200, Number(slotCfg.max_messages) || 20));
    while (listEl.children.length > maxMsg) {
      const first = listEl.firstElementChild;
      if (!first) break;
      for (const [k, r] of renderedNodes.entries()) {
        if (r.el === first) {
          clearTimersFor(r);
          renderedNodes.delete(k);
          break;
        }
      }
      first.remove();
    }
  }

  /* ---------------- WebSocket ---------------- */
  function handleFrame(msg) {
    if (!msg || typeof msg !== "object") return;
    const type = String(msg.type || "");

    if (type === "init") {
      if (msg.config) config = mergeConfig(DEFAULT_CONFIG, msg.config);
      if (msg.crowns && typeof msg.crowns === "object") crownsMap = msg.crowns;
      if (Array.isArray(msg.yt_emotes)) setYtEmotes(msg.yt_emotes);
      clearChat();
      if (Array.isArray(msg.history)) {
        for (const h of msg.history) {
          if (!h || typeof h !== "object") continue;
          if (h.item && typeof h.item === "object" && (h.type === "chat_message" || h.type === "chat_event")) {
            ingestEntry(h.type, h.item, { history: true });
          } else {
            const hType = h.kind ? "chat_event" : "chat_message";
            ingestEntry(hType, h, { history: true });
          }
        }
      }
      rebuildAll(false);
      return;
    }

    if (type === "chat_message") {
      ingestEntry("chat_message", msg.item, { history: false });
      return;
    }

    if (type === "chat_event") {
      ingestEntry("chat_event", msg.item, { history: false });
      return;
    }

    if (type === "config_sync") {
      if (msg.config) {
        const prevFade = Number(getSlotConfig().fade_sec) || 0;
        config = mergeConfig(DEFAULT_CONFIG, msg.config);
        const nextFade = Number(getSlotConfig().fade_sec) || 0;
        if (nextFade === 0 && prevFade > 0) {
          // Switching back to persistent revives still-buffered messages.
          for (const e of rawEntries) e.expired = false;
        }
        rebuildAll(false);
      }
      return;
    }

    if (type === "crowns_update") {
      if (msg.crowns && typeof msg.crowns === "object") {
        crownsMap = msg.crowns;
        rebuildAll(false);
      }
      return;
    }

    if (type === "clear_chat") {
      clearChat();
    }
  }

  function connectWs() {
    if (reconnectTimer) {
      clearTimeout(reconnectTimer);
      reconnectTimer = null;
    }
    const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
    const url = `${proto}//${window.location.host}/ws/chat`;

    try {
      ws = new WebSocket(url);
    } catch (_err) {
      scheduleReconnect();
      return;
    }

    ws.onopen = () => {
      reconnectDelay = 1000;
    };

    ws.onmessage = (ev) => {
      try {
        const data = JSON.parse(ev.data);
        handleFrame(data);
      } catch (_err) {
        // Ignore malformed frames
      }
    };

    ws.onclose = () => {
      ws = null;
      scheduleReconnect();
    };

    ws.onerror = () => {
      try {
        ws && ws.close();
      } catch (_err) {}
    };
  }

  function scheduleReconnect() {
    if (reconnectTimer) return;
    reconnectTimer = setTimeout(() => {
      reconnectTimer = null;
      connectWs();
    }, reconnectDelay);
    reconnectDelay = Math.min(5000, Math.floor(reconnectDelay * 1.5));
  }

  applyStyles();
  connectWs();
})();
