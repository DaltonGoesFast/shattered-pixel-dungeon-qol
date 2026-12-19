extends RefCounted

## Reusable UI building blocks, search index, chrome cards, and unified placement helpers
## for Settings Window v2.

const _ThemeV2 := preload("res://scripts/settings_v2/settings_v2_theme.gd")
const _SpdUiArt := preload("res://scripts/spd_ui_art.gd")

const CORNER_LABELS := ["Top-left", "Top-right", "Bottom-left", "Bottom-right"]

var on_dirty: Callable
var on_sync_gate: Callable
var on_sync_layer_z: Callable

var _is_syncing_fn: Callable
var _search_entries: Array[Dictionary] = []
var _active_search: String = ""


func _init(
	dirty_cb: Callable,
	is_syncing_cb: Callable,
	sync_gate_cb: Callable = Callable(),
	sync_layer_z_cb: Callable = Callable()
) -> void:
	on_dirty = dirty_cb
	_is_syncing_fn = is_syncing_cb
	on_sync_gate = sync_gate_cb
	on_sync_layer_z = sync_layer_z_cb


func _notify_dirty(_arg: Variant = null) -> void:
	if _is_syncing_fn.is_valid() and bool(_is_syncing_fn.call()):
		return
	if on_dirty.is_valid():
		on_dirty.call()


func watch_control(ctrl: Control) -> void:
	if ctrl is CheckBox:
		(ctrl as CheckBox).toggled.connect(_notify_dirty)
	elif ctrl is CheckButton:
		(ctrl as CheckButton).toggled.connect(_notify_dirty)
	elif ctrl is SpinBox:
		(ctrl as SpinBox).value_changed.connect(_notify_dirty)
	elif ctrl is LineEdit:
		(ctrl as LineEdit).text_changed.connect(_notify_dirty)
	elif ctrl is TextEdit:
		(ctrl as TextEdit).text_changed.connect(_notify_dirty)
	elif ctrl is OptionButton:
		(ctrl as OptionButton).item_selected.connect(_notify_dirty)
	elif ctrl is ColorPickerButton:
		(ctrl as ColorPickerButton).color_changed.connect(_notify_dirty)


func make_page_shell(
	title: String, subtitle: String = "", right_controls: Control = null, scrollable: bool = true
) -> Dictionary:
	var root := VBoxContainer.new()
	root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	root.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	root.size_flags_vertical = Control.SIZE_EXPAND_FILL
	root.add_theme_constant_override("separation", 10)

	var header := PanelContainer.new()
	header.add_theme_stylebox_override("panel", _ThemeV2.header_style())
	header.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	root.add_child(header)

	var hbox := HBoxContainer.new()
	hbox.add_theme_constant_override("separation", 12)
	header.add_child(hbox)

	var title_box := VBoxContainer.new()
	title_box.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	title_box.add_theme_constant_override("separation", 2)
	hbox.add_child(title_box)

	var t_lbl := Label.new()
	t_lbl.text = title
	t_lbl.add_theme_font_size_override("font_size", 18)
	t_lbl.add_theme_color_override("font_color", _ThemeV2.TEXT_PRIMARY)
	title_box.add_child(t_lbl)

	if not subtitle.is_empty():
		var s_lbl := Label.new()
		s_lbl.text = subtitle
		s_lbl.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		s_lbl.add_theme_font_size_override("font_size", 12)
		s_lbl.add_theme_color_override("font_color", _ThemeV2.TEXT_MUTED)
		title_box.add_child(s_lbl)

	if right_controls != null:
		right_controls.size_flags_vertical = Control.SIZE_SHRINK_CENTER
		hbox.add_child(right_controls)

	var body := VBoxContainer.new()
	body.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	body.add_theme_constant_override("separation", 12)

	var sc: ScrollContainer = null
	if scrollable:
		sc = ScrollContainer.new()
		sc.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		sc.size_flags_vertical = Control.SIZE_EXPAND_FILL
		sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
		root.add_child(sc)
		sc.add_child(body)
	else:
		body.size_flags_vertical = Control.SIZE_EXPAND_FILL
		root.add_child(body)

	return {"root": root, "body": body, "scroll": sc, "header": header}


