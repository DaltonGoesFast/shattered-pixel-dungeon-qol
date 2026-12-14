/* Tab 2 — Economy & Costs: Economy v1.1 settings, Death Cost Inflation, Command Enables, Command & Monster Costs w/ Free Promos. */
import {
  api,
  toast,
  $,
  escapeHtml,
  escapeAttr,
  formatCountdown,
  MONSTERS,
  NATIVE_DEPTH,
  SPEND_COMMANDS,
  COMMAND_COSTS,
} from "./api.js";

let _ctx = null;
let _dirty = false;
let _freeUntilMap = {};
let _liveDepth = null;

function setDirty(flag) {
  _dirty = !!flag;
  _ctx?.markDirty("economy", _dirty);
}

export function isEconomyDirty() {
  return _dirty;
}

function dungeonRegion(depth) {
  return Math.floor((Math.max(1, Number(depth) || 1) - 1) / 5);
}

function earlySpawnTier(depth, nativeDepth) {
  const curR = dungeonRegion(depth);
  const natR = dungeonRegion(nativeDepth);
  if (curR < natR) {
    if (natR === 1) return curR === 0 ? 2 : 1;
    if (natR === 2) {
      if (curR === 0) return 3;
      if (curR === 1) return 2;
      return 1;
    }
    if (natR >= 3) {
      if (curR <= 1) return 3;
      if (curR === 2) return 2;
      return 1;
    }
  }
  if (curR === 2 && natR === 2 && depth < nativeDepth) return 2;
  return 1;
}

function computeDepthAdjustedCost(mob, baseCost, depth) {
  const base = Math.max(1, parseInt(baseCost, 10) || 1);
  const native = NATIVE_DEPTH[mob];
  if (!depth || !native || depth <= 0) return base;
  if (depth > native) return Math.max(1, Math.floor(base / 2));
  if (depth < native) {
    const tier = earlySpawnTier(depth, native);
    const factor = 1.0 + 0.2 * (tier - 1);
    return Math.max(1, Math.round(base * factor));
  }
  return base;
}

