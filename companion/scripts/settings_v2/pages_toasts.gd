extends RefCounted

## Toast & Alert pages for Settings v2:
## - alerts (Command Alerts)
## - tip_toasts (Custom Tip Toasts)
## - paid_notices (Paid Notices)
## - first_words (Welcome Toasts)

const _UIV2 := preload("res://scripts/settings_v2/settings_v2_ui.gd")
const _SpdUiArt := preload("res://scripts/spd_ui_art.gd")

var _ui: _UIV2
var _ctx: Dictionary
var _preview_test_tokens: Dictionary = {}

# Command Alerts
var _pending_cmd: CheckBox
var _aq_max: SpinBox
var _hold: SpinBox
var _fade_in: SpinBox
var _fade_out: SpinBox
var _hold_free: SpinBox
var _fade_in_free: SpinBox
var _fade_out_free: SpinBox
var _ping_alerts: CheckBox
var _fail_alerts: CheckBox
var _mob_idle_fps: SpinBox
var _alert_zone: Dictionary
var _valert_zone: Dictionary
var _alert_vert_show: CheckBox
var _alert_chrome: Dictionary
var _ata: OptionButton
var _alert_title_fs: SpinBox
var _alert_subtitle_fs: SpinBox
var _alert_pad_h: SpinBox
var _alert_pad_v: SpinBox
var _alert_icon_sz: SpinBox
var _alert_preview_pin: CheckBox

# Custom Tip Toasts
var _custom_alerts_on: CheckBox
var _custom_alerts_interval: SpinBox
var _custom_alerts_hold: SpinBox
var _custom_alerts_draft: Array = []
var _custom_alerts_pick: OptionButton
var _custom_alerts_editor_host: VBoxContainer
var _custom_alerts_count_label: Label
var _custom_alerts_selected_index: int = 0
var _custom_alerts_editor: Dictionary = {}
var _tip_preview_pin: CheckBox
var _tip_vert_show: CheckBox

# Paid Notices
var _paid_on: CheckBox
var _paid_qmax: SpinBox
var _paid_ttl: SpinBox
var _paid_fade_in: SpinBox
var _paid_fade_out: SpinBox
var _paid_superchat: CheckBox
var _paid_gifted: CheckBox
var _paid_sub: CheckBox
var _paid_highlight: CheckBox
var _paid_zone: Dictionary
var _vpaid_zone: Dictionary
var _paid_vert_show: CheckBox
var _paid_chrome: Dictionary
var _paid_kind_fs: SpinBox
var _paid_title_fs: SpinBox
var _paid_body_fs: SpinBox
var _paid_kind_color: ColorPickerButton
var _paid_title_color: ColorPickerButton
var _paid_body_color: ColorPickerButton
var _paid_shadow: CheckBox
var _paid_pad_h: SpinBox
var _paid_pad_v: SpinBox
var _paid_sep: SpinBox
var _paid_align: OptionButton
var _paid_pop_scale: CheckBox
var _paid_preview_kind: OptionButton
var _paid_preview_pin: CheckBox

# Welcome Toasts (First Words)
var _fw_on: CheckBox
var _fw_qmax: SpinBox
var _fw_ttl: SpinBox
var _fw_fade_in: SpinBox
var _fw_fade_out: SpinBox
var _fw_zone: Dictionary
var _vfw_zone: Dictionary
var _fw_vert_show: CheckBox
var _fw_chrome: Dictionary
var _fw_font_size: SpinBox
var _fw_font_color: ColorPickerButton
var _fw_shadow: CheckBox
var _fw_pad_h: SpinBox
var _fw_pad_v: SpinBox
var _fw_align: OptionButton
var _fw_pop_scale: CheckBox
var _fw_preview_kind: OptionButton
var _fw_preview_pin: CheckBox


func build(ui: _UIV2, ctx: Dictionary) -> void:
	_ui = ui
	_ctx = ctx
	_build_alerts_page()
	_build_tip_toasts_page()
	_build_paid_notices_page()
	_build_first_words_page()


func _connect_preview(controls: Array, cb: Callable) -> void:
	for c_v in controls:
		var c := c_v as Control
		if c is SpinBox:
			(c as SpinBox).value_changed.connect(cb)
		elif c is OptionButton:
			(c as OptionButton).item_selected.connect(cb)
		elif c is CheckBox:
			(c as CheckBox).toggled.connect(cb)
		elif c is ColorPickerButton:
			(c as ColorPickerButton).color_changed.connect(cb)


