import {
  api,
  toast,
  escapeHtml,
  escapeAttr,
  BESTIARY_PRESETS,
} from "./api.js";

const BESTIARY_PRESETS_STORAGE = "spd_bestiary_presets";

const FALLBACK_BESTIARY_PRESETS = {
  default: {
    summon_exp_multiplier: 1,
    heat_window_sec: 900,
    sprint_donor_reward: 100,
    sprint_donor_reward_per_level: 100,
    per_user_bar_cap_fraction: 0,
    repeat_mob_diminishing: false,
    shatter_event: {
      enabled: true,
      duration_sec: 60,
      jackpot_chance: 0.01,
      rat_max_fraction: 0.25,
      sidecar_chance_by_level: { "1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1.0 },
    },
    soft_floor: {
      enabled: true,
      top_n: 3,
      bonus: 0.25,
      min_unique_summoners: 10,
      apply_to_bar: true,
      apply_to_sprint: true,
      apply_to_heat: true,
    },
    levels: [
      { level: 1, zone: "Sewers", bar_threshold: 1000, pip_count: 3, monsters: ["rat", "albino", "snake", "gnoll", "crab", "slime", "swarm", "thief"] },
      { level: 2, zone: "Prison", bar_threshold: 1500, pip_count: 4, monsters: ["skeleton", "dm100", "guard", "necromancer"] },
      { level: 3, zone: "Caves", bar_threshold: 2000, pip_count: 5, monsters: ["bat", "brute", "shaman", "spinner", "ghoul"] },
      { level: 4, zone: "City", bar_threshold: 2500, pip_count: 6, monsters: ["elemental", "warlock", "monk", "golem", "succubus"] },
      { level: 5, zone: "Halls", bar_threshold: 2500, pip_count: 6, monsters: ["eye", "scorpio"] },
    ],
  },
  fast: {
    summon_exp_multiplier: 1,
    heat_window_sec: 900,
    sprint_donor_reward: 100,
    sprint_donor_reward_per_level: 100,
    per_user_bar_cap_fraction: 0,
    repeat_mob_diminishing: false,
    shatter_event: {
      enabled: true,
      duration_sec: 60,
      jackpot_chance: 0.01,
      rat_max_fraction: 0.25,
      sidecar_chance_by_level: { "1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1.0 },
    },
    soft_floor: {
      enabled: true,
      top_n: 3,
      bonus: 0.25,
      min_unique_summoners: 10,
      apply_to_bar: true,
      apply_to_sprint: true,
      apply_to_heat: true,
    },
    levels: [
      { level: 1, zone: "Sewers", bar_threshold: 500, pip_count: 3, monsters: ["rat", "albino", "snake", "gnoll", "crab", "slime", "swarm"] },
      { level: 2, zone: "Prison", bar_threshold: 700, pip_count: 5, monsters: ["skeleton", "dm100", "guard", "necromancer", "thief"] },
      { level: 3, zone: "Caves", bar_threshold: 1000, pip_count: 5, monsters: ["bat", "brute", "shaman", "spinner"] },
      { level: 4, zone: "Metro", bar_threshold: 1200, pip_count: 6, monsters: ["ghoul", "elemental", "warlock", "monk", "golem"] },
      { level: 5, zone: "Halls", bar_threshold: 2222, pip_count: 10, monsters: ["eye", "scorpio", "succubus"] },
    ],
  },
  slow: {
    summon_exp_multiplier: 1,
    heat_window_sec: 1200,
    sprint_donor_reward: 100,
    sprint_donor_reward_per_level: 100,
    per_user_bar_cap_fraction: 0.25,
    repeat_mob_diminishing: true,
    shatter_event: {
      enabled: true,
      duration_sec: 60,
      jackpot_chance: 0.01,
      rat_max_fraction: 0.25,
      sidecar_chance_by_level: { "1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1.0 },
    },
    soft_floor: {
      enabled: true,
      top_n: 3,
      bonus: 0.25,
      min_unique_summoners: 10,
      apply_to_bar: true,
      apply_to_sprint: true,
      apply_to_heat: true,
    },
    levels: [
      { level: 1, zone: "Sewers", bar_threshold: 2000, pip_count: 2, monsters: ["rat", "albino", "snake", "gnoll", "crab", "slime", "swarm", "thief"] },
      { level: 2, zone: "Prison", bar_threshold: 3000, pip_count: 3, monsters: ["skeleton", "dm100", "guard", "necromancer"] },
      { level: 3, zone: "Caves", bar_threshold: 4000, pip_count: 3, monsters: ["bat", "brute", "shaman", "spinner", "ghoul"] },
      { level: 4, zone: "City", bar_threshold: 5000, pip_count: 4, monsters: ["elemental", "warlock", "monk", "golem", "succubus"] },
      { level: 5, zone: "Halls", bar_threshold: 5000, pip_count: 4, monsters: ["eye", "scorpio"] },
    ],
  },
};

let ctx = null;
let rootEl = null;
let dirty = false;
let cfgCache = null;

function q(sel) {
  return rootEl ? rootEl.querySelector(sel) : null;
}

function setDirty(flag) {
  dirty = !!flag;
  if (ctx && typeof ctx.markDirty === "function") {
    ctx.markDirty("bestiary", dirty);
  }
}

export function isBestiaryDirty() {
  return dirty;
}

function getBuiltInPreset(key) {
  const src =
    (BESTIARY_PRESETS && BESTIARY_PRESETS[key]) ||
    FALLBACK_BESTIARY_PRESETS[key] ||
    FALLBACK_BESTIARY_PRESETS.default;
  return JSON.parse(JSON.stringify(src));
}

function getCustomPresets() {
  try {
    const arr = JSON.parse(localStorage.getItem(BESTIARY_PRESETS_STORAGE) || "[]");
    return Array.isArray(arr) ? arr : [];
  } catch (_) {
    return [];
  }
}

function saveCustomPresets(arr) {
  try {
    localStorage.setItem(BESTIARY_PRESETS_STORAGE, JSON.stringify(arr));
  } catch (_) {}
}

function refreshPresetsSelect() {
  const sel = q("#bestiaryPresetsSelect");
  if (!sel) return;
  const presets = getCustomPresets();
  const cur = sel.value;
  sel.innerHTML =
    '<option value="">— Custom presets —</option>' +
    presets
      .map((p) => `<option value="${escapeAttr(p.id)}">${escapeHtml(p.name)}</option>`)
      .join("");
  if (cur && presets.some((p) => String(p.id) === cur)) {
    sel.value = cur;
  }
}

function fillLevelsEditor(levels) {
  const host = q("#bestiaryLevelsEditor");
  if (!host) return;
  const list =
    Array.isArray(levels) && levels.length
      ? levels
      : FALLBACK_BESTIARY_PRESETS.default.levels;
  const pipDefaults = { 1: 3, 2: 4, 3: 5, 4: 6, 5: 6 };

  host.innerHTML = `
    <table class="data-table">
      <thead>
        <tr>
          <th style="width:44px;">Lvl</th>
          <th style="width:120px;">Zone</th>
          <th style="width:110px;">Threshold XP</th>
          <th style="width:84px;">Pips</th>
          <th>Monsters (comma-separated)</th>
        </tr>
      </thead>
      <tbody>
        ${list
          .map((entry) => {
            const lvl = entry.level ?? 1;
            const zone = entry.zone || `Level ${lvl}`;
            const thr = entry.bar_threshold ?? 0;
            const pips = entry.pip_count != null ? entry.pip_count : pipDefaults[lvl] || 3;
            const monsters = Array.isArray(entry.monsters) ? entry.monsters.join(", ") : "";
            return `
              <tr data-bestiary-level="${escapeAttr(lvl)}">
                <td><strong>L${escapeHtml(lvl)}</strong></td>
                <td><input type="text" data-bf="zone" value="${escapeAttr(zone)}" style="width:100%;" /></td>
                <td><input type="number" data-bf="thr" min="0" value="${escapeAttr(thr)}" style="width:100%;" /></td>
                <td><input type="number" data-bf="pips" min="0" max="12" value="${escapeAttr(pips)}" style="width:100%;" /></td>
                <td><input type="text" data-bf="monsters" value="${escapeAttr(monsters)}" style="width:100%;" /></td>
              </tr>`;
          })
          .join("")}
      </tbody>
    </table>
  `;
}

function applyConfigToForm(cfg) {
  if (!cfg || typeof cfg !== "object") return;
  cfgCache = JSON.parse(JSON.stringify(cfg));

  const setV = (id, v, d) => {
    const el = q("#" + id);
    if (el) el.value = v != null ? String(v) : String(d);
  };
  const setC = (id, v) => {
    const el = q("#" + id);
    if (el) el.checked = !!v;
  };

  setV("b_summon_exp_mult", cfg.summon_exp_multiplier ?? cfg.summon_exp_mult, 1);
  setV("b_heat_window_sec", cfg.heat_window_sec, 1200);
  setV("b_sprint_donor_reward", cfg.sprint_donor_reward, 100);
  setV("b_sprint_donor_reward_per_level", cfg.sprint_donor_reward_per_level, 100);
  setV("b_per_user_bar_cap", cfg.per_user_bar_cap_fraction, 0.25);
  setC("b_repeat_mob_diminishing", cfg.repeat_mob_diminishing);

  const sf = cfg.soft_floor || {};
  setC("b_sf_enabled", sf.enabled !== false);
  setV("b_sf_top_n", sf.top_n, 3);
  setV("b_sf_bonus", sf.bonus, 0.25);
  setV("b_sf_min_unique", sf.min_unique_summoners, 10);
  setV(
    "b_sf_exclude",
    Array.isArray(sf.exclude_users) ? sf.exclude_users.join(", ") : "",
    ""
  );
  setC("b_sf_bar", sf.apply_to_bar !== false);
  setC("b_sf_sprint", sf.apply_to_sprint !== false);
  setC("b_sf_heat", sf.apply_to_heat !== false);

  const se = cfg.shatter_event || {};
  setC("b_shatter_enabled", se.enabled !== false);
  setV("b_shatter_duration", se.duration_sec, 60);
  const jackpotPct =
    Math.round((Number(se.jackpot_chance != null ? se.jackpot_chance : 0.01) || 0) * 1000) /
    10;
  setV("b_shatter_jackpot", jackpotPct, 1);
  const ratPct = Math.round(
    (Number(se.rat_max_fraction != null ? se.rat_max_fraction : 0.25) || 0.25) * 100
  );
  setV("b_shatter_rat_cap", ratPct, 25);

  const sc = se.sidecar_chance_by_level || {};
  const scPct = (lvl, fallback) => {
    const raw = sc[lvl] != null ? sc[lvl] : sc[String(lvl)];
    const val = raw != null ? Number(raw) : fallback;
    return Math.round((Number.isFinite(val) ? val : fallback) * 100);
  };
  setV("b_shatter_sc_1", scPct(1, 0.8), 80);
  setV("b_shatter_sc_2", scPct(2, 0.88), 88);
  setV("b_shatter_sc_3", scPct(3, 0.94), 94);
  setV("b_shatter_sc_4", scPct(4, 0.98), 98);
  setV("b_shatter_sc_5", scPct(5, 1.0), 100);

  fillLevelsEditor(cfg.levels || []);
}

function collectConfigPayload() {
  const base = cfgCache && typeof cfgCache === "object" ? JSON.parse(JSON.stringify(cfgCache)) : {};
  const pipDefaults = { 1: 3, 2: 4, 3: 5, 4: 6, 5: 6 };
  const levels = [];

  if (rootEl) {
    rootEl.querySelectorAll("#bestiaryLevelsEditor tr[data-bestiary-level]").forEach((row) => {
      const lvl = parseInt(row.dataset.bestiaryLevel, 10) || 1;
      const zone = (row.querySelector('[data-bf="zone"]')?.value || "").trim() || `Level ${lvl}`;
      const thr = Math.max(0, parseInt(row.querySelector('[data-bf="thr"]')?.value, 10) || 0);
      const rawPips = parseInt(row.querySelector('[data-bf="pips"]')?.value, 10);
      const pips = Number.isNaN(rawPips)
        ? pipDefaults[lvl] || 3
        : Math.max(0, Math.min(12, rawPips));
      const monsters = (row.querySelector('[data-bf="monsters"]')?.value || "")
        .split(",")
        .map((s) => s.trim().toLowerCase())
        .filter(Boolean);
      levels.push({
        level: lvl,
        zone,
        bar_threshold: thr,
        pip_count: pips,
        monsters,
      });
    });
  }

  const pct01 = (id, def) => {
    const n = parseFloat(q("#" + id)?.value);
    if (!Number.isFinite(n)) return def;
    return Math.max(0, Math.min(1, n / 100));
  };
  const num = (id, def) => {
    const n = parseFloat(q("#" + id)?.value);
    return Number.isFinite(n) ? n : def;
  };
  const intv = (id, def) => {
    const n = parseInt(q("#" + id)?.value, 10);
    return Number.isNaN(n) ? def : n;
  };
  const chk = (id) => !!q("#" + id)?.checked;

  const excludeUsers = (q("#b_sf_exclude")?.value || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  const prevSf = base.soft_floor && typeof base.soft_floor === "object" ? base.soft_floor : {};
  const prevSe =
    base.shatter_event && typeof base.shatter_event === "object" ? base.shatter_event : {};

  return {
    ...base,
    summon_exp_multiplier: Math.max(0, num("b_summon_exp_mult", 1)),
    heat_window_sec: Math.max(60, intv("b_heat_window_sec", 900)),
    sprint_donor_reward: Math.max(0, intv("b_sprint_donor_reward", 100)),
    sprint_donor_reward_per_level: Math.max(0, intv("b_sprint_donor_reward_per_level", 100)),
    per_user_bar_cap_fraction: Math.max(0, Math.min(1, num("b_per_user_bar_cap", 0))),
    repeat_mob_diminishing: chk("b_repeat_mob_diminishing"),
    soft_floor: {
      ...prevSf,
      enabled: chk("b_sf_enabled"),
      top_n: Math.max(1, intv("b_sf_top_n", 3)),
      bonus: Math.max(0, num("b_sf_bonus", 0.25)),
      min_unique_summoners: Math.max(0, intv("b_sf_min_unique", 10)),
      exclude_users: excludeUsers,
      apply_to_bar: chk("b_sf_bar"),
      apply_to_sprint: chk("b_sf_sprint"),
      apply_to_heat: chk("b_sf_heat"),
    },
    shatter_event: {
      ...prevSe,
      enabled: chk("b_shatter_enabled"),
      duration_sec: Math.max(5, Math.min(600, intv("b_shatter_duration", 60))),
      jackpot_chance: pct01("b_shatter_jackpot", 0.01),
      rat_max_fraction: pct01("b_shatter_rat_cap", 0.25),
      sidecar_chance_by_level: {
        "1": pct01("b_shatter_sc_1", 0.8),
        "2": pct01("b_shatter_sc_2", 0.88),
        "3": pct01("b_shatter_sc_3", 0.94),
        "4": pct01("b_shatter_sc_4", 0.98),
        "5": pct01("b_shatter_sc_5", 1.0),
      },
    },
    levels: levels.length ? levels : base.levels || FALLBACK_BESTIARY_PRESETS.default.levels,
  };
}

function applyBuiltInPreset(key) {
  const current = collectConfigPayload();
  const incoming = getBuiltInPreset(key);
  const merged = { ...current, ...incoming };
  merged.soft_floor = { ...(current.soft_floor || {}), ...(incoming.soft_floor || {}) };
  if (Array.isArray(current.soft_floor && current.soft_floor.exclude_users)) {
    merged.soft_floor.exclude_users = current.soft_floor.exclude_users.slice();
  }
  merged.shatter_event = { ...(current.shatter_event || {}), ...(incoming.shatter_event || {}) };
  if (incoming.shatter_event && incoming.shatter_event.sidecar_chance_by_level) {
    merged.shatter_event.sidecar_chance_by_level = {
      ...incoming.shatter_event.sidecar_chance_by_level,
    };
  }
  const curLevels = Array.isArray(current.levels) ? current.levels : [];
  merged.levels = (incoming.levels || []).map((pl) => {
    const cur = curLevels.find((l) => Number(l.level) === Number(pl.level)) || {};
    const keepMonsters = Array.isArray(cur.monsters) && cur.monsters.length > 0;
    return {
      ...cur,
      ...pl,
      zone: cur.zone && String(cur.zone).trim() ? cur.zone : pl.zone,
      monsters: keepMonsters ? cur.monsters.slice() : (pl.monsters || []).slice(),
    };
  });
  applyConfigToForm(merged);
  setDirty(true);
  toast(`Applied "${key}" Bestiary preset (click Save to push)`, "info");
}

function renderLiveGlance(bestiary) {
  const b = bestiary || {};
  const lvl = b.level ?? 1;
  const zone = b.zone || "Sewers";
  const xp = b.bar_xp ?? 0;
  const thr = b.bar_threshold ?? 0;
  const pct = thr > 0 ? Math.min(100, Math.round((xp / thr) * 100)) : 100;

  const barEl = q("#bestiaryGlanceBar");
  if (barEl) {
    barEl.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:baseline;margin-bottom:6px;">
        <strong style="font-size:15px;">Level ${escapeHtml(lvl)} — ${escapeHtml(zone)}</strong>
        <span>${thr > 0 ? `${xp} / ${thr} XP (${pct}%)` : `${xp} XP (MAX)`}</span>
      </div>
      <div style="height:8px;background:var(--bg);border:1px solid var(--border);border-radius:999px;overflow:hidden;">
        <div style="height:100%;width:${pct}%;background:var(--accent);transition:width 0.25s;"></div>
      </div>
    `;
  }

  const sprint = b.sprint || {};
  const sprintEl = q("#bestiaryGlanceSprint");
  if (sprintEl) {
    if (sprint.has_leader) {
      const topHtml =
        Array.isArray(sprint.top) && sprint.top.length > 1
          ? `<div class="muted" style="margin-top:4px;">Top: ${sprint.top
              .map((t) => `#${t.rank} ${escapeHtml(t.username)} (${t.xp})`)
              .join(" · ")}</div>`
          : "";
      sprintEl.innerHTML = `<strong>${escapeHtml(sprint.username)}</strong> — ${sprint.xp || 0} XP${topHtml}`;
    } else {
      sprintEl.innerHTML = '<span class="muted">No sprint leader yet</span>';
    }
  }

  const heat = b.heat || {};
  const heatEl = q("#bestiaryGlanceHeat");
  if (heatEl) {
    const mins = Math.max(1, Math.floor((heat.window_sec || 900) / 60));
    heatEl.innerHTML = heat.has_leader
      ? `<strong>${escapeHtml(heat.username)}</strong> — ${heat.xp || 0} XP <span class="muted">(${mins}m window · 2×)</span>`
      : `<span class="muted">No heat leader (${mins}m window)</span>`;
  }

  const hallEl = q("#bestiaryGlanceHall");
  if (hallEl) {
    const hall = Array.isArray(b.hall_of_fame) ? b.hall_of_fame : [];
    hallEl.innerHTML = hall.length
      ? hall
          .map(
            (h) =>
              `<div class="list-item"><strong>L${escapeHtml(h.level)} ${escapeHtml(
                h.zone || ""
              )}</strong>: ${escapeHtml(h.user || "?")} <span class="muted">(${h.xp || 0} XP)</span></div>`
          )
          .join("")
      : '<span class="muted">No Hall of Fame winners yet this session.</span>';
  }
}

export async function saveBestiary() {
  const payload = collectConfigPayload();
  try {
    const res = await api("/api/admin/bestiary/config", {
      method: "PUT",
      body: JSON.stringify(payload),
    });
    if (res && res.config) {
      applyConfigToForm(res.config);
    }
    if (res && res.bestiary) {
      renderLiveGlance(res.bestiary);
    }
    setDirty(false);
    toast("Bestiary config saved & broadcast", "ok");
    if (ctx && typeof ctx.refreshAll === "function") {
      await ctx.refreshAll();
    }
    return true;
  } catch (e) {
    toast("Bestiary save failed: " + e.message, "err");
    return false;
  }
}

function buildMarkup() {
  return `
    <div class="card">
      <div class="toolbar" style="justify-content:space-between;margin-top:0;">
        <div>
          <h2 style="margin-bottom:4px;">Bestiary Live Glance</h2>
          <div class="muted">Live progression synced to Godot Companion HUD. Threshold edits below take effect immediately on save.</div>
        </div>
        <button type="button" class="btn btn-danger" id="bestiaryResetBtn" title="Reset Bestiary progress back to Level 1">Reset Bestiary</button>
      </div>
      <div id="bestiaryGlanceBar" class="kpi-box">—</div>
      <div class="grid-2" style="margin-bottom:0;">
        <div class="kpi-box">
          <div class="muted" style="margin-bottom:4px;">Sprint Leader</div>
          <div id="bestiaryGlanceSprint">—</div>
        </div>
        <div class="kpi-box">
          <div class="muted" style="margin-bottom:4px;">Heat Leader</div>
          <div id="bestiaryGlanceHeat">—</div>
        </div>
      </div>
      <h3 style="margin-top:12px;">Hall of Fame</h3>
      <div id="bestiaryGlanceHall" class="list-box">—</div>
    </div>

    <div class="card">
      <div class="toolbar" style="justify-content:space-between;margin-top:0;">
        <h2>Bestiary Configuration</h2>
        <div class="toolbar" style="margin:0;">
          <button type="button" class="btn btn-secondary" id="bestiaryReloadBtn">Reload</button>
          <button type="button" class="btn btn-primary" id="bestiarySaveBtn">Save Bestiary Config</button>
        </div>
      </div>

      <div class="ss-toolbar toolbar">
        <button type="button" class="btn btn-sm btn-secondary" id="bestiaryPresetDefault" title="Balanced bars (1000–2500), keeps zone names &amp; monster lists.">Default</button>
        <button type="button" class="btn btn-sm btn-secondary" id="bestiaryPresetFast" title="Faster stream pace (500–2222), more Shatter pips.">Fast</button>
        <button type="button" class="btn btn-sm btn-secondary" id="bestiaryPresetSlow" title="Long-stream grind (2000–5000), fewer Shatter pips.">Slow</button>
        <select id="bestiaryPresetsSelect" title="Saved Bestiary presets (localStorage)"></select>
        <button type="button" class="btn btn-sm btn-secondary" id="bestiaryPresetSave">Save config as…</button>
        <button type="button" class="btn btn-sm btn-secondary" id="bestiaryPresetApply">Apply</button>
        <button type="button" class="btn btn-sm btn-danger" id="bestiaryPresetDelete">Delete</button>
      </div>

      <h3>Core Progression</h3>
      <div class="form-grid">
        <label title="Global multiplier for Bestiary XP gained from !summon (1.0 = normal)">Summon EXP Mult
          <input type="number" id="b_summon_exp_mult" min="0" max="100" step="0.05" />
        </label>
        <label title="Rolling heat window in seconds">Heat Window (sec)
          <input type="number" id="b_heat_window_sec" min="60" step="30" />
        </label>
        <label title="Base donor points awarded to sprint winner when a zone clears">Sprint Donor Reward
          <input type="number" id="b_sprint_donor_reward" min="0" />
        </label>
        <label title="Extra donor points multiplied by zone level">Reward Per Level
          <input type="number" id="b_sprint_donor_reward_per_level" min="0" />
        </label>
        <label title="0 = off; e.g. 0.25 caps one user at 25% of bar XP">Per-User Bar Cap (0–1)
          <input type="number" id="b_per_user_bar_cap" min="0" max="1" step="0.05" />
        </label>
      </div>
      <div class="toolbar">
        <label style="flex-direction:row;align-items:center;gap:6px;">
          <input type="checkbox" id="b_repeat_mob_diminishing" /> Repeat-mob diminishing XP
        </label>
      </div>

      <hr />
      <div class="grid-2" style="margin-bottom:0;">
        <div>
          <h3 style="margin-top:0;">Soft Floor (Underdogs)</h3>
          <div class="toolbar">
            <label style="flex-direction:row;align-items:center;gap:6px;">
              <input type="checkbox" id="b_sf_enabled" /> Soft floor enabled
            </label>
          </div>
          <div class="form-grid">
            <label>Top N Excluded <input type="number" id="b_sf_top_n" min="1" /></label>
            <label title="e.g. 0.25 = +25% bonus">Bonus Fraction <input type="number" id="b_sf_bonus" min="0" max="2" step="0.05" /></label>
            <label>Min Unique Summoners <input type="number" id="b_sf_min_unique" min="0" /></label>
          </div>
          <label class="block-label">Exclude Users (comma-separated)
            <input type="text" id="b_sf_exclude" placeholder="user1, user2" style="width:100%;" />
          </label>
          <div class="toolbar">
            <label style="flex-direction:row;align-items:center;gap:6px;"><input type="checkbox" id="b_sf_bar" /> Apply to bar</label>
            <label style="flex-direction:row;align-items:center;gap:6px;"><input type="checkbox" id="b_sf_sprint" /> Apply to sprint</label>
            <label style="flex-direction:row;align-items:center;gap:6px;"><input type="checkbox" id="b_sf_heat" /> Apply to heat</label>
          </div>
        </div>

        <div>
          <h3 style="margin-top:0;">Shatter Event (Bar Pips → Timed Free Commands)</h3>
          <div class="toolbar">
            <label style="flex-direction:row;align-items:center;gap:6px;">
              <input type="checkbox" id="b_shatter_enabled" /> Shatter Event enabled
            </label>
          </div>
          <div class="form-grid">
            <label>Duration (sec) <input type="number" id="b_shatter_duration" min="5" max="600" /></label>
            <label title="Chance of eye/scorpio jackpot">Jackpot % <input type="number" id="b_shatter_jackpot" min="0" max="100" step="0.1" /></label>
            <label title="Max rat weight share in zone table">Rat Max % <input type="number" id="b_shatter_rat_cap" min="5" max="100" step="1" /></label>
          </div>
          <div style="margin-top:10px;">
            <div class="muted" style="margin-bottom:4px;">Sidecar Chance by Level (%)</div>
            <div class="toolbar" style="margin:0;">
              <label>L1 <input type="number" id="b_shatter_sc_1" min="0" max="100" step="1" style="width:66px;" /></label>
              <label>L2 <input type="number" id="b_shatter_sc_2" min="0" max="100" step="1" style="width:66px;" /></label>
              <label>L3 <input type="number" id="b_shatter_sc_3" min="0" max="100" step="1" style="width:66px;" /></label>
              <label>L4 <input type="number" id="b_shatter_sc_4" min="0" max="100" step="1" style="width:66px;" /></label>
              <label>L5 <input type="number" id="b_shatter_sc_5" min="0" max="100" step="1" style="width:66px;" /></label>
            </div>
          </div>
        </div>
      </div>

      <hr />
      <h3>Zone Levels (L1–L5)</h3>
      <div class="muted" style="margin-bottom:6px;">Halls threshold &gt; 0 loops Shatter Events when the bar fills.</div>
      <div id="bestiaryLevelsEditor"></div>
    </div>
  `;
}

function bindEvents() {
  if (!rootEl) return;

  const onEdit = (ev) => {
    if (ev.target && ev.target.id === "bestiaryPresetsSelect") return;
    setDirty(true);
  };
  rootEl.addEventListener("input", onEdit);
  rootEl.addEventListener("change", onEdit);

  q("#bestiaryResetBtn")?.addEventListener("click", async () => {
    if (!window.confirm("Reset Bestiary progress back to Level 1 (clears bar XP, sprint, heat, and Hall of Fame)?")) {
      return;
    }
    try {
      const res = await api("/api/admin/bestiary/reset", { method: "POST" });
      if (res && res.bestiary) renderLiveGlance(res.bestiary);
      toast("Bestiary reset to Level 1", "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Bestiary reset failed: " + e.message, "err");
    }
  });

  q("#bestiaryPresetDefault")?.addEventListener("click", () => applyBuiltInPreset("default"));
  q("#bestiaryPresetFast")?.addEventListener("click", () => applyBuiltInPreset("fast"));
  q("#bestiaryPresetSlow")?.addEventListener("click", () => applyBuiltInPreset("slow"));

  q("#bestiaryPresetSave")?.addEventListener("click", () => {
    const name = window.prompt("Save current Bestiary config as preset name:");
    if (!name || !name.trim()) return;
    const clean = name.trim();
    const presets = getCustomPresets();
    const existing = presets.find((p) => p.name.toLowerCase() === clean.toLowerCase());
    const data = collectConfigPayload();
    if (existing) {
      existing.name = clean;
      existing.data = data;
    } else {
      presets.push({ id: String(Date.now()), name: clean, data });
    }
    saveCustomPresets(presets);
    refreshPresetsSelect();
    const sel = q("#bestiaryPresetsSelect");
    const target = presets.find((p) => p.name === clean);
    if (sel && target) sel.value = String(target.id);
    toast(`Saved Bestiary preset "${clean}"`, "ok");
  });

  q("#bestiaryPresetApply")?.addEventListener("click", () => {
    const id = q("#bestiaryPresetsSelect")?.value;
    if (!id) {
      toast("Select a custom preset first", "err");
      return;
    }
    const preset = getCustomPresets().find((p) => String(p.id) === String(id));
    if (!preset) return;
    applyConfigToForm(preset.data);
    setDirty(true);
    toast(`Loaded preset "${preset.name}" (click Save to push)`, "info");
  });

  q("#bestiaryPresetDelete")?.addEventListener("click", () => {
    const id = q("#bestiaryPresetsSelect")?.value;
    if (!id) {
      toast("Select a custom preset to delete", "err");
      return;
    }
    const presets = getCustomPresets();
    const target = presets.find((p) => String(p.id) === String(id));
    if (!target) return;
    if (!window.confirm(`Delete Bestiary preset "${target.name}"?`)) return;
    saveCustomPresets(presets.filter((p) => String(p.id) !== String(id)));
    refreshPresetsSelect();
    toast(`Deleted preset "${target.name}"`, "ok");
  });

  q("#bestiarySaveBtn")?.addEventListener("click", saveBestiary);
  q("#bestiaryReloadBtn")?.addEventListener("click", () => {
    const st = ctx && typeof ctx.getState === "function" ? ctx.getState() : null;
    if (st) {
      renderBestiary(st, true);
      toast("Bestiary config reloaded from Hub", "info");
    }
  });
}

export function initBestiary(moduleCtx) {
  ctx = moduleCtx;
  rootEl = document.getElementById("tab-bestiary");
  if (!rootEl) return;
  rootEl.innerHTML = buildMarkup();
  refreshPresetsSelect();
  bindEvents();
}

export function renderBestiary(state, force = false) {
  if (!rootEl || !state) return;
  renderLiveGlance(state.bestiary);
  if (dirty && !force) return;
  const cfg =
    state.bestiary_config ||
    (state.economy_config && state.economy_config.bestiary_config) ||
    FALLBACK_BESTIARY_PRESETS.default;
  applyConfigToForm(cfg);
  if (force) setDirty(false);
}
