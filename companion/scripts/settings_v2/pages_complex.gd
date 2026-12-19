extends RefCounted

## Complex multi-section pages for Settings v2:
## - bestiary
## - summon_march
## - earnings

const _ThemeV2 := preload("res://scripts/settings_v2/settings_v2_theme.gd")
const _UIV2 := preload("res://scripts/settings_v2/settings_v2_ui.gd")

var _ui: _UIV2
var _ctx: Dictionary

# Bestiary
var _best_on: CheckBox
var _best_sprint: CheckBox
var _best_heat: CheckBox
var _best_hall: CheckBox
var _best_compact: CheckBox
var _best_header_fmt: LineEdit
var _best_chip_name_max: SpinBox
var _best_hall_name_max: SpinBox
var _best_trunc_names: CheckBox
var _best_zone: Dictionary
var _vbest_zone: Dictionary
var _best_vert_show: CheckBox
var _best_pad: SpinBox
var _best_hud_scale: SpinBox
var _best_chrome: Dictionary
var _best_bar_w: SpinBox
var _best_bar_hs: SpinBox
var _best_xp_text: CheckBox
var _best_xp_over: CheckBox
var _best_zone_fs: SpinBox
var _best_chip_fs: SpinBox
var _best_banner_sec: SpinBox
var _best_banner_scale: SpinBox
var _best_banner_fs: SpinBox
var _best_zone_color: ColorPickerButton
var _best_xp_color: ColorPickerButton
var _best_sprint_color: ColorPickerButton
var _best_heat_color: ColorPickerButton
var _best_hall_color: ColorPickerButton
var _best_banner_color: ColorPickerButton
var _best_pip_claimed_color: ColorPickerButton
var _best_pip_unclaimed_color: ColorPickerButton

# Summon March
var _sm_on: CheckBox
var _sm_duration: SpinBox
var _sm_max: SpinBox
var _sm_lane_y_min: SpinBox
var _sm_lane_y_max: SpinBox
var _sm_lane_spacing: SpinBox
var _sm_edge_margin: SpinBox
var _sm_sprite_sz: SpinBox
var _sm_mob_fps: SpinBox
var _sm_show_user: CheckBox
var _sm_user_center: CheckBox
var _sm_user_fs: SpinBox
var _sm_user_color: ColorPickerButton
var _sm_user_ox: SpinBox
var _sm_user_oy: SpinBox
var _sm_show_monster: CheckBox
var _sm_monster_fs: SpinBox
var _sm_monster_color: ColorPickerButton
var _sm_monster_ox: SpinBox
var _sm_monster_oy: SpinBox
var _sm_crown_scale: SpinBox
var _sm_crown_mob_mod: ColorPickerButton
var _sm_crown_glow_on: CheckBox
var _sm_crown_glow_color: ColorPickerButton
var _sm_crown_glow_rays: SpinBox
var _sm_crown_glow_spin: SpinBox
var _sm_crown_glow_rad: SpinBox
var _sm_crown_show: CheckBox
var _sm_crown_sz: SpinBox
var _sm_crown_oy: SpinBox
var _sm_crown_mod: ColorPickerButton
var _sm_crown_user_color: ColorPickerButton
var _sm_crown_user_fs: SpinBox
var _sm_crown_star: CheckBox
var _sm_vert_show: CheckBox

# Monthly Earnings
var _earn_summary_label: Label
var _earn_status_label: Label
var _earn_goal_usd: SpinBox
var _earn_manual_user: LineEdit
var _earn_manual_plat: OptionButton
var _earn_manual_usd: SpinBox
var _earn_on: CheckBox
var _earn_track_yt: CheckBox
var _earn_track_tw: CheckBox
var _earn_yt_mem_usd: SpinBox
var _earn_tw_t1_usd: SpinBox
var _earn_tw_t2_usd: SpinBox
var _earn_tw_t3_usd: SpinBox
var _earn_tw_prime_usd: SpinBox
var _earn_header_txt: LineEdit
var _earn_sub_txt: LineEdit
var _earn_show_bar: CheckBox
var _earn_show_goal_txt: CheckBox
var _earn_goal_over: CheckBox
var _earn_show_breakdown: CheckBox
var _earn_show_donors: CheckBox
var _earn_show_amounts: CheckBox
var _earn_show_icons: CheckBox
var _earn_hide_empty: CheckBox
var _earn_name_max: SpinBox
var _earn_zone: Dictionary
var _vearn_zone: Dictionary
var _earn_vert_show: CheckBox
var _earn_hud_scale: SpinBox
var _earn_chrome: Dictionary
var _earn_pad_h: SpinBox
var _earn_pad_v: SpinBox
var _earn_sep: SpinBox
var _earn_align: OptionButton
var _earn_bar_h: SpinBox
var _earn_spd_bar: CheckBox
var _earn_bar_fill_col: ColorPickerButton
var _earn_bar_track_col: ColorPickerButton
var _earn_header_fs: SpinBox
var _earn_header_col: ColorPickerButton
var _earn_sub_fs: SpinBox
var _earn_sub_col: ColorPickerButton
var _earn_goal_fs: SpinBox
var _earn_goal_col: ColorPickerButton
var _earn_donors_fs: SpinBox
var _earn_donors_col: ColorPickerButton
var _earn_shadow: CheckBox
var _earn_preview_pin: CheckBox


func build(ui: _UIV2, ctx: Dictionary) -> void:
	_ui = ui
	_ctx = ctx
	_build_bestiary_page()
	_build_summon_march_page()
	_build_earnings_page()


