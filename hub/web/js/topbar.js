/* Top sticky control bar: bridge pills, viewer counts, Spend toggle, 2x Points popover, Death Inflation, Global Save. */
import { api, toast, $, formatCountdown, escapeHtml } from "./api.js";

let _ctx = null;
let _onSaveAll = null;
let _doublePtsEndTs = 0;
let _spendEnabled = true;

export function initTopbar(ctx, { onSaveAll }) {
  _ctx = ctx;
  _onSaveAll = onSaveAll;

  // Spend ON/PAUSED toggle
  const spendBtn = $("spendToggleBtn");
  if (spendBtn) {
    spendBtn.addEventListener("click", async () => {
      spendBtn.disabled = true;
      try {
        const res = await api("/api/admin/spend", { method: "POST", body: "{}" });
        const enabled = res.enabled !== undefined ? !!res.enabled : !_spendEnabled;
        toast(enabled ? "Chat spend ENABLED" : "Chat spend PAUSED", enabled ? "ok" : "info");
        await _ctx.refreshAll();
      } catch (e) {
        toast("Spend toggle failed: " + e.message, "err");
      } finally {
        spendBtn.disabled = false;
      }
    });
  }

  // 2x Points popover open/close
  const badge2x = $("badge2xBtn");
  const pop = $("doublePtsPopover");
  if (badge2x && pop) {
    badge2x.addEventListener("click", (ev) => {
      ev.stopPropagation();
      pop.classList.toggle("hidden");
    });
    pop.addEventListener("click", (ev) => ev.stopPropagation());
    document.addEventListener("click", () => {
      pop.classList.add("hidden");
    });
  }

  async function do2xAction(action) {
    const mins = Math.max(1, Math.min(120, parseInt($("pop2xMinutes")?.value || "5", 10) || 5));
    try {
      await api("/api/admin/promos/double-points", {
        method: "POST",
        body: JSON.stringify(action === "stop" ? { action: "stop" } : { action, minutes: mins }),
      });
      if (action === "stop") toast("2× Points stopped", "info");
      else if (action === "extend") toast(`2× Points extended by ${mins}m`, "ok");
      else toast(`2× Points started (${mins}m)`, "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("2× Points failed: " + e.message, "err");
    }
  }

  $("pop2xStartBtn")?.addEventListener("click", () => do2xAction("start"));
  $("pop2xExtendBtn")?.addEventListener("click", () => do2xAction("extend"));
  $("pop2xStopBtn")?.addEventListener("click", () => do2xAction("stop"));

  // Global Save Changes button
  $("globalSaveBtn")?.addEventListener("click", async () => {
    if (typeof _onSaveAll === "function") {
      await _onSaveAll();
    }
  });

  // Refresh button
  $("refreshAllBtn")?.addEventListener("click", async () => {
    await _ctx.refreshAll({ manual: true });
  });
}

export function renderTopbar(state) {
  if (!state) return;

  // Connection pills
  const conns = state.connections || {};
  document.querySelectorAll("#statusPills .pill[data-conn]").forEach((pill) => {
    const key = pill.dataset.conn;
    const ok = Boolean(conns[key]);
    pill.classList.toggle("on", ok);
    pill.classList.toggle("off", !ok);
    pill.classList.remove("warn");
    if (key === "tiktok_connected" && state.tiktok && typeof state.tiktok === "object") {
      const ttStatus = String(state.tiktok.status || "").toLowerCase();
      if (!ok && (ttStatus === "waiting" || ttStatus === "connecting")) {
        pill.classList.remove("off");
        pill.classList.add("warn");
      }
      const user = state.tiktok.username ? `@${String(state.tiktok.username).replace(/^@/, "")}` : "unconfigured";
      const err = state.tiktok.last_error ? ` — ${state.tiktok.last_error}` : "";
      pill.title = `TikTok Live Bridge (${user}): ${ttStatus || (ok ? "connected" : "disconnected")}${err}`;
    }
  });

  const compCount = Number(state.companion_clients || 0);
  const compPill = $("companionCountPill");
  if (compPill) {
    compPill.textContent = `Companion: ${compCount}`;
    compPill.classList.toggle("on", compCount > 0);
    compPill.classList.toggle("off", compCount <= 0);
  }

  // Viewer counts
  const vc = state.viewer_counts || {};
  const fmtVc = (v) => (v === null || v === undefined || Number(v) < 0 ? "-" : String(v));
  const vcBar = $("viewerCountsBar");
  if (vcBar) {
    vcBar.innerHTML =
      `<span class="vc-item vc-tw">TW: ${escapeHtml(fmtVc(vc.twitch))}</span>` +
      `<span class="vc-sep">|</span>` +
      `<span class="vc-item vc-yt">YT: ${escapeHtml(fmtVc(vc.youtube))}</span>` +
      `<span class="vc-sep">|</span>` +
      `<span class="vc-item vc-tt">TT: ${escapeHtml(fmtVc(vc.tiktok))}</span>`;
  }

  // Spend toggle button
  _spendEnabled = state.spend_enabled !== false;
  const spendBtn = $("spendToggleBtn");
  if (spendBtn) {
    spendBtn.textContent = _spendEnabled ? "Spend: ON" : "Spend: PAUSED";
    spendBtn.className = _spendEnabled ? "btn btn-sm btn-primary" : "btn btn-sm btn-danger";
  }

  // 2x points state
  const dp = (state.promos && state.promos.double_points) || {};
  const now = Math.floor(Date.now() / 1000);
  if (dp.active) {
    if (dp.end_ts && Number(dp.end_ts) > now) {
      _doublePtsEndTs = Number(dp.end_ts);
    } else if (dp.seconds_remaining && Number(dp.seconds_remaining) > 0) {
      _doublePtsEndTs = now + Number(dp.seconds_remaining);
    } else {
      _doublePtsEndTs = 0;
    }
  } else {
    _doublePtsEndTs = 0;
  }
  tickTopbarCountdowns();

  // Death Cost Inflation badge
  const dc = state.death_cost || {};
  const deathBadge = $("badgeDeathInflation");
  if (deathBadge) {
    const enabled = dc.enabled === true || (dc.enabled !== false && state.economy_config?.death_cost_inflation_enabled === true);
    const deaths = Number(dc.deaths || 0);
    const mult = Number(dc.multiplier || 1);
    if (!enabled) {
      deathBadge.textContent = "Death: off";
      deathBadge.className = "badge badge-off";
    } else if (deaths <= 0 || mult <= 1.001) {
      deathBadge.textContent = "Death: 1.0×";
      deathBadge.className = "badge badge-off";
    } else {
      const label = dc.display || `${mult.toFixed(1)}× (${deaths}d)`;
      deathBadge.textContent = `Death: ${label}`;
      deathBadge.className = mult >= 2.0 ? "badge badge-danger" : "badge badge-warn";
    }
  }
}

export function tickTopbarCountdowns() {
  const badge2x = $("badge2xBtn");
  const popStatus = $("pop2xStatus");
  const now = Math.floor(Date.now() / 1000);
  const rem = Math.max(0, _doublePtsEndTs - now);

  if (rem > 0) {
    const txt = formatCountdown(rem);
    if (badge2x) {
      badge2x.textContent = `2×: ${txt}`;
      badge2x.className = "badge badge-interactive badge-on";
    }
    if (popStatus) {
      popStatus.textContent = `Active — ${txt} remaining`;
      popStatus.className = "popover-status text-ok";
    }
  } else {
    _doublePtsEndTs = 0;
    if (badge2x) {
      badge2x.textContent = "2×: off";
      badge2x.className = "badge badge-interactive badge-off";
    }
    if (popStatus) {
      popStatus.textContent = "Inactive";
      popStatus.className = "popover-status muted";
    }
  }
}

export function updateDirtyIndicator(dirtyMap) {
  const dirtyKeys = Object.entries(dirtyMap || {})
    .filter(([, isDirty]) => Boolean(isDirty))
    .map(([k]) => k);
  const btn = $("globalSaveBtn");
  const dot = $("globalDirtyDot");
  const label = $("globalSaveLabel");
  if (!btn || !dot || !label) return;

  if (dirtyKeys.length > 0) {
    btn.classList.add("btn-dirty");
    btn.classList.remove("btn-secondary");
    dot.classList.remove("hidden");
    label.textContent = `Save Changes (${dirtyKeys.length})`;
    btn.title = `Unsaved sections: ${dirtyKeys.join(", ")}`;
  } else {
    btn.classList.remove("btn-dirty");
    btn.classList.add("btn-secondary");
    dot.classList.add("hidden");
    label.textContent = "Save Changes";
    btn.title = "All changes saved";
  }
}
