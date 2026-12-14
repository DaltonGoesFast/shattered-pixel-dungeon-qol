import { api, toast, escapeHtml, escapeAttr } from "./api.js";

const UI_SCENES = [
  ["game", "Game"],
  ["alchemy", "Alchemy"],
  ["journal", "Journal scene"],
  ["interlevel", "Interlevel"],
  ["title", "Title"],
  ["start", "Start"],
  ["hero_select", "Hero select"],
  ["rankings", "Rankings"],
  ["play_along_lobby", "Play Along lobby"],
  ["welcome", "Welcome"],
];

const UI_WINDOWS = [
  ["journal", "Journal window"],
  ["inventory", "Bag / quick-bag"],
  ["item_info", "Item inspect"],
];

const TRANSFORM_FIELDS = [
  ["positionX", "X"],
  ["positionY", "Y"],
  ["scaleX", "Scale X"],
  ["scaleY", "Scale Y"],
  ["rotation", "Rot"],
];

const SCENE_LABEL = new Map(UI_SCENES);
const WINDOW_LABEL = new Map(UI_WINDOWS);

const DEFAULT_INV_LAYOUT = {
  enabled: false,
  scene_name: "",
  source_group: "INGAME - INV",
  filter_crop: "Crop/Pad",
  source_hud: "INGAME - INV",
  filter_mask: "Image Mask/Blend",
};

let ctx = null;
let rootEl = null;
let obsUiDirty = false;
let obsInvDirty = false;
let loadedUiActions = { enabled: false, actions: [] };
let loadedInvLayout = { ...DEFAULT_INV_LAYOUT };
let companionAudioDirty = false;
let companionRawDirty = false;

function q(sel) {
  return rootEl ? rootEl.querySelector(sel) : null;
}

function setObsUiDirty(flag) {
  obsUiDirty = !!flag;
  if (ctx && typeof ctx.markDirty === "function") {
    ctx.markDirty("obs_ui", obsUiDirty);
  }
}

function setObsInvDirty(flag) {
  obsInvDirty = !!flag;
  if (ctx && typeof ctx.markDirty === "function") {
    ctx.markDirty("obs_inv", obsInvDirty);
  }
}

export function isObsCompanionDirty() {
  return obsUiDirty || obsInvDirty;
}

function emptySource() {
  return {
    enabled: true,
    source_name: "",
    scene_item_id: null,
    then: { visible: false },
  };
}

function emptyGroup() {
  return {
    scene_name: "",
    when: { scenes: [], windows: [] },
    sources: [emptySource()],
  };
}

function emptyAction() {
  return {
    enabled: true,
    scene_name: "",
    source_name: "",
    scene_item_id: null,
    when: { scenes: [], windows: [] },
    then: { visible: false },
  };
}

function normalizeList(list) {
  return [
    ...new Set(
      (list || []).map((s) => String(s).trim().toLowerCase()).filter(Boolean)
    ),
  ];
}

function groupKey(action) {
  const when = action.when || {};
  return JSON.stringify([
    String(action.scene_name || "").trim(),
    normalizeList(when.scenes).slice().sort(),
    normalizeList(when.windows).slice().sort(),
  ]);
}

function toGroups(actions) {
  const groups = [];
  const map = new Map();
  (actions || []).forEach((action) => {
    const key = groupKey(action);
    let group = map.get(key);
    if (!group) {
      const when = action.when || {};
      group = {
        scene_name: action.scene_name || "",
        when: {
          scenes: normalizeList(when.scenes),
          windows: normalizeList(when.windows),
        },
        sources: [],
      };
      map.set(key, group);
      groups.push(group);
    }
    group.sources.push({
      enabled: action.enabled !== false,
      source_name: action.source_name || "",
      scene_item_id: action.scene_item_id == null ? null : action.scene_item_id,
      then: action.then && typeof action.then === "object" ? action.then : {},
    });
  });
  return groups.length ? groups : [emptyGroup()];
}

function flattenGroups(groups) {
  const actions = [];
  (groups || []).forEach((group) => {
    (group.sources || []).forEach((src) => {
      actions.push({
        enabled: src.enabled !== false,
        scene_name: group.scene_name || "",
        source_name: src.source_name || "",
        scene_item_id: src.scene_item_id == null ? null : src.scene_item_id,
        when: {
          scenes: normalizeList(group.when && group.when.scenes),
          windows: normalizeList(group.when && group.when.windows),
        },
        then: src.then && typeof src.then === "object" ? src.then : {},
      });
    });
  });
  return actions;
}

function visibilityOf(then) {
  if (!then) return "leave";
  if (then.visible === true) return "show";
  if (then.visible === false) return "hide";
  return "leave";
}

function transformOf(then) {
  const xf = (then && then.transform) || {};
  return {
    on: !!(xf && Object.keys(xf).length),
    values: xf,
  };
}

function filterOf(then) {
  const list = then && Array.isArray(then.filters) ? then.filters : [];
  const first = list.find((f) => f && f.name && f.enabled != null) || {};
  let vis = "leave";
  if (first.enabled === true) vis = "show";
  if (first.enabled === false) vis = "hide";
  return {
    name: first.name || "",
    vis,
    rest: list.filter((f) => f && f !== first && f.name),
  };
}

