extends Window

## Modern Settings Window v2 for SPD Companion.
## Coexists side-by-side with F2 SettingsWindow; opened via Shift+F2 or F3 HUD button.

const _ThemeV2 := preload("res://scripts/settings_v2/settings_v2_theme.gd")
const _UIV2 := preload("res://scripts/settings_v2/settings_v2_ui.gd")
const _PagesSystem := preload("res://scripts/settings_v2/pages_system.gd")
const _PagesCanvas := preload("res://scripts/settings_v2/pages_canvas.gd")
const _PagesToasts := preload("res://scripts/settings_v2/pages_toasts.gd")
const _PagesHud := preload("res://scripts/settings_v2/pages_hud.gd")
const _PagesComplex := preload("res://scripts/settings_v2/pages_complex.gd")

const NAV_GROUPS := [
	{
		"title": "System",
		"items": [
			["profiles", "Profiles"],
			["connection", "Connection & Perf"],
			["audio", "Audio"],
			["obs_window", "OBS & Window"],
		],
	},
	{
		"title": "Canvas & Background",
		"items": [
			["live_water", "Live Water"],
			["starting_soon", "Starting Soon"],
			["ui_panels", "UI Panels (Chrome)"],
		],
	},
	{
		"title": "Toasts & Alerts",
		"items": [
			["alerts", "Command Alerts"],
			["tip_toasts", "Custom Tip Toasts"],
			["paid_notices", "Paid Notices"],
			["first_words", "Welcome Toasts"],
		],
	},
	{
		"title": "HUD Widgets",
		"items": [
			["chat_spend", "Chat Spend"],
			["free_promos", "Free Promos"],
			["double_points", "2x Points"],
			["nine_challenge", "9-Challenge Deaths"],
			["viewer_counts", "Viewer Counts"],
			["bestiary", "Bestiary"],
			["summon_march", "Summon March"],
			["id_overlay", "ID Overlay"],
			["talents", "Talents"],
			["earnings", "Monthly Earnings"],
		],
	},
	{
		"title": "Overview",
		"items": [
			["scene_gates", "Scene Gates & Layers"],
		],
	},
]

var _ui: _UIV2
var _pages_system: _PagesSystem
var _pages_canvas: _PagesCanvas
var _pages_toasts: _PagesToasts
var _pages_hud: _PagesHud
var _pages_complex: _PagesComplex

var _pages: Dictionary = {}  # page_id -> Control
var _nav_tree: Tree
var _nav_items: Dictionary = {}  # page_id -> TreeItem
var _group_items: Array[TreeItem] = []
var _search_edit: LineEdit
var _page_host: Control
var _active_page_id: String = "profiles"

var _gate_registry: Dictionary = {}  # "h|key|bucket" -> Array[CheckBox]
var _z_registry: Dictionary = {}  # "h|key" -> Array[SpinBox]

var _live_apply_btn: CheckButton
var _status_label: Label
var _path_label: Label
var _apply_btn: Button
var _discard_btn: Button
var _live_timer: Timer
var _close_confirm: ConfirmationDialog

var _syncing: bool = false
var _mirroring: bool = false
var _dirty: bool = false
var _live_preview_active: bool = false


func _ready() -> void:
	title = "SPD Companion — Settings v2"
	if "force_native" in self:
		set("force_native", true)
	transient = false
	exclusive = false
	min_size = Vector2i(860, 560)
	initial_position = Window.WINDOW_INITIAL_POSITION_CENTER_MAIN_WINDOW_SCREEN
	theme = _ThemeV2.build_theme()

	close_requested.connect(_on_close_requested)
	visibility_changed.connect(_on_visibility_changed)
	_apply_saved_window_size()
	_build_ui()

	_live_timer = Timer.new()
	_live_timer.one_shot = true
	_live_timer.wait_time = 0.15
	_live_timer.timeout.connect(_on_live_preview_timeout)
	add_child(_live_timer)

	if HubClient != null:
		HubClient.connected_to_hub.connect(func() -> void:
			if _pages_system:
				_pages_system.refresh_hub_status()
		)
		HubClient.disconnected_from_hub.connect(func() -> void:
			if _pages_system:
				_pages_system.refresh_hub_status()
		)
		HubClient.connection_status_changed.connect(func(_c: Dictionary) -> void:
			if _pages_system:
				_pages_system.refresh_hub_status()
		)
		HubClient.settings_synced.connect(_on_hub_settings_synced)
		HubClient.hub_error_received.connect(_on_hub_error)
	if EarningsState != null and not EarningsState.state_changed.is_connected(_on_earnings_changed):
		EarningsState.state_changed.connect(_on_earnings_changed)
	if not CompanionConfig.profiles_changed.is_connected(_on_profiles_changed):
		CompanionConfig.profiles_changed.connect(_on_profiles_changed)

	_sync_from_config()


