import { api, toast, escapeHtml, escapeAttr, formatTs } from "./api.js";

const QUICK_DEBUG_ACTIONS = [
  ["streamer_heal_all", "Heal all", "Full heal, remove debuffs, cleanse curses"],
  ["streamer_identify_all", "Identify", "Identify all items in inventory"],
  ["streamer_reveal_map", "Reveal map", "Reveal entire current floor"],
  ["streamer_goto_stairs_down", "Stairs ↓", "Teleport to descending stairs"],
  ["streamer_goto_stairs_up", "Stairs ↑", "Teleport to ascending stairs"],
  ["streamer_catchup_test", "Test catch-up kits", "Build test catch-up kit descriptions for Goo/Tengu/DM-300/King"],
  ["streamer_catchup_apply_goo", "Apply Goo kit", "Apply Goo catch-up kit to current hero"],
  ["streamer_catchup_apply_tengu", "Apply Tengu kit", "Apply Tengu catch-up kit to current hero"],
  ["streamer_catchup_apply_dm300", "Apply DM-300 kit", "Apply DM-300 catch-up kit to current hero"],
  ["streamer_catchup_apply_king", "Apply King kit", "Apply King catch-up kit to current hero"],
];

const QUICK_ITEMS = [
  ["SoU", "Scroll of Upgrade", 1, 0, "Scroll of Upgrade"],
  ["PoS", "Potion of Strength", 1, 0, "Potion of Strength"],
  ["PoE", "Potion of Experience", 1, 0, "Potion of Experience"],
  ["+99 WoD", "Wand of Disintegration", 1, 99, "Wand of Disintegration +99"],
  ["+99 ARM", "Plate Armor", 1, 99, "Plate Armor +99"],
  ["+99 RoE", "Ring of Energy", 1, 99, "Ring of Energy +99"],
  ["Sight x99", "Potion of Magical Sight", 99, 0, "Potion of Magical Sight x99"],
  ["Mask", "Tengu's mask", 1, 0, "Tengu's mask (subclass)"],
  ["Crown", "Dwarf King's crown", 1, 0, "Dwarf King's crown (armor ability)"],
];

const FLOOR_SHORTCUTS = [
  [1, "1"],
  [5, "5 Goo"],
  [6, "6"],
  [10, "10 Tengu"],
  [11, "11"],
  [15, "15 DM-300"],
  [16, "16"],
  [20, "20 King"],
  [21, "21"],
  [26, "26 Yog"],
];

const BUFF_CATALOG = [
  ...[
    "Haste",
    "Adrenaline",
    "Invisibility",
    "Levitation",
    "Barrier",
    "Healing",
    "Recharging",
    "MindVision",
  ].map((name) => ({ label: name, value: name, meta: "buff", kind: "buff" })),
  ...[
    "Blindness",
    "Weakness",
    "Slow",
    "Cripple",
    "Roots",
    "Daze",
    "Vulnerable",
    "Hex",
    "Degrade",
  ].map((name) => ({ label: name, value: name, meta: "debuff", kind: "debuff" })),
];

const SIM_PRESETS = [
  {
    id: "twitch_spawn",
    label: "Twitch !spawn rat",
    source: "streamerbot",
    event_type: "chat_message",
    payload: () => ({ platform: "twitch", username: "TestViewer", message: "!spawn rat" }),
    mock: { success: true, monster: "rat" },
  },
  {
    id: "tiktok_spawn",
    label: "TikTok !spawn crab",
    source: "casterlabs",
    event_type: "koi_chat",
    payload: () => ({
      streamer: { platform: "TIKTOK" },
      sender: { username: "tt_fan", displayname: "TikTokFan" },
      message: "!spawn crab",
    }),
    mock: { success: true, monster: "crab" },
  },
  {
    id: "yt_superchat",
    label: "YT Superchat ($5)",
    source: "streamerbot",
    event_type: "donation_event",
    payload: () => ({
      platform: "youtube",
      kind: "superchat",
      username: "Alice",
      amount_cents: 500,
      message: "Good luck on floor 5!",
      event_id: "sim-sc-" + Date.now(),
    }),
    mock: null,
  },
  {
    id: "tiktok_gift",
    label: "TikTok Gift (200c)",
    source: "casterlabs",
    event_type: "koi_gift",
    payload: () => ({
      streamer: { platform: "TIKTOK" },
      sender: { displayname: "GiftHero" },
      donations: [{ name: "Rose", amount: 100, currency: "TIKTOK_COINS", count: 2 }],
      message: "Go!",
      id: "sim-tt-" + Date.now(),
    }),
    mock: null,
  },
  {
    id: "summon",
    label: "Bestiary !summon",
    source: "streamerbot",
    event_type: "chat_message",
    payload: () => ({ platform: "twitch", username: "Summoner1", message: "!summon rat" }),
    mock: null,
  },
  {
    id: "fard",
    label: "SFX !fard",
    source: "streamerbot",
    event_type: "chat_message",
    payload: () => ({ platform: "youtube", username: "FardFan", message: "!fard" }),
    mock: null,
  },
  {
    id: "obs_scene",
    label: "OBS Scene Change",
    source: "obs",
    event_type: "obs_scene_changed",
    payload: () => ({ scene_name: "LIVE - PAUSE", obs_connected: true }),
    mock: null,
  },
  {
    id: "hero_died",
    label: "Hero Died (9c)",
    source: "game",
    event_type: "hero_died",
    payload: () => ({ nine_challenge: true, depth: 7 }),
    mock: null,
  },
];

