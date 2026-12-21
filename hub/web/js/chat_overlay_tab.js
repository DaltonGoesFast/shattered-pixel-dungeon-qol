/* Chat Overlay & TikTok Live Bridge Control Panel Tab */
import { api, toast, escapeHtml, escapeAttr } from "./api.js";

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
    platform_colors: { twitch: "#9146ff", youtube: "#ff4e45", tiktok: "#fe2c55" },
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

const TEST_BUTTONS = [
  { kind: "chat", label: "Chat" },
  { kind: "crown", label: "Crown User" },
  { kind: "yt_emote", label: "YT Emoji" },
  { kind: "command", label: "!Command" },
  { kind: "bot_reply", label: "Bot Reply" },
  { kind: "gift", label: "Gift" },
  { kind: "donation", label: "Donation" },
  { kind: "follow", label: "Follow" },
  { kind: "first_words", label: "First Words" },
];

let ctx = null;
let rootEl = null;
let config = cloneConfig(DEFAULT_CONFIG);
let loaded = false;
let dirty = false;
let saveTimer = null;
let saving = false;
let pendingSave = false;
let previewSlot = "main";
let previewBackdrop = "checker";
let tiktokStatus = {};
let ytEmotes = [];
let ytBadges = [];
let overlayUrls = {
  main: `${location.origin}/chat-overlay?slot=main`,
  vertical: `${location.origin}/chat-overlay?slot=vertical`,
};

function q(sel) {
  return rootEl ? rootEl.querySelector(sel) : null;
}

function normalizeCmd(v) {
  return String(v || "").trim().toLowerCase().replace(/^!+/, "");
}

function normalizeList(list) {
  if (!Array.isArray(list)) return [];
  const seen = new Set();
  const out = [];
  for (const item of list) {
    const n = normalizeCmd(item);
    if (n && !seen.has(n)) {
      seen.add(n);
      out.push(n);
    }
  }
  return out;
}

function cloneConfig(src) {
  const base = DEFAULT_CONFIG;
  const s = src && typeof src === "object" ? src : {};
  const inShared = s.shared && typeof s.shared === "object" ? s.shared : {};
  const inSlots = s.slots && typeof s.slots === "object" ? s.slots : {};

  function cloneSlot(key) {
    const def = base.slots[key];
    const inc = inSlots[key] && typeof inSlots[key] === "object" ? inSlots[key] : {};
    return {
      ...def,
      ...inc,
      platforms: {
        ...def.platforms,
        ...(inc.platforms && typeof inc.platforms === "object" ? inc.platforms : {}),
      },
    };
  }

  return {
    shared: {
      ...base.shared,
      ...inShared,
      platform_colors: {
        ...base.shared.platform_colors,
        ...(inShared.platform_colors && typeof inShared.platform_colors === "object"
          ? inShared.platform_colors
          : {}),
      },
      command_whitelist: normalizeList(
        inShared.command_whitelist !== undefined ? inShared.command_whitelist : base.shared.command_whitelist
      ),
      reply_whitelist: normalizeList(
        inShared.reply_whitelist !== undefined ? inShared.reply_whitelist : base.shared.reply_whitelist
      ),
    },
    slots: {
      main: cloneSlot("main"),
      vertical: cloneSlot("vertical"),
    },
  };
}

function setDirty(flag) {
  dirty = Boolean(flag);
  if (ctx && typeof ctx.markDirty === "function") {
    ctx.markDirty("chat_overlay", dirty);
  }
}

function setSaveStatus(text, cls = "") {
  const el = q("#coSaveStatus");
  if (!el) return;
  el.textContent = text;
  el.className = "muted" + (cls ? ` ${cls}` : "");
}

function scheduleAutoSave() {
  setDirty(true);
  setSaveStatus("Unsaved — auto-saving…", "text-warn");
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    saveChatOverlay({ silent: true });
  }, 350);
}

export function isChatOverlayDirty() {
  return dirty;
}

export async function saveChatOverlay(opts = {}) {
  const silent = Boolean(opts && opts.silent);
  clearTimeout(saveTimer);
  if (saving) {
    pendingSave = true;
    return false;
  }
  saving = true;
  pendingSave = false;
  try {
    const res = await api("/api/admin/chat-overlay", {
      method: "PUT",
      body: JSON.stringify({ config }),
    });
    if (res && res.config && !pendingSave) {
      config = cloneConfig(res.config);
      if (!silent) syncFormFromConfig();
    }
    if (pendingSave) {
      setDirty(true);
      setSaveStatus("Unsaved — auto-saving…", "text-warn");
    } else {
      setDirty(false);
      setSaveStatus("Saved — live in preview & OBS", "text-ok");
    }
    if (!silent) toast("Chat overlay settings saved", "ok");
    return true;
  } catch (e) {
    setSaveStatus("Save failed: " + e.message, "text-danger");
    toast("Chat overlay save failed: " + e.message, "err");
    return false;
  } finally {
    saving = false;
    if (pendingSave) {
      pendingSave = false;
      saveTimer = setTimeout(() => {
        saveChatOverlay({ silent: true });
      }, 250);
    }
  }
}