func _on_visibility_changed() -> void:
	if visible:
		_apply_saved_window_size()
		_sync_from_config()
	else:
		_remember_window_size()


func _on_close_requested() -> void:
	if _dirty or _live_preview_active:
		if _close_confirm:
			_close_confirm.popup_centered()
		return
	_remember_window_size()
	hide()


func _apply_saved_window_size() -> void:
	var w := clampi(CompanionConfig.settings_v2_window_width_px, min_size.x, 3840)
	var h := clampi(CompanionConfig.settings_v2_window_height_px, min_size.y, 2160)
	size = Vector2i(w, h)


func _remember_window_size() -> void:
	if size.x < min_size.x or size.y < min_size.y:
		return
	if (
		CompanionConfig.settings_v2_window_width_px == size.x
		and CompanionConfig.settings_v2_window_height_px == size.y
	):
		return
	CompanionConfig.settings_v2_window_width_px = size.x
	CompanionConfig.settings_v2_window_height_px = size.y
	CompanionConfig.save_settings_quiet()


func _build_ui() -> void:
	var bg := ColorRect.new()
	bg.color = _ThemeV2.BG_WINDOW
	bg.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(bg)

	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	add_child(margin)

	var outer := VBoxContainer.new()
	outer.add_theme_constant_override("separation", 10)
	margin.add_child(outer)

	var body := HBoxContainer.new()
	body.size_flags_vertical = Control.SIZE_EXPAND_FILL
	body.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	body.add_theme_constant_override("separation", 12)
	outer.add_child(body)

	# Left sidebar
	var side_panel := PanelContainer.new()
	side_panel.add_theme_stylebox_override("panel", _ThemeV2.sidebar_style())
	side_panel.custom_minimum_size = Vector2(240, 0)
	side_panel.size_flags_vertical = Control.SIZE_EXPAND_FILL
	body.add_child(side_panel)

	var side_vb := VBoxContainer.new()
	side_vb.add_theme_constant_override("separation", 8)
	side_panel.add_child(side_vb)

	_search_edit = LineEdit.new()
	_search_edit.placeholder_text = "Search settings..."
	_search_edit.clear_button_enabled = true
	_search_edit.text_changed.connect(_on_search_changed)
	side_vb.add_child(_search_edit)

	_nav_tree = Tree.new()
	_nav_tree.hide_root = true
	_nav_tree.select_mode = Tree.SELECT_SINGLE
	_nav_tree.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_nav_tree.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_nav_tree.item_selected.connect(_on_nav_item_selected)
	side_vb.add_child(_nav_tree)

	# Right page host
	_page_host = Control.new()
	_page_host.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_page_host.size_flags_vertical = Control.SIZE_EXPAND_FILL
	body.add_child(_page_host)

	# Instantiate UI kit & page modules
	_ui = _UIV2.new(
		_on_any_control_dirty,
		func() -> bool: return _syncing or _mirroring,
		_on_sync_gate,
		_on_sync_layer_z
	)

	var ctx := {
		"add_page": _register_page,
		"gate_registry": _gate_registry,
		"z_registry": _z_registry,
		"host_window": self,
		"on_apply_and_save": _on_apply_pressed,
		"on_request_sync": _sync_from_config,
	}

	_pages_system = _PagesSystem.new()
	_pages_canvas = _PagesCanvas.new()
	_pages_toasts = _PagesToasts.new()
	_pages_hud = _PagesHud.new()
	_pages_complex = _PagesComplex.new()

	_pages_system.build(_ui, ctx)
	_pages_canvas.build(_ui, ctx)
	_pages_toasts.build(_ui, ctx)
	_pages_hud.build(_ui, ctx)
	_pages_complex.build(_ui, ctx)

	_populate_nav_tree("")
	_show_page("profiles")

	# Footer bar
	var footer_panel := PanelContainer.new()
	footer_panel.add_theme_stylebox_override("panel", _ThemeV2.footer_style())
	outer.add_child(footer_panel)

	var footer_vb := VBoxContainer.new()
	footer_vb.add_theme_constant_override("separation", 6)
	footer_panel.add_child(footer_vb)

	var footer_row := HBoxContainer.new()
	footer_row.add_theme_constant_override("separation", 10)
	footer_vb.add_child(footer_row)

	_live_apply_btn = CheckButton.new()
	_live_apply_btn.text = "Live Apply (preview)"
	_live_apply_btn.tooltip_text = "Preview changes on the Companion canvas in real time without saving or pushing to Hub."
	_live_apply_btn.toggled.connect(_on_live_apply_toggled)
	footer_row.add_child(_live_apply_btn)

	_status_label = Label.new()
	_status_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_status_label.add_theme_font_size_override("font_size", 12)
	footer_row.add_child(_status_label)

	_discard_btn = Button.new()
	_discard_btn.text = "Discard"
	_discard_btn.tooltip_text = "Reload saved settings from disk and revert unapplied edits."
	_discard_btn.pressed.connect(_on_discard_pressed)
	footer_row.add_child(_discard_btn)

	if OS.has_feature("editor"):
		var ship := Button.new()
		ship.text = "Save as export defaults"
		ship.tooltip_text = "Copy current settings into res://defaults/ and bump defaults_revision."
		ship.pressed.connect(_on_save_as_export_defaults)
		footer_row.add_child(ship)

	_apply_btn = Button.new()
	_apply_btn.text = "Apply & Save"
	_apply_btn.add_theme_stylebox_override("normal", _ThemeV2.primary_button_style())
	_apply_btn.add_theme_stylebox_override("hover", _ThemeV2.primary_button_hover_style())
	_apply_btn.add_theme_stylebox_override("pressed", _ThemeV2.primary_button_pressed_style())
	_apply_btn.pressed.connect(_on_apply_pressed)
	footer_row.add_child(_apply_btn)

	var close_btn := Button.new()
	close_btn.text = "Close"
	close_btn.pressed.connect(_on_close_requested)
	footer_row.add_child(close_btn)

	_path_label = Label.new()
	_path_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_path_label.add_theme_font_size_override("font_size", 11)
	_path_label.add_theme_color_override("font_color", _ThemeV2.TEXT_MUTED)
	footer_vb.add_child(_path_label)

	_close_confirm = ConfirmationDialog.new()
	if "force_native" in _close_confirm:
		_close_confirm.set("force_native", true)
	_close_confirm.title = "Unsaved changes"
	_close_confirm.dialog_text = "You have unsaved changes. Save before closing Settings v2?"
	_close_confirm.ok_button_text = "Save & Close"
	_close_confirm.cancel_button_text = "Cancel"
	var discard_close := _close_confirm.add_button("Discard & Close", true, "discard_close")
	discard_close.pressed.connect(func() -> void:
		_close_confirm.hide()
		_on_discard_pressed()
		_remember_window_size()
		hide()
	)
	_close_confirm.confirmed.connect(func() -> void:
		_on_apply_pressed()
		_remember_window_size()
		hide()
	)
	add_child(_close_confirm)