function whenLabel(scenes, windows) {
  const parts = [];
  (scenes || []).forEach((id) => parts.push(SCENE_LABEL.get(id) || id));
  (windows || []).forEach((id) => parts.push(WINDOW_LABEL.get(id) || id));
  return parts.length ? parts.join(" or ") : "pick a scene or window";
}

function collectThen(row, adv) {
  const then = {};
  const vis = row.querySelector("[data-visibility]")?.value || "leave";
  if (vis === "hide") then.visible = false;
  if (vis === "show") then.visible = true;

  const xfRoot = adv || row;
  if (xfRoot.querySelector("[data-transform-on]")?.checked) {
    const transform = {};
    TRANSFORM_FIELDS.forEach(([key]) => {
      const input = xfRoot.querySelector(`[data-xf="${key}"]`);
      if (!input || input.value === "") return;
      const n = parseFloat(input.value);
      if (!Number.isNaN(n)) transform[key] = n;
    });
    if (Object.keys(transform).length) then.transform = transform;
  }

  const filters = [];
  const filterName = row.querySelector("[data-filter-name]")?.value.trim() || "";
  const filterVis = row.querySelector("[data-filter-vis]")?.value || "leave";
  if (filterName && filterVis === "hide") {
    filters.push({ name: filterName, enabled: false });
  }
  if (filterName && filterVis === "show") {
    filters.push({ name: filterName, enabled: true });
  }

  const restRaw = row.getAttribute("data-filters-rest");
  if (restRaw) {
    try {
      const rest = JSON.parse(restRaw);
      if (Array.isArray(rest)) {
        rest.forEach((f) => {
          if (f && f.name && !filters.some((x) => x.name === f.name)) {
            filters.push(f);
          }
        });
      }
    } catch (_) {}
  }
  if (filters.length) then.filters = filters;
  return then;
}

function collectGroupsFromDom() {
  const host = q("#obsUiActionsRoot");
  if (!host) return toGroups(loadedUiActions.actions);
  const groups = [];
  host.querySelectorAll(".obs-ui-group").forEach((card) => {
    const whenScenes = [...card.querySelectorAll("input[data-when-scene]")]
      .filter((i) => i.checked)
      .map((i) => i.value);
    const extra = (card.querySelector("[data-extra-scenes]")?.value || "")
      .split(",")
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean);
    extra.forEach((s) => {
      if (!whenScenes.includes(s)) whenScenes.push(s);
    });
    const whenWindows = [...card.querySelectorAll("input[data-when-window]")]
      .filter((i) => i.checked)
      .map((i) => i.value);
    const sceneName = card.querySelector("[data-scene-name]")?.value.trim() || "";

    const sources = [];
    card.querySelectorAll(".obs-ui-source").forEach((row) => {
      const adv =
        row.nextElementSibling && row.nextElementSibling.classList.contains("obs-ui-src-adv")
          ? row.nextElementSibling
          : null;
      const itemRaw = (adv && adv.querySelector("[data-item-id]")?.value.trim()) || "";
      const itemNum = itemRaw === "" ? null : Number(itemRaw);
      sources.push({
        enabled: !!row.querySelector("[data-rule-enabled]")?.checked,
        source_name: row.querySelector("[data-source-name]")?.value.trim() || "",
        scene_item_id:
          itemRaw === "" ? null : Number.isFinite(itemNum) ? itemNum : itemRaw,
        then: collectThen(row, adv),
      });
    });

    groups.push({
      scene_name: sceneName,
      when: { scenes: whenScenes, windows: whenWindows },
      sources: sources.length ? sources : [emptySource()],
    });
  });
  return groups.length ? groups : [emptyGroup()];
}

function collectUiActions() {
  const host = q("#obsUiActionsRoot");
  if (!host) return loadedUiActions;
  const groups = collectGroupsFromDom();
  const base =
    loadedUiActions && typeof loadedUiActions === "object"
      ? { ...loadedUiActions }
      : {};
  return {
    ...base,
    enabled: !!q("#obsUiMasterEnabled")?.checked,
    actions: flattenGroups(groups),
  };
}

function syncUiActionsRawPreview() {
  const ta = q("#obsUiRawJson");
  if (ta) {
    ta.value = JSON.stringify(collectUiActions(), null, 2);
  }
}

function chipHtml(kind, id, label, checked) {
  return (
    `<label class="obs-ui-chip">` +
    `<input type="checkbox" data-when-${kind} value="${escapeAttr(id)}"${
      checked ? " checked" : ""
    }> ${escapeHtml(label)}</label>`
  );
}