async function resetDefaults() {
  const doReset = async () => {
    clearTimeout(saveTimer);
    try {
      const res = await api("/api/admin/chat-overlay/reset", {
        method: "POST",
        body: "{}",
      });
      config = cloneConfig((res && res.config) || DEFAULT_CONFIG);
      syncFormFromConfig();
      setDirty(false);
      setSaveStatus("Reset to defaults", "text-ok");
      toast("Chat overlay reset to defaults", "ok");
    } catch (e) {
      toast("Reset failed: " + e.message, "err");
    }
  };

  if (ctx && typeof ctx.openModal === "function") {
    ctx.openModal({
      title: "Reset Chat Overlay Defaults",
      body: "Reset all shared styling, whitelists, custom CSS, and Main/Vertical slot settings to defaults?",
      confirmText: "Reset Defaults",
      danger: true,
      onConfirm: doReset,
    });
  } else {
    await doReset();
  }
}

async function loadOverlayData(opts = {}) {
  const silent = Boolean(opts && opts.silent);
  try {
    const res = await api("/api/admin/chat-overlay");
    if (res && res.config && !dirty) {
      config = cloneConfig(res.config);
    }
    if (res && Array.isArray(res.yt_emotes)) ytEmotes = res.yt_emotes;
    if (res && Array.isArray(res.yt_badges)) ytBadges = res.yt_badges;
    if (res && res.tiktok && typeof res.tiktok === "object") tiktokStatus = res.tiktok;
    if (res && res.urls && typeof res.urls === "object") {
      overlayUrls = {
        main: res.urls.main || `${location.origin}/chat-overlay?slot=main`,
        vertical: res.urls.vertical || `${location.origin}/chat-overlay?slot=vertical`,
      };
    }
    loaded = true;
    syncFormFromConfig();
    renderTikTokCard();
    renderAssetGallery();
  } catch (e) {
    if (!silent) toast("Failed to load chat overlay settings: " + e.message, "err");
  }
}

export function onChatTabActivated() {
  loadOverlayData({ silent: true });
}

/* ---------------- Markup ---------------- */
function colorField(id, label) {
  return `
    <label>${escapeHtml(label)}
      <div class="co-color-wrap">
        <input type="color" id="${id}" />
        <input type="text" id="${id}Hex" class="co-hex-input mono" maxlength="9" spellcheck="false" />
      </div>
    </label>
  `;
}

function buildSlotCard(slotKey, title, subtitle) {
  const p = `coSlot_${slotKey}`;
  return `
    <div class="card">
      <div class="card-header">
        <h2>${escapeHtml(title)}</h2>
        <span class="muted">${escapeHtml(subtitle)}</span>
      </div>
      <div class="form-grid-compact">
        <label>Fade Sec (0 = keep)
          <input type="number" id="${p}_fade_sec" min="0" max="600" step="1" />
        </label>
        <label>Font Size (px)
          <input type="number" id="${p}_font_size_px" min="8" max="72" step="1" />
        </label>
        <label>Max Messages
          <input type="number" id="${p}_max_messages" min="1" max="200" step="1" />
        </label>
        <label>Align
          <select id="${p}_align">
            <option value="left">Left</option>
            <option value="center">Center</option>
            <option value="right">Right</option>
          </select>
        </label>
        <label>Direction
          <select id="${p}_direction">
            <option value="bottom-up">Bottom-up</option>
            <option value="top-down">Top-down</option>
          </select>
        </label>
        <label>Msg BG Opacity
          <div class="co-range-wrap">
            <input type="range" id="${p}_bg_opacity_range" min="0" max="1" step="0.05" />
            <input type="number" id="${p}_message_bg_opacity" class="input-xs mono" min="0" max="1" step="0.05" />
          </div>
        </label>
      </div>
      <div class="toolbar" style="margin-top:10px;">
        <span class="muted" style="margin-right:4px;">Platforms:</span>
        <label class="checkbox-label"><input type="checkbox" id="${p}_plat_twitch" /> Twitch</label>
        <label class="checkbox-label"><input type="checkbox" id="${p}_plat_youtube" /> YouTube</label>
        <label class="checkbox-label"><input type="checkbox" id="${p}_plat_tiktok" /> TikTok</label>
      </div>
    </div>
  `;
}

