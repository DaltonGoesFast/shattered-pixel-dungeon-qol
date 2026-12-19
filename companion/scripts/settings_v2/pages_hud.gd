extends RefCounted

## HUD Widget pages for Settings v2:
## - chat_spend
## - free_promos
## - double_points
## - nine_challenge
## - viewer_counts
## - id_overlay
## - talents

const _UIV2 := preload("res://scripts/settings_v2/settings_v2_ui.gd")

var _ui: _UIV2
var _ctx: Dictionary

# Chat Spend
var _spend_ind: CheckBox
var _spend_corner: Dictionary
var _vspend_corner: Dictionary
var _spend_vert_show: CheckBox
var _vert_hide_spend_off: CheckBox
var _spend_label_fs: SpinBox
var _spend_pad_h: SpinBox
var _spend_pad_v: SpinBox
var _spend_chrome: Dictionary

# Free Promos
var _free_vis: CheckBox
var _free_corner: Dictionary
var _vfree_corner: Dictionary
var _free_vert_show: CheckBox
var _free_fs: SpinBox
var _free_mw: SpinBox
var _free_pad_h: SpinBox
var _free_pad_v: SpinBox
var _free_chrome: Dictionary

# 2x Points
var _dp_vis: CheckBox
var _dp_corner: Dictionary
var _vdp_corner: Dictionary
var _dp_vert_show: CheckBox
var _dp_fs: SpinBox
var _dp_color: ColorPickerButton
var _dp_pad_h: SpinBox
var _dp_pad_v: SpinBox
var _dp_chrome: Dictionary

# 9-Challenge Deaths
var _nine_vis: CheckBox
var _nine_corner: Dictionary
var _vnine_corner: Dictionary
var _nine_vert_show: CheckBox
var _nine_fs: SpinBox
var _nine_color: ColorPickerButton
var _nine_pad_h: SpinBox
var _nine_pad_v: SpinBox
var _nine_chrome: Dictionary

# Viewer Counts
var _vc_vis: CheckBox
var _vc_twitch: CheckBox
var _vc_youtube: CheckBox
var _vc_tiktok: CheckBox
var _vc_layout: OptionButton
var _vc_icons: CheckBox
var _vc_corner: Dictionary
var _vvc_corner: Dictionary
var _vc_vert_show: CheckBox
var _vc_fs: SpinBox
var _vc_color: ColorPickerButton
var _vc_pad_h: SpinBox
var _vc_pad_v: SpinBox
var _vc_chrome: Dictionary

# ID Overlay
var _id_on: CheckBox
var _id_zone: Dictionary
var _vid_zone: Dictionary
var _id_vert_show: CheckBox
var _id_cw: SpinBox
var _id_ch: SpinBox
var _id_pad: SpinBox
var _id_iconf: SpinBox
var _id_flow: SpinBox
var _id_block: SpinBox
var _icon_cell_bg: ColorPickerButton

# Talents
var _talents_vis: CheckBox
var _talents_pin_preview: CheckBox
var _talents_corner: Dictionary
var _vtalents_corner: Dictionary
var _talents_vert_show: CheckBox
var _talents_scale: SpinBox
var _talents_h_sep: SpinBox
var _talents_v_sep: SpinBox
var _talents_pad_h: SpinBox
var _talents_pad_v: SpinBox
var _talents_chrome: Dictionary


func build(ui: _UIV2, ctx: Dictionary) -> void:
	_ui = ui
	_ctx = ctx
	_build_chat_spend_page()
	_build_free_promos_page()
	_build_double_points_page()
	_build_nine_challenge_page()
	_build_viewer_counts_page()
	_build_id_overlay_page()
	_build_talents_page()


