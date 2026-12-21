/* Tab 5 — Session & Counters: Session lifecycle, Cross-Platform Polls, Monthly Earnings, Hero Name Poll, Tucked-away Score & 9-Challenge Deaths. */
import { api, toast, $, escapeHtml, escapeAttr, formatTs, formatDuration, formatCountdown } from "./api.js";

let _ctx = null;
let _customPollState = null;
let _customPollTimer = null;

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

    <!-- Cross-Platform Poll (Twitch + YouTube) -->
    <div class="card">
      <div class="card-header">
        <h2>Cross-Platform Poll <span id="cpollLiveBadge" class="badge badge-off" style="margin-left:6px;">IDLE</span></h2>
        <div style="display:flex;gap:6px;align-items:center;">
          <span id="cpollCountdown" class="mono muted" style="font-size:12px;"></span>
          <button type="button" id="cpollRefreshBtn" class="btn btn-xs btn-secondary">Refresh</button>
          <button type="button" id="cpollEndBtn" class="btn btn-xs btn-danger hidden">End Poll Now</button>
        </div>
      </div>

      <div class="grid-2" style="margin-bottom:0;align-items:start;">
        <!-- Create Poll Form -->
        <div>
          <div style="display:flex;justify-content:space-between;align-items:baseline;margin-bottom:4px;">
            <label for="cpollTitle" style="font-weight:600;font-size:13px;">Poll Question</label>
            <span id="cpollTitleCounter" class="mono muted" style="font-size:11px;">0 / 60</span>
          </div>
          <input type="text" id="cpollTitle" maxlength="100" placeholder="What should we do next?" style="width:100%;margin-bottom:8px;" />

          <div style="display:flex;justify-content:space-between;align-items:baseline;margin-bottom:4px;">
            <span style="font-weight:600;font-size:13px;">Options <span class="muted" style="font-weight:400;">(2–4 for Twitch + YouTube)</span></span>
            <span id="cpollOptLimitHint" class="mono muted" style="font-size:11px;">Max 25 chars each</span>
          </div>
          <div class="form-grid-compact" style="margin-bottom:8px;">
            <input type="text" id="cpollOpt1" maxlength="35" placeholder="Option 1 (required)" />
            <input type="text" id="cpollOpt2" maxlength="35" placeholder="Option 2 (required)" />
            <input type="text" id="cpollOpt3" maxlength="35" placeholder="Option 3 (optional)" />
            <input type="text" id="cpollOpt4" maxlength="35" placeholder="Option 4 (optional)" />
          </div>
          <div id="cpollOpt5Wrap" class="hidden" style="margin-bottom:8px;">
            <input type="text" id="cpollOpt5" maxlength="25" placeholder="Option 5 (Twitch-only, optional)" style="width:100%;" />
          </div>

          <div class="toolbar" style="margin-bottom:8px;">
            <span class="muted" style="font-size:12px;">Length:</span>
            <button type="button" class="btn btn-xs btn-secondary" data-cpoll-dur="30">30s</button>
            <button type="button" class="btn btn-xs btn-secondary" data-cpoll-dur="60">60s</button>
            <button type="button" class="btn btn-xs btn-secondary" data-cpoll-dur="120">2m</button>
            <button type="button" class="btn btn-xs btn-secondary" data-cpoll-dur="300">5m</button>
            <label class="inline-label" style="margin-left:auto;">Sec
              <input type="number" id="cpollDuration" min="15" max="1800" step="15" value="60" class="input-xs" style="width:72px;" />
            </label>
          </div>

          <div class="toolbar" style="margin-bottom:8px;gap:12px;">
            <label class="checkbox-label">
              <input type="checkbox" id="cpollPlatTwitch" checked />
              Twitch
            </label>
            <label class="checkbox-label">
              <input type="checkbox" id="cpollPlatYoutube" checked />
              YouTube
            </label>
            <label class="checkbox-label" title="Post the winning option to Twitch &amp; YouTube chat when the poll ends">
              <input type="checkbox" id="cpollAnnounceWinner" checked />
              Announce winner
            </label>
            <label class="inline-label" style="margin-left:auto;" title="Optional Twitch Channel Points cost per extra vote (0 = disabled)">TW CP
              <input type="number" id="cpollCpPerVote" min="0" step="50" value="0" class="input-xs" style="width:68px;" />
            </label>
          </div>

          <div class="actions-row" style="margin-bottom:0;">
            <button type="button" id="cpollStartBtn" class="btn btn-sm btn-primary">Start Poll</button>
            <button type="button" id="cpollClearBtn" class="btn btn-xs btn-secondary">Clear</button>
          </div>
        </div>

        <!-- Live Poll Status & Last Result -->
        <div id="cpollStatusBox" class="kpi-box" style="margin:0;">
          <span class="muted">No active poll. Fill out the form to launch a native Twitch + YouTube poll.</span>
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
          <label class="inline-label">Goal Progress ($)
            <input type="number" id="earnSetProgressDollars" min="0" step="0.01" placeholder="0.00" class="input-sm" />
          </label>
          <button type="button" id="earnSetProgressBtn" class="btn btn-xs btn-primary">Set Total</button>
        </div>
        <p class="muted" style="margin:-4px 0 8px;font-size:12px;">
          Sets total progress (e.g. to include ad revenue) without adding a donor.
        </p>
        <div class="toolbar">
          <input type="text" id="earnManualDonor" placeholder="Donor name" style="flex:1 1 130px;" />
          <input type="number" id="earnManualCents" placeholder="Cents (e.g. 500)" class="input-sm" />
          <button type="button" id="earnAddManualBtn" class="btn btn-xs btn-secondary">Add Manual</button>
        </div>
        <h3>Top Donors</h3>
        <div id="earnTopDonors" class="list-box"><span class="muted">No donors yet this month.</span></div>
        <h3 style="margin-top:10px;">Donations &amp; Adjustments</h3>
        <div id="earnEventsList" class="list-box" style="max-height:220px;overflow-y:auto;"><span class="muted">No entries yet this month.</span></div>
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

  bindSessionEvents(root);
}

