extends RefCounted

## System & Overview pages for Settings v2:
## - profiles
## - connection
## - audio
## - obs_window
## - scene_gates (Scene Gates & Layer Order + Vertical master)

const _ThemeV2 := preload("res://scripts/settings_v2/settings_v2_theme.gd")
const _UIV2 := preload("res://scripts/settings_v2/settings_v2_ui.gd")

var _ui: _UIV2
var _ctx: Dictionary

# Profiles
var _profiles_list: ItemList
var _profile_name_edit: LineEdit
var _profile_active_label: Label
var _profile_status_label: Label
var _profile_load_btn: Button
var _profile_update_btn: Button
var _profile_rename_btn: Button
var _profile_delete_btn: Button
var _profile_restore_backup_btn: Button
var _profile_confirm_dialog: ConfirmationDialog
var _profile_pending_action: String = ""
var _profile_pending_target: String = ""

# Connection & Performance
var _hub_ws_url: LineEdit
var _hub_recon: SpinBox
var _hub_status: Label
var _hud_status_panel: CheckBox
var _render_max_fps: SpinBox

# Audio
var _audio_device: OptionButton
var _audio_volume: SpinBox
var _audio_mute: CheckBox
var _shatter_sfx_on: CheckBox

# OBS & Window
var _obs_on: CheckBox
var _obs_scene: LineEdit
var _obs_main_scene: LineEdit
var _obs_log_scene: CheckBox
var _win_transparent: CheckBox
var _win_chroma_h: CheckBox

# Overview: Vertical master + Scene Gates + Layer Order
var _vert_enabled: CheckBox
var _title_vert_show: CheckBox


func build(ui: _UIV2, ctx: Dictionary) -> void:
	_ui = ui
	_ctx = ctx
	_build_profiles_page()
	_build_connection_page()
	_build_audio_page()
	_build_obs_window_page()
	_build_scene_gates_page()