func _build_chat_spend_page() -> void:
	var pid := "chat_spend"
	var shell: Dictionary = _ui.make_page_shell(
		"Chat Spend",
		"On-screen indicator showing whether chat point spending is currently enabled."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Indicator")
	_spend_ind = CheckBox.new()
	_spend_ind.text = "Show on-screen Chat spend indicator"
	_ui.add_row(gen_card, "Enabled", _spend_ind, pid, "chat spend indicator visible")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"spend_indicator",
		pid,
		"chat spend",
		func(pane: VBoxContainer) -> void:
			_spend_corner = _ui.make_corner_editor(pane, pid, "chat spend"),
		func(pane: VBoxContainer) -> void:
			_vspend_corner = _ui.make_corner_editor(pane, pid, "vertical chat spend")
			_vert_hide_spend_off = CheckBox.new()
			_vert_hide_spend_off.text = "Hide badge in Vertical when chat spending is disabled"
			_ui.add_row(pane, "Auto-hide when off", _vert_hide_spend_off, pid, "vertical hide chat spend off"),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_spend_vert_show = res["vert_show"] as CheckBox

	var look_card := _ui.make_card(body, "Look & Chrome")
	_spend_label_fs = _ui.spin_i(8, 64)
	_spend_pad_h = _ui.spin_i(0, 64)
	_spend_pad_v = _ui.spin_i(0, 64)
	_ui.add_row(look_card, "Label font size (px)", _spend_label_fs, pid, "chat spend font size")
	_ui.add_pair_row(look_card, "Padding H (px)", _spend_pad_h, "Padding V (px)", _spend_pad_v, pid, "chat spend padding")
	_spend_chrome = _ui.make_chrome_editor(look_card, pid, "chat spend")


func _build_free_promos_page() -> void:
	var pid := "free_promos"
	var shell: Dictionary = _ui.make_page_shell(
		"Free Promos",
		"Timed free-command promo badge driven by Stream Hub promo_state."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Visibility")
	_free_vis = CheckBox.new()
	_free_vis.text = "Show panel when any promo is active"
	_ui.add_row(gen_card, "Enabled", _free_vis, pid, "free promos active visible")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"free_promos",
		pid,
		"free promos",
		func(pane: VBoxContainer) -> void:
			_free_corner = _ui.make_corner_editor(pane, pid, "free promos"),
		func(pane: VBoxContainer) -> void:
			_vfree_corner = _ui.make_corner_editor(pane, pid, "vertical free promos"),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_free_vert_show = res["vert_show"] as CheckBox

	var look_card := _ui.make_card(body, "Look & Chrome")
	_free_fs = _ui.spin_i(8, 36)
	_free_mw = _ui.spin_i(160, 1600)
	_free_pad_h = _ui.spin_i(0, 64)
	_free_pad_v = _ui.spin_i(0, 64)
	_ui.add_pair_row(look_card, "Font size (px)", _free_fs, "Max width (px)", _free_mw, pid, "free promos font max width")
	_ui.add_pair_row(look_card, "Padding H (px)", _free_pad_h, "Padding V (px)", _free_pad_v, pid, "free promos padding")
	_free_chrome = _ui.make_chrome_editor(look_card, pid, "free promos")


func _build_double_points_page() -> void:
	var pid := "double_points"
	var shell: Dictionary = _ui.make_page_shell(
		"2x Points",
		"Global 2x points indicator (!doublepoints / !fard) driven by Stream Hub."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Visibility")
	_dp_vis = CheckBox.new()
	_dp_vis.text = "Show panel while 2x points is active"
	_ui.add_row(gen_card, "Enabled", _dp_vis, pid, "double points 2x active fard")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"double_points",
		pid,
		"double points 2x",
		func(pane: VBoxContainer) -> void:
			_dp_corner = _ui.make_corner_editor(pane, pid, "double points 2x"),
		func(pane: VBoxContainer) -> void:
			_vdp_corner = _ui.make_corner_editor(pane, pid, "vertical double points 2x"),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_dp_vert_show = res["vert_show"] as CheckBox

	var look_card := _ui.make_card(body, "Look & Chrome")
	_dp_fs = _ui.spin_i(8, 48)
	_dp_color = _ui.color_picker()
	_dp_pad_h = _ui.spin_i(0, 64)
	_dp_pad_v = _ui.spin_i(0, 64)
	_ui.add_pair_row(look_card, "Font size (px)", _dp_fs, "Font color", _dp_color, pid, "double points font color")
	_ui.add_pair_row(look_card, "Padding H (px)", _dp_pad_h, "Padding V (px)", _dp_pad_v, pid, "double points padding")
	_dp_chrome = _ui.make_chrome_editor(look_card, pid, "double points")


func _build_nine_challenge_page() -> void:
	var pid := "nine_challenge"
	var shell: Dictionary = _ui.make_page_shell(
		"9-Challenge Deaths",
		"Career 9-challenge death counter panel."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Visibility")
	_nine_vis = CheckBox.new()
	_nine_vis.text = "Always show career 9-challenge death count"
	_ui.add_row(gen_card, "Enabled", _nine_vis, pid, "nine 9 challenge deaths career")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"nine_challenge_deaths",
		pid,
		"9 challenge deaths",
		func(pane: VBoxContainer) -> void:
			_nine_corner = _ui.make_corner_editor(pane, pid, "9 challenge deaths"),
		func(pane: VBoxContainer) -> void:
			_vnine_corner = _ui.make_corner_editor(pane, pid, "vertical 9 challenge deaths"),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_nine_vert_show = res["vert_show"] as CheckBox

	var look_card := _ui.make_card(body, "Look & Chrome")
	_nine_fs = _ui.spin_i(8, 48)
	_nine_color = _ui.color_picker()
	_nine_pad_h = _ui.spin_i(0, 64)
	_nine_pad_v = _ui.spin_i(0, 64)
	_ui.add_pair_row(look_card, "Font size (px)", _nine_fs, "Font color", _nine_color, pid, "9 challenge deaths font color")
	_ui.add_pair_row(look_card, "Padding H (px)", _nine_pad_h, "Padding V (px)", _nine_pad_v, pid, "9 challenge deaths padding")
	_nine_chrome = _ui.make_chrome_editor(look_card, pid, "9 challenge deaths")


func _build_viewer_counts_page() -> void:
	var pid := "viewer_counts"
	var shell: Dictionary = _ui.make_page_shell(
		"Viewer Counts",
		"Concurrent viewer counts aggregated by Stream Hub for Twitch, YouTube, and TikTok. A * indicates a stale reading."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Platforms & Layout")
	_vc_vis = CheckBox.new()
	_vc_vis.text = "Show viewer-count panel"
	_vc_twitch = CheckBox.new()
	_vc_twitch.text = "Twitch"
	_vc_youtube = CheckBox.new()
	_vc_youtube.text = "YouTube"
	_vc_tiktok = CheckBox.new()
	_vc_tiktok.text = "TikTok"
	_vc_layout = _ui.opt(PackedStringArray(["Row", "Stack", "Total"]))
	_vc_icons = CheckBox.new()
	_vc_icons.text = "Show platform badges"

	_ui.add_row(gen_card, "Enabled", _vc_vis, pid, "viewer counts show")
	var plat_hb := HBoxContainer.new()
	plat_hb.add_theme_constant_override("separation", 14)
	for cb in [_vc_twitch, _vc_youtube, _vc_tiktok]:
		_ui.watch_control(cb)
		plat_hb.add_child(cb)
	_ui.add_row(gen_card, "Platforms", plat_hb, pid, "viewer counts twitch youtube tiktok", false)
	_ui.add_pair_row(gen_card, "Layout mode", _vc_layout, "Platform badges", _vc_icons, pid, "viewer counts row stack total badges")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"viewer_counts",
		pid,
		"viewer counts",
		func(pane: VBoxContainer) -> void:
			_vc_corner = _ui.make_corner_editor(pane, pid, "viewer counts"),
		func(pane: VBoxContainer) -> void:
			_vvc_corner = _ui.make_corner_editor(pane, pid, "vertical viewer counts"),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_vc_vert_show = res["vert_show"] as CheckBox

	var look_card := _ui.make_card(body, "Look & Chrome")
	_vc_fs = _ui.spin_i(8, 64)
	_vc_color = _ui.color_picker()
	_vc_pad_h = _ui.spin_i(0, 64)
	_vc_pad_v = _ui.spin_i(0, 64)
	_ui.add_pair_row(look_card, "Font size (px)", _vc_fs, "Font color", _vc_color, pid, "viewer counts font color")
	_ui.add_pair_row(look_card, "Padding H (px)", _vc_pad_h, "Padding V (px)", _vc_pad_v, pid, "viewer counts padding")
	_vc_chrome = _ui.make_chrome_editor(look_card, pid, "viewer counts")


func _build_id_overlay_page() -> void:
	var pid := "id_overlay"
	var shell: Dictionary = _ui.make_page_shell(
		"ID Overlay",
		"Potion & scroll identification strip synced from live game snapshots."
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Strip")
	_id_on = CheckBox.new()
	_id_on.text = "ID overlay enabled"
	_ui.add_row(gen_card, "Enabled", _id_on, pid, "id overlay potion scroll enabled")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"id_overlay",
		pid,
		"id overlay",
		func(pane: VBoxContainer) -> void:
			_id_zone = _ui.make_zone_editor(pane, pid, "id overlay", 32, 4000, 4000, 400),
		func(pane: VBoxContainer) -> void:
			_vid_zone = _ui.make_zone_editor(pane, pid, "vertical id overlay", 32, 4000, 4000, 4000),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_id_vert_show = res["vert_show"] as CheckBox

	var cells_card := _ui.make_card(body, "Cells & Tile Style")
	_id_cw = _ui.spin_i(16, 200)
	_id_ch = _ui.spin_i(16, 200)
	_id_pad = _ui.spin_i(0, 32)
	_id_iconf = _ui.spin_f(0.1, 0.95, 0.01, true)
	_id_flow = _ui.spin_i(0, 48)
	_id_block = _ui.spin_i(0, 80)
	_icon_cell_bg = _ui.color_picker()
	_ui.add_pair_row(cells_card, "Cell width (px)", _id_cw, "Cell height (px)", _id_ch, pid, "id cell width height")
	_ui.add_pair_row(cells_card, "Cell padding (px)", _id_pad, "Flow separation (px)", _id_flow, pid, "id cell padding flow")
	_ui.add_row(cells_card, "Known icon fraction", _id_iconf, pid, "id known icon fraction")
	_ui.add_row(cells_card, "Potion / scroll block gap (px)", _id_block, pid, "id block gap")
	_ui.add_row(cells_card, "Icon tile background (ID + alerts, A=0 = clear)", _icon_cell_bg, pid, "icon tile cell background color")


func _build_talents_page() -> void:
	var pid := "talents"
	_talents_pin_preview = CheckBox.new()
	_talents_pin_preview.text = "Pin sample preview"
	_talents_pin_preview.toggled.connect(_on_talents_preview_pin_toggled)

	var shell: Dictionary = _ui.make_page_shell(
		"Talents",
		"Tiered talent icon grid overlay.",
		_talents_pin_preview
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(body, "Visibility")
	_talents_vis = CheckBox.new()
	_talents_vis.text = "Show talents overlay"
	_ui.add_row(gen_card, "Enabled", _talents_vis, pid, "talents overlay show")

	var res: Dictionary = _ui.make_placement_section(
		body,
		"talents",
		pid,
		"talents",
		func(pane: VBoxContainer) -> void:
			_talents_corner = _ui.make_corner_editor(pane, pid, "talents"),
		func(pane: VBoxContainer) -> void:
			_vtalents_corner = _ui.make_corner_editor(pane, pid, "vertical talents"),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_talents_vert_show = res["vert_show"] as CheckBox

	var look_card := _ui.make_card(body, "Scale, Gaps & Chrome")
	_talents_scale = _ui.spin_f(0.5, 6.0, 0.1, true)
	_talents_h_sep = _ui.spin_i(0, 32)
	_talents_v_sep = _ui.spin_i(0, 32)
	_talents_pad_h = _ui.spin_i(0, 64)
	_talents_pad_v = _ui.spin_i(0, 64)
	_ui.add_row(look_card, "Scale multiplier", _talents_scale, pid, "talents scale")
	_ui.add_pair_row(look_card, "Horizontal gap (px)", _talents_h_sep, "Vertical tier gap (px)", _talents_v_sep, pid, "talents gap sep")
	_ui.add_pair_row(look_card, "Padding H (px)", _talents_pad_h, "Padding V (px)", _talents_pad_v, pid, "talents padding")
	_talents_chrome = _ui.make_chrome_editor(look_card, pid, "talents", true)

	for ctrl in [
		_talents_vis, _talents_corner["corner"], _talents_corner["mx"], _talents_corner["my"],
		_talents_scale, _talents_h_sep, _talents_v_sep, _talents_pad_h, _talents_pad_v,
		_talents_chrome["style"], _talents_chrome["scale"], _talents_chrome["color"],
		_talents_chrome["orientation"], _talents_chrome["opacity"],
	]:
		if ctrl is SpinBox:
			(ctrl as SpinBox).value_changed.connect(_on_talents_preview_input_changed)
		elif ctrl is OptionButton:
			(ctrl as OptionButton).item_selected.connect(_on_talents_preview_input_changed)
		elif ctrl is CheckBox:
			(ctrl as CheckBox).toggled.connect(_on_talents_preview_input_changed)
		elif ctrl is ColorPickerButton:
			(ctrl as ColorPickerButton).color_changed.connect(_on_talents_preview_input_changed)


func sync_from_config() -> void:
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()

	# Chat Spend
	_spend_ind.button_pressed = CompanionConfig.spend_indicator_visible
	_ui.sync_corner(_spend_corner, CompanionConfig.spend_indicator_corner, CompanionConfig.spend_indicator_margin_x, CompanionConfig.spend_indicator_margin_y)
	_ui.sync_corner(_vspend_corner, L.spend_indicator_corner, L.spend_indicator_margin_x, L.spend_indicator_margin_y)
	_spend_vert_show.button_pressed = L.show_spend_indicator
	_vert_hide_spend_off.button_pressed = L.hide_spend_when_off
	_spend_label_fs.value = CompanionConfig.spend_indicator_font_size_px
	_spend_pad_h.value = CompanionConfig.spend_indicator_padding_h_px
	_spend_pad_v.value = CompanionConfig.spend_indicator_padding_v_px
	_ui.sync_chrome(_spend_chrome, CompanionConfig.spend_indicator_chrome_style, CompanionConfig.spend_indicator_chrome_scale, CompanionConfig.spend_indicator_chrome_color, CompanionConfig.spend_indicator_chrome_orientation, CompanionConfig.spend_indicator_chrome_opacity)

	# Free Promos
	_free_vis.button_pressed = CompanionConfig.free_promos_panel_visible
	_ui.sync_corner(_free_corner, CompanionConfig.free_promos_corner, CompanionConfig.free_promos_margin_x, CompanionConfig.free_promos_margin_y)
	_ui.sync_corner(_vfree_corner, L.free_promos_corner, L.free_promos_margin_x, L.free_promos_margin_y)
	_free_vert_show.button_pressed = L.show_free_promos
	_free_fs.value = CompanionConfig.free_promos_font_size_px
	_free_mw.value = CompanionConfig.free_promos_max_width_px
	_free_pad_h.value = CompanionConfig.free_promos_padding_h_px
	_free_pad_v.value = CompanionConfig.free_promos_padding_v_px
	_ui.sync_chrome(_free_chrome, CompanionConfig.free_promos_chrome_style, CompanionConfig.free_promos_chrome_scale, CompanionConfig.free_promos_chrome_color, CompanionConfig.free_promos_chrome_orientation, CompanionConfig.free_promos_chrome_opacity)

	# 2x Points
	_dp_vis.button_pressed = CompanionConfig.double_points_panel_visible
	_ui.sync_corner(_dp_corner, CompanionConfig.double_points_corner, CompanionConfig.double_points_margin_x, CompanionConfig.double_points_margin_y)
	_ui.sync_corner(_vdp_corner, L.double_points_corner, L.double_points_margin_x, L.double_points_margin_y)
	_dp_vert_show.button_pressed = L.show_double_points
	_dp_fs.value = CompanionConfig.double_points_font_size_px
	_dp_color.color = CompanionConfig.double_points_font_color
	_dp_pad_h.value = CompanionConfig.double_points_padding_h_px
	_dp_pad_v.value = CompanionConfig.double_points_padding_v_px
	_ui.sync_chrome(_dp_chrome, CompanionConfig.double_points_chrome_style, CompanionConfig.double_points_chrome_scale, CompanionConfig.double_points_chrome_color, CompanionConfig.double_points_chrome_orientation, CompanionConfig.double_points_chrome_opacity)

	# 9-Challenge Deaths
	_nine_vis.button_pressed = CompanionConfig.nine_challenge_deaths_panel_visible
	_ui.sync_corner(_nine_corner, CompanionConfig.nine_challenge_deaths_corner, CompanionConfig.nine_challenge_deaths_margin_x, CompanionConfig.nine_challenge_deaths_margin_y)
	_ui.sync_corner(_vnine_corner, L.nine_challenge_deaths_corner, L.nine_challenge_deaths_margin_x, L.nine_challenge_deaths_margin_y)
	_nine_vert_show.button_pressed = L.show_nine_challenge_deaths
	_nine_fs.value = CompanionConfig.nine_challenge_deaths_font_size_px
	_nine_color.color = CompanionConfig.nine_challenge_deaths_font_color
	_nine_pad_h.value = CompanionConfig.nine_challenge_deaths_padding_h_px
	_nine_pad_v.value = CompanionConfig.nine_challenge_deaths_padding_v_px
	_ui.sync_chrome(_nine_chrome, CompanionConfig.nine_challenge_deaths_chrome_style, CompanionConfig.nine_challenge_deaths_chrome_scale, CompanionConfig.nine_challenge_deaths_chrome_color, CompanionConfig.nine_challenge_deaths_chrome_orientation, CompanionConfig.nine_challenge_deaths_chrome_opacity)

	# Viewer Counts
	_vc_vis.button_pressed = CompanionConfig.viewer_counts_panel_visible
	_vc_twitch.button_pressed = CompanionConfig.viewer_counts_show_twitch
	_vc_youtube.button_pressed = CompanionConfig.viewer_counts_show_youtube
	_vc_tiktok.button_pressed = CompanionConfig.viewer_counts_show_tiktok
	_UIV2.select_option_text(_vc_layout, CompanionConfig.viewer_counts_layout_mode)
	_vc_icons.button_pressed = CompanionConfig.viewer_counts_show_icons
	_ui.sync_corner(_vc_corner, CompanionConfig.viewer_counts_corner, CompanionConfig.viewer_counts_margin_x, CompanionConfig.viewer_counts_margin_y)
	_ui.sync_corner(_vvc_corner, L.viewer_counts_corner, L.viewer_counts_margin_x, L.viewer_counts_margin_y)
	_vc_vert_show.button_pressed = L.show_viewer_counts
	_vc_fs.value = CompanionConfig.viewer_counts_font_size_px
	_vc_color.color = CompanionConfig.viewer_counts_font_color
	_vc_pad_h.value = CompanionConfig.viewer_counts_padding_h_px
	_vc_pad_v.value = CompanionConfig.viewer_counts_padding_v_px
	_ui.sync_chrome(_vc_chrome, CompanionConfig.viewer_counts_chrome_style, CompanionConfig.viewer_counts_chrome_scale, CompanionConfig.viewer_counts_chrome_color, CompanionConfig.viewer_counts_chrome_orientation, CompanionConfig.viewer_counts_chrome_opacity)

	# ID Overlay
	_id_on.button_pressed = CompanionConfig.id_overlay_enabled
	_ui.sync_zone(_id_zone, CompanionConfig.id_zone_x_px, CompanionConfig.id_zone_y_px, CompanionConfig.id_zone_width_px, CompanionConfig.id_zone_height_px, CompanionConfig.id_zone_bottom_margin_px)
	_ui.sync_zone(_vid_zone, L.id_zone_x_px, L.id_zone_y_px, L.id_zone_width_px, L.id_zone_height_px, L.id_zone_bottom_margin_px)
	_id_vert_show.button_pressed = L.show_id_overlay
	_id_cw.value = CompanionConfig.id_cell_width_px
	_id_ch.value = CompanionConfig.id_cell_height_px
	_id_pad.value = CompanionConfig.id_cell_padding_px
	_id_iconf.value = CompanionConfig.id_known_icon_fraction
	_id_flow.value = CompanionConfig.id_flow_h_separation_px
	_id_block.value = CompanionConfig.id_block_separation_px
	_icon_cell_bg.color = CompanionConfig.icon_cell_background_color

	# Talents
	_talents_vis.button_pressed = CompanionConfig.talents_overlay_enabled
	_talents_pin_preview.set_pressed_no_signal(CompanionConfig.preview_pin_talents)
	_ui.sync_corner(_talents_corner, CompanionConfig.talents_corner, CompanionConfig.talents_margin_x, CompanionConfig.talents_margin_y)
	_ui.sync_corner(_vtalents_corner, L.talents_corner, L.talents_margin_x, L.talents_margin_y)
	_talents_vert_show.button_pressed = L.show_talents
	_talents_scale.value = CompanionConfig.talents_scale
	_talents_h_sep.value = CompanionConfig.talents_h_separation
	_talents_v_sep.value = CompanionConfig.talents_v_separation
	_talents_pad_h.value = CompanionConfig.talents_padding_h_px
	_talents_pad_v.value = CompanionConfig.talents_padding_v_px
	_ui.sync_chrome(_talents_chrome, CompanionConfig.talents_chrome_style, CompanionConfig.talents_chrome_scale, CompanionConfig.talents_chrome_color, CompanionConfig.talents_chrome_orientation, CompanionConfig.talents_chrome_opacity)


func apply_to_config() -> void:
	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	var L: UiLayoutData = CompanionConfig.vertical_layout

	# Chat Spend
	CompanionConfig.spend_indicator_visible = _spend_ind.button_pressed
	CompanionConfig.spend_indicator_corner = clampi((_spend_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.spend_indicator_margin_x = int((_spend_corner["mx"] as SpinBox).value)
	CompanionConfig.spend_indicator_margin_y = int((_spend_corner["my"] as SpinBox).value)
	L.spend_indicator_corner = clampi((_vspend_corner["corner"] as OptionButton).selected, 0, 3)
	L.spend_indicator_margin_x = int((_vspend_corner["mx"] as SpinBox).value)
	L.spend_indicator_margin_y = int((_vspend_corner["my"] as SpinBox).value)
	L.show_spend_indicator = _spend_vert_show.button_pressed
	L.hide_spend_when_off = _vert_hide_spend_off.button_pressed
	CompanionConfig.spend_indicator_font_size_px = clampi(int(_spend_label_fs.value), 8, 64)
	CompanionConfig.spend_indicator_padding_h_px = clampi(int(_spend_pad_h.value), 0, 64)
	CompanionConfig.spend_indicator_padding_v_px = clampi(int(_spend_pad_v.value), 0, 64)
	var sc: Dictionary = _ui.read_chrome(_spend_chrome)
	CompanionConfig.spend_indicator_chrome_style = sc["style"]
	CompanionConfig.spend_indicator_chrome_scale = sc["scale"]
	CompanionConfig.spend_indicator_chrome_color = sc["color"]
	CompanionConfig.spend_indicator_chrome_orientation = sc["orientation"]
	CompanionConfig.spend_indicator_chrome_opacity = sc["opacity"]

	# Free Promos
	CompanionConfig.free_promos_panel_visible = _free_vis.button_pressed
	CompanionConfig.free_promos_corner = clampi((_free_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.free_promos_margin_x = int((_free_corner["mx"] as SpinBox).value)
	CompanionConfig.free_promos_margin_y = int((_free_corner["my"] as SpinBox).value)
	L.free_promos_corner = clampi((_vfree_corner["corner"] as OptionButton).selected, 0, 3)
	L.free_promos_margin_x = int((_vfree_corner["mx"] as SpinBox).value)
	L.free_promos_margin_y = int((_vfree_corner["my"] as SpinBox).value)
	L.show_free_promos = _free_vert_show.button_pressed
	CompanionConfig.free_promos_font_size_px = clampi(int(_free_fs.value), 8, 36)
	CompanionConfig.free_promos_max_width_px = clampi(int(_free_mw.value), 160, 1600)
	CompanionConfig.free_promos_padding_h_px = clampi(int(_free_pad_h.value), 0, 64)
	CompanionConfig.free_promos_padding_v_px = clampi(int(_free_pad_v.value), 0, 64)
	var fc: Dictionary = _ui.read_chrome(_free_chrome)
	CompanionConfig.free_promos_chrome_style = fc["style"]
	CompanionConfig.free_promos_chrome_scale = fc["scale"]
	CompanionConfig.free_promos_chrome_color = fc["color"]
	CompanionConfig.free_promos_chrome_orientation = fc["orientation"]
	CompanionConfig.free_promos_chrome_opacity = fc["opacity"]

	# 2x Points
	CompanionConfig.double_points_panel_visible = _dp_vis.button_pressed
	CompanionConfig.double_points_corner = clampi((_dp_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.double_points_margin_x = int((_dp_corner["mx"] as SpinBox).value)
	CompanionConfig.double_points_margin_y = int((_dp_corner["my"] as SpinBox).value)
	L.double_points_corner = clampi((_vdp_corner["corner"] as OptionButton).selected, 0, 3)
	L.double_points_margin_x = int((_vdp_corner["mx"] as SpinBox).value)
	L.double_points_margin_y = int((_vdp_corner["my"] as SpinBox).value)
	L.show_double_points = _dp_vert_show.button_pressed
	CompanionConfig.double_points_font_size_px = clampi(int(_dp_fs.value), 8, 48)
	CompanionConfig.double_points_font_color = _dp_color.color
	CompanionConfig.double_points_padding_h_px = clampi(int(_dp_pad_h.value), 0, 64)
	CompanionConfig.double_points_padding_v_px = clampi(int(_dp_pad_v.value), 0, 64)
	var dc: Dictionary = _ui.read_chrome(_dp_chrome)
	CompanionConfig.double_points_chrome_style = dc["style"]
	CompanionConfig.double_points_chrome_scale = dc["scale"]
	CompanionConfig.double_points_chrome_color = dc["color"]
	CompanionConfig.double_points_chrome_orientation = dc["orientation"]
	CompanionConfig.double_points_chrome_opacity = dc["opacity"]

	# 9-Challenge Deaths
	CompanionConfig.nine_challenge_deaths_panel_visible = _nine_vis.button_pressed
	CompanionConfig.nine_challenge_deaths_corner = clampi((_nine_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.nine_challenge_deaths_margin_x = int((_nine_corner["mx"] as SpinBox).value)
	CompanionConfig.nine_challenge_deaths_margin_y = int((_nine_corner["my"] as SpinBox).value)
	L.nine_challenge_deaths_corner = clampi((_vnine_corner["corner"] as OptionButton).selected, 0, 3)
	L.nine_challenge_deaths_margin_x = int((_vnine_corner["mx"] as SpinBox).value)
	L.nine_challenge_deaths_margin_y = int((_vnine_corner["my"] as SpinBox).value)
	L.show_nine_challenge_deaths = _nine_vert_show.button_pressed
	CompanionConfig.nine_challenge_deaths_font_size_px = clampi(int(_nine_fs.value), 8, 48)
	CompanionConfig.nine_challenge_deaths_font_color = _nine_color.color
	CompanionConfig.nine_challenge_deaths_padding_h_px = clampi(int(_nine_pad_h.value), 0, 64)
	CompanionConfig.nine_challenge_deaths_padding_v_px = clampi(int(_nine_pad_v.value), 0, 64)
	var nc: Dictionary = _ui.read_chrome(_nine_chrome)
	CompanionConfig.nine_challenge_deaths_chrome_style = nc["style"]
	CompanionConfig.nine_challenge_deaths_chrome_scale = nc["scale"]
	CompanionConfig.nine_challenge_deaths_chrome_color = nc["color"]
	CompanionConfig.nine_challenge_deaths_chrome_orientation = nc["orientation"]
	CompanionConfig.nine_challenge_deaths_chrome_opacity = nc["opacity"]

	# Viewer Counts
	CompanionConfig.viewer_counts_panel_visible = _vc_vis.button_pressed
	CompanionConfig.viewer_counts_show_twitch = _vc_twitch.button_pressed
	CompanionConfig.viewer_counts_show_youtube = _vc_youtube.button_pressed
	CompanionConfig.viewer_counts_show_tiktok = _vc_tiktok.button_pressed
	CompanionConfig.viewer_counts_layout_mode = _vc_layout.get_item_text(_vc_layout.selected).to_lower()
	CompanionConfig.viewer_counts_show_icons = _vc_icons.button_pressed
	CompanionConfig.viewer_counts_corner = clampi((_vc_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.viewer_counts_margin_x = int((_vc_corner["mx"] as SpinBox).value)
	CompanionConfig.viewer_counts_margin_y = int((_vc_corner["my"] as SpinBox).value)
	L.viewer_counts_corner = clampi((_vvc_corner["corner"] as OptionButton).selected, 0, 3)
	L.viewer_counts_margin_x = int((_vvc_corner["mx"] as SpinBox).value)
	L.viewer_counts_margin_y = int((_vvc_corner["my"] as SpinBox).value)
	L.show_viewer_counts = _vc_vert_show.button_pressed
	CompanionConfig.viewer_counts_font_size_px = clampi(int(_vc_fs.value), 8, 64)
	CompanionConfig.viewer_counts_font_color = _vc_color.color
	CompanionConfig.viewer_counts_padding_h_px = clampi(int(_vc_pad_h.value), 0, 64)
	CompanionConfig.viewer_counts_padding_v_px = clampi(int(_vc_pad_v.value), 0, 64)
	var vc: Dictionary = _ui.read_chrome(_vc_chrome)
	CompanionConfig.viewer_counts_chrome_style = vc["style"]
	CompanionConfig.viewer_counts_chrome_scale = vc["scale"]
	CompanionConfig.viewer_counts_chrome_color = vc["color"]
	CompanionConfig.viewer_counts_chrome_orientation = vc["orientation"]
	CompanionConfig.viewer_counts_chrome_opacity = vc["opacity"]

	# ID Overlay
	CompanionConfig.id_overlay_enabled = _id_on.button_pressed
	CompanionConfig.id_zone_x_px = int((_id_zone["x"] as SpinBox).value)
	CompanionConfig.id_zone_y_px = int((_id_zone["y"] as SpinBox).value)
	CompanionConfig.id_zone_width_px = int((_id_zone["w"] as SpinBox).value)
	CompanionConfig.id_zone_height_px = int((_id_zone["h"] as SpinBox).value)
	CompanionConfig.id_zone_bottom_margin_px = int((_id_zone["bm"] as SpinBox).value)
	L.id_zone_x_px = int((_vid_zone["x"] as SpinBox).value)
	L.id_zone_y_px = int((_vid_zone["y"] as SpinBox).value)
	L.id_zone_width_px = int((_vid_zone["w"] as SpinBox).value)
	L.id_zone_height_px = int((_vid_zone["h"] as SpinBox).value)
	L.id_zone_bottom_margin_px = int((_vid_zone["bm"] as SpinBox).value)
	L.show_id_overlay = _id_vert_show.button_pressed
	CompanionConfig.id_cell_width_px = int(_id_cw.value)
	CompanionConfig.id_cell_height_px = int(_id_ch.value)
	CompanionConfig.id_cell_padding_px = int(_id_pad.value)
	CompanionConfig.id_known_icon_fraction = float(_id_iconf.value)
	CompanionConfig.id_flow_h_separation_px = int(_id_flow.value)
	CompanionConfig.id_block_separation_px = int(_id_block.value)
	CompanionConfig.icon_cell_background_color = _icon_cell_bg.color

	# Talents
	CompanionConfig.talents_overlay_enabled = _talents_vis.button_pressed
	CompanionConfig.set_preview_pin("talents", _talents_pin_preview.button_pressed)
	CompanionConfig.talents_corner = clampi((_talents_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.talents_margin_x = int((_talents_corner["mx"] as SpinBox).value)
	CompanionConfig.talents_margin_y = int((_talents_corner["my"] as SpinBox).value)
	L.talents_corner = clampi((_vtalents_corner["corner"] as OptionButton).selected, 0, 3)
	L.talents_margin_x = int((_vtalents_corner["mx"] as SpinBox).value)
	L.talents_margin_y = int((_vtalents_corner["my"] as SpinBox).value)
	L.show_talents = _talents_vert_show.button_pressed
	CompanionConfig.talents_scale = clampf(float(_talents_scale.value), 0.5, 6.0)
	CompanionConfig.talents_h_separation = clampi(int(_talents_h_sep.value), 0, 32)
	CompanionConfig.talents_v_separation = clampi(int(_talents_v_sep.value), 0, 32)
	CompanionConfig.talents_padding_h_px = clampi(int(_talents_pad_h.value), 0, 64)
	CompanionConfig.talents_padding_v_px = clampi(int(_talents_pad_v.value), 0, 64)
	var tc: Dictionary = _ui.read_chrome(_talents_chrome, CompanionConfig.talents_chrome_style)
	CompanionConfig.talents_chrome_style = tc["style"]
	CompanionConfig.talents_chrome_scale = tc["scale"]
	CompanionConfig.talents_chrome_color = tc["color"]
	CompanionConfig.talents_chrome_orientation = tc["orientation"]
	CompanionConfig.talents_chrome_opacity = tc["opacity"]


func _apply_talents_preview_values() -> void:
	CompanionConfig.talents_overlay_enabled = _talents_vis.button_pressed
	CompanionConfig.talents_corner = clampi((_talents_corner["corner"] as OptionButton).selected, 0, 3)
	CompanionConfig.talents_margin_x = int((_talents_corner["mx"] as SpinBox).value)
	CompanionConfig.talents_margin_y = int((_talents_corner["my"] as SpinBox).value)
	CompanionConfig.talents_scale = clampf(float(_talents_scale.value), 0.5, 6.0)
	CompanionConfig.talents_h_separation = clampi(int(_talents_h_sep.value), 0, 32)
	CompanionConfig.talents_v_separation = clampi(int(_talents_v_sep.value), 0, 32)
	CompanionConfig.talents_padding_h_px = clampi(int(_talents_pad_h.value), 0, 64)
	CompanionConfig.talents_padding_v_px = clampi(int(_talents_pad_v.value), 0, 64)
	var tc: Dictionary = _ui.read_chrome(_talents_chrome, CompanionConfig.talents_chrome_style)
	CompanionConfig.talents_chrome_style = tc["style"]
	CompanionConfig.talents_chrome_scale = tc["scale"]
	CompanionConfig.talents_chrome_color = tc["color"]
	CompanionConfig.talents_chrome_orientation = tc["orientation"]
	CompanionConfig.talents_chrome_opacity = tc["opacity"]


func _on_talents_preview_pin_toggled(pinned: bool) -> void:
	if pinned:
		_apply_talents_preview_values()
	CompanionConfig.set_preview_pin("talents", pinned)


func _on_talents_preview_input_changed(_value: Variant) -> void:
	if _talents_pin_preview and _talents_pin_preview.button_pressed:
		_apply_talents_preview_values()
		CompanionConfig.preview_visibility_changed.emit()
