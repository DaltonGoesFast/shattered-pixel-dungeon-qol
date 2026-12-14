import {
  api,
  toast,
  escapeHtml,
  escapeAttr,
  SPAWN_SCALE_PRESETS,
} from "./api.js";

const SPAWN_SCALE_PRESETS_STORAGE = "spd_spawn_scale_presets";

const FALLBACK_SPAWN_SCALE_DEFAULT = {
  overall_power: 1,
  early_hp_min: 0.25,
  late_hp_min: 0.15,
  scorpio_hp_min: 0.15,
  early_sewers_dmg_mult: 1,
  late_sewers_dmg_mult: 0.35,
  early_sewers_dmg_floor: 0.05,
  late_sewers_dmg_floor: 0.08,
  prison_plus_dmg_floor: 0.15,
  early_dr_mult: 0.7,
  late_dr_mult: 0.4,
  dr_floor: 0.15,
  min_one_damage_vs_hero: true,
  sewers_one_damage_cap: false,
  eye_gaze_hero_ht_frac: 0.75,
  paralysis_enabled: true,
  paralysis_turns_gap_1: 1,
  paralysis_turns_gap_2: 2,
  paralysis_turns_gap_3: 3,
  paralysis_turns_gap_4: 4,
  xp_sewers: 2,
  xp_prison: 5,
  xp_caves: 8,
  xp_city: 11,
  xp_halls: 12,
};

const FALLBACK_SPAWN_SCALE_CLASSIC = {
  ...FALLBACK_SPAWN_SCALE_DEFAULT,
  late_hp_min: 0.25,
  early_sewers_dmg_mult: 0.25,
  late_sewers_dmg_mult: 0.25,
  late_sewers_dmg_floor: 0.05,
  late_dr_mult: 0.7,
  sewers_one_damage_cap: true,
  paralysis_turns_gap_1: 0,
  paralysis_turns_gap_2: 1,
  paralysis_turns_gap_3: 2,
  paralysis_turns_gap_4: 3,
};

const FALLBACK_SPAWN_SCALE_MEANER = {
  ...FALLBACK_SPAWN_SCALE_DEFAULT,
  overall_power: 1.25,
  early_sewers_dmg_mult: 1.15,
  late_sewers_dmg_mult: 0.5,
  late_hp_min: 0.2,
  late_dr_mult: 0.5,
};

const COMBAT_FIELDS = [
  ["overall_power", "Overall power", 0.25, 3, 0.05, "Multiplies out-of-depth HP/damage/armor scale after other math. 1.0 = normal."],
  ["early_hp_min", "Early HP min (≤15)", 0.05, 1, 0.01, "Floor for HP% on early-native mobs (native depth ≤15) when spawned shallow."],
  ["late_hp_min", "Late HP min (≥16)", 0.05, 1, 0.01, "Floor for HP% on late-native mobs (native ≥16) when spawned shallow."],
  ["scorpio_hp_min", "Scorpio HP min", 0.05, 1, 0.01, "HP floor override for Scorpio only."],
  ["early_sewers_dmg_mult", "Early sewers dmg ×", 0.05, 3, 0.05, "On floors 1–5, multiplies damage for early-native scaled mobs."],
  ["late_sewers_dmg_mult", "Late sewers dmg ×", 0.05, 3, 0.05, "On floors 1–5, multiplies damage for late-native scaled mobs."],
  ["early_sewers_dmg_floor", "Early sewers floor", 0.01, 1, 0.01, "Minimum damage factor for early mobs in sewers."],
  ["late_sewers_dmg_floor", "Late sewers floor", 0.01, 1, 0.01, "Minimum damage factor for late mobs in sewers."],
  ["prison_plus_dmg_floor", "Prison+ dmg floor", 0.01, 1, 0.01, "Minimum damage factor on floors 6+."],
  ["early_dr_mult", "Early DR ×", 0.05, 2, 0.05, "Armor/evasion multiplier for early-native scaled mobs."],
  ["late_dr_mult", "Late DR ×", 0.05, 2, 0.05, "Armor/evasion multiplier for late-native scaled mobs."],
  ["dr_floor", "DR floor", 0.01, 1, 0.01, "Minimum DR/evasion factor for any scaled mob."],
  ["eye_gaze_hero_ht_frac", "Eye gaze HT frac", 0.1, 2, 0.05, "Scaled Evil Eye death-gaze fraction of hero max HP."],
];

const NATIVE_DEPTH_PREVIEW = { bat: 11, brute: 11, monk: 17, golem: 18, scorpio: 23, eye: 21 };
const MOB_DMG_PREVIEW = {
  bat: [5, 18],
  brute: [5, 25],
  monk: [12, 25],
  golem: [25, 30],
  scorpio: [24, 32],
  eye: [30, 50],
};

