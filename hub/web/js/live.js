/* Tab 1 — Live Control: Free Promos Strip, Quick Presets, Viewer Points, More Tools Drawer, Live Activity Feed. */
import {
  api,
  toast,
  $,
  escapeHtml,
  escapeAttr,
  formatCountdown,
  formatTs,
  formatPromoKeyLabel,
  SPAWN_SCALE_PRESETS,
  BESTIARY_PRESETS,
  SPAWN_SCALE_STORAGE_KEY,
  BESTIARY_STORAGE_KEY,
  loadLocalPresets,
} from "./api.js";

let _ctx = null;
let _activePromos = [];
let _viewers = [];
let _sortCol = "total";
let _sortDir = "desc";
let _activityKind = "all";
let _activitySearch = "";
let _autoRefreshEnabled = true;
let _autoRefreshSec = 10;
let _autoRefreshTimer = null;
let _viewerSearchDebounce = null;
let _activitySearchDebounce = null;

export function initLive(ctx) {
  _ctx = ctx;
  const root = $("tab-live");
  if (!root) return;

  root.innerHTML = `
    <!-- Active Free Promos Strip -->
    <div id="livePromoStrip" class="promo-strip empty">
      <strong>Free Promos:</strong>
      <div id="livePromoChips" style="display:flex;flex-wrap:wrap;gap:6px;align-items:center;flex:1 1 auto;">
        <span class="muted">No active free promos.</span>
      </div>
      <button type="button" id="liveCancelAllPromosBtn" class="btn btn-xs btn-danger hidden">Cancel All</button>
    </div>

    <!-- Quick Preset Switchers -->
    <div class="grid-2">
      <div class="card">
        <div class="card-header">
          <h2>Spawn Scaling Quick Presets</h2>
          <span id="liveSpawnScaleMeta" class="muted">Live power: —</span>
        </div>
        <div class="ss-toolbar">
          <button type="button" class="btn btn-sm btn-secondary" data-ss-quick="classic" title="Classic lower damage & 1-dmg sewers cap">Classic</button>
          <button type="button" class="btn btn-sm btn-secondary" data-ss-quick="default" title="Balanced 2.0 default scaling">Default</button>
          <button type="button" class="btn btn-sm btn-secondary" data-ss-quick="meaner" title="1.25× power & tougher late mobs">Meaner</button>
          <select id="liveSsCustomSelect" style="min-width:160px;" title="Custom saved Spawn Scaling presets">
            <option value="">Custom preset…</option>
          </select>
          <button type="button" id="liveSsCustomApplyBtn" class="btn btn-sm btn-primary">Apply</button>
        </div>
        <div class="muted">Applies immediately, saves to Hub SQLite, and pushes live to the connected Game WS.</div>
      </div>

      <div class="card">
        <div class="card-header">
          <h2>Bestiary Live Glance &amp; Presets</h2>
          <span id="liveBestiaryZoneBadge" class="badge badge-off">Lv 1</span>
        </div>
        <div id="liveBestiaryGlance" class="kpi-box" style="margin-top:0;">Loading bestiary…</div>
        <div class="ss-toolbar" style="margin-bottom:0;">
          <button type="button" class="btn btn-sm btn-secondary" data-best-quick="default">Default</button>
          <button type="button" class="btn btn-sm btn-secondary" data-best-quick="fast">Fast</button>
          <button type="button" class="btn btn-sm btn-secondary" data-best-quick="slow">Slow</button>
          <select id="liveBestCustomSelect" style="min-width:160px;" title="Custom saved Bestiary presets">
            <option value="">Custom preset…</option>
          </select>
          <button type="button" id="liveBestCustomApplyBtn" class="btn btn-sm btn-primary">Apply</button>
        </div>
      </div>
    </div>

    <!-- Viewer Points & Live Activity -->
    <div class="grid-2" style="grid-template-columns: minmax(520px, 1.35fr) minmax(380px, 1fr);">
      <!-- Viewer Points Card -->
      <div class="card">
        <div class="card-header">
          <h2>Viewer Points <span id="liveViewerCount" class="muted">(0)</span></h2>
          <div style="display:flex;align-items:center;gap:8px;">
            <label class="checkbox-label" title="Auto-refresh viewers & activity">
              <input type="checkbox" id="liveAutoRefreshChk" checked />
              Auto
            </label>
            <select id="liveAutoRefreshSec" class="input-xs" title="Auto-refresh interval">
              <option value="5">5s</option>
              <option value="10" selected>10s</option>
              <option value="30">30s</option>
            </select>
            <button type="button" id="liveReloadViewersBtn" class="btn btn-xs btn-secondary">Reload</button>
          </div>
        </div>

        <div class="toolbar">
          <input type="search" id="liveViewerSearch" placeholder="Search or type new username…" style="flex:1 1 180px;" />
          <select id="liveViewerPlatform">
            <option value="">All Platforms</option>
            <option value="twitch">Twitch</option>
            <option value="youtube">YouTube</option>
            <option value="tiktok">TikTok</option>
            <option value="global">Global / Legacy</option>
          </select>
        </div>

        <!-- Quick Add / Set Bar -->
        <div class="toolbar" style="padding:8px;background:var(--bg-deep);border:1px solid var(--border);border-radius:var(--radius-sm);">
          <input type="text" id="liveQuickUser" placeholder="Username (or search box)" style="flex:1 1 130px;" />
          <select id="liveQuickPlatform" class="input-sm">
            <option value="twitch">twitch</option>
            <option value="youtube">youtube</option>
            <option value="tiktok">tiktok</option>
          </select>
          <input type="number" id="liveQuickChat" placeholder="Chat" class="input-xs" title="Chat points amount or delta" />
          <input type="number" id="liveQuickDonor" placeholder="Donor" class="input-xs" title="Donor points amount or delta" />
          <button type="button" id="liveQuickAddBtn" class="btn btn-xs btn-primary" title="Add delta to viewer">Add ±</button>
          <button type="button" id="liveQuickSetBtn" class="btn btn-xs btn-secondary" title="Set exact point balances">Set</button>
        </div>

        <div class="table-wrap">
          <table class="data-table" id="liveViewersTable">
            <thead>
              <tr>
                <th class="sortable" data-sort="platform">Platform</th>
                <th class="sortable" data-sort="username">Username</th>
                <th class="sortable" data-sort="chat_points">Chat Pts</th>
                <th class="sortable" data-sort="donor_points">Donor Pts</th>
                <th class="sortable sort-desc" data-sort="total">Total</th>
                <th class="sortable" data-sort="last_activity_ts">Last Active</th>
                <th></th>
              </tr>
            </thead>
            <tbody id="liveViewersBody">
              <tr><td colspan="7" class="muted">Loading viewers…</td></tr>
            </tbody>
          </table>
        </div>

        <!-- Collapsible More Tools Drawer -->
        <div class="drawer" id="liveMoreToolsDrawer">
          <button type="button" class="drawer-toggle" id="liveMoreToolsToggle">
            <span>More Viewer Tools (Chat→Donor, Undo, Clear, Prune, CSV, CPR)</span>
            <span id="liveMoreToolsChevron">▸</span>
          </button>
          <div class="drawer-body">
            <!-- Chat -> Donor + Undo -->
            <div class="drawer-section">
              <div class="toolbar" style="margin:0;">
                <label class="inline-label">Chat → Donor %
                  <input type="number" id="toolC2dPct" min="1" max="100" value="10" class="input-xs" />
                </label>
                <button type="button" id="toolC2dBtn" class="btn btn-xs btn-primary">Convert All</button>
                <span style="flex:1 1 auto;"></span>
                <button type="button" id="toolUndoBtn" class="btn btn-xs btn-secondary" disabled>Undo</button>
                <span id="toolUndoMeta" class="muted">No undo snapshot</span>
              </div>
            </div>

            <!-- Clear Chat / Donor & Prune -->
            <div class="drawer-section">
              <div class="toolbar" style="margin:0 0 8px;">
                <button type="button" id="toolClearChatBtn" class="btn btn-xs btn-danger">Clear All Chat Pts…</button>
                <button type="button" id="toolClearDonorBtn" class="btn btn-xs btn-danger">Clear All Donor Pts…</button>
              </div>
              <div class="toolbar" style="margin:0;">
                <label class="inline-label">Prune inactive ≥
                  <input type="number" id="toolPruneDays" min="1" value="60" class="input-xs" /> days
                </label>
                <label class="inline-label">Donor &lt;
                  <input type="number" id="toolPruneDonorBelow" min="0" value="1" class="input-xs" />
                </label>
                <label class="inline-label">Max chat
                  <input type="number" id="toolPruneMaxChat" min="0" placeholder="any" class="input-xs" />
                </label>
                <button type="button" id="toolPruneBtn" class="btn btn-xs btn-danger">Prune…</button>
              </div>
            </div>

            <!-- CSV Export / Import -->
            <div class="drawer-section">
              <div class="toolbar" style="margin:0;">
                <button type="button" id="toolExportCsvBtn" class="btn btn-xs btn-secondary">Export CSV</button>
                <button type="button" id="toolImportCsvBtn" class="btn btn-xs btn-secondary">Import CSV…</button>
              </div>
            </div>

            <!-- Manual CPR Convert -->
            <div class="drawer-section">
              <div class="toolbar" style="margin:0;">
                <span class="muted" style="font-weight:600;">Manual CPR:</span>
                <input type="text" id="toolCprUser" placeholder="Username" class="input-sm" />
                <select id="toolCprPlatform" class="input-xs">
                  <option value="twitch">twitch</option>
                  <option value="youtube">youtube</option>
                  <option value="tiktok">tiktok</option>
                </select>
                <input type="number" id="toolCprPoints" min="1" placeholder="Channel pts" class="input-sm" />
                <input type="number" id="toolCprDonor" min="0" placeholder="Donor (auto ÷20)" class="input-sm" />
                <button type="button" id="toolCprBtn" class="btn btn-xs btn-primary">Convert</button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Live Activity Feed Card -->
      <div class="card">
        <div class="card-header">
          <h2>Live Activity Feed</h2>
          <button type="button" id="liveReloadActivityBtn" class="btn btn-xs btn-secondary">Reload</button>
        </div>
        <div class="toolbar">
          <div class="subtabs" id="liveActivityKindBar" style="margin:0;padding:0;border:none;">
            <button type="button" class="subtab active" data-kind="all">All</button>
            <button type="button" class="subtab" data-kind="spend">Spend</button>
            <button type="button" class="subtab" data-kind="summon">Summon</button>
            <button type="button" class="subtab" data-kind="failed">Failed</button>
          </div>
          <input type="search" id="liveActivitySearch" placeholder="Filter user/command…" style="flex:1 1 130px;" />
        </div>
        <div id="liveActivityFeed" class="activity-feed">
          <div class="muted" style="padding:8px;">Loading activity…</div>
        </div>
      </div>
    </div>
  `;

  bindLiveEvents();
  refreshCustomPresetDropdowns();
  startAutoRefreshLoop();
}

