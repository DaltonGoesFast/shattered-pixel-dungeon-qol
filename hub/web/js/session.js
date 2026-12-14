/* Tab 5 — Session & Counters: Session lifecycle, Monthly Earnings, Hero Name Poll, Tucked-away Score & 9-Challenge Deaths. */
import { api, toast, $, escapeHtml, escapeAttr, formatTs, formatDuration } from "./api.js";

let _ctx = null;

export function initSession(ctx) {
  _ctx = ctx;
  const root = $("tab-session");
  if (!root) return;

  root.innerHTML = `
    <!-- Session Lifecycle -->
    <div class="card">
      <div class="card-header">
        <h2>Stream Session Lifecycle</h2>
        <div style="display:flex;gap:6px;flex-wrap:wrap;">
          <button type="button" id="sessStartBtn" class="btn btn-sm btn-primary" title="Clear per-stream fard/first-words/summon/bestiary session">Stream Started / Reset</button>
          <button type="button" id="sessScheduleEndBtn" class="btn btn-sm btn-secondary" title="Schedule debounced stream-end auto-bank">Schedule Stream End</button>
          <button type="button" id="sessForceEndBtn" class="btn btn-sm btn-danger" title="Immediately auto-bank chat pts and wipe chat">Force End Now…</button>
        </div>
      </div>
      <p class="muted" style="margin:0 0 10px;">
        Stream start resets fard / first-words / summon / bestiary session (keeps viewer points). Stream end auto-banks chat points then wipes chat after the debounce window.
      </p>

      <div class="grid-2" style="margin-bottom:10px;">
        <div class="kpi-box" style="margin:0;">
          <div><span class="muted">Started:</span> <strong id="sessStartedLabel">—</strong></div>
          <div><span class="muted">End Debounce:</span> <strong id="sessPendingLabel">—</strong></div>
        </div>
        <div class="kpi-box" style="margin:0;">
          <div class="toolbar" style="margin:0;">
            <input type="text" id="sessClearUserInput" placeholder="Username to clear…" style="flex:1 1 130px;" />
            <button type="button" id="sessClearFardBtn" class="btn btn-xs btn-secondary">Clear Fard</button>
            <button type="button" id="sessClearFwBtn" class="btn btn-xs btn-secondary">Clear First-Words</button>
          </div>
          <div class="muted" style="margin-top:6px;">Or click <code>×</code> on any user chip below to clear individually.</div>
        </div>
      </div>

      <div class="grid-2" style="margin-bottom:0;">
        <div>
          <h3 style="margin-top:4px;">Fard Used (<span id="sessFardCount">0</span>)</h3>
          <div id="sessFardList" class="chip-list"><span class="muted">None this session.</span></div>
        </div>
        <div>
          <h3 style="margin-top:4px;">First Words (<span id="sessFwCount">0</span>)</h3>
          <div id="sessFwList" class="chip-list"><span class="muted">None this session.</span></div>
        </div>
      </div>
    </div>

    <!-- Monthly Earnings & Hero Name Poll -->
    <div class="grid-2">
      <!-- Monthly Earnings -->
      <div class="card">
        <div class="card-header">
          <h2>Monthly Earnings</h2>
          <button type="button" id="earnResetMonthBtn" class="btn btn-xs btn-danger">Reset Month…</button>
        </div>
        <div id="earnSummaryBox" class="kpi-box">Loading earnings…</div>
        <div class="toolbar">
          <label class="inline-label">Goal (cents)
            <input type="number" id="earnGoalCents" min="0" step="100" value="10000" class="input-sm" />
          </label>
          <button type="button" id="earnSetGoalBtn" class="btn btn-xs btn-secondary">Set Goal</button>
        </div>
        <div class="toolbar">
          <input type="text" id="earnManualDonor" placeholder="Donor name" style="flex:1 1 130px;" />
          <input type="number" id="earnManualCents" placeholder="Cents (e.g. 500)" class="input-sm" />
          <button type="button" id="earnAddManualBtn" class="btn btn-xs btn-primary">Add Manual</button>
        </div>
        <h3>Top Donors</h3>
        <div id="earnTopDonors" class="list-box"><span class="muted">No donors yet this month.</span></div>
      </div>

      <!-- Hero Name Poll -->
      <div class="card">
        <div class="card-header">
          <h2>Hero Name Poll</h2>
          <button type="button" id="heroRefreshBtn" class="btn btn-xs btn-secondary">Reload Pot</button>
        </div>
        <div id="heroSummaryBox" class="kpi-box">Loading hero name state…</div>
        <div class="toolbar">
          <button type="button" id="heroStartPollBtn" class="btn btn-sm btn-secondary">Start Poll (4 Random)</button>
          <button type="button" id="heroFinalizePollBtn" class="btn btn-sm btn-primary">Finalize Poll</button>
        </div>

        <details class="drawer" style="margin-top:10px;padding:8px 10px;">
          <summary style="cursor:pointer;font-weight:600;color:var(--muted);">Name Blocklist</summary>
          <div style="margin-top:8px;">
            <textarea id="heroBlocklistInput" class="code-area" rows="4" placeholder="One blocked word per line or comma-separated…"></textarea>
            <div class="actions-row" style="margin-bottom:0;">
              <button type="button" id="heroSaveBlocklistBtn" class="btn btn-xs btn-primary">Save Blocklist</button>
            </div>
          </div>
        </details>
      </div>
    </div>

    <!-- Tucked-away Counters: 9-Challenge Deaths & Streamer vs Chat Score -->
    <div class="drawer" id="sessCountersDrawer">
      <button type="button" class="drawer-toggle" id="sessCountersToggle">
        <span>Counters — 9-Challenge Deaths, Total Fards &amp; Streamer vs Chat Score</span>
        <span id="sessCountersChevron">▸</span>
      </button>
      <div class="drawer-body">
        <div class="grid-2" style="margin-bottom:0;">
          <!-- Streamer vs Chat Score -->
          <div class="card" style="margin-bottom:0;">
            <h2>Streamer vs Chat Score</h2>
            <p class="muted" style="margin:0 0 8px;">Chat +1 on hero death, Streamer +1 on boss slain.</p>
            <div class="form-grid-compact">
              <label>Streamer Label
                <input type="text" id="cntStreamerLabel" value="Streamer" />
              </label>
              <label>Chat Label
                <input type="text" id="cntChatLabel" value="Chat" />
              </label>
              <label>Streamer Score
                <input type="number" id="cntStreamerScore" min="0" value="0" />
              </label>
              <label>Chat Score
                <input type="number" id="cntChatScore" min="0" value="0" />
              </label>
            </div>
            <div class="kpi-box" style="margin-top:10px;">
              <span class="muted">Preview:</span>
              <strong id="cntScorePreview" class="mono text-ok" style="margin-left:6px;">Streamer: 0 | Chat: 0</strong>
            </div>
            <div class="actions-row" style="margin-bottom:0;">
              <button type="button" id="cntSaveScoreBtn" class="btn btn-sm btn-primary">Save Score</button>
              <button type="button" id="cntResetScoreBtn" class="btn btn-sm btn-secondary">Reset 0–0</button>
            </div>
          </div>

          <!-- 9-Challenge Deaths & Fards -->
          <div class="card" style="margin-bottom:0;">
            <h2>9-Challenge Deaths &amp; Fards</h2>
            <p class="muted" style="margin:0 0 8px;">Persistent career count (only true 9-challenge game-over deaths increment it).</p>
            <div class="form-grid-compact">
              <label>9-Challenge Deaths
                <input type="number" id="cntNineDeaths" min="0" value="0" />
              </label>
              <label>Total Fards
                <input type="number" id="cntTotalFard" min="0" value="0" />
              </label>
            </div>
            <div class="actions-row" style="margin-bottom:0;">
              <button type="button" id="cntSaveMiscBtn" class="btn btn-sm btn-primary">Save Counters</button>
              <button type="button" id="cntResetNineDeathsBtn" class="btn btn-sm btn-secondary">Reset Deaths to 1314</button>
            </div>
          </div>
        </div>
      </div>
    </div>
  `;

  bindSessionEvents();
}