func _build_bestiary_page() -> void:
	var pid := "bestiary"
	var shell: Dictionary = _ui.make_page_shell(
		"Bestiary",
		"Bestiary EXP bar, sprint/heat leader chips, hall of fame strip, and level-up banner.",
		null,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var tabs := _ui.make_subtabs(body)

	# Sub-tab 1: General & Chips
	var t_gen: VBoxContainer = _ui.add_subtab(tabs, "General & Chips")
	var hud_card := _ui.make_card(t_gen, "Bestiary HUD & Chips")
	_best_on = CheckBox.new()
	_best_on.text = "Enable Bestiary HUD"
	_best_sprint = CheckBox.new()
	_best_sprint.text = "Show sprint leader chip"
	_best_heat = CheckBox.new()
	_best_heat.text = "Show heat leader chip"
	_best_hall = CheckBox.new()
	_best_hall.text = "Show hall of fame strip"
	_best_compact = CheckBox.new()
	_best_compact.text = "Use compact StatusPane exp art"
	_ui.add_row(hud_card, "Enabled", _best_on, pid, "bestiary hud enable")
	_ui.add_row(hud_card, "Sprint chip", _best_sprint, pid, "bestiary sprint leader chip")
	_ui.add_row(hud_card, "Heat chip", _best_heat, pid, "bestiary heat leader chip")
	_ui.add_row(hud_card, "Hall of fame", _best_hall, pid, "bestiary hall of fame")
	_ui.add_row(hud_card, "Compact exp art", _best_compact, pid, "bestiary compact exp bar")

	var txt_card := _ui.make_card(t_gen, "Header & Username Limits")
	_best_header_fmt = _ui.line("Bestiary Lv {level} - {zone}")
	_best_trunc_names = CheckBox.new()
	_best_trunc_names.text = "Truncate long usernames"
	_best_chip_name_max = _ui.spin_i(0, 32)
	_best_hall_name_max = _ui.spin_i(0, 32)
	_ui.add_row(txt_card, "Header text ({level} {zone})", _best_header_fmt, pid, "bestiary header format level zone")
	_ui.add_row(txt_card, "Truncate names", _best_trunc_names, pid, "bestiary truncate usernames")
	_ui.add_pair_row(txt_card, "Chip max chars (0=off)", _best_chip_name_max, "Hall max chars (0=off)", _best_hall_name_max, pid, "bestiary chip hall name max chars")

	# Sub-tab 2: Placement & Gates
	var t_place: VBoxContainer = _ui.add_subtab(tabs, "Placement & Gates")
	var res: Dictionary = _ui.make_placement_section(
		t_place,
		"bestiary",
		pid,
		"bestiary",
		func(pane: VBoxContainer) -> void:
			_best_zone = _ui.make_zone_editor(pane, pid, "bestiary", 64, 1200, 800, 400),
		func(pane: VBoxContainer) -> void:
			_vbest_zone = _ui.make_zone_editor(pane, pid, "vertical bestiary", 32, 4000, 4000, 4000),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_best_vert_show = res["vert_show"] as CheckBox

	# Sub-tab 3: Bars & Chrome
	var t_bar: VBoxContainer = _ui.add_subtab(tabs, "Bars & Chrome")
	var scale_card := _ui.make_card(t_bar, "Scale, Padding & Chrome")
	_best_pad = _ui.spin_i(0, 64)
	_best_hud_scale = _ui.spin_f(0.5, 4.0, 0.05, true)
	_ui.add_row(scale_card, "Panel inner padding (px)", _best_pad, pid, "bestiary panel padding")
	_ui.add_row(scale_card, "HUD overall scale", _best_hud_scale, pid, "bestiary hud scale")
	_best_chrome = _ui.make_chrome_editor(scale_card, pid, "bestiary")

	var exp_card := _ui.make_card(t_bar, "EXP Bar & Shatter Pips")
	_best_bar_w = _ui.spin_i(64, 1600)
	_best_bar_hs = _ui.spin_f(0.5, 4.0, 0.1, true)
	_best_xp_text = CheckBox.new()
	_best_xp_text.text = "Show XP fraction text"
	_best_xp_over = CheckBox.new()
	_best_xp_over.text = "Draw XP fraction over exp bar"
	_best_xp_color = _ui.color_picker()
	_best_pip_claimed_color = _ui.color_picker()
	_best_pip_unclaimed_color = _ui.color_picker()
	_ui.add_row(exp_card, "Exp bar width (px; panel uses zone width)", _best_bar_w, pid, "bestiary exp bar width")
	_ui.add_row(exp_card, "Exp bar height scale", _best_bar_hs, pid, "bestiary exp bar height scale")
	_ui.add_pair_row(exp_card, "Show XP text", _best_xp_text, "XP over bar", _best_xp_over, pid, "bestiary xp fraction over bar")
	_ui.add_row(exp_card, "XP fraction font color", _best_xp_color, pid, "bestiary xp color")
	_ui.add_pair_row(exp_card, "Pip claimed color", _best_pip_claimed_color, "Pip unclaimed color", _best_pip_unclaimed_color, pid, "bestiary shatter pip claimed unclaimed color")

	# Sub-tab 4: Colors & Banner
	var t_col: VBoxContainer = _ui.add_subtab(tabs, "Colors & Banner")
	var col_card := _ui.make_card(t_col, "Label Sizes & Colors")
	_best_zone_fs = _ui.spin_i(8, 96)
	_best_zone_color = _ui.color_picker()
	_best_chip_fs = _ui.spin_i(8, 96)
	_best_sprint_color = _ui.color_picker()
	_best_heat_color = _ui.color_picker()
	_best_hall_color = _ui.color_picker()
	_ui.add_pair_row(col_card, "Zone font size (px)", _best_zone_fs, "Zone color", _best_zone_color, pid, "bestiary zone font color")
	_ui.add_row(col_card, "Sprint / heat / hall font size (px)", _best_chip_fs, pid, "bestiary chip font size")
	_ui.add_pair_row(col_card, "Sprint color", _best_sprint_color, "Heat color", _best_heat_color, pid, "bestiary sprint heat color")
	_ui.add_row(col_card, "Hall of fame color", _best_hall_color, pid, "bestiary hall color")

	var ban_card := _ui.make_card(t_col, "Level-Up Banner")
	_best_banner_sec = _ui.spin_f(0.5, 15.0, 0.25)
	_best_banner_scale = _ui.spin_f(0.25, 8.0, 0.05, true)
	_best_banner_fs = _ui.spin_i(8, 96)
	_best_banner_color = _ui.color_picker()
	_ui.add_row(ban_card, "Level-up banner duration (sec)", _best_banner_sec, pid, "bestiary banner duration")
	_ui.add_row(ban_card, "Level-up banner image scale", _best_banner_scale, pid, "bestiary banner scale")
	_ui.add_pair_row(ban_card, "Banner text size (px)", _best_banner_fs, "Banner color", _best_banner_color, pid, "bestiary banner font color")


func _build_summon_march_page() -> void:
	var pid := "summon_march"
	var shell: Dictionary = _ui.make_page_shell(
		"Summon March",
		"!summon monster parade across the canvas, plus leader crown & glow styling.",
		null,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	var tabs := _ui.make_subtabs(body)

	# Sub-tab 1: General & Lanes
	var t_gen: VBoxContainer = _ui.add_subtab(tabs, "General & Lanes")
	var tim_card := _ui.make_card(t_gen, "Enable & Timing")
	_sm_on = CheckBox.new()
	_sm_on.text = "Enable summon march"
	_sm_duration = _ui.spin_f(1.0, 30.0, 0.5)
	_sm_max = _ui.spin_i(1, 32)
	_ui.add_row(tim_card, "Enabled", _sm_on, pid, "summon march enable")
	_ui.add_pair_row(tim_card, "March duration (sec)", _sm_duration, "Max concurrent", _sm_max, pid, "summon march duration max concurrent")

	var lane_card := _ui.make_card(t_gen, "Lanes & Margins")
	_sm_lane_y_min = _ui.spin_f(0.05, 0.95, 0.01, true)
	_sm_lane_y_max = _ui.spin_f(0.05, 0.95, 0.01, true)
	_sm_lane_spacing = _ui.spin_i(8, 200)
	_sm_edge_margin = _ui.spin_i(16, 400)
	_ui.add_row(lane_card, "Lane Y min (0=top, 1=bottom)", _sm_lane_y_min, pid, "summon march lane y min")
	_ui.add_row(lane_card, "Lane Y max (0=top, 1=bottom)", _sm_lane_y_max, pid, "summon march lane y max")
	_ui.add_pair_row(lane_card, "Lane spacing (px)", _sm_lane_spacing, "Edge margin (px)", _sm_edge_margin, pid, "summon march lane spacing edge margin")

	# Sub-tab 2: Sprite & Labels
	var t_spr: VBoxContainer = _ui.add_subtab(tabs, "Sprite & Labels")
	var spr_card := _ui.make_card(t_spr, "Monster Sprite")
	_sm_sprite_sz = _ui.spin_i(16, 256)
	_sm_mob_fps = _ui.spin_f(0.5, 30.0, 0.5)
	_ui.add_pair_row(spr_card, "Sprite size (px)", _sm_sprite_sz, "Walk animation (FPS)", _sm_mob_fps, pid, "summon sprite size fps")

	var user_card := _ui.make_card(t_spr, "Username Label")
	_sm_show_user = CheckBox.new()
	_sm_show_user.text = "Show username label"
	_sm_user_center = CheckBox.new()
	_sm_user_center.text = "Center username under sprite"
	_sm_user_fs = _ui.spin_i(6, 48)
	_sm_user_color = _ui.color_picker()
	_sm_user_ox = _ui.spin_i(-400, 400)
	_sm_user_oy = _ui.spin_i(-400, 400)
	_ui.add_pair_row(user_card, "Show username", _sm_show_user, "Center", _sm_user_center, pid, "summon username show center")
	_ui.add_pair_row(user_card, "Font size (px)", _sm_user_fs, "Color", _sm_user_color, pid, "summon username font color")
	_ui.add_pair_row(user_card, "Offset X (px)", _sm_user_ox, "Offset Y (px)", _sm_user_oy, pid, "summon username offset x y")

	var mob_card := _ui.make_card(t_spr, "Monster Name Label")
	_sm_show_monster = CheckBox.new()
	_sm_show_monster.text = "Show monster name label"
	_sm_monster_fs = _ui.spin_i(6, 48)
	_sm_monster_color = _ui.color_picker()
	_sm_monster_ox = _ui.spin_i(-400, 400)
	_sm_monster_oy = _ui.spin_i(-400, 400)
	_ui.add_row(mob_card, "Show monster name", _sm_show_monster, pid, "summon monster name show")
	_ui.add_pair_row(mob_card, "Font size (px)", _sm_monster_fs, "Color", _sm_monster_color, pid, "summon monster font color")
	_ui.add_pair_row(mob_card, "Offset X (px)", _sm_monster_ox, "Offset Y (px)", _sm_monster_oy, pid, "summon monster offset x y")

	# Sub-tab 3: Leader Crown & Glow
	var t_crown: VBoxContainer = _ui.add_subtab(tabs, "Leader Crown & Glow")
	var glow_card := _ui.make_card(t_crown, "Leader Sprite & Glow")
	_sm_crown_scale = _ui.spin_f(1.0, 3.0, 0.05, true)
	_sm_crown_mob_mod = _ui.color_picker()
	_sm_crown_glow_on = CheckBox.new()
	_sm_crown_glow_on.text = "Show leader glow (yellow / silver / bronze / red heat)"
	_sm_crown_glow_color = _ui.color_picker()
	_sm_crown_glow_rays = _ui.spin_i(3, 16)
	_sm_crown_glow_spin = _ui.spin_f(0.0, 720.0, 5.0)
	_sm_crown_glow_rad = _ui.spin_f(0.25, 3.0, 0.05, true)
	_ui.add_row(glow_card, "Leader sprite scale", _sm_crown_scale, pid, "summon leader crown sprite scale")
	_ui.add_pair_row(glow_card, "Leader mob tint", _sm_crown_mob_mod, "Glow color", _sm_crown_glow_color, pid, "summon leader mob tint glow color")
	_ui.add_row(glow_card, "Leader glow", _sm_crown_glow_on, pid, "summon leader glow")
	_ui.add_pair_row(glow_card, "Glow ray count", _sm_crown_glow_rays, "Glow spin (deg/s)", _sm_crown_glow_spin, pid, "summon glow rays spin")
	_ui.add_row(glow_card, "Glow radius scale", _sm_crown_glow_rad, pid, "summon glow radius")

	var badge_card := _ui.make_card(t_crown, "Crown Badge & Leader Username")
	_sm_crown_show = CheckBox.new()
	_sm_crown_show.text = "Show heat / gold / silver / bronze crown"
	_sm_crown_sz = _ui.spin_f(0.1, 3.0, 0.05, true)
	_sm_crown_oy = _ui.spin_f(-1.5, 1.5, 0.02)
	_sm_crown_mod = _ui.color_picker()
	_sm_crown_user_color = _ui.color_picker()
	_sm_crown_user_fs = _ui.spin_i(0, 72)
	_sm_crown_star = CheckBox.new()
	_sm_crown_star.text = "★ prefix on leader username"
	_ui.add_row(badge_card, "Crown badge", _sm_crown_show, pid, "summon crown show badge")
	_ui.add_row(badge_card, "Crown size (vs sprite)", _sm_crown_sz, pid, "summon crown size")
	_ui.add_pair_row(badge_card, "Crown Y offset (frac)", _sm_crown_oy, "Crown tint", _sm_crown_mod, pid, "summon crown offset tint")
	_ui.add_pair_row(badge_card, "Leader user font (0=same)", _sm_crown_user_fs, "Leader user color", _sm_crown_user_color, pid, "summon leader username font color")
	_ui.add_row(badge_card, "Star prefix", _sm_crown_star, pid, "summon leader star prefix")

	# Sub-tab 4: Placement & Gates
	var t_place: VBoxContainer = _ui.add_subtab(tabs, "Placement & Gates")
	var res: Dictionary = _ui.make_placement_section(
		t_place,
		"summon_march",
		pid,
		"summon march",
		Callable(),
		Callable(),
		_ctx["gate_registry"],
		_ctx["z_registry"],
		"Layer & Scene Gates"
	)
	_sm_vert_show = res["vert_show"] as CheckBox


func _build_earnings_page() -> void:
	var pid := "earnings"
	_earn_preview_pin = CheckBox.new()
	_earn_preview_pin.text = "Pin preview"
	_earn_preview_pin.toggled.connect(_on_earnings_preview_pin_toggled)

	var shell: Dictionary = _ui.make_page_shell(
		"Monthly Earnings",
		"YouTube + Twitch monthly goal progress bar, breakdown, and top 3 donors.",
		_earn_preview_pin,
		false
	)
	var body: VBoxContainer = shell["body"] as VBoxContainer
	_ctx["add_page"].call(pid, shell["root"])

	# Highlighted Live Actions Card at top
	var live_card := _ui.make_card(
		body,
		"Live Hub Actions & Monthly Status",
		"These controls talk directly to Stream Hub's live monthly database (no Apply & Save needed).",
		true
	)
	_earn_summary_label = Label.new()
	_earn_summary_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	live_card.add_child(_earn_summary_label)

	_earn_goal_usd = _ui.spin_f(0.0, 100000.0, 5.0)
	var goal_row := HBoxContainer.new()
	goal_row.add_theme_constant_override("separation", 8)
	_earn_goal_usd.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var btn_set_goal := Button.new()
	btn_set_goal.text = "Update goal now"
	btn_set_goal.pressed.connect(_on_earnings_set_goal_pressed)
	var btn_reset_month := Button.new()
	btn_reset_month.text = "Reset month"
	btn_reset_month.pressed.connect(_on_earnings_reset_pressed)
	var btn_refresh_earn := Button.new()
	btn_refresh_earn.text = "Refresh"
	btn_refresh_earn.pressed.connect(_on_earnings_refresh_pressed)
	goal_row.add_child(_earn_goal_usd)
	goal_row.add_child(btn_set_goal)
	goal_row.add_child(btn_reset_month)
	goal_row.add_child(btn_refresh_earn)
	_ui.watch_control(_earn_goal_usd)
	_ui.add_row(live_card, "Monthly goal ($ USD)", goal_row, pid, "earnings goal usd reset month", false)

	_earn_manual_user = _ui.line("Donor username")
	_earn_manual_plat = _ui.opt(PackedStringArray(["YouTube", "Twitch", "TikTok", "Manual"]))
	_earn_manual_usd = _ui.spin_f(0.01, 50000.0, 1.0)
	var manual_row := HBoxContainer.new()
	manual_row.add_theme_constant_override("separation", 8)
	_earn_manual_user.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var btn_add_manual := Button.new()
	btn_add_manual.text = "+ Add donation"
	btn_add_manual.pressed.connect(_on_earnings_add_manual_pressed)
	manual_row.add_child(_earn_manual_user)
	manual_row.add_child(_earn_manual_plat)
	manual_row.add_child(_earn_manual_usd)
	manual_row.add_child(btn_add_manual)
	_ui.add_row(live_card, "Add manual donation", manual_row, pid, "earnings manual donation donor", false)

	_earn_status_label = _ui.make_note(live_card, "")

	var tabs := _ui.make_subtabs(body)

	# Sub-tab 1: Tracking & Text
	var t_trk: VBoxContainer = _ui.add_subtab(tabs, "Tracking & Text")
	var txt_card := _ui.make_card(
		t_trk,
		"Header & Additional Text",
		"Placeholders: {month} {earned} {goal} {percent} {youtube} {twitch}. Leave additional text empty to hide it."
	)
	_earn_header_txt = _ui.line()
	_earn_sub_txt = _ui.line()
	_ui.add_row(txt_card, "Header text", _earn_header_txt, pid, "earnings header text")
	_ui.add_row(txt_card, "Additional text line", _earn_sub_txt, pid, "earnings subtitle additional text")

	var trk_card := _ui.make_card(t_trk, "Tracking & Membership / Sub Values")
	_earn_on = CheckBox.new()
	_earn_on.text = "Enable earnings widget"
	_earn_track_yt = CheckBox.new()
	_earn_track_yt.text = "Track YouTube (Super Chat + memberships)"
	_earn_track_tw = CheckBox.new()
	_earn_track_tw.text = "Track Twitch (Bits + subs/gifts)"
	_earn_yt_mem_usd = _ui.spin_f(0.0, 500.0, 0.5)
	_earn_tw_t1_usd = _ui.spin_f(0.0, 500.0, 0.5)
	_earn_tw_t2_usd = _ui.spin_f(0.0, 500.0, 0.5)
	_earn_tw_t3_usd = _ui.spin_f(0.0, 500.0, 0.5)
	_earn_tw_prime_usd = _ui.spin_f(0.0, 500.0, 0.5)
	_ui.add_row(trk_card, "Enabled", _earn_on, pid, "earnings enable")
	_ui.add_pair_row(trk_card, "YouTube", _earn_track_yt, "Twitch", _earn_track_tw, pid, "earnings track youtube twitch")
	_ui.add_pair_row(trk_card, "YT membership ($)", _earn_yt_mem_usd, "TW Prime ($)", _earn_tw_prime_usd, pid, "earnings youtube membership twitch prime value")
	_ui.add_pair_row(trk_card, "TW Tier 1 ($)", _earn_tw_t1_usd, "TW Tier 2 ($)", _earn_tw_t2_usd, pid, "earnings twitch tier 1 2")
	_ui.add_row(trk_card, "TW Tier 3 ($)", _earn_tw_t3_usd, pid, "earnings twitch tier 3")

	# Sub-tab 2: Display
	var t_disp: VBoxContainer = _ui.add_subtab(tabs, "Display")
	var disp_card := _ui.make_card(t_disp, "Visible Sections & Donor Formatting")
	_earn_show_bar = CheckBox.new()
	_earn_show_bar.text = "Show progress bar"
	_earn_show_goal_txt = CheckBox.new()
	_earn_show_goal_txt.text = "Show goal amount text"
	_earn_goal_over = CheckBox.new()
	_earn_goal_over.text = "Draw goal text over bar"
	_earn_show_breakdown = CheckBox.new()
	_earn_show_breakdown.text = "Show YT / Twitch breakdown"
	_earn_show_donors = CheckBox.new()
	_earn_show_donors.text = "Show top 3 donors"
	_earn_show_amounts = CheckBox.new()
	_earn_show_amounts.text = "Show donor amounts"
	_earn_show_icons = CheckBox.new()
	_earn_show_icons.text = "Show platform icons"
	_earn_hide_empty = CheckBox.new()
	_earn_hide_empty.text = "Hide empty donors message"
	_earn_name_max = _ui.spin_i(0, 32)
	_ui.add_pair_row(disp_card, "Progress bar", _earn_show_bar, "Goal text", _earn_show_goal_txt, pid, "earnings progress bar goal text")
	_ui.add_pair_row(disp_card, "Goal over bar", _earn_goal_over, "YT/TW breakdown", _earn_show_breakdown, pid, "earnings goal over bar breakdown")
	_ui.add_pair_row(disp_card, "Top 3 donors", _earn_show_donors, "Donor amounts", _earn_show_amounts, pid, "earnings top donors amounts")
	_ui.add_pair_row(disp_card, "Platform icons", _earn_show_icons, "Hide empty donors", _earn_hide_empty, pid, "earnings platform icons hide empty")
	_ui.add_row(disp_card, "Donor name max chars (0=off)", _earn_name_max, pid, "earnings donor name max chars")

	# Sub-tab 3: Placement & Gates
	var t_place: VBoxContainer = _ui.add_subtab(tabs, "Placement & Gates")
	var res: Dictionary = _ui.make_placement_section(
		t_place,
		"earnings",
		pid,
		"earnings",
		func(pane: VBoxContainer) -> void:
			_earn_zone = _ui.make_zone_editor(pane, pid, "earnings", 64, 1920, 1080, 400),
		func(pane: VBoxContainer) -> void:
			_vearn_zone = _ui.make_zone_editor(pane, pid, "vertical earnings", 64, 4000, 4000, 4000),
		_ctx["gate_registry"],
		_ctx["z_registry"]
	)
	_earn_vert_show = res["vert_show"] as CheckBox

	# Sub-tab 4: Bar & Typography
	var t_style: VBoxContainer = _ui.add_subtab(tabs, "Bar & Typography")
	var ch_card := _ui.make_card(t_style, "Scale, Layout & Chrome")
	_earn_hud_scale = _ui.spin_f(0.5, 4.0, 0.05, true)
	_earn_pad_h = _ui.spin_i(0, 64)
	_earn_pad_v = _ui.spin_i(0, 64)
	_earn_sep = _ui.spin_i(0, 48)
	_earn_align = _ui.opt(PackedStringArray(["Left", "Center"]))
	_ui.add_row(ch_card, "Overall scale", _earn_hud_scale, pid, "earnings scale")
	_ui.add_pair_row(ch_card, "Padding H (px)", _earn_pad_h, "Padding V (px)", _earn_pad_v, pid, "earnings padding")
	_ui.add_pair_row(ch_card, "Line separation (px)", _earn_sep, "Text align", _earn_align, pid, "earnings separation align")
	_earn_chrome = _ui.make_chrome_editor(ch_card, pid, "earnings")

	var bar_card := _ui.make_card(t_style, "Progress Bar & Typography")
	_earn_bar_h = _ui.spin_i(4, 64)
	_earn_spd_bar = CheckBox.new()
	_earn_spd_bar.text = "Use SPD exp bar art"
	_earn_bar_fill_col = _ui.color_picker()
	_earn_bar_track_col = _ui.color_picker()
	_earn_header_fs = _ui.spin_i(8, 96)
	_earn_header_col = _ui.color_picker()
	_earn_sub_fs = _ui.spin_i(8, 96)
	_earn_sub_col = _ui.color_picker()
	_earn_goal_fs = _ui.spin_i(8, 96)
	_earn_goal_col = _ui.color_picker()
	_earn_donors_fs = _ui.spin_i(8, 96)
	_earn_donors_col = _ui.color_picker()
	_earn_shadow = CheckBox.new()
	_earn_shadow.text = "Text shadow"
	_ui.add_pair_row(bar_card, "Progress bar height (px)", _earn_bar_h, "Bar art", _earn_spd_bar, pid, "earnings bar height spd art")
	_ui.add_pair_row(bar_card, "Bar fill color (solid)", _earn_bar_fill_col, "Bar track color", _earn_bar_track_col, pid, "earnings bar fill track color")
	_ui.add_pair_row(bar_card, "Header size (px)", _earn_header_fs, "Header color", _earn_header_col, pid, "earnings header font color")
	_ui.add_pair_row(bar_card, "Subtext size (px)", _earn_sub_fs, "Subtext color", _earn_sub_col, pid, "earnings subtext font color")
	_ui.add_pair_row(bar_card, "Goal size (px)", _earn_goal_fs, "Goal color", _earn_goal_col, pid, "earnings goal font color")
	_ui.add_pair_row(bar_card, "Donors size (px)", _earn_donors_fs, "Donors color", _earn_donors_col, pid, "earnings donors font color")
	_ui.add_row(bar_card, "Text shadow", _earn_shadow, pid, "earnings text shadow")

	for ctrl in [
		_earn_on, _earn_track_yt, _earn_track_tw, _earn_goal_usd,
		_earn_header_txt, _earn_sub_txt, _earn_show_bar, _earn_show_goal_txt,
		_earn_goal_over, _earn_show_breakdown, _earn_show_donors, _earn_show_amounts,
		_earn_show_icons, _earn_hide_empty, _earn_name_max,
		_earn_zone["x"], _earn_zone["y"], _earn_zone["w"], _earn_zone["h"], _earn_zone["bm"],
		_earn_hud_scale, _earn_chrome["style"], _earn_chrome["scale"], _earn_chrome["color"],
		_earn_chrome["orientation"], _earn_chrome["opacity"], _earn_pad_h, _earn_pad_v,
		_earn_sep, _earn_align, _earn_bar_h, _earn_spd_bar,
		_earn_bar_fill_col, _earn_bar_track_col, _earn_header_fs, _earn_header_col,
		_earn_sub_fs, _earn_sub_col, _earn_goal_fs, _earn_goal_col,
		_earn_donors_fs, _earn_donors_col, _earn_shadow,
	]:
		if ctrl is SpinBox:
			(ctrl as SpinBox).value_changed.connect(_on_earnings_preview_input_changed)
		elif ctrl is OptionButton:
			(ctrl as OptionButton).item_selected.connect(_on_earnings_preview_input_changed)
		elif ctrl is CheckBox:
			(ctrl as CheckBox).toggled.connect(_on_earnings_preview_input_changed)
		elif ctrl is ColorPickerButton:
			(ctrl as ColorPickerButton).color_changed.connect(_on_earnings_preview_input_changed)
		elif ctrl is LineEdit:
			(ctrl as LineEdit).text_changed.connect(_on_earnings_preview_input_changed)


func sync_from_config() -> void:
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()

	# Bestiary
	_best_on.button_pressed = CompanionConfig.bestiary_hud_enabled
	_best_sprint.button_pressed = CompanionConfig.bestiary_show_sprint_chip
	_best_heat.button_pressed = CompanionConfig.bestiary_show_heat_chip
	_best_hall.button_pressed = CompanionConfig.bestiary_show_hall
	_best_compact.button_pressed = CompanionConfig.bestiary_use_compact_exp_bar
	_best_header_fmt.text = CompanionConfig.bestiary_header_format
	_best_chip_name_max.value = CompanionConfig.bestiary_chip_name_max_chars
	_best_hall_name_max.value = CompanionConfig.bestiary_hall_name_max_chars
	_best_trunc_names.button_pressed = CompanionConfig.bestiary_truncate_names
	_ui.sync_zone(_best_zone, CompanionConfig.bestiary_zone_x_px, CompanionConfig.bestiary_zone_y_px, CompanionConfig.bestiary_zone_width_px, CompanionConfig.bestiary_zone_height_px, CompanionConfig.bestiary_zone_bottom_margin_px)
	_ui.sync_zone(_vbest_zone, L.bestiary_zone_x_px, L.bestiary_zone_y_px, L.bestiary_zone_width_px, L.bestiary_zone_height_px, L.bestiary_zone_bottom_margin_px)
	_best_vert_show.button_pressed = L.show_bestiary
	_best_pad.value = CompanionConfig.bestiary_panel_pad_px
	_best_hud_scale.value = CompanionConfig.bestiary_hud_scale
	_ui.sync_chrome(_best_chrome, CompanionConfig.bestiary_chrome_style, CompanionConfig.bestiary_chrome_scale, CompanionConfig.bestiary_chrome_color, CompanionConfig.bestiary_chrome_orientation, CompanionConfig.bestiary_chrome_opacity)
	_best_bar_w.value = CompanionConfig.bestiary_exp_bar_width_px
	_best_bar_hs.value = CompanionConfig.bestiary_exp_bar_height_scale
	_best_xp_text.button_pressed = CompanionConfig.bestiary_show_xp_text
	_best_xp_over.button_pressed = CompanionConfig.bestiary_xp_text_over_bar
	_best_zone_fs.value = CompanionConfig.bestiary_zone_font_size_px
	_best_chip_fs.value = CompanionConfig.bestiary_chip_font_size_px
	_best_banner_sec.value = CompanionConfig.bestiary_level_up_banner_sec
	_best_banner_scale.value = CompanionConfig.bestiary_level_up_banner_scale
	_best_banner_fs.value = CompanionConfig.bestiary_level_up_banner_font_size_px
	_best_zone_color.color = CompanionConfig.bestiary_zone_font_color
	_best_xp_color.color = CompanionConfig.bestiary_xp_font_color
	_best_sprint_color.color = CompanionConfig.bestiary_sprint_font_color
	_best_heat_color.color = CompanionConfig.bestiary_heat_font_color
	_best_hall_color.color = CompanionConfig.bestiary_hall_font_color
	_best_banner_color.color = CompanionConfig.bestiary_banner_font_color
	_best_pip_claimed_color.color = CompanionConfig.bestiary_shatter_pip_claimed_color
	_best_pip_unclaimed_color.color = CompanionConfig.bestiary_shatter_pip_unclaimed_color

	# Summon March
	_sm_on.button_pressed = CompanionConfig.summon_march_enabled
	_sm_duration.value = CompanionConfig.summon_march_duration_sec
	_sm_max.value = CompanionConfig.summon_march_max_concurrent
	_sm_lane_y_min.value = CompanionConfig.summon_march_lane_y_min_fraction
	_sm_lane_y_max.value = CompanionConfig.summon_march_lane_y_max_fraction
	_sm_lane_spacing.value = CompanionConfig.summon_march_lane_spacing_px
	_sm_edge_margin.value = CompanionConfig.summon_march_edge_margin_px
	_sm_sprite_sz.value = CompanionConfig.summon_march_sprite_size_px
	_sm_mob_fps.value = CompanionConfig.summon_march_mob_fps
	_sm_show_user.button_pressed = CompanionConfig.summon_march_show_username
	_sm_user_center.button_pressed = CompanionConfig.summon_march_username_centered
	_sm_user_fs.value = CompanionConfig.summon_march_username_font_size_px
	_sm_user_color.color = CompanionConfig.summon_march_username_color
	_sm_user_ox.value = CompanionConfig.summon_march_username_offset_x
	_sm_user_oy.value = CompanionConfig.summon_march_username_offset_y
	_sm_show_monster.button_pressed = CompanionConfig.summon_march_show_monster_name
	_sm_monster_fs.value = CompanionConfig.summon_march_monster_font_size_px
	_sm_monster_color.color = CompanionConfig.summon_march_monster_color
	_sm_monster_ox.value = CompanionConfig.summon_march_monster_offset_x
	_sm_monster_oy.value = CompanionConfig.summon_march_monster_offset_y
	_sm_crown_scale.value = CompanionConfig.summon_crowned_sprite_scale
	_sm_crown_mob_mod.color = CompanionConfig.summon_crowned_mob_modulate
	_sm_crown_glow_on.button_pressed = CompanionConfig.summon_crowned_show_glow
	_sm_crown_glow_color.color = CompanionConfig.summon_crowned_glow_color
	_sm_crown_glow_rays.value = CompanionConfig.summon_crowned_glow_rays
	_sm_crown_glow_spin.value = CompanionConfig.summon_crowned_glow_spin_deg
	_sm_crown_glow_rad.value = CompanionConfig.summon_crowned_glow_radius_scale
	_sm_crown_show.button_pressed = CompanionConfig.summon_crowned_show_crown
	_sm_crown_sz.value = CompanionConfig.summon_crowned_crown_scale
	_sm_crown_oy.value = CompanionConfig.summon_crowned_crown_offset_y
	_sm_crown_mod.color = CompanionConfig.summon_crowned_crown_modulate
	_sm_crown_user_color.color = CompanionConfig.summon_crowned_username_color
	_sm_crown_user_fs.value = CompanionConfig.summon_crowned_username_font_size_px
	_sm_crown_star.button_pressed = CompanionConfig.summon_crowned_show_star_prefix
	_sm_vert_show.button_pressed = L.show_summon_march

	# Earnings
	var active_goal_c := CompanionConfig.earnings_goal_cents
	if EarningsState and EarningsState.hub_connected and EarningsState.goal_cents > 0:
		active_goal_c = EarningsState.goal_cents
	_earn_goal_usd.value = float(active_goal_c) / 100.0
	_earn_on.button_pressed = CompanionConfig.earnings_enabled
	_earn_track_yt.button_pressed = CompanionConfig.earnings_track_youtube
	_earn_track_tw.button_pressed = CompanionConfig.earnings_track_twitch
	_earn_yt_mem_usd.value = float(CompanionConfig.earnings_yt_membership_cents) / 100.0
	_earn_tw_t1_usd.value = float(CompanionConfig.earnings_tw_sub_t1_cents) / 100.0
	_earn_tw_t2_usd.value = float(CompanionConfig.earnings_tw_sub_t2_cents) / 100.0
	_earn_tw_t3_usd.value = float(CompanionConfig.earnings_tw_sub_t3_cents) / 100.0
	_earn_tw_prime_usd.value = float(CompanionConfig.earnings_tw_sub_prime_cents) / 100.0
	_earn_header_txt.text = CompanionConfig.earnings_header_text
	_earn_sub_txt.text = CompanionConfig.earnings_subtitle_text
	_earn_show_bar.button_pressed = CompanionConfig.earnings_show_progress_bar
	_earn_show_goal_txt.button_pressed = CompanionConfig.earnings_show_goal_text
	_earn_goal_over.button_pressed = CompanionConfig.earnings_goal_text_over_bar
	_earn_show_breakdown.button_pressed = CompanionConfig.earnings_show_platform_breakdown
	_earn_show_donors.button_pressed = CompanionConfig.earnings_show_top_donors
	_earn_show_amounts.button_pressed = CompanionConfig.earnings_show_donor_amounts
	_earn_show_icons.button_pressed = CompanionConfig.earnings_show_platform_icons
	_earn_hide_empty.button_pressed = CompanionConfig.earnings_hide_empty_donors
	_earn_name_max.value = CompanionConfig.earnings_donor_name_max_chars
	_ui.sync_zone(_earn_zone, CompanionConfig.earnings_zone_x_px, CompanionConfig.earnings_zone_y_px, CompanionConfig.earnings_zone_width_px, CompanionConfig.earnings_zone_height_px, CompanionConfig.earnings_zone_bottom_margin_px)
	_ui.sync_zone(_vearn_zone, L.earnings_zone_x_px, L.earnings_zone_y_px, L.earnings_zone_width_px, L.earnings_zone_height_px, L.earnings_zone_bottom_margin_px)
	_earn_vert_show.button_pressed = L.show_earnings
	_earn_hud_scale.value = CompanionConfig.earnings_hud_scale
	_ui.sync_chrome(_earn_chrome, CompanionConfig.earnings_chrome_style, CompanionConfig.earnings_chrome_scale, CompanionConfig.earnings_chrome_color, CompanionConfig.earnings_chrome_orientation, CompanionConfig.earnings_chrome_opacity)
	_earn_pad_h.value = CompanionConfig.earnings_padding_h_px
	_earn_pad_v.value = CompanionConfig.earnings_padding_v_px
	_earn_sep.value = CompanionConfig.earnings_line_separation_px
	_earn_align.select(1 if CompanionConfig.earnings_text_align == "center" else 0)
	_earn_bar_h.value = CompanionConfig.earnings_bar_height_px
	_earn_spd_bar.button_pressed = CompanionConfig.earnings_use_spd_bar_art
	_earn_bar_fill_col.color = CompanionConfig.earnings_bar_fill_color
	_earn_bar_track_col.color = CompanionConfig.earnings_bar_track_color
	_earn_header_fs.value = CompanionConfig.earnings_header_font_size_px
	_earn_header_col.color = CompanionConfig.earnings_header_font_color
	_earn_sub_fs.value = CompanionConfig.earnings_subtitle_font_size_px
	_earn_sub_col.color = CompanionConfig.earnings_subtitle_font_color
	_earn_goal_fs.value = CompanionConfig.earnings_goal_font_size_px
	_earn_goal_col.color = CompanionConfig.earnings_goal_font_color
	_earn_donors_fs.value = CompanionConfig.earnings_donors_font_size_px
	_earn_donors_col.color = CompanionConfig.earnings_donors_font_color
	_earn_shadow.button_pressed = CompanionConfig.earnings_text_shadow
	_earn_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_earnings)
	refresh_earnings_status()


func apply_to_config() -> void:
	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	var L: UiLayoutData = CompanionConfig.vertical_layout

	# Bestiary
	CompanionConfig.bestiary_hud_enabled = _best_on.button_pressed
	CompanionConfig.bestiary_show_sprint_chip = _best_sprint.button_pressed
	CompanionConfig.bestiary_show_heat_chip = _best_heat.button_pressed
	CompanionConfig.bestiary_show_hall = _best_hall.button_pressed
	CompanionConfig.bestiary_use_compact_exp_bar = _best_compact.button_pressed
	var hdr := _best_header_fmt.text.strip_edges()
	CompanionConfig.bestiary_header_format = (hdr if not hdr.is_empty() else "Bestiary Lv {level} - {zone}")
	CompanionConfig.bestiary_chip_name_max_chars = clampi(int(_best_chip_name_max.value), 0, 32)
	CompanionConfig.bestiary_hall_name_max_chars = clampi(int(_best_hall_name_max.value), 0, 32)
	CompanionConfig.bestiary_truncate_names = _best_trunc_names.button_pressed
	CompanionConfig.bestiary_zone_x_px = int((_best_zone["x"] as SpinBox).value)
	CompanionConfig.bestiary_zone_y_px = int((_best_zone["y"] as SpinBox).value)
	CompanionConfig.bestiary_zone_width_px = clampi(int((_best_zone["w"] as SpinBox).value), 64, 1200)
	CompanionConfig.bestiary_zone_height_px = clampi(int((_best_zone["h"] as SpinBox).value), 0, 800)
	CompanionConfig.bestiary_zone_bottom_margin_px = int((_best_zone["bm"] as SpinBox).value)
	L.bestiary_zone_x_px = int((_vbest_zone["x"] as SpinBox).value)
	L.bestiary_zone_y_px = int((_vbest_zone["y"] as SpinBox).value)
	L.bestiary_zone_width_px = int((_vbest_zone["w"] as SpinBox).value)
	L.bestiary_zone_height_px = int((_vbest_zone["h"] as SpinBox).value)
	L.bestiary_zone_bottom_margin_px = int((_vbest_zone["bm"] as SpinBox).value)
	L.show_bestiary = _best_vert_show.button_pressed
	CompanionConfig.bestiary_panel_pad_px = clampi(int(_best_pad.value), 0, 64)
	CompanionConfig.bestiary_hud_scale = clampf(float(_best_hud_scale.value), 0.5, 4.0)
	var bc: Dictionary = _ui.read_chrome(_best_chrome)
	CompanionConfig.bestiary_chrome_style = bc["style"]
	CompanionConfig.bestiary_chrome_scale = bc["scale"]
	CompanionConfig.bestiary_chrome_color = bc["color"]
	CompanionConfig.bestiary_chrome_orientation = bc["orientation"]
	CompanionConfig.bestiary_chrome_opacity = bc["opacity"]
	CompanionConfig.bestiary_exp_bar_width_px = clampi(int(_best_bar_w.value), 64, 1600)
	CompanionConfig.bestiary_exp_bar_height_scale = clampf(float(_best_bar_hs.value), 0.5, 4.0)
	CompanionConfig.bestiary_show_xp_text = _best_xp_text.button_pressed
	CompanionConfig.bestiary_xp_text_over_bar = _best_xp_over.button_pressed
	CompanionConfig.bestiary_zone_font_size_px = clampi(int(_best_zone_fs.value), 8, 96)
	CompanionConfig.bestiary_chip_font_size_px = clampi(int(_best_chip_fs.value), 8, 96)
	CompanionConfig.bestiary_level_up_banner_sec = maxf(0.5, float(_best_banner_sec.value))
	CompanionConfig.bestiary_level_up_banner_scale = clampf(float(_best_banner_scale.value), 0.25, 8.0)
	CompanionConfig.bestiary_level_up_banner_font_size_px = clampi(int(_best_banner_fs.value), 8, 96)
	CompanionConfig.bestiary_zone_font_color = _best_zone_color.color
	CompanionConfig.bestiary_xp_font_color = _best_xp_color.color
	CompanionConfig.bestiary_sprint_font_color = _best_sprint_color.color
	CompanionConfig.bestiary_heat_font_color = _best_heat_color.color
	CompanionConfig.bestiary_hall_font_color = _best_hall_color.color
	CompanionConfig.bestiary_banner_font_color = _best_banner_color.color
	CompanionConfig.bestiary_shatter_pip_claimed_color = _best_pip_claimed_color.color
	CompanionConfig.bestiary_shatter_pip_unclaimed_color = _best_pip_unclaimed_color.color

	# Summon March
	CompanionConfig.summon_march_enabled = _sm_on.button_pressed
	CompanionConfig.summon_march_duration_sec = maxf(1.0, float(_sm_duration.value))
	CompanionConfig.summon_march_max_concurrent = clampi(int(_sm_max.value), 1, 32)
	var lane_y_min := clampf(float(_sm_lane_y_min.value), 0.05, 0.95)
	var lane_y_max := clampf(float(_sm_lane_y_max.value), 0.05, 0.95)
	if lane_y_max < lane_y_min:
		lane_y_max = lane_y_min
	CompanionConfig.summon_march_lane_y_min_fraction = lane_y_min
	CompanionConfig.summon_march_lane_y_max_fraction = lane_y_max
	CompanionConfig.summon_march_lane_y_fraction = (lane_y_min + lane_y_max) * 0.5
	CompanionConfig.summon_march_lane_spacing_px = clampi(int(_sm_lane_spacing.value), 8, 200)
	CompanionConfig.summon_march_edge_margin_px = clampi(int(_sm_edge_margin.value), 16, 400)
	CompanionConfig.summon_march_sprite_size_px = clampi(int(_sm_sprite_sz.value), 16, 256)
	CompanionConfig.summon_march_mob_fps = clampf(float(_sm_mob_fps.value), 0.5, 30.0)
	CompanionConfig.summon_march_show_username = _sm_show_user.button_pressed
	CompanionConfig.summon_march_username_centered = _sm_user_center.button_pressed
	CompanionConfig.summon_march_username_font_size_px = clampi(int(_sm_user_fs.value), 6, 48)
	CompanionConfig.summon_march_username_color = _sm_user_color.color
	CompanionConfig.summon_march_username_offset_x = int(_sm_user_ox.value)
	CompanionConfig.summon_march_username_offset_y = int(_sm_user_oy.value)
	CompanionConfig.summon_march_show_monster_name = _sm_show_monster.button_pressed
	CompanionConfig.summon_march_monster_font_size_px = clampi(int(_sm_monster_fs.value), 6, 48)
	CompanionConfig.summon_march_monster_color = _sm_monster_color.color
	CompanionConfig.summon_march_monster_offset_x = int(_sm_monster_ox.value)
	CompanionConfig.summon_march_monster_offset_y = int(_sm_monster_oy.value)
	CompanionConfig.summon_crowned_sprite_scale = clampf(float(_sm_crown_scale.value), 1.0, 3.0)
	CompanionConfig.summon_crowned_mob_modulate = _sm_crown_mob_mod.color
	CompanionConfig.summon_crowned_show_glow = _sm_crown_glow_on.button_pressed
	CompanionConfig.summon_crowned_glow_color = _sm_crown_glow_color.color
	CompanionConfig.summon_crowned_glow_rays = clampi(int(_sm_crown_glow_rays.value), 3, 16)
	CompanionConfig.summon_crowned_glow_spin_deg = clampf(float(_sm_crown_glow_spin.value), 0.0, 720.0)
	CompanionConfig.summon_crowned_glow_radius_scale = clampf(float(_sm_crown_glow_rad.value), 0.25, 3.0)
	CompanionConfig.summon_crowned_show_crown = _sm_crown_show.button_pressed
	CompanionConfig.summon_crowned_crown_scale = clampf(float(_sm_crown_sz.value), 0.1, 3.0)
	CompanionConfig.summon_crowned_crown_offset_y = clampf(float(_sm_crown_oy.value), -1.5, 1.5)
	CompanionConfig.summon_crowned_crown_modulate = _sm_crown_mod.color
	CompanionConfig.summon_crowned_username_color = _sm_crown_user_color.color
	CompanionConfig.summon_crowned_username_font_size_px = clampi(int(_sm_crown_user_fs.value), 0, 72)
	CompanionConfig.summon_crowned_show_star_prefix = _sm_crown_star.button_pressed
	L.show_summon_march = _sm_vert_show.button_pressed

	# Earnings
	CompanionConfig.earnings_enabled = _earn_on.button_pressed
	CompanionConfig.earnings_track_youtube = _earn_track_yt.button_pressed
	CompanionConfig.earnings_track_twitch = _earn_track_tw.button_pressed
	CompanionConfig.earnings_goal_cents = clampi(int(round(float(_earn_goal_usd.value) * 100.0)), 0, 100000000)
	CompanionConfig.earnings_yt_membership_cents = clampi(int(round(float(_earn_yt_mem_usd.value) * 100.0)), 0, 100000)
	CompanionConfig.earnings_tw_sub_t1_cents = clampi(int(round(float(_earn_tw_t1_usd.value) * 100.0)), 0, 100000)
	CompanionConfig.earnings_tw_sub_t2_cents = clampi(int(round(float(_earn_tw_t2_usd.value) * 100.0)), 0, 100000)
	CompanionConfig.earnings_tw_sub_t3_cents = clampi(int(round(float(_earn_tw_t3_usd.value) * 100.0)), 0, 100000)
	CompanionConfig.earnings_tw_sub_prime_cents = clampi(int(round(float(_earn_tw_prime_usd.value) * 100.0)), 0, 100000)
	CompanionConfig.earnings_header_text = _earn_header_txt.text
	CompanionConfig.earnings_subtitle_text = _earn_sub_txt.text
	CompanionConfig.earnings_show_progress_bar = _earn_show_bar.button_pressed
	CompanionConfig.earnings_show_goal_text = _earn_show_goal_txt.button_pressed
	CompanionConfig.earnings_goal_text_over_bar = _earn_goal_over.button_pressed
	CompanionConfig.earnings_show_platform_breakdown = _earn_show_breakdown.button_pressed
	CompanionConfig.earnings_show_top_donors = _earn_show_donors.button_pressed
	CompanionConfig.earnings_show_donor_amounts = _earn_show_amounts.button_pressed
	CompanionConfig.earnings_show_platform_icons = _earn_show_icons.button_pressed
	CompanionConfig.earnings_hide_empty_donors = _earn_hide_empty.button_pressed
	CompanionConfig.earnings_donor_name_max_chars = clampi(int(_earn_name_max.value), 0, 32)
	CompanionConfig.earnings_zone_x_px = int((_earn_zone["x"] as SpinBox).value)
	CompanionConfig.earnings_zone_y_px = int((_earn_zone["y"] as SpinBox).value)
	CompanionConfig.earnings_zone_width_px = clampi(int((_earn_zone["w"] as SpinBox).value), 64, 1920)
	CompanionConfig.earnings_zone_height_px = clampi(int((_earn_zone["h"] as SpinBox).value), 0, 1080)
	CompanionConfig.earnings_zone_bottom_margin_px = int((_earn_zone["bm"] as SpinBox).value)
	L.earnings_zone_x_px = int((_vearn_zone["x"] as SpinBox).value)
	L.earnings_zone_y_px = int((_vearn_zone["y"] as SpinBox).value)
	L.earnings_zone_width_px = int((_vearn_zone["w"] as SpinBox).value)
	L.earnings_zone_height_px = int((_vearn_zone["h"] as SpinBox).value)
	L.earnings_zone_bottom_margin_px = int((_vearn_zone["bm"] as SpinBox).value)
	L.show_earnings = _earn_vert_show.button_pressed
	CompanionConfig.earnings_hud_scale = clampf(float(_earn_hud_scale.value), 0.5, 4.0)
	var ec: Dictionary = _ui.read_chrome(_earn_chrome)
	CompanionConfig.earnings_chrome_style = ec["style"]
	CompanionConfig.earnings_chrome_scale = ec["scale"]
	CompanionConfig.earnings_chrome_color = ec["color"]
	CompanionConfig.earnings_chrome_orientation = ec["orientation"]
	CompanionConfig.earnings_chrome_opacity = ec["opacity"]
	CompanionConfig.earnings_padding_h_px = clampi(int(_earn_pad_h.value), 0, 64)
	CompanionConfig.earnings_padding_v_px = clampi(int(_earn_pad_v.value), 0, 64)
	CompanionConfig.earnings_line_separation_px = clampi(int(_earn_sep.value), 0, 48)
	CompanionConfig.earnings_text_align = ("center" if _earn_align.selected == 1 else "left")
	CompanionConfig.earnings_bar_height_px = clampi(int(_earn_bar_h.value), 4, 64)
	CompanionConfig.earnings_use_spd_bar_art = _earn_spd_bar.button_pressed
	CompanionConfig.earnings_bar_fill_color = _earn_bar_fill_col.color
	CompanionConfig.earnings_bar_track_color = _earn_bar_track_col.color
	CompanionConfig.earnings_header_font_size_px = clampi(int(_earn_header_fs.value), 8, 96)
	CompanionConfig.earnings_header_font_color = _earn_header_col.color
	CompanionConfig.earnings_subtitle_font_size_px = clampi(int(_earn_sub_fs.value), 8, 96)
	CompanionConfig.earnings_subtitle_font_color = _earn_sub_col.color
	CompanionConfig.earnings_goal_font_size_px = clampi(int(_earn_goal_fs.value), 8, 96)
	CompanionConfig.earnings_goal_font_color = _earn_goal_col.color
	CompanionConfig.earnings_donors_font_size_px = clampi(int(_earn_donors_fs.value), 8, 96)
	CompanionConfig.earnings_donors_font_color = _earn_donors_col.color
	CompanionConfig.earnings_text_shadow = _earn_shadow.button_pressed


func refresh_earnings_status() -> void:
	if _earn_summary_label == null or EarningsState == null:
		return
	var m_lbl := EarningsState.month_label
	if m_lbl.is_empty():
		m_lbl = EarningsState.format_month_label(EarningsState.current_month_key())
	var earned := EarningsState.filtered_total_cents(
		CompanionConfig.earnings_track_youtube, CompanionConfig.earnings_track_twitch, true
	)
	var goal_c := EarningsState.goal_cents if EarningsState.hub_connected else CompanionConfig.earnings_goal_cents
	var top := EarningsState.filtered_top_donors(
		CompanionConfig.earnings_track_youtube, CompanionConfig.earnings_track_twitch, 3, true
	)
	var top_parts: PackedStringArray = []
	for i in range(top.size()):
		var d: Dictionary = top[i]
		top_parts.append(
			"%d. %s (%s)" % [i + 1, str(d.get("username", "")), EarningsState.format_usd(int(d.get("cents", 0)))]
		)
	var donors_str := ", ".join(top_parts) if not top_parts.is_empty() else "none yet"
	var src_str := "Stream Hub connected" if EarningsState.hub_connected else "Waiting for Stream Hub"
	_earn_summary_label.text = (
		"%s: %s / %s (YT %s · TW %s · TT %s) · %s\nTop 3: %s"
		% [
			m_lbl,
			EarningsState.format_usd(earned),
			EarningsState.format_usd(goal_c),
			EarningsState.format_usd(EarningsState.youtube_cents),
			EarningsState.format_usd(EarningsState.twitch_cents),
			EarningsState.format_usd(EarningsState.tiktok_cents),
			src_str,
			donors_str,
		]
	)


func on_hub_error(code: String, message: String, ref_type: String) -> void:
	if ref_type == "earnings_action" and _earn_status_label:
		_earn_status_label.text = (
			"Hub error (%s): %s" % [code, message] if not message.is_empty() else "Hub error: %s" % code
		)


func _on_earnings_set_goal_pressed() -> void:
	var cents := clampi(int(round(float(_earn_goal_usd.value) * 100.0)), 0, 100000000)
	CompanionConfig.earnings_goal_cents = cents
	var sent := HubClient != null and HubClient.send_earnings_set_goal(cents)
	if _earn_status_label:
		_earn_status_label.text = (
			"Goal update sent to Stream Hub (%s)." % EarningsState.format_usd(cents)
			if sent
			else "Stream Hub disconnected — reconnect to update goal."
		)


func _on_earnings_reset_pressed() -> void:
	var sent := HubClient != null and HubClient.send_earnings_reset_month()
	if _earn_status_label:
		_earn_status_label.text = (
			"Month reset sent to Stream Hub."
			if sent
			else "Stream Hub disconnected — reconnect to reset month."
		)


func _on_earnings_refresh_pressed() -> void:
	if HubClient != null:
		HubClient.reconnect_now()
	if _earn_status_label:
		_earn_status_label.text = "Reconnecting to Stream Hub for fresh state_sync..."


func _on_earnings_add_manual_pressed() -> void:
	var user := _earn_manual_user.text.strip_edges()
	var plat_map := ["youtube", "twitch", "tiktok", "manual"]
	var idx := clampi(_earn_manual_plat.selected, 0, plat_map.size() - 1)
	var plat: String = plat_map[idx]
	var cents := clampi(int(round(float(_earn_manual_usd.value) * 100.0)), 1, 10000000)
	var sent := HubClient != null and HubClient.send_earnings_add_manual(user, plat, cents)
	if _earn_status_label:
		var who := user if not user.is_empty() else "Anonymous"
		_earn_status_label.text = (
			"Sent %s (%s, %s) to Stream Hub." % [EarningsState.format_usd(cents), plat.capitalize(), who]
			if sent
			else "Stream Hub disconnected — reconnect to add manual donation."
		)
	if sent:
		_earn_manual_user.text = ""


func _apply_earnings_preview_values() -> void:
	CompanionConfig.earnings_enabled = _earn_on.button_pressed
	CompanionConfig.earnings_track_youtube = _earn_track_yt.button_pressed
	CompanionConfig.earnings_track_twitch = _earn_track_tw.button_pressed
	CompanionConfig.earnings_goal_cents = clampi(int(round(float(_earn_goal_usd.value) * 100.0)), 0, 100000000)
	CompanionConfig.earnings_header_text = _earn_header_txt.text
	CompanionConfig.earnings_subtitle_text = _earn_sub_txt.text
	CompanionConfig.earnings_show_progress_bar = _earn_show_bar.button_pressed
	CompanionConfig.earnings_show_goal_text = _earn_show_goal_txt.button_pressed
	CompanionConfig.earnings_goal_text_over_bar = _earn_goal_over.button_pressed
	CompanionConfig.earnings_show_platform_breakdown = _earn_show_breakdown.button_pressed
	CompanionConfig.earnings_show_top_donors = _earn_show_donors.button_pressed
	CompanionConfig.earnings_show_donor_amounts = _earn_show_amounts.button_pressed
	CompanionConfig.earnings_show_platform_icons = _earn_show_icons.button_pressed
	CompanionConfig.earnings_hide_empty_donors = _earn_hide_empty.button_pressed
	CompanionConfig.earnings_donor_name_max_chars = clampi(int(_earn_name_max.value), 0, 32)
	CompanionConfig.earnings_zone_x_px = int((_earn_zone["x"] as SpinBox).value)
	CompanionConfig.earnings_zone_y_px = int((_earn_zone["y"] as SpinBox).value)
	CompanionConfig.earnings_zone_width_px = clampi(int((_earn_zone["w"] as SpinBox).value), 64, 1920)
	CompanionConfig.earnings_zone_height_px = clampi(int((_earn_zone["h"] as SpinBox).value), 0, 1080)
	CompanionConfig.earnings_zone_bottom_margin_px = int((_earn_zone["bm"] as SpinBox).value)
	CompanionConfig.earnings_hud_scale = clampf(float(_earn_hud_scale.value), 0.5, 4.0)
	var ec: Dictionary = _ui.read_chrome(_earn_chrome)
	CompanionConfig.earnings_chrome_style = ec["style"]
	CompanionConfig.earnings_chrome_scale = ec["scale"]
	CompanionConfig.earnings_chrome_color = ec["color"]
	CompanionConfig.earnings_chrome_orientation = ec["orientation"]
	CompanionConfig.earnings_chrome_opacity = ec["opacity"]
	CompanionConfig.earnings_padding_h_px = clampi(int(_earn_pad_h.value), 0, 64)
	CompanionConfig.earnings_padding_v_px = clampi(int(_earn_pad_v.value), 0, 64)
	CompanionConfig.earnings_line_separation_px = clampi(int(_earn_sep.value), 0, 48)
	CompanionConfig.earnings_text_align = ("center" if _earn_align.selected == 1 else "left")
	CompanionConfig.earnings_bar_height_px = clampi(int(_earn_bar_h.value), 4, 64)
	CompanionConfig.earnings_use_spd_bar_art = _earn_spd_bar.button_pressed
	CompanionConfig.earnings_bar_fill_color = _earn_bar_fill_col.color
	CompanionConfig.earnings_bar_track_color = _earn_bar_track_col.color
	CompanionConfig.earnings_header_font_size_px = clampi(int(_earn_header_fs.value), 8, 96)
	CompanionConfig.earnings_header_font_color = _earn_header_col.color
	CompanionConfig.earnings_subtitle_font_size_px = clampi(int(_earn_sub_fs.value), 8, 96)
	CompanionConfig.earnings_subtitle_font_color = _earn_sub_col.color
	CompanionConfig.earnings_goal_font_size_px = clampi(int(_earn_goal_fs.value), 8, 96)
	CompanionConfig.earnings_goal_font_color = _earn_goal_col.color
	CompanionConfig.earnings_donors_font_size_px = clampi(int(_earn_donors_fs.value), 8, 96)
	CompanionConfig.earnings_donors_font_color = _earn_donors_col.color
	CompanionConfig.earnings_text_shadow = _earn_shadow.button_pressed


func _on_earnings_preview_pin_toggled(pinned: bool) -> void:
	if pinned:
		_apply_earnings_preview_values()
	CompanionConfig.set_preview_pin("earnings", pinned)


func _on_earnings_preview_input_changed(_value: Variant) -> void:
	if _earn_preview_pin and _earn_preview_pin.button_pressed:
		_apply_earnings_preview_values()
		CompanionConfig.preview_visibility_changed.emit()