function sourceRowHtml(src, srcIdx, groupIdx) {
  const then = src.then || {};
  const vis = visibilityOf(then);
  const xf = transformOf(then);
  const filt = filterOf(then);
  const hasAdvanced = src.scene_item_id != null || xf.on;
  const xfInputs = TRANSFORM_FIELDS.map(
    ([key, label]) =>
      `<label class="obs-ui-xf">${escapeHtml(label)}` +
      `<input type="number" step="any" data-xf="${key}" value="${
        xf.values[key] != null ? escapeAttr(xf.values[key]) : ""
      }" style="width:76px;"></label>`
  ).join("");
  const restAttr = filt.rest.length
    ? ` data-filters-rest="${escapeAttr(JSON.stringify(filt.rest))}"`
    : "";

  return (
    `<tr class="obs-ui-source" data-src="${srcIdx}"${restAttr}>` +
    `<td class="obs-ui-src-on"><input type="checkbox" data-rule-enabled title="Include this source"${
      src.enabled !== false ? " checked" : ""
    }></td>` +
    `<td><input type="text" data-source-name placeholder="INGAME - INV" value="${escapeAttr(
      src.source_name
    )}" style="width:100%;"></td>` +
    `<td><select data-visibility>` +
    `<option value="hide"${vis === "hide" ? " selected" : ""}>Hide</option>` +
    `<option value="show"${vis === "show" ? " selected" : ""}>Show</option>` +
    `<option value="leave"${vis === "leave" ? " selected" : ""}>Leave</option>` +
    `</select></td>` +
    `<td><input type="text" data-filter-name placeholder="Image Mask/Blend" value="${escapeAttr(
      filt.name
    )}" style="width:100%;"></td>` +
    `<td><select data-filter-vis>` +
    `<option value="leave"${filt.vis === "leave" ? " selected" : ""}>Leave</option>` +
    `<option value="hide"${filt.vis === "hide" ? " selected" : ""}>Hide</option>` +
    `<option value="show"${filt.vis === "show" ? " selected" : ""}>Show</option>` +
    `</select></td>` +
    `<td class="obs-ui-src-actions" style="white-space:nowrap;">` +
    `<button type="button" class="btn btn-sm btn-secondary obs-ui-mini" data-toggle-adv="${groupIdx}-${srcIdx}">${
      hasAdvanced ? "Advanced ▾" : "Advanced"
    }</button> ` +
    `<button type="button" class="btn btn-sm btn-danger obs-ui-mini obs-ui-mini-danger" data-del-src="${srcIdx}">Remove</button>` +
    `</td>` +
    `</tr>` +
    `<tr class="obs-ui-src-adv" data-adv="${groupIdx}-${srcIdx}"${
      hasAdvanced ? "" : " hidden"
    }>` +
    `<td></td><td colspan="5">` +
    `<div class="obs-ui-adv-grid toolbar" style="margin:4px 0;">` +
    `<label style="flex-direction:row;align-items:center;gap:6px;">Item ID <input type="number" data-item-id placeholder="auto" value="${
      src.scene_item_id != null ? escapeAttr(src.scene_item_id) : ""
    }" style="width:88px;"></label>` +
    `<label class="obs-ui-xf-toggle" style="flex-direction:row;align-items:center;gap:6px;"><input type="checkbox" data-transform-on${
      xf.on ? " checked" : ""
    }> Also transform</label>` +
    `</div>` +
    `<div class="obs-ui-xf-row toolbar" style="margin:4px 0;"${xf.on ? "" : " hidden"}>${xfInputs}` +
    `<span class="muted">Else restores the transform captured on first apply.</span>` +
    `</div>` +
    `</td>` +
    `</tr>`
  );
}

function groupHtml(group, idx) {
  const knownScene = new Set(UI_SCENES.map(([id]) => id));
  const scenes = group.when.scenes || [];
  const windows = group.when.windows || [];
  const extras = scenes.filter((s) => !knownScene.has(s)).join(", ");
  const sceneBoxes = UI_SCENES.map(([id, label]) =>
    chipHtml("scene", id, label, scenes.includes(id))
  ).join("");
  const windowBoxes = UI_WINDOWS.map(([id, label]) =>
    chipHtml("window", id, label, windows.includes(id))
  ).join("");
  const rows = (group.sources || [])
    .map((src, srcIdx) => sourceRowHtml(src, srcIdx, idx))
    .join("");

  return (
    `<article class="obs-ui-rule obs-ui-group" data-group="${idx}">` +
    `<div class="obs-ui-rule-head">` +
    `<strong data-when-title>When: ${escapeHtml(whenLabel(scenes, windows))}</strong>` +
    `<button type="button" class="obs-ui-mini obs-ui-mini-danger" data-del-group="${idx}">Remove group</button>` +
    `</div>` +
    `<label class="obs-ui-scene">OBS scene` +
    `<input type="text" data-scene-name placeholder="V01 LIVE - MAIN" value="${escapeAttr(
      group.scene_name
    )}"></label>` +
    `<p class="obs-ui-if">If any checked scene <em>or</em> window is active</p>` +
    `<div class="obs-ui-chips">${sceneBoxes}</div>` +
    `<div class="obs-ui-chips">${windowBoxes}</div>` +
    `<details class="obs-ui-advanced"${extras ? " open" : ""}>` +
    `<summary>Other scenes</summary>` +
    `<input type="text" data-extra-scenes placeholder="about, surface, amulet" value="${escapeAttr(
      extras
    )}">` +
    `</details>` +
    `<table class="obs-ui-table">` +
    `<thead><tr>` +
    `<th class="obs-ui-src-on">On</th>` +
    `<th>Source</th>` +
    `<th>Visibility</th>` +
    `<th>Filter</th>` +
    `<th>Filter vis</th>` +
    `<th></th>` +
    `</tr></thead>` +
    `<tbody>${rows}</tbody>` +
    `</table>` +
    `<button type="button" class="obs-ui-mini" data-add-source="${idx}">+ Add source</button>` +
    `</article>`
  );
}

