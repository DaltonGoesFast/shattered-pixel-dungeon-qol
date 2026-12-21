/* SPD Stream Hub 2.0 — Modular Control Room Bootstrap & Coordinator */
import { api, toast, $ } from "./js/api.js";
import {
  initTopbar,
  renderTopbar,
  tickTopbarCountdowns,
  updateDirtyIndicator,
} from "./js/topbar.js";
import {
  initLive,
  renderLive,
  tickLiveCountdowns,
  loadViewers,
  loadActivity,
  refreshCustomPresetDropdowns,
} from "./js/live.js";
import {
  initEconomy,
  renderEconomy,
  tickEconomyCountdowns,
  saveEconomy,
  isEconomyDirty,
} from "./js/economy.js";
import {
  initSession,
  renderSession,
  loadHeroNameFull,
  loadCustomPoll,
  tickSessionCountdowns,
} from "./js/session.js";

// Contract B — Advanced modules (owned by ui-advanced)
import { initTuning, renderTuning, saveTuning, isTuningDirty } from "./js/tuning.js";
import { initBestiary, renderBestiary, saveBestiary, isBestiaryDirty } from "./js/bestiary.js";
import {
  initObsCompanion,
  renderObsCompanion,
  saveObsCompanion,
  isObsCompanionDirty,
} from "./js/obs_companion.js";
import { initDevDebug, renderDevDebug, onInspectorEvent } from "./js/dev_debug.js";
import {
  initChatOverlayTab,
  renderChatOverlayTab,
  saveChatOverlay,
  isChatOverlayDirty,
  onChatTabActivated,
} from "./js/chat_overlay_tab.js";

let _state = null;
const _dirtyMap = {};
let _refreshInFlight = null;

function getState() {
  return _state;
}

function syncDirtyState() {
  // Keep dirty map in sync with module getters if present
  _dirtyMap.economy = typeof isEconomyDirty === "function" ? Boolean(isEconomyDirty()) : Boolean(_dirtyMap.economy);
  _dirtyMap.tuning = typeof isTuningDirty === "function" ? Boolean(isTuningDirty()) : Boolean(_dirtyMap.tuning);
  _dirtyMap.bestiary = typeof isBestiaryDirty === "function" ? Boolean(isBestiaryDirty()) : Boolean(_dirtyMap.bestiary);
  _dirtyMap.chat_overlay = typeof isChatOverlayDirty === "function" ? Boolean(isChatOverlayDirty()) : Boolean(_dirtyMap.chat_overlay);
  if (typeof isObsCompanionDirty === "function") {
    const obsDirty = Boolean(isObsCompanionDirty());
    if (!obsDirty) {
      _dirtyMap.obs_ui = false;
      _dirtyMap.obs_inv = false;
      _dirtyMap.obs_companion = false;
    } else if (!_dirtyMap.obs_ui && !_dirtyMap.obs_inv && !_dirtyMap.obs_companion) {
      _dirtyMap.obs_companion = true;
    }
  }
  updateDirtyIndicator(_dirtyMap);
}

function markDirty(sectionKey, isDirty) {
  if (!sectionKey) return;
  _dirtyMap[String(sectionKey)] = Boolean(isDirty);
  updateDirtyIndicator(_dirtyMap);
}

function hasAnyDirty() {
  return Object.values(_dirtyMap).some(Boolean);
}

/* ---------------- Shared Modal ---------------- */
function closeModal() {
  const overlay = $("appModalOverlay");
  if (overlay) overlay.classList.add("hidden");
  const footer = $("appModalFooter");
  if (footer) footer.innerHTML = "";
}

function openModal(opts = {}) {
  const overlay = $("appModalOverlay");
  const titleEl = $("appModalTitle");
  const bodyEl = $("appModalBody");
  const footerEl = $("appModalFooter");
  if (!overlay || !titleEl || !bodyEl || !footerEl) return;

  titleEl.textContent = String(opts.title || "Confirm");
  if (opts.bodyHtml !== undefined) {
    bodyEl.innerHTML = String(opts.bodyHtml);
  } else if (opts.body instanceof Node) {
    bodyEl.innerHTML = "";
    bodyEl.appendChild(opts.body);
  } else {
    bodyEl.textContent = String(opts.body || "");
  }

  footerEl.innerHTML = "";
  let actions = Array.isArray(opts.actions) ? opts.actions : null;
  if (!actions) {
    actions = [
      { label: opts.cancelText || "Cancel", cls: "btn-secondary", onClick: () => closeModal() },
    ];
    if (typeof opts.onConfirm === "function") {
      actions.push({
        label: opts.confirmText || "Confirm",
        cls: opts.danger ? "btn-danger" : "btn-primary",
        onClick: async () => {
          closeModal();
          await opts.onConfirm();
        },
      });
    }
  }

  actions.forEach((act) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = `btn btn-sm ${act.cls || "btn-secondary"}`;
    btn.textContent = act.label || "OK";
    btn.addEventListener("click", async () => {
      if (typeof act.onClick === "function") {
        await act.onClick();
      } else {
        closeModal();
      }
    });
    footerEl.appendChild(btn);
  });

  overlay.classList.remove("hidden");
  if (typeof opts.onMount === "function") {
    opts.onMount(bodyEl);
  }
}