func _build_profiles_page() -> void:
	var pid := "profiles"
	var shell: Dictionary = _ui.make_page_shell(
		"Profiles",
		"Save, load, and manage full companion config snapshots in user://profiles/ and Stream Hub."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var card := _ui.make_card(body, "Saved profiles")
	_profile_active_label = Label.new()
	_profile_active_label.add_theme_color_override("font_color", _ThemeV2.ACCENT)
	card.add_child(_profile_active_label)

	_profiles_list = ItemList.new()
	_profiles_list.custom_minimum_size = Vector2(0, 220)
	_profiles_list.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_profiles_list.select_mode = ItemList.SELECT_SINGLE
	_profiles_list.item_selected.connect(_on_profile_selected)
	_profiles_list.item_activated.connect(_on_profile_item_activated)
	card.add_child(_profiles_list)
	_ui.register_searchable(pid, _profiles_list, "profile snapshot list load")

	var sel_btns := HBoxContainer.new()
	sel_btns.add_theme_constant_override("separation", 8)
	_profile_load_btn = Button.new()
	_profile_load_btn.text = "Load selected"
	_profile_load_btn.pressed.connect(_on_profile_load_pressed)
	_profile_update_btn = Button.new()
	_profile_update_btn.text = "Update selected"
	_profile_update_btn.tooltip_text = "Apply current edits and overwrite the selected profile."
	_profile_update_btn.pressed.connect(_on_profile_update_pressed)
	_profile_rename_btn = Button.new()
	_profile_rename_btn.text = "Rename selected"
	_profile_rename_btn.tooltip_text = "Rename the selected profile to the name entered below."
	_profile_rename_btn.pressed.connect(_on_profile_rename_pressed)
	_profile_delete_btn = Button.new()
	_profile_delete_btn.text = "Delete selected"
	_profile_delete_btn.pressed.connect(_on_profile_delete_pressed)
	sel_btns.add_child(_profile_load_btn)
	sel_btns.add_child(_profile_update_btn)
	sel_btns.add_child(_profile_rename_btn)
	sel_btns.add_child(_profile_delete_btn)
	card.add_child(sel_btns)

	var mgmt_card := _ui.make_card(body, "Save or manage")
	_profile_name_edit = _ui.line("e.g. main, muted, vertical-only")
	_ui.add_row(mgmt_card, "Profile name", _profile_name_edit, pid, "profile name save rename", false)

	var mgmt_btns := HBoxContainer.new()
	mgmt_btns.add_theme_constant_override("separation", 8)
	var save_btn := Button.new()
	save_btn.text = "Save current as profile"
	save_btn.tooltip_text = "Apply current edits and save them under the profile name above."
	save_btn.pressed.connect(_on_profile_save_new_pressed)
	var refresh_btn := Button.new()
	refresh_btn.text = "Refresh"
	refresh_btn.pressed.connect(func() -> void: refresh_profiles_list())
	var open_dir_btn := Button.new()
	open_dir_btn.text = "Open profiles folder"
	open_dir_btn.pressed.connect(_on_open_profiles_folder_pressed)
	_profile_restore_backup_btn = Button.new()
	_profile_restore_backup_btn.text = "Restore pre-load backup"
	_profile_restore_backup_btn.tooltip_text = "Restore settings automatically saved before your last profile load."
	_profile_restore_backup_btn.pressed.connect(_on_profile_restore_backup_pressed)
	mgmt_btns.add_child(save_btn)
	mgmt_btns.add_child(refresh_btn)
	mgmt_btns.add_child(open_dir_btn)
	mgmt_btns.add_child(_profile_restore_backup_btn)
	mgmt_card.add_child(mgmt_btns)

	_profile_status_label = _ui.make_note(mgmt_card, "")

	var host_win: Window = _ctx["host_window"] as Window
	if _profile_confirm_dialog == null and host_win != null:
		_profile_confirm_dialog = ConfirmationDialog.new()
		if "force_native" in _profile_confirm_dialog:
			_profile_confirm_dialog.set("force_native", true)
		_profile_confirm_dialog.confirmed.connect(_on_profile_dialog_confirmed)
		_profile_confirm_dialog.canceled.connect(_on_profile_dialog_canceled)
		host_win.add_child(_profile_confirm_dialog)


func _build_connection_page() -> void:
	var pid := "connection"
	var shell: Dictionary = _ui.make_page_shell(
		"Connection & Performance",
		"Single WebSocket transport to Stream Hub plus Companion framerate and HUD visibility."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var hub_card := _ui.make_card(
		body,
		"Stream Hub (single WebSocket)",
		"Game snapshots, alerts, SFX, OBS scenes, viewer counts, promos, earnings, and settings sync flow through one WebSocket. Secrets live in runtime/data/secrets.env."
	)
	_hub_ws_url = _ui.line(CompanionConfig.DEFAULT_HUB_WS_URL)
	_hub_recon = _ui.spin_f(0.5, 120.0, 0.5)
	_ui.add_row(hub_card, "Stream Hub WebSocket URL", _hub_ws_url, pid, "hub ws url websocket port 5000")
	_ui.add_row(hub_card, "Reconnect interval (sec)", _hub_recon, pid, "reconnect interval timeout")

	_hub_status = Label.new()
	_hub_status.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_hub_status.add_theme_color_override("font_color", _ThemeV2.TEXT_MUTED)
	hub_card.add_child(_hub_status)

	var hub_btns := HBoxContainer.new()
	hub_btns.add_theme_constant_override("separation", 8)
	var recon_btn := Button.new()
	recon_btn.text = "Reconnect & resync"
	recon_btn.pressed.connect(_on_hub_reconnect_pressed)
	var push_btn := Button.new()
	push_btn.text = "Push settings to Hub"
	push_btn.pressed.connect(_on_hub_push_pressed)
	hub_btns.add_child(recon_btn)
	hub_btns.add_child(push_btn)
	hub_card.add_child(hub_btns)

	var perf_card := _ui.make_card(body, "Display & Performance")
	_hud_status_panel = CheckBox.new()
	_hud_status_panel.text = "Visible on main canvas (F3 toggles)"
	_render_max_fps = _ui.spin_i(0, 480)
	_ui.add_row(perf_card, "Connection status HUD", _hud_status_panel, pid, "f3 status panel hud")
	_ui.add_row(perf_card, "Max FPS cap (0 = unlimited; 30–60 lowers GPU)", _render_max_fps, pid, "fps framerate cap performance gpu")


func _build_audio_page() -> void:
	var pid := "audio"
	var shell: Dictionary = _ui.make_page_shell(
		"Audio",
		"Playback device for Companion SFX (!fard, !summon, shatter, alerts). Volume, mute, and shatter SFX sync live with Stream Hub."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var card := _ui.make_card(body, "Output")
	_audio_device = OptionButton.new()
	_audio_device.custom_minimum_size = Vector2(280, 0)
	_audio_volume = _ui.spin_f(0.0, 1.5, 0.05, true)
	_audio_mute = CheckBox.new()
	_audio_mute.text = "Mute all Companion SFX"
	_shatter_sfx_on = CheckBox.new()
	_shatter_sfx_on.text = "Play Shatter Event SFX"

	_ui.add_row(card, "Playback device", _audio_device, pid, "audio output speaker device")
	_ui.add_row(card, "Master volume (0–1.5)", _audio_volume, pid, "audio volume gain")
	_ui.add_row(card, "Mute", _audio_mute, pid, "audio mute")
	_ui.add_row(card, "Shatter Event SFX", _shatter_sfx_on, pid, "shatter event sfx sound")

	var btns := HBoxContainer.new()
	btns.add_theme_constant_override("separation", 8)
	var refresh_dev := Button.new()
	refresh_dev.text = "Refresh devices"
	refresh_dev.pressed.connect(refresh_audio_devices)
	var test_sfx := Button.new()
	test_sfx.text = "Test shatter SFX"
	test_sfx.pressed.connect(_on_test_shatter_sfx)
	btns.add_child(refresh_dev)
	btns.add_child(test_sfx)
	card.add_child(btns)


func _build_obs_window_page() -> void:
	var pid := "obs_window"
	var shell: Dictionary = _ui.make_page_shell(
		"OBS & Window",
		"OBS program scene matching (relayed from Stream Hub) and window transparency / chroma-key settings."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var obs_card := _ui.make_card(
		body,
		"OBS scene sync (via Stream Hub)",
		"Stream Hub connects to OBS WebSocket and relays scene changes here. Host/port/password live in runtime/data/secrets.env."
	)
	_obs_on = CheckBox.new()
	_obs_on.text = "Enable automatic layout sync from OBS program scene"
	_obs_scene = _ui.line("PAUSE")
	_obs_main_scene = _ui.line("MAIN")
	_obs_log_scene = CheckBox.new()
	_obs_log_scene.text = "Log program scene changes to Output (debug)"
	_ui.add_row(obs_card, "OBS scene sync", _obs_on, pid, "obs scene sync")
	_ui.add_row(obs_card, "LIVE - PAUSE if scene name contains", _obs_scene, pid, "obs pause scene substring")
	_ui.add_row(obs_card, "LIVE - MAIN if scene name contains", _obs_main_scene, pid, "obs main scene substring")
	_ui.add_row(obs_card, "Debug logging", _obs_log_scene, pid, "obs log debug scene")

	var win_card := _ui.make_card(body, "Window capture & Chroma")
	_win_transparent = CheckBox.new()
	_win_transparent.text = "Transparent window (OBS sees layers beneath gaps)"
	_win_chroma_h = CheckBox.new()
	_win_chroma_h.text = "Horizontal chroma fill (pink hole for BitBlt Color Key)"
	_ui.add_row(win_card, "Per-pixel transparency", _win_transparent, pid, "transparent window alpha obs")
	_ui.add_row(win_card, "Horizontal chroma fill", _win_chroma_h, pid, "chroma fill pink color key bitblt")


func _build_scene_gates_page() -> void:
	var pid := "scene_gates"
	var shell: Dictionary = _ui.make_page_shell(
		"Scene Gates & Layer Order",
		"Bird's-eye matrix for OBS scene visibility (PAUSE / MAIN / Other) and Z-depth stacking order across Main and Vertical.",
		null,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var vert_card := _ui.make_card(body, "Vertical companion pane & Title")
	_vert_enabled = CheckBox.new()
	_vert_enabled.text = "Enable vertical companion pane (1080×1920 atlas at x=1920, F4 toggles)"
	_title_vert_show = CheckBox.new()
	_title_vert_show.text = "Show Title backdrop (pause) in Vertical pane"
	_ui.add_row(vert_card, "Vertical window (F4)", _vert_enabled, pid, "vertical companion f4 atlas portrait")
	_ui.add_row(vert_card, "Vertical Title backdrop", _title_vert_show, pid, "vertical title backdrop pause")

	var tabs := _ui.make_subtabs(body)
	var gate_reg: Dictionary = _ctx["gate_registry"] as Dictionary
	var z_reg: Dictionary = _ctx["z_registry"] as Dictionary

	for layout_pair in [["h", "Main (1920×1080)"], ["v", "Vertical (1080×1920)"]]:
		var layout_id: String = str(layout_pair[0])
		var tab_vb: VBoxContainer = _ui.add_subtab(tabs, str(layout_pair[1]))
		var card := _ui.make_card(
			tab_vb,
			"%s — Visibility & Z-Depth" % str(layout_pair[1]),
			"Higher Layer (Z) numbers draw on top (-20..100). Edits mirror immediately with each widget's Placement card."
		)

		var reset_row := HBoxContainer.new()
		var reset_btn := Button.new()
		reset_btn.text = "Reset all %s layers to defaults" % ("Main" if layout_id == "h" else "Vertical")
		reset_btn.pressed.connect(func() -> void:
			var defs := UiLayoutData.default_layer_z()
			for key in UiLayoutData.element_keys():
				var z_key := "%s|%s" % [layout_id, key]
				var list: Array = z_reg.get(z_key, [])
				var dv := int(defs.get(key, 0))
				for sb_v in list:
					var sb := sb_v as SpinBox
					if sb:
						sb.value = dv
		)
		reset_row.add_child(reset_btn)
		card.add_child(reset_row)

		# Column header
		var hdr := HBoxContainer.new()
		hdr.add_theme_constant_override("separation", 10)
		for col in [["Element", 160], ["PAUSE", 80], ["MAIN", 80], ["Other", 80], ["Layer (Z)", 110]]:
			var hl := Label.new()
			hl.text = str(col[0])
			hl.custom_minimum_size = Vector2(int(col[1]), 0)
			hl.add_theme_font_size_override("font_size", 12)
			hl.add_theme_color_override("font_color", _ThemeV2.TEXT_MUTED)
			hdr.add_child(hl)
		card.add_child(hdr)
		card.add_child(HSeparator.new())

		for key in UiLayoutData.element_keys():
			var pc := PanelContainer.new()
			pc.add_theme_stylebox_override("panel", StyleBoxEmpty.new())
			card.add_child(pc)
			var row := HBoxContainer.new()
			row.add_theme_constant_override("separation", 10)
			pc.add_child(row)

			var el_label := UiLayoutData.element_label(key)
			var lab := Label.new()
			lab.text = el_label
			lab.custom_minimum_size = Vector2(160, 0)
			lab.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
			row.add_child(lab)

			for bucket in ["pause", "main", "other"]:
				var cb := CheckBox.new()
				cb.text = ""
				cb.custom_minimum_size = Vector2(80, 0)
				_ui.watch_control(cb)
				row.add_child(cb)
				var g_key := "%s|%s|%s" % [layout_id, key, bucket]
				if not gate_reg.has(g_key):
					gate_reg[g_key] = []
				(gate_reg[g_key] as Array).append(cb)
				cb.toggled.connect(func(pressed: bool) -> void:
					if _ui.on_sync_gate.is_valid():
						_ui.on_sync_gate.call(layout_id, key, bucket, pressed, cb)
				)

			var z_spin := _ui.spin_i(UiLayoutData.LAYER_Z_MIN, UiLayoutData.LAYER_Z_MAX)
			z_spin.custom_minimum_size = Vector2(110, 0)
			z_spin.tooltip_text = "Default: %d" % int(UiLayoutData.default_layer_z().get(key, 0))
			_ui.watch_control(z_spin)
			row.add_child(z_spin)
			var z_key := "%s|%s" % [layout_id, key]
			if not z_reg.has(z_key):
				z_reg[z_key] = []
			(z_reg[z_key] as Array).append(z_spin)
			z_spin.value_changed.connect(func(val: float) -> void:
				if _ui.on_sync_layer_z.is_valid():
					_ui.on_sync_layer_z.call(layout_id, key, int(val), z_spin)
			)

			_ui.register_searchable(
				pid, pc, "%s %s scene gate layer z depth" % [el_label, key]
			)


func sync_from_config() -> void:
	_hub_ws_url.text = CompanionConfig.hub_ws_url
	_hub_recon.value = CompanionConfig.hub_reconnect_sec
	_hud_status_panel.button_pressed = CompanionConfig.hud_status_panel_visible
	_render_max_fps.value = CompanionConfig.render_max_fps

	refresh_audio_devices()
	_audio_volume.value = CompanionConfig.audio_volume
	_audio_mute.button_pressed = CompanionConfig.audio_mute
	_shatter_sfx_on.button_pressed = CompanionConfig.shatter_sfx_enabled

	_obs_on.button_pressed = CompanionConfig.obs_scene_sync_enabled
	_obs_scene.text = CompanionConfig.obs_pause_scene_name
	_obs_main_scene.text = CompanionConfig.obs_main_scene_name
	_obs_log_scene.button_pressed = CompanionConfig.obs_log_program_scene
	_win_transparent.button_pressed = CompanionConfig.window_per_pixel_transparency_enabled
	_win_chroma_h.button_pressed = CompanionConfig.horizontal_chroma_fill_enabled

	_vert_enabled.button_pressed = CompanionConfig.vertical_window_enabled
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()
	_title_vert_show.button_pressed = L.show_title

	refresh_hub_status()
	refresh_profiles_list()


func apply_to_config() -> void:
	var next_hub_url := _hub_ws_url.text.strip_edges()
	CompanionConfig.hub_ws_url = (
		next_hub_url if not next_hub_url.is_empty() else CompanionConfig.DEFAULT_HUB_WS_URL
	)
	CompanionConfig.hub_reconnect_sec = maxf(0.5, float(_hub_recon.value))
	CompanionConfig.hud_status_panel_visible = _hud_status_panel.button_pressed
	CompanionConfig.render_max_fps = clampi(int(_render_max_fps.value), 0, 480)

	CompanionConfig.audio_output_device = _selected_audio_device()
	CompanionConfig.audio_volume = clampf(float(_audio_volume.value), 0.0, 1.5)
	CompanionConfig.audio_mute = _audio_mute.button_pressed
	CompanionConfig.shatter_sfx_enabled = _shatter_sfx_on.button_pressed

	CompanionConfig.obs_scene_sync_enabled = _obs_on.button_pressed
	CompanionConfig.obs_pause_scene_name = _obs_scene.text.strip_edges()
	CompanionConfig.obs_main_scene_name = _obs_main_scene.text.strip_edges()
	CompanionConfig.obs_log_program_scene = _obs_log_scene.button_pressed
	CompanionConfig.window_per_pixel_transparency_enabled = _win_transparent.button_pressed
	CompanionConfig.horizontal_chroma_fill_enabled = _win_chroma_h.button_pressed

	CompanionConfig.vertical_window_enabled = _vert_enabled.button_pressed
	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	CompanionConfig.vertical_layout.show_title = _title_vert_show.button_pressed


func refresh_hub_status() -> void:
	if _hub_status == null:
		return
	if HubClient == null:
		_hub_status.text = "HubClient unavailable"
		return
	var conn_str := "connected (%s)" % HubClient.connected_url if HubClient.is_connected_to_hub else "disconnected"
	var bridges := "Game:%s · OBS:%s · SB:%s · KOI:%s" % [
		"OK" if HubClient.is_game_connected() else "off",
		"OK" if HubClient.is_obs_connected() else "off",
		"OK" if HubClient.is_streamerbot_connected() else "off",
		"OK" if HubClient.is_casterlabs_connected() else "off",
	]
	_hub_status.text = (
		"Status: %s\nBridges: %s\nActive profile: %s · Settings revision: %d"
		% [conn_str, bridges, HubClient.active_profile, HubClient.settings_revision]
	)


func on_hub_error(code: String, message: String, ref_type: String) -> void:
	var txt := "Hub error (%s): %s" % [code, message] if not message.is_empty() else "Hub error: %s" % code
	if _hub_status:
		refresh_hub_status()
		_hub_status.text += "\n" + txt
	if ref_type.begins_with("profile_") and _profile_status_label:
		_profile_status_label.text = txt


func refresh_audio_devices() -> void:
	if _audio_device == null:
		return
	var previous := ""
	if _audio_device.selected >= 0:
		previous = _audio_device.get_item_text(_audio_device.selected)
	if previous.is_empty():
		previous = CompanionConfig.audio_output_device
	_audio_device.clear()
	var devices := PackedStringArray(["Default"])
	for d in AudioServer.get_output_device_list():
		if not devices.has(d):
			devices.append(d)
	if not previous.is_empty() and not devices.has(previous):
		devices.append(previous)
	var idx := 0
	for i in range(devices.size()):
		_audio_device.add_item(devices[i])
		if devices[i] == previous:
			idx = i
	_audio_device.select(idx)


func _selected_audio_device() -> String:
	if _audio_device and _audio_device.selected >= 0:
		return _audio_device.get_item_text(_audio_device.selected)
	return "Default"


func _on_test_shatter_sfx() -> void:
	CompanionAudio.apply_output_device(_selected_audio_device())
	CompanionAudio.apply_volume(float(_audio_volume.value), _audio_mute.button_pressed)
	CompanionAudio.play_shatter(true)


func _on_hub_reconnect_pressed() -> void:
	var next_hub_url := _hub_ws_url.text.strip_edges()
	CompanionConfig.hub_ws_url = (
		next_hub_url if not next_hub_url.is_empty() else CompanionConfig.DEFAULT_HUB_WS_URL
	)
	CompanionConfig.hub_reconnect_sec = maxf(0.5, float(_hub_recon.value))
	CompanionConfig.save_settings_quiet()
	if HubClient != null:
		HubClient.reconnect_now()
	if _hub_status:
		_hub_status.text = "Reconnecting to %s…" % CompanionConfig.hub_ws_url


func _on_hub_push_pressed() -> void:
	_ctx["on_apply_and_save"].call()
	if HubClient != null and HubClient.is_connected_to_hub:
		if _hub_status:
			_hub_status.text = "Pushed settings to Stream Hub (profile: %s)." % HubClient.active_profile
	elif _hub_status:
		_hub_status.text = "Saved locally (Stream Hub disconnected)."


# --- Profiles ---

func _selected_profile_name() -> String:
	if _profiles_list == null:
		return ""
	var sel := _profiles_list.get_selected_items()
	if sel.is_empty():
		return ""
	var idx: int = sel[0]
	if idx < 0 or idx >= _profiles_list.item_count:
		return ""
	var meta: Variant = _profiles_list.get_item_metadata(idx)
	if typeof(meta) == TYPE_STRING and not str(meta).is_empty():
		return str(meta)
	return _profiles_list.get_item_text(idx)


func refresh_profiles_list(select_name: String = "") -> void:
	if _profiles_list == null:
		return
	var target_name := select_name
	if target_name.is_empty():
		target_name = _selected_profile_name()
	if target_name.is_empty():
		target_name = CompanionConfig.active_profile_name
	var names: Array[String] = []
	if HubClient != null and HubClient.is_connected_to_hub:
		for hp in HubClient.profiles:
			if not names.has(hp):
				names.append(hp)
	else:
		for hp in CompanionConfig.hub_profiles:
			if not names.has(hp):
				names.append(hp)
	for lp in CompanionConfig.list_profiles():
		var already := false
		for existing in names:
			if CompanionConfig.profile_names_equal(existing, lp):
				already = true
				break
		if not already:
			names.append(lp)
	names.sort_custom(func(a: String, b: String) -> bool: return a.nocasecmp_to(b) < 0)
	_profiles_list.clear()
	var selected_idx := -1
	for i in range(names.size()):
		var pname: String = names[i]
		var label := pname
		if (
			not CompanionConfig.active_profile_name.is_empty()
			and CompanionConfig.profile_names_equal(pname, CompanionConfig.active_profile_name)
		):
			label = "%s (active)" % pname
		_profiles_list.add_item(label)
		_profiles_list.set_item_metadata(i, pname)
		if not target_name.is_empty() and CompanionConfig.profile_names_equal(pname, target_name):
			selected_idx = i
	if selected_idx >= 0:
		_profiles_list.select(selected_idx)
	if _profile_active_label:
		var active_txt := CompanionConfig.active_profile_name if not CompanionConfig.active_profile_name.is_empty() else "(none)"
		_profile_active_label.text = "Active profile: %s" % active_txt
	_update_profile_buttons()


func _update_profile_buttons() -> void:
	var has_sel := not _selected_profile_name().is_empty()
	if _profile_load_btn:
		_profile_load_btn.disabled = not has_sel
	if _profile_update_btn:
		_profile_update_btn.disabled = not has_sel
	if _profile_rename_btn:
		_profile_rename_btn.disabled = not has_sel
	if _profile_delete_btn:
		_profile_delete_btn.disabled = not has_sel
	if _profile_restore_backup_btn:
		_profile_restore_backup_btn.disabled = not CompanionConfig.has_pre_load_backup()


func _on_profile_selected(_index: int) -> void:
	var sel := _selected_profile_name()
	if _profile_name_edit and not sel.is_empty():
		_profile_name_edit.text = sel
	_update_profile_buttons()


func _on_profile_item_activated(_index: int) -> void:
	_on_profile_load_pressed()


func _ask_profile_confirm(
	action: String, target: String, dialog_title: String, body_text: String, ok_text: String
) -> void:
	_profile_pending_action = action
	_profile_pending_target = target
	if _profile_confirm_dialog == null:
		return
	_profile_confirm_dialog.title = dialog_title
	_profile_confirm_dialog.dialog_text = body_text
	_profile_confirm_dialog.ok_button_text = ok_text
	_profile_confirm_dialog.popup_centered()


func _on_profile_dialog_canceled() -> void:
	_profile_pending_action = ""
	_profile_pending_target = ""


func _on_profile_dialog_confirmed() -> void:
	var action := _profile_pending_action
	var target := _profile_pending_target
	_profile_pending_action = ""
	_profile_pending_target = ""
	match action:
		"load":
			_execute_profile_load(target)
		"overwrite_new":
			_execute_profile_save(target, false)
		"update":
			_execute_profile_save(target, true)
		"delete":
			_execute_profile_delete(target)
		"restore_backup":
			_execute_restore_pre_load_backup()


func _on_profile_load_pressed() -> void:
	var sel := _selected_profile_name()
	if sel.is_empty():
		if _profile_status_label:
			_profile_status_label.text = "Select a profile to load."
		return
	_ask_profile_confirm(
		"load",
		sel,
		"Load profile",
		"Load profile \"%s\" and replace your current live settings?\n(A backup of your current settings will be saved first.)" % sel,
		"Load"
	)


func _execute_profile_load(sel: String) -> void:
	if sel.is_empty():
		return
	if HubClient != null and HubClient.is_connected_to_hub:
		CompanionConfig.save_pre_load_backup()
		HubClient.send_profile_select(sel)
		if _profile_status_label:
			_profile_status_label.text = "Requested profile \"%s\" from Stream Hub..." % sel
		return
	var err := CompanionConfig.load_profile(sel)
	if not err.is_empty():
		if _profile_status_label:
			_profile_status_label.text = err
		return
	var loaded_name := CompanionConfig.active_profile_name if not CompanionConfig.active_profile_name.is_empty() else sel
	_ctx["on_request_sync"].call()
	refresh_profiles_list(loaded_name)
	if _profile_name_edit:
		_profile_name_edit.text = loaded_name
	if _profile_status_label:
		_profile_status_label.text = "Loaded local profile \"%s\" (Hub disconnected)." % loaded_name


func _on_profile_save_new_pressed() -> void:
	var raw_name := _profile_name_edit.text if _profile_name_edit else ""
	var safe := CompanionConfig.sanitize_profile_name(raw_name)
	if safe.is_empty():
		if _profile_status_label:
			_profile_status_label.text = "Enter a valid profile name (letters, numbers, spaces, '-', '_')."
		return
	var existing := CompanionConfig.resolve_profile_name(safe)
	if existing.is_empty() and HubClient != null:
		for hp in HubClient.profiles:
			if CompanionConfig.profile_names_equal(hp, safe):
				existing = hp
				break
	if not existing.is_empty():
		_ask_profile_confirm(
			"overwrite_new",
			existing,
			"Overwrite profile",
			"Profile \"%s\" already exists. Overwrite it with your current settings?" % existing,
			"Overwrite"
		)
		return
	_execute_profile_save(safe, false)


func _execute_profile_save(target_name: String, is_update: bool) -> void:
	if target_name.is_empty():
		return
	if HubClient != null:
		HubClient.set_suppress_auto_push(true)
	_ctx["on_apply_and_save"].call()
	if HubClient != null:
		HubClient.set_suppress_auto_push(false)
	var err := CompanionConfig.save_profile(target_name)
	if HubClient != null and HubClient.is_connected_to_hub:
		HubClient.send_profile_save(target_name, CompanionConfig.to_remote_dict())
	if not err.is_empty() and (HubClient == null or not HubClient.is_connected_to_hub):
		if _profile_status_label:
			_profile_status_label.text = err
		return
	var saved_name := CompanionConfig.active_profile_name if not CompanionConfig.active_profile_name.is_empty() else target_name
	refresh_profiles_list(saved_name)
	if _profile_name_edit:
		_profile_name_edit.text = saved_name
	if _profile_status_label:
		_profile_status_label.text = (
			"Updated profile \"%s\" (synced to Stream Hub)." % saved_name
			if is_update
			else "Saved profile \"%s\" (synced to Stream Hub)." % saved_name
		)


func _on_profile_update_pressed() -> void:
	var sel := _selected_profile_name()
	if sel.is_empty():
		if _profile_status_label:
			_profile_status_label.text = "Select a profile to update."
		return
	_ask_profile_confirm(
		"update",
		sel,
		"Update profile",
		"Overwrite profile \"%s\" with your current settings?" % sel,
		"Overwrite"
	)


func _on_profile_rename_pressed() -> void:
	var sel := _selected_profile_name()
	if sel.is_empty():
		if _profile_status_label:
			_profile_status_label.text = "Select a profile to rename."
		return
	var new_raw := _profile_name_edit.text if _profile_name_edit else ""
	var err := CompanionConfig.rename_profile(sel, new_raw)
	if not err.is_empty():
		if _profile_status_label:
			_profile_status_label.text = err
		return
	var new_safe := CompanionConfig.sanitize_profile_name(new_raw)
	refresh_profiles_list(new_safe)
	if _profile_name_edit:
		_profile_name_edit.text = new_safe
	if _profile_status_label:
		_profile_status_label.text = "Renamed \"%s\" to \"%s\"." % [sel, new_safe]


func _on_profile_delete_pressed() -> void:
	var sel := _selected_profile_name()
	if sel.is_empty():
		if _profile_status_label:
			_profile_status_label.text = "Select a profile to delete."
		return
	_ask_profile_confirm(
		"delete",
		sel,
		"Delete profile",
		"Delete profile \"%s\"? This cannot be undone." % sel,
		"Delete"
	)


func _execute_profile_delete(target: String) -> void:
	if target.is_empty():
		return
	var sent_hub := HubClient != null and HubClient.is_connected_to_hub
	if sent_hub:
		HubClient.send_profile_delete(target)
	var err := CompanionConfig.delete_profile(target)
	if not err.is_empty() and not sent_hub:
		if _profile_status_label:
			_profile_status_label.text = err
		return
	refresh_profiles_list()
	if _profile_status_label:
		_profile_status_label.text = "Deleted profile \"%s\"." % target


func _on_profile_restore_backup_pressed() -> void:
	if not CompanionConfig.has_pre_load_backup():
		if _profile_status_label:
			_profile_status_label.text = "No pre-load backup is available."
		_update_profile_buttons()
		return
	_ask_profile_confirm(
		"restore_backup",
		"backup",
		"Restore pre-load backup",
		"Restore the settings automatically backed up before your last profile load?",
		"Restore"
	)


func _execute_restore_pre_load_backup() -> void:
	var err := CompanionConfig.restore_pre_load_backup()
	if not err.is_empty():
		if _profile_status_label:
			_profile_status_label.text = err
		return
	_ctx["on_request_sync"].call()
	refresh_profiles_list(CompanionConfig.active_profile_name)
	if _profile_name_edit:
		_profile_name_edit.text = CompanionConfig.active_profile_name
	if _profile_status_label:
		_profile_status_label.text = "Restored pre-load backup."


func _on_open_profiles_folder_pressed() -> void:
	var err := CompanionConfig.ensure_profiles_dir()
	if err != OK:
		if _profile_status_label:
			_profile_status_label.text = "Could not open profiles folder (%s)." % error_string(err)
		return
	var abs_dir := ProjectSettings.globalize_path(CompanionConfig.PROFILES_DIR)
	OS.shell_open(abs_dir)