function bindLiveEvents() {
  // Promo cancel all & delegated per-chip cancel
  $("liveCancelAllPromosBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/promos/cancel-all", { method: "POST" });
      toast("Cancelled all free promos", "info");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Cancel failed: " + e.message, "err");
    }
  });

  $("livePromoChips")?.addEventListener("click", async (ev) => {
    const btn = ev.target.closest("[data-cancel-promo]");
    if (!btn) return;
    const key = btn.dataset.cancelPromo;
    try {
      await api(`/api/admin/promos/free/${encodeURIComponent(key)}`, { method: "DELETE" });
      toast(`Cancelled free promo: ${formatPromoKeyLabel(key)}`, "info");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Cancel promo failed: " + e.message, "err");
    }
  });

  // Spawn Scaling quick presets
  document.querySelectorAll("[data-ss-quick]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const name = btn.dataset.ssQuick;
      const preset = SPAWN_SCALE_PRESETS[name];
      if (!preset) return;
      await applyQuickSpawnScale(preset, name);
    });
  });

  $("liveSsCustomApplyBtn")?.addEventListener("click", async () => {
    const idx = $("liveSsCustomSelect")?.value;
    if (idx === "" || idx == null) return toast("Select a custom Spawn Scaling preset first", "info");
    const list = loadLocalPresets(SPAWN_SCALE_STORAGE_KEY);
    const entry = list[Number(idx)];
    if (!entry || !entry.data) return toast("Preset not found", "err");
    await applyQuickSpawnScale(entry.data, entry.name || "Custom");
  });

  // Bestiary quick presets
  document.querySelectorAll("[data-best-quick]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const name = btn.dataset.bestQuick;
      const preset = BESTIARY_PRESETS[name];
      if (!preset) return;
      await applyQuickBestiary(preset, name);
    });
  });

  $("liveBestCustomApplyBtn")?.addEventListener("click", async () => {
    const idx = $("liveBestCustomSelect")?.value;
    if (idx === "" || idx == null) return toast("Select a custom Bestiary preset first", "info");
    const list = loadLocalPresets(BESTIARY_STORAGE_KEY);
    const entry = list[Number(idx)];
    if (!entry || !entry.data) return toast("Preset not found", "err");
    await applyQuickBestiary(entry.data, entry.name || "Custom");
  });

  // Auto-refresh controls
  $("liveAutoRefreshChk")?.addEventListener("change", (ev) => {
    _autoRefreshEnabled = !!ev.target.checked;
    startAutoRefreshLoop();
  });
  $("liveAutoRefreshSec")?.addEventListener("change", (ev) => {
    _autoRefreshSec = Math.max(3, parseInt(ev.target.value, 10) || 10);
    startAutoRefreshLoop();
  });
  $("liveReloadViewersBtn")?.addEventListener("click", () => loadViewers());

  // Viewer search & filter
  $("liveViewerSearch")?.addEventListener("input", () => {
    clearTimeout(_viewerSearchDebounce);
    _viewerSearchDebounce = setTimeout(() => loadViewers(), 220);
  });
  $("liveViewerPlatform")?.addEventListener("change", () => loadViewers());

  // Sortable table headers
  document.querySelectorAll("#liveViewersTable th.sortable").forEach((th) => {
    th.addEventListener("click", () => {
      const col = th.dataset.sort;
      if (_sortCol === col) {
        _sortDir = _sortDir === "asc" ? "desc" : "asc";
      } else {
        _sortCol = col;
        _sortDir = col === "username" || col === "platform" ? "asc" : "desc";
      }
      updateSortHeaderClasses();
      renderViewersTable();
    });
  });

  // Quick Add / Set viewer points
  async function handleQuickAdjust(mode) {
    const username = ($("liveQuickUser")?.value || "").trim() || ($("liveViewerSearch")?.value || "").trim();
    if (!username) return toast("Enter a username first", "err");
    const platform = $("liveQuickPlatform")?.value || "twitch";
    const rawChat = $("liveQuickChat")?.value.trim();
    const rawDonor = $("liveQuickDonor")?.value.trim();
    if (rawChat === "" && rawDonor === "") {
      return toast("Enter a Chat or Donor point value", "err");
    }
    const body = { username, platform };
    if (mode === "add") {
      if (rawChat !== "") body.chat_delta = parseInt(rawChat, 10) || 0;
      if (rawDonor !== "") body.donor_delta = parseInt(rawDonor, 10) || 0;
    } else {
      if (rawChat !== "") body.chat_points = Math.max(0, parseInt(rawChat, 10) || 0);
      if (rawDonor !== "") body.donor_points = Math.max(0, parseInt(rawDonor, 10) || 0);
    }
    try {
      await api("/api/admin/viewers/adjust", { method: "POST", body: JSON.stringify(body) });
      toast(`${mode === "add" ? "Adjusted" : "Set"} points for ${username}`, "ok");
      $("liveQuickChat").value = "";
      $("liveQuickDonor").value = "";
      await loadViewers();
    } catch (e) {
      toast("Viewer update failed: " + e.message, "err");
    }
  }

  $("liveQuickAddBtn")?.addEventListener("click", () => handleQuickAdjust("add"));
  $("liveQuickSetBtn")?.addEventListener("click", () => handleQuickAdjust("set"));

  // Inline viewer row Save button & Enter key
  const tbody = $("liveViewersBody");
  if (tbody) {
    tbody.addEventListener("click", async (ev) => {
      const btn = ev.target.closest("[data-save-viewer]");
      if (!btn) return;
      const tr = btn.closest("tr");
      if (tr) await saveInlineViewerRow(tr);
    });
    tbody.addEventListener("keydown", async (ev) => {
      if (ev.key !== "Enter") return;
      const input = ev.target.closest("input.inline-num");
      if (!input) return;
      const tr = input.closest("tr");
      if (tr) await saveInlineViewerRow(tr);
    });
  }

  // More Tools Drawer toggle
  $("liveMoreToolsToggle")?.addEventListener("click", () => {
    const drawer = $("liveMoreToolsDrawer");
    const open = drawer.classList.toggle("open");
    $("liveMoreToolsChevron").textContent = open ? "▾" : "▸";
  });

  // Chat -> Donor %
  $("toolC2dBtn")?.addEventListener("click", async () => {
    const pct = Math.max(1, Math.min(100, parseInt($("toolC2dPct")?.value || "10", 10) || 10));
    try {
      const res = await api("/api/admin/viewers/chat-to-donor", {
        method: "POST",
        body: JSON.stringify({ percent: pct }),
      });
      toast(`Converted ${pct}% chat→donor (${res.affected || 0} viewers, +${res.converted_total || 0} donor)`, "ok");
      await _ctx.refreshAll();
      await loadViewers();
    } catch (e) {
      toast("Chat→Donor failed: " + e.message, "err");
    }
  });

  // Undo
  $("toolUndoBtn")?.addEventListener("click", async () => {
    try {
      const res = await api("/api/admin/viewers/undo", { method: "POST" });
      toast(`Restored ${res.restored_count || 0} viewers (${res.label || "snapshot"})`, "ok");
      await _ctx.refreshAll();
      await loadViewers();
    } catch (e) {
      toast("Undo failed: " + e.message, "err");
    }
  });

  // Clear Chat (with modal)
  $("toolClearChatBtn")?.addEventListener("click", () => {
    _ctx.openModal({
      title: "Clear All Chat Points",
      bodyHtml: `<p>Zero out <strong>Chat Points</strong> for <strong>all</strong> viewers?</p><p class="muted">An undo snapshot will be saved automatically before clearing.</p>`,
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Clear Chat Points",
          cls: "btn-danger",
          onClick: async () => {
            _ctx.closeModal();
            try {
              const res = await api("/api/admin/viewers/clear-chat", { method: "POST" });
              toast(`Cleared chat points (${res.affected || 0} viewers)`, "ok");
              await _ctx.refreshAll();
              await loadViewers();
            } catch (e) {
              toast("Clear chat failed: " + e.message, "err");
            }
          },
        },
      ],
    });
  });

  // Clear Donor (with modal)
  $("toolClearDonorBtn")?.addEventListener("click", () => {
    _ctx.openModal({
      title: "Clear All Donor Points",
      bodyHtml: `<p class="text-danger"><strong>Warning:</strong> Zero out <strong>Donor Points</strong> for <strong>all</strong> viewers?</p><p class="muted">An undo snapshot will be saved automatically before clearing.</p>`,
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Clear Donor Points",
          cls: "btn-danger",
          onClick: async () => {
            _ctx.closeModal();
            try {
              const res = await api("/api/admin/viewers/clear-donor", { method: "POST" });
              toast(`Cleared donor points (${res.affected || 0} viewers)`, "ok");
              await _ctx.refreshAll();
              await loadViewers();
            } catch (e) {
              toast("Clear donor failed: " + e.message, "err");
            }
          },
        },
      ],
    });
  });

  // Prune Inactive (with modal)
  $("toolPruneBtn")?.addEventListener("click", () => {
    const days = Math.max(1, parseInt($("toolPruneDays")?.value || "60", 10) || 60);
    const donorBelow = Math.max(0, parseInt($("toolPruneDonorBelow")?.value || "1", 10) || 0);
    const rawMaxChat = ($("toolPruneMaxChat")?.value || "").trim();
    const maxChat = rawMaxChat === "" ? null : Math.max(0, parseInt(rawMaxChat, 10) || 0);
    _ctx.openModal({
      title: "Prune Inactive Viewers",
      bodyHtml: `<p>Delete viewers inactive for at least <strong>${days} days</strong> with Donor Pts &lt; <strong>${donorBelow}</strong>${maxChat !== null ? ` and Chat Pts ≤ <strong>${maxChat}</strong>` : ""}?</p><p class="muted">An undo snapshot will be saved automatically.</p>`,
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Prune Viewers",
          cls: "btn-danger",
          onClick: async () => {
            _ctx.closeModal();
            try {
              const payload = { inactive_days: days, donor_below: donorBelow };
              if (maxChat !== null) payload.max_chat_only = maxChat;
              const res = await api("/api/admin/viewers/prune", {
                method: "POST",
                body: JSON.stringify(payload),
              });
              toast(`Pruned ${res.removed || 0} inactive viewers`, "ok");
              await _ctx.refreshAll();
              await loadViewers();
            } catch (e) {
              toast("Prune failed: " + e.message, "err");
            }
          },
        },
      ],
    });
  });

  // CSV Export
  $("toolExportCsvBtn")?.addEventListener("click", () => {
    window.location.href = "/api/admin/viewers/export-csv";
  });

  // CSV Import modal (Merge / Replace)
  $("toolImportCsvBtn")?.addEventListener("click", () => {
    _ctx.openModal({
      title: "Import Viewers CSV",
      bodyHtml: `
        <p class="muted" style="margin-top:0;">Expected columns: <code>platform,username,chat_points,donor_points,last_activity_ts,total_summons,sprint_xp</code></p>
        <div style="margin-bottom:8px;">
          <input type="file" id="modalCsvFileInput" accept=".csv,text/csv" />
        </div>
        <textarea id="modalCsvText" class="code-area" rows="8" placeholder="Paste CSV content here or choose a .csv file above…"></textarea>
        <div class="toolbar" style="margin-top:8px;">
          <label class="checkbox-label">
            <input type="radio" name="modalCsvMode" value="merge" checked />
            <strong>Merge</strong> (add/update matching viewers)
          </label>
          <label class="checkbox-label">
            <input type="radio" name="modalCsvMode" value="replace" />
            <strong class="text-danger">Replace</strong> (wipe existing viewers first)
          </label>
        </div>
      `,
      onMount: () => {
        $("modalCsvFileInput")?.addEventListener("change", (ev) => {
          const file = ev.target.files?.[0];
          if (!file) return;
          const reader = new FileReader();
          reader.onload = () => {
            const ta = $("modalCsvText");
            if (ta) ta.value = String(reader.result || "");
          };
          reader.readAsText(file);
        });
      },
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Import CSV",
          cls: "btn-primary",
          onClick: async () => {
            const csvText = ($("modalCsvText")?.value || "").trim();
            if (!csvText) return toast("Paste or load a CSV file first", "err");
            const mode = document.querySelector('input[name="modalCsvMode"]:checked')?.value || "merge";
            _ctx.closeModal();
            try {
              const res = await api("/api/admin/viewers/import-csv", {
                method: "POST",
                body: JSON.stringify({ csv_text: csvText, mode }),
              });
              toast(`Imported ${res.imported || 0} viewers (${res.mode || mode})`, "ok");
              await _ctx.refreshAll();
              await loadViewers();
            } catch (e) {
              toast("CSV import failed: " + e.message, "err");
            }
          },
        },
      ],
    });
  });

  // Manual CPR Convert
  $("toolCprBtn")?.addEventListener("click", async () => {
    const username = ($("toolCprUser")?.value || "").trim();
    const platform = $("toolCprPlatform")?.value || "twitch";
    const cp = parseInt($("toolCprPoints")?.value || "0", 10) || 0;
    const rawDonor = ($("toolCprDonor")?.value || "").trim();
    const donorPts = rawDonor === "" ? 0 : Math.max(0, parseInt(rawDonor, 10) || 0);
    if (!username) return toast("Enter a username for CPR convert", "err");
    if (cp <= 0 && donorPts <= 0) return toast("Enter channel points or donor points", "err");
    try {
      const res = await api("/api/admin/viewers/cpr-convert", {
        method: "POST",
        body: JSON.stringify({ username, platform, channel_points: cp, donor_points: donorPts }),
      });
      toast(`CPR converted for ${username}: +${res.donor_added || 0} donor pts`, "ok");
      $("toolCprPoints").value = "";
      $("toolCprDonor").value = "";
      await loadViewers();
    } catch (e) {
      toast("CPR convert failed: " + e.message, "err");
    }
  });

  // Activity filter controls
  $("liveActivityKindBar")?.addEventListener("click", (ev) => {
    const btn = ev.target.closest(".subtab");
    if (!btn) return;
    $("liveActivityKindBar").querySelectorAll(".subtab").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    _activityKind = btn.dataset.kind || "all";
    loadActivity();
  });

  $("liveActivitySearch")?.addEventListener("input", (ev) => {
    _activitySearch = ev.target.value.trim();
    clearTimeout(_activitySearchDebounce);
    _activitySearchDebounce = setTimeout(() => loadActivity(), 220);
  });

  $("liveReloadActivityBtn")?.addEventListener("click", () => loadActivity());

  // Delegated Activity Refund click
  $("liveActivityFeed")?.addEventListener("click", async (ev) => {
    const btn = ev.target.closest("[data-refund-id]");
    if (!btn || btn.disabled) return;
    const id = btn.dataset.refundId;
    btn.disabled = true;
    try {
      const res = await api(`/api/admin/activity/${encodeURIComponent(id)}/refund`, { method: "POST" });
      toast(
        `Refunded #${id} (+${res.refunded_chat || 0} chat, +${res.refunded_donor || 0} donor)`,
        "ok"
      );
      await loadActivity();
      await loadViewers();
    } catch (e) {
      toast("Refund failed: " + e.message, "err");
      btn.disabled = false;
    }
  });
}