func make_subtabs(parent: Control) -> TabContainer:
	var tc := TabContainer.new()
	tc.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	tc.size_flags_vertical = Control.SIZE_EXPAND_FILL
	parent.add_child(tc)
	return tc


func add_subtab(tc: TabContainer, tab_title: String) -> VBoxContainer:
	var sc := ScrollContainer.new()
	sc.name = tab_title
	sc.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	sc.size_flags_vertical = Control.SIZE_EXPAND_FILL
	sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	tc.add_child(sc)

	var m := MarginContainer.new()
	m.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	m.add_theme_constant_override("margin_top", 8)
	m.add_theme_constant_override("margin_right", 4)
	m.add_theme_constant_override("margin_bottom", 8)
	sc.add_child(m)

	var vb := VBoxContainer.new()
	vb.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	vb.add_theme_constant_override("separation", 12)
	m.add_child(vb)
	return vb


func make_card(
	parent: Control, title: String, subtitle: String = "", highlighted: bool = false
) -> VBoxContainer:
	var panel := PanelContainer.new()
	panel.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	panel.add_theme_stylebox_override(
		"panel", _ThemeV2.action_card_style() if highlighted else _ThemeV2.card_style()
	)
	parent.add_child(panel)

	var vb := VBoxContainer.new()
	vb.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	vb.add_theme_constant_override("separation", 8)
	panel.add_child(vb)

	if not title.is_empty():
		var hdr := VBoxContainer.new()
		hdr.add_theme_constant_override("separation", 2)
		var lbl := Label.new()
		lbl.text = title
		lbl.add_theme_font_size_override("font_size", 14)
		lbl.add_theme_color_override("font_color", _ThemeV2.ACCENT if highlighted else _ThemeV2.TEXT_PRIMARY)
		hdr.add_child(lbl)
		if not subtitle.is_empty():
			var sub := Label.new()
			sub.text = subtitle
			sub.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
			sub.add_theme_font_size_override("font_size", 12)
			sub.add_theme_color_override("font_color", _ThemeV2.TEXT_MUTED)
			hdr.add_child(sub)
		vb.add_child(hdr)
		var sep := HSeparator.new()
		vb.add_child(sep)

	return vb


func make_note(parent: Control, text: String) -> Label:
	var lab := Label.new()
	lab.text = text
	lab.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	lab.add_theme_font_size_override("font_size", 12)
	lab.add_theme_color_override("font_color", _ThemeV2.TEXT_MUTED)
	parent.add_child(lab)
	return lab


func register_searchable(page_id: String, row: Control, search_text: String) -> void:
	_search_entries.append({
		"page_id": page_id,
		"row": row,
		"text": search_text.to_lower(),
	})


func matching_pages_for_query(query: String) -> Dictionary:
	_active_search = query.strip_edges().to_lower()
	var hits := {}
	var valid_entries: Array[Dictionary] = []
	for entry in _search_entries:
		var raw_row: Variant = entry["row"]
		if not is_instance_valid(raw_row):
			continue
		valid_entries.append(entry)
		var row: Control = raw_row as Control
		var matched := (not _active_search.is_empty()) and (str(entry["text"]).find(_active_search) >= 0)
		if row is PanelContainer:
			var pc := row as PanelContainer
			if matched:
				pc.add_theme_stylebox_override("panel", _ThemeV2.search_hit_style())
			else:
				pc.remove_theme_stylebox_override("panel")
		if matched:
			hits[str(entry["page_id"])] = true
	_search_entries = valid_entries
	return hits


func _wrap_row_container(parent: Control) -> PanelContainer:
	var pc := PanelContainer.new()
	pc.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	pc.add_theme_stylebox_override("panel", StyleBoxEmpty.new())
	parent.add_child(pc)
	return pc


func add_row(
	parent: Control,
	label_text: String,
	control: Control,
	page_id: String,
	keywords: String = "",
	watch: bool = true
) -> PanelContainer:
	if watch:
		watch_control(control)
	var pc := _wrap_row_container(parent)
	var hb := HBoxContainer.new()
	hb.add_theme_constant_override("separation", 12)
	pc.add_child(hb)

	var lab := Label.new()
	lab.text = label_text
	lab.custom_minimum_size = Vector2(220, 0)
	lab.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	lab.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	hb.add_child(lab)

	if control is SpinBox and bool(control.get_meta("with_slider", false)):
		hb.add_child(_wrap_spin_with_slider(control as SpinBox))
	else:
		control.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		hb.add_child(control)

	register_searchable(page_id, pc, "%s %s" % [label_text, keywords])
	return pc