export function initEconomy(ctx) {
  _ctx = ctx;
  const root = $("tab-economy");
  if (!root) return;

  root.innerHTML = `
    <div class="grid-2">
      <!-- Core Economy v1.1 Settings -->
      <div class="card">
        <div class="card-header">
          <h2>Economy v1.1 Settings</h2>
          <button type="button" id="econSaveBtnTop" class="btn btn-sm btn-primary">Save Economy &amp; Costs</button>
        </div>
        <div class="form-grid" id="econCoreFields">
          <label>Points / Message
            <input type="number" id="econ_points_per_message" min="1" value="5" data-econ-dirty />
          </label>
          <label>Chat Cooldown (sec)
            <input type="number" id="econ_chat_cooldown_sec" min="0" value="20" data-econ-dirty />
          </label>
          <label title="Cooldown for passive earn / presence ticks">Passive Cooldown (sec)
            <input type="number" id="econ_passive_cooldown_sec" min="0" value="20" data-econ-dirty />
          </label>
          <label title="Bonus chat pts on first message this stream">First Words Bonus
            <input type="number" id="econ_first_words_bonus" min="0" value="50" data-econ-dirty />
          </label>
          <label>Chat Point Cap
            <input type="number" id="econ_chat_point_cap" min="1" value="1000" data-econ-dirty />
          </label>
          <label>Manual Bank Ratio (0–1)
            <input type="number" id="econ_bank_ratio_manual" min="0" max="1" step="0.01" value="0.10" data-econ-dirty />
          </label>
          <label>Auto Bank Ratio (0–1)
            <input type="number" id="econ_bank_ratio_auto" min="0" max="1" step="0.01" value="0.05" data-econ-dirty />
          </label>
          <label>Auto Member Bank Ratio
            <input type="number" id="econ_bank_ratio_auto_member" min="0" max="1" step="0.01" value="0.10" data-econ-dirty />
          </label>
          <label>Donation Mult Cap
            <input type="number" id="econ_donation_multiplier_cap" min="1" value="4" data-econ-dirty />
          </label>
          <label title="Donor points per 1 USD cent (1 bit = 1 cent)">Donor Pts / Cent
            <input type="number" id="econ_donor_points_per_cent" min="1" value="10" data-econ-dirty />
          </label>
          <label>Reset Debounce (hrs)
            <input type="number" id="econ_reset_debounce_hours" min="0" step="0.5" value="4" data-econ-dirty />
          </label>
          <label title="Rogue cloak, Cleric tome, Mage staff">Class Kit Curse (turns)
            <input type="number" id="econ_curse_class_kit_duration_turns" min="1" value="100" data-econ-dirty />
          </label>
          <label style="grid-column: span 2;" title="Comma-separated usernames exempt from chat/passive/summon cooldowns">Cooldown Bypass Users
            <input type="text" id="econ_cooldown_bypass_users" placeholder="DaltonGoesFast" data-econ-dirty />
          </label>
          <label style="grid-column: span 2;" title="Comma-separated usernames with no chat point cap">Chat Cap Exempt Users
            <input type="text" id="econ_chat_cap_exempt_users" placeholder="bob" data-econ-dirty />
          </label>
        </div>

        <hr />
        <div class="toolbar" style="justify-content:space-between;">
          <label class="checkbox-label" title="+50% harmful command costs per hero death (resets on boss kill)">
            <input type="checkbox" id="econ_death_cost_inflation_enabled" data-econ-dirty />
            <strong>Death Cost Inflation (+50% / death)</strong>
          </label>
          <div style="display:flex;align-items:center;gap:8px;">
            <span id="econDeathCostLive" class="badge badge-off">Currently: —</span>
            <button type="button" id="econDeathCostResetBtn" class="btn btn-xs btn-secondary" title="Reset death counter to 0 (1.0×)">Reset Deaths</button>
          </div>
        </div>
      </div>

      <!-- Command Enables & Free Promo Duration -->
      <div class="card">
        <div class="card-header">
          <h2>Command Enables &amp; Free Promos</h2>
          <div style="display:flex;align-items:center;gap:6px;">
            <button type="button" id="econEnableAllCmdsBtn" class="btn btn-xs btn-secondary">Enable All</button>
            <button type="button" id="econDisableAllCmdsBtn" class="btn btn-xs btn-secondary">Disable All</button>
          </div>
        </div>
        <p class="muted" style="margin:0 0 8px;">Unchecked commands are disabled for chat spends (<code>command_allowed_roles</code>).</p>
        <div id="econCmdEnableGrid" class="cmd-enable-grid"></div>

        <hr />
        <div class="toolbar">
          <label class="inline-label" for="freeMins">
            <strong>Free Promo Duration (mins):</strong>
            <input type="number" id="freeMins" min="1" max="1440" value="5" class="input-xs" data-econ-dirty />
          </label>
          <span class="muted">Used by every one-click <strong>Free</strong> button below.</span>
        </div>
      </div>
    </div>

    <!-- Command Costs (22 Commands) -->
    <div class="card">
      <div class="card-header">
        <h2>Command Costs (22 Commands)</h2>
        <button type="button" id="econCancelAllPromosBtn" class="btn btn-xs btn-danger">Cancel All Free Promos</button>
      </div>
      <div id="econCommandCostsGrid" class="cost-grid"></div>
    </div>

    <!-- Monster Costs (24 Mobs) -->
    <div class="card">
      <div class="card-header">
        <h2>Monster Base Costs (24 Mobs)</h2>
        <span id="econLiveDepthLabel" class="badge badge-off">Live Depth: —</span>
      </div>
      <p class="muted" style="margin:0 0 10px;">
        Half price when spawned deeper than native floor. Shallower adds +20% / +40% by chapter gap. Champion is <strong>2×</strong> depth-adjusted cost.
      </p>
      <div id="econMonsterCostsGrid" class="monster-cost-grid"></div>
    </div>
  `;

  buildStaticGrids();
  bindEconomyEvents();
}