function buildMarkup() {
  const testBtns = TEST_BUTTONS.map(
    (b) =>
      `<button type="button" class="btn btn-sm btn-secondary" data-co-test="${escapeAttr(b.kind)}">${escapeHtml(
        b.label
      )}</button>`
  ).join("");

  return `
    <!-- 1. TikTok Live Bridge -->
    <div class="card">
      <div class="card-header">
        <div class="toolbar" style="margin:0;gap:10px;">
          <h2>TikTok Live Bridge</h2>
          <span class="pill off" id="coTtStatusPill">Disconnected</span>
          <span class="muted mono" id="coTtUsername">@—</span>
          <span class="badge badge-off" id="coTtEulerBadge" title="EulerStream sign API key status">Euler Key: —</span>
        </div>
        <div class="toolbar" style="margin:0;">
          <label class="checkbox-label" style="margin-right:6px;">
            <input type="checkbox" id="coTtAutoConnect" /> Auto-connect
          </label>
          <button type="button" class="btn btn-sm btn-primary" id="coTtConnectBtn">Connect Now</button>
          <button type="button" class="btn btn-sm btn-secondary" id="coTtDisconnectBtn">Disconnect</button>
        </div>
      </div>
      <div id="coTtError" class="muted text-danger hidden" style="margin-top:4px;"></div>
    </div>

    <!-- 2. Live Preview -->
    <div class="card">
      <div class="card-header">
        <div class="toolbar" style="margin:0;">
          <h2>Live Preview</h2>
          <div class="co-seg" role="group" aria-label="Preview slot">
            <button type="button" class="btn btn-xs btn-primary" data-co-slot="main">Main</button>
            <button type="button" class="btn btn-xs btn-secondary" data-co-slot="vertical">Vertical</button>
          </div>
          <div class="co-seg" role="group" aria-label="Preview backdrop">
            <button type="button" class="btn btn-xs btn-primary" data-co-bg="checker">Checker</button>
            <button type="button" class="btn btn-xs btn-secondary" data-co-bg="dark">Dark</button>
          </div>
        </div>
        <div class="toolbar" style="margin:0;">
          <button type="button" class="btn btn-sm btn-secondary" id="coCopyMainUrlBtn">Copy Main URL</button>
          <button type="button" class="btn btn-sm btn-secondary" id="coCopyVertUrlBtn">Copy Vertical URL</button>
        </div>
      </div>

      <div class="co-preview-shell bg-checker" id="coPreviewShell">
        <iframe
          id="coPreviewFrame"
          class="co-preview-frame slot-main"
          src="/chat-overlay?slot=main"
          title="Live chat overlay preview"
          allowtransparency="true"
        ></iframe>
      </div>

      <div class="toolbar" style="margin-top:10px;margin-bottom:0;">
        <span class="muted" style="margin-right:2px;">Test:</span>
        ${testBtns}
        <button type="button" class="btn btn-sm btn-danger" id="coClearChatBtn">Clear</button>
      </div>
    </div>

    <!-- 3. Shared Text & Display -->
    <div class="card">
      <div class="card-header">
        <h2>Shared Text &amp; Display</h2>
        <span class="muted">Applies live to both Main and Vertical browser sources</span>
      </div>

      <div class="form-grid">
        <label>Font
          <select id="co_font_family">
            <option value="SPD Pixel">SPD Pixel (default)</option>
            <option value="System Sans">System Sans</option>
            <option value="Monospace">Monospace</option>
            <option value="Custom">Custom</option>
          </select>
        </label>
        <label id="co_custom_font_wrap">Custom Font Family
          <input type="text" id="co_custom_font_family" placeholder="e.g. Press Start 2P" />
        </label>
        ${colorField("co_text_color", "Text Color")}
        <label>Line Height
          <input type="number" id="co_line_height" min="1.0" max="2.5" step="0.05" />
        </label>
        <label>Message Gap (px)
          <input type="number" id="co_message_gap_px" min="0" max="40" step="1" />
        </label>
        <label>Animation
          <select id="co_animation">
            <option value="slide">Slide</option>
            <option value="fade">Fade</option>
            <option value="pop">Pop</option>
            <option value="none">None</option>
          </select>
        </label>
        ${colorField("co_message_bg_color", "Message BG Color")}
        <label>Message Radius (px)
          <input type="number" id="co_message_radius_px" min="0" max="32" step="1" />
        </label>
      </div>

      <hr />
      <h3>Outline &amp; Drop Shadow</h3>
      <div class="form-grid">
        <label>Text Outline
          <select id="co_text_outline_mode">
            <option value="none">None</option>
            <option value="thin">Thin (1px)</option>
            <option value="medium">Medium (2px)</option>
            <option value="thick">Thick (3px)</option>
          </select>
        </label>
        ${colorField("co_text_outline_color", "Outline Color")}
        <label>Drop Shadow
          <select id="co_drop_shadow_mode">
            <option value="none">None</option>
            <option value="pixel">Hard Pixel</option>
            <option value="soft">Soft</option>
            <option value="strong">Strong</option>
          </select>
        </label>
        ${colorField("co_drop_shadow_color", "Shadow Color")}
      </div>

      <hr />
      <h3>Icons, Names &amp; Role Colors</h3>
      <div class="toolbar" style="margin-top:0;margin-bottom:8px;">
        <label class="checkbox-label"><input type="checkbox" id="co_show_platform_icons" /> Show Platform Icons</label>
        <label class="inline-label" style="margin-left:8px;">Icon Style
          <select id="co_platform_icon_color_mode">
            <option value="brand">Brand colors</option>
            <option value="monochrome">Monochrome</option>
          </select>
        </label>
        <label class="checkbox-label" style="margin-left:12px;"><input type="checkbox" id="co_show_role_badges" /> Show Role Badges</label>
        <label class="checkbox-label"><input type="checkbox" id="co_show_crowns" /> Show Bestiary Crowns</label>
        <label class="checkbox-label"><input type="checkbox" id="co_show_emotes" /> Show Emotes</label>
      </div>
      <div class="form-grid">
        <label>Username Color Mode
          <select id="co_username_color_mode">
            <option value="user">User color</option>
            <option value="platform">Platform color</option>
            <option value="custom">Custom color</option>
          </select>
        </label>
        ${colorField("co_custom_username_color", "Custom Username Color")}
        ${colorField("co_plat_color_twitch", "Twitch Color")}
        ${colorField("co_plat_color_youtube", "YouTube Color")}
        ${colorField("co_plat_color_tiktok", "TikTok Color")}
      </div>
      <div class="toolbar" style="margin-top:10px;margin-bottom:6px;">
        <label class="checkbox-label"><input type="checkbox" id="co_use_role_colors" /> Override username colors by role</label>
      </div>
      <div class="form-grid" id="co_role_colors_grid">
        ${colorField("co_broadcaster_color", "Broadcaster Color")}
        ${colorField("co_mod_color", "Moderator Color")}
        ${colorField("co_sub_color", "Subscriber / Member Color")}
        <label>YT Emote Prefix
          <input type="text" id="co_yt_emote_prefix" placeholder="Optional, e.g. spd" spellcheck="false" />
        </label>
      </div>

      <hr />
      <h3>Loaded YouTube Emojis &amp; Member Armor Badges</h3>
      <div class="co-asset-row">
        <div>
          <div class="muted" style="margin-bottom:4px;">YT Emojis (<span id="coEmoteCount">0</span>)</div>
          <div class="co-asset-gallery" id="coEmoteGallery"><span class="muted">Loading…</span></div>
        </div>
        <div>
          <div class="muted" style="margin-bottom:4px;">YT Member Armor Badges (<span id="coBadgeCount">0</span>)</div>
          <div class="co-asset-gallery" id="coBadgeGallery"><span class="muted">Loading…</span></div>
        </div>
      </div>
    </div>

    <!-- 4. Command & Bot Reply Whitelists -->
    <div class="card">
      <div class="card-header">
        <h2>Command &amp; Bot Reply Whitelists</h2>
        <span class="muted">Block-by-default keeps chat clean for game commands</span>
      </div>
      <div class="grid-2" style="margin-bottom:8px;">
        <div class="co-wl-box">
          <div class="toolbar" style="margin:0 0 8px;justify-content:space-between;">
            <strong style="font-size:13px;">User Commands</strong>
            <select id="co_commands_mode">
              <option value="whitelist">Block all except whitelist</option>
              <option value="show">Show all</option>
              <option value="dim">Dim all</option>
            </select>
          </div>
          <div class="toolbar" style="margin:0 0 6px;">
            <input type="text" id="coCmdWlInput" placeholder="e.g. fard or !summon" style="flex:1;" spellcheck="false" />
            <button type="button" class="btn btn-sm btn-secondary" id="coCmdWlAddBtn">Add</button>
          </div>
          <div class="chip-list" id="coCmdWlChips"></div>
        </div>

        <div class="co-wl-box">
          <div class="toolbar" style="margin:0 0 8px;justify-content:space-between;">
            <strong style="font-size:13px;">Bot Replies</strong>
            <select id="co_bot_replies_mode">
              <option value="whitelist">Block all except whitelist</option>
              <option value="show">Show all</option>
            </select>
          </div>
          <div class="toolbar" style="margin:0 0 6px;">
            <input type="text" id="coReplyWlInput" placeholder="e.g. points or !bestiary" style="flex:1;" spellcheck="false" />
            <button type="button" class="btn btn-sm btn-secondary" id="coReplyWlAddBtn">Add</button>
          </div>
          <div class="chip-list" id="coReplyWlChips"></div>
        </div>
      </div>

      <div class="toolbar" style="margin-top:8px;margin-bottom:0;">
        <span class="muted" style="margin-right:4px;">Inline Notices:</span>
        <label class="checkbox-label"><input type="checkbox" id="co_show_donations" /> Donations / Gifts / Subs</label>
        <label class="checkbox-label"><input type="checkbox" id="co_show_follows" /> Follows</label>
        <label class="checkbox-label"><input type="checkbox" id="co_show_first_words" /> First-Words</label>
      </div>
    </div>

    <!-- 5. Main & Vertical Slots -->
    <div class="grid-2">
      ${buildSlotCard("main", "Main Slot (16:9)", "/chat-overlay?slot=main")}
      ${buildSlotCard("vertical", "Vertical Slot (9:16)", "/chat-overlay?slot=vertical")}
    </div>

    <!-- 6. Custom CSS & Actions -->
    <div class="card">
      <div class="card-header">
        <h2>Custom CSS</h2>
        <div class="toolbar" style="margin:0;">
          <span class="muted" id="coSaveStatus">Changes auto-save live</span>
          <button type="button" class="btn btn-sm btn-secondary" id="coResetBtn">Reset Defaults</button>
          <button type="button" class="btn btn-sm btn-primary" id="coSaveBtn">Save</button>
        </div>
      </div>
      <textarea
        id="co_custom_css"
        class="code-area"
        rows="5"
        spellcheck="false"
        placeholder="/* Optional CSS injected into /chat-overlay */&#10;.chat-username { letter-spacing: 0.02em; }"
      ></textarea>
    </div>
  `;
}