func add_pair_row(
	parent: Control,
	label_a: String,
	ctrl_a: Control,
	label_b: String,
	ctrl_b: Control,
	page_id: String,
	keywords: String = "",
	watch: bool = true
) -> PanelContainer:
	if watch:
		watch_control(ctrl_a)
		watch_control(ctrl_b)
	var pc := _wrap_row_container(parent)
	var grid := HBoxContainer.new()
	grid.add_theme_constant_override("separation", 16)
	pc.add_child(grid)

	for pair in [[label_a, ctrl_a], [label_b, ctrl_b]]:
		var cell := HBoxContainer.new()
		cell.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		cell.add_theme_constant_override("separation", 8)
		var l := Label.new()
		l.text = str(pair[0])
		l.custom_minimum_size = Vector2(130, 0)
		l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		l.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
		cell.add_child(l)
		var c: Control = pair[1] as Control
		c.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		cell.add_child(c)
		grid.add_child(cell)

	register_searchable(page_id, pc, "%s %s %s" % [label_a, label_b, keywords])
	return pc


func _wrap_spin_with_slider(spin: SpinBox) -> HBoxContainer:
	var row := HBoxContainer.new()
	row.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	row.add_theme_constant_override("separation", 8)

	var slider := HSlider.new()
	slider.min_value = spin.min_value
	slider.max_value = spin.max_value
	slider.step = spin.step
	slider.value = spin.value
	slider.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	slider.size_flags_vertical = Control.SIZE_SHRINK_CENTER
	slider.custom_minimum_size = Vector2(110, 20)
	slider.scrollable = false
	row.add_child(slider)

	spin.custom_minimum_size = Vector2(92, 0)
	spin.size_flags_horizontal = Control.SIZE_SHRINK_END
	row.add_child(spin)

	slider.value_changed.connect(func(v: float) -> void:
		if not is_equal_approx(spin.value, v):
			spin.value = v
	)
	spin.value_changed.connect(func(v: float) -> void:
		if not is_equal_approx(slider.value, v):
			slider.set_value_no_signal(v)
	)
	return row


func spin_i(mn: int, mx: int, step: int = 1) -> SpinBox:
	var s := SpinBox.new()
	s.min_value = mn
	s.max_value = mx
	s.step = step
	s.rounded = true
	s.update_on_text_changed = true
	s.custom_minimum_size = Vector2(92, 0)
	return s


func spin_f(mn: float, mx: float, step: float, with_slider: bool = false) -> SpinBox:
	var s := SpinBox.new()
	s.min_value = mn
	s.max_value = mx
	s.step = step
	s.allow_greater = false
	s.allow_lesser = false
	s.update_on_text_changed = true
	s.custom_minimum_size = Vector2(92, 0)
	if with_slider:
		s.set_meta("with_slider", true)
	return s


func line(placeholder: String = "") -> LineEdit:
	var le := LineEdit.new()
	le.clear_button_enabled = true
	le.placeholder_text = placeholder
	return le


func opt(items: PackedStringArray) -> OptionButton:
	var o := OptionButton.new()
	for it in items:
		o.add_item(it)
	o.custom_minimum_size = Vector2(150, 0)
	return o


func color_picker(allow_alpha: bool = true) -> ColorPickerButton:
	var cp := ColorPickerButton.new()
	cp.edit_alpha = allow_alpha
	cp.custom_minimum_size = Vector2(110, 26)
	return cp


func chrome_color_picker() -> ColorPickerButton:
	return color_picker(false)


func chrome_orientation_opt() -> OptionButton:
	return opt(PackedStringArray(_SpdUiArt.CHROME_ORIENTATION_LABELS))


func chrome_opacity_spin() -> SpinBox:
	return spin_f(0.0, 1.0, 0.05, true)