let ctx = null;
let rootEl = null;
let activeSubtab = "debug";
let lastSnapshot = null;
let gameViewMode = "tree";
let inspectorPaused = false;
let inspectorEntries = [];
let selectedBuffKind = "";
let itemSearchTimer = null;
let itemSearchSeq = 0;

function q(sel) {
  return rootEl ? rootEl.querySelector(sel) : null;
}

function setDbgStatus(text, ok) {
  const el = q("#dbgStatus");
  if (!el) return;
  const ts = new Date().toLocaleTimeString();
  el.textContent = `[${ts}] ${text || "—"}`;
  el.classList.toggle("ok", ok === true);
  el.classList.toggle("err", ok === false);
}

async function callDebugEndpoint(path, body) {
  try {
    const res = await api(path, {
      method: "POST",
      body: JSON.stringify(body || {}),
    });
    const detail =
      res.detail ||
      res.message ||
      (res.result && (res.result.detail || res.result.message)) ||
      (res.ok === false ? res.error : "OK");
    if (res.ok === false) {
      const err = res.error || detail || "Debug command failed";
      setDbgStatus(err, false);
      toast(err, "err");
      return null;
    }
    setDbgStatus(String(detail), true);
    toast(String(detail), "ok");
    return res;
  } catch (e) {
    setDbgStatus(e.message, false);
    toast("Debug error: " + e.message, "err");
    return null;
  }
}

// --- Autocomplete Widget ---

function createAutocomplete(input, listEl, { getRows, onPick, onEnterEmpty }) {
  if (!input || !listEl) return { open: () => {}, close: () => {} };
  let active = -1;
  let shown = [];

  function close() {
    listEl.classList.remove("open");
    listEl.hidden = true;
    listEl.replaceChildren();
    active = -1;
    shown = [];
  }

  function setActive(idx) {
    const items = listEl.querySelectorAll("li");
    items.forEach((li, i) => li.classList.toggle("active", i === idx));
    if (idx >= 0 && items[idx]) items[idx].scrollIntoView({ block: "nearest" });
    active = idx;
  }

  function open(rows) {
    shown = (rows || []).slice(0, 35);
    listEl.replaceChildren();
    if (!shown.length) {
      close();
      return;
    }
    shown.forEach((row, idx) => {
      const li = document.createElement("li");
      li.textContent = row.label;
      if (row.meta) {
        const meta = document.createElement("span");
        meta.className = "dbg-ac-meta";
        meta.textContent = row.meta;
        li.appendChild(meta);
      }
      li.addEventListener("mousedown", (e) => {
        e.preventDefault();
        onPick(row);
        close();
      });
      li.addEventListener("mouseenter", () => setActive(idx));
      listEl.appendChild(li);
    });
    listEl.hidden = false;
    listEl.classList.add("open");
    setActive(0);
  }

  input.addEventListener("blur", () => setTimeout(close, 130));
  input.addEventListener("keydown", (e) => {
    const isOpen = listEl.classList.contains("open") && shown.length > 0;
    if (e.key === "ArrowDown" && isOpen) {
      e.preventDefault();
      setActive(Math.min(shown.length - 1, active + 1));
    } else if (e.key === "ArrowUp" && isOpen) {
      e.preventDefault();
      setActive(Math.max(0, active - 1));
    } else if (e.key === "Escape") {
      if (isOpen) {
        e.preventDefault();
        close();
      }
    } else if (e.key === "Enter") {
      if (isOpen && active >= 0 && shown[active]) {
        e.preventDefault();
        onPick(shown[active]);
        close();
      } else if (onEnterEmpty) {
        e.preventDefault();
        close();
        onEnterEmpty();
      }
    } else if (e.key === "Tab" && isOpen && active >= 0 && shown[active]) {
      onPick(shown[active]);
      close();
    }
  });

  if (getRows) {
    const filterLocal = () => {
      const raw = (input.value || "").trim().toLowerCase();
      const qKey = raw.replace(/[^a-z0-9]/g, "");
      const rows = getRows() || [];
      if (!qKey) {
        open(rows);
        return;
      }
      const scored = [];
      rows.forEach((row) => {
        const label = (row.label || "").toLowerCase();
        const value = (row.value || "").toLowerCase();
        const key = (label + value).replace(/[^a-z0-9]/g, "");
        let score = 0;
        if (label === raw || value === raw) score = 300;
        else if (label.startsWith(raw) || value.startsWith(raw)) score = 200;
        else if (key.startsWith(qKey)) score = 160;
        else if (label.includes(raw) || value.includes(raw)) score = 100;
        else if (key.includes(qKey)) score = 80;
        if (score) scored.push({ score, row });
      });
      scored.sort((a, b) => b.score - a.score || a.row.label.localeCompare(b.row.label));
      open(scored.map((s) => s.row));
    };
    input.addEventListener("input", filterLocal);
    input.addEventListener("focus", filterLocal);
  }

  return { open, close };
}

