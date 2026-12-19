extends RefCounted

## Canvas & Background pages for Settings v2:
## - live_water
## - starting_soon
## - ui_panels (Placeable Chrome Boxes)

const _ThemeV2 := preload("res://scripts/settings_v2/settings_v2_theme.gd")
const _UIV2 := preload("res://scripts/settings_v2/settings_v2_ui.gd")
const _SpdUiArt := preload("res://scripts/spd_ui_art.gd")

var _ui: _UIV2
var _ctx: Dictionary

# Live water (Main & Vertical)
var _lw_bottom: SpinBox
var _lw_top: SpinBox
var _lw_left: SpinBox
var _lw_left_top: SpinBox
var _lw_grad_start: SpinBox
var _lw_grad_end: SpinBox
var _lw_feather_v: SpinBox
var _lw_top_grad_start: SpinBox
var _lw_top_grad_end: SpinBox
var _lw_top_feather_v: SpinBox

var _vlw_bottom: SpinBox
var _vlw_top: SpinBox
var _vlw_left: SpinBox
var _vlw_left_top: SpinBox
var _vlw_grad_start: SpinBox
var _vlw_grad_end: SpinBox
var _vlw_feather_v: SpinBox
var _vlw_top_grad_start: SpinBox
var _vlw_top_grad_end: SpinBox
var _vlw_top_feather_v: SpinBox
var _lw_vert_show: CheckBox

# Starting soon (Main & Vertical)
var _soon_vis: CheckBox
var _soon_x: SpinBox
var _soon_y: SpinBox
var _soon_scale: SpinBox
var _vsoon_x: SpinBox
var _vsoon_y: SpinBox
var _vsoon_scale: SpinBox
var _soon_vert_show: CheckBox

# UI Panels (Chrome boxes)
var _chrome_draft: Array = []
var _chrome_editors: Array = []
var _chrome_count_label: Label
var _chrome_box_pick: OptionButton
var _chrome_editor_host: VBoxContainer
var _chrome_selected_index: int = 0
var _chrome_layout_profile_idx: int = 0
var _chrome_layout_pick: OptionButton
var _chrome_vert_show: CheckBox


func build(ui: _UIV2, ctx: Dictionary) -> void:
	_ui = ui
	_ctx = ctx
	_build_live_water_page()
	_build_starting_soon_page()
	_build_ui_panels_page()