func _register_page(page_id: String, ctrl: Control) -> void:
	ctrl.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	ctrl.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	ctrl.size_flags_vertical = Control.SIZE_EXPAND_FILL
	ctrl.visible = false
	_page_host.add_child(ctrl)
	_pages[page_id] = ctrl


func _populate_nav_tree(query: String, matched_pages: Dictionary = {}) -> void:
	if _nav_tree == null:
		return
	_nav_tree.clear()
	_nav_items.clear()
	_group_items.clear()

	var root := _nav_tree.create_item()
	var q := query.strip_edges().to_lower()

	for grp in NAV_GROUPS:
		var grp_title: String = str(grp["title"])
		var visible_items: Array = []
		for pair in grp["items"]:
			var pid: String = str(pair[0])
			var plabel: String = str(pair[1])
			if q.is_empty():
				visible_items.append(pair)
			else:
				var title_hit := plabel.to_lower().find(q) >= 0 or grp_title.to_lower().find(q) >= 0
				if title_hit or matched_pages.has(pid):
					visible_items.append(pair)

		if visible_items.is_empty():
			continue

		var g_item := _nav_tree.create_item(root)
		g_item.set_text(0, grp_title.to_upper())
		g_item.set_selectable(0, false)
		g_item.set_custom_color(0, _ThemeV2.TEXT_MUTED)
		g_item.collapsed = false
		_group_items.append(g_item)

		for pair in visible_items:
			var pid: String = str(pair[0])
			var plabel: String = str(pair[1])
			var item := _nav_tree.create_item(g_item)
			item.set_text(0, plabel)
			item.set_metadata(0, pid)
			_nav_items[pid] = item
			if pid == _active_page_id:
				item.select(0)