/* ---------------- State Refresh & Rendering ---------------- */
function safeRender(fn, state, force) {
  if (typeof fn !== "function") return;
  try {
    fn(state, force);
  } catch (e) {
    console.error("Render error:", e);
  }
}

async function refreshAll(opts = {}) {
  if (_refreshInFlight) return _refreshInFlight;
  const force = Boolean(opts && opts.force);
  const silent = Boolean(opts && opts.silent);
  const manual = Boolean(opts && opts.manual);

  _refreshInFlight = (async () => {
    try {
      const st = await api("/api/admin/state");
      _state = st;
      safeRender(renderTopbar, st, force);
      safeRender(renderLive, st, force);
      safeRender(renderEconomy, st, force);
      safeRender(renderTuning, st, force);
      safeRender(renderBestiary, st, force);
      safeRender(renderSession, st, force);
      safeRender(renderObsCompanion, st, force);
      safeRender(renderChatOverlayTab, st, force);
      safeRender(renderDevDebug, st, force);
      syncDirtyState();

      if (manual) {
        await Promise.allSettled([loadViewers({ silent: true }), loadActivity({ silent: true })]);
        toast("State refreshed", "info");
      }
      return st;
    } catch (e) {
      if (!silent) toast("Failed to load Hub state: " + e.message, "err");
      return null;
    } finally {
      _refreshInFlight = null;
    }
  })();

  return _refreshInFlight;
}

/* ---------------- Global Save All Dirty ---------------- */
async function saveAllDirty() {
  syncDirtyState();
  const tasks = [];

  if (_dirtyMap.economy || (typeof isEconomyDirty === "function" && isEconomyDirty())) {
    tasks.push({ key: "economy", label: "Economy", fn: saveEconomy });
  }
  if (_dirtyMap.tuning || (typeof isTuningDirty === "function" && isTuningDirty())) {
    tasks.push({ key: "tuning", label: "Game Tuning", fn: saveTuning });
  }
  if (_dirtyMap.bestiary || (typeof isBestiaryDirty === "function" && isBestiaryDirty())) {
    tasks.push({ key: "bestiary", label: "Bestiary", fn: saveBestiary });
  }
  if (
    _dirtyMap.obs_ui ||
    _dirtyMap.obs_inv ||
    _dirtyMap.obs_companion ||
    (typeof isObsCompanionDirty === "function" && isObsCompanionDirty())
  ) {
    tasks.push({ key: "obs", label: "OBS / Companion", fn: saveObsCompanion });
  }
  if (_dirtyMap.chat_overlay || (typeof isChatOverlayDirty === "function" && isChatOverlayDirty())) {
    tasks.push({ key: "chat_overlay", label: "Chat Overlay", fn: saveChatOverlay });
  }

  if (!tasks.length) {
    toast("No unsaved changes", "info");
    return;
  }

  const btn = $("globalSaveBtn");
  if (btn) btn.disabled = true;

  const saved = [];
  const failed = [];
  try {
    for (const t of tasks) {
      try {
        const ok = await t.fn();
        if (ok !== false) {
          saved.push(t.label);
          if (t.key === "obs") {
            _dirtyMap.obs_ui = false;
            _dirtyMap.obs_inv = false;
            _dirtyMap.obs_companion = false;
          } else {
            _dirtyMap[t.key] = false;
          }
        } else {
          failed.push(t.label);
        }
      } catch (e) {
        failed.push(`${t.label} (${e.message})`);
      }
    }
  } finally {
    if (btn) btn.disabled = false;
  }

  syncDirtyState();
  if (saved.length > 1 && !failed.length) {
    toast(`Saved: ${saved.join(", ")}`, "ok");
  } else if (failed.length) {
    toast(`Some saves failed: ${failed.join("; ")}`, "err");
  }
  await refreshAll({ silent: true });
}