func _build_alerts_page() -> void:
	var pid := "alerts"
	var hdr_bar := HBoxContainer.new()
	hdr_bar.add_theme_constant_override("separation", 8)
	var test_btn := Button.new()
	test_btn.text = "Test alert"
	test_btn.pressed.connect(_on_test_alert_preview)
	_alert_preview_pin = CheckBox.new()
	_alert_preview_pin.text = "Pin preview"
	_alert_preview_pin.toggled.connect(_on_alert_preview_pin_toggled)
	hdr_bar.add_child(test_btn)
	hdr_bar.add_child(_alert_preview_pin)

	var shell: Dictionary = _ui.make_page_shell(
		"Command Alerts",
		"Command execution popups (!spawn, !heal, !curse, etc.) in the alert toast zone.",
		hdr_bar,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var tabs := _ui.make_subtabs(body)

	# Sub-tab 1: General & Timing
	var t_gen: VBoxContainer = _ui.add_subtab(tabs, "General & Timing")
	var q_card := _ui.make_card(t_gen, "Queue & Timing")
	_pending_cmd = CheckBox.new()
	_pending_cmd.text = "Show toast immediately when command is queued"
	_aq_max = _ui.spin_i(1, 99)
	_hold = _ui.spin_f(0.0, 30.0, 0.25)
	_fade_in = _ui.spin_f(0.05, 5.0, 0.05)
	_fade_out = _ui.spin_f(0.05, 5.0, 0.05)
	_hold_free = _ui.spin_f(0.0, 10.0, 0.05)
	_fade_in_free = _ui.spin_f(0.05, 5.0, 0.05)
	_fade_out_free = _ui.spin_f(0.05, 5.0, 0.05)
	_ui.add_row(q_card, "Pending command alerts", _pending_cmd, pid, "pending command alert")
	_ui.add_pair_row(q_card, "Queue max", _aq_max, "Hold (sec)", _hold, pid, "alert queue max hold")
	_ui.add_pair_row(q_card, "Fade in (sec)", _fade_in, "Fade out (sec)", _fade_out, pid, "alert fade in out")
	_ui.add_pair_row(q_card, "Free hold (sec)", _hold_free, "Free fade in (sec)", _fade_in_free, pid, "alert free hold fade in")
	_ui.add_row(q_card, "Free fade out (sec)", _fade_out_free, pid, "alert free fade out")

	var which_card := _ui.make_card(t_gen, "Which Alerts")
	_ping_alerts = CheckBox.new()
	_ping_alerts.text = "Show ping_result alerts"
	_fail_alerts = CheckBox.new()
	_fail_alerts.text = "Show failed command alerts"
	_mob_idle_fps = _ui.spin_f(0.25, 24.0, 0.25)
	_ui.add_row(which_card, "Ping alerts", _ping_alerts, pid, "ping result alert")
	_ui.add_row(which_card, "Failed alerts", _fail_alerts, pid, "failed command alert")
	_ui.add_row(which_card, "Mob idle animation (FPS)", _mob_idle_fps, pid, "alert mob idle fps")

	# Sub-tab 2: Placement & Gates
	var t_place: VBoxContainer = _ui.add_subtab(tabs, "Placement & Gates")
	var res: Dictionary = _ui.make_placement_section(
		t_place,
		"alerts",
		pid,
		"alert toast zone",
		func(pane: VBoxContainer) -> void:
			_alert_zone = _ui.make_zone_editor(pane, pid, "alert toast", 32, 4000, 4000, 400),
		func(pane: VBoxContainer) -> void:
			_valert_zone = _ui.make_zone_editor(pane, pid, "vertical alert toast", 32, 4000, 4000, 4000),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_alert_vert_show = res["vert_show"] as CheckBox

	# Sub-tab 3: Chrome & Text
	var t_style: VBoxContainer = _ui.add_subtab(tabs, "Chrome & Text")
	var chrome_card := _ui.make_card(t_style, "Chrome Style")
	_alert_chrome = _ui.make_chrome_editor(chrome_card, pid, "alert")

	var txt_card := _ui.make_card(t_style, "Text & Icons")
	_ata = _ui.opt(PackedStringArray(["left", "center"]))
	_alert_title_fs = _ui.spin_i(6, 72)
	_alert_subtitle_fs = _ui.spin_i(6, 72)
	_alert_pad_h = _ui.spin_i(0, 64)
	_alert_pad_v = _ui.spin_i(0, 64)
	_alert_icon_sz = _ui.spin_i(24, 256)
	_ui.add_row(txt_card, "Title / subtitle align", _ata, pid, "alert text align")
	_ui.add_pair_row(txt_card, "Title font size (px)", _alert_title_fs, "Subtitle font size (px)", _alert_subtitle_fs, pid, "alert title subtitle font size")
	_ui.add_pair_row(txt_card, "Padding H (px)", _alert_pad_h, "Padding V (px)", _alert_pad_v, pid, "alert padding")
	_ui.add_row(txt_card, "Command icon size (px, scroll + mob)", _alert_icon_sz, pid, "alert command icon size")

	var preview_ctrls: Array = [
		_alert_zone["x"], _alert_zone["y"], _alert_zone["w"], _alert_zone["h"], _alert_zone["bm"],
		_ata, _alert_chrome["style"], _alert_chrome["scale"], _alert_chrome["color"],
		_alert_chrome["orientation"], _alert_chrome["opacity"],
		_alert_title_fs, _alert_subtitle_fs, _alert_pad_h, _alert_pad_v, _alert_icon_sz, _mob_idle_fps,
	]
	_connect_preview(preview_ctrls, _on_alert_preview_input_changed)


func _build_tip_toasts_page() -> void:
	var pid := "tip_toasts"
	var hdr_bar := HBoxContainer.new()
	hdr_bar.add_theme_constant_override("separation", 8)
	var tip_test := Button.new()
	tip_test.text = "Test selected tip"
	tip_test.pressed.connect(_on_test_tip_preview)
	_tip_preview_pin = CheckBox.new()
	_tip_preview_pin.text = "Pin preview"
	_tip_preview_pin.toggled.connect(_on_tip_preview_pin_toggled)
	hdr_bar.add_child(tip_test)
	hdr_bar.add_child(_tip_preview_pin)

	var shell: Dictionary = _ui.make_page_shell(
		"Custom Tip Toasts",
		"Rotating viewer reminders in the alert zone (yields to command toasts). Max %d tips." % CompanionConfig.CUSTOM_ALERTS_MAX,
		hdr_bar
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var gen_card := _ui.make_card(
		body,
		"Rotation & Timing",
		"Zone geometry & chrome style are shared with Command Alerts; visibility & Z-layer below are independent."
	)
	_custom_alerts_on = CheckBox.new()
	_custom_alerts_on.text = "Enable rotating custom tip toasts"
	_custom_alerts_interval = _ui.spin_f(5.0, 600.0, 1.0)
	_custom_alerts_hold = _ui.spin_f(0.5, 30.0, 0.25)
	_ui.add_row(gen_card, "Enable tip toasts", _custom_alerts_on, pid, "custom alerts tip toasts enable")
	_ui.add_pair_row(gen_card, "Rotate interval (sec)", _custom_alerts_interval, "Tip hold (sec)", _custom_alerts_hold, pid, "tip toast interval hold")
	_connect_preview([_custom_alerts_hold], _on_tip_preview_input_changed)

	var list_card := _ui.make_card(body, "Tip Library")
	var top_bar := HBoxContainer.new()
	top_bar.add_theme_constant_override("separation", 8)
	_custom_alerts_count_label = Label.new()
	_custom_alerts_count_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var add_tip := Button.new()
	add_tip.text = "+ Add tip"
	add_tip.pressed.connect(_on_add_custom_alert)
	var rem_tip := Button.new()
	rem_tip.text = "Remove tip"
	rem_tip.pressed.connect(_on_remove_custom_alert)
	top_bar.add_child(_custom_alerts_count_label)
	top_bar.add_child(add_tip)
	top_bar.add_child(rem_tip)
	list_card.add_child(top_bar)

	_custom_alerts_pick = OptionButton.new()
	_custom_alerts_pick.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_custom_alerts_pick.item_selected.connect(_on_custom_alert_picked)
	_ui.add_row(list_card, "Edit tip", _custom_alerts_pick, pid, "tip select", false)

	_custom_alerts_editor_host = VBoxContainer.new()
	_custom_alerts_editor_host.add_theme_constant_override("separation", 8)
	_custom_alerts_editor_host.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	list_card.add_child(_custom_alerts_editor_host)

	var res: Dictionary = _ui.make_placement_section(
		body,
		"tip_toasts",
		pid,
		"tip toasts",
		Callable(),
		Callable(),
		_ctx["gate_registry"],
		_ctx["z_registry"],
		"Layer & Scene Gates"
	)
	_tip_vert_show = res["vert_show"] as CheckBox


func _build_paid_notices_page() -> void:
	var pid := "paid_notices"
	var hdr_bar := HBoxContainer.new()
	hdr_bar.add_theme_constant_override("separation", 8)
	_paid_preview_kind = _ui.opt(PackedStringArray(["Super Chat", "Gifted membership", "Subscription", "Highlight"]))
	_paid_preview_kind.item_selected.connect(_on_paid_preview_input_changed)
	var paid_test := Button.new()
	paid_test.text = "Test"
	paid_test.pressed.connect(_on_test_paid_preview)
	_paid_preview_pin = CheckBox.new()
	_paid_preview_pin.text = "Pin preview"
	_paid_preview_pin.toggled.connect(_on_paid_preview_pin_toggled)
	hdr_bar.add_child(_paid_preview_kind)
	hdr_bar.add_child(paid_test)
	hdr_bar.add_child(_paid_preview_pin)

	var shell: Dictionary = _ui.make_page_shell(
		"Paid Notices",
		"Super Chat, gifted memberships, subscriptions, and highlight notices. Even font sizes (16/24/32) look sharpest.",
		hdr_bar,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var tabs := _ui.make_subtabs(body)

	# Sub-tab 1: General & Events
	var t_gen: VBoxContainer = _ui.add_subtab(tabs, "General & Events")
	var tim_card := _ui.make_card(t_gen, "Queue & Timing")
	_paid_on = CheckBox.new()
	_paid_on.text = "Enable paid / highlight notices"
	_paid_qmax = _ui.spin_i(1, 32)
	_paid_ttl = _ui.spin_f(0.5, 60.0, 0.25)
	_paid_fade_in = _ui.spin_f(0.05, 5.0, 0.05)
	_paid_fade_out = _ui.spin_f(0.05, 5.0, 0.05)
	_ui.add_row(tim_card, "Enable paid notices", _paid_on, pid, "paid notice enable")
	_ui.add_pair_row(tim_card, "Queue max", _paid_qmax, "Default hold (sec)", _paid_ttl, pid, "paid notice queue hold ttl")
	_ui.add_pair_row(tim_card, "Fade in (sec)", _paid_fade_in, "Fade out (sec)", _paid_fade_out, pid, "paid notice fade in out")

	var ev_card := _ui.make_card(t_gen, "Event Types")
	_paid_superchat = CheckBox.new()
	_paid_superchat.text = "YouTube Super Chat"
	_paid_gifted = CheckBox.new()
	_paid_gifted.text = "YouTube gifted membership / Twitch gift subs"
	_paid_sub = CheckBox.new()
	_paid_sub.text = "Twitch sub / YouTube new member"
	_paid_highlight = CheckBox.new()
	_paid_highlight.text = "Twitch Highlight My Message"
	_ui.add_row(ev_card, "Super Chat", _paid_superchat, pid, "paid superchat youtube")
	_ui.add_row(ev_card, "Gifted", _paid_gifted, pid, "paid gifted membership gift subs")
	_ui.add_row(ev_card, "Subscription", _paid_sub, pid, "paid sub member")
	_ui.add_row(ev_card, "Highlight", _paid_highlight, pid, "paid highlight twitch")

	# Sub-tab 2: Placement & Gates
	var t_place: VBoxContainer = _ui.add_subtab(tabs, "Placement & Gates")
	var res: Dictionary = _ui.make_placement_section(
		t_place,
		"paid_notices",
		pid,
		"paid notice",
		func(pane: VBoxContainer) -> void:
			_paid_zone = _ui.make_zone_editor(pane, pid, "paid notice", 64, 1920, 1080, 400),
		func(pane: VBoxContainer) -> void:
			_vpaid_zone = _ui.make_zone_editor(pane, pid, "vertical paid notice", 32, 4000, 4000, 4000),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_paid_vert_show = res["vert_show"] as CheckBox

	# Sub-tab 3: Chrome & Typography
	var t_style: VBoxContainer = _ui.add_subtab(tabs, "Chrome & Typography")
	var ch_card := _ui.make_card(t_style, "Chrome Style")
	_paid_chrome = _ui.make_chrome_editor(ch_card, pid, "paid notice")

	var ty_card := _ui.make_card(t_style, "Typography & Layout")
	_paid_kind_fs = _ui.spin_i(8, 96)
	_paid_title_fs = _ui.spin_i(8, 96)
	_paid_body_fs = _ui.spin_i(8, 96)
	_paid_kind_color = _ui.color_picker()
	_paid_title_color = _ui.color_picker()
	_paid_body_color = _ui.color_picker()
	_paid_shadow = CheckBox.new()
	_paid_shadow.text = "Text shadow"
	_paid_pad_h = _ui.spin_i(0, 64)
	_paid_pad_v = _ui.spin_i(0, 64)
	_paid_sep = _ui.spin_i(0, 48)
	_paid_align = _ui.opt(PackedStringArray(["Left", "Center"]))
	_paid_pop_scale = CheckBox.new()
	_paid_pop_scale.text = "Pop-in scale animation (off = crisp pixel text)"

	_ui.add_pair_row(ty_card, "Banner size (px)", _paid_kind_fs, "Banner color", _paid_kind_color, pid, "paid banner font")
	_ui.add_pair_row(ty_card, "Title size (px)", _paid_title_fs, "Title color", _paid_title_color, pid, "paid title font")
	_ui.add_pair_row(ty_card, "Body size (px)", _paid_body_fs, "Body color", _paid_body_color, pid, "paid body font")
	_ui.add_pair_row(ty_card, "Padding H (px)", _paid_pad_h, "Padding V (px)", _paid_pad_v, pid, "paid padding")
	_ui.add_pair_row(ty_card, "Line sep (px)", _paid_sep, "Text align", _paid_align, pid, "paid separation align")
	_ui.add_pair_row(ty_card, "Shadow", _paid_shadow, "Pop-in scale", _paid_pop_scale, pid, "paid shadow pop scale")

	_connect_preview(
		[
			_paid_zone["x"], _paid_zone["y"], _paid_zone["w"], _paid_zone["h"], _paid_zone["bm"],
			_paid_chrome["style"], _paid_chrome["scale"], _paid_chrome["color"],
			_paid_chrome["orientation"], _paid_chrome["opacity"],
			_paid_kind_fs, _paid_title_fs, _paid_body_fs,
			_paid_kind_color, _paid_title_color, _paid_body_color,
			_paid_shadow, _paid_pad_h, _paid_pad_v, _paid_sep, _paid_align,
		],
		_on_paid_preview_input_changed
	)


func _build_first_words_page() -> void:
	var pid := "first_words"
	var hdr_bar := HBoxContainer.new()
	hdr_bar.add_theme_constant_override("separation", 8)
	_fw_preview_kind = _ui.opt(PackedStringArray(["First Words", "Follow", "Subscription", "YouTube subscriber"]))
	_fw_preview_kind.item_selected.connect(_on_first_words_preview_input_changed)
	var fw_test := Button.new()
	fw_test.text = "Test"
	fw_test.pressed.connect(_on_test_first_words_preview)
	_fw_preview_pin = CheckBox.new()
	_fw_preview_pin.text = "Pin preview"
	_fw_preview_pin.toggled.connect(_on_first_words_preview_pin_toggled)
	hdr_bar.add_child(_fw_preview_kind)
	hdr_bar.add_child(fw_test)
	hdr_bar.add_child(_fw_preview_pin)

	var shell: Dictionary = _ui.make_page_shell(
		"Welcome Toasts",
		"Shared toast for First Words, Twitch follows/paid subs, and free YouTube subscribers.",
		hdr_bar,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var tabs := _ui.make_subtabs(body)

	# Sub-tab 1: General & Timing
	var t_gen: VBoxContainer = _ui.add_subtab(tabs, "General & Timing")
	var tim_card := _ui.make_card(t_gen, "Queue & Timing")
	_fw_on = CheckBox.new()
	_fw_on.text = "Enable welcome toasts"
	_fw_qmax = _ui.spin_i(1, 32)
	_fw_ttl = _ui.spin_f(0.5, 60.0, 0.25)
	_fw_fade_in = _ui.spin_f(0.05, 5.0, 0.05)
	_fw_fade_out = _ui.spin_f(0.05, 5.0, 0.05)
	_ui.add_row(tim_card, "Enable welcome toasts", _fw_on, pid, "first words welcome toast enable")
	_ui.add_pair_row(tim_card, "Queue max", _fw_qmax, "Default hold (sec)", _fw_ttl, pid, "first words queue hold ttl")
	_ui.add_pair_row(tim_card, "Fade in (sec)", _fw_fade_in, "Fade out (sec)", _fw_fade_out, pid, "first words fade in out")

	# Sub-tab 2: Placement & Gates
	var t_place: VBoxContainer = _ui.add_subtab(tabs, "Placement & Gates")
	var res: Dictionary = _ui.make_placement_section(
		t_place,
		"first_words",
		pid,
		"first words welcome",
		func(pane: VBoxContainer) -> void:
			_fw_zone = _ui.make_zone_editor(pane, pid, "first words", 64, 1920, 1080, 400),
		func(pane: VBoxContainer) -> void:
			_vfw_zone = _ui.make_zone_editor(pane, pid, "vertical first words", 32, 4000, 4000, 4000),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_fw_vert_show = res["vert_show"] as CheckBox

	# Sub-tab 3: Chrome & Typography
	var t_style: VBoxContainer = _ui.add_subtab(tabs, "Chrome & Typography")
	var ch_card := _ui.make_card(t_style, "Chrome Style")
	_fw_chrome = _ui.make_chrome_editor(ch_card, pid, "first words welcome")

	var ty_card := _ui.make_card(t_style, "Typography & Layout")
	_fw_font_size = _ui.spin_i(8, 96)
	_fw_font_color = _ui.color_picker()
	_fw_shadow = CheckBox.new()
	_fw_shadow.text = "Text shadow"
	_fw_pad_h = _ui.spin_i(0, 64)
	_fw_pad_v = _ui.spin_i(0, 64)
	_fw_align = _ui.opt(PackedStringArray(["Left", "Center"]))
	_fw_pop_scale = CheckBox.new()
	_fw_pop_scale.text = "Pop-in scale animation"

	_ui.add_pair_row(ty_card, "Font size (px)", _fw_font_size, "Font color", _fw_font_color, pid, "first words font color")
	_ui.add_pair_row(ty_card, "Padding H (px)", _fw_pad_h, "Padding V (px)", _fw_pad_v, pid, "first words padding")
	_ui.add_pair_row(ty_card, "Text align", _fw_align, "Shadow", _fw_shadow, pid, "first words align shadow")
	_ui.add_row(ty_card, "Animation", _fw_pop_scale, pid, "first words pop scale")

	_connect_preview(
		[
			_fw_zone["x"], _fw_zone["y"], _fw_zone["w"], _fw_zone["h"], _fw_zone["bm"],
			_fw_chrome["style"], _fw_chrome["scale"], _fw_chrome["color"],
			_fw_chrome["orientation"], _fw_chrome["opacity"],
			_fw_font_size, _fw_font_color, _fw_shadow, _fw_pad_h, _fw_pad_v, _fw_align,
		],
		_on_first_words_preview_input_changed
	)


func sync_from_config() -> void:
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()

	# Alerts
	_pending_cmd.button_pressed = CompanionConfig.show_pending_command_alerts
	_aq_max.value = CompanionConfig.alert_queue_max
	_hold.value = CompanionConfig.alert_hold_sec
	_fade_in.value = CompanionConfig.alert_fade_in_sec
	_fade_out.value = CompanionConfig.alert_fade_out_sec
	_hold_free.value = CompanionConfig.alert_hold_sec_when_free
	_fade_in_free.value = CompanionConfig.alert_fade_in_sec_when_free
	_fade_out_free.value = CompanionConfig.alert_fade_out_sec_when_free
	_ping_alerts.button_pressed = CompanionConfig.show_ping_alerts
	_fail_alerts.button_pressed = CompanionConfig.show_failed_command_alerts
	_mob_idle_fps.value = CompanionConfig.alert_mob_idle_anim_fps
	_ui.sync_zone(
		_alert_zone,
		CompanionConfig.alert_zone_x_px,
		CompanionConfig.alert_zone_y_px,
		CompanionConfig.alert_zone_width_px,
		CompanionConfig.alert_zone_height_px,
		CompanionConfig.alert_zone_bottom_margin_px
	)
	_ui.sync_zone(
		_valert_zone,
		L.alert_zone_x_px,
		L.alert_zone_y_px,
		L.alert_zone_width_px,
		L.alert_zone_height_px,
		L.alert_zone_bottom_margin_px
	)
	_alert_vert_show.button_pressed = L.show_alerts
	_ui.sync_chrome(
		_alert_chrome,
		CompanionConfig.alert_chrome_style,
		CompanionConfig.alert_chrome_scale,
		CompanionConfig.alert_chrome_color,
		CompanionConfig.alert_chrome_orientation,
		CompanionConfig.alert_chrome_opacity
	)
	_UIV2.select_option_text(_ata, CompanionConfig.alert_text_align.to_lower())
	_alert_title_fs.value = CompanionConfig.alert_title_font_size_px
	_alert_subtitle_fs.value = CompanionConfig.alert_subtitle_font_size_px
	_alert_pad_h.value = CompanionConfig.alert_padding_h_px
	_alert_pad_v.value = CompanionConfig.alert_padding_v_px
	_alert_icon_sz.value = CompanionConfig.alert_command_icon_size_px
	_alert_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_alerts)

	# Custom Tip Toasts
	_custom_alerts_on.button_pressed = CompanionConfig.custom_alerts_enabled
	_custom_alerts_interval.value = CompanionConfig.custom_alerts_interval_sec
	_custom_alerts_hold.value = CompanionConfig.custom_alerts_hold_sec
	_custom_alerts_draft = CompanionConfig.duplicate_custom_alerts()
	_custom_alerts_selected_index = 0
	_rebuild_custom_alerts_editor()
	_tip_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_tip_toasts)
	_tip_vert_show.button_pressed = L.show_tip_toasts

	# Paid Notices
	_paid_on.button_pressed = CompanionConfig.paid_notice_enabled
	_paid_qmax.value = CompanionConfig.paid_notice_queue_max
	_paid_ttl.value = CompanionConfig.paid_notice_default_ttl_sec
	_paid_fade_in.value = CompanionConfig.paid_notice_fade_in_sec
	_paid_fade_out.value = CompanionConfig.paid_notice_fade_out_sec
	_paid_superchat.button_pressed = CompanionConfig.paid_notice_enable_superchat
	_paid_gifted.button_pressed = CompanionConfig.paid_notice_enable_gifted_membership
	_paid_sub.button_pressed = CompanionConfig.paid_notice_enable_sub
	_paid_highlight.button_pressed = CompanionConfig.paid_notice_enable_highlight
	_ui.sync_zone(
		_paid_zone,
		CompanionConfig.paid_notice_zone_x_px,
		CompanionConfig.paid_notice_zone_y_px,
		CompanionConfig.paid_notice_zone_width_px,
		CompanionConfig.paid_notice_zone_height_px,
		CompanionConfig.paid_notice_zone_bottom_margin_px
	)
	_ui.sync_zone(
		_vpaid_zone,
		L.paid_notice_zone_x_px,
		L.paid_notice_zone_y_px,
		L.paid_notice_zone_width_px,
		L.paid_notice_zone_height_px,
		L.paid_notice_zone_bottom_margin_px
	)
	_paid_vert_show.button_pressed = L.show_paid_notices
	_ui.sync_chrome(
		_paid_chrome,
		CompanionConfig.paid_notice_chrome_style,
		CompanionConfig.paid_notice_chrome_scale,
		CompanionConfig.paid_notice_chrome_color,
		CompanionConfig.paid_notice_chrome_orientation,
		CompanionConfig.paid_notice_chrome_opacity
	)
	_paid_kind_fs.value = CompanionConfig.paid_notice_kind_font_size_px
	_paid_title_fs.value = CompanionConfig.paid_notice_title_font_size_px
	_paid_body_fs.value = CompanionConfig.paid_notice_body_font_size_px
	_paid_kind_color.color = CompanionConfig.paid_notice_kind_font_color
	_paid_title_color.color = CompanionConfig.paid_notice_title_font_color
	_paid_body_color.color = CompanionConfig.paid_notice_body_font_color
	_paid_shadow.button_pressed = CompanionConfig.paid_notice_text_shadow
	_paid_pad_h.value = CompanionConfig.paid_notice_padding_h_px
	_paid_pad_v.value = CompanionConfig.paid_notice_padding_v_px
	_paid_sep.value = CompanionConfig.paid_notice_line_separation_px
	_paid_align.select(1 if CompanionConfig.paid_notice_text_align == "center" else 0)
	_paid_pop_scale.button_pressed = CompanionConfig.paid_notice_pop_scale
	_paid_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_paid_notices)

	# First Words
	_fw_on.button_pressed = CompanionConfig.first_words_enabled
	_fw_qmax.value = CompanionConfig.first_words_queue_max
	_fw_ttl.value = CompanionConfig.first_words_default_ttl_sec
	_fw_fade_in.value = CompanionConfig.first_words_fade_in_sec
	_fw_fade_out.value = CompanionConfig.first_words_fade_out_sec
	_ui.sync_zone(
		_fw_zone,
		CompanionConfig.first_words_zone_x_px,
		CompanionConfig.first_words_zone_y_px,
		CompanionConfig.first_words_zone_width_px,
		CompanionConfig.first_words_zone_height_px,
		CompanionConfig.first_words_zone_bottom_margin_px
	)
	_ui.sync_zone(
		_vfw_zone,
		L.first_words_zone_x_px,
		L.first_words_zone_y_px,
		L.first_words_zone_width_px,
		L.first_words_zone_height_px,
		L.first_words_zone_bottom_margin_px
	)
	_fw_vert_show.button_pressed = L.show_first_words
	_ui.sync_chrome(
		_fw_chrome,
		CompanionConfig.first_words_chrome_style,
		CompanionConfig.first_words_chrome_scale,
		CompanionConfig.first_words_chrome_color,
		CompanionConfig.first_words_chrome_orientation,
		CompanionConfig.first_words_chrome_opacity
	)
	_fw_font_size.value = CompanionConfig.first_words_font_size_px
	_fw_font_color.color = CompanionConfig.first_words_font_color
	_fw_shadow.button_pressed = CompanionConfig.first_words_text_shadow
	_fw_pad_h.value = CompanionConfig.first_words_padding_h_px
	_fw_pad_v.value = CompanionConfig.first_words_padding_v_px
	_fw_align.select(1 if CompanionConfig.first_words_text_align == "center" else 0)
	_fw_pop_scale.button_pressed = CompanionConfig.first_words_pop_scale
	_fw_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_first_words)


func apply_to_config() -> void:
	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	var L: UiLayoutData = CompanionConfig.vertical_layout

	# Alerts
	CompanionConfig.show_pending_command_alerts = _pending_cmd.button_pressed
	CompanionConfig.alert_queue_max = int(_aq_max.value)
	CompanionConfig.alert_hold_sec = float(_hold.value)
	CompanionConfig.alert_fade_in_sec = float(_fade_in.value)
	CompanionConfig.alert_fade_out_sec = float(_fade_out.value)
	CompanionConfig.alert_hold_sec_when_free = float(_hold_free.value)
	CompanionConfig.alert_fade_in_sec_when_free = float(_fade_in_free.value)
	CompanionConfig.alert_fade_out_sec_when_free = float(_fade_out_free.value)
	CompanionConfig.show_ping_alerts = _ping_alerts.button_pressed
	CompanionConfig.show_failed_command_alerts = _fail_alerts.button_pressed
	CompanionConfig.alert_mob_idle_anim_fps = float(_mob_idle_fps.value)
	CompanionConfig.alert_zone_x_px = int((_alert_zone["x"] as SpinBox).value)
	CompanionConfig.alert_zone_y_px = int((_alert_zone["y"] as SpinBox).value)
	CompanionConfig.alert_zone_width_px = int((_alert_zone["w"] as SpinBox).value)
	CompanionConfig.alert_zone_height_px = int((_alert_zone["h"] as SpinBox).value)
	CompanionConfig.alert_zone_bottom_margin_px = int((_alert_zone["bm"] as SpinBox).value)
	L.alert_zone_x_px = int((_valert_zone["x"] as SpinBox).value)
	L.alert_zone_y_px = int((_valert_zone["y"] as SpinBox).value)
	L.alert_zone_width_px = int((_valert_zone["w"] as SpinBox).value)
	L.alert_zone_height_px = int((_valert_zone["h"] as SpinBox).value)
	L.alert_zone_bottom_margin_px = int((_valert_zone["bm"] as SpinBox).value)
	L.show_alerts = _alert_vert_show.button_pressed
	var ac: Dictionary = _ui.read_chrome(_alert_chrome)
	CompanionConfig.alert_chrome_style = ac["style"]
	CompanionConfig.alert_chrome_scale = ac["scale"]
	CompanionConfig.alert_chrome_color = ac["color"]
	CompanionConfig.alert_chrome_orientation = ac["orientation"]
	CompanionConfig.alert_chrome_opacity = ac["opacity"]
	CompanionConfig.alert_text_align = _ata.get_item_text(_ata.selected).strip_edges()
	CompanionConfig.alert_title_font_size_px = int(_alert_title_fs.value)
	CompanionConfig.alert_subtitle_font_size_px = int(_alert_subtitle_fs.value)
	CompanionConfig.alert_padding_h_px = clampi(int(_alert_pad_h.value), 0, 64)
	CompanionConfig.alert_padding_v_px = clampi(int(_alert_pad_v.value), 0, 64)
	CompanionConfig.alert_command_icon_size_px = int(_alert_icon_sz.value)

	# Custom Tip Toasts
	_flush_custom_alerts_editor_into_draft()
	CompanionConfig.custom_alerts_enabled = _custom_alerts_on.button_pressed
	CompanionConfig.custom_alerts_interval_sec = maxf(5.0, float(_custom_alerts_interval.value))
	CompanionConfig.custom_alerts_hold_sec = maxf(0.5, float(_custom_alerts_hold.value))
	CompanionConfig.custom_alerts = _serialize_custom_alerts_draft()
	L.show_tip_toasts = _tip_vert_show.button_pressed

	# Paid Notices
	CompanionConfig.paid_notice_enabled = _paid_on.button_pressed
	CompanionConfig.paid_notice_queue_max = clampi(int(_paid_qmax.value), 1, 32)
	CompanionConfig.paid_notice_default_ttl_sec = maxf(0.5, float(_paid_ttl.value))
	CompanionConfig.paid_notice_fade_in_sec = maxf(0.05, float(_paid_fade_in.value))
	CompanionConfig.paid_notice_fade_out_sec = maxf(0.05, float(_paid_fade_out.value))
	CompanionConfig.paid_notice_enable_superchat = _paid_superchat.button_pressed
	CompanionConfig.paid_notice_enable_gifted_membership = _paid_gifted.button_pressed
	CompanionConfig.paid_notice_enable_sub = _paid_sub.button_pressed
	CompanionConfig.paid_notice_enable_highlight = _paid_highlight.button_pressed
	CompanionConfig.paid_notice_zone_x_px = int((_paid_zone["x"] as SpinBox).value)
	CompanionConfig.paid_notice_zone_y_px = int((_paid_zone["y"] as SpinBox).value)
	CompanionConfig.paid_notice_zone_width_px = clampi(int((_paid_zone["w"] as SpinBox).value), 64, 1920)
	CompanionConfig.paid_notice_zone_height_px = clampi(int((_paid_zone["h"] as SpinBox).value), 0, 1080)
	CompanionConfig.paid_notice_zone_bottom_margin_px = int((_paid_zone["bm"] as SpinBox).value)
	L.paid_notice_zone_x_px = int((_vpaid_zone["x"] as SpinBox).value)
	L.paid_notice_zone_y_px = int((_vpaid_zone["y"] as SpinBox).value)
	L.paid_notice_zone_width_px = int((_vpaid_zone["w"] as SpinBox).value)
	L.paid_notice_zone_height_px = int((_vpaid_zone["h"] as SpinBox).value)
	L.paid_notice_zone_bottom_margin_px = int((_vpaid_zone["bm"] as SpinBox).value)
	L.show_paid_notices = _paid_vert_show.button_pressed
	var pc: Dictionary = _ui.read_chrome(_paid_chrome)
	CompanionConfig.paid_notice_chrome_style = pc["style"]
	CompanionConfig.paid_notice_chrome_scale = pc["scale"]
	CompanionConfig.paid_notice_chrome_color = pc["color"]
	CompanionConfig.paid_notice_chrome_orientation = pc["orientation"]
	CompanionConfig.paid_notice_chrome_opacity = pc["opacity"]
	CompanionConfig.paid_notice_kind_font_size_px = clampi(int(_paid_kind_fs.value), 8, 96)
	CompanionConfig.paid_notice_title_font_size_px = clampi(int(_paid_title_fs.value), 8, 96)
	CompanionConfig.paid_notice_body_font_size_px = clampi(int(_paid_body_fs.value), 8, 96)
	CompanionConfig.paid_notice_kind_font_color = _paid_kind_color.color
	CompanionConfig.paid_notice_title_font_color = _paid_title_color.color
	CompanionConfig.paid_notice_body_font_color = _paid_body_color.color
	CompanionConfig.paid_notice_text_shadow = _paid_shadow.button_pressed
	CompanionConfig.paid_notice_padding_h_px = clampi(int(_paid_pad_h.value), 0, 64)
	CompanionConfig.paid_notice_padding_v_px = clampi(int(_paid_pad_v.value), 0, 64)
	CompanionConfig.paid_notice_line_separation_px = clampi(int(_paid_sep.value), 0, 48)
	CompanionConfig.paid_notice_text_align = ("center" if _paid_align.selected == 1 else "left")
	CompanionConfig.paid_notice_pop_scale = _paid_pop_scale.button_pressed

	# First Words
	CompanionConfig.first_words_enabled = _fw_on.button_pressed
	CompanionConfig.first_words_queue_max = clampi(int(_fw_qmax.value), 1, 32)
	CompanionConfig.first_words_default_ttl_sec = maxf(0.5, float(_fw_ttl.value))
	CompanionConfig.first_words_fade_in_sec = maxf(0.05, float(_fw_fade_in.value))
	CompanionConfig.first_words_fade_out_sec = maxf(0.05, float(_fw_fade_out.value))
	CompanionConfig.first_words_zone_x_px = int((_fw_zone["x"] as SpinBox).value)
	CompanionConfig.first_words_zone_y_px = int((_fw_zone["y"] as SpinBox).value)
	CompanionConfig.first_words_zone_width_px = clampi(int((_fw_zone["w"] as SpinBox).value), 64, 1920)
	CompanionConfig.first_words_zone_height_px = clampi(int((_fw_zone["h"] as SpinBox).value), 0, 1080)
	CompanionConfig.first_words_zone_bottom_margin_px = int((_fw_zone["bm"] as SpinBox).value)
	L.first_words_zone_x_px = int((_vfw_zone["x"] as SpinBox).value)
	L.first_words_zone_y_px = int((_vfw_zone["y"] as SpinBox).value)
	L.first_words_zone_width_px = int((_vfw_zone["w"] as SpinBox).value)
	L.first_words_zone_height_px = int((_vfw_zone["h"] as SpinBox).value)
	L.first_words_zone_bottom_margin_px = int((_vfw_zone["bm"] as SpinBox).value)
	L.show_first_words = _fw_vert_show.button_pressed
	var fc: Dictionary = _ui.read_chrome(_fw_chrome)
	CompanionConfig.first_words_chrome_style = fc["style"]
	CompanionConfig.first_words_chrome_scale = fc["scale"]
	CompanionConfig.first_words_chrome_color = fc["color"]
	CompanionConfig.first_words_chrome_orientation = fc["orientation"]
	CompanionConfig.first_words_chrome_opacity = fc["opacity"]
	CompanionConfig.first_words_font_size_px = clampi(int(_fw_font_size.value), 8, 96)
	CompanionConfig.first_words_font_color = _fw_font_color.color
	CompanionConfig.first_words_text_shadow = _fw_shadow.button_pressed
	CompanionConfig.first_words_padding_h_px = clampi(int(_fw_pad_h.value), 0, 64)
	CompanionConfig.first_words_padding_v_px = clampi(int(_fw_pad_v.value), 0, 64)
	CompanionConfig.first_words_text_align = ("center" if _fw_align.selected == 1 else "left")
	CompanionConfig.first_words_pop_scale = _fw_pop_scale.button_pressed


# --- Custom Tips Editor ---

func _on_add_custom_alert() -> void:
	if _custom_alerts_draft.size() >= CompanionConfig.CUSTOM_ALERTS_MAX:
		return
	_flush_custom_alerts_editor_into_draft()
	_custom_alerts_draft.append(CompanionConfig.default_custom_alert(_custom_alerts_draft.size() + 1))
	_custom_alerts_selected_index = _custom_alerts_draft.size() - 1
	_rebuild_custom_alerts_editor()
	_ui._notify_dirty()


func _on_remove_custom_alert() -> void:
	if _custom_alerts_draft.is_empty():
		return
	_flush_custom_alerts_editor_into_draft()
	_custom_alerts_draft.remove_at(_custom_alerts_selected_index)
	_custom_alerts_selected_index = clampi(
		_custom_alerts_selected_index, 0, maxi(_custom_alerts_draft.size() - 1, 0)
	)
	_rebuild_custom_alerts_editor()
	_ui._notify_dirty()


func _on_custom_alert_picked(index: int) -> void:
	if index == _custom_alerts_selected_index:
		return
	_flush_custom_alerts_editor_into_draft()
	_custom_alerts_selected_index = index
	_rebuild_custom_alerts_editor()
	_on_tip_preview_input_changed(index)


func _flush_custom_alerts_editor_into_draft() -> void:
	if _custom_alerts_editor.is_empty():
		return
	var idx := int(_custom_alerts_editor.get("draft_index", _custom_alerts_selected_index))
	if idx < 0 or idx >= _custom_alerts_draft.size():
		return
	var title_le: LineEdit = _custom_alerts_editor.get("title") as LineEdit
	var sub_le: LineEdit = _custom_alerts_editor.get("subtitle") as LineEdit
	var en_cb: CheckBox = _custom_alerts_editor.get("enabled") as CheckBox
	_custom_alerts_draft[idx] = CompanionConfig.normalize_custom_alert(
		{
			"title": title_le.text if title_le else "",
			"subtitle": sub_le.text if sub_le else "",
			"enabled": en_cb.button_pressed if en_cb else true,
		},
		idx + 1
	)


func _serialize_custom_alerts_draft() -> Array:
	_flush_custom_alerts_editor_into_draft()
	var out: Array = []
	var n := mini(_custom_alerts_draft.size(), CompanionConfig.CUSTOM_ALERTS_MAX)
	for i in range(n):
		out.append(CompanionConfig.normalize_custom_alert(_custom_alerts_draft[i], i + 1))
	return out


func _rebuild_custom_alerts_editor() -> void:
	if _custom_alerts_count_label:
		_custom_alerts_count_label.text = "Tips: %d / %d" % [
			_custom_alerts_draft.size(), CompanionConfig.CUSTOM_ALERTS_MAX
		]
	if _custom_alerts_pick:
		_custom_alerts_pick.clear()
		for i in range(_custom_alerts_draft.size()):
			var draft_tip := CompanionConfig.normalize_custom_alert(_custom_alerts_draft[i], i + 1)
			var label := str(draft_tip.get("title", "Tip %d" % (i + 1)))
			if not bool(draft_tip.get("enabled", true)):
				label += " (off)"
			_custom_alerts_pick.add_item(label, i)
		if _custom_alerts_draft.is_empty():
			_custom_alerts_selected_index = 0
		else:
			_custom_alerts_selected_index = clampi(
				_custom_alerts_selected_index, 0, _custom_alerts_draft.size() - 1
			)
			_custom_alerts_pick.select(_custom_alerts_selected_index)
	if _custom_alerts_editor_host == null:
		return
	for child in _custom_alerts_editor_host.get_children():
		child.queue_free()
	_custom_alerts_editor.clear()
	if _custom_alerts_draft.is_empty():
		_ui.make_note(_custom_alerts_editor_host, "No tips yet. Click + Add tip.")
		return
	var tip := CompanionConfig.normalize_custom_alert(
		_custom_alerts_draft[_custom_alerts_selected_index], _custom_alerts_selected_index + 1
	)
	var enabled_cb := CheckBox.new()
	enabled_cb.text = "Enabled"
	enabled_cb.button_pressed = bool(tip.get("enabled", true))
	_ui.add_row(_custom_alerts_editor_host, "Status", enabled_cb, "tip_toasts", "tip enabled")
	var title_le := _ui.line("Title (e.g. remember to !fard)")
	title_le.text = str(tip.get("title", ""))
	title_le.text_changed.connect(_on_tip_preview_input_changed)
	_ui.add_row(_custom_alerts_editor_host, "Title", title_le, "tip_toasts", "tip title")
	var sub_le := _ui.line("Subtitle (optional)")
	sub_le.text = str(tip.get("subtitle", ""))
	sub_le.text_changed.connect(_on_tip_preview_input_changed)
	_ui.add_row(_custom_alerts_editor_host, "Subtitle", sub_le, "tip_toasts", "tip subtitle")
	_custom_alerts_editor = {
		"draft_index": _custom_alerts_selected_index,
		"enabled": enabled_cb,
		"title": title_le,
		"subtitle": sub_le,
	}


# --- Preview Helpers ---

func _toast_overlay_nodes(relative_path: String) -> Array[Node]:
	var out: Array[Node] = []
	var host_win: Window = _ctx["host_window"] as Window
	if host_win == null:
		return out
	var main := host_win.get_parent()
	if main == null:
		return out
	for path in [
		"HorizontalPane/SubViewport/StreamCanvas/%s" % relative_path,
		"VerticalCompanionWindow/SubViewport/StreamCanvas/%s" % relative_path,
	]:
		var overlay := main.get_node_or_null(path)
		if overlay:
			out.append(overlay)
	return out


func _set_toast_preview(
	key: String, relative_path: String, sample: Dictionary, pinned: bool
) -> void:
	CompanionConfig.set_preview_pin(key, pinned)
	for overlay in _toast_overlay_nodes(relative_path):
		if pinned:
			overlay.call("show_preview", sample, true)
		else:
			overlay.call("clear_preview")


func _play_toast_preview_once(
	key: String,
	relative_path: String,
	sample: Dictionary,
	pin_checkbox: CheckBox,
	visible_sec: float
) -> void:
	if pin_checkbox.button_pressed:
		_set_toast_preview(key, relative_path, sample, true)
		return
	var host_win: Window = _ctx["host_window"] as Window
	if host_win == null:
		return
	var token := int(_preview_test_tokens.get(key, 0)) + 1
	_preview_test_tokens[key] = token
	CompanionConfig.set_preview_pin(key, true)
	for overlay in _toast_overlay_nodes(relative_path):
		overlay.call("show_preview", sample, false)
	await host_win.get_tree().create_timer(maxf(0.5, visible_sec)).timeout
	if int(_preview_test_tokens.get(key, 0)) == token and not pin_checkbox.button_pressed:
		CompanionConfig.set_preview_pin(key, false)


func _apply_alert_preview_values() -> void:
	CompanionConfig.alert_hold_sec = float(_hold.value)
	CompanionConfig.alert_fade_in_sec = float(_fade_in.value)
	CompanionConfig.alert_fade_out_sec = float(_fade_out.value)
	CompanionConfig.custom_alerts_hold_sec = maxf(0.5, float(_custom_alerts_hold.value))
	CompanionConfig.alert_zone_x_px = int((_alert_zone["x"] as SpinBox).value)
	CompanionConfig.alert_zone_y_px = int((_alert_zone["y"] as SpinBox).value)
	CompanionConfig.alert_zone_width_px = int((_alert_zone["w"] as SpinBox).value)
	CompanionConfig.alert_zone_height_px = int((_alert_zone["h"] as SpinBox).value)
	CompanionConfig.alert_zone_bottom_margin_px = int((_alert_zone["bm"] as SpinBox).value)
	CompanionConfig.alert_text_align = _ata.get_item_text(_ata.selected).strip_edges()
	var ac: Dictionary = _ui.read_chrome(_alert_chrome)
	CompanionConfig.alert_chrome_style = ac["style"]
	CompanionConfig.alert_chrome_scale = ac["scale"]
	CompanionConfig.alert_chrome_color = ac["color"]
	CompanionConfig.alert_chrome_orientation = ac["orientation"]
	CompanionConfig.alert_chrome_opacity = ac["opacity"]
	CompanionConfig.alert_title_font_size_px = int(_alert_title_fs.value)
	CompanionConfig.alert_subtitle_font_size_px = int(_alert_subtitle_fs.value)
	CompanionConfig.alert_padding_h_px = clampi(int(_alert_pad_h.value), 0, 64)
	CompanionConfig.alert_padding_v_px = clampi(int(_alert_pad_v.value), 0, 64)
	CompanionConfig.alert_command_icon_size_px = int(_alert_icon_sz.value)
	CompanionConfig.alert_mob_idle_anim_fps = float(_mob_idle_fps.value)


func _apply_paid_preview_values() -> void:
	CompanionConfig.paid_notice_default_ttl_sec = maxf(0.5, float(_paid_ttl.value))
	CompanionConfig.paid_notice_fade_in_sec = maxf(0.05, float(_paid_fade_in.value))
	CompanionConfig.paid_notice_fade_out_sec = maxf(0.05, float(_paid_fade_out.value))
	CompanionConfig.paid_notice_zone_x_px = int((_paid_zone["x"] as SpinBox).value)
	CompanionConfig.paid_notice_zone_y_px = int((_paid_zone["y"] as SpinBox).value)
	CompanionConfig.paid_notice_zone_width_px = clampi(int((_paid_zone["w"] as SpinBox).value), 64, 1920)
	CompanionConfig.paid_notice_zone_height_px = clampi(int((_paid_zone["h"] as SpinBox).value), 0, 1080)
	CompanionConfig.paid_notice_zone_bottom_margin_px = int((_paid_zone["bm"] as SpinBox).value)
	var pc: Dictionary = _ui.read_chrome(_paid_chrome)
	CompanionConfig.paid_notice_chrome_style = pc["style"]
	CompanionConfig.paid_notice_chrome_scale = pc["scale"]
	CompanionConfig.paid_notice_chrome_color = pc["color"]
	CompanionConfig.paid_notice_chrome_orientation = pc["orientation"]
	CompanionConfig.paid_notice_chrome_opacity = pc["opacity"]
	CompanionConfig.paid_notice_kind_font_size_px = clampi(int(_paid_kind_fs.value), 8, 96)
	CompanionConfig.paid_notice_title_font_size_px = clampi(int(_paid_title_fs.value), 8, 96)
	CompanionConfig.paid_notice_body_font_size_px = clampi(int(_paid_body_fs.value), 8, 96)
	CompanionConfig.paid_notice_kind_font_color = _paid_kind_color.color
	CompanionConfig.paid_notice_title_font_color = _paid_title_color.color
	CompanionConfig.paid_notice_body_font_color = _paid_body_color.color
	CompanionConfig.paid_notice_text_shadow = _paid_shadow.button_pressed
	CompanionConfig.paid_notice_padding_h_px = clampi(int(_paid_pad_h.value), 0, 64)
	CompanionConfig.paid_notice_padding_v_px = clampi(int(_paid_pad_v.value), 0, 64)
	CompanionConfig.paid_notice_line_separation_px = clampi(int(_paid_sep.value), 0, 48)
	CompanionConfig.paid_notice_text_align = ("center" if _paid_align.selected == 1 else "left")
	CompanionConfig.paid_notice_pop_scale = _paid_pop_scale.button_pressed


func _apply_first_words_preview_values() -> void:
	CompanionConfig.first_words_default_ttl_sec = maxf(0.5, float(_fw_ttl.value))
	CompanionConfig.first_words_fade_in_sec = maxf(0.05, float(_fw_fade_in.value))
	CompanionConfig.first_words_fade_out_sec = maxf(0.05, float(_fw_fade_out.value))
	CompanionConfig.first_words_zone_x_px = int((_fw_zone["x"] as SpinBox).value)
	CompanionConfig.first_words_zone_y_px = int((_fw_zone["y"] as SpinBox).value)
	CompanionConfig.first_words_zone_width_px = clampi(int((_fw_zone["w"] as SpinBox).value), 64, 1920)
	CompanionConfig.first_words_zone_height_px = clampi(int((_fw_zone["h"] as SpinBox).value), 0, 1080)
	CompanionConfig.first_words_zone_bottom_margin_px = int((_fw_zone["bm"] as SpinBox).value)
	var fc: Dictionary = _ui.read_chrome(_fw_chrome)
	CompanionConfig.first_words_chrome_style = fc["style"]
	CompanionConfig.first_words_chrome_scale = fc["scale"]
	CompanionConfig.first_words_chrome_color = fc["color"]
	CompanionConfig.first_words_chrome_orientation = fc["orientation"]
	CompanionConfig.first_words_chrome_opacity = fc["opacity"]
	CompanionConfig.first_words_font_size_px = clampi(int(_fw_font_size.value), 8, 96)
	CompanionConfig.first_words_font_color = _fw_font_color.color
	CompanionConfig.first_words_text_shadow = _fw_shadow.button_pressed
	CompanionConfig.first_words_padding_h_px = clampi(int(_fw_pad_h.value), 0, 64)
	CompanionConfig.first_words_padding_v_px = clampi(int(_fw_pad_v.value), 0, 64)
	CompanionConfig.first_words_text_align = ("center" if _fw_align.selected == 1 else "left")
	CompanionConfig.first_words_pop_scale = _fw_pop_scale.button_pressed


func _alert_preview_sample() -> Dictionary:
	return {
		"kind": "pending",
		"headline": "spawn: rat",
		"subtitle": "PreviewUser — layout preview",
		"command": "spawn",
		"monster_hint": "rat",
	}


func _tip_preview_sample() -> Dictionary:
	_flush_custom_alerts_editor_into_draft()
	if not _custom_alerts_draft.is_empty():
		var idx := clampi(_custom_alerts_selected_index, 0, _custom_alerts_draft.size() - 1)
		var tip := CompanionConfig.normalize_custom_alert(_custom_alerts_draft[idx], idx + 1)
		var tip_title := str(tip.get("title", "")).strip_edges()
		var subtitle := str(tip.get("subtitle", "")).strip_edges()
		if not tip_title.is_empty() or not subtitle.is_empty():
			return {"title": tip_title, "subtitle": subtitle, "hold": float(_custom_alerts_hold.value)}
	return {
		"title": "Preview tip",
		"subtitle": "Adjust the alert zone here",
		"hold": float(_custom_alerts_hold.value),
	}


func _paid_preview_sample() -> Dictionary:
	var kind: String = ["superchat", "gifted_membership", "sub", "highlight"][
		clampi(_paid_preview_kind.selected, 0, 3)
	]
	return {
		"ui": kind,
		"username": "PreviewUser",
		"message": "This is a layout preview message.",
		"amount": "$5.00",
		"count": "5",
		"months": "12",
		"tier": "Tier 1",
		"ttl_sec": float(_paid_ttl.value),
	}


func _first_words_preview_sample() -> Dictionary:
	var text: String = [
		"Welcome PreviewUser!",
		"Thanks for following, PreviewUser!",
		"PreviewUser subscribed!",
		"Thanks for subscribing, PreviewUser!",
	][clampi(_fw_preview_kind.selected, 0, 3)]
	return {"text": text, "hold": float(_fw_ttl.value)}


func _on_test_alert_preview() -> void:
	_apply_alert_preview_values()
	_play_toast_preview_once(
		"alerts",
		"CanvasLayerAlerts/AlertPresenter",
		_alert_preview_sample(),
		_alert_preview_pin,
		float(_hold.value) + float(_fade_in.value) + float(_fade_out.value)
	)


func _on_alert_preview_pin_toggled(pinned: bool) -> void:
	_apply_alert_preview_values()
	_set_toast_preview("alerts", "CanvasLayerAlerts/AlertPresenter", _alert_preview_sample(), pinned)


func _on_alert_preview_input_changed(_value: Variant) -> void:
	if _alert_preview_pin and _alert_preview_pin.button_pressed:
		_on_alert_preview_pin_toggled(true)


func _on_test_tip_preview() -> void:
	_apply_alert_preview_values()
	_play_toast_preview_once(
		"tip_toasts",
		"CanvasLayerTipToasts/TipToastPresenter",
		_tip_preview_sample(),
		_tip_preview_pin,
		float(_custom_alerts_hold.value) + float(_fade_in.value) + float(_fade_out.value)
	)


func _on_tip_preview_pin_toggled(pinned: bool) -> void:
	_apply_alert_preview_values()
	_set_toast_preview("tip_toasts", "CanvasLayerTipToasts/TipToastPresenter", _tip_preview_sample(), pinned)


func _on_tip_preview_input_changed(_value: Variant) -> void:
	if _tip_preview_pin and _tip_preview_pin.button_pressed:
		_on_tip_preview_pin_toggled(true)


func _on_test_paid_preview() -> void:
	_apply_paid_preview_values()
	_play_toast_preview_once(
		"paid_notices",
		"CanvasLayerPaidNotices/PaidNoticeOverlay",
		_paid_preview_sample(),
		_paid_preview_pin,
		float(_paid_ttl.value) + float(_paid_fade_in.value) + float(_paid_fade_out.value)
	)


func _on_paid_preview_pin_toggled(pinned: bool) -> void:
	_apply_paid_preview_values()
	_set_toast_preview("paid_notices", "CanvasLayerPaidNotices/PaidNoticeOverlay", _paid_preview_sample(), pinned)


func _on_paid_preview_input_changed(_value: Variant) -> void:
	if _paid_preview_pin and _paid_preview_pin.button_pressed:
		_on_paid_preview_pin_toggled(true)


func _on_test_first_words_preview() -> void:
	_apply_first_words_preview_values()
	_play_toast_preview_once(
		"first_words",
		"CanvasLayerFirstWords/FirstWordsOverlay",
		_first_words_preview_sample(),
		_fw_preview_pin,
		float(_fw_ttl.value) + float(_fw_fade_in.value) + float(_fw_fade_out.value)
	)


func _on_first_words_preview_pin_toggled(pinned: bool) -> void:
	_apply_first_words_preview_values()
	_set_toast_preview("first_words", "CanvasLayerFirstWords/FirstWordsOverlay", _first_words_preview_sample(), pinned)


func _on_first_words_preview_input_changed(_value: Variant) -> void:
	if _fw_preview_pin and _fw_preview_pin.button_pressed:
		_on_first_words_preview_pin_toggled(true)