function updateGroupSummaryTitle(card) {
  if (!card) return;
  const scenes = [...card.querySelectorAll("input[data-when-scene]")]
    .filter((i) => i.checked)
    .map((i) => i.value);
  const extra = (card.querySelector("[data-extra-scenes]")?.value || "")
    .split(",")
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
  extra.forEach((s) => {
    if (!scenes.includes(s)) scenes.push(s);
  });
  const windows = [...card.querySelectorAll("input[data-when-window]")]
    .filter((i) => i.checked)
    .map((i) => i.value);
  const titleEl = card.querySelector("[data-when-title]");
  if (titleEl) titleEl.textContent = "When: " + whenLabel(scenes, windows);
}

function renderUiActionsBuilder(explicitGroups = null) {
  const host = q("#obsUiActionsRoot");
  if (!host) return;
  const groups =
    Array.isArray(explicitGroups) && explicitGroups.length
      ? explicitGroups
      : toGroups(loadedUiActions.actions);

  host.innerHTML = `
    <div class="toolbar" style="margin-top:0;">
      <label style="flex-direction:row;align-items:center;gap:8px;font-weight:600;color:var(--text);">
        <input type="checkbox" id="obsUiMasterEnabled"${
          loadedUiActions.enabled ? " checked" : ""
        }> Apply If/Then rules to OBS
      </label>
    </div>
    <div id="obsUiRules">${groups.map(groupHtml).join("")}</div>
    <div class="actions-row">
      <button type="button" class="btn btn-secondary" id="obsUiAddGroupBtn">+ Add group</button>
      <button type="button" class="btn btn-primary" id="obsUiSaveBtn">Save OBS Rules</button>
      <button type="button" class="btn btn-secondary" id="obsUiReloadBtn">Reload</button>
    </div>
    <details style="margin-top:10px;">
      <summary class="muted" style="cursor:pointer;">Raw JSON (ui_actions)</summary>
      <textarea id="obsUiRawJson" class="code-area" rows="10" style="margin-top:8px;"></textarea>
      <div class="actions-row">
        <button type="button" class="btn btn-sm btn-secondary" id="obsUiApplyRawBtn">Apply Raw JSON to Builder</button>
        <button type="button" class="btn btn-sm btn-primary" id="obsUiSaveRawBtn">Save Raw JSON Directly</button>
      </div>
    </details>
  `;

  syncUiActionsRawPreview();

  host.querySelector("#obsUiAddGroupBtn")?.addEventListener("click", () => {
    const next = collectGroupsFromDom();
    loadedUiActions = {
      ...loadedUiActions,
      enabled: !!q("#obsUiMasterEnabled")?.checked,
    };
    next.push(emptyGroup());
    loadedUiActions.actions = flattenGroups(next);
    renderUiActionsBuilder(next);
    setObsUiDirty(true);
  });

  host.querySelector("#obsUiSaveBtn")?.addEventListener("click", saveObsUiActions);

  host.querySelector("#obsUiReloadBtn")?.addEventListener("click", () => {
    const st = ctx && typeof ctx.getState === "function" ? ctx.getState() : null;
    const raw = (st && st.obs_rules && st.obs_rules.ui_actions) || { enabled: false, actions: [] };
    applyUiActionsData(raw);
    setObsUiDirty(false);
    toast("OBS If/Then rules reloaded", "info");
  });

  host.querySelector("#obsUiApplyRawBtn")?.addEventListener("click", () => {
    try {
      const parsed = JSON.parse(q("#obsUiRawJson")?.value || "{}");
      applyUiActionsData(parsed);
      setObsUiDirty(true);
      toast("Loaded Raw JSON into builder (click Save to persist)", "info");
    } catch (e) {
      toast("Invalid JSON: " + e.message, "err");
    }
  });

  host.querySelector("#obsUiSaveRawBtn")?.addEventListener("click", async () => {
    try {
      const parsed = JSON.parse(q("#obsUiRawJson")?.value || "{}");
      const res = await api("/api/admin/obs/rules/ui_actions", {
        method: "PUT",
        body: JSON.stringify(parsed),
      });
      applyUiActionsData((res && res.config) || parsed);
      setObsUiDirty(false);
      toast("Saved OBS If/Then rules (raw JSON)", "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Save failed: " + e.message, "err");
    }
  });

  host.querySelectorAll("[data-del-group]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const next = collectGroupsFromDom();
      loadedUiActions = {
        ...loadedUiActions,
        enabled: !!q("#obsUiMasterEnabled")?.checked,
      };
      next.splice(parseInt(btn.getAttribute("data-del-group"), 10), 1);
      if (!next.length) next.push(emptyGroup());
      loadedUiActions.actions = flattenGroups(next);
      renderUiActionsBuilder(next);
      setObsUiDirty(true);
    });
  });

  host.querySelectorAll("[data-add-source]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const next = collectGroupsFromDom();
      loadedUiActions = {
        ...loadedUiActions,
        enabled: !!q("#obsUiMasterEnabled")?.checked,
      };
      const idx = parseInt(btn.getAttribute("data-add-source"), 10);
      if (!next[idx]) return;
      next[idx].sources.push(emptySource());
      loadedUiActions.actions = flattenGroups(next);
      renderUiActionsBuilder(next);
      setObsUiDirty(true);
    });
  });

  host.querySelectorAll("[data-del-src]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const card = btn.closest(".obs-ui-group");
      const groupIdx = parseInt(card && card.getAttribute("data-group"), 10);
      const srcIdx = parseInt(btn.getAttribute("data-del-src"), 10);
      const next = collectGroupsFromDom();
      loadedUiActions = {
        ...loadedUiActions,
        enabled: !!q("#obsUiMasterEnabled")?.checked,
      };
      if (!next[groupIdx]) return;
      next[groupIdx].sources.splice(srcIdx, 1);
      if (!next[groupIdx].sources.length) next.splice(groupIdx, 1);
      if (!next.length) next.push(emptyGroup());
      loadedUiActions.actions = flattenGroups(next);
      renderUiActionsBuilder(next);
      setObsUiDirty(true);
    });
  });

  host.querySelectorAll("[data-toggle-adv]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const key = btn.getAttribute("data-toggle-adv");
      const adv = host.querySelector(`[data-adv="${key}"]`);
      if (!adv) return;
      adv.hidden = !adv.hidden;
      btn.textContent = adv.hidden ? "Advanced" : "Advanced ▾";
    });
  });

  host.querySelectorAll("[data-transform-on]").forEach((box) => {
    box.addEventListener("change", () => {
      const row = box.closest(".obs-ui-src-adv")?.querySelector(".obs-ui-xf-row");
      if (row) row.hidden = !box.checked;
      setObsUiDirty(true);
      syncUiActionsRawPreview();
    });
  });

  if (!host.dataset.bound) {
    host.dataset.bound = "1";
    const onUiEdit = (ev) => {
      if (ev.target && ev.target.id === "obsUiRawJson") return;
      const card = ev.target && ev.target.closest(".obs-ui-group");
      if (card) updateGroupSummaryTitle(card);
      setObsUiDirty(true);
      syncUiActionsRawPreview();
    };
    host.addEventListener("input", onUiEdit);
    host.addEventListener("change", onUiEdit);
  }
}