function bindSessionEvents(root) {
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

  $("earnSetProgressBtn")?.addEventListener("click", async () => {
    const raw = ($("earnSetProgressDollars")?.value || "").trim();
    const dollars = Number.parseFloat(raw);
    if (!Number.isFinite(dollars) || dollars < 0) {
      return toast("Enter a valid non-negative dollar amount (e.g. 125.50)", "err");
    }
    const total_cents = Math.round(dollars * 100);
    try {
      await api("/api/admin/earnings/progress", {
        method: "PUT",
        body: JSON.stringify({ total_cents }),
      });
      toast(`Updated monthly progress to $${(total_cents / 100).toFixed(2)}`, "ok");
      await _ctx.refreshAll();
    } catch (e) {
      toast("Set progress failed: " + e.message, "err");
    }
  });

  $("earnEventsList")?.addEventListener("click", (ev) => {
    const btn = ev.target.closest("[data-delete-earning-id]");
    if (!btn) return;
    const id = parseInt(btn.dataset.deleteEarningId || "0", 10);
    if (!id) return;
    const label = btn.dataset.deleteEarningLabel || `entry #${id}`;
    _ctx.openModal({
      title: "Delete Earnings Entry",
      bodyHtml: `<p class="text-danger">Remove <strong>${escapeHtml(label)}</strong> from monthly earnings?</p><p class="muted">This updates the goal progress bar and Top Donors immediately.</p>`,
      actions: [
        { label: "Cancel", cls: "btn-secondary", onClick: () => _ctx.closeModal() },
        {
          label: "Delete Entry",
          cls: "btn-danger",
          onClick: async () => {
            _ctx.closeModal();
            try {
              await api(`/api/admin/earnings/events/${id}`, { method: "DELETE" });
              toast(`Deleted ${label}`, "ok");
              await _ctx.refreshAll();
            } catch (e) {
              toast("Delete failed: " + e.message, "err");
            }
          },
        },
      ],
    });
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

  // Custom Cross-Platform Poll handlers
  const updateCustomPollLimits = () => {
    const tw = Boolean($("cpollPlatTwitch")?.checked);
    const yt = Boolean($("cpollPlatYoutube")?.checked);
    const maxTitle = tw ? 60 : 100;
    const maxOpt = tw ? 25 : 35;
    const titleEl = $("cpollTitle");
    if (titleEl) titleEl.maxLength = maxTitle;
    const len = (titleEl?.value || "").trim().length;
    const counter = $("cpollTitleCounter");
    if (counter) {
      counter.textContent = `${len} / ${maxTitle}`;
      counter.classList.toggle("text-warn", len > maxTitle);
    }
    const hint = $("cpollOptLimitHint");
    if (hint) hint.textContent = `Max ${maxOpt} chars each`;
    ["cpollOpt1", "cpollOpt2", "cpollOpt3", "cpollOpt4"].forEach((id) => {
      const inp = $(id);
      if (inp) inp.maxLength = maxOpt;
    });
    const opt5Wrap = $("cpollOpt5Wrap");
    if (opt5Wrap) {
      opt5Wrap.classList.toggle("hidden", !(tw && !yt));
    }
  };

  $("cpollTitle")?.addEventListener("input", updateCustomPollLimits);
  $("cpollPlatTwitch")?.addEventListener("change", updateCustomPollLimits);
  $("cpollPlatYoutube")?.addEventListener("change", updateCustomPollLimits);
  updateCustomPollLimits();

  root.querySelectorAll("[data-cpoll-dur]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const dur = parseInt(btn.dataset.cpollDur || "60", 10) || 60;
      const inp = $("cpollDuration");
      if (inp) inp.value = String(dur);
    });
  });

  $("cpollClearBtn")?.addEventListener("click", () => {
    if ($("cpollTitle")) $("cpollTitle").value = "";
    ["cpollOpt1", "cpollOpt2", "cpollOpt3", "cpollOpt4", "cpollOpt5"].forEach((id) => {
      if ($(id)) $(id).value = "";
    });
    updateCustomPollLimits();
  });

  $("cpollRefreshBtn")?.addEventListener("click", () => loadCustomPoll());

  $("cpollStartBtn")?.addEventListener("click", async () => {
    const title = ($("cpollTitle")?.value || "").trim();
    const platforms = [];
    if ($("cpollPlatTwitch")?.checked) platforms.push("twitch");
    if ($("cpollPlatYoutube")?.checked) platforms.push("youtube");
    if (!platforms.length) {
      toast("Select at least one platform (Twitch or YouTube)", "warn");
      return;
    }
    const optIds = platforms.includes("youtube")
      ? ["cpollOpt1", "cpollOpt2", "cpollOpt3", "cpollOpt4"]
      : ["cpollOpt1", "cpollOpt2", "cpollOpt3", "cpollOpt4", "cpollOpt5"];
    const options = optIds.map((id) => ($(id)?.value || "").trim()).filter(Boolean);
    if (!title) {
      toast("Enter a poll question first", "warn");
      return;
    }
    if (options.length < 2) {
      toast("Enter at least 2 poll options", "warn");
      return;
    }
    const duration_sec = Math.max(15, Math.min(1800, parseInt($("cpollDuration")?.value || "60", 10) || 60));
    const channel_points_per_vote = Math.max(0, parseInt($("cpollCpPerVote")?.value || "0", 10) || 0);
    const announce_winner = Boolean($("cpollAnnounceWinner")?.checked);

    const btn = $("cpollStartBtn");
    if (btn) btn.disabled = true;
    try {
      await api("/api/admin/polls/start", {
        method: "POST",
        body: JSON.stringify({
          title,
          options,
          duration_sec,
          platforms,
          channel_points_per_vote,
          announce_winner,
        }),
      });
      toast(`Poll started on ${platforms.join(" + ")}!`, "ok");
      await loadCustomPoll();
      await _ctx.refreshAll({ silent: true });
    } catch (e) {
      toast("Start poll failed: " + e.message, "err");
    } finally {
      if (btn) btn.disabled = false;
    }
  });

  $("cpollEndBtn")?.addEventListener("click", async () => {
    const announce_winner = Boolean($("cpollAnnounceWinner")?.checked);
    const btn = $("cpollEndBtn");
    if (btn) btn.disabled = true;
    try {
      const res = await api("/api/admin/polls/end", {
        method: "POST",
        body: JSON.stringify({ announce_winner }),
      });
      const data = res.data || {};
      const msg = data.announcement_text || "Poll ended";
      toast(msg, "ok");
      await loadCustomPoll();
      await _ctx.refreshAll({ silent: true });
    } catch (e) {
      toast("End poll failed: " + e.message, "err");
    } finally {
      if (btn) btn.disabled = false;
    }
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

export async function loadCustomPoll() {
  try {
    const st = await api("/api/admin/polls");
    renderCustomPoll(st);
  } catch (_e) {
    // non-fatal
  }
}

function _syncCustomPollAutoRefresh(isActive) {
  if (isActive && !_customPollTimer) {
    _customPollTimer = setInterval(() => {
      const panel = $("tab-session");
      if (panel && panel.classList.contains("active") && _customPollState?.poll_active) {
        loadCustomPoll();
      }
    }, 3000);
  } else if (!isActive && _customPollTimer) {
    clearInterval(_customPollTimer);
    _customPollTimer = null;
  }
}

export function tickSessionCountdowns() {
  const cdEl = $("cpollCountdown");
  if (!cdEl) return;
  const poll = _customPollState?.poll_active ? _customPollState.poll : null;
  if (!poll || !poll.ends_ts) {
    cdEl.textContent = "";
    return;
  }
  const rem = Math.max(0, Math.round(Number(poll.ends_ts) - Date.now() / 1000));
  cdEl.textContent = rem > 0 ? `${formatCountdown(rem)} left` : "Finishing…";
}

function renderCustomPoll(st) {
  if (!st) return;
  _customPollState = st;
  const active = Boolean(st.poll_active && st.poll);
  _syncCustomPollAutoRefresh(active);

  const badge = $("cpollLiveBadge");
  if (badge) {
    badge.textContent = active ? "LIVE" : "IDLE";
    badge.className = `badge ${active ? "badge-ok" : "badge-off"}`;
  }
  const endBtn = $("cpollEndBtn");
  if (endBtn) endBtn.classList.toggle("hidden", !active);

  tickSessionCountdowns();

  const box = $("cpollStatusBox");
  if (!box) return;

  const renderPlatformPill = (plat, info) => {
    if (!info || !info.requested) return "";
    const status = String(info.status || "pending").toLowerCase();
    const cls =
      status === "created" || status === "completed"
        ? "badge-ok"
        : status === "failed" || status === "unavailable"
          ? "badge-warn"
          : "badge-off";
    const label = plat === "twitch" ? "TW" : "YT";
    const errAttr = info.error ? ` title="${escapeAttr(info.error)}"` : "";
    return `<span class="badge ${cls}"${errAttr}>${label}: ${escapeHtml(status)}</span>`;
  };

  if (active) {
    const poll = st.poll;
    const opts = Array.isArray(poll.options) ? poll.options : [];
    const totalVotes = opts.reduce((acc, o) => acc + (Number(o.votes) || 0), 0);
    const plats = poll.platforms || {};
    const pills = [
      renderPlatformPill("twitch", plats.twitch),
      renderPlatformPill("youtube", plats.youtube),
    ]
      .filter(Boolean)
      .join(" ");

    const optRows = opts
      .map((o) => {
        const votes = Number(o.votes) || 0;
        const pct = totalVotes > 0 ? Math.round((votes / totalVotes) * 100) : 0;
        const pv = o.platform_votes || {};
        const twV = Number(pv.twitch) || 0;
        const ytV = Number(pv.youtube) || 0;
        return `
          <div style="margin-top:6px;">
            <div style="display:flex;justify-content:space-between;font-size:12px;">
              <strong>${escapeHtml(o.text)}</strong>
              <span class="mono">${votes} (${pct}%) <span class="muted">[TW ${twV} · YT ${ytV}]</span></span>
            </div>
            <div class="progress-track" style="height:6px;margin-top:2px;">
              <div class="progress-fill" style="width:${pct}%"></div>
            </div>
          </div>
        `;
      })
      .join("");

    box.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:center;gap:6px;flex-wrap:wrap;">
        <strong>${escapeHtml(poll.title)}</strong>
        <div style="display:flex;gap:4px;">${pills}</div>
      </div>
      <div class="muted" style="font-size:12px;margin-top:2px;">
        Total votes: <strong class="mono">${totalVotes}</strong> ·
        Length: <span class="mono">${Number(poll.duration_sec || 60)}s</span> ·
        Announce: <strong>${poll.announce_winner ? "Yes" : "No"}</strong>
      </div>
      ${optRows}
    `;
    return;
  }

  const last = st.last_result;
  if (last && last.title) {
    const opts = Array.isArray(last.options) ? last.options : [];
    const totalVotes = Number(last.total_votes || 0);
    const winnerLabel =
      totalVotes <= 0
        ? "No votes cast"
        : last.is_tie && Array.isArray(last.winners)
          ? `Tie: ${last.winners.join(" & ")}`
          : last.winner || "—";

    const optRows = opts
      .map((o) => {
        const votes = Number(o.votes) || 0;
        const pct = totalVotes > 0 ? Math.round((votes / totalVotes) * 100) : 0;
        const pv = o.platform_votes || {};
        return `
          <div style="display:flex;justify-content:space-between;font-size:12px;padding:2px 0;">
            <span>${escapeHtml(o.text)}</span>
            <span class="mono">${votes} (${pct}%) <span class="muted">[TW ${Number(pv.twitch) || 0} · YT ${Number(pv.youtube) || 0}]</span></span>
          </div>
        `;
      })
      .join("");

    box.innerHTML = `
      <div style="display:flex;justify-content:space-between;align-items:baseline;gap:6px;">
        <span class="muted" style="font-size:12px;">Last Poll Result</span>
        <span class="muted" style="font-size:11px;">${last.announced ? "Announced in chat" : "Not announced"}</span>
      </div>
      <div style="margin-top:2px;"><strong>${escapeHtml(last.title)}</strong></div>
      <div style="margin:4px 0 6px;">
        <span class="muted">Winner:</span> <strong class="text-ok">${escapeHtml(winnerLabel)}</strong>
        <span class="muted mono" style="font-size:11px;">(${totalVotes} total)</span>
      </div>
      ${optRows}
    `;
    return;
  }

  box.innerHTML = `<span class="muted">No active poll. Fill out the form to launch a native Twitch + YouTube poll.</span>`;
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
  const progInp = $("earnSetProgressDollars");
  if (progInp && document.activeElement !== progInp) {
    progInp.value = (total / 100).toFixed(2);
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
  const earnEvents = Array.isArray(state.earnings_events) ? state.earnings_events : [];
  const eventsBox = $("earnEventsList");
  if (eventsBox) {
    eventsBox.innerHTML = earnEvents.length
      ? earnEvents
          .map((ev) => {
            const isAdj = String(ev.kind || "").toLowerCase() === "manual_adjustment";
            const who = isAdj
              ? "Ad revenue / adjustment"
              : (ev.donor_name || "").trim() || "Anonymous";
            const plat = ev.platform || "manual";
            const kind = isAdj ? "adjustment" : ev.kind || "manual";
            const amt = `$${((Number(ev.amount_cents || 0)) / 100).toFixed(2)}`;
            const when = ev.created_ts
              ? new Date(Number(ev.created_ts) * 1000).toLocaleDateString(undefined, {
                  month: "short",
                  day: "numeric",
                })
              : "";
            const delLabel = `${who} (${amt})`;
            return `<div style="display:flex;justify-content:space-between;align-items:center;gap:8px;padding:3px 0;border-bottom:1px solid var(--border, rgba(255,255,255,0.06));">
              <span style="min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">
                <strong>${escapeHtml(who)}</strong>
                <span class="muted">(${escapeHtml(plat)} · ${escapeHtml(kind)}${when ? " · " + escapeHtml(when) : ""})</span>
              </span>
              <span style="display:inline-flex;align-items:center;gap:6px;flex-shrink:0;">
                <span class="mono">${amt}</span>
                <button type="button" class="btn btn-xs btn-danger" data-delete-earning-id="${escapeAttr(String(ev.id))}" data-delete-earning-label="${escapeAttr(delLabel)}" title="Delete entry">×</button>
              </span>
            </div>`;
          })
          .join("")
      : `<span class="muted">No entries yet this month.</span>`;
  }

  // Hero name summary (if full state wasn't loaded yet, render summary)
  if (state.hero_name) {
    renderHeroNameDetails(state.hero_name);
  }
  if (state.custom_poll) {
    renderCustomPoll(state.custom_poll);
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