function bindSessionEvents() {
  // Session lifecycle buttons
  $("sessStartBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/session/start", { method: "POST" });
      toast("Stream session started / reset", "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Session start failed: " + e.message, "err");
    }
  });

  $("sessScheduleEndBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/session/schedule-end", { method: "POST" });
      toast("Scheduled stream-end debounce", "info");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Schedule end failed: " + e.message, "err");
    }
  });

  $("sessForceEndBtn")?.addEventListener("click", () => {
    _ctx.openModal({
      title: "Force End Session Now",
      bodyHtml: `<p class="text-danger"><strong>Immediately auto-bank chat points and wipe all viewers' chat points?</strong></p><p class="muted">An undo snapshot will be saved automatically before running auto-bank.</p>`,
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Force End Now",
          cls: "btn-danger",
          onClick: async () => {
            _ctx.closeModal();
            try {
              await api("/api/admin/session/force-end", { method: "POST" });
              toast("Session ended and chat points auto-banked", "ok");
              await _ctx.refreshAll();
            } catch (e) {
              toast("Force end failed: " + e.message, "err");
            }
          },
        },
      ],
    });
  });

  // Clear session flags (manual + chip buttons)
  async function clearFlag(flag, username) {
    const clean = String(username || "").trim();
    if (!clean) return toast("Enter a username to clear", "err");
    try {
      const res = await api("/api/admin/session/clear-flag", {
        method: "POST",
        body: JSON.stringify({ flag, username: clean }),
      });
      toast(
        res.removed
          ? `Cleared ${flag} for ${clean}`
          : `${clean} was not in ${flag}`,
        res.removed ? "ok" : "info"
      );
      await _ctx.refreshAll();
    } catch (e) {
      toast("Clear flag failed: " + e.message, "err");
    }
  }

  $("sessClearFardBtn")?.addEventListener("click", () =>
    clearFlag("fard_used", $("sessClearUserInput")?.value)
  );
  $("sessClearFwBtn")?.addEventListener("click", () =>
    clearFlag("first_words", $("sessClearUserInput")?.value)
  );

  $("tab-session")?.addEventListener("click", (ev) => {
    const btn = ev.target.closest("[data-clear-flag]");
    if (!btn) return;
    clearFlag(btn.dataset.clearFlag, btn.dataset.clearUser);
  });

  // Earnings actions
  $("earnSetGoalBtn")?.addEventListener("click", async () => {
    const goal_cents = Math.max(0, parseInt($("earnGoalCents")?.value || "10000", 10) || 0);
    try {
      await api("/api/admin/earnings/config", {
        method: "PUT",
        body: JSON.stringify({ goal_cents }),
      });
      toast(`Updated monthly goal to $${(goal_cents / 100).toFixed(2)}`, "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Set goal failed: " + e.message, "err");
    }
  });

  $("earnAddManualBtn")?.addEventListener("click", async () => {
    const username = ($("earnManualDonor")?.value || "").trim() || "Anonymous";
    const amount_cents = parseInt($("earnManualCents")?.value || "0", 10) || 0;
    if (amount_cents <= 0) return toast("Enter a positive amount in cents", "err");
    try {
      await api("/api/admin/earnings/manual", {
        method: "POST",
        body: JSON.stringify({ username, amount_cents, platform: "manual" }),
      });
      toast(`Added $${(amount_cents / 100).toFixed(2)} from ${username}`, "ok");
      $("earnManualDonor").value = "";
      $("earnManualCents").value = "";
      await _ctx.refreshAll();
    } catch (e) {
      toast("Add manual earning failed: " + e.message, "err");
    }
  });

  $("earnResetMonthBtn")?.addEventListener("click", () => {
    _ctx.openModal({
      title: "Reset Current Earnings Month",
      bodyHtml: `<p class="text-danger">Clear all earnings entries for the active month?</p>`,
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Reset Month",
          cls: "btn-danger",
          onClick: async () => {
            _ctx.closeModal();
            try {
              await api("/api/admin/earnings/reset", { method: "POST", body: "{}" });
              toast("Reset monthly earnings", "ok");
              await _ctx.refreshAll();
            } catch (e) {
              toast("Reset month failed: " + e.message, "err");
            }
          },
        },
      ],
    });
  });

  // Hero name poll
  $("heroRefreshBtn")?.addEventListener("click", () => loadHeroNameFull());
  $("heroStartPollBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/hero-name/poll/start", { method: "POST" });
      toast("Hero name poll started!", "ok");
      await _ctx.refreshAll();
      await loadHeroNameFull();
    } catch (e) {
      toast(e.message, "err");
    }
  });
  $("heroFinalizePollBtn")?.addEventListener("click", async () => {
    try {
      const res = await api("/api/admin/hero-name/poll/finalize", { method: "POST" });
      toast(`Hero named: ${(res.data && res.data.winner) || "done"}`, "ok");
      await _ctx.refreshAll();
      await loadHeroNameFull();
    } catch (e) {
      toast(e.message, "err");
    }
  });
  $("heroSaveBlocklistBtn")?.addEventListener("click", async () => {
    const raw = $("heroBlocklistInput")?.value || "";
    const words = raw
      .split(/[\n,]+/)
      .map((w) => w.trim().toLowerCase())
      .filter(Boolean);
    try {
      await api("/api/admin/hero-name/blocklist", {
        method: "PUT",
        body: JSON.stringify({ blocklist: words }),
      });
      toast(`Saved blocklist (${words.length} words)`, "ok");
      await loadHeroNameFull();
    } catch (e) {
      toast("Save blocklist failed: " + e.message, "err");
    }
  });

  // Tucked-away Counters drawer toggle
  $("sessCountersToggle")?.addEventListener("click", () => {
    const drawer = $("sessCountersDrawer");
    const open = drawer.classList.toggle("open");
    $("sessCountersChevron").textContent = open ? "▾" : "▸";
  });

  // Live Score preview updates
  ["cntStreamerLabel", "cntChatLabel", "cntStreamerScore", "cntChatScore"].forEach((id) => {
    $(id)?.addEventListener("input", updateScorePreview);
  });

  $("cntSaveScoreBtn")?.addEventListener("click", async () => {
    const streamer_label = ($("cntStreamerLabel")?.value || "").trim() || "Streamer";
    const chat_label = ($("cntChatLabel")?.value || "").trim() || "Chat";
    const streamer = Math.max(0, parseInt($("cntStreamerScore")?.value || "0", 10) || 0);
    const chat = Math.max(0, parseInt($("cntChatScore")?.value || "0", 10) || 0);
    try {
      await api("/api/admin/counters", {
        method: "PUT",
        body: JSON.stringify({
          streamer_chat_score: { streamer, chat, streamer_label, chat_label },
        }),
      });
      toast("Saved Streamer vs Chat score", "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Save score failed: " + e.message, "err");
    }
  });

  $("cntResetScoreBtn")?.addEventListener("click", async () => {
    const streamer_label = ($("cntStreamerLabel")?.value || "").trim() || "Streamer";
    const chat_label = ($("cntChatLabel")?.value || "").trim() || "Chat";
    try {
      await api("/api/admin/counters", {
        method: "PUT",
        body: JSON.stringify({
          streamer_chat_score: { streamer: 0, chat: 0, streamer_label, chat_label },
        }),
      });
      toast("Reset score to 0–0", "info");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Reset score failed: " + e.message, "err");
    }
  });

  $("cntSaveMiscBtn")?.addEventListener("click", async () => {
    const nine_challenge_deaths = Math.max(0, parseInt($("cntNineDeaths")?.value || "0", 10) || 0);
    const total_fard = Math.max(0, parseInt($("cntTotalFard")?.value || "0", 10) || 0);
    try {
      await api("/api/admin/counters", {
        method: "PUT",
        body: JSON.stringify({ nine_challenge_deaths, total_fard }),
      });
      toast("Saved 9-Challenge Deaths & Fards", "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Save counters failed: " + e.message, "err");
    }
  });

  $("cntResetNineDeathsBtn")?.addEventListener("click", async () => {
    try {
      await api("/api/admin/counters", {
        method: "PUT",
        body: JSON.stringify({ nine_challenge_deaths: 1314 }),
      });
      toast("Reset 9-Challenge Deaths to 1314", "info");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Reset deaths failed: " + e.message, "err");
    }
  });
}