// --- Game Data JSON Tree ---

function renderJsonTreeHtml(obj, path = "") {
  if (obj === null) return '<span class="tree-null">null</span>';
  if (obj === undefined) return '<span class="tree-null">undefined</span>';
  if (typeof obj === "boolean") return `<span class="tree-bool">${obj}</span>`;
  if (typeof obj === "number") return `<span class="tree-num">${obj}</span>`;
  if (typeof obj === "string") return `<span class="tree-str">"${escapeHtml(obj)}"</span>`;
  if (Array.isArray(obj)) {
    if (obj.length === 0) return "[]";
    return (
      `<details open data-path="${escapeAttr(path)}">` +
      `<summary>[ ${obj.length} ]</summary>` +
      `<div class="tree">${obj
        .map((v, i) => `<div class="tree-node">${renderJsonTreeHtml(v, `${path}[${i}]`)}</div>`)
        .join("")}</div></details>`
    );
  }
  const keys = Object.keys(obj);
  if (keys.length === 0) return "{}";
  return (
    `<details open data-path="${escapeAttr(path)}">` +
    `<summary>{ ${keys.length} keys }</summary>` +
    `<div class="tree">${keys
      .map(
        (k) =>
          `<div class="tree-node"><span class="tree-key">${escapeHtml(k)}</span>: ${renderJsonTreeHtml(
            obj[k],
            path ? `${path}.${k}` : k
          )}</div>`
      )
      .join("")}</div></details>`
  );
}

function renderGameDataView() {
  const out = q("#gameDataOut");
  if (!out) return;
  if (!lastSnapshot || (typeof lastSnapshot === "object" && Object.keys(lastSnapshot).length === 0)) {
    out.innerHTML = '<div class="muted">No game snapshot received yet. Connect the game on WebSocket :5001 or simulate a snapshot.</div>';
    return;
  }
  if (gameViewMode === "raw") {
    out.innerHTML = `<pre class="code-pre">${escapeHtml(JSON.stringify(lastSnapshot, null, 2))}</pre>`;
  } else {
    const closed = new Set();
    out.querySelectorAll("details[data-path]").forEach((d) => {
      if (!d.open) closed.add(d.dataset.path);
    });
    out.innerHTML = `<div class="tree tree-root">${renderJsonTreeHtml(lastSnapshot)}</div>`;
    out.querySelectorAll("details[data-path]").forEach((d) => {
      if (closed.has(d.dataset.path)) d.open = false;
    });
  }
}

// --- Live Inspector & Audit Log ---

function formatInspectorEntryHtml(entry) {
  const dir = String(entry.direction || "ev").toLowerCase();
  const channel = entry.channel || "";
  const ftype = (entry.frame && entry.frame.type) || entry.type || "frame";
  const tsText = entry.ts ? `${formatTs(entry.ts)} ` : "";
  const body = JSON.stringify(entry.frame || entry);
  return (
    `<div class="log-entry">` +
    `<span class="muted">${escapeHtml(tsText)}</span>` +
    `<span class="tag ${escapeAttr(dir)}">[${escapeHtml(dir.toUpperCase())}${
      channel ? " " + escapeHtml(channel) : ""
    }]</span> ` +
    `<strong>${escapeHtml(ftype)}</strong> ` +
    `<span>${escapeHtml(body)}</span>` +
    `</div>`
  );
}