/* ---------------- Rendering ---------------- */
function setColorValue(id, val) {
  const safe = /^#([0-9a-fA-F]{6})$/.test(String(val || "").trim())
    ? String(val).trim()
    : "#000000";
  const picker = q(`#${id}`);
  const hex = q(`#${id}Hex`);
  if (picker) picker.value = safe;
  if (hex) hex.value = safe;
}

function renderWhitelistChips(containerId, list, onRemove) {
  const el = q(`#${containerId}`);
  if (!el) return;
  el.replaceChildren();
  const items = Array.isArray(list) ? list : [];
  if (!items.length) {
    const empty = document.createElement("span");
    empty.className = "muted";
    empty.textContent = "Whitelist empty (all blocked in whitelist mode).";
    el.appendChild(empty);
    return;
  }
  items.forEach((cmd) => {
    const chip = document.createElement("span");
    chip.className = "user-chip mono";
    const text = document.createElement("span");
    text.textContent = `!${cmd}`;
    const btn = document.createElement("button");
    btn.type = "button";
    btn.textContent = "×";
    btn.title = `Remove !${cmd}`;
    btn.addEventListener("click", () => onRemove(cmd));
    chip.appendChild(text);
    chip.appendChild(btn);
    el.appendChild(chip);
  });
}

function syncFormFromConfig() {
  if (!rootEl) return;
  const s = config.shared;

  const setVal = (id, v) => {
    const el = q(`#${id}`);
    if (el) el.value = v;
  };
  const setChk = (id, v) => {
    const el = q(`#${id}`);
    if (el) el.checked = Boolean(v);
  };

  setVal("co_font_family", s.font_family || "SPD Pixel");
  setVal("co_custom_font_family", s.custom_font_family || "");
  const customWrap = q("#co_custom_font_wrap");
  if (customWrap) customWrap.style.opacity = s.font_family === "Custom" ? "1" : "0.55";

  setColorValue("co_text_color", s.text_color || "#f4f6fb");
  setVal("co_line_height", s.line_height ?? 1.35);
  setVal("co_message_gap_px", s.message_gap_px ?? 6);
  setColorValue("co_message_bg_color", s.message_bg_color || "#0d1117");
  setVal("co_message_radius_px", s.message_radius_px ?? 6);
  setVal("co_animation", s.animation || "slide");

  setVal("co_text_outline_mode", s.text_outline_mode || "thin");
  setColorValue("co_text_outline_color", s.text_outline_color || "#000000");
  setVal("co_drop_shadow_mode", s.drop_shadow_mode || "pixel");
  setColorValue("co_drop_shadow_color", s.drop_shadow_color || "#000000");

  setChk("co_show_platform_icons", s.show_platform_icons !== false);
  setVal("co_platform_icon_color_mode", s.platform_icon_color_mode || "brand");
  setChk("co_show_role_badges", s.show_role_badges !== false);
  setChk("co_show_crowns", s.show_crowns !== false);
  setChk("co_show_emotes", s.show_emotes !== false);

  setVal("co_username_color_mode", s.username_color_mode || "user");
  setColorValue("co_custom_username_color", s.custom_username_color || "#f2b749");
  setColorValue("co_plat_color_twitch", s.platform_colors?.twitch || "#9146ff");
  setColorValue("co_plat_color_youtube", s.platform_colors?.youtube || "#ff4e45");
  setColorValue("co_plat_color_tiktok", s.platform_colors?.tiktok || "#fe2c55");

  setChk("co_use_role_colors", Boolean(s.use_role_colors));
  setColorValue("co_broadcaster_color", s.broadcaster_color || "#f2b749");
  setColorValue("co_mod_color", s.mod_color || "#34d399");
  setColorValue("co_sub_color", s.sub_color || "#60a5fa");
  const roleGrid = q("#co_role_colors_grid");
  if (roleGrid) {
    roleGrid.querySelectorAll('input[type="color"], input.co-hex-input').forEach((inp) => {
      inp.disabled = !s.use_role_colors;
    });
  }

  setVal("co_yt_emote_prefix", s.yt_emote_prefix || "");
  setVal("co_commands_mode", s.commands_mode || "whitelist");
  setVal("co_bot_replies_mode", s.bot_replies_mode || "whitelist");
  setChk("co_show_donations", s.show_donations !== false);
  setChk("co_show_follows", s.show_follows !== false);
  setChk("co_show_first_words", s.show_first_words !== false);
  setVal("co_custom_css", s.custom_css || "");

  renderWhitelistChips("coCmdWlChips", s.command_whitelist, (cmd) => {
    config.shared.command_whitelist = config.shared.command_whitelist.filter((x) => x !== cmd);
    syncFormFromConfig();
    scheduleAutoSave();
  });
  renderWhitelistChips("coReplyWlChips", s.reply_whitelist, (cmd) => {
    config.shared.reply_whitelist = config.shared.reply_whitelist.filter((x) => x !== cmd);
    syncFormFromConfig();
    scheduleAutoSave();
  });

  for (const slotKey of ["main", "vertical"]) {
    const slot = config.slots[slotKey];
    const p = `coSlot_${slotKey}`;
    setVal(`${p}_fade_sec`, slot.fade_sec ?? 0);
    setVal(`${p}_font_size_px`, slot.font_size_px ?? 16);
    setVal(`${p}_max_messages`, slot.max_messages ?? 20);
    setVal(`${p}_align`, slot.align || "left");
    setVal(`${p}_direction`, slot.direction || "bottom-up");
    const op = Number(slot.message_bg_opacity) || 0;
    setVal(`${p}_bg_opacity_range`, op);
    setVal(`${p}_message_bg_opacity`, op);
    setChk(`${p}_plat_twitch`, slot.platforms?.twitch !== false);
    setChk(`${p}_plat_youtube`, slot.platforms?.youtube !== false);
    setChk(`${p}_plat_tiktok`, slot.platforms?.tiktok !== false);
  }
}