function updateScorePreview() {
  const sLab = ($("cntStreamerLabel")?.value || "").trim() || "Streamer";
  const cLab = ($("cntChatLabel")?.value || "").trim() || "Chat";
  const sVal = Math.max(0, parseInt($("cntStreamerScore")?.value || "0", 10) || 0);
  const cVal = Math.max(0, parseInt($("cntChatScore")?.value || "0", 10) || 0);
  const el = $("cntScorePreview");
  if (el) el.textContent = `${sLab}: ${sVal} | ${cLab}: ${cVal}`;
}

export async function loadHeroNameFull() {
  try {
    const hn = await api("/api/admin/hero-name");
    renderHeroNameDetails(hn);
  } catch (_e) {
    // non-fatal
  }
}

function renderHeroNameDetails(hn) {
  if (!hn) return;
  const box = $("heroSummaryBox");
  const potCount = hn.pot && typeof hn.pot === "object" ? Object.keys(hn.pot).length : null;
  if (box) {
    const pollOptions =
      hn.poll_active && hn.poll && Array.isArray(hn.poll.options)
        ? `<div class="muted" style="margin-top:4px;">Options: ${hn.poll.options.map((o) => `<code>${escapeHtml(o.name)}</code> (${o.votes || 0})`).join(", ")}</div>`
        : "";
    box.innerHTML = `
      <div><span class="muted">Current Hero Name:</span> <strong>${escapeHtml(hn.current || "(none)")}</strong></div>
      <div>
        <span class="muted">Poll Active:</span>
        <strong class="${hn.poll_active ? "text-ok" : "muted"}">${hn.poll_active ? "YES" : "NO"}</strong>
        ${potCount !== null ? `&nbsp;·&nbsp;<span class="muted">Pot entries:</span> <strong>${potCount}</strong>` : ""}
      </div>
      ${pollOptions}
    `;
  }
  const bl = $("heroBlocklistInput");
  if (bl && Array.isArray(hn.blocklist) && document.activeElement !== bl) {
    bl.value = hn.blocklist.join("\n");
  }
}