async function saveInlineViewerRow(tr) {
  const platform = tr.dataset.platform;
  const username = tr.dataset.username;
  const chatInput = tr.querySelector('input[data-field="chat"]');
  const donorInput = tr.querySelector('input[data-field="donor"]');
  const chat_points = Math.max(0, parseInt(chatInput?.value || "0", 10) || 0);
  const donor_points = Math.max(0, parseInt(donorInput?.value || "0", 10) || 0);
  try {
    await api("/api/admin/viewers/adjust", {
      method: "POST",
      body: JSON.stringify({ platform, username, chat_points, donor_points }),
    });
    toast(`Saved ${username} (${chat_points} chat / ${donor_points} donor)`, "ok");
    await loadViewers();
  } catch (e) {
    toast("Save failed: " + e.message, "err");
  }
}

async function applyQuickSpawnScale(presetObj, label) {
  try {
    const current = (_ctx.getState()?.economy_config?.spawn_scale) || {};
    const merged = { ...current, ...presetObj };
    await api("/api/admin/economy", {
      method: "PUT",
      body: JSON.stringify({ spawn_scale: merged }),
    });
    toast(`Applied Spawn Scaling preset: ${label}`, "ok");
    await _ctx.refreshAll();
  } catch (e) {
    toast("Failed to apply Spawn Scaling preset: " + e.message, "err");
  }
}