const PLAY_ALONG_REWARDS_DEFAULT = {
  enabled: true,
  boss_ignore_chat_cap: false,
  boss_goo_pts: 100,
  boss_tengu_pts: 150,
  boss_dm300_pts: 300,
  boss_king_pts: 500,
  boss_yog_pts: 700,
  victory_donor_pts: 50,
  kill_rewards_enabled: true,
  kill_donor_per_exp: 1.0,
};

const CATCHUP_BOSSES = [
  ["goo", "Goo", 6, 7, 13, 2, 2, 2],
  ["tengu", "Tengu", 11, 12, 15, 2, 3, 3],
  ["dm300", "DM-300", 16, 17, 17, 2, 4, 4],
  ["king", "Dwarf King", 21, 22, 19, 3, 5, 5],
];

let ctx = null;
let rootEl = null;
let dirty = false;
let currentDepth = 1;

function getPreset(name) {
  const fromApi = SPAWN_SCALE_PRESETS && SPAWN_SCALE_PRESETS[name];
  if (fromApi && typeof fromApi === "object") {
    return { ...FALLBACK_SPAWN_SCALE_DEFAULT, ...fromApi };
  }
  if (name === "classic") return { ...FALLBACK_SPAWN_SCALE_CLASSIC };
  if (name === "meaner") return { ...FALLBACK_SPAWN_SCALE_MEANER };
  return { ...FALLBACK_SPAWN_SCALE_DEFAULT };
}

function setDirty(flag) {
  dirty = !!flag;
  if (ctx && typeof ctx.markDirty === "function") {
    ctx.markDirty("tuning", dirty);
  }
}

export function isTuningDirty() {
  return dirty;
}

function q(sel) {
  return rootEl ? rootEl.querySelector(sel) : null;
}

function getCustomPresets() {
  try {
    const arr = JSON.parse(localStorage.getItem(SPAWN_SCALE_PRESETS_STORAGE) || "[]");
    return Array.isArray(arr) ? arr : [];
  } catch (_) {
    return [];
  }
}

function saveCustomPresets(arr) {
  try {
    localStorage.setItem(SPAWN_SCALE_PRESETS_STORAGE, JSON.stringify(arr));
  } catch (_) {}
}