function renderTikTokCard() {
  if (!rootEl) return;
  const st = tiktokStatus || {};
  const status = String(st.status || (st.connected ? "connected" : "disconnected")).toLowerCase();
  const pill = q("#coTtStatusPill");
  if (pill) {
    const labels = {
      connected: "Connected",
      waiting: "Waiting",
      connecting: "Connecting",
      disconnected: "Disconnected",
      unconfigured: "Unconfigured",
    };
    pill.textContent = labels[status] || status;
    pill.className = "pill " + (status === "connected" ? "on" : status === "waiting" || status === "connecting" ? "warn" : "off");
  }

  const userEl = q("#coTtUsername");
  if (userEl) {
    userEl.textContent = st.username ? `@${st.username.replace(/^@/, "")}` : "@not configured";
  }

  const euler = q("#coTtEulerBadge");
  if (euler) {
    const hasKey = Boolean(st.has_euler_key);
    euler.textContent = hasKey ? "Euler Key: set" : "Euler Key: none";
    euler.className = hasKey ? "badge badge-on" : "badge badge-off";
  }

  const autoEl = q("#coTtAutoConnect");
  if (autoEl && st.auto_connect !== undefined) {
    autoEl.checked = Boolean(st.auto_connect);
  }

  const errEl = q("#coTtError");
  if (errEl) {
    const err = String(st.last_error || "").trim();
    if (err) {
      errEl.textContent = `Last error: ${err}`;
      errEl.classList.remove("hidden");
    } else {
      errEl.textContent = "";
      errEl.classList.add("hidden");
    }
  }
}