func _build_live_water_page() -> void:
	var pid := "live_water"
	var shell: Dictionary = _ui.make_page_shell(
		"Live Water",
		"Animated water backdrop L-shape bands, fade gradients, and edge feathering for Main and Vertical."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var build_main := func(pane: VBoxContainer) -> void:
		_lw_bottom = _ui.spin_i(0, 4000)
		_lw_top = _ui.spin_i(0, 4000)
		_lw_left = _ui.spin_i(0, 4000)
		_lw_left_top = _ui.spin_i(0, 4000)
		_lw_grad_start = _ui.spin_f(0.0, 1.0, 0.01, true)
		_lw_grad_end = _ui.spin_f(0.0, 1.0, 0.01, true)
		_lw_feather_v = _ui.spin_i(0, 512)
		_lw_top_grad_start = _ui.spin_f(0.0, 1.0, 0.01, true)
		_lw_top_grad_end = _ui.spin_f(0.0, 1.0, 0.01, true)
		_lw_top_feather_v = _ui.spin_i(0, 512)
		_ui.add_pair_row(pane, "Bottom bar height", _lw_bottom, "Top bar height", _lw_top, pid, "live water bottom top bar")
		_ui.add_pair_row(pane, "Left strip width", _lw_left, "Left top inset (below chat)", _lw_left_top, pid, "live water left strip inset")
		_ui.add_row(pane, "Bottom fade start Y (0=top, 1=bottom)", _lw_grad_start, pid, "live water gradient fade start")
		_ui.add_row(pane, "Bottom fade end Y (full black)", _lw_grad_end, pid, "live water gradient fade end")
		_ui.add_row(pane, "Bottom edge feather vertical (px)", _lw_feather_v, pid, "live water edge feather")
		_ui.add_row(pane, "Top fade start Y (0=top)", _lw_top_grad_start, pid, "live water top gradient fade start")
		_ui.add_row(pane, "Top fade end Y (black at top)", _lw_top_grad_end, pid, "live water top gradient fade end")
		_ui.add_row(pane, "Top edge feather (px)", _lw_top_feather_v, pid, "live water top edge feather")

	var build_vert := func(pane: VBoxContainer) -> void:
		_vlw_bottom = _ui.spin_i(0, 4000)
		_vlw_top = _ui.spin_i(0, 4000)
		_vlw_left = _ui.spin_i(0, 4000)
		_vlw_left_top = _ui.spin_i(0, 4000)
		_vlw_grad_start = _ui.spin_f(0.0, 1.0, 0.01, true)
		_vlw_grad_end = _ui.spin_f(0.0, 1.0, 0.01, true)
		_vlw_feather_v = _ui.spin_i(0, 512)
		_vlw_top_grad_start = _ui.spin_f(0.0, 1.0, 0.01, true)
		_vlw_top_grad_end = _ui.spin_f(0.0, 1.0, 0.01, true)
		_vlw_top_feather_v = _ui.spin_i(0, 512)
		_ui.add_pair_row(pane, "Bottom bar height", _vlw_bottom, "Top bar height", _vlw_top, pid, "vertical live water bottom top bar")
		_ui.add_pair_row(pane, "Left strip width", _vlw_left, "Left top inset", _vlw_left_top, pid, "vertical live water left strip inset")
		_ui.add_row(pane, "Bottom fade start Y (0=top, 1=bottom)", _vlw_grad_start, pid, "vertical live water fade start")
		_ui.add_row(pane, "Bottom fade end Y (full black)", _vlw_grad_end, pid, "vertical live water fade end")
		_ui.add_row(pane, "Bottom edge feather vertical (px)", _vlw_feather_v, pid, "vertical live water edge feather")
		_ui.add_row(pane, "Top fade start Y (0=top)", _vlw_top_grad_start, pid, "vertical live water top fade start")
		_ui.add_row(pane, "Top fade end Y (black at top)", _vlw_top_grad_end, pid, "vertical live water top fade end")
		_ui.add_row(pane, "Top edge feather (px)", _vlw_top_feather_v, pid, "vertical live water top edge feather")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"live_water",
		pid,
		"live water shader backdrop",
		build_main,
		build_vert,
		_ctx["gate_registry"],
		_ctx["z_registry"],
		"Live Water Geometry, Layer & Scene Gates"
	)
	_lw_vert_show = res["vert_show"] as CheckBox