func _on_nav_item_selected() -> void:
	var sel := _nav_tree.get_selected()
	if sel == null:
		return
	var meta: Variant = sel.get_metadata(0)
	if typeof(meta) == TYPE_STRING and not str(meta).is_empty():
		_show_page(str(meta))


func _show_page(page_id: String) -> void:
	if not _pages.has(page_id):
		return
	_active_page_id = page_id
	for k in _pages.keys():
		(_pages[k] as Control).visible = (str(k) == page_id)
	if _nav_items.has(page_id):
		var item: TreeItem = _nav_items[page_id] as TreeItem
		if item and not item.is_selected(0):
			item.select(0)


func _on_search_changed(new_text: String) -> void:
	var hits: Dictionary = _ui.matching_pages_for_query(new_text)
	_populate_nav_tree(new_text, hits)
	var q := new_text.strip_edges()
	if not q.is_empty() and not _nav_items.has(_active_page_id) and not _nav_items.is_empty():
		for first_pid in _nav_items.keys():
			_show_page(str(first_pid))
			break


func _on_any_control_dirty() -> void:
	if _syncing or _mirroring:
		return
	_dirty = true
	_update_status_ui()
	if _live_apply_btn and _live_apply_btn.button_pressed and _live_timer:
		_live_timer.start()


func _on_live_apply_toggled(on: bool) -> void:
	if on and _dirty:
		_on_live_preview_timeout()
	_update_status_ui()


func _on_live_preview_timeout() -> void:
	if not (_live_apply_btn and _live_apply_btn.button_pressed):
		return
	_apply_to_config_memory()
	CompanionConfig.emit_live_preview()
	_live_preview_active = true
	_update_status_ui()


func _update_status_ui() -> void:
	if _apply_btn:
		_apply_btn.text = "Apply & Save *" if _dirty else "Apply & Save"
	if _discard_btn:
		_discard_btn.disabled = not (_dirty or _live_preview_active)
	if _status_label:
		if _live_preview_active and _dirty:
			_status_label.text = "Live previewing on canvas (unsaved — click Apply & Save to persist)"
			_status_label.add_theme_color_override("font_color", _ThemeV2.TEXT_DIRTY)
		elif _dirty:
			_status_label.text = "Unsaved changes"
			_status_label.add_theme_color_override("font_color", _ThemeV2.TEXT_DIRTY)
		else:
			_status_label.text = "Saved"
			_status_label.add_theme_color_override("font_color", _ThemeV2.TEXT_SAVED)


func _on_sync_gate(
	layout_id: String, element_key: String, bucket: String, pressed: bool, source_cb: CheckBox
) -> void:
	if _syncing or _mirroring:
		return
	_mirroring = true
	var g_key := "%s|%s|%s" % [layout_id, element_key, bucket]
	var list: Array = _gate_registry.get(g_key, [])
	for cb_v in list:
		var cb := cb_v as CheckBox
		if cb and cb != source_cb:
			cb.set_pressed_no_signal(pressed)
	_mirroring = false


func _on_sync_layer_z(
	layout_id: String, element_key: String, val: int, source_sb: SpinBox
) -> void:
	if _syncing or _mirroring:
		return
	_mirroring = true
	var z_key := "%s|%s" % [layout_id, element_key]
	var list: Array = _z_registry.get(z_key, [])
	for sb_v in list:
		var sb := sb_v as SpinBox
		if sb and sb != source_sb:
			sb.set_value_no_signal(val)
	_mirroring = false


func _sync_from_config() -> void:
	_syncing = true
	_pages_system.sync_from_config()
	_pages_canvas.sync_from_config()
	_pages_toasts.sync_from_config()
	_pages_hud.sync_from_config()
	_pages_complex.sync_from_config()
	_sync_gates_and_z_from_config()
	_syncing = false
	_dirty = false
	_live_preview_active = false
	_update_status_ui()
	_update_path_hint()