function buildStaticGrids() {
  // Command enable grid
  const cmdGrid = $("econCmdEnableGrid");
  if (cmdGrid) {
    cmdGrid.innerHTML = SPEND_COMMANDS.map(
      ([id, label]) => `
        <label class="checkbox-label">
          <input type="checkbox" class="econ-cmd-enable" data-cmd-id="${escapeAttr(id)}" checked />
          <span>!${escapeHtml(label)}</span>
        </label>
      `
    ).join("");
  }

  // Command costs grid (22 commands)
  const costGrid = $("econCommandCostsGrid");
  if (costGrid) {
    costGrid.innerHTML = COMMAND_COSTS.map(
      (item) => `
        <div class="cost-row" data-cost-key="${escapeAttr(item.key)}" data-cmd-id="${escapeAttr(item.cmd || "")}">
          <span class="cost-row-label" title="${escapeAttr(item.key)}">${escapeHtml(item.label)}</span>
          <input type="number" min="1" value="${item.def}" data-cmd-cost="${escapeAttr(item.key)}" />
          <button type="button" class="btn btn-xs btn-secondary" data-start-free="${escapeAttr(item.key)}">Free</button>
          <span class="free-countdown hidden" data-countdown-key="${escapeAttr(item.key)}"></span>
          <button type="button" class="btn btn-xs btn-danger hidden" data-cancel-free="${escapeAttr(item.key)}">Cancel</button>
        </div>
      `
    ).join("");
  }

  // Monster costs grid (24 canonical mobs)
  const mobGrid = $("econMonsterCostsGrid");
  if (mobGrid) {
    mobGrid.innerHTML = MONSTERS.map((mob) => {
      const key = `cost_per_monster.${mob}`;
      const nat = NATIVE_DEPTH[mob] ?? "?";
      return `
        <div class="cost-row" data-cost-key="${escapeAttr(key)}" data-mob="${escapeAttr(mob)}">
          <span class="cost-row-label">
            <strong>${escapeHtml(mob)}</strong>
            <span class="muted">d${nat}</span>
          </span>
          <input type="number" min="1" value="10" data-mob-cost="${escapeAttr(mob)}" title="Base spawn cost" />
          <span class="cost-row-meta" data-mob-preview="${escapeAttr(mob)}" title="Effective depth-adjusted cost / Champion 2×">→ — / 2× —</span>
          <button type="button" class="btn btn-xs btn-secondary" data-start-free="${escapeAttr(key)}">Free</button>
          <span class="free-countdown hidden" data-countdown-key="${escapeAttr(key)}"></span>
          <button type="button" class="btn btn-xs btn-danger hidden" data-cancel-free="${escapeAttr(key)}">Cancel</button>
        </div>
      `;
    }).join("");
  }
}

function bindEconomyEvents() {
  const root = $("tab-economy");
  if (!root) return;

  // Mark dirty on any form input change
  root.addEventListener("input", (ev) => {
    const t = ev.target;
    if (
      t.matches("[data-econ-dirty], [data-cmd-cost], [data-mob-cost]")
    ) {
      setDirty(true);
      if (t.matches("[data-mob-cost]")) {
        updateMonsterPreviewRow(t.dataset.mobCost);
      }
    }
  });
  root.addEventListener("change", (ev) => {
    const t = ev.target;
    if (t.matches("[data-econ-dirty], .econ-cmd-enable")) {
      setDirty(true);
      syncDisabledRowStyles();
    }
  });

  // Inline save button
  $("econSaveBtnTop")?.addEventListener("click", () => saveEconomy());

  // Enable/Disable all commands
  $("econEnableAllCmdsBtn")?.addEventListener("click", () => {
    root.querySelectorAll(".econ-cmd-enable").forEach((cb) => (cb.checked = true));
    syncDisabledRowStyles();
    setDirty(true);
  });
  $("econDisableAllCmdsBtn")?.addEventListener("click", () => {
    root.querySelectorAll(".econ-cmd-enable").forEach((cb) => (cb.checked = false));
    syncDisabledRowStyles();
    setDirty(true);
  });

  // Reset Death Cost Inflation
  $("econDeathCostResetBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/economy/death-cost/reset", { method: "POST" });
      toast("Death Cost Inflation counter reset to 0 (1.0×)", "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Death cost reset failed: " + e.message, "err");
    }
  });

  // Cancel all promos
  $("econCancelAllPromosBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/promos/cancel-all", { method: "POST" });
      toast("Cancelled all free promos", "info");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Cancel all failed: " + e.message, "err");
    }
  });

  // Delegated per-row Free & Cancel buttons
  root.addEventListener("click", async (ev) => {
    const startBtn = ev.target.closest("[data-start-free]");
    if (startBtn) {
      const key = startBtn.dataset.startFree;
      const mins = Math.max(1, Math.min(1440, parseInt($("freeMins")?.value || "5", 10) || 5));
      try {
        await api("/api/admin/promos/free", {
          method: "POST",
          body: JSON.stringify({ cost_key: key, minutes: mins }),
        });
        toast(`Free promo started (${mins}m): ${key}`, "ok");
        await _ctx.refreshAll();
      } catch (e) {
        toast("Free promo failed: " + e.message, "err");
      }
      return;
    }

    const cancelBtn = ev.target.closest("[data-cancel-free]");
    if (cancelBtn) {
      const key = cancelBtn.dataset.cancelFree;
      try {
        await api(`/api/admin/promos/free/${encodeURIComponent(key)}`, { method: "DELETE" });
        toast(`Cancelled free promo: ${key}`, "info");
        await _ctx.refreshAll();
      } catch (e) {
        toast("Cancel failed: " + e.message, "err");
      }
    }
  });
}