function renderInspectorFeed() {
  const feed = q("#devLiveFeed");
  if (!feed) return;
  const filter = (q("#devInspectorFilter")?.value || "").trim().toLowerCase();
  const filtered = filter
    ? inspectorEntries.filter((e) =>
        JSON.stringify(e).toLowerCase().includes(filter)
      )
    : inspectorEntries;
  if (!filtered.length) {
    feed.innerHTML = '<div class="muted">Waiting for /ws/inspector frames…</div>';
    return;
  }
  feed.innerHTML = filtered.map(formatInspectorEntryHtml).join("");
}

export function onInspectorEvent(entry) {
  if (!entry) return;
  if (entry.type === "backlog" && Array.isArray(entry.events)) {
    entry.events.forEach((ev) => {
      inspectorEntries.unshift(ev);
    });
    if (inspectorEntries.length > 250) inspectorEntries.length = 250;
    if (!inspectorPaused) renderInspectorFeed();
    return;
  }
  inspectorEntries.unshift(entry);
  if (inspectorEntries.length > 250) inspectorEntries.length = 250;
  if (!inspectorPaused) renderInspectorFeed();
}

async function loadAuditLog() {
  const feed = q("#devAuditFeed");
  if (!feed) return;
  const category = encodeURIComponent(q("#devAuditCategory")?.value || "");
  try {
    const data = await api(`/api/admin/audit?limit=100&category=${category}`);
    const events = Array.isArray(data.events) ? data.events : [];
    if (!events.length) {
      feed.innerHTML = '<div class="muted">No audit log entries match this filter.</div>';
      return;
    }
    feed.innerHTML = events
      .map(
        (ev) => `
          <div class="log-entry">
            <span class="muted">${escapeHtml(ev.ts ? formatTs(ev.ts) : "")}</span>
            <span class="tag">[${escapeHtml(ev.category || "log")}]</span>
            <strong>${escapeHtml(ev.event_type || "")}</strong>
            (${escapeHtml(ev.platform || "-")} / ${escapeHtml(ev.username || "-")}):
            ${escapeHtml(ev.summary || "")}
          </div>`
      )
      .join("");
  } catch (e) {
    feed.innerHTML = `<div class="muted">Failed to load audit log: ${escapeHtml(e.message)}</div>`;
  }
}

// --- Event Simulator ---

function applySimPreset(presetId) {
  const p = SIM_PRESETS.find((x) => x.id === presetId);
  if (!p) return;
  const src = q("#simSource");
  const ev = q("#simEventType");
  const pay = q("#simPayload");
  const mock = q("#simMockGame");
  if (src) src.value = p.source;
  if (ev) ev.value = p.event_type;
  if (pay) pay.value = JSON.stringify(p.payload(), null, 2);
  if (mock) mock.value = p.mock ? JSON.stringify(p.mock, null, 2) : "";
}

async function dispatchSimulation() {
  const out = q("#simOutput");
  try {
    const body = {
      source: q("#simSource")?.value || "streamerbot",
      event_type: (q("#simEventType")?.value || "").trim(),
      payload: JSON.parse(q("#simPayload")?.value || "{}"),
    };
    const mockText = (q("#simMockGame")?.value || "").trim();
    if (mockText) {
      body.mock_game_result = JSON.parse(mockText);
    }
    const res = await api("/api/debug/simulate", {
      method: "POST",
      body: JSON.stringify(body),
    });
    if (out) out.textContent = JSON.stringify(res, null, 2);
    toast("Simulation dispatched", "ok");
    if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    loadAuditLog();
  } catch (e) {
    if (out) out.textContent = "Error: " + e.message;
    toast("Simulation failed: " + e.message, "err");
  }
}

// --- Markup & Sub-tabs ---

function setSubtab(name) {
  activeSubtab = name;
  if (!rootEl) return;
  rootEl.querySelectorAll(".subtab").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.subtab === name);
  });
  rootEl.querySelectorAll(".dev-subpanel").forEach((panel) => {
    panel.hidden = panel.dataset.subpanel !== name;
  });
  if (name === "inspector") {
    renderInspectorFeed();
    loadAuditLog();
  } else if (name === "gamedata") {
    renderGameDataView();
  }
}