function applyUiActionsData(data) {
  const d = data && typeof data === "object" ? data : {};
  loadedUiActions = {
    ...d,
    enabled: !!d.enabled,
    actions: Array.isArray(d.actions) && d.actions.length ? d.actions : [emptyAction()],
  };
  renderUiActionsBuilder();
}

async function saveObsUiActions() {
  const payload = collectUiActions();
  try {
    const res = await api("/api/admin/obs/rules/ui_actions", {
      method: "PUT",
      body: JSON.stringify(payload),
    });
    applyUiActionsData((res && res.config) || payload);
    setObsUiDirty(false);
    toast("OBS If/Then rules saved", "ok");
    if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    return true;
  } catch (e) {
    toast("OBS rules save failed: " + e.message, "err");
    return false;
  }
}

// --- OBS Inventory Crop (inv_layout) ---

function applyInvLayoutToForm(cfg) {
  loadedInvLayout = { ...DEFAULT_INV_LAYOUT, ...(cfg || {}) };
  const setV = (id, v) => {
    const el = q("#" + id);
    if (el) el.value = v == null ? "" : String(v);
  };
  const setC = (id, v) => {
    const el = q("#" + id);
    if (el) el.checked = !!v;
  };
  setC("inv_enabled", loadedInvLayout.enabled);
  setV("inv_scene_name", loadedInvLayout.scene_name || "");
  setV("inv_source_group", loadedInvLayout.source_group || "");
  setV("inv_filter_crop", loadedInvLayout.filter_crop || "");
  setV("inv_source_hud", loadedInvLayout.source_hud || "");
  setV("inv_filter_mask", loadedInvLayout.filter_mask || "");
  const ta = q("#obsInvRawJson");
  if (ta) ta.value = JSON.stringify(loadedInvLayout, null, 2);
}