function syncDisabledRowStyles() {
  const disabledSet = new Set();
  document.querySelectorAll("#tab-economy .econ-cmd-enable").forEach((cb) => {
    if (!cb.checked) disabledSet.add(cb.dataset.cmdId);
  });
  document.querySelectorAll("#econCommandCostsGrid .cost-row").forEach((row) => {
    const cid = row.dataset.cmdId;
    row.classList.toggle("cmd-disabled", Boolean(cid && disabledSet.has(cid)));
  });
}

function updateMonsterPreviewRow(mob, previewObj = null) {
  const input = document.querySelector(`#econMonsterCostsGrid input[data-mob-cost="${mob}"]`);
  const span = document.querySelector(`#econMonsterCostsGrid [data-mob-preview="${mob}"]`);
  if (!span) return;

  const base = Math.max(1, parseInt(input?.value || "10", 10) || 10);
  let eff;
  let champ;
  if (!_dirty && previewObj && previewObj.costs && previewObj.costs[mob] != null) {
    eff = Number(previewObj.costs[mob]);
    champ = previewObj.champion && previewObj.champion[mob] != null ? Number(previewObj.champion[mob]) : eff * 2;
  } else {
    eff = computeDepthAdjustedCost(mob, base, _liveDepth);
    champ = eff * 2;
  }

  let cls = "cost-row-meta";
  if (_liveDepth && eff < base) cls += " text-ok";
  else if (_liveDepth && eff > base) cls += " text-warn";
  span.className = cls;
  span.textContent = `→ ${eff} / 2× ${champ}`;
}