function buildMarkup() {
  const quickBtns = QUICK_DEBUG_ACTIONS.map(
    ([action, label, tip]) =>
      `<button type="button" class="btn btn-sm btn-secondary" data-dbg-action="${escapeAttr(
        action
      )}" title="${escapeAttr(tip)}">${escapeHtml(label)}</button>`
  ).join("");

  const itemPresetBtns = QUICK_ITEMS.map(
    ([label, item, qty, lvl, tip]) =>
      `<button type="button" class="btn btn-sm btn-secondary" data-dbg-item="${escapeAttr(
        item
      )}" data-dbg-qty="${qty}" data-dbg-lvl="${lvl}" title="${escapeAttr(tip)}">${escapeHtml(
        label
      )}</button>`
  ).join("");

  const floorBtns = FLOOR_SHORTCUTS.map(
    ([depth, label]) =>
      `<button type="button" class="btn btn-sm btn-secondary" data-dbg-floor="${depth}">${escapeHtml(
        label
      )}</button>`
  ).join("");

  const simPresetBtns = SIM_PRESETS.map(
    (p) =>
      `<button type="button" class="btn btn-sm btn-secondary" data-sim-preset="${escapeAttr(
        p.id
      )}">${escapeHtml(p.label)}</button>`
  ).join("");

  return `
    <div class="subtabs" id="devSubtabs">
      <button type="button" class="subtab active" data-subtab="debug">Debug</button>
      <button type="button" class="subtab" data-subtab="gamedata">Game Data</button>
      <button type="button" class="subtab" data-subtab="inspector">Live Inspector</button>
      <button type="button" class="subtab" data-subtab="simulator">Event Simulator</button>
    </div>

    <div class="dev-subpanel" data-subpanel="debug">
      <div class="card">
        <h2>Streamer Debug</h2>
        <div class="muted" style="margin-bottom:10px;">
          Streamer-only shortcuts proxied over Game WebSocket (:5001). Requires an active run. No viewer points spent.
        </div>

        <h3>Quick Actions</h3>
        <div class="dbg-btns toolbar">${quickBtns}</div>

        <hr />
        <h3>Give Item</h3>
        <div class="dbg-row toolbar">
          <div class="dbg-ac" style="position:relative;flex:1;min-width:220px;max-width:360px;">
            <input type="text" id="dbgItemInput" placeholder="Type to search items…" autocomplete="off" spellcheck="false" style="width:100%;" />
            <ul class="dbg-ac-list" id="dbgItemList" hidden></ul>
          </div>
          <label style="flex-direction:row;align-items:center;gap:4px;">qty
            <input type="number" id="dbgItemQty" min="1" max="999" value="1" style="width:70px;" />
          </label>
          <label style="flex-direction:row;align-items:center;gap:4px;">+lvl
            <input type="number" id="dbgItemLvl" min="0" max="99" value="0" style="width:64px;" />
          </label>
          <button type="button" class="btn btn-primary btn-sm" id="dbgGiveItemBtn">Give</button>
        </div>
        <div class="dbg-suggest toolbar" style="margin-top:4px;">
          ${itemPresetBtns}
          <button type="button" class="btn btn-sm btn-secondary" data-dbg-action="streamer_give_bags" title="Velvet pouch, scroll holder, potion bandolier, magical holster">All bags</button>
        </div>

        <hr />
        <h3>Hero Level &amp; Floor</h3>
        <div class="dbg-row toolbar">
          <label style="flex-direction:row;align-items:center;gap:6px;">Level
            <input type="number" id="dbgHeroLvl" min="1" max="30" value="1" style="width:72px;" />
          </label>
          <button type="button" class="btn btn-primary btn-sm" id="dbgSetLevelBtn">Set level</button>
          <label style="flex-direction:row;align-items:center;gap:6px;margin-left:12px;">Floor
            <input type="number" id="dbgFloor" min="1" max="26" value="1" style="width:72px;" />
          </label>
          <button type="button" class="btn btn-primary btn-sm" id="dbgGotoFloorBtn">Go</button>
        </div>
        <div class="dbg-floors toolbar">${floorBtns}</div>

        <hr />
        <h3>Buff / Debuff</h3>
        <div class="dbg-row toolbar">
          <div class="dbg-ac" style="position:relative;flex:1;min-width:220px;max-width:340px;">
            <input type="text" id="dbgBuffInput" placeholder="Search buffs / debuffs…" autocomplete="off" spellcheck="false" style="width:100%;" />
            <ul class="dbg-ac-list" id="dbgBuffList" hidden></ul>
          </div>
          <label style="flex-direction:row;align-items:center;gap:6px;">turns
            <input type="number" id="dbgBuffDur" min="0" max="9999" value="0" title="0 = default duration" style="width:78px;" />
          </label>
          <button type="button" class="btn btn-primary btn-sm" id="dbgApplyBuffBtn">Buff</button>
          <button type="button" class="btn btn-danger btn-sm" id="dbgApplyDebuffBtn">Debuff</button>
        </div>

        <hr />
        <div id="dbgStatus" class="dbg-status">—</div>
      </div>
    </div>

    <div class="dev-subpanel" data-subpanel="gamedata" hidden>
      <div class="card">
        <div class="toolbar" style="justify-content:space-between;margin-top:0;">
          <div>
            <h2 style="margin-bottom:4px;">Game Data Snapshot</h2>
            <div class="muted" id="gameDataMeta">Latest game state cached by Stream Hub.</div>
          </div>
          <div class="toolbar" style="margin:0;">
            <button type="button" class="btn btn-sm btn-secondary" id="gdTreeBtn">Tree</button>
            <button type="button" class="btn btn-sm btn-secondary" id="gdRawBtn">Raw JSON</button>
            <button type="button" class="btn btn-sm btn-secondary" id="gdExpandAllBtn">Expand all</button>
            <button type="button" class="btn btn-sm btn-secondary" id="gdCollapseAllBtn">Collapse all</button>
            <button type="button" class="btn btn-sm btn-secondary" id="gdCopyBtn">Copy JSON</button>
            <button type="button" class="btn btn-sm btn-primary" id="gdRefreshBtn">Refresh</button>
          </div>
        </div>
        <div id="gameDataOut"></div>
      </div>
    </div>

    <div class="dev-subpanel" data-subpanel="inspector" hidden>
      <div class="grid-2">
        <div class="card">
          <div class="toolbar" style="justify-content:space-between;margin-top:0;">
            <h2>Live Inspector (<code>/ws/inspector</code>)</h2>
            <div class="toolbar" style="margin:0;">
              <input type="text" id="devInspectorFilter" placeholder="Filter frames…" style="width:160px;" />
              <button type="button" class="btn btn-sm btn-secondary" id="devInspectorPauseBtn">Pause</button>
              <button type="button" class="btn btn-sm btn-secondary" id="devInspectorClearBtn">Clear</button>
            </div>
          </div>
          <div id="devLiveFeed" class="log-feed">
            <div class="muted">Waiting for /ws/inspector frames…</div>
          </div>
        </div>

        <div class="card">
          <div class="toolbar" style="justify-content:space-between;margin-top:0;">
            <h2>SQLite Audit Log</h2>
            <div class="toolbar" style="margin:0;">
              <select id="devAuditCategory">
                <option value="">All categories</option>
                <option value="spend">spend</option>
                <option value="summon">summon</option>
                <option value="failed">failed</option>
                <option value="admin">admin</option>
                <option value="donation">donation</option>
              </select>
              <button type="button" class="btn btn-sm btn-secondary" id="devAuditRefreshBtn">Refresh</button>
            </div>
          </div>
          <div id="devAuditFeed" class="log-feed"></div>
        </div>
      </div>
    </div>

    <div class="dev-subpanel" data-subpanel="simulator" hidden>
      <div class="card">
        <h2>Offline Event Simulator</h2>
        <div class="muted" style="margin-bottom:8px;">
          Inject synthetic events into <code>POST /api/debug/simulate</code> without Twitch/YouTube/TikTok/OBS/Game running.
        </div>
        <div class="preset-bar toolbar">${simPresetBtns}</div>
        <div class="form-grid" style="margin-bottom:10px;">
          <label>Source
            <select id="simSource">
              <option value="streamerbot">streamerbot</option>
              <option value="casterlabs">casterlabs</option>
              <option value="game">game</option>
              <option value="obs">obs</option>
              <option value="streamdeck">streamdeck</option>
            </select>
          </label>
          <label>Event Type
            <input type="text" id="simEventType" placeholder="chat_message" />
          </label>
        </div>
        <label class="block-label">Payload JSON
          <textarea id="simPayload" class="code-area" rows="8"></textarea>
        </label>
        <label class="block-label">Optional Mock Game Result JSON (leave blank to use real/default)
          <textarea id="simMockGame" class="code-area" rows="3" placeholder='{"success": true, "monster": "rat"}'></textarea>
        </label>
        <div class="actions-row">
          <button type="button" class="btn btn-primary" id="simRunBtn">Dispatch Simulation</button>
        </div>
        <h3>Dispatch Output</h3>
        <pre id="simOutput" class="code-pre">Click a preset and press Dispatch Simulation.</pre>
      </div>
    </div>
  `;
}