/* ---------------- Inspector WebSocket ---------------- */
function connectInspectorWs() {
  const proto = location.protocol === "https:" ? "wss:" : "ws:";
  let ws;
  try {
    ws = new WebSocket(`${proto}//${location.host}/ws/inspector`);
  } catch (_e) {
    setTimeout(connectInspectorWs, 3000);
    return;
  }

  ws.onmessage = (ev) => {
    try {
      const msg = JSON.parse(ev.data);
      if (msg) {
        onInspectorEvent?.(msg);
      }
    } catch (_e) {}
  };

  ws.onclose = () => {
    setTimeout(connectInspectorWs, 2500);
  };
}

/* ---------------- Tab Navigation ---------------- */
function activateTab(tabId) {
  const targetPanel = $(`tab-${tabId}`);
  const targetBtn = document.querySelector(`#tabNav .tab[data-tab="${tabId}"]`);
  if (!targetPanel || !targetBtn) return;

  document.querySelectorAll("#tabNav .tab").forEach((b) => b.classList.remove("active"));
  document.querySelectorAll("main.container > .panel").forEach((p) => p.classList.remove("active"));
  targetBtn.classList.add("active");
  targetPanel.classList.add("active");

  try {
    sessionStorage.setItem("spd_active_tab", tabId);
  } catch (_e) {}

  if (tabId === "live") {
    refreshCustomPresetDropdowns();
    loadViewers({ silent: true });
    loadActivity({ silent: true });
  } else if (tabId === "session") {
    loadHeroNameFull();
    loadCustomPoll();
  } else if (tabId === "chat") {
    onChatTabActivated();
  }
}

/* ---------------- Bootstrap ---------------- */
function boot() {
  const ctx = {
    getState,
    refreshAll,
    markDirty,
    openModal,
    closeModal,
  };

  // Modal close handlers
  $("appModalCloseBtn")?.addEventListener("click", closeModal);
  $("appModalOverlay")?.addEventListener("click", (ev) => {
    if (ev.target === $("appModalOverlay")) closeModal();
  });
  document.addEventListener("keydown", (ev) => {
    if (ev.key === "Escape") closeModal();
    if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === "s") {
      if (hasAnyDirty()) {
        ev.preventDefault();
        saveAllDirty();
      }
    }
  });

  // Tab nav clicks
  $("tabNav")?.addEventListener("click", (ev) => {
    const btn = ev.target.closest(".tab");
    if (!btn) return;
    activateTab(btn.dataset.tab);
  });

  // Init all modules
  initTopbar(ctx, { onSaveAll: saveAllDirty });
  initLive(ctx);
  initEconomy(ctx);
  initSession(ctx);

  try { initTuning(ctx); } catch (e) { console.error("initTuning failed:", e); }
  try { initBestiary(ctx); } catch (e) { console.error("initBestiary failed:", e); }
  try { initObsCompanion(ctx); } catch (e) { console.error("initObsCompanion failed:", e); }
  try { initChatOverlayTab(ctx); } catch (e) { console.error("initChatOverlayTab failed:", e); }
  try { initDevDebug(ctx); } catch (e) { console.error("initDevDebug failed:", e); }

  // Restore last active tab
  let savedTab = "live";
  try {
    savedTab = sessionStorage.getItem("spd_active_tab") || "live";
  } catch (_e) {}
  activateTab(savedTab);

  // Warn on unload if unsaved edits exist
  window.addEventListener("beforeunload", (ev) => {
    syncDirtyState();
    if (hasAnyDirty()) {
      ev.preventDefault();
      ev.returnValue = "";
    }
  });

  // 1-second countdown ticker (2x points + free promos + active custom poll)
  setInterval(() => {
    tickTopbarCountdowns();
    tickLiveCountdowns();
    tickEconomyCountdowns();
    tickSessionCountdowns();
  }, 1000);

  // Periodic background state refresh (15s) for connection pills, viewer counts, depth, promos
  setInterval(() => {
    refreshAll({ silent: true, force: false });
  }, 15000);

  // Initial load + Inspector WebSocket
  refreshAll({ force: true });
  loadViewers({ silent: true });
  loadActivity({ silent: true });
  connectInspectorWs();
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", boot);
} else {
  boot();
}