func _sync_gates_and_z_from_config() -> void:
	CompanionConfig.ensure_main_scene_show()
	CompanionConfig.ensure_main_layer_z()
	var h_gates: Dictionary = CompanionConfig.main_scene_show
	var h_z: Dictionary = CompanionConfig.main_layer_z
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()
	L.ensure_scene_show()
	L.ensure_layer_z()
	var v_gates: Dictionary = L.scene_show
	var v_z: Dictionary = L.layer_z
	var def_z := UiLayoutData.default_layer_z()

	for key in UiLayoutData.element_keys():
		var he: Dictionary = UiLayoutData.normalize_scene_entry(
			h_gates.get(key, null), {"pause": true, "main": true, "other": true}
		)
		var ve: Dictionary = UiLayoutData.normalize_scene_entry(
			v_gates.get(key, null), {"pause": true, "main": true, "other": true}
		)
		for bucket in ["pause", "main", "other"]:
			for cb_v in _gate_registry.get("h|%s|%s" % [key, bucket], []):
				var cb := cb_v as CheckBox
				if cb:
					cb.set_pressed_no_signal(bool(he.get(bucket, true)))
			for cb_v in _gate_registry.get("v|%s|%s" % [key, bucket], []):
				var cb := cb_v as CheckBox
				if cb:
					cb.set_pressed_no_signal(bool(ve.get(bucket, true)))

		var hz_val := int(h_z.get(key, def_z.get(key, 0)))
		var vz_val := int(v_z.get(key, def_z.get(key, 0)))
		for sb_v in _z_registry.get("h|%s" % key, []):
			var sb := sb_v as SpinBox
			if sb:
				sb.set_value_no_signal(hz_val)
		for sb_v in _z_registry.get("v|%s" % key, []):
			var sb := sb_v as SpinBox
			if sb:
				sb.set_value_no_signal(vz_val)


func _apply_to_config_memory() -> void:
	_pages_system.apply_to_config()
	_pages_canvas.apply_to_config()
	_pages_toasts.apply_to_config()
	_pages_hud.apply_to_config()
	_pages_complex.apply_to_config()
	_apply_gates_and_z_to_config()


func _apply_gates_and_z_to_config() -> void:
	var h_gates: Dictionary = {}
	var v_gates: Dictionary = {}
	var h_z: Dictionary = {}
	var v_z: Dictionary = {}
	var def_z := UiLayoutData.default_layer_z()

	for key in UiLayoutData.element_keys():
		var he := {}
		var ve := {}
		for bucket in ["pause", "main", "other"]:
			var h_list: Array = _gate_registry.get("h|%s|%s" % [key, bucket], [])
			var v_list: Array = _gate_registry.get("v|%s|%s" % [key, bucket], [])
			he[bucket] = (h_list[0] as CheckBox).button_pressed if not h_list.is_empty() else true
			ve[bucket] = (v_list[0] as CheckBox).button_pressed if not v_list.is_empty() else true
		h_gates[key] = he
		v_gates[key] = ve

		var hz_list: Array = _z_registry.get("h|%s" % key, [])
		var vz_list: Array = _z_registry.get("v|%s" % key, [])
		h_z[key] = clampi(
			int((hz_list[0] as SpinBox).value) if not hz_list.is_empty() else int(def_z.get(key, 0)),
			UiLayoutData.LAYER_Z_MIN,
			UiLayoutData.LAYER_Z_MAX
		)
		v_z[key] = clampi(
			int((vz_list[0] as SpinBox).value) if not vz_list.is_empty() else int(def_z.get(key, 0)),
			UiLayoutData.LAYER_Z_MIN,
			UiLayoutData.LAYER_Z_MAX
		)

	CompanionConfig.main_scene_show = h_gates
	CompanionConfig.ensure_main_scene_show()
	CompanionConfig.main_layer_z = h_z
	CompanionConfig.ensure_main_layer_z()

	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	var VL: UiLayoutData = CompanionConfig.vertical_layout
	VL.scene_show = v_gates
	VL.ensure_scene_show()
	VL.layer_z = v_z
	VL.ensure_layer_z()

	# Keep vertical master toggles consistent with both the widget checkbox and scene gates.
	VL.show_title = VL.show_title and VL.allows_scene("title", CompanionConfig.SCENE_UNKNOWN)
	VL.show_live_water = VL.show_live_water and VL.allows_scene("live_water", CompanionConfig.SCENE_UNKNOWN)
	VL.show_chrome_boxes = VL.show_chrome_boxes and VL.allows_scene("chrome_boxes", CompanionConfig.SCENE_UNKNOWN)
	VL.show_id_overlay = VL.show_id_overlay and VL.allows_scene("id_overlay", CompanionConfig.SCENE_UNKNOWN)
	VL.show_alerts = VL.show_alerts and VL.allows_scene("alerts", CompanionConfig.SCENE_UNKNOWN)
	VL.show_tip_toasts = VL.show_tip_toasts and VL.allows_scene("tip_toasts", CompanionConfig.SCENE_UNKNOWN)
	VL.show_paid_notices = VL.show_paid_notices and VL.allows_scene("paid_notices", CompanionConfig.SCENE_UNKNOWN)
	VL.show_first_words = VL.show_first_words and VL.allows_scene("first_words", CompanionConfig.SCENE_UNKNOWN)
	VL.show_bestiary = VL.show_bestiary and VL.allows_scene("bestiary", CompanionConfig.SCENE_UNKNOWN)
	VL.show_summon_march = VL.show_summon_march and VL.allows_scene("summon_march", CompanionConfig.SCENE_UNKNOWN)
	VL.show_spend_indicator = VL.show_spend_indicator and VL.allows_scene("spend_indicator", CompanionConfig.SCENE_UNKNOWN)
	VL.show_free_promos = VL.show_free_promos and VL.allows_scene("free_promos", CompanionConfig.SCENE_UNKNOWN)
	VL.show_double_points = VL.show_double_points and VL.allows_scene("double_points", CompanionConfig.SCENE_UNKNOWN)
	VL.show_nine_challenge_deaths = VL.show_nine_challenge_deaths and VL.allows_scene("nine_challenge_deaths", CompanionConfig.SCENE_UNKNOWN)
	VL.show_viewer_counts = VL.show_viewer_counts and VL.allows_scene("viewer_counts", CompanionConfig.SCENE_UNKNOWN)
	VL.show_starting_soon = VL.show_starting_soon and VL.allows_scene("starting_soon", CompanionConfig.SCENE_UNKNOWN)
	VL.show_talents = VL.show_talents and VL.allows_scene("talents", CompanionConfig.SCENE_UNKNOWN)
	VL.show_earnings = VL.show_earnings and VL.allows_scene("earnings", CompanionConfig.SCENE_UNKNOWN)

	var paid_h: Dictionary = CompanionConfig.main_scene_show.get("paid_notices", {})
	CompanionConfig.paid_notice_show_on_pause = bool(paid_h.get("pause", true))
	CompanionConfig.paid_notice_show_on_live = (
		bool(paid_h.get("main", true)) or bool(paid_h.get("other", true))
	)