async function applyQuickBestiary(presetObj, label) {
  try {
    const current = _ctx.getState()?.bestiary_config || {};
    const incoming = JSON.parse(JSON.stringify(presetObj));
    const merged = { ...current, ...incoming };
    merged.soft_floor = { ...(current.soft_floor || {}), ...(incoming.soft_floor || {}) };
    if (Array.isArray(current.soft_floor?.exclude_users)) {
      merged.soft_floor.exclude_users = current.soft_floor.exclude_users.slice();
    }
    merged.shatter_event = { ...(current.shatter_event || {}), ...(incoming.shatter_event || {}) };
    if (incoming.shatter_event?.sidecar_chance_by_level) {
      merged.shatter_event.sidecar_chance_by_level = { ...incoming.shatter_event.sidecar_chance_by_level };
    }
    const curLevels = Array.isArray(current.levels) ? current.levels : [];
    if (Array.isArray(incoming.levels)) {
      merged.levels = incoming.levels.map((pl) => {
        const cur = curLevels.find((l) => l.level === pl.level) || {};
        return {
          ...cur,
          ...pl,
          zone: cur.zone && String(cur.zone).trim() ? cur.zone : pl.zone,
          monsters: Array.isArray(cur.monsters) && cur.monsters.length ? cur.monsters.slice() : (pl.monsters || []).slice(),
        };
      });
    }
    await api("/api/admin/bestiary/config", {
      method: "PUT",
      body: JSON.stringify(merged),
    });
    toast(`Applied Bestiary preset: ${label}`, "ok");
    await _ctx.refreshAll();
  } catch (e) {
    toast("Failed to apply Bestiary preset: " + e.message, "err");
  }
}