static func rgb_only(c: Color) -> Color:
	return Color(c.r, c.g, c.b, 1.0)


static func selected_chrome_orientation(ob: OptionButton) -> String:
	if ob and ob.selected >= 0 and ob.selected < _SpdUiArt.CHROME_ORIENTATION_IDS.size():
		return _SpdUiArt.CHROME_ORIENTATION_IDS[ob.selected]
	return "normal"


static func select_option_text(ob: OptionButton, value: String) -> void:
	for i in range(ob.item_count):
		if ob.get_item_text(i).to_lower() == value.to_lower():
			ob.select(i)
			return
	ob.select(0)


func make_zone_editor(
	parent: Control,
	page_id: String,
	keywords: String,
	w_min: int = 32,
	w_max: int = 4000,
	h_max: int = 4000,
	bm_max: int = 4000
) -> Dictionary:
	var x := spin_i(-2000, 4000)
	var y := spin_i(-2000, 4000)
	var w := spin_i(w_min, w_max)
	var h := spin_i(0, h_max)
	var bm := spin_i(0, bm_max)
	for sb in [x, y, w, h, bm]:
		watch_control(sb)

	var pc := _wrap_row_container(parent)
	var vb := VBoxContainer.new()
	vb.add_theme_constant_override("separation", 6)
	pc.add_child(vb)

	var r1 := HBoxContainer.new()
	r1.add_theme_constant_override("separation", 10)
	vb.add_child(r1)
	for item in [["X (px)", x], ["Y (px)", y], ["Width (px)", w]]:
		var cell := HBoxContainer.new()
		cell.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		cell.add_theme_constant_override("separation", 6)
		var l := Label.new()
		l.text = str(item[0])
		l.custom_minimum_size = Vector2(68, 0)
		cell.add_child(l)
		var sp: SpinBox = item[1] as SpinBox
		sp.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		cell.add_child(sp)
		r1.add_child(cell)

	var r2 := HBoxContainer.new()
	r2.add_theme_constant_override("separation", 10)
	vb.add_child(r2)
	for item in [["Height (0=auto)", h], ["Bottom margin", bm]]:
		var cell := HBoxContainer.new()
		cell.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		cell.add_theme_constant_override("separation", 6)
		var l := Label.new()
		l.text = str(item[0])
		l.custom_minimum_size = Vector2(106, 0)
		cell.add_child(l)
		var sp: SpinBox = item[1] as SpinBox
		sp.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		cell.add_child(sp)
		r2.add_child(cell)

	register_searchable(page_id, pc, "zone x y width height bottom margin %s" % keywords)
	return {"x": x, "y": y, "w": w, "h": h, "bm": bm}


func sync_zone(ed: Dictionary, x: int, y: int, w: int, h: int, bm: int) -> void:
	(ed["x"] as SpinBox).value = x
	(ed["y"] as SpinBox).value = y
	(ed["w"] as SpinBox).value = w
	(ed["h"] as SpinBox).value = h
	(ed["bm"] as SpinBox).value = bm


func make_corner_editor(parent: Control, page_id: String, keywords: String) -> Dictionary:
	var corner := opt(PackedStringArray(CORNER_LABELS))
	var mx := spin_i(0, 4000)
	var my := spin_i(0, 4000)
	add_row(parent, "Panel corner", corner, page_id, "corner anchor %s" % keywords)
	add_pair_row(parent, "Margin X (px)", mx, "Margin Y (px)", my, page_id, "margin x y %s" % keywords)
	return {"corner": corner, "mx": mx, "my": my}


func sync_corner(ed: Dictionary, corner_val: int, mx_val: int, my_val: int) -> void:
	(ed["corner"] as OptionButton).select(clampi(corner_val, 0, 3))
	(ed["mx"] as SpinBox).value = mx_val
	(ed["my"] as SpinBox).value = my_val