export function renderEconomy(state, force = false) {
  if (!state) return;

  // Always update live promos, live depth, and live death cost badge
  const active = Array.isArray(state.promos?.active) ? state.promos.active : [];
  _freeUntilMap = {};
  active.forEach((p) => {
    if (p && p.key && p.end_ts) _freeUntilMap[p.key] = Number(p.end_ts);
  });
  tickEconomyCountdowns();

  // Death cost live readout
  const dc = state.death_cost || {};
  const dcEl = $("econDeathCostLive");
  if (dcEl) {
    const enabled = dc.enabled === true || (dc.enabled !== false && state.economy_config?.death_cost_inflation_enabled === true);
    const deaths = Number(dc.deaths || 0);
    const mult = Number(dc.multiplier || 1);
    if (!enabled) {
      dcEl.textContent = "Currently: disabled";
      dcEl.className = "badge badge-off";
    } else if (deaths <= 0 || mult <= 1.001) {
      dcEl.textContent = "Currently: normal (1.0×)";
      dcEl.className = "badge badge-off";
    } else {
      dcEl.textContent = `Currently: ${dc.display || `${mult.toFixed(1)}× (${deaths} deaths)`}`;
      dcEl.className = mult >= 2.0 ? "badge badge-danger" : "badge badge-warn";
    }
  }

  // Live depth & monster previews
  const preview = state.spawn_cost_preview || {};
  const depth = preview.depth ?? state.game_snapshot?.depth ?? null;
  _liveDepth = depth && Number(depth) > 0 ? Number(depth) : null;
  const depthEl = $("econLiveDepthLabel");
  if (depthEl) {
    depthEl.textContent = _liveDepth ? `Live Depth: Floor ${_liveDepth}` : "Live Depth: — (offline)";
    depthEl.className = _liveDepth ? "badge badge-on" : "badge badge-off";
  }

  if (_dirty && !force) {
    // Still refresh monster depth previews using current input values
    MONSTERS.forEach((mob) => updateMonsterPreviewRow(mob));
    return;
  }

  const econ = state.economy_config || {};
  const setVal = (id, v) => {
    const el = $(id);
    if (el && v !== undefined && v !== null) el.value = String(v);
  };

  setVal("econ_points_per_message", econ.points_per_message ?? 5);
  setVal("econ_chat_cooldown_sec", econ.chat_cooldown_sec ?? 20);
  setVal("econ_passive_cooldown_sec", econ.passive_cooldown_sec ?? 20);
  setVal("econ_first_words_bonus", econ.first_words_bonus ?? 50);
  setVal("econ_chat_point_cap", econ.chat_point_cap ?? 1000);
  setVal("econ_bank_ratio_manual", econ.bank_ratio_manual ?? 0.1);
  setVal("econ_bank_ratio_auto", econ.bank_ratio_auto ?? 0.05);
  setVal("econ_bank_ratio_auto_member", econ.bank_ratio_auto_member ?? 0.1);
  setVal("econ_donation_multiplier_cap", econ.donation_multiplier_cap ?? 4);
  setVal("econ_donor_points_per_cent", econ.donor_points_per_cent ?? 10);
  setVal("econ_reset_debounce_hours", econ.reset_debounce_hours ?? 4);
  setVal("econ_curse_class_kit_duration_turns", econ.curse_class_kit_duration_turns ?? 100);

  const bypass = Array.isArray(econ.cooldown_bypass_users) ? econ.cooldown_bypass_users.join(", ") : String(econ.cooldown_bypass_users || "");
  setVal("econ_cooldown_bypass_users", bypass);
  const exempt = Array.isArray(econ.chat_cap_exempt_users) ? econ.chat_cap_exempt_users.join(", ") : String(econ.chat_cap_exempt_users || "");
  setVal("econ_chat_cap_exempt_users", exempt);

  const dcChk = $("econ_death_cost_inflation_enabled");
  if (dcChk) dcChk.checked = Boolean(econ.death_cost_inflation_enabled);

  setVal("freeMins", state.promos?.default_free_minutes ?? 5);

  // Command enables
  const roles = econ.command_allowed_roles || {};
  document.querySelectorAll("#econCmdEnableGrid .econ-cmd-enable").forEach((cb) => {
    cb.checked = roles[cb.dataset.cmdId] !== "disabled";
  });

  // Command costs
  COMMAND_COSTS.forEach((item) => {
    const inp = document.querySelector(`#econCommandCostsGrid input[data-cmd-cost="${item.key}"]`);
    if (inp) inp.value = String(econ[item.key] ?? item.def);
  });

  // Monster costs
  const mobCosts = econ.cost_per_monster || {};
  MONSTERS.forEach((mob) => {
    const inp = document.querySelector(`#econMonsterCostsGrid input[data-mob-cost="${mob}"]`);
    if (inp) inp.value = String(mobCosts[mob] ?? econ.default_monster_cost ?? 100);
    updateMonsterPreviewRow(mob, preview);
  });

  syncDisabledRowStyles();
  setDirty(false);
}

