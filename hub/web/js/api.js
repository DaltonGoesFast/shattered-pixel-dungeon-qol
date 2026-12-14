/* Shared API client, DOM utilities, formatting helpers, and canonical v1/v2 constants. */

export function $(id) {
  return document.getElementById(id);
}

export function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function escapeAttr(str) {
  return escapeHtml(str).replace(/`/g, "&#96;");
}

export function formatDuration(sec) {
  const total = Math.max(0, Math.floor(Number(sec) || 0));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) return `${h}h ${m}m`;
  if (m > 0) return `${m}m ${s}s`;
  return `${s}s`;
}

export function formatCountdown(sec) {
  const total = Math.max(0, Math.floor(Number(sec) || 0));
  if (total <= 0) return "0:00";
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const pad = (n) => (n < 10 ? "0" + n : String(n));
  if (h > 0) return `${h}:${pad(m)}:${pad(s)}`;
  return `${m}:${pad(s)}`;
}

export function formatTs(sec) {
  if (!sec) return "—";
  try {
    const num = Number(sec);
    if (!Number.isFinite(num) || num <= 0) return "—";
    const ms = num > 1e12 ? num : num * 1000;
    return new Date(ms).toLocaleString(undefined, {
      dateStyle: "short",
      timeStyle: "short",
    });
  } catch (_e) {
    return String(sec);
  }
}

export async function api(path, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (opts.body !== undefined && !(opts.body instanceof FormData) && !headers["Content-Type"]) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(path, { ...opts, headers });
  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch (_e) {
      data = { raw: text };
    }
  }
  if (!res.ok) {
    const msg =
      (data && (data.error || data.detail || data.message)) ||
      (typeof text === "string" && text.trim() && text.length < 240 ? text.trim() : "") ||
      `HTTP ${res.status}`;
    throw new Error(msg);
  }
  return data ?? {};
}

export function toast(msg, kind = "info") {
  const el = $("toast");
  if (!el) return;
  el.textContent = String(msg ?? "");
  el.className = `toast toast-${kind || "info"}`;
  clearTimeout(el._toastTimer);
  el._toastTimer = setTimeout(() => {
    el.classList.add("hidden");
  }, kind === "err" ? 4200 : 2800);
}

/* Canonical 24 monsters in dungeon order */
export const MONSTERS = [
  "rat", "albino", "snake", "gnoll", "crab", "slime", "swarm", "thief",
  "skeleton", "bat", "brute", "shaman", "spinner", "dm100", "guard",
  "necromancer", "ghoul", "elemental", "warlock", "monk", "golem",
  "succubus", "eye", "scorpio",
];

/* Native first depth per monster (mirrors hub/app/services/economy.py NATIVE_DEPTH) */
export const NATIVE_DEPTH = {
  rat: 1,
  albino: 1,
  snake: 1,
  gnoll: 2,
  crab: 3,
  slime: 4,
  swarm: 3,
  thief: 4,
  skeleton: 6,
  dm100: 7,
  guard: 7,
  necromancer: 8,
  bat: 11,
  brute: 11,
  shaman: 11,
  spinner: 12,
  ghoul: 14,
  elemental: 16,
  warlock: 16,
  monk: 17,
  golem: 18,
  succubus: 19,
  eye: 21,
  scorpio: 23,
};

/* Canonical chat spend commands: [command_allowed_roles key, !chat label] */
export const SPEND_COMMANDS = [
  ["spawn", "spawn"],
  ["champion", "champion"],
  ["gold", "gold"],
  ["curse", "curse"],
  ["gas", "gas"],
  ["scroll", "scroll"],
  ["ring_of_wealth", "row"],
  ["trap", "trap"],
  ["bomb", "bomb"],
  ["transmute", "transmute"],
  ["bee", "bee"],
  ["ward", "ward"],
  ["buff", "buff"],
  ["debuff", "debuff"],
  ["wand", "wand"],
  ["heal", "heal"],
  ["cleanse", "cleanse"],
  ["dew", "dew"],
  ["plant", "plant"],
  ["corrupt_ally", "corruptally"],
  ["hex", "hex"],
  ["degrade", "degrade"],
  ["sabotage", "sabotage"],
];

/* 22 command cost keys in canonical v1 order */
export const COMMAND_COSTS = [
  { key: "cost_per_gold", label: "Gold (per 1)", cmd: "gold", def: 5 },
  { key: "cost_per_curse", label: "Curse", cmd: "curse", def: 100 },
  { key: "cost_per_gas", label: "Gas", cmd: "gas", def: 75 },
  { key: "cost_per_scroll", label: "Random scroll", cmd: "scroll", def: 100 },
  { key: "cost_per_ring_of_wealth", label: "Ring of Wealth (!row)", cmd: "ring_of_wealth", def: 100 },
  { key: "cost_per_trap", label: "Trap", cmd: "trap", def: 50 },
  { key: "cost_per_bomb", label: "Bomb", cmd: "bomb", def: 75 },
  { key: "cost_per_transmute", label: "Transmute", cmd: "transmute", def: 150 },
  { key: "cost_per_ally_bee", label: "Bee (!bee)", cmd: "bee", def: 40 },
  { key: "cost_per_ward", label: "Ward", cmd: "ward", def: 9 },
  { key: "cost_per_buff", label: "Random buff", cmd: "buff", def: 40 },
  { key: "cost_per_debuff", label: "Random debuff", cmd: "debuff", def: 40 },
  { key: "cost_per_wand", label: "Cursed wand (!wand)", cmd: "wand", def: 75 },
  { key: "default_monster_cost", label: "Default monster", cmd: null, def: 100 },
  { key: "cost_per_heal", label: "Heal", cmd: "heal", def: 25 },
  { key: "cost_per_cleanse", label: "Cleanse", cmd: "cleanse", def: 25 },
  { key: "cost_per_dew", label: "Dew", cmd: "dew", def: 5 },
  { key: "cost_per_plant", label: "Plant", cmd: "plant", def: 30 },
  { key: "cost_per_corrupt_ally", label: "Corrupt ally", cmd: "corrupt_ally", def: 40 },
  { key: "cost_per_hex", label: "Hex", cmd: "hex", def: 75 },
  { key: "cost_per_degrade", label: "Degrade", cmd: "degrade", def: 75 },
  { key: "cost_per_sabotage", label: "Sabotage", cmd: "sabotage", def: 75 },
];

/* Spawn Scaling built-in presets (exact v1 values) */
const _SPAWN_SCALE_DEFAULT = {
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

export const SPAWN_SCALE_PRESETS = {
  classic: {
    overall_power: 1,
    early_hp_min: 0.25,
    late_hp_min: 0.25,
    scorpio_hp_min: 0.15,
    early_sewers_dmg_mult: 0.25,
    late_sewers_dmg_mult: 0.25,
    early_sewers_dmg_floor: 0.05,
    late_sewers_dmg_floor: 0.05,
    prison_plus_dmg_floor: 0.15,
    early_dr_mult: 0.7,
    late_dr_mult: 0.7,
    dr_floor: 0.15,
    min_one_damage_vs_hero: true,
    sewers_one_damage_cap: true,
    eye_gaze_hero_ht_frac: 0.75,
    paralysis_enabled: true,
    paralysis_turns_gap_1: 0,
    paralysis_turns_gap_2: 1,
    paralysis_turns_gap_3: 2,
    paralysis_turns_gap_4: 3,
    xp_sewers: 2,
    xp_prison: 5,
    xp_caves: 8,
    xp_city: 11,
    xp_halls: 12,
  },
  default: { ..._SPAWN_SCALE_DEFAULT },
  meaner: {
    ..._SPAWN_SCALE_DEFAULT,
    overall_power: 1.25,
    early_sewers_dmg_mult: 1.15,
    late_sewers_dmg_mult: 0.5,
    late_hp_min: 0.2,
    late_dr_mult: 0.5,
  },
};

/* Bestiary built-in presets (exact v1 values) */
export const BESTIARY_PRESETS = {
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
      sidecar_chance_by_level: { "1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1 },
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
      sidecar_chance_by_level: { "1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1 },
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
      sidecar_chance_by_level: { "1": 0.8, "2": 0.88, "3": 0.94, "4": 0.98, "5": 1 },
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

export const SPAWN_SCALE_STORAGE_KEY = "spd_spawn_scale_presets";
export const BESTIARY_STORAGE_KEY = "spd_bestiary_presets";

export function loadLocalPresets(storageKey) {
  try {
    const raw = JSON.parse(localStorage.getItem(storageKey) || "[]");
    return Array.isArray(raw) ? raw : [];
  } catch (_e) {
    return [];
  }
}

export function saveLocalPresets(storageKey, list) {
  try {
    localStorage.setItem(storageKey, JSON.stringify(list || []));
  } catch (_e) {
    // ignore storage errors
  }
}

export function formatPromoKeyLabel(key) {
  return String(key || "")
    .replace(/^cost_per_monster\./, "spawn ")
    .replace(/^cost_per_/, "")
    .replace(/_/g, " ");
}