function renderAssetGallery() {
  const emCount = q("#coEmoteCount");
  const emGal = q("#coEmoteGallery");
  if (emCount) emCount.textContent = String(ytEmotes.length);
  if (emGal) {
    if (!ytEmotes.length) {
      emGal.innerHTML = '<span class="muted">No YouTube emotes found.</span>';
    } else {
      emGal.innerHTML = ytEmotes
        .map(
          (em) =>
            `<span class="co-asset-tile" title=":${escapeAttr(em.name)}:">` +
            `<img src="${escapeAttr(em.url)}" alt="${escapeAttr(em.name)}" />` +
            `<span class="mono">:${escapeHtml(em.name)}:</span>` +
            `</span>`
        )
        .join("");
    }
  }

  const bCount = q("#coBadgeCount");
  const bGal = q("#coBadgeGallery");
  if (bCount) bCount.textContent = String(ytBadges.length);
  if (bGal) {
    if (!ytBadges.length) {
      bGal.innerHTML = '<span class="muted">No YouTube member badges found.</span>';
    } else {
      bGal.innerHTML = ytBadges
        .map((b) => {
          const label = String(b.name || "").replace(/^member_/, "");
          return (
            `<span class="co-asset-tile" title="${escapeAttr(b.name || "")}">` +
            `<img class="pixel" src="${escapeAttr(b.url)}" alt="${escapeAttr(b.name || "")}" />` +
            `<span class="mono">${escapeHtml(label)}</span>` +
            `</span>`
          );
        })
        .join("");
    }
  }
}

/* ---------------- Event Binding ---------------- */
function bindColor(id, setter) {
  const picker = q(`#${id}`);
  const hex = q(`#${id}Hex`);
  if (picker) {
    picker.addEventListener("input", () => {
      const val = picker.value;
      if (hex) hex.value = val;
      setter(val);
      scheduleAutoSave();
    });
  }
  if (hex) {
    hex.addEventListener("change", () => {
      let val = hex.value.trim();
      if (!val.startsWith("#")) val = "#" + val;
      if (/^#([0-9a-fA-F]{3})$/.test(val)) {
        val = "#" + val[1] + val[1] + val[2] + val[2] + val[3] + val[3];
      }
      if (/^#([0-9a-fA-F]{6})$/.test(val)) {
        if (picker) picker.value = val;
        hex.value = val;
        setter(val);
        scheduleAutoSave();
      } else {
        hex.value = picker ? picker.value : "#000000";
      }
    });
  }
}