func make_chrome_editor(
	parent: Control, page_id: String, keywords: String, empty_is_blank: bool = false
) -> Dictionary:
	var style := opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	var scale := spin_f(0.5, 4.0, 0.05, true)
	var col := chrome_color_picker()
	var orient := chrome_orientation_opt()
	var opacity := chrome_opacity_spin()

	add_pair_row(parent, "Chrome style", style, "Orientation", orient, page_id, "chrome style orientation %s" % keywords)
	add_row(parent, "Chrome scale (border)", scale, page_id, "chrome scale border %s" % keywords)
	add_row(parent, "Chrome opacity", opacity, page_id, "chrome opacity alpha %s" % keywords)
	add_row(parent, "Chrome color", col, page_id, "chrome color tint %s" % keywords)
	return {
		"style": style,
		"scale": scale,
		"color": col,
		"orientation": orient,
		"opacity": opacity,
		"empty_is_blank": empty_is_blank,
	}


func sync_chrome(
	ed: Dictionary, style_id: String, scale_v: float, col: Color, orient: String, opacity_v: float
) -> void:
	var style_ob: OptionButton = ed["style"] as OptionButton
	if bool(ed.get("empty_is_blank", false)) and style_id.strip_edges().is_empty():
		style_ob.select(_SpdUiArt.chrome_style_id_index("blank"))
	else:
		style_ob.select(_SpdUiArt.chrome_style_id_index(style_id))
	(ed["scale"] as SpinBox).value = scale_v
	(ed["color"] as ColorPickerButton).color = rgb_only(col)
	(ed["orientation"] as OptionButton).select(_SpdUiArt.chrome_orientation_index(orient))
	(ed["opacity"] as SpinBox).value = opacity_v


func read_chrome(ed: Dictionary, existing_style: String = "") -> Dictionary:
	var style_ob: OptionButton = ed["style"] as OptionButton
	var style_id := "window"
	if style_ob.selected >= 0 and style_ob.selected < _SpdUiArt.CHROME_STYLE_IDS.size():
		style_id = _SpdUiArt.CHROME_STYLE_IDS[style_ob.selected]
	if bool(ed.get("empty_is_blank", false)) and style_id == "blank" and existing_style.strip_edges().is_empty():
		style_id = ""
	return {
		"style": style_id,
		"scale": clampf(float((ed["scale"] as SpinBox).value), 0.5, 4.0),
		"color": rgb_only((ed["color"] as ColorPickerButton).color),
		"orientation": selected_chrome_orientation(ed["orientation"] as OptionButton),
		"opacity": clampf(float((ed["opacity"] as SpinBox).value), 0.0, 1.0),
	}