function bindEvents() {
  if (!rootEl) return;

  // Sub-tabs
  q("#devSubtabs")?.addEventListener("click", (ev) => {
    const btn = ev.target.closest(".subtab");
    if (!btn) return;
    setSubtab(btn.dataset.subtab);
  });

  // Quick actions (including All bags)
  rootEl.querySelectorAll("[data-dbg-action]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const action = btn.getAttribute("data-dbg-action");
      callDebugEndpoint("/api/admin/debug/action", { action });
    });
  });

  // Give item presets
  rootEl.querySelectorAll("[data-dbg-item]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const item = btn.getAttribute("data-dbg-item");
      const quantity = parseInt(btn.getAttribute("data-dbg-qty"), 10) || 1;
      const level = parseInt(btn.getAttribute("data-dbg-lvl"), 10) || 0;
      const itemEl = q("#dbgItemInput");
      const qtyEl = q("#dbgItemQty");
      const lvlEl = q("#dbgItemLvl");
      if (itemEl) itemEl.value = item;
      if (qtyEl) qtyEl.value = String(quantity);
      if (lvlEl) lvlEl.value = String(level);
      callDebugEndpoint("/api/admin/debug/give-item", { item, quantity, level });
    });
  });

  const doGiveItem = () => {
    const item = (q("#dbgItemInput")?.value || "").trim();
    if (!item) {
      setDbgStatus("Enter an item name", false);
      return;
    }
    const quantity = Math.max(1, parseInt(q("#dbgItemQty")?.value, 10) || 1);
    const level = Math.max(0, parseInt(q("#dbgItemLvl")?.value, 10) || 0);
    callDebugEndpoint("/api/admin/debug/give-item", { item, quantity, level });
  };
  q("#dbgGiveItemBtn")?.addEventListener("click", doGiveItem);

  // Item search autocomplete via POST /api/admin/debug/search
  const itemInput = q("#dbgItemInput");
  const itemList = q("#dbgItemList");
  const itemAc = createAutocomplete(itemInput, itemList, {
    getRows: null,
    onPick: (row) => {
      if (itemInput) itemInput.value = row.value;
    },
    onEnterEmpty: doGiveItem,
  });

  itemInput?.addEventListener("input", () => {
    clearTimeout(itemSearchTimer);
    const query = itemInput.value.trim();
    if (query.length < 2) {
      itemAc.close();
      return;
    }
    const seq = ++itemSearchSeq;
    itemSearchTimer = setTimeout(async () => {
      try {
        const res = await api("/api/admin/debug/search", {
          method: "POST",
          body: JSON.stringify({ query, limit: 25 }),
        });
        if (seq !== itemSearchSeq) return;
        const rawItems =
          (Array.isArray(res.items) && res.items) ||
          (Array.isArray(res.results) && res.results) ||
          (res.result && Array.isArray(res.result.items) && res.result.items) ||
          (res.result && Array.isArray(res.result.results) && res.result.results) ||
          [];
        const rows = rawItems.map((it) => {
          if (typeof it === "string") return { label: it, value: it, meta: "" };
          const name = it.name || it.label || it.class || String(it);
          const meta =
            it.hint && it.hint !== name
              ? it.hint
              : it.category || it.type || "";
          return { label: name, value: name, meta };
        });
        itemAc.open(rows);
      } catch (_) {
        // Ignore transient search errors when game is offline
      }
    }, 180);
  });

  // Buff/Debuff autocomplete
  const buffInput = q("#dbgBuffInput");
  const buffList = q("#dbgBuffList");
  const doApplyBuff = (isDebuff) => {
    const buff = (buffInput?.value || "").trim();
    if (!buff) {
      setDbgStatus("Enter a buff/debuff name", false);
      return;
    }
    const rawDur = parseFloat(q("#dbgBuffDur")?.value);
    const body = { buff, is_debuff: !!isDebuff };
    if (Number.isFinite(rawDur) && rawDur > 0) {
      body.duration = rawDur;
    }
    callDebugEndpoint("/api/admin/debug/apply-buff", body);
  };
  createAutocomplete(buffInput, buffList, {
    getRows: () => BUFF_CATALOG,
    onPick: (row) => {
      if (buffInput) buffInput.value = row.value;
      selectedBuffKind = row.kind || "";
    },
    onEnterEmpty: () => doApplyBuff(selectedBuffKind === "debuff"),
  });
  q("#dbgApplyBuffBtn")?.addEventListener("click", () => doApplyBuff(false));
  q("#dbgApplyDebuffBtn")?.addEventListener("click", () => doApplyBuff(true));

  // Hero level & floor
  q("#dbgSetLevelBtn")?.addEventListener("click", () => {
    const level = parseInt(q("#dbgHeroLvl")?.value, 10);
    if (!level || level < 1) {
      setDbgStatus("Enter a valid hero level (1–30)", false);
      return;
    }
    callDebugEndpoint("/api/admin/debug/set-level", { level });
  });

  const gotoFloor = (depthVal) => {
    const depth = parseInt(depthVal, 10);
    if (!depth || depth < 1) {
      setDbgStatus("Enter a valid floor (1–26)", false);
      return;
    }
    const floorEl = q("#dbgFloor");
    if (floorEl) floorEl.value = String(depth);
    callDebugEndpoint("/api/admin/debug/goto-floor", { depth });
  };
  q("#dbgGotoFloorBtn")?.addEventListener("click", () =>
    gotoFloor(q("#dbgFloor")?.value)
  );
  rootEl.querySelectorAll("[data-dbg-floor]").forEach((btn) => {
    btn.addEventListener("click", () =>
      gotoFloor(btn.getAttribute("data-dbg-floor"))
    );
  });

  // Game Data controls
  q("#gdTreeBtn")?.addEventListener("click", () => {
    gameViewMode = "tree";
    renderGameDataView();
  });
  q("#gdRawBtn")?.addEventListener("click", () => {
    gameViewMode = "raw";
    renderGameDataView();
  });
  q("#gdExpandAllBtn")?.addEventListener("click", () => {
    q("#gameDataOut")
      ?.querySelectorAll("details")
      .forEach((d) => {
        d.open = true;
      });
  });
  q("#gdCollapseAllBtn")?.addEventListener("click", () => {
    q("#gameDataOut")
      ?.querySelectorAll("details")
      .forEach((d) => {
        d.open = false;
      });
  });
  q("#gdCopyBtn")?.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(JSON.stringify(lastSnapshot || {}, null, 2));
      toast("Copied Game Data JSON", "ok");
    } catch (e) {
      toast("Clipboard copy failed: " + e.message, "err");
    }
  });
  q("#gdRefreshBtn")?.addEventListener("click", async () => {
    if (ctx && typeof ctx.refreshAll === "function") {
      await ctx.refreshAll();
      toast("Game snapshot refreshed", "info");
    }
  });

  // Live Inspector controls
  q("#devInspectorFilter")?.addEventListener("input", renderInspectorFeed);
  q("#devInspectorPauseBtn")?.addEventListener("click", (ev) => {
    inspectorPaused = !inspectorPaused;
    ev.target.textContent = inspectorPaused ? "Resume" : "Pause";
    if (!inspectorPaused) renderInspectorFeed();
  });
  q("#devInspectorClearBtn")?.addEventListener("click", () => {
    inspectorEntries = [];
    renderInspectorFeed();
  });
  q("#devAuditCategory")?.addEventListener("change", loadAuditLog);
  q("#devAuditRefreshBtn")?.addEventListener("click", loadAuditLog);

  // Simulator controls
  rootEl.querySelectorAll("[data-sim-preset]").forEach((btn) => {
    btn.addEventListener("click", () =>
      applySimPreset(btn.getAttribute("data-sim-preset"))
    );
  });
  q("#simRunBtn")?.addEventListener("click", dispatchSimulation);
}

export function initDevDebug(moduleCtx) {
  ctx = moduleCtx;
  rootEl = document.getElementById("tab-dev");
  if (!rootEl) return;
  rootEl.innerHTML = buildMarkup();
  bindEvents();
  applySimPreset("twitch_spawn");
  setSubtab("debug");
  loadAuditLog();
}

export function renderDevDebug(state) {
  if (!rootEl || !state) return;
  lastSnapshot = state.game_snapshot || null;

  const metaEl = q("#gameDataMeta");
  if (metaEl) {
    const connected = !!(state.connections && state.connections.game_connected);
    const depth = lastSnapshot && lastSnapshot.depth != null ? `Depth ${lastSnapshot.depth}` : "No active run";
    const scene = lastSnapshot && lastSnapshot.scene ? ` · Scene: ${lastSnapshot.scene}` : "";
    metaEl.textContent = `${connected ? "Game WS Connected" : "Game WS Disconnected"} · ${depth}${scene}`;
  }

  if (activeSubtab === "gamedata") {
    renderGameDataView();
  }
}