export function renderSession(state) {
  if (!state) return;

  // Session lifecycle
  const sess = state.session || {};
  const startedEl = $("sessStartedLabel");
  if (startedEl) startedEl.textContent = sess.stream_started_at ? formatTs(sess.stream_started_at) : "Not started";

  const pendingEl = $("sessPendingLabel");
  if (pendingEl) {
    if (sess.pending_end) {
      const rem = sess.retry_after_sec != null ? formatDuration(sess.retry_after_sec) : "pending";
      pendingEl.innerHTML = `<span class="text-warn">Pending end (${escapeHtml(rem)} remaining)</span>`;
    } else {
      const hrs = sess.debounce_hours ?? state.economy_config?.reset_debounce_hours ?? 4;
      pendingEl.textContent = `Idle (debounce: ${hrs}h)`;
    }
  }

  const fardUsers = Array.isArray(sess.fard_used) ? sess.fard_used : [];
  const fwUsers = Array.isArray(sess.first_words) ? sess.first_words : [];
  if ($("sessFardCount")) $("sessFardCount").textContent = String(sess.fard_used_count ?? fardUsers.length);
  if ($("sessFwCount")) $("sessFwCount").textContent = String(sess.first_words_count ?? fwUsers.length);

  const renderChips = (elId, list, flag) => {
    const el = $(elId);
    if (!el) return;
    if (!list.length) {
      el.innerHTML = `<span class="muted">None this session.</span>`;
      return;
    }
    el.innerHTML = list
      .map(
        (u) => `
          <span class="user-chip">
            <span>${escapeHtml(u)}</span>
            <button type="button" data-clear-flag="${escapeAttr(flag)}" data-clear-user="${escapeAttr(u)}" title="Clear ${escapeAttr(u)}">×</button>
          </span>
        `
      )
      .join("");
  };
  renderChips("sessFardList", fardUsers, "fard_used");
  renderChips("sessFwList", fwUsers, "first_words");

  // Monthly Earnings
  const e = state.earnings || {};
  const total = Number(e.total_cents || 0);
  const goal = Number(e.goal_cents || 10000);
  const pct = goal > 0 ? Math.min(100, Math.round((total / goal) * 100)) : 0;
  const earnBox = $("earnSummaryBox");
  if (earnBox) {
    earnBox.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:baseline;">
        <strong>${escapeHtml(e.month_label || e.month || "Current Month")}</strong>
        <span class="mono"><strong>$${(total / 100).toFixed(2)}</strong> / $${(goal / 100).toFixed(2)} (${pct}%)</span>
      </div>
      <div class="progress-track"><div class="progress-fill" style="width:${pct}%"></div></div>
      <div class="muted">
        YT: $${((e.youtube_cents || 0) / 100).toFixed(2)} ·
        TW: $${((e.twitch_cents || 0) / 100).toFixed(2)} ·
        TT: $${((e.tiktok_cents || 0) / 100).toFixed(2)} ·
        Manual: $${((e.manual_cents || 0) / 100).toFixed(2)}
      </div>
    `;
  }
  const goalInp = $("earnGoalCents");
  if (goalInp && document.activeElement !== goalInp) {
    goalInp.value = String(goal);
  }
  const donors = Array.isArray(e.donors) ? e.donors : [];
  const donorBox = $("earnTopDonors");
  if (donorBox) {
    donorBox.innerHTML = donors.length
      ? donors
          .slice(0, 12)
          .map(
            (d, i) =>
              `<div style="display:flex;justify-content:space-between;padding:2px 0;">
                <span>#${i + 1} <strong>${escapeHtml(d.username)}</strong> <span class="muted">(${escapeHtml(d.platform || "manual")})</span></span>
                <span class="mono">$${((d.total_cents || 0) / 100).toFixed(2)}</span>
              </div>`
          )
          .join("")
      : `<span class="muted">No donors yet this month.</span>`;
  }

  // Hero name summary (if full state wasn't loaded yet, render summary)
  if (state.hero_name) {
    renderHeroNameDetails(state.hero_name);
  }

  // Counters (don't overwrite if user is actively typing in them)
  const c = state.counters || {};
  const sc = c.streamer_chat_score || {};
  const setIfIdle = (id, val) => {
    const el = $(id);
    if (el && document.activeElement !== el && val !== undefined && val !== null) {
      el.value = String(val);
    }
  };
  setIfIdle("cntStreamerLabel", sc.streamer_label || "Streamer");
  setIfIdle("cntChatLabel", sc.chat_label || "Chat");
  setIfIdle("cntStreamerScore", sc.streamer ?? 0);
  setIfIdle("cntChatScore", sc.chat ?? 0);
  setIfIdle("cntNineDeaths", c.nine_challenge_deaths ?? 0);
  setIfIdle("cntTotalFard", c.total_fard ?? 0);
  updateScorePreview();
}