function bindEvents() {
  if (!rootEl) return;

  // TikTok controls
  q("#coTtConnectBtn")?.addEventListener("click", async () => {
    try {
      const res = await api("/api/admin/tiktok/connect", { method: "POST", body: "{}" });
      if (res && res.tiktok) tiktokStatus = res.tiktok;
      renderTikTokCard();
      toast("TikTok connect triggered", "ok");
      ctx?.refreshAll?.({ silent: true });
    } catch (e) {
      toast("TikTok connect failed: " + e.message, "err");
    }
  });
  q("#coTtDisconnectBtn")?.addEventListener("click", async () => {
    try {
      const res = await api("/api/admin/tiktok/disconnect", { method: "POST", body: "{}" });
      if (res && res.tiktok) tiktokStatus = res.tiktok;
      renderTikTokCard();
      toast("TikTok disconnected", "info");
      ctx?.refreshAll?.({ silent: true });
    } catch (e) {
      toast("TikTok disconnect failed: " + e.message, "err");
    }
  });
  q("#coTtAutoConnect")?.addEventListener("change", async (ev) => {
    const enabled = Boolean(ev.target.checked);
    try {
      const res = await api("/api/admin/tiktok/auto-connect", {
        method: "POST",
        body: JSON.stringify({ enabled }),
      });
      if (res && res.tiktok) tiktokStatus = res.tiktok;
      renderTikTokCard();
      toast(`TikTok auto-connect ${enabled ? "enabled" : "disabled"}`, "info");
    } catch (e) {
      toast("Auto-connect update failed: " + e.message, "err");
    }
  });

  // Preview slot & backdrop toggles
  rootEl.querySelectorAll("[data-co-slot]").forEach((btn) => {
    btn.addEventListener("click", () => {
      previewSlot = btn.dataset.coSlot === "vertical" ? "vertical" : "main";
      rootEl.querySelectorAll("[data-co-slot]").forEach((b) => {
        const active = b.dataset.coSlot === previewSlot;
        b.className = `btn btn-xs ${active ? "btn-primary" : "btn-secondary"}`;
      });
      const frame = q("#coPreviewFrame");
      if (frame) {
        frame.className = `co-preview-frame slot-${previewSlot}`;
        frame.src = `/chat-overlay?slot=${previewSlot}`;
      }
    });
  });

  rootEl.querySelectorAll("[data-co-bg]").forEach((btn) => {
    btn.addEventListener("click", () => {
      previewBackdrop = btn.dataset.coBg === "dark" ? "dark" : "checker";
      rootEl.querySelectorAll("[data-co-bg]").forEach((b) => {
        const active = b.dataset.coBg === previewBackdrop;
        b.className = `btn btn-xs ${active ? "btn-primary" : "btn-secondary"}`;
      });
      const shell = q("#coPreviewShell");
      if (shell) shell.className = `co-preview-shell bg-${previewBackdrop}`;
    });
  });

  // Copy URL buttons
  async function copyUrl(url, label) {
    try {
      await navigator.clipboard.writeText(url);
      toast(`Copied ${label} URL`, "ok");
    } catch (e) {
      toast("Clipboard copy failed: " + e.message, "err");
    }
  }
  q("#coCopyMainUrlBtn")?.addEventListener("click", () => copyUrl(overlayUrls.main, "Main"));
  q("#coCopyVertUrlBtn")?.addEventListener("click", () => copyUrl(overlayUrls.vertical, "Vertical"));

  // Test & Clear buttons
  rootEl.querySelectorAll("[data-co-test]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const kind = btn.dataset.coTest;
      try {
        await api("/api/admin/chat-overlay/test", {
          method: "POST",
          body: JSON.stringify({ kind }),
        });
      } catch (e) {
        toast("Test message failed: " + e.message, "err");
      }
    });
  });
  q("#coClearChatBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/chat-overlay/clear", { method: "POST", body: "{}" });
      toast("Chat overlay cleared", "info");
    } catch (e) {
      toast("Clear failed: " + e.message, "err");
    }
  });

  // Shared controls
  q("#co_font_family")?.addEventListener("change", (ev) => {
    config.shared.font_family = ev.target.value;
    const customWrap = q("#co_custom_font_wrap");
    if (customWrap) customWrap.style.opacity = ev.target.value === "Custom" ? "1" : "0.55";
    scheduleAutoSave();
  });
  q("#co_custom_font_family")?.addEventListener("input", (ev) => {
    config.shared.custom_font_family = ev.target.value;
    scheduleAutoSave();
  });
  bindColor("co_text_color", (v) => { config.shared.text_color = v; });
  q("#co_line_height")?.addEventListener("input", (ev) => {
    const n = parseFloat(ev.target.value);
    if (Number.isFinite(n)) { config.shared.line_height = n; scheduleAutoSave(); }
  });
  q("#co_message_gap_px")?.addEventListener("input", (ev) => {
    const n = parseInt(ev.target.value, 10);
    if (Number.isFinite(n)) { config.shared.message_gap_px = n; scheduleAutoSave(); }
  });
  q("#co_animation")?.addEventListener("change", (ev) => {
    config.shared.animation = ev.target.value;
    scheduleAutoSave();
  });
  bindColor("co_message_bg_color", (v) => { config.shared.message_bg_color = v; });
  q("#co_message_radius_px")?.addEventListener("input", (ev) => {
    const n = parseInt(ev.target.value, 10);
    if (Number.isFinite(n)) { config.shared.message_radius_px = n; scheduleAutoSave(); }
  });

  q("#co_text_outline_mode")?.addEventListener("change", (ev) => {
    config.shared.text_outline_mode = ev.target.value;
    scheduleAutoSave();
  });
  bindColor("co_text_outline_color", (v) => { config.shared.text_outline_color = v; });
  q("#co_drop_shadow_mode")?.addEventListener("change", (ev) => {
    config.shared.drop_shadow_mode = ev.target.value;
    scheduleAutoSave();
  });
  bindColor("co_drop_shadow_color", (v) => { config.shared.drop_shadow_color = v; });

  q("#co_show_platform_icons")?.addEventListener("change", (ev) => {
    config.shared.show_platform_icons = ev.target.checked;
    scheduleAutoSave();
  });
  q("#co_platform_icon_color_mode")?.addEventListener("change", (ev) => {
    config.shared.platform_icon_color_mode = ev.target.value;
    scheduleAutoSave();
  });
  q("#co_show_role_badges")?.addEventListener("change", (ev) => {
    config.shared.show_role_badges = ev.target.checked;
    scheduleAutoSave();
  });
  q("#co_show_crowns")?.addEventListener("change", (ev) => {
    config.shared.show_crowns = ev.target.checked;
    scheduleAutoSave();
  });
  q("#co_show_emotes")?.addEventListener("change", (ev) => {
    config.shared.show_emotes = ev.target.checked;
    scheduleAutoSave();
  });

  q("#co_username_color_mode")?.addEventListener("change", (ev) => {
    config.shared.username_color_mode = ev.target.value;
    scheduleAutoSave();
  });
  bindColor("co_custom_username_color", (v) => { config.shared.custom_username_color = v; });
  bindColor("co_plat_color_twitch", (v) => { config.shared.platform_colors.twitch = v; });
  bindColor("co_plat_color_youtube", (v) => { config.shared.platform_colors.youtube = v; });
  bindColor("co_plat_color_tiktok", (v) => { config.shared.platform_colors.tiktok = v; });

  q("#co_use_role_colors")?.addEventListener("change", (ev) => {
    config.shared.use_role_colors = ev.target.checked;
    const roleGrid = q("#co_role_colors_grid");
    if (roleGrid) {
      roleGrid.querySelectorAll('input[type="color"], input.co-hex-input').forEach((inp) => {
        inp.disabled = !ev.target.checked;
      });
    }
    scheduleAutoSave();
  });
  bindColor("co_broadcaster_color", (v) => { config.shared.broadcaster_color = v; });
  bindColor("co_mod_color", (v) => { config.shared.mod_color = v; });
  bindColor("co_sub_color", (v) => { config.shared.sub_color = v; });
  q("#co_yt_emote_prefix")?.addEventListener("input", (ev) => {
    config.shared.yt_emote_prefix = ev.target.value.trim();
    scheduleAutoSave();
  });

  // Whitelists
  q("#co_commands_mode")?.addEventListener("change", (ev) => {
    config.shared.commands_mode = ev.target.value;
    scheduleAutoSave();
  });
  q("#co_bot_replies_mode")?.addEventListener("change", (ev) => {
    config.shared.bot_replies_mode = ev.target.value;
    scheduleAutoSave();
  });

  function addWhitelistItem(inputId, key) {
    const inp = q(`#${inputId}`);
    if (!inp) return;
    const parts = inp.value.split(/[\s,;]+/).map(normalizeCmd).filter(Boolean);
    if (!parts.length) return;
    const merged = normalizeList([...(config.shared[key] || []), ...parts]);
    config.shared[key] = merged;
    inp.value = "";
    syncFormFromConfig();
    scheduleAutoSave();
  }
  q("#coCmdWlAddBtn")?.addEventListener("click", () => addWhitelistItem("coCmdWlInput", "command_whitelist"));
  q("#coCmdWlInput")?.addEventListener("keydown", (ev) => {
    if (ev.key === "Enter") { ev.preventDefault(); addWhitelistItem("coCmdWlInput", "command_whitelist"); }
  });
  q("#coReplyWlAddBtn")?.addEventListener("click", () => addWhitelistItem("coReplyWlInput", "reply_whitelist"));
  q("#coReplyWlInput")?.addEventListener("keydown", (ev) => {
    if (ev.key === "Enter") { ev.preventDefault(); addWhitelistItem("coReplyWlInput", "reply_whitelist"); }
  });

  q("#co_show_donations")?.addEventListener("change", (ev) => {
    config.shared.show_donations = ev.target.checked;
    scheduleAutoSave();
  });
  q("#co_show_follows")?.addEventListener("change", (ev) => {
    config.shared.show_follows = ev.target.checked;
    scheduleAutoSave();
  });
  q("#co_show_first_words")?.addEventListener("change", (ev) => {
    config.shared.show_first_words = ev.target.checked;
    scheduleAutoSave();
  });

  // Main & Vertical slots
  for (const slotKey of ["main", "vertical"]) {
    const p = `coSlot_${slotKey}`;
    q(`#${p}_fade_sec`)?.addEventListener("input", (ev) => {
      const n = parseFloat(ev.target.value);
      if (Number.isFinite(n)) { config.slots[slotKey].fade_sec = Math.max(0, n); scheduleAutoSave(); }
    });
    q(`#${p}_font_size_px`)?.addEventListener("input", (ev) => {
      const n = parseInt(ev.target.value, 10);
      if (Number.isFinite(n)) { config.slots[slotKey].font_size_px = n; scheduleAutoSave(); }
    });
    q(`#${p}_max_messages`)?.addEventListener("input", (ev) => {
      const n = parseInt(ev.target.value, 10);
      if (Number.isFinite(n)) { config.slots[slotKey].max_messages = n; scheduleAutoSave(); }
    });
    q(`#${p}_align`)?.addEventListener("change", (ev) => {
      config.slots[slotKey].align = ev.target.value;
      scheduleAutoSave();
    });
    q(`#${p}_direction`)?.addEventListener("change", (ev) => {
      config.slots[slotKey].direction = ev.target.value;
      scheduleAutoSave();
    });

    const rangeEl = q(`#${p}_bg_opacity_range`);
    const numEl = q(`#${p}_message_bg_opacity`);
    rangeEl?.addEventListener("input", () => {
      const n = Math.max(0, Math.min(1, parseFloat(rangeEl.value) || 0));
      if (numEl) numEl.value = String(n);
      config.slots[slotKey].message_bg_opacity = n;
      scheduleAutoSave();
    });
    numEl?.addEventListener("input", () => {
      const n = Math.max(0, Math.min(1, parseFloat(numEl.value) || 0));
      if (rangeEl) rangeEl.value = String(n);
      config.slots[slotKey].message_bg_opacity = n;
      scheduleAutoSave();
    });

    for (const plat of ["twitch", "youtube", "tiktok"]) {
      q(`#${p}_plat_${plat}`)?.addEventListener("change", (ev) => {
        config.slots[slotKey].platforms[plat] = ev.target.checked;
        scheduleAutoSave();
      });
    }
  }

  // Custom CSS + Save/Reset
  q("#co_custom_css")?.addEventListener("input", (ev) => {
    config.shared.custom_css = ev.target.value;
    scheduleAutoSave();
  });
  q("#coSaveBtn")?.addEventListener("click", () => saveChatOverlay({ silent: false }));
  q("#coResetBtn")?.addEventListener("click", resetDefaults);
}

/* ---------------- Module Exports ---------------- */
export function initChatOverlayTab(moduleCtx) {
  ctx = moduleCtx;
  rootEl = document.getElementById("tab-chat");
  if (!rootEl) return;
  rootEl.innerHTML = buildMarkup();
  bindEvents();
  syncFormFromConfig();
  renderTikTokCard();
  loadOverlayData({ silent: true });
}

export function renderChatOverlayTab(state) {
  if (!rootEl || !state) return;
  if (state.tiktok && typeof state.tiktok === "object") {
    tiktokStatus = state.tiktok;
    renderTikTokCard();
  }
  if (state.chat_overlay_urls && typeof state.chat_overlay_urls === "object") {
    overlayUrls = {
      main: state.chat_overlay_urls.main || overlayUrls.main,
      vertical: state.chat_overlay_urls.vertical || overlayUrls.vertical,
    };
  }
  if (!loaded) {
    loadOverlayData({ silent: true });
  }
}