function collectInvLayoutFromForm() {
  let base = { ...loadedInvLayout };
  const rawEl = q("#obsInvRawJson");
  if (rawEl && rawEl.dataset.rawEdited === "1") {
    try {
      const parsed = JSON.parse(rawEl.value || "{}");
      if (parsed && typeof parsed === "object") {
        base = { ...base, ...parsed };
      }
    } catch (_) {}
  }
  return {
    ...base,
    enabled: !!q("#inv_enabled")?.checked,
    scene_name: (q("#inv_scene_name")?.value || "").trim(),
    source_group: (q("#inv_source_group")?.value || "").trim(),
    filter_crop: (q("#inv_filter_crop")?.value || "").trim(),
    source_hud: (q("#inv_source_hud")?.value || "").trim(),
    filter_mask: (q("#inv_filter_mask")?.value || "").trim(),
  };
}

async function saveObsInvLayout() {
  let payload;
  const rawEl = q("#obsInvRawJson");
  if (rawEl && rawEl.dataset.rawEdited === "1") {
    try {
      payload = JSON.parse(rawEl.value || "{}");
    } catch (e) {
      toast("Invalid inv_layout JSON: " + e.message, "err");
      return false;
    }
  } else {
    payload = collectInvLayoutFromForm();
  }
  try {
    const res = await api("/api/admin/obs/rules/inv_layout", {
      method: "PUT",
      body: JSON.stringify(payload),
    });
    if (rawEl) rawEl.dataset.rawEdited = "0";
    applyInvLayoutToForm((res && res.config) || payload);
    setObsInvDirty(false);
    toast("OBS Inventory Crop saved", "ok");
    if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    return true;
  } catch (e) {
    toast("OBS Inventory Crop save failed: " + e.message, "err");
    return false;
  }
}

// --- Lean Companion Panel ---

function renderCompanionPanel(state, force = false) {
  const sel = q("#cmpProfileSelect");
  const profiles = Array.isArray(state.profiles) && state.profiles.length ? state.profiles : ["default"];
  const active = state.active_profile || profiles[0];
  if (sel) {
    sel.innerHTML = profiles
      .map(
        (p) =>
          `<option value="${escapeAttr(p)}"${p === active ? " selected" : ""}>${escapeHtml(
            p
          )}</option>`
      )
      .join("");
  }

  const badge = q("#cmpActiveProfileBadge");
  if (badge) {
    badge.textContent = `Active: ${active} (rev ${state.settings_revision ?? 1}) · Connected clients: ${
      state.companion_clients ?? 0
    }`;
  }

  const settings = state.settings || {};
  const audio = settings.audio || {};

  if (!companionAudioDirty || force) {
    const devEl = q("#cmpAudioDevice");
    if (devEl) devEl.value = audio.output_device ?? "Default";
    const vol = audio.volume != null ? Number(audio.volume) : 1.0;
    const volSlider = q("#cmpAudioVolumeRange");
    const volNum = q("#cmpAudioVolume");
    if (volSlider) volSlider.value = String(vol);
    if (volNum) volNum.value = String(vol);
    const muteEl = q("#cmpAudioMute");
    if (muteEl) muteEl.checked = !!audio.mute;
    const shatterEl = q("#cmpAudioShatter");
    if (shatterEl) shatterEl.checked = audio.shatter_sfx_enabled !== false;
    companionAudioDirty = false;
  }

  if (!companionRawDirty || force) {
    const rawEl = q("#cmpRawSettingsJson");
    if (rawEl) rawEl.value = JSON.stringify(settings, null, 2);
    companionRawDirty = false;
  }
}

export async function saveObsCompanion() {
  let ok = true;
  const saveBoth = !obsUiDirty && !obsInvDirty;
  if (obsUiDirty || saveBoth) {
    const r = await saveObsUiActions();
    if (!r) ok = false;
  }
  if (obsInvDirty || saveBoth) {
    const r = await saveObsInvLayout();
    if (!r) ok = false;
  }
  return ok;
}