func _on_apply_pressed() -> void:
	if _live_timer:
		_live_timer.stop()
	_apply_to_config_memory()
	CompanionConfig.save_settings()
	_pages_canvas.refresh_chrome_after_save()
	_pages_system.refresh_hub_status()
	_dirty = false
	_live_preview_active = false
	_update_status_ui()
	_update_path_hint()


func _on_discard_pressed() -> void:
	if _live_timer:
		_live_timer.stop()
	CompanionConfig.load_settings()
	_sync_from_config()


func _on_save_as_export_defaults() -> void:
	_on_apply_pressed()
	var err: String = CompanionConfig.save_as_shipped_defaults()
	if _path_label:
		if err.is_empty():
			_path_label.text = (
				"Export defaults saved (revision %d) → %s"
				% [CompanionConfig.defaults_revision, CompanionConfig.SHIPPED_DEFAULTS_PATH]
			)
		else:
			_path_label.text = "Export defaults failed: %s" % err
	_sync_from_config()


func _update_path_hint(custom_msg: String = "") -> void:
	if _path_label == null:
		return
	if not custom_msg.is_empty():
		_path_label.text = custom_msg
		return
	_path_label.text = (
		"Saved to: %s · Shipped defaults rev %d · Shift+F2 toggles Settings v2 · F2 opens classic v1 · F4 vertical"
		% [CompanionConfig.SETTINGS_PATH, CompanionConfig.defaults_revision]
	)


func _on_hub_settings_synced(
	profile_name: String, _profiles: PackedStringArray, _revision: int, _source: String
) -> void:
	if visible:
		_sync_from_config()
	else:
		if _pages_system:
			_pages_system.refresh_hub_status()
			_pages_system.refresh_profiles_list(profile_name)


func _on_hub_error(code: String, message: String, ref_type: String) -> void:
	if _pages_system:
		_pages_system.on_hub_error(code, message, ref_type)
	if _pages_complex:
		_pages_complex.on_hub_error(code, message, ref_type)


func _on_earnings_changed() -> void:
	if _pages_complex:
		_pages_complex.refresh_earnings_status()


func _on_profiles_changed() -> void:
	if _pages_system:
		_pages_system.refresh_profiles_list()