export function tickEconomyCountdowns() {
  const now = Math.floor(Date.now() / 1000);
  document.querySelectorAll("#tab-economy .cost-row[data-cost-key]").forEach((row) => {
    const key = row.dataset.costKey;
    const endTs = _freeUntilMap[key] || 0;
    const rem = Math.max(0, endTs - now);
    const cdEl = row.querySelector(`[data-countdown-key]`);
    const cancelBtn = row.querySelector(`[data-cancel-free]`);

    if (rem > 0) {
      row.classList.add("promo-active");
      if (cdEl) {
        cdEl.textContent = formatCountdown(rem);
        cdEl.classList.remove("hidden");
      }
      cancelBtn?.classList.remove("hidden");
    } else {
      row.classList.remove("promo-active");
      if (cdEl) {
        cdEl.textContent = "";
        cdEl.classList.add("hidden");
      }
      cancelBtn?.classList.add("hidden");
    }
  });
}

function parseCsvUsers(val) {
  return String(val || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
}

export async function saveEconomy() {
  try {
    const intVal = (id, def) => {
      const v = parseInt($(id)?.value, 10);
      return Number.isFinite(v) ? v : def;
    };
    const floatVal = (id, def) => {
      const v = parseFloat($(id)?.value);
      return Number.isFinite(v) ? v : def;
    };

    const payload = {
      points_per_message: Math.max(1, intVal("econ_points_per_message", 5)),
      chat_cooldown_sec: Math.max(0, intVal("econ_chat_cooldown_sec", 20)),
      passive_cooldown_sec: Math.max(0, intVal("econ_passive_cooldown_sec", 20)),
      first_words_bonus: Math.max(0, intVal("econ_first_words_bonus", 50)),
      chat_point_cap: Math.max(1, intVal("econ_chat_point_cap", 1000)),
      bank_ratio_manual: Math.max(0, Math.min(1, floatVal("econ_bank_ratio_manual", 0.1))),
      bank_ratio_auto: Math.max(0, Math.min(1, floatVal("econ_bank_ratio_auto", 0.05))),
      bank_ratio_auto_member: Math.max(0, Math.min(1, floatVal("econ_bank_ratio_auto_member", 0.1))),
      donation_multiplier_cap: Math.max(1, intVal("econ_donation_multiplier_cap", 4)),
      donor_points_per_cent: Math.max(1, intVal("econ_donor_points_per_cent", 10)),
      reset_debounce_hours: Math.max(0, floatVal("econ_reset_debounce_hours", 4)),
      curse_class_kit_duration_turns: Math.max(1, intVal("econ_curse_class_kit_duration_turns", 100)),
      cooldown_bypass_users: parseCsvUsers($("econ_cooldown_bypass_users")?.value),
      chat_cap_exempt_users: parseCsvUsers($("econ_chat_cap_exempt_users")?.value),
      death_cost_inflation_enabled: Boolean($("econ_death_cost_inflation_enabled")?.checked),
      default_free_minutes: Math.max(1, Math.min(1440, intVal("freeMins", 5))),
    };

    // Command enables
    const roles = {};
    document.querySelectorAll("#econCmdEnableGrid .econ-cmd-enable").forEach((cb) => {
      if (!cb.checked) roles[cb.dataset.cmdId] = "disabled";
    });
    payload.command_allowed_roles = roles;

    // 22 Command costs
    COMMAND_COSTS.forEach((item) => {
      const inp = document.querySelector(`#econCommandCostsGrid input[data-cmd-cost="${item.key}"]`);
      const v = parseInt(inp?.value, 10);
      payload[item.key] = Math.max(1, Number.isFinite(v) ? v : item.def);
    });

    // 24 Monster costs
    const mobs = {};
    MONSTERS.forEach((mob) => {
      const inp = document.querySelector(`#econMonsterCostsGrid input[data-mob-cost="${mob}"]`);
      const v = parseInt(inp?.value, 10);
      mobs[mob] = Math.max(1, Number.isFinite(v) ? v : 100);
    });
    payload.cost_per_monster = mobs;

    await api("/api/admin/economy", {
      method: "PUT",
      body: JSON.stringify(payload),
    });
    setDirty(false);
    toast("Saved Economy & Costs", "ok");
    return true;
  } catch (e) {
    toast("Save Economy failed: " + e.message, "err");
    return false;
  }
}