function buildMarkup() {
  return `
    <div class="card">
      <h2>OBS If/Then Rules (<code>ui_actions</code>)</h2>
      <div class="muted" style="margin-bottom:10px;">
        When a game <code>ui_state</code> scene or window is active, hide/show or transform OBS sources or toggle source filters.
      </div>
      <div id="obsUiActionsRoot"></div>
    </div>

    <div class="grid-2">
      <div class="card">
        <h2>OBS Inventory Crop (<code>inv_layout</code>)</h2>
        <div class="muted" style="margin-bottom:10px;">
          Dynamic OBS crop &amp; mask tracking for in-game inventory / inspect layout events.
        </div>
        <div class="toolbar">
          <label style="flex-direction:row;align-items:center;gap:8px;font-weight:600;color:var(--text);">
            <input type="checkbox" id="inv_enabled" /> Enable dynamic inventory crop
          </label>
        </div>
        <div class="form-grid" id="obsInvStructuredForm">
          <label>Scene Name <input type="text" id="inv_scene_name" placeholder="(any / V01 LIVE - MAIN)" /></label>
          <label>Source Group <input type="text" id="inv_source_group" placeholder="INGAME - INV" /></label>
          <label>Crop Filter <input type="text" id="inv_filter_crop" placeholder="Crop/Pad" /></label>
          <label>HUD Source <input type="text" id="inv_source_hud" placeholder="INGAME - INV" /></label>
          <label>Mask Filter <input type="text" id="inv_filter_mask" placeholder="Image Mask/Blend" /></label>
        </div>
        <div class="actions-row">
          <button type="button" class="btn btn-primary" id="obsInvSaveBtn">Save Inventory Crop</button>
          <button type="button" class="btn btn-secondary" id="obsInvReloadBtn">Reload</button>
        </div>
        <details style="margin-top:8px;">
          <summary class="muted" style="cursor:pointer;">Raw JSON (full crop geometry &amp; follow_sources)</summary>
          <textarea id="obsInvRawJson" class="code-area" rows="12" style="margin-top:8px;"></textarea>
          <div class="actions-row">
            <button type="button" class="btn btn-sm btn-primary" id="obsInvSaveRawBtn">Save Raw JSON</button>
          </div>
        </details>
      </div>

      <div class="card">
        <h2>Godot Companion (Lean Control)</h2>
        <div class="muted" style="margin-bottom:10px;">
          Full HUD layout, widget positioning, and font tuning live inside Godot Companion (press <strong>F2</strong>). Use this panel for profile switching and quick audio overrides.
        </div>
        <div id="cmpActiveProfileBadge" class="kpi-box" style="font-size:12px;">—</div>

        <h3>Profile Switcher</h3>
        <div class="toolbar">
          <select id="cmpProfileSelect" style="min-width:160px;"></select>
          <button type="button" class="btn btn-primary btn-sm" id="cmpActivateProfileBtn">Activate</button>
          <button type="button" class="btn btn-danger btn-sm" id="cmpDeleteProfileBtn">Delete</button>
        </div>
        <div class="toolbar">
          <input type="text" id="cmpNewProfileName" placeholder="New profile name…" style="flex:1;min-width:150px;" />
          <button type="button" class="btn btn-secondary btn-sm" id="cmpSaveAsProfileBtn">Save As New</button>
        </div>

        <hr />
        <h3>Audio Quick Settings</h3>
        <div class="form-grid">
          <label>Output Device
            <input type="text" id="cmpAudioDevice" placeholder="Default" />
          </label>
          <label>Volume (0.0 – 2.0)
            <div style="display:flex;gap:8px;align-items:center;">
              <input type="range" id="cmpAudioVolumeRange" min="0" max="2" step="0.05" style="flex:1;" />
              <input type="number" id="cmpAudioVolume" min="0" max="2" step="0.05" style="width:72px;" />
            </div>
          </label>
        </div>
        <div class="toolbar">
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="cmpAudioMute" /> Mute Companion Audio
          </label>
          <label style="flex-direction:row;align-items:center;gap:6px;">
            <input type="checkbox" id="cmpAudioShatter" /> Shatter SFX Enabled
          </label>
        </div>
        <div class="actions-row">
          <button type="button" class="btn btn-primary" id="cmpSaveAudioBtn">Save Audio Settings</button>
        </div>

        <details style="margin-top:10px;">
          <summary class="muted" style="cursor:pointer;">Raw Companion Settings JSON</summary>
          <textarea id="cmpRawSettingsJson" class="code-area" rows="12" style="margin-top:8px;"></textarea>
          <div class="actions-row">
            <button type="button" class="btn btn-sm btn-primary" id="cmpSaveRawBtn">Sync Raw JSON to Companion</button>
          </div>
        </details>
      </div>
    </div>
  `;
}