## Unified Main/Vertical placement card with inline Scene Gates and Layer (Z-depth).
func make_placement_section(
	parent: Control,
	element_key: String,
	page_id: String,
	keywords: String,
	build_main_fn: Callable,
	build_vert_fn: Callable,
	gate_registry: Dictionary,
	z_registry: Dictionary,
	title: String = "Placement, Layer & Scene Gates",
	allow_vertical_master: bool = true
) -> Dictionary:
	var card := make_card(
		parent,
		title,
		"Switch between Main (1920×1080) and Vertical (1080×1920). Changes sync with Scene Gates & Layer Order."
	)

	var sw_row := HBoxContainer.new()
	sw_row.add_theme_constant_override("separation", 6)
	card.add_child(sw_row)

	var btn_main := Button.new()
	btn_main.text = "Main (1920×1080)"
	btn_main.toggle_mode = true
	btn_main.button_pressed = true
	var btn_vert := Button.new()
	btn_vert.text = "Vertical (1080×1920)"
	btn_vert.toggle_mode = true
	btn_vert.button_pressed = false
	sw_row.add_child(btn_main)
	sw_row.add_child(btn_vert)

	var main_pane := VBoxContainer.new()
	main_pane.add_theme_constant_override("separation", 8)
	card.add_child(main_pane)

	var vert_pane := VBoxContainer.new()
	vert_pane.add_theme_constant_override("separation", 8)
	vert_pane.visible = false
	card.add_child(vert_pane)

	var apply_tab := func(show_vert: bool) -> void:
		btn_main.set_pressed_no_signal(not show_vert)
		btn_vert.set_pressed_no_signal(show_vert)
		btn_main.add_theme_stylebox_override(
			"normal", _ThemeV2.pill_inactive_style() if show_vert else _ThemeV2.pill_active_style()
		)
		btn_main.add_theme_stylebox_override(
			"pressed", _ThemeV2.pill_active_style()
		)
		btn_vert.add_theme_stylebox_override(
			"normal", _ThemeV2.pill_active_style() if show_vert else _ThemeV2.pill_inactive_style()
		)
		btn_vert.add_theme_stylebox_override(
			"pressed", _ThemeV2.pill_active_style()
		)
		main_pane.visible = not show_vert
		vert_pane.visible = show_vert

	apply_tab.call(false)
	btn_main.pressed.connect(func() -> void: apply_tab.call(false))
	btn_vert.pressed.connect(func() -> void: apply_tab.call(true))

	if build_main_fn.is_valid():
		build_main_fn.call(main_pane)

	var vert_show_cb: CheckBox = null
	if allow_vertical_master:
		vert_show_cb = CheckBox.new()
		vert_show_cb.text = "Show in Vertical companion (F4)"
		add_row(vert_pane, "Vertical visibility", vert_show_cb, page_id, "vertical show %s" % keywords)

	if build_vert_fn.is_valid():
		build_vert_fn.call(vert_pane)

	# Add inline Layer (Z-depth) + Scene Gates for both Main ("h") and Vertical ("v")
	var z_controls := {}
	var gate_controls := {}
	var default_z := int(UiLayoutData.default_layer_z().get(element_key, 0))

	for pair in [["h", main_pane, "Main"], ["v", vert_pane, "Vertical"]]:
		var layout_id: String = str(pair[0])
		var host: VBoxContainer = pair[1] as VBoxContainer
		var layout_lbl: String = str(pair[2])

		var sep := HSeparator.new()
		host.add_child(sep)

		var z_box := HBoxContainer.new()
		z_box.add_theme_constant_override("separation", 8)
		var z_spin := spin_i(UiLayoutData.LAYER_Z_MIN, UiLayoutData.LAYER_Z_MAX)
		z_spin.tooltip_text = "CanvasLayer draw order (-20..100). Higher numbers draw on top. Default: %d" % default_z
		watch_control(z_spin)
		var z_reset := Button.new()
		z_reset.text = "Default (%d)" % default_z
		z_reset.pressed.connect(func() -> void:
			z_spin.value = default_z
		)
		z_box.add_child(z_spin)
		z_box.add_child(z_reset)
		add_row(
			host,
			"%s Layer (Z-depth)" % layout_lbl,
			z_box,
			page_id,
			"%s layer z depth order stack %s" % [layout_lbl.to_lower(), keywords],
			false
		)
		var z_key := "%s|%s" % [layout_id, element_key]
		if not z_registry.has(z_key):
			z_registry[z_key] = []
		(z_registry[z_key] as Array).append(z_spin)
		z_spin.value_changed.connect(func(val: float) -> void:
			if on_sync_layer_z.is_valid():
				on_sync_layer_z.call(layout_id, element_key, int(val), z_spin)
		)
		z_controls[layout_id] = z_spin

		var gates_hb := HBoxContainer.new()
		gates_hb.add_theme_constant_override("separation", 14)
		var cbs := {}
		for b_pair in [["pause", "LIVE - PAUSE"], ["main", "LIVE - MAIN"], ["other", "Other scenes"]]:
			var bucket: String = str(b_pair[0])
			var cb := CheckBox.new()
			cb.text = str(b_pair[1])
			watch_control(cb)
			gates_hb.add_child(cb)
			var g_key := "%s|%s|%s" % [layout_id, element_key, bucket]
			if not gate_registry.has(g_key):
				gate_registry[g_key] = []
			(gate_registry[g_key] as Array).append(cb)
			cb.toggled.connect(func(pressed: bool) -> void:
				if on_sync_gate.is_valid():
					on_sync_gate.call(layout_id, element_key, bucket, pressed, cb)
			)
			cbs[bucket] = cb
		add_row(
			host,
			"%s Scene Gates" % layout_lbl,
			gates_hb,
			page_id,
			"%s scene gate pause main other %s" % [layout_lbl.to_lower(), keywords],
			false
		)
		gate_controls[layout_id] = cbs

	return {
		"vert_show": vert_show_cb,
		"z_controls": z_controls,
		"gate_controls": gate_controls,
	}