export function refreshCustomPresetDropdowns() {
  const ssSel = $("liveSsCustomSelect");
  if (ssSel) {
    const list = loadLocalPresets(SPAWN_SCALE_STORAGE_KEY);
    ssSel.innerHTML =
      `<option value="">Custom preset…</option>` +
      list.map((p, i) => `<option value="${i}">${escapeHtml(p.name || `Preset ${i + 1}`)}</option>`).join("");
  }
  const bestSel = $("liveBestCustomSelect");
  if (bestSel) {
    const list = loadLocalPresets(BESTIARY_STORAGE_KEY);
    bestSel.innerHTML =
      `<option value="">Custom preset…</option>` +
      list.map((p, i) => `<option value="${i}">${escapeHtml(p.name || `Preset ${i + 1}`)}</option>`).join("");
  }
}

export function renderLive(state) {
  if (!state) return;

  // Free promos
  _activePromos = Array.isArray(state.promos?.active) ? state.promos.active.slice() : [];
  tickLiveCountdowns();

  // Spawn Scaling summary
  const ss = state.economy_config?.spawn_scale || {};
  const ssMeta = $("liveSpawnScaleMeta");
  if (ssMeta) {
    const pwr = ss.overall_power ?? 1;
    const cap = ss.sewers_one_damage_cap ? "1-dmg cap ON" : "normal sewers";
    ssMeta.textContent = `Power: ${pwr}× · ${cap}`;
  }

  // Bestiary glance
  const b = state.bestiary || {};
  const sprint = b.sprint || {};
  const heat = b.heat || {};
  const zoneBadge = $("liveBestiaryZoneBadge");
  if (zoneBadge) {
    zoneBadge.textContent = `Lv ${b.level || 1} — ${b.zone || "Sewers"}`;
    zoneBadge.className = "badge badge-on";
  }
  const glance = $("liveBestiaryGlance");
  if (glance) {
    const barXp = Number(b.bar_xp || 0);
    const barThresh = Number(b.bar_threshold || 0);
    const pct = barThresh > 0 ? Math.min(100, Math.round((barXp / barThresh) * 100)) : 0;
    glance.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:center;">
        <span><strong>Bar XP:</strong> ${barXp} / ${barThresh} (${pct}%)</span>
        <span class="muted">Hall of Fame: ${(b.hall_of_fame || []).length}</span>
      </div>
      <div class="progress-track"><div class="progress-fill" style="width:${pct}%"></div></div>
      <div class="muted">
        Sprint: <strong>${sprint.has_leader ? `${escapeHtml(sprint.username)} (${sprint.xp} XP)` : "None"}</strong>
        &nbsp;·&nbsp;
        Heat (2×): <strong>${heat.has_leader ? `${escapeHtml(heat.username)} (${heat.xp} XP)` : "None"}</strong>
      </div>
    `;
  }

  // Viewer undo meta
  const undo = state.viewer_undo_meta || {};
  const undoBtn = $("toolUndoBtn");
  const undoMeta = $("toolUndoMeta");
  if (undoBtn && undoMeta) {
    const avail = Boolean(undo.available);
    undoBtn.disabled = !avail;
    if (avail) {
      undoMeta.textContent = `${undo.label || "Last bulk op"} (${undo.count || 0} rows @ ${formatTs(undo.ts)})`;
    } else {
      undoMeta.textContent = "No undo snapshot";
    }
  }

  refreshCustomPresetDropdowns();
}

export function tickLiveCountdowns() {
  const strip = $("livePromoStrip");
  const chipsEl = $("livePromoChips");
  const cancelAllBtn = $("liveCancelAllPromosBtn");
  if (!strip || !chipsEl) return;

  const now = Math.floor(Date.now() / 1000);
  const live = _activePromos.filter((p) => Number(p.end_ts) > now);
  if (!live.length) {
    strip.classList.add("empty");
    chipsEl.innerHTML = `<span class="muted">No active free promos.</span>`;
    cancelAllBtn?.classList.add("hidden");
    return;
  }

  strip.classList.remove("empty");
  cancelAllBtn?.classList.remove("hidden");
  chipsEl.innerHTML = live
    .map((p) => {
      const rem = Math.max(0, Number(p.end_ts) - now);
      const label = formatPromoKeyLabel(p.key);
      return `
        <span class="promo-chip">
          <span>${escapeHtml(label)}</span>
          <span class="promo-countdown">${formatCountdown(rem)}</span>
          <button type="button" class="promo-chip-cancel" data-cancel-promo="${escapeAttr(p.key)}" title="Cancel free promo">×</button>
        </span>
      `;
    })
    .join("");
}

export async function loadViewers({ silent = false } = {}) {
  // Avoid clobbering inline edits while user is actively typing in the table
  const activeEl = document.activeElement;
  if (silent && activeEl && activeEl.closest && activeEl.closest("#liveViewersBody")) {
    return;
  }
  try {
    const q = encodeURIComponent(($("liveViewerSearch")?.value || "").trim());
    const p = encodeURIComponent($("liveViewerPlatform")?.value || "");
    const data = await api(`/api/admin/viewers?search=${q}&platform=${p}&limit=500`);
    _viewers = Array.isArray(data.viewers) ? data.viewers : [];
    renderViewersTable();
  } catch (e) {
    if (!silent) toast("Failed to load viewers: " + e.message, "err");
  }
}

function updateSortHeaderClasses() {
  document.querySelectorAll("#liveViewersTable th.sortable").forEach((th) => {
    th.classList.remove("sort-asc", "sort-desc");
    if (th.dataset.sort === _sortCol) {
      th.classList.add(_sortDir === "asc" ? "sort-asc" : "sort-desc");
    }
  });
}

function renderViewersTable() {
  const tbody = $("liveViewersBody");
  const countEl = $("liveViewerCount");
  if (countEl) countEl.textContent = `(${_viewers.length})`;
  if (!tbody) return;

  if (!_viewers.length) {
    tbody.innerHTML = `<tr><td colspan="7" class="muted">No matching viewers.</td></tr>`;
    return;
  }

  const mult = _sortDir === "asc" ? 1 : -1;
  const sorted = _viewers.slice().sort((a, b) => {
    if (_sortCol === "username" || _sortCol === "platform") {
      return String(a[_sortCol] || "").localeCompare(String(b[_sortCol] || "")) * mult;
    }
    const val = (row) => {
      if (_sortCol === "total") return Number(row.chat_points || 0) + Number(row.donor_points || 0);
      return Number(row[_sortCol] || 0);
    };
    const diff = val(a) - val(b);
    if (diff !== 0) return diff * mult;
    return String(a.username || "").localeCompare(String(b.username || ""));
  });

  tbody.innerHTML = sorted
    .map((v) => {
      const chat = Number(v.chat_points || 0);
      const donor = Number(v.donor_points || 0);
      const total = chat + donor;
      const plat = String(v.platform || "twitch").toLowerCase();
      return `
        <tr data-platform="${escapeAttr(plat)}" data-username="${escapeAttr(v.username)}">
          <td><span class="plat-badge plat-${escapeAttr(plat)}">${escapeHtml(plat)}</span></td>
          <td><strong>${escapeHtml(v.username)}</strong></td>
          <td><input type="number" min="0" class="inline-num" data-field="chat" value="${chat}" /></td>
          <td><input type="number" min="0" class="inline-num" data-field="donor" value="${donor}" /></td>
          <td class="mono">${total}</td>
          <td class="muted" style="white-space:nowrap;">${escapeHtml(formatTs(v.last_activity_ts))}</td>
          <td><button type="button" class="btn btn-xs btn-secondary" data-save-viewer="1">Save</button></td>
        </tr>
      `;
    })
    .join("");
}

export async function loadActivity({ silent = false } = {}) {
  try {
    const params = new URLSearchParams({
      kind: _activityKind || "all",
      search: _activitySearch || "",
      limit: "100",
    });
    const data = await api(`/api/admin/activity?${params.toString()}`);
    renderActivityFeed(Array.isArray(data.events) ? data.events : []);
  } catch (e) {
    if (!silent) toast("Failed to load activity: " + e.message, "err");
  }
}

function renderActivityFeed(events) {
  const feed = $("liveActivityFeed");
  if (!feed) return;
  if (!events.length) {
    feed.innerHTML = `<div class="muted" style="padding:8px;">No matching activity events.</div>`;
    return;
  }

  feed.innerHTML = events
    .map((ev) => {
      const kind = String(ev.kind || ev.category || "spend").toLowerCase();
      const isFailed = kind === "failed";
      const isSpend = kind === "spend";
      const cost = Number(ev.cost || 0);
      const refunded = Boolean(ev.refunded);
      const canRefund = isSpend && cost > 0 && !refunded;
      const rowCls = [
        "activity-row",
        isFailed ? "activity-failed" : "",
        refunded && isSpend ? "activity-refunded" : "",
      ]
        .filter(Boolean)
        .join(" ");

      let rightHtml = "";
      if (canRefund) {
        rightHtml = `<button type="button" class="btn btn-xs btn-secondary" data-refund-id="${escapeAttr(ev.id)}" title="Refund ${cost} pts to ${escapeAttr(ev.username)}">Refund (${cost})</button>`;
      } else if (refunded && isSpend && cost > 0) {
        rightHtml = `<button type="button" class="btn btn-xs btn-secondary" disabled>Refunded</button>`;
      } else if (isFailed && refunded) {
        rightHtml = `<span class="muted" style="font-size:11px;">Auto-refunded</span>`;
      }

      const plat = String(ev.platform || "").toLowerCase();
      const platHtml = plat ? `<span class="plat-badge plat-${escapeAttr(plat)}">${escapeHtml(plat)}</span>` : "";

      return `
        <div class="${rowCls}">
          <div class="activity-main">
            <span class="activity-time">${escapeHtml(formatTs(ev.ts))}</span>
            <span class="activity-kind kind-${escapeAttr(kind)}">${escapeHtml(kind)}</span>
            ${platHtml}
            ${ev.username ? `<strong>${escapeHtml(ev.username)}</strong>` : ""}
            <span>${escapeHtml(ev.summary || ev.event_type || "")}</span>
          </div>
          <div>${rightHtml}</div>
        </div>
      `;
    })
    .join("");
}

function startAutoRefreshLoop() {
  if (_autoRefreshTimer) {
    clearInterval(_autoRefreshTimer);
    _autoRefreshTimer = null;
  }
  if (!_autoRefreshEnabled) return;
  _autoRefreshTimer = setInterval(() => {
    // Only auto-poll when Live tab is visible
    const liveTab = $("tab-live");
    if (!liveTab || !liveTab.classList.contains("active")) return;
    loadViewers({ silent: true });
    loadActivity({ silent: true });
  }, _autoRefreshSec * 1000);
}