function bindEvents() {
  if (!rootEl) return;

  // Inventory crop bindings
  ["inv_enabled", "inv_scene_name", "inv_source_group", "inv_filter_crop", "inv_source_hud", "inv_filter_mask"].forEach(
    (id) => {
      const el = q("#" + id);
      if (!el) return;
      const syncFromStructured = () => {
        const rawEl = q("#obsInvRawJson");
        if (rawEl) rawEl.dataset.rawEdited = "0";
        const merged = collectInvLayoutFromForm();
        if (rawEl) rawEl.value = JSON.stringify(merged, null, 2);
        setObsInvDirty(true);
      };
      el.addEventListener("input", syncFromStructured);
      el.addEventListener("change", syncFromStructured);
    }
  );

  q("#obsInvRawJson")?.addEventListener("input", (ev) => {
    ev.target.dataset.rawEdited = "1";
    setObsInvDirty(true);
  });

  q("#obsInvSaveBtn")?.addEventListener("click", saveObsInvLayout);
  q("#obsInvSaveRawBtn")?.addEventListener("click", saveObsInvLayout);
  q("#obsInvReloadBtn")?.addEventListener("click", () => {
    const st = ctx && typeof ctx.getState === "function" ? ctx.getState() : null;
    const raw = (st && st.obs_rules && st.obs_rules.inv_layout) || DEFAULT_INV_LAYOUT;
    const rawEl = q("#obsInvRawJson");
    if (rawEl) rawEl.dataset.rawEdited = "0";
    applyInvLayoutToForm(raw);
    setObsInvDirty(false);
    toast("OBS Inventory Crop reloaded", "info");
  });

  // Companion profile bindings
  q("#cmpActivateProfileBtn")?.addEventListener("click", async () => {
    const name = q("#cmpProfileSelect")?.value;
    if (!name) return;
    try {
      await api(`/api/admin/companion/profiles/${encodeURIComponent(name)}/select`, {
        method: "POST",
      });
      companionAudioDirty = false;
      companionRawDirty = false;
      toast(`Activated profile "${name}"`, "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Activate profile failed: " + e.message, "err");
    }
  });

  q("#cmpSaveAsProfileBtn")?.addEventListener("click", async () => {
    const name = (q("#cmpNewProfileName")?.value || "").trim();
    if (!name) {
      toast("Enter a new profile name", "err");
      return;
    }
    let settings = {};
    try {
      settings = JSON.parse(q("#cmpRawSettingsJson")?.value || "{}");
    } catch (e) {
      toast("Raw settings JSON is invalid: " + e.message, "err");
      return;
    }
    try {
      await api("/api/admin/companion/profiles", {
        method: "POST",
        body: JSON.stringify({ profile_name: name, settings, activate: true }),
      });
      q("#cmpNewProfileName").value = "";
      companionAudioDirty = false;
      companionRawDirty = false;
      toast(`Saved & activated profile "${name}"`, "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Save profile failed: " + e.message, "err");
    }
  });

  q("#cmpDeleteProfileBtn")?.addEventListener("click", async () => {
    const name = q("#cmpProfileSelect")?.value;
    if (!name) return;
    if (!window.confirm(`Delete Companion profile "${name}"?`)) return;
    try {
      await api(`/api/admin/companion/profiles/${encodeURIComponent(name)}`, {
        method: "DELETE",
      });
      toast(`Deleted profile "${name}"`, "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Delete profile failed: " + e.message, "err");
    }
  });

  // Audio quick settings bindings
  const volRange = q("#cmpAudioVolumeRange");
  const volNum = q("#cmpAudioVolume");
  volRange?.addEventListener("input", () => {
    if (volNum) volNum.value = volRange.value;
    companionAudioDirty = true;
  });
  volNum?.addEventListener("input", () => {
    if (volRange) volRange.value = volNum.value;
    companionAudioDirty = true;
  });
  ["cmpAudioDevice", "cmpAudioMute", "cmpAudioShatter"].forEach((id) => {
    q("#" + id)?.addEventListener("input", () => {
      companionAudioDirty = true;
    });
    q("#" + id)?.addEventListener("change", () => {
      companionAudioDirty = true;
    });
  });

  q("#cmpSaveAudioBtn")?.addEventListener("click", async () => {
    const vol = parseFloat(q("#cmpAudioVolume")?.value);
    const audio = {
      output_device: (q("#cmpAudioDevice")?.value || "Default").trim() || "Default",
      volume: Number.isFinite(vol) ? Math.max(0, Math.min(2, vol)) : 1.0,
      mute: !!q("#cmpAudioMute")?.checked,
      shatter_sfx_enabled: !!q("#cmpAudioShatter")?.checked,
    };
    try {
      await api("/api/admin/companion/settings", {
        method: "PUT",
        body: JSON.stringify({ settings: { audio }, merge: true }),
      });
      companionAudioDirty = false;
      companionRawDirty = false;
      toast("Companion audio settings synced", "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Save audio failed: " + e.message, "err");
    }
  });

  q("#cmpRawSettingsJson")?.addEventListener("input", () => {
    companionRawDirty = true;
  });

  q("#cmpSaveRawBtn")?.addEventListener("click", async () => {
    let settings;
    try {
      settings = JSON.parse(q("#cmpRawSettingsJson")?.value || "{}");
    } catch (e) {
      toast("Invalid JSON: " + e.message, "err");
      return;
    }
    try {
      await api("/api/admin/companion/settings", {
        method: "PUT",
        body: JSON.stringify({ settings, merge: false }),
      });
      companionAudioDirty = false;
      companionRawDirty = false;
      toast("Raw Companion settings synced", "ok");
      if (ctx && typeof ctx.refreshAll === "function") await ctx.refreshAll();
    } catch (e) {
      toast("Sync settings failed: " + e.message, "err");
    }
  });
}

export function initObsCompanion(moduleCtx) {
  ctx = moduleCtx;
  rootEl = document.getElementById("tab-obs");
  if (!rootEl) return;
  rootEl.innerHTML = buildMarkup();
  renderUiActionsBuilder();
  applyInvLayoutToForm(DEFAULT_INV_LAYOUT);
  bindEvents();
}

export function renderObsCompanion(state, force = false) {
  if (!rootEl || !state) return;
  const rules = state.obs_rules || {};

  if (!obsUiDirty || force) {
    applyUiActionsData(rules.ui_actions || { enabled: false, actions: [] });
    if (force) setObsUiDirty(false);
  }
  if (!obsInvDirty || force) {
    const rawEl = q("#obsInvRawJson");
    if (rawEl) rawEl.dataset.rawEdited = "0";
    applyInvLayoutToForm(rules.inv_layout || DEFAULT_INV_LAYOUT);
    if (force) setObsInvDirty(false);
  }

  renderCompanionPanel(state, force);
}