func _build_starting_soon_page() -> void:
	var pid := "starting_soon"
	var shell: Dictionary = _ui.make_page_shell(
		"Starting Soon",
		"soon.png + pulsing soonglow with title flames on each side. X/Y is the top-left of the banner. Stream Deck uses C06 target starting_soon."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Visibility")
	_soon_vis = CheckBox.new()
	_soon_vis.text = "Show Starting Soon banner"
	_ui.add_row(gen_card, "Show banner", _soon_vis, pid, "starting soon banner show")

	var build_main := func(pane: VBoxContainer) -> void:
		_soon_x = _ui.spin_i(-2000, 4000)
		_soon_y = _ui.spin_i(-2000, 4000)
		_soon_scale = _ui.spin_f(0.25, 12.0, 0.05, true)
		_ui.add_pair_row(pane, "Position X (px)", _soon_x, "Position Y (px)", _soon_y, pid, "starting soon x y")
		_ui.add_row(pane, "Scale", _soon_scale, pid, "starting soon scale")

	var build_vert := func(pane: VBoxContainer) -> void:
		_vsoon_x = _ui.spin_i(-2000, 4000)
		_vsoon_y = _ui.spin_i(-2000, 4000)
		_vsoon_scale = _ui.spin_f(0.25, 12.0, 0.05, true)
		_ui.add_pair_row(pane, "Position X (px)", _vsoon_x, "Position Y (px)", _vsoon_y, pid, "vertical starting soon x y")
		_ui.add_row(pane, "Scale", _vsoon_scale, pid, "vertical starting soon scale")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"starting_soon",
		pid,
		"starting soon banner",
		build_main,
		build_vert,
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_soon_vert_show = res["vert_show"] as CheckBox


func _build_ui_panels_page() -> void:
	var pid := "ui_panels"
	var shell: Dictionary = _ui.make_page_shell(
		"UI Panels (Chrome Boxes)",
		"Add custom SPD chrome frames or text panels to Main or Vertical. Leave header and body empty for a blank frame."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var res: Dictionary = _ui.make_placement_section(
		body,
		"chrome_boxes",
		pid,
		"chrome boxes ui panels",
		Callable(),
		Callable(),
		_ctx["gate_registry"],
		_ctx["z_registry"],
		"Layer & Scene Gates (All Chrome Boxes)"
	)
	_chrome_vert_show = res["vert_show"] as CheckBox

	var mgmt_card := _ui.make_card(
		body,
		"Box Manager",
		"Max %d boxes per layout. Styles match in-game SPD Chrome." % CompanionConfig.CHROME_BOXES_MAX
	)
	_chrome_layout_pick = _ui.opt(PackedStringArray(["Main (1920×1080)", "Vertical (1080×1920)"]))
	_chrome_layout_pick.item_selected.connect(_on_chrome_layout_picked)
	_ui.add_row(mgmt_card, "Editing layout list", _chrome_layout_pick, pid, "chrome layout main vertical", false)

	var top_bar := HBoxContainer.new()
	top_bar.add_theme_constant_override("separation", 10)
	_chrome_count_label = Label.new()
	_chrome_count_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var add_btn := Button.new()
	add_btn.text = "+ Add chrome box"
	add_btn.pressed.connect(_on_add_chrome_box)
	top_bar.add_child(_chrome_count_label)
	top_bar.add_child(add_btn)
	mgmt_card.add_child(top_bar)

	_chrome_box_pick = OptionButton.new()
	_chrome_box_pick.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_chrome_box_pick.item_selected.connect(_on_chrome_box_picked)
	_ui.add_row(mgmt_card, "Selected box", _chrome_box_pick, pid, "chrome box select", false)

	_chrome_editor_host = VBoxContainer.new()
	_chrome_editor_host.add_theme_constant_override("separation", 10)
	_chrome_editor_host.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	body.add_child(_chrome_editor_host)


func sync_from_config() -> void:
	_lw_bottom.value = CompanionConfig.live_water_bottom_bar_px
	_lw_top.value = CompanionConfig.live_water_top_bar_px
	_lw_left.value = CompanionConfig.live_water_left_strip_px
	_lw_left_top.value = CompanionConfig.live_water_left_strip_top_px
	_lw_grad_start.value = CompanionConfig.live_water_gradient_fade_start
	_lw_grad_end.value = CompanionConfig.live_water_gradient_fade_end
	_lw_feather_v.value = CompanionConfig.live_water_edge_feather_v_px
	_lw_top_grad_start.value = CompanionConfig.live_water_top_gradient_fade_start
	_lw_top_grad_end.value = CompanionConfig.live_water_top_gradient_fade_end
	_lw_top_feather_v.value = CompanionConfig.live_water_top_edge_feather_v_px

	_soon_vis.button_pressed = CompanionConfig.starting_soon_visible
	_soon_x.value = CompanionConfig.starting_soon_x_px
	_soon_y.value = CompanionConfig.starting_soon_y_px
	_soon_scale.value = CompanionConfig.starting_soon_scale

	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()

	_lw_vert_show.button_pressed = L.show_live_water
	_vlw_bottom.value = L.live_water_bottom_bar_px
	_vlw_top.value = L.live_water_top_bar_px
	_vlw_left.value = L.live_water_left_strip_px
	_vlw_left_top.value = L.live_water_left_strip_top_px
	_vlw_grad_start.value = L.live_water_gradient_fade_start
	_vlw_grad_end.value = L.live_water_gradient_fade_end
	_vlw_feather_v.value = L.live_water_edge_feather_v_px
	_vlw_top_grad_start.value = L.live_water_top_gradient_fade_start
	_vlw_top_grad_end.value = L.live_water_top_gradient_fade_end
	_vlw_top_feather_v.value = L.live_water_top_edge_feather_v_px

	_soon_vert_show.button_pressed = L.show_starting_soon
	_vsoon_x.value = L.starting_soon_x_px
	_vsoon_y.value = L.starting_soon_y_px
	_vsoon_scale.value = L.starting_soon_scale

	_chrome_vert_show.button_pressed = L.show_chrome_boxes
	_chrome_draft = CompanionConfig.duplicate_chrome_boxes_for_profile(_chrome_profile_name())
	if _chrome_layout_pick:
		_chrome_layout_pick.select(_chrome_layout_profile_idx)
	_rebuild_chrome_tabs()


func apply_to_config() -> void:
	CompanionConfig.live_water_bottom_bar_px = int(_lw_bottom.value)
	CompanionConfig.live_water_top_bar_px = int(_lw_top.value)
	CompanionConfig.live_water_left_strip_px = int(_lw_left.value)
	CompanionConfig.live_water_left_strip_top_px = int(_lw_left_top.value)
	var gs := clampf(float(_lw_grad_start.value), 0.0, 1.0)
	var ge := clampf(float(_lw_grad_end.value), 0.0, 1.0)
	if ge < gs:
		ge = gs
	CompanionConfig.live_water_gradient_fade_start = gs
	CompanionConfig.live_water_gradient_fade_end = ge
	CompanionConfig.live_water_edge_feather_v_px = clampi(int(_lw_feather_v.value), 0, 2048)
	var tgs := clampf(float(_lw_top_grad_start.value), 0.0, 1.0)
	var tge := clampf(float(_lw_top_grad_end.value), 0.0, 1.0)
	if tge > tgs:
		tge = tgs
	CompanionConfig.live_water_top_gradient_fade_start = tgs
	CompanionConfig.live_water_top_gradient_fade_end = tge
	CompanionConfig.live_water_top_edge_feather_v_px = clampi(int(_lw_top_feather_v.value), 0, 2048)

	CompanionConfig.starting_soon_visible = _soon_vis.button_pressed
	CompanionConfig.starting_soon_x_px = int(_soon_x.value)
	CompanionConfig.starting_soon_y_px = int(_soon_y.value)
	CompanionConfig.starting_soon_scale = clampf(float(_soon_scale.value), 0.25, 12.0)

	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	var L: UiLayoutData = CompanionConfig.vertical_layout
	L.show_live_water = _lw_vert_show.button_pressed
	L.live_water_bottom_bar_px = int(_vlw_bottom.value)
	L.live_water_top_bar_px = int(_vlw_top.value)
	L.live_water_left_strip_px = int(_vlw_left.value)
	L.live_water_left_strip_top_px = int(_vlw_left_top.value)
	var vgs := clampf(float(_vlw_grad_start.value), 0.0, 1.0)
	var vge := clampf(float(_vlw_grad_end.value), 0.0, 1.0)
	if vge < vgs:
		vge = vgs
	L.live_water_gradient_fade_start = vgs
	L.live_water_gradient_fade_end = vge
	L.live_water_edge_feather_v_px = clampi(int(_vlw_feather_v.value), 0, 2048)
	var vtgs := clampf(float(_vlw_top_grad_start.value), 0.0, 1.0)
	var vtge := clampf(float(_vlw_top_grad_end.value), 0.0, 1.0)
	if vtge > vtgs:
		vtge = vtgs
	L.live_water_top_gradient_fade_start = vtgs
	L.live_water_top_gradient_fade_end = vtge
	L.live_water_top_edge_feather_v_px = clampi(int(_vlw_top_feather_v.value), 0, 2048)

	L.show_starting_soon = _soon_vert_show.button_pressed
	L.starting_soon_x_px = int(_vsoon_x.value)
	L.starting_soon_y_px = int(_vsoon_y.value)
	L.starting_soon_scale = clampf(float(_vsoon_scale.value), 0.25, 12.0)

	L.show_chrome_boxes = _chrome_vert_show.button_pressed
	_commit_chrome_draft_to_config()


func refresh_chrome_after_save() -> void:
	_chrome_draft = CompanionConfig.duplicate_chrome_boxes_for_profile(_chrome_profile_name())
	_rebuild_chrome_tabs()


func _chrome_profile_name() -> StringName:
	return (
		CompanionConfig.LAYOUT_VERTICAL
		if _chrome_layout_profile_idx == 1
		else CompanionConfig.LAYOUT_MAIN
	)


func _on_chrome_layout_picked(index: int) -> void:
	_flush_active_chrome_editor_into_draft()
	_commit_chrome_draft_to_config()
	_chrome_layout_profile_idx = clampi(index, 0, 1)
	_chrome_draft = CompanionConfig.duplicate_chrome_boxes_for_profile(_chrome_profile_name())
	_chrome_selected_index = 0
	_rebuild_chrome_tabs()


func _commit_chrome_draft_to_config() -> void:
	var boxes := _collect_chrome_boxes_from_editors()
	if _chrome_layout_profile_idx == 1:
		if CompanionConfig.vertical_layout == null:
			CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
		CompanionConfig.vertical_layout.chrome_boxes = boxes
	else:
		CompanionConfig.chrome_boxes = boxes


func _on_add_chrome_box() -> void:
	if _chrome_draft.size() >= CompanionConfig.CHROME_BOXES_MAX:
		return
	_flush_active_chrome_editor_into_draft()
	_chrome_draft.append(CompanionConfig.default_chrome_box(_chrome_draft.size() + 1))
	_chrome_selected_index = _chrome_draft.size() - 1
	_rebuild_chrome_tabs()
	_ui._notify_dirty()


func _on_chrome_box_picked(index: int) -> void:
	if index == _chrome_selected_index:
		return
	_flush_active_chrome_editor_into_draft()
	_chrome_selected_index = index
	_rebuild_chrome_editor_only()


func _flush_active_chrome_editor_into_draft() -> void:
	if _chrome_editors.is_empty():
		return
	var ed: Dictionary = _chrome_editors[0]
	var idx := int(ed.get("draft_index", _chrome_selected_index))
	if idx < 0 or idx >= _chrome_draft.size():
		return
	_chrome_draft[idx] = _chrome_box_from_editor(ed, idx + 1)


func _chrome_box_from_editor(ed: Dictionary, fallback_n: int) -> Dictionary:
	var name_le: LineEdit = ed.get("name") as LineEdit
	var enabled_cb: CheckBox = ed.get("enabled") as CheckBox
	var style_ob: OptionButton = ed.get("style") as OptionButton
	var z_idx: SpinBox = ed.get("z_index") as SpinBox
	var zone_ed: Dictionary = ed.get("zone", {})
	var chrome_ed: Dictionary = ed.get("chrome", {})
	var chrome_vals: Dictionary = _ui.read_chrome(chrome_ed)
	var on_pause: CheckBox = ed.get("show_on_pause") as CheckBox
	var on_main: CheckBox = ed.get("show_on_main") as CheckBox
	var on_other: CheckBox = ed.get("show_on_other") as CheckBox
	var header_le: LineEdit = ed.get("header_text") as LineEdit
	var body_te: TextEdit = ed.get("body_text") as TextEdit
	var header_fs: SpinBox = ed.get("header_font_size") as SpinBox
	var body_fs: SpinBox = ed.get("body_font_size") as SpinBox
	var header_col: ColorPickerButton = ed.get("header_font_color") as ColorPickerButton
	var body_col: ColorPickerButton = ed.get("body_font_color") as ColorPickerButton
	var align_ob: OptionButton = ed.get("text_align") as OptionButton
	var shadow_cb: CheckBox = ed.get("text_shadow") as CheckBox
	var pad_h: SpinBox = ed.get("padding_h") as SpinBox
	var pad_v: SpinBox = ed.get("padding_v") as SpinBox
	var sep: SpinBox = ed.get("line_separation") as SpinBox
	var raw := {
		"id": str(ed.get("id", "")),
		"name": name_le.text if name_le else "",
		"enabled": enabled_cb.button_pressed if enabled_cb else true,
		"style": chrome_vals["style"] if style_ob == null else chrome_vals["style"],
		"z_index": int(z_idx.value) if z_idx else 0,
		"zone_x_px": int((zone_ed["x"] as SpinBox).value),
		"zone_y_px": int((zone_ed["y"] as SpinBox).value),
		"zone_width_px": int((zone_ed["w"] as SpinBox).value),
		"zone_height_px": int((zone_ed["h"] as SpinBox).value),
		"zone_bottom_margin_px": int((zone_ed["bm"] as SpinBox).value),
		"chrome_scale": chrome_vals["scale"],
		"chrome_color": chrome_vals["color"],
		"chrome_orientation": chrome_vals["orientation"],
		"chrome_opacity": chrome_vals["opacity"],
		"show_on_pause": on_pause.button_pressed if on_pause else false,
		"show_on_main": on_main.button_pressed if on_main else true,
		"show_on_other": on_other.button_pressed if on_other else true,
		"header_text": header_le.text if header_le else "",
		"body_text": body_te.text if body_te else "",
		"header_font_size_px": int(header_fs.value) if header_fs else 24,
		"body_font_size_px": int(body_fs.value) if body_fs else 16,
		"header_font_color": header_col.color if header_col else Color(1.0, 1.0, 0.27, 1.0),
		"body_font_color": body_col.color if body_col else Color(0.95, 0.92, 0.85, 1.0),
		"text_align": ("center" if align_ob and align_ob.selected == 1 else "left"),
		"text_shadow": shadow_cb.button_pressed if shadow_cb else true,
		"padding_h_px": int(pad_h.value) if pad_h else 14,
		"padding_v_px": int(pad_v.value) if pad_v else 10,
		"line_separation_px": int(sep.value) if sep else 6,
	}
	return CompanionConfig.normalize_chrome_box(raw, fallback_n)


func _collect_chrome_boxes_from_editors() -> Array:
	_flush_active_chrome_editor_into_draft()
	var out: Array = []
	for i in range(_chrome_draft.size()):
		out.append(CompanionConfig.normalize_chrome_box(_chrome_draft[i], i + 1))
	return out


func _clear_chrome_editor() -> void:
	_chrome_editors.clear()
	if _chrome_editor_host == null:
		return
	for child in _chrome_editor_host.get_children():
		_chrome_editor_host.remove_child(child)
		child.queue_free()


func _rebuild_chrome_tabs() -> void:
	_clear_chrome_editor()
	if _chrome_count_label:
		_chrome_count_label.text = "Chrome boxes: %d / %d" % [
			_chrome_draft.size(), CompanionConfig.CHROME_BOXES_MAX
		]
	_refresh_chrome_box_pick()
	_rebuild_chrome_editor_only()


func _refresh_chrome_box_pick() -> void:
	if _chrome_box_pick == null:
		return
	_chrome_box_pick.set_block_signals(true)
	_chrome_box_pick.clear()
	for i in range(_chrome_draft.size()):
		var entry: Dictionary = CompanionConfig.normalize_chrome_box(_chrome_draft[i], i + 1)
		var label := str(entry.get("name", "Chrome %d" % (i + 1))).strip_edges()
		if label.is_empty():
			label = "Chrome %d" % (i + 1)
		_chrome_box_pick.add_item(label, i)
	if _chrome_draft.is_empty():
		_chrome_selected_index = 0
	elif _chrome_selected_index >= _chrome_draft.size():
		_chrome_selected_index = _chrome_draft.size() - 1
	if not _chrome_draft.is_empty():
		_chrome_box_pick.select(_chrome_selected_index)
	_chrome_box_pick.set_block_signals(false)


func _rebuild_chrome_editor_only() -> void:
	_clear_chrome_editor()
	if _chrome_editor_host == null:
		return
	if _chrome_draft.is_empty():
		_ui.make_note(_chrome_editor_host, "No chrome boxes in this layout yet. Click + Add chrome box.")
		return
	if _chrome_selected_index < 0 or _chrome_selected_index >= _chrome_draft.size():
		_chrome_selected_index = 0
	var i := _chrome_selected_index
	var entry: Dictionary = CompanionConfig.normalize_chrome_box(_chrome_draft[i], i + 1)
	var pid := "ui_panels"

	var box_card := _ui.make_card(_chrome_editor_host, "Box Identity & Scene Gates")
	var name_le := _ui.line()
	name_le.text = str(entry.get("name", ""))
	var enabled_cb := CheckBox.new()
	enabled_cb.text = "Box enabled"
	enabled_cb.button_pressed = bool(entry.get("enabled", true))
	var z_idx := _ui.spin_i(-50, 50)
	z_idx.value = int(entry.get("z_index", 0))
	_ui.add_row(box_card, "Name", name_le, pid, "chrome box name", true)
	_ui.add_pair_row(box_card, "Enabled", enabled_cb, "Box Z-index (-50..50)", z_idx, pid, "chrome box enabled z depth index", true)

	var on_pause := CheckBox.new()
	on_pause.text = "LIVE - PAUSE"
	on_pause.button_pressed = bool(entry.get("show_on_pause", false))
	var on_main := CheckBox.new()
	on_main.text = "LIVE - MAIN"
	on_main.button_pressed = bool(entry.get("show_on_main", entry.get("show_on_live", true)))
	var on_other := CheckBox.new()
	on_other.text = "Other scenes"
	on_other.button_pressed = bool(entry.get("show_on_other", entry.get("show_on_live", true)))
	for cb in [on_pause, on_main, on_other]:
		_ui.watch_control(cb)
	var gates_hb := HBoxContainer.new()
	gates_hb.add_theme_constant_override("separation", 14)
	gates_hb.add_child(on_pause)
	gates_hb.add_child(on_main)
	gates_hb.add_child(on_other)
	_ui.add_row(box_card, "Show on scenes", gates_hb, pid, "chrome box pause main other", false)

	var geom_card := _ui.make_card(_chrome_editor_host, "Zone & Chrome Style")
	var zone_ed: Dictionary = _ui.make_zone_editor(geom_card, pid, "chrome box", 32, 1920, 1080, 400)
	_ui.sync_zone(
		zone_ed,
		int(entry.get("zone_x_px", 48)),
		int(entry.get("zone_y_px", 48)),
		int(entry.get("zone_width_px", 240)),
		int(entry.get("zone_height_px", 160)),
		int(entry.get("zone_bottom_margin_px", 0))
	)
	var chrome_ed: Dictionary = _ui.make_chrome_editor(geom_card, pid, "chrome box")
	_ui.sync_chrome(
		chrome_ed,
		str(entry.get("style", "window")),
		float(entry.get("chrome_scale", 1.0)),
		entry.get("chrome_color", Color.WHITE) as Color,
		str(entry.get("chrome_orientation", "normal")),
		float(entry.get("chrome_opacity", 1.0))
	)

	var text_card := _ui.make_card(_chrome_editor_host, "Optional Header & Body Text")
	var header_le := _ui.line("Optional header text")
	header_le.text = str(entry.get("header_text", ""))
	var body_te := TextEdit.new()
	body_te.custom_minimum_size = Vector2(0, 80)
	body_te.wrap_mode = TextEdit.LINE_WRAPPING_BOUNDARY
	body_te.text = str(entry.get("body_text", ""))
	var header_fs := _ui.spin_i(8, 96)
	header_fs.value = int(entry.get("header_font_size_px", 24))
	var body_fs := _ui.spin_i(8, 96)
	body_fs.value = int(entry.get("body_font_size_px", 16))
	var header_col := _ui.color_picker()
	header_col.color = entry.get("header_font_color", Color(1.0, 1.0, 0.27, 1.0)) as Color
	var body_col := _ui.color_picker()
	body_col.color = entry.get("body_font_color", Color(0.95, 0.92, 0.85, 1.0)) as Color
	var align_ob := _ui.opt(PackedStringArray(["Left", "Center"]))
	align_ob.select(1 if str(entry.get("text_align", "left")) == "center" else 0)
	var shadow_cb := CheckBox.new()
	shadow_cb.text = "Text shadow"
	shadow_cb.button_pressed = bool(entry.get("text_shadow", true))
	var pad_h := _ui.spin_i(0, 64)
	pad_h.value = int(entry.get("padding_h_px", 14))
	var pad_v := _ui.spin_i(0, 64)
	pad_v.value = int(entry.get("padding_v_px", 10))
	var sep := _ui.spin_i(0, 48)
	sep.value = int(entry.get("line_separation_px", 6))

	_ui.add_row(text_card, "Header text", header_le, pid, "chrome header text")
	_ui.add_row(text_card, "Body text", body_te, pid, "chrome body text")
	_ui.add_pair_row(text_card, "Header size (px)", header_fs, "Header color", header_col, pid, "chrome header font")
	_ui.add_pair_row(text_card, "Body size (px)", body_fs, "Body color", body_col, pid, "chrome body font")
	_ui.add_pair_row(text_card, "Text align", align_ob, "Shadow", shadow_cb, pid, "chrome align shadow")
	_ui.add_pair_row(text_card, "Pad H (px)", pad_h, "Pad V (px)", pad_v, pid, "chrome padding")
	_ui.add_row(text_card, "Line separation (px)", sep, pid, "chrome line separation")

	var del_btn := Button.new()
	del_btn.text = "Delete this chrome box"
	del_btn.add_theme_stylebox_override("normal", _ThemeV2.danger_button_style())
	del_btn.add_theme_stylebox_override("hover", _ThemeV2.danger_button_hover_style())
	del_btn.pressed.connect(_on_delete_chrome_box.bind(i))
	_chrome_editor_host.add_child(del_btn)

	name_le.text_changed.connect(_on_chrome_name_changed)

	_chrome_editors.append({
		"draft_index": i,
		"id": str(entry.get("id", "")),
		"name": name_le,
		"enabled": enabled_cb,
		"style": chrome_ed["style"],
		"z_index": z_idx,
		"zone": zone_ed,
		"chrome": chrome_ed,
		"show_on_pause": on_pause,
		"show_on_main": on_main,
		"show_on_other": on_other,
		"header_text": header_le,
		"body_text": body_te,
		"header_font_size": header_fs,
		"body_font_size": body_fs,
		"header_font_color": header_col,
		"body_font_color": body_col,
		"text_align": align_ob,
		"text_shadow": shadow_cb,
		"padding_h": pad_h,
		"padding_v": pad_v,
		"line_separation": sep,
	})


func _on_chrome_name_changed(_new_text: String) -> void:
	if _chrome_editors.is_empty() or _chrome_box_pick == null:
		return
	var ed: Dictionary = _chrome_editors[0]
	var name_le: LineEdit = ed.get("name") as LineEdit
	if name_le == null:
		return
	var label := name_le.text.strip_edges()
	var idx := int(ed.get("draft_index", _chrome_selected_index))
	if label.is_empty():
		label = "Chrome %d" % (idx + 1)
	if idx >= 0 and idx < _chrome_box_pick.item_count:
		_chrome_box_pick.set_item_text(idx, label)


func _on_delete_chrome_box(ed_index: int) -> void:
	_flush_active_chrome_editor_into_draft()
	if ed_index < 0 or ed_index >= _chrome_draft.size():
		return
	_chrome_draft.remove_at(ed_index)
	if _chrome_selected_index >= _chrome_draft.size():
		_chrome_selected_index = maxi(_chrome_draft.size() - 1, 0)
	_rebuild_chrome_tabs()
	_ui._notify_dirty()