function refreshPresetsSelect() {
  const sel = q("#ssPresetsSelect");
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

function collectSpawnScale() {
  const num = (id, def) => {
    const el = q("#" + id);
    const v = parseFloat(el ? el.value : "");
    return Number.isFinite(v) ? v : def;
  };
  const intv = (id, def) => {
    const el = q("#" + id);
    const v = parseInt(el ? el.value : "", 10);
    return Number.isNaN(v) ? def : v;
  };
  const chk = (id, def = false) => {
    const el = q("#" + id);
    return el ? !!el.checked : def;
  };
  return {
    overall_power: num("ss_overall_power", 1),
    early_hp_min: num("ss_early_hp_min", 0.25),
    late_hp_min: num("ss_late_hp_min", 0.15),
    scorpio_hp_min: num("ss_scorpio_hp_min", 0.15),
    early_sewers_dmg_mult: num("ss_early_sewers_dmg_mult", 1),
    late_sewers_dmg_mult: num("ss_late_sewers_dmg_mult", 0.35),
    early_sewers_dmg_floor: num("ss_early_sewers_dmg_floor", 0.05),
    late_sewers_dmg_floor: num("ss_late_sewers_dmg_floor", 0.08),
    prison_plus_dmg_floor: num("ss_prison_plus_dmg_floor", 0.15),
    early_dr_mult: num("ss_early_dr_mult", 0.7),
    late_dr_mult: num("ss_late_dr_mult", 0.4),
    dr_floor: num("ss_dr_floor", 0.15),
    min_one_damage_vs_hero: chk("ss_min_one_damage_vs_hero", true),
    sewers_one_damage_cap: chk("ss_sewers_one_damage_cap", false),
    eye_gaze_hero_ht_frac: num("ss_eye_gaze_hero_ht_frac", 0.75),
    paralysis_enabled: chk("ss_paralysis_enabled", true),
    paralysis_turns_gap_1: intv("ss_paralysis_turns_gap_1", 1),
    paralysis_turns_gap_2: intv("ss_paralysis_turns_gap_2", 2),
    paralysis_turns_gap_3: intv("ss_paralysis_turns_gap_3", 3),
    paralysis_turns_gap_4: intv("ss_paralysis_turns_gap_4", 4),
    xp_sewers: intv("ss_xp_sewers", 2),
    xp_prison: intv("ss_xp_prison", 5),
    xp_caves: intv("ss_xp_caves", 8),
    xp_city: intv("ss_xp_city", 11),
    xp_halls: intv("ss_xp_halls", 12),
  };
}

function applySpawnScaleToForm(ss) {
  const d = { ...FALLBACK_SPAWN_SCALE_DEFAULT, ...(ss || {}) };
  const setV = (id, v) => {
    const el = q("#" + id);
    if (el) el.value = v == null ? "" : String(v);
  };
  const setC = (id, v) => {
    const el = q("#" + id);
    if (el) el.checked = !!v;
  };
  COMBAT_FIELDS.forEach(([key]) => setV("ss_" + key, d[key]));
  setC("ss_min_one_damage_vs_hero", d.min_one_damage_vs_hero);
  setC("ss_sewers_one_damage_cap", d.sewers_one_damage_cap);
  setC("ss_paralysis_enabled", d.paralysis_enabled);
  setV("ss_paralysis_turns_gap_1", d.paralysis_turns_gap_1);
  setV("ss_paralysis_turns_gap_2", d.paralysis_turns_gap_2);
  setV("ss_paralysis_turns_gap_3", d.paralysis_turns_gap_3);
  setV("ss_paralysis_turns_gap_4", d.paralysis_turns_gap_4);
  setV("ss_xp_sewers", d.xp_sewers);
  setV("ss_xp_prison", d.xp_prison);
  setV("ss_xp_caves", d.xp_caves);
  setV("ss_xp_city", d.xp_city);
  setV("ss_xp_halls", d.xp_halls);
  updateSpawnScalePreview();
}

function previewParalysisTurns(ss, nativeDepth, depth) {
  if (!ss.paralysis_enabled) return 0;
  const natR = Math.floor((nativeDepth - 1) / 5);
  const curR = Math.floor((depth - 1) / 5);
  const gap = natR - curR;
  if (gap < 1) return 0;
  const table = [
    0,
    ss.paralysis_turns_gap_1,
    ss.paralysis_turns_gap_2,
    ss.paralysis_turns_gap_3,
    ss.paralysis_turns_gap_4,
  ];
  return table[Math.min(4, gap)] || 0;
}

function previewXp(ss, depth) {
  const r = Math.floor((depth - 1) / 5);
  const table = [ss.xp_sewers, ss.xp_prison, ss.xp_caves, ss.xp_city, ss.xp_halls];
  return table[Math.max(0, Math.min(4, r))];
}

function updateSpawnScalePreview() {
  const el = q("#ssPreview");
  if (!el) return;
  const ss = collectSpawnScale();
  const depth = Math.max(1, Math.min(26, parseInt(currentDepth, 10) || 1));
  const rows = [];
  ["bat", "brute", "monk", "golem", "scorpio", "eye"].forEach((m) => {
    const native = NATIVE_DEPTH_PREVIEW[m];
    if (depth >= native) {
      rows.push(`<tr><td>${m}</td><td colspan="4" class="muted">native (no scale)</td></tr>`);
      return;
    }
    const early = native <= 15;
    const hpMin =
      m === "scorpio" ? ss.scorpio_hp_min : early ? ss.early_hp_min : ss.late_hp_min;
    let scale = Math.max(hpMin, depth / native) * ss.overall_power;
    scale = Math.max(0.01, scale);
    let dmg;
    if (depth <= 5) {
      const mult = early ? ss.early_sewers_dmg_mult : ss.late_sewers_dmg_mult;
      const floor = early ? ss.early_sewers_dmg_floor : ss.late_sewers_dmg_floor;
      dmg = Math.max(floor, scale * mult);
    } else {
      dmg = Math.max(ss.prison_plus_dmg_floor, scale);
    }
    const dr = Math.max(
      ss.dr_floor,
      scale * (early ? ss.early_dr_mult : ss.late_dr_mult)
    );
    const range = MOB_DMG_PREVIEW[m];
    const lo = Math.max(0, Math.round(range[0] * dmg));
    const hi = Math.max(0, Math.round(range[1] * dmg));
    let note = "";
    if (ss.sewers_one_damage_cap && depth <= 5) note = " cap1";
    else if (ss.min_one_damage_vs_hero) note = " min1";
    const para = previewParalysisTurns(ss, native, depth);
    const gazeNote =
      m === "eye" ? ` (gaze ${Math.round(ss.eye_gaze_hero_ht_frac * 100)}% HT)` : "";
    rows.push(
      `<tr>` +
        `<td><strong>${m}</strong> <span class="muted">D${native}</span></td>` +
        `<td>${Math.round(scale * 100)}%</td>` +
        `<td>×${dmg.toFixed(2)} ~${lo}-${hi}${note}${gazeNote}</td>` +
        `<td>×${dr.toFixed(2)}</td>` +
        `<td>${para}t</td>` +
        `</tr>`
    );
  });
  el.innerHTML =
    `<table class="data-table ss-preview-table">` +
    `<thead><tr><th>D${depth} Mob</th><th>HP</th><th>Damage</th><th>DR</th><th>Para</th></tr></thead>` +
    `<tbody>${rows.join("")}</tbody></table>` +
    `<div class="muted" style="margin-top:6px;">Chat-spawn kill XP at D${depth}: <strong>${previewXp(ss, depth)}</strong></div>`;
}

function collectPlayAlongRewards() {
  const num = (id, def) => {
    const el = q("#" + id);
    const v = parseInt(el ? el.value : "", 10);
    return Number.isNaN(v) ? def : Math.max(0, v);
  };
  const flt = (id, def) => {
    const el = q("#" + id);
    const v = parseFloat(el ? el.value : "");
    return Number.isFinite(v) ? Math.max(0, v) : def;
  };
  const chk = (id, def) => {
    const el = q("#" + id);
    return el ? !!el.checked : def;
  };
  return {
    enabled: chk("pa_rewards_enabled", true),
    boss_ignore_chat_cap: chk("pa_boss_ignore_cap", false),
    boss_goo_pts: num("pa_boss_goo_pts", 100),
    boss_tengu_pts: num("pa_boss_tengu_pts", 150),
    boss_dm300_pts: num("pa_boss_dm300_pts", 300),
    boss_king_pts: num("pa_boss_king_pts", 500),
    boss_yog_pts: num("pa_boss_yog_pts", 700),
    victory_donor_pts: num("pa_victory_donor_pts", 50),
    kill_rewards_enabled: chk("pa_kill_rewards_enabled", true),
    kill_donor_per_exp: flt("pa_kill_donor_per_exp", 1.0),
  };
}

function applyPlayAlongRewardsToForm(pa) {
  const d = { ...PLAY_ALONG_REWARDS_DEFAULT, ...(pa || {}) };
  const setV = (id, v) => {
    const el = q("#" + id);
    if (el) el.value = v == null ? "" : String(v);
  };
  const setC = (id, v) => {
    const el = q("#" + id);
    if (el) el.checked = !!v;
  };
  setC("pa_rewards_enabled", d.enabled !== false);
  setC("pa_boss_ignore_cap", !!d.boss_ignore_chat_cap);
  setV("pa_boss_goo_pts", d.boss_goo_pts);
  setV("pa_boss_tengu_pts", d.boss_tengu_pts);
  setV("pa_boss_dm300_pts", d.boss_dm300_pts);
  setV("pa_boss_king_pts", d.boss_king_pts);
  setV("pa_boss_yog_pts", d.boss_yog_pts);
  setV("pa_victory_donor_pts", d.victory_donor_pts);
  setC("pa_kill_rewards_enabled", d.kill_rewards_enabled !== false);
  setV("pa_kill_donor_per_exp", d.kill_donor_per_exp);
}

function collectCatchup() {
  const num = (id, def) => {
    const el = q("#" + id);
    const v = parseInt(el ? el.value : "", 10);
    return Number.isNaN(v) ? def : v;
  };
  const chk = (id, def) => {
    const el = q("#" + id);
    return el ? !!el.checked : def;
  };
  const out = {
    enabled: chk("cu_enabled", true),
    exp_rewards_after_first_floor: chk("cu_exp_after", true),
    once_per_session: chk("cu_once", true),
    allow_artifacts: chk("cu_artifacts", false),
    all_regions_bonus_items: (q("#cu_all_bonus")?.value || "").trim(),
  };
  CATCHUP_BOSSES.forEach(([id, _label, floor, level, str, sou, wpn, arm]) => {
    out[id] = {
      spawn_floor: num(`cu_${id}_floor`, floor),
      level: num(`cu_${id}_level`, level),
      str: num(`cu_${id}_str`, str),
      sou: num(`cu_${id}_sou`, sou),
      weapon_tier: num(`cu_${id}_wpn`, wpn),
      armor_tier: num(`cu_${id}_arm`, arm),
      bonus_items: (q(`#cu_${id}_bonus`)?.value || "").trim(),
    };
  });
  return out;
}

function applyCatchupToForm(cu) {
  const d = cu || {};
  const setV = (id, v) => {
    const el = q("#" + id);
    if (el) el.value = v == null ? "" : String(v);
  };
  const setC = (id, v) => {
    const el = q("#" + id);
    if (el) el.checked = !!v;
  };
  setC("cu_enabled", d.enabled !== false);
  setC("cu_exp_after", d.exp_rewards_after_first_floor !== false);
  setC("cu_once", d.once_per_session !== false);
  setC("cu_artifacts", !!d.allow_artifacts);
  setV("cu_all_bonus", d.all_regions_bonus_items || "");
  CATCHUP_BOSSES.forEach(([id, _label, floor, level, str, sou, wpn, arm]) => {
    const row = d[id] || {};
    setV(`cu_${id}_floor`, row.spawn_floor ?? floor);
    setV(`cu_${id}_level`, row.level ?? level);
    setV(`cu_${id}_str`, row.str ?? str);
    setV(`cu_${id}_sou`, row.sou ?? sou);
    setV(`cu_${id}_wpn`, row.weapon_tier ?? wpn);
    setV(`cu_${id}_arm`, row.armor_tier ?? arm);
    setV(`cu_${id}_bonus`, row.bonus_items || "");
  });
}

async function refreshLinkedClients() {
  const countEl = q("#paLinkedCount");
  const listEl = q("#paLinkedList");
  if (!listEl) return;
  listEl.innerHTML = '<span class="muted">Loading…</span>';
  try {
    const data = await api("/api/admin/play-along/linked");
    const clients = Array.isArray(data.clients) ? data.clients : [];
    if (countEl) countEl.textContent = String(clients.length);
    if (!clients.length) {
      listEl.innerHTML = '<span class="muted">No linked Play Along clients.</span>';
      return;
    }
    listEl.innerHTML = clients
      .map((c) => {
        if (typeof c === "string") {
          return `<div class="list-item">${escapeHtml(c)}</div>`;
        }
        const name = c.username || c.name || c.client_id || "Unknown";
        const meta = [];
        if (c.platform) meta.push(c.platform);
        if (c.depth != null) meta.push(`D${c.depth}`);
        if (c.hero_class) meta.push(c.hero_class);
        if (c.alive === false) meta.push("dead");
        return `<div class="list-item"><strong>${escapeHtml(name)}</strong>${
          meta.length ? ` <span class="muted">(${escapeHtml(meta.join(" · "))})</span>` : ""
        }</div>`;
      })
      .join("");
  } catch (e) {
    listEl.innerHTML = `<span class="muted">Failed to load: ${escapeHtml(e.message)}</span>`;
  }
}

async function validateCatchupBonusItems() {
  const statusEl = q("#cuValidateStatus");
  if (statusEl) statusEl.textContent = "Checking…";
  const cu = collectCatchup();
  const payload = {
    all_regions_bonus_items: cu.all_regions_bonus_items,
    allow_artifacts: cu.allow_artifacts,
    regions: {
      goo: cu.goo,
      tengu: cu.tengu,
      dm300: cu.dm300,
      king: cu.king,
    },
  };
  try {
    const res = await api("/api/admin/play-along/catchup/validate", {
      method: "POST",
      body: JSON.stringify(payload),
    });
    const errors = Array.isArray(res.errors) ? res.errors : [];
    const unknown = Array.isArray(res.unknown) ? res.unknown : [];
    const capped = Array.isArray(res.capped) ? res.capped : [];
    if (res.ok === false || errors.length > 0 || unknown.length > 0) {
      const msg =
        errors.length > 0
          ? `Errors: ${errors.join("; ")}`
          : `Unknown items: ${unknown.join(", ")}`;
      if (statusEl) {
        statusEl.textContent = msg;
        statusEl.style.color = "var(--danger)";
      }
      toast(msg, "err");
      return;
    }
    const parts = [];
    if (res.parsed_count != null) {
      parts.push(`Valid (${res.parsed_count} item token${res.parsed_count === 1 ? "" : "s"})`);
    } else {
      parts.push("Bonus item names look valid.");
    }
    if (capped.length) parts.push(`Capped at +5 / x20: ${capped.join(", ")}`);
    const msg = parts.join(" · ");
    if (statusEl) {
      statusEl.textContent = msg;
      statusEl.style.color = "var(--ok)";
    }
    toast(msg, "ok");
  } catch (e) {
    if (statusEl) {
      statusEl.textContent = e.message;
      statusEl.style.color = "var(--danger)";
    }
    toast("Validation failed: " + e.message, "err");
  }
}

export async function saveTuning() {
  const payload = {
    spawn_scale: collectSpawnScale(),
    play_along_rewards: collectPlayAlongRewards(),
    play_along_catchup: collectCatchup(),
  };
  try {
    await api("/api/admin/economy", {
      method: "PUT",
      body: JSON.stringify(payload),
    });
    setDirty(false);
    const st = ctx && typeof ctx.getState === "function" ? ctx.getState() : null;
    const gameConnected = !!(st && st.connections && st.connections.game_connected);
    const pushEl = q("#ssPushStatus");
    if (pushEl) {
      pushEl.textContent = gameConnected
        ? "Saved and pushed to connected game."
        : "Saved (will apply when game connects).";
    }
    toast("Saved Spawn Scaling & Play Along config", "ok");
    if (ctx && typeof ctx.refreshAll === "function") {
      await ctx.refreshAll();
    }
    return true;
  } catch (e) {
    toast("Save tuning failed: " + e.message, "err");
    return false;
  }
}

function buildMarkup() {
  const combatInputsHtml = COMBAT_FIELDS.map(
    ([key, label, min, max, step, tip]) => `
      <div class="ss-field">
        <label for="ss_${key}" title="${escapeAttr(tip)}">${escapeHtml(label)}</label>
        <input type="number" id="ss_${key}" min="${min}" max="${max}" step="${step}" title="${escapeAttr(tip)}" />
      </div>`
  ).join("");

  const catchupRowsHtml = CATCHUP_BOSSES.map(
    ([id, label]) => `
      <div class="kpi-box" style="margin-bottom:10px;">
        <div style="font-weight:700;margin-bottom:6px;color:var(--accent);">${escapeHtml(label)}</div>
        <div class="form-grid" style="grid-template-columns:repeat(auto-fill,minmax(105px,1fr));">
          <label>Spawn Floor <input type="number" id="cu_${id}_floor" min="2" max="24" /></label>
          <label>Hero Level <input type="number" id="cu_${id}_level" min="1" max="30" /></label>
          <label>STR <input type="number" id="cu_${id}_str" min="10" max="20" /></label>
          <label>SoU <input type="number" id="cu_${id}_sou" min="0" max="20" /></label>
          <label>Wpn Tier <input type="number" id="cu_${id}_wpn" min="1" max="5" /></label>
          <label>Arm Tier <input type="number" id="cu_${id}_arm" min="1" max="5" /></label>
        </div>
        <label class="block-label" style="margin-top:8px;">Bonus items (comma-separated, e.g. <code>dartx20, wandoflightning+1</code>)
          <input type="text" id="cu_${id}_bonus" placeholder="dartx20" style="width:100%;" />
        </label>
      </div>`
  ).join("");

  return `
    <div class="card">
      <div class="toolbar" style="justify-content:space-between;margin-top:0;">
        <div>
          <h2 style="margin-bottom:4px;">Spawn Scaling</h2>
          <div class="muted">Live combat, paralysis, and XP knobs for out-of-depth chat spawns. Pushes live to the game on Save.</div>
        </div>
        <button type="button" class="btn btn-primary" id="tuningSaveBtn">Save Tuning &amp; Play Along</button>
      </div>

      <div class="ss-toolbar toolbar">
        <button type="button" class="btn btn-sm btn-secondary" id="ssClassicBtn" title="Pre-live-scaling feel: sewers 1-dmg cap, milder paralysis gaps (0/1/2/3).">Classic</button>
        <button type="button" class="btn btn-sm btn-secondary" id="ssDefaultBtn" title="Recommended stream balance: no 1-dmg cap, gap paralysis 1/2/3/4.">Default</button>
        <button type="button" class="btn btn-sm btn-secondary" id="ssMeanerBtn" title="Tougher summons than Default (higher overall power, late HP, and damage).">Meaner</button>
        <select id="ssPresetsSelect" title="Saved custom scaling presets (localStorage)"></select>
        <button type="button" class="btn btn-sm btn-secondary" id="ssPresetSaveBtn">Save as…</button>
        <button type="button" class="btn btn-sm btn-secondary" id="ssPresetApplyBtn">Apply</button>
        <button type="button" class="btn btn-sm btn-danger" id="ssPresetDeleteBtn">Delete</button>
      </div>
      <div id="ssPushStatus" class="muted" style="margin-bottom:10px;">—</div>

      <h3>Combat</h3>
      <div class="ss-grid">${combatInputsHtml}</div>
      <div class="ss-inline" style="margin-top:10px;">
        <label class="checkbox-label" title="Chat-spawn hits on hero never round to 0 (at least 1 dmg).">
          <input type="checkbox" id="ss_min_one_damage_vs_hero" /> Min 1 dmg vs hero
        </label>
        <label class="checkbox-label" title="In sewers, cap scaled chat-spawn hits on hero at 1 damage (Classic).">
          <input type="checkbox" id="ss_sewers_one_damage_cap" /> Sewers 1-dmg cap
        </label>
      </div>

      <h3>Paralysis (chapter gap)</h3>
      <div class="ss-inline">
        <label class="checkbox-label">
          <input type="checkbox" id="ss_paralysis_enabled" /> Enabled
        </label>
        <label>1 ch <input type="number" id="ss_paralysis_turns_gap_1" min="0" max="6" /></label>
        <label>2 ch <input type="number" id="ss_paralysis_turns_gap_2" min="0" max="6" /></label>
        <label>3 ch <input type="number" id="ss_paralysis_turns_gap_3" min="0" max="6" /></label>
        <label>4 ch <input type="number" id="ss_paralysis_turns_gap_4" min="0" max="6" /></label>
      </div>

      <h3>Chat-Spawn XP (by hero chapter)</h3>
      <div class="ss-inline">
        <label>Sewers <input type="number" id="ss_xp_sewers" min="0" max="30" /></label>
        <label>Prison <input type="number" id="ss_xp_prison" min="0" max="30" /></label>
        <label>Caves <input type="number" id="ss_xp_caves" min="0" max="30" /></label>
        <label>City <input type="number" id="ss_xp_city" min="0" max="30" /></label>
        <label>Halls <input type="number" id="ss_xp_halls" min="0" max="30" /></label>
      </div>

      <h3>Live Depth Preview</h3>
      <div id="ssPreview" class="kpi-box">—</div>
    </div>

    <div class="grid-2">
      <div class="card">
        <h2>Play Along Rewards</h2>
        <div class="muted" style="margin-bottom:10px;">
          Stream points awarded once per hosted Play Along run to linked game clients (<code>!link &lt;code&gt;</code>) when they slay bosses or win.
        </div>
        <div class="toolbar">
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="pa_rewards_enabled" /> Milestone rewards enabled
          </label>
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="pa_boss_ignore_cap" /> Boss rewards bypass chat cap
          </label>
        </div>
        <div class="form-grid" style="margin-top:8px;">
          <label>Goo (D5) chat pts <input type="number" id="pa_boss_goo_pts" min="0" max="10000" /></label>
          <label>Tengu (D10) chat pts <input type="number" id="pa_boss_tengu_pts" min="0" max="10000" /></label>
          <label>DM-300 (D15) chat pts <input type="number" id="pa_boss_dm300_pts" min="0" max="10000" /></label>
          <label>Dwarf King (D20) chat pts <input type="number" id="pa_boss_king_pts" min="0" max="10000" /></label>
          <label>Yog-Dzewa (D25) chat pts <input type="number" id="pa_boss_yog_pts" min="0" max="10000" /></label>
          <label>Victory (Amulet) donor pts <input type="number" id="pa_victory_donor_pts" min="0" max="10000" /></label>
        </div>
        <hr />
        <div class="toolbar">
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="pa_kill_rewards_enabled" /> Kill EXP → donor pts
          </label>
          <label style="flex-direction:row;align-items:center;gap:6px;">
            Donor pts / EXP <input type="number" id="pa_kill_donor_per_exp" min="0" max="100" step="0.1" style="width:82px;" />
          </label>
        </div>
        <div class="muted" style="margin-bottom:10px;">
          Kill EXP banks per floor and pays donor pts on depth change or victory. Pending EXP is lost on death/disconnect.
        </div>
        <hr />
        <div class="toolbar" style="justify-content:space-between;">
          <strong>Linked Game Clients (<span id="paLinkedCount">0</span>)</strong>
          <button type="button" class="btn btn-sm btn-secondary" id="paLinkedRefreshBtn">Refresh</button>
        </div>
        <div id="paLinkedList" class="list-box" style="max-height:200px;overflow-y:auto;">—</div>
      </div>

      <div class="card">
        <h2>Play Along Catch-up</h2>
        <div class="muted" style="margin-bottom:10px;">
          When the host kills a region boss, new racers spawn on that boss row's floor with the configured kit. Caps: <code>+5</code> and <code>x20</code>.
        </div>
        <div class="toolbar">
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="cu_enabled" /> Enabled
          </label>
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="cu_exp_after" /> EXP rewards after first floor
          </label>
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="cu_once" /> Once per session
          </label>
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="cu_artifacts" /> Allow artifacts
          </label>
        </div>
        <label class="block-label">All-regions bonus items
          <input type="text" id="cu_all_bonus" placeholder="potionofstrengthx2, wandoflightning+1" style="width:100%;" />
        </label>
        <div id="cuRows" style="margin-top:10px;">${catchupRowsHtml}</div>
        <div class="actions-row">
          <button type="button" class="btn btn-secondary" id="cuValidateBtn">Validate bonus items</button>
          <button type="button" class="btn btn-primary" id="cuSaveBtn">Save Tuning &amp; Play Along</button>
          <span id="cuValidateStatus" class="muted">—</span>
        </div>
      </div>
    </div>
  `;
}

function bindEvents() {
  if (!rootEl) return;

  const markChanged = (ev) => {
    const id = ev.target && ev.target.id;
    if (id === "ssPresetsSelect") return;
    setDirty(true);
    if (id && id.startsWith("ss_")) {
      updateSpawnScalePreview();
    }
  };
  rootEl.addEventListener("input", markChanged);
  rootEl.addEventListener("change", markChanged);

  q("#ssClassicBtn")?.addEventListener("click", () => {
    applySpawnScaleToForm(getPreset("classic"));
    setDirty(true);
    toast("Loaded Classic spawn scaling preset (click Save to apply)", "info");
  });
  q("#ssDefaultBtn")?.addEventListener("click", () => {
    applySpawnScaleToForm(getPreset("default"));
    setDirty(true);
    toast("Loaded Default spawn scaling preset (click Save to apply)", "info");
  });
  q("#ssMeanerBtn")?.addEventListener("click", () => {
    applySpawnScaleToForm(getPreset("meaner"));
    setDirty(true);
    toast("Loaded Meaner spawn scaling preset (click Save to apply)", "info");
  });

  q("#ssPresetSaveBtn")?.addEventListener("click", () => {
    const name = window.prompt("Save current Spawn Scaling sliders as preset name:");
    if (!name || !name.trim()) return;
    const clean = name.trim();
    const presets = getCustomPresets();
    const existing = presets.find((p) => p.name.toLowerCase() === clean.toLowerCase());
    const data = collectSpawnScale();
    if (existing) {
      existing.name = clean;
      existing.data = data;
    } else {
      presets.push({ id: String(Date.now()), name: clean, data });
    }
    saveCustomPresets(presets);
    refreshPresetsSelect();
    const sel = q("#ssPresetsSelect");
    const target = presets.find((p) => p.name === clean);
    if (sel && target) sel.value = String(target.id);
    toast(`Saved preset "${clean}"`, "ok");
  });

  q("#ssPresetApplyBtn")?.addEventListener("click", () => {
    const id = q("#ssPresetsSelect")?.value;
    if (!id) {
      toast("Select a custom preset first", "err");
      return;
    }
    const preset = getCustomPresets().find((p) => String(p.id) === String(id));
    if (!preset) return;
    applySpawnScaleToForm(preset.data);
    setDirty(true);
    toast(`Loaded preset "${preset.name}" (click Save to apply)`, "info");
  });

  q("#ssPresetDeleteBtn")?.addEventListener("click", () => {
    const id = q("#ssPresetsSelect")?.value;
    if (!id) {
      toast("Select a custom preset to delete", "err");
      return;
    }
    const presets = getCustomPresets();
    const target = presets.find((p) => String(p.id) === String(id));
    if (!target) return;
    if (!window.confirm(`Delete scaling preset "${target.name}"?`)) return;
    saveCustomPresets(presets.filter((p) => String(p.id) !== String(id)));
    refreshPresetsSelect();
    toast(`Deleted preset "${target.name}"`, "ok");
  });

  q("#paLinkedRefreshBtn")?.addEventListener("click", refreshLinkedClients);
  q("#cuValidateBtn")?.addEventListener("click", validateCatchupBonusItems);
  q("#tuningSaveBtn")?.addEventListener("click", saveTuning);
  q("#cuSaveBtn")?.addEventListener("click", saveTuning);
}

export function initTuning(moduleCtx) {
  ctx = moduleCtx;
  rootEl = document.getElementById("tab-tuning");
  if (!rootEl) return;
  rootEl.innerHTML = buildMarkup();
  refreshPresetsSelect();
  bindEvents();
  refreshLinkedClients();
}

export function renderTuning(state, force = false) {
  if (!rootEl || !state) return;
  const previewDepth =
    state.spawn_cost_preview && state.spawn_cost_preview.depth != null
      ? state.spawn_cost_preview.depth
      : state.game_snapshot && state.game_snapshot.depth != null
      ? state.game_snapshot.depth
      : 1;
  currentDepth = Math.max(1, parseInt(previewDepth, 10) || 1);

  if (dirty && !force) {
    updateSpawnScalePreview();
    return;
  }

  const econ = state.economy_config || {};
  applySpawnScaleToForm(econ.spawn_scale);
  applyPlayAlongRewardsToForm(econ.play_along_rewards);
  applyCatchupToForm(econ.play_along_catchup);
  if (force) setDirty(false);
}
