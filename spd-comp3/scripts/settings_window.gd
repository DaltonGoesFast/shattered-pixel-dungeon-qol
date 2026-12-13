extends Window

## In-app editor for companion settings. Open with F2 or the HUD button.

const _SpdUiArt := preload("res://scripts/spd_ui_art.gd")

var _net_host: LineEdit
var _net_port: SpinBox
var _udp_port: SpinBox
var _ws_recon: SpinBox
var _http_on: CheckBox
var _http_url: LineEdit
var _http_poll: SpinBox
var _spawn_result_file: LineEdit
var _spawn_result_poll: SpinBox
var _spawn_result_icons: CheckBox
var _spend_file: LineEdit
var _spend_poll: SpinBox
var _spend_ind: CheckBox
var _spend_corner: OptionButton
var _spend_mx: SpinBox
var _spend_my: SpinBox
var _spend_label_fs: SpinBox
var _spend_pad_h: SpinBox
var _spend_pad_v: SpinBox
var _spend_chrome_style: OptionButton
var _spend_chrome_scale: SpinBox
var _spend_chrome_color: ColorPickerButton
var _spend_chrome_orientation: OptionButton
var _spend_chrome_opacity: SpinBox
var _free_url: LineEdit
var _free_poll: SpinBox
var _free_vis: CheckBox
var _free_corner: OptionButton
var _free_mx: SpinBox
var _free_my: SpinBox
var _free_pad_h: SpinBox
var _free_pad_v: SpinBox
var _free_fs: SpinBox
var _free_mw: SpinBox
var _free_chrome_style: OptionButton
var _free_chrome_scale: SpinBox
var _free_chrome_color: ColorPickerButton
var _free_chrome_orientation: OptionButton
var _free_chrome_opacity: SpinBox
var _dp_vis: CheckBox
var _dp_poll: SpinBox
var _dp_corner: OptionButton
var _dp_mx: SpinBox
var _dp_my: SpinBox
var _dp_pad_h: SpinBox
var _dp_pad_v: SpinBox
var _dp_fs: SpinBox
var _dp_color: ColorPickerButton
var _dp_chrome_style: OptionButton
var _dp_chrome_scale: SpinBox
var _dp_chrome_color: ColorPickerButton
var _dp_chrome_orientation: OptionButton
var _dp_chrome_opacity: SpinBox
var _nine_vis: CheckBox
var _nine_poll: SpinBox
var _nine_corner: OptionButton
var _nine_mx: SpinBox
var _nine_my: SpinBox
var _nine_pad_h: SpinBox
var _nine_pad_v: SpinBox
var _nine_fs: SpinBox
var _nine_color: ColorPickerButton
var _nine_chrome_style: OptionButton
var _nine_chrome_scale: SpinBox
var _nine_chrome_color: ColorPickerButton
var _nine_chrome_orientation: OptionButton
var _nine_chrome_opacity: SpinBox
var _soon_vis: CheckBox
var _soon_x: SpinBox
var _soon_y: SpinBox
var _soon_scale: SpinBox
var _vc_vis: CheckBox
var _vc_twitch: CheckBox
var _vc_youtube: CheckBox
var _vc_tiktok: CheckBox
var _vc_layout: OptionButton
var _vc_icons: CheckBox
var _vc_corner: OptionButton
var _vc_mx: SpinBox
var _vc_my: SpinBox
var _vc_pad_h: SpinBox
var _vc_pad_v: SpinBox
var _vc_fs: SpinBox
var _vc_color: ColorPickerButton
var _vc_chrome_style: OptionButton
var _vc_chrome_scale: SpinBox
var _vc_chrome_color: ColorPickerButton
var _vc_chrome_orientation: OptionButton
var _vc_chrome_opacity: SpinBox
var _vc_tw_poll: SpinBox
var _vc_tw_id: LineEdit
var _vc_tw_secret: LineEdit
var _vc_tw_channel: LineEdit
var _vc_yt_poll: SpinBox
var _vc_yt_search: SpinBox
var _vc_yt_key: LineEdit
var _vc_yt_channel: LineEdit
var _vc_tt_poll: SpinBox
var _vc_caster_url: LineEdit
var _sm_on: CheckBox
var _sm_url: LineEdit
var _sm_poll: SpinBox
var _sm_skip: CheckBox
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
var _best_on: CheckBox
var _best_url: LineEdit
var _best_poll: SpinBox
var _best_sprint: CheckBox
var _best_heat: CheckBox
var _best_hall: CheckBox
var _best_zx: SpinBox
var _best_zy: SpinBox
var _best_zw: SpinBox
var _best_zh: SpinBox
var _best_zbm: SpinBox
var _best_pad: SpinBox
var _best_bar_w: SpinBox
var _best_bar_hs: SpinBox
var _best_hud_scale: SpinBox
var _best_chrome_style: OptionButton
var _best_chrome_scale: SpinBox
var _best_chrome_color: ColorPickerButton
var _best_chrome_orientation: OptionButton
var _best_chrome_opacity: SpinBox
var _best_compact: CheckBox
var _best_zone_fs: SpinBox
var _best_header_fmt: LineEdit
var _best_chip_fs: SpinBox
var _best_chip_name_max: SpinBox
var _best_hall_name_max: SpinBox
var _best_trunc_names: CheckBox
var _best_xp_text: CheckBox
var _best_xp_over: CheckBox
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
var _audio_device: OptionButton
var _audio_volume: SpinBox
var _audio_mute: CheckBox
var _shatter_sfx_on: CheckBox
var _remote_on: CheckBox
var _remote_url: LineEdit
var _remote_poll: SpinBox
var _remote_push: CheckBox
var _remote_status: Label
var _obs_on: CheckBox
var _obs_host: LineEdit
var _obs_port: SpinBox
var _obs_pw: LineEdit
var _obs_scene: LineEdit
var _obs_main_scene: LineEdit
var _obs_log_scene: CheckBox
var _obs_recon: SpinBox
var _win_transparent: CheckBox
var _win_chroma_h: CheckBox
var _lw_bottom: SpinBox
var _lw_left: SpinBox
var _lw_left_top: SpinBox
var _lw_grad_start: SpinBox
var _lw_grad_end: SpinBox
var _lw_feather_v: SpinBox
var _lw_top: SpinBox
var _lw_top_grad_start: SpinBox
var _lw_top_grad_end: SpinBox
var _lw_top_feather_v: SpinBox

var _pending_udp: CheckBox
var _hud_status_panel: CheckBox
var _render_max_fps: SpinBox
var _aq_max: SpinBox
var _hold: SpinBox
var _fade_in: SpinBox
var _fade_out: SpinBox
var _hold_free: SpinBox
var _fade_in_free: SpinBox
var _fade_out_free: SpinBox
var _ping_alerts: CheckBox
var _fail_alerts: CheckBox
var _az_x: SpinBox
var _az_y: SpinBox
var _az_w: SpinBox
var _az_h: SpinBox
var _az_bm: SpinBox
var _ata: OptionButton
var _alert_title_fs: SpinBox
var _alert_subtitle_fs: SpinBox
var _alert_pad_h: SpinBox
var _alert_pad_v: SpinBox
var _alert_icon_sz: SpinBox
var _alert_chrome_style: OptionButton
var _alert_chrome_scale: SpinBox
var _alert_chrome_color: ColorPickerButton
var _alert_chrome_orientation: OptionButton
var _alert_chrome_opacity: SpinBox
var _mob_idle_fps: SpinBox
var _custom_alerts_on: CheckBox
var _custom_alerts_interval: SpinBox
var _custom_alerts_hold: SpinBox
var _custom_alerts_draft: Array = []
var _custom_alerts_pick: OptionButton
var _custom_alerts_editor_host: VBoxContainer
var _custom_alerts_count_label: Label
var _custom_alerts_selected_index: int = 0
var _custom_alerts_editor: Dictionary = {}
var _alert_preview_pin: CheckBox
var _tip_preview_pin: CheckBox
var _paid_on: CheckBox
var _paid_qmax: SpinBox
var _paid_ttl: SpinBox
var _paid_fade_in: SpinBox
var _paid_fade_out: SpinBox
var _paid_zx: SpinBox
var _paid_zy: SpinBox
var _paid_zw: SpinBox
var _paid_zh: SpinBox
var _paid_zbm: SpinBox
var _paid_chrome_style: OptionButton
var _paid_chrome_scale: SpinBox
var _paid_chrome_color: ColorPickerButton
var _paid_chrome_orientation: OptionButton
var _paid_chrome_opacity: SpinBox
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
var _paid_superchat: CheckBox
var _paid_gifted: CheckBox
var _paid_sub: CheckBox
var _paid_highlight: CheckBox
var _paid_preview_kind: OptionButton
var _paid_preview_pin: CheckBox

var _first_words_on: CheckBox
var _first_words_qmax: SpinBox
var _first_words_ttl: SpinBox
var _first_words_fade_in: SpinBox
var _first_words_fade_out: SpinBox
var _first_words_zx: SpinBox
var _first_words_zy: SpinBox
var _first_words_zw: SpinBox
var _first_words_zh: SpinBox
var _first_words_zbm: SpinBox
var _first_words_chrome_style: OptionButton
var _first_words_chrome_scale: SpinBox
var _first_words_chrome_color: ColorPickerButton
var _first_words_chrome_orientation: OptionButton
var _first_words_chrome_opacity: SpinBox
var _first_words_font_size: SpinBox
var _first_words_font_color: ColorPickerButton
var _first_words_shadow: CheckBox
var _first_words_pad_h: SpinBox
var _first_words_pad_v: SpinBox
var _first_words_align: OptionButton
var _first_words_pop_scale: CheckBox
var _first_words_preview_kind: OptionButton
var _first_words_preview_pin: CheckBox

var _id_on: CheckBox
var _iz_x: SpinBox
var _iz_y: SpinBox
var _iz_w: SpinBox
var _iz_h: SpinBox
var _iz_bm: SpinBox
var _id_cw: SpinBox
var _id_ch: SpinBox
var _id_pad: SpinBox
var _id_iconf: SpinBox
var _id_flow: SpinBox
var _id_block: SpinBox
var _icon_cell_bg: ColorPickerButton

var _nav: ItemList
var _page_host: Control
var _pages: Array = []
var _preview_test_tokens: Dictionary = {}
## Draft list edited in Settings before Apply (Array of Dictionary).
var _chrome_draft: Array = []
## Active chrome box editor widgets (0–1 entries).
var _chrome_editors: Array = []
var _chrome_mgmt_sc: ScrollContainer
var _chrome_count_label: Label
var _chrome_box_pick: OptionButton
var _chrome_editor_host: VBoxContainer
var _chrome_selected_index: int = 0
var _ui_panels_nav_index: int = -1
## Which layout profile the UI panels chrome editor edits: 0 = Main, 1 = Vertical.
var _chrome_layout_profile_idx: int = 0
var _chrome_layout_pick: OptionButton
## Scene gate checkboxes: "h|key|pause" / "v|key|main" → CheckBox.
var _scene_gate_cbs: Dictionary = {}

## Vertical companion window page controls.
var _vert_enabled: CheckBox
var _vert_show_live: CheckBox
var _vert_show_title: CheckBox
var _vert_show_chrome: CheckBox
var _vert_show_id: CheckBox
var _vert_show_alerts: CheckBox
var _vert_show_tips: CheckBox
var _vert_show_paid: CheckBox
var _vert_show_first_words: CheckBox
var _vert_show_bestiary: CheckBox
var _vert_show_march: CheckBox
var _vert_show_spend: CheckBox
var _vert_hide_spend_off: CheckBox
var _vert_show_free: CheckBox
var _vert_show_double: CheckBox
var _vert_show_nine: CheckBox
var _vert_show_viewers: CheckBox
var _vert_show_soon: CheckBox
var _vsoon_x: SpinBox
var _vsoon_y: SpinBox
var _vsoon_scale: SpinBox
var _vaz_x: SpinBox
var _vaz_y: SpinBox
var _vaz_w: SpinBox
var _vaz_h: SpinBox
var _vaz_bm: SpinBox
var _viz_x: SpinBox
var _viz_y: SpinBox
var _viz_w: SpinBox
var _viz_h: SpinBox
var _viz_bm: SpinBox
var _vbz_x: SpinBox
var _vbz_y: SpinBox
var _vbz_w: SpinBox
var _vbz_h: SpinBox
var _vbz_bm: SpinBox
var _vpz_x: SpinBox
var _vpz_y: SpinBox
var _vpz_w: SpinBox
var _vpz_h: SpinBox
var _vpz_bm: SpinBox
var _vfwz_x: SpinBox
var _vfwz_y: SpinBox
var _vfwz_w: SpinBox
var _vfwz_h: SpinBox
var _vfwz_bm: SpinBox
var _vlw_bottom: SpinBox
var _vlw_left: SpinBox
var _vlw_left_top: SpinBox
var _vlw_grad_start: SpinBox
var _vlw_grad_end: SpinBox
var _vlw_feather_v: SpinBox
var _vlw_top: SpinBox
var _vlw_top_grad_start: SpinBox
var _vlw_top_grad_end: SpinBox
var _vlw_top_feather_v: SpinBox
var _vspend_corner: OptionButton
var _vspend_mx: SpinBox
var _vspend_my: SpinBox
var _vfree_corner: OptionButton
var _vfree_mx: SpinBox
var _vfree_my: SpinBox
var _vdp_corner: OptionButton
var _vdp_mx: SpinBox
var _vdp_my: SpinBox
var _vnine_corner: OptionButton
var _vnine_mx: SpinBox
var _vnine_my: SpinBox
var _vviewers_corner: OptionButton
var _vviewers_mx: SpinBox
var _vviewers_my: SpinBox
var _talents_vis: CheckBox
var _talents_pin_preview: CheckBox
var _talents_corner: OptionButton
var _talents_mx: SpinBox
var _talents_my: SpinBox
var _talents_scale: SpinBox
var _talents_h_sep: SpinBox
var _talents_v_sep: SpinBox
var _talents_pad_h: SpinBox
var _talents_pad_v: SpinBox
var _talents_chrome_style: OptionButton
var _talents_chrome_scale: SpinBox
var _talents_chrome_color: ColorPickerButton
var _talents_chrome_orientation: OptionButton
var _talents_chrome_opacity: SpinBox
var _vert_show_talents: CheckBox
var _vtalents_corner: OptionButton
var _vtalents_mx: SpinBox
var _vtalents_my: SpinBox

var _vert_show_earnings: CheckBox
var _vez_x: SpinBox
var _vez_y: SpinBox
var _vez_w: SpinBox
var _vez_h: SpinBox
var _vez_bm: SpinBox

## Monthly earnings widget page controls.
var _earn_summary_label: Label
var _earn_status_label: Label
var _earn_goal_usd: SpinBox
var _earn_manual_user: LineEdit
var _earn_manual_plat: OptionButton
var _earn_manual_usd: SpinBox
var _earn_on: CheckBox
var _earn_track_yt: CheckBox
var _earn_track_tw: CheckBox
var _earn_url: LineEdit
var _earn_poll: SpinBox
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
var _earn_zx: SpinBox
var _earn_zy: SpinBox
var _earn_zw: SpinBox
var _earn_zh: SpinBox
var _earn_zbm: SpinBox
var _earn_hud_scale: SpinBox
var _earn_chrome_style: OptionButton
var _earn_chrome_scale: SpinBox
var _earn_chrome_color: ColorPickerButton
var _earn_chrome_orientation: OptionButton
var _earn_chrome_opacity: SpinBox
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


func _ready() -> void:
	title = "SPD Companion — settings"
	if "force_native" in self:
		set("force_native", true)
	transient = false
	exclusive = false
	min_size = Vector2i(720, 480)
	initial_position = Window.WINDOW_INITIAL_POSITION_CENTER_MAIN_WINDOW_SCREEN
	close_requested.connect(_on_close_requested)
	visibility_changed.connect(_on_visibility_changed)
	_apply_saved_window_size()
	_build_ui()
	if CompanionSettingsPollService != null:
		CompanionSettingsPollService.applied.connect(func(_r: int) -> void: _refresh_remote_status())
		CompanionSettingsPollService.pushed.connect(func(_r: int) -> void: _refresh_remote_status())
	if EarningsState != null and not EarningsState.state_changed.is_connected(_refresh_earnings_status):
		EarningsState.state_changed.connect(_refresh_earnings_status)
	if not CompanionConfig.profiles_changed.is_connected(_on_profiles_changed):
		CompanionConfig.profiles_changed.connect(_on_profiles_changed)
	_refresh_earnings_status()


func _on_close_requested() -> void:
	_remember_window_size()
	hide()


func _on_visibility_changed() -> void:
	if visible:
		_apply_saved_window_size()
		_sync_from_config()
	else:
		_remember_window_size()


func _apply_saved_window_size() -> void:
	var w := clampi(CompanionConfig.settings_window_width_px, min_size.x, 3840)
	var h := clampi(CompanionConfig.settings_window_height_px, min_size.y, 2160)
	size = Vector2i(w, h)


func _remember_window_size() -> void:
	if size.x < min_size.x or size.y < min_size.y:
		return
	if (
		CompanionConfig.settings_window_width_px == size.x
		and CompanionConfig.settings_window_height_px == size.y
	):
		return
	CompanionConfig.settings_window_width_px = size.x
	CompanionConfig.settings_window_height_px = size.y
	CompanionConfig.save_settings_quiet()


func _build_ui() -> void:
	var margin := MarginContainer.new()
	margin.name = "MarginRoot"
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	margin.add_theme_constant_override("margin_left", 12)
	margin.add_theme_constant_override("margin_top", 12)
	margin.add_theme_constant_override("margin_right", 12)
	margin.add_theme_constant_override("margin_bottom", 12)
	add_child(margin)

	var outer := VBoxContainer.new()
	outer.name = "VBoxOuter"
	outer.add_theme_constant_override("separation", 8)
	margin.add_child(outer)

	var body := HBoxContainer.new()
	body.size_flags_vertical = Control.SIZE_EXPAND_FILL
	body.add_theme_constant_override("separation", 12)
	body.custom_minimum_size = Vector2(0, 520)
	outer.add_child(body)

	_nav = ItemList.new()
	_nav.custom_minimum_size = Vector2(188, 0)
	_nav.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_nav.select_mode = ItemList.SELECT_SINGLE
	_nav.allow_reselect = true
	_nav.item_selected.connect(_on_nav_selected)
	body.add_child(_nav)

	_page_host = Control.new()
	_page_host.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_page_host.size_flags_vertical = Control.SIZE_EXPAND_FILL
	body.add_child(_page_host)
	_pages.clear()

	_build_profiles_page()

	# --- Connection: live links to game + companion transport ---
	var conn_sc := _make_scroll_vbox()
	_add_settings_page("Connection", conn_sc)

	_net_host = _line()
	_net_port = _spin_i(1, 65535)
	_udp_port = _spin_i(1, 65535)
	_ws_recon = _spin_f(0.25, 120.0, 0.25)
	_http_on = CheckBox.new()
	_http_url = _line()
	_http_poll = _spin_f(0.25, 60.0, 0.25)
	_hud_status_panel = CheckBox.new()
	_render_max_fps = _spin_i(0, 480)
	_add_section_header(conn_sc, "Game & Streamer.bot")
	_add_rows(
		conn_sc,
		[
			["Game WebSocket host", _net_host],
			["Game WebSocket port", _net_port],
			["Streamer.bot UDP port", _udp_port],
			["WS reconnect interval (sec)", _ws_recon],
		]
	)
	_add_section_header(conn_sc, "HTTP fallback")
	_add_rows(
		conn_sc,
		[
			["HTTP fallback when WS down", _http_on],
			["HTTP fallback URL", _http_url],
			["HTTP poll interval (sec)", _http_poll],
		]
	)
	_add_section_header(conn_sc, "Display")
	_add_rows(
		conn_sc,
		[
			["Show connection status panel (F3 toggles)", _hud_status_panel],
			["Max FPS cap (0 = unlimited; 30–60 lowers GPU)", _render_max_fps],
		]
	)

	# --- Hooks: optional filesystem signals from Streamer.bot / tooling ---
	var hooks_sc := _make_scroll_vbox()
	_add_settings_page("File hooks", hooks_sc)

	_spawn_result_file = _line()
	_spawn_result_poll = _spin_f(0.05, 2.0, 0.05)
	_spawn_result_icons = CheckBox.new()
	_spend_file = _line()
	_spend_poll = _spin_f(0.05, 2.0, 0.05)
	_add_section_header(hooks_sc, "spawn_result")
	_add_rows(
		hooks_sc,
		[
			["spawn_result.txt path (optional)", _spawn_result_file],
			["spawn_result poll interval (sec)", _spawn_result_poll],
			["Use spawn_result middle field for scroll icon", _spawn_result_icons],
		]
	)
	_add_section_header(hooks_sc, "Chat spend lock file")
	_add_rows(
		hooks_sc,
		[
			["spend_disabled.txt path (chat spend ON/OFF)", _spend_file],
			["spend lock poll interval (sec)", _spend_poll],
		]
	)

	# --- Chat spend: on-screen indicator layout ---
	var spend_sc := _make_scroll_vbox()
	_add_settings_page("Chat spend", spend_sc)

	_spend_ind = CheckBox.new()
	_spend_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_spend_mx = _spin_i(0, 4000)
	_spend_my = _spin_i(0, 4000)
	_spend_label_fs = _spin_i(8, 64)
	_spend_pad_h = _spin_i(0, 64)
	_spend_pad_v = _spin_i(0, 64)
	_spend_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_spend_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_spend_chrome_color = _chrome_color_picker()
	_spend_chrome_orientation = _chrome_orientation_opt()
	_spend_chrome_opacity = _chrome_opacity_spin()
	_add_section_header(spend_sc, "Indicator")
	_add_rows(
		spend_sc,
		[
			["Show on-screen Chat spend indicator", _spend_ind],
			["Panel corner", _spend_corner],
			["Margin X (px from edge)", _spend_mx],
			["Margin Y (px from edge)", _spend_my],
		]
	)
	_add_section_header(spend_sc, "Look")
	_add_rows(
		spend_sc,
		[
			["Label font size (px)", _spend_label_fs],
			["Padding horizontal (px)", _spend_pad_h],
			["Padding vertical (px)", _spend_pad_v],
			["Chrome style", _spend_chrome_style],
			["Chrome scale (border)", _spend_chrome_scale],
			["Chrome color", _spend_chrome_color],
			["Chrome orientation", _spend_chrome_orientation],
			["Chrome opacity", _spend_chrome_opacity],
		]
	)

	# --- Timed free promos (Lastest UI /api/points-config → free_until) ---
	var free_sc := _make_scroll_vbox()
	_add_settings_page("Free promos", free_sc)

	_free_url = _line()
	_free_poll = _spin_f(0.5, 120.0, 0.5)
	_free_vis = CheckBox.new()
	_free_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_free_mx = _spin_i(0, 4000)
	_free_my = _spin_i(0, 4000)
	_free_pad_h = _spin_i(0, 64)
	_free_pad_v = _spin_i(0, 64)
	_free_fs = _spin_i(8, 36)
	_free_mw = _spin_i(160, 1600)
	_free_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_free_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_free_chrome_color = _chrome_color_picker()
	_free_chrome_orientation = _chrome_orientation_opt()
	_free_chrome_opacity = _chrome_opacity_spin()
	_add_section_header(free_sc, "Polling")
	_add_rows(
		free_sc,
		[
			["Points config URL (free_until JSON)", _free_url],
			["Poll interval (sec)", _free_poll],
			["Show panel when any promo is active", _free_vis],
		]
	)
	_add_section_header(free_sc, "Panel layout")
	_add_rows(
		free_sc,
		[
			["Panel corner", _free_corner],
			["Margin X (px)", _free_mx],
			["Margin Y (px)", _free_my],
			["Padding horizontal (px)", _free_pad_h],
			["Padding vertical (px)", _free_pad_v],
			["Font size (px)", _free_fs],
			["Max panel width (px)", _free_mw],
			["Chrome style", _free_chrome_style],
			["Chrome scale (border)", _free_chrome_scale],
			["Chrome color", _free_chrome_color],
			["Chrome orientation", _free_chrome_orientation],
			["Chrome opacity", _free_chrome_opacity],
		]
	)
	_dp_vis = CheckBox.new()
	_dp_poll = _spin_f(0.5, 120.0, 0.5)
	_dp_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_dp_mx = _spin_i(0, 4000)
	_dp_my = _spin_i(0, 4000)
	_dp_pad_h = _spin_i(0, 64)
	_dp_pad_v = _spin_i(0, 64)
	_dp_fs = _spin_i(8, 48)
	_dp_color = _color_picker()
	_dp_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_dp_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_dp_chrome_color = _chrome_color_picker()
	_dp_chrome_orientation = _chrome_orientation_opt()
	_dp_chrome_opacity = _chrome_opacity_spin()
	_add_section_header(free_sc, "Global 2x points (!doublepoints / !fard)")
	_add_rows(
		free_sc,
		[
			["Show panel while 2x is active", _dp_vis],
			["Poll interval (sec)", _dp_poll],
			["Panel corner", _dp_corner],
			["Margin X (px)", _dp_mx],
			["Margin Y (px)", _dp_my],
			["Padding horizontal (px)", _dp_pad_h],
			["Padding vertical (px)", _dp_pad_v],
			["Font size (px)", _dp_fs],
			["Font color", _dp_color],
			["Chrome style", _dp_chrome_style],
			["Chrome scale (border)", _dp_chrome_scale],
			["Chrome color", _dp_chrome_color],
			["Chrome orientation", _dp_chrome_orientation],
			["Chrome opacity", _dp_chrome_opacity],
		]
	)
	_nine_vis = CheckBox.new()
	_nine_poll = _spin_f(0.5, 120.0, 0.5)
	_nine_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_nine_mx = _spin_i(0, 4000)
	_nine_my = _spin_i(0, 4000)
	_nine_pad_h = _spin_i(0, 64)
	_nine_pad_v = _spin_i(0, 64)
	_nine_fs = _spin_i(8, 48)
	_nine_color = _color_picker()
	_nine_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_nine_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_nine_chrome_color = _chrome_color_picker()
	_nine_chrome_orientation = _chrome_orientation_opt()
	_nine_chrome_opacity = _chrome_opacity_spin()
	_add_section_header(free_sc, "9-challenge deaths")
	_add_rows(
		free_sc,
		[
			["Always show career count", _nine_vis],
			["Poll interval (sec)", _nine_poll],
			["Panel corner", _nine_corner],
			["Margin X (px)", _nine_mx],
			["Margin Y (px)", _nine_my],
			["Padding horizontal (px)", _nine_pad_h],
			["Padding vertical (px)", _nine_pad_v],
			["Font size (px)", _nine_fs],
			["Font color", _nine_color],
			["Chrome style", _nine_chrome_style],
			["Chrome scale (border)", _nine_chrome_scale],
			["Chrome color", _nine_chrome_color],
			["Chrome orientation", _nine_chrome_orientation],
			["Chrome opacity", _nine_chrome_opacity],
		]
	)

	var soon_sc := _make_scroll_vbox()
	_add_settings_page("Starting soon", soon_sc)
	_soon_vis = CheckBox.new()
	_soon_x = _spin_i(-2000, 4000)
	_soon_y = _spin_i(-2000, 4000)
	_soon_scale = _spin_f(0.25, 12.0, 0.05)
	var soon_note := _section_note()
	soon_note.text = (
		"soon.png + pulsing soonglow, with title flames on each side. "
		+ "X/Y is the top-left of the banner. Stream Deck uses C06 target starting_soon."
	)
	soon_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(soon_sc.get_node("InnerVBox") as VBoxContainer).add_child(soon_note)
	_add_section_header(soon_sc, "Starting soon banner")
	_add_rows(
		soon_sc,
		[
			["Show banner", _soon_vis],
			["Position X (px)", _soon_x],
			["Position Y (px)", _soon_y],
			["Scale", _soon_scale],
		]
	)

	# --- Concurrent viewer counts (platform APIs + Casterlabs) ---
	var vc_sc := _make_scroll_vbox()
	_add_settings_page("Viewer counts", vc_sc)
	_vc_vis = CheckBox.new()
	_vc_twitch = CheckBox.new()
	_vc_youtube = CheckBox.new()
	_vc_tiktok = CheckBox.new()
	_vc_layout = _opt(PackedStringArray(["Row", "Stack", "Total"]))
	_vc_icons = CheckBox.new()
	_vc_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vc_mx = _spin_i(0, 4000)
	_vc_my = _spin_i(0, 4000)
	_vc_pad_h = _spin_i(0, 64)
	_vc_pad_v = _spin_i(0, 64)
	_vc_fs = _spin_i(8, 64)
	_vc_color = _color_picker()
	_vc_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_vc_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_vc_chrome_color = _chrome_color_picker()
	_vc_chrome_orientation = _chrome_orientation_opt()
	_vc_chrome_opacity = _chrome_opacity_spin()
	_vc_tw_poll = _spin_f(5.0, 300.0, 1.0)
	_vc_tw_id = _line()
	_vc_tw_secret = _line()
	_vc_tw_secret.secret = true
	_vc_tw_channel = _line()
	_vc_yt_poll = _spin_f(60.0, 600.0, 5.0)
	_vc_yt_search = _spin_f(60.0, 1800.0, 30.0)
	_vc_yt_key = _line()
	_vc_yt_key.secret = true
	_vc_yt_channel = _line()
	_vc_tt_poll = _spin_f(5.0, 300.0, 1.0)
	_vc_caster_url = _line()
	_vc_caster_url.secret = true
	var vc_note := _section_note()
	vc_note.text = (
		"Casterlabs must be running. Paste the TikTok-only Viewers Count browser-source URL; "
		+ "its authorization stays in local companion_settings.cfg and is not remote-synced. "
		+ "A * after a count means the last good value is stale."
	)
	vc_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(vc_sc.get_node("InnerVBox") as VBoxContainer).add_child(vc_note)
	_add_section_header(vc_sc, "Display")
	_add_rows(
		vc_sc,
		[
			["Show viewer-count panel", _vc_vis],
			["Show Twitch", _vc_twitch],
			["Show YouTube", _vc_youtube],
			["Show TikTok", _vc_tiktok],
			["Layout", _vc_layout],
			["Show platform badges", _vc_icons],
			["Panel corner", _vc_corner],
			["Margin X (px)", _vc_mx],
			["Margin Y (px)", _vc_my],
			["Padding horizontal (px)", _vc_pad_h],
			["Padding vertical (px)", _vc_pad_v],
			["Font size (px)", _vc_fs],
			["Font color", _vc_color],
			["Chrome style", _vc_chrome_style],
			["Chrome scale (border)", _vc_chrome_scale],
			["Chrome color", _vc_chrome_color],
			["Chrome orientation", _vc_chrome_orientation],
			["Chrome opacity", _vc_chrome_opacity],
		]
	)
	_add_section_header(vc_sc, "Twitch Helix")
	_add_rows(
		vc_sc,
		[
			["Poll interval (sec)", _vc_tw_poll],
			["Client ID", _vc_tw_id],
			["Client secret", _vc_tw_secret],
			["Channel login", _vc_tw_channel],
		]
	)
	_add_section_header(vc_sc, "YouTube Data API")
	_add_rows(
		vc_sc,
		[
			["Viewer poll interval (sec)", _vc_yt_poll],
			["Live-stream search interval (sec)", _vc_yt_search],
			["API key", _vc_yt_key],
			["Channel ID", _vc_yt_channel],
		]
	)
	_add_section_header(vc_sc, "TikTok via Casterlabs")
	_add_rows(
		vc_sc,
		[
			["Reconnect interval (sec)", _vc_tt_poll],
			["TikTok-only browser-source URL", _vc_caster_url],
		]
	)

	# --- Summon march (!summon chat overlay from Lastest UI) ---
	var sm_sc := _make_scroll_vbox()
	_add_settings_page("Summon march", sm_sc)

	_sm_on = CheckBox.new()
	_sm_url = _line()
	_sm_poll = _spin_f(0.15, 5.0, 0.05)
	_sm_skip = CheckBox.new()
	_sm_duration = _spin_f(1.0, 30.0, 0.5)
	_sm_max = _spin_i(1, 32)
	_sm_lane_y_min = _spin_f(0.05, 0.95, 0.01)
	_sm_lane_y_max = _spin_f(0.05, 0.95, 0.01)
	_sm_lane_spacing = _spin_i(8, 200)
	_sm_edge_margin = _spin_i(16, 400)
	_sm_sprite_sz = _spin_i(16, 256)
	_sm_mob_fps = _spin_f(0.5, 30.0, 0.5)
	_sm_show_user = CheckBox.new()
	_sm_user_center = CheckBox.new()
	_sm_user_fs = _spin_i(6, 48)
	_sm_user_color = _color_picker()
	_sm_user_ox = _spin_i(-400, 400)
	_sm_user_oy = _spin_i(-400, 400)
	_sm_show_monster = CheckBox.new()
	_sm_monster_fs = _spin_i(6, 48)
	_sm_monster_color = _color_picker()
	_sm_monster_ox = _spin_i(-400, 400)
	_sm_monster_oy = _spin_i(-400, 400)
	_sm_crown_scale = _spin_f(1.0, 3.0, 0.05)
	_sm_crown_mob_mod = _color_picker()
	_sm_crown_glow_on = CheckBox.new()
	_sm_crown_glow_color = _color_picker()
	_sm_crown_glow_rays = _spin_i(3, 16)
	_sm_crown_glow_spin = _spin_f(0.0, 720.0, 5.0)
	_sm_crown_glow_rad = _spin_f(0.25, 3.0, 0.05)
	_sm_crown_show = CheckBox.new()
	_sm_crown_sz = _spin_f(0.1, 3.0, 0.05)
	_sm_crown_oy = _spin_f(-1.5, 1.5, 0.02)
	_sm_crown_mod = _color_picker()
	_sm_crown_user_color = _color_picker()
	_sm_crown_user_fs = _spin_i(0, 72)
	_sm_crown_star = CheckBox.new()
	_add_section_header(sm_sc, "Polling")
	_add_rows(
		sm_sc,
		[
			["Enable summon march polling", _sm_on],
			["Server base URL", _sm_url],
			["Poll interval (sec)", _sm_poll],
			["Skip events queued before app start", _sm_skip],
		]
	)
	_add_section_header(sm_sc, "March timing")
	_add_rows(
		sm_sc,
		[
			["March duration (sec)", _sm_duration],
			["Max concurrent marches", _sm_max],
		]
	)
	_add_section_header(sm_sc, "Lanes")
	_add_rows(
		sm_sc,
		[
			["Lane Y min (0=top, 1=bottom)", _sm_lane_y_min],
			["Lane Y max (0=top, 1=bottom)", _sm_lane_y_max],
			["Vertical march lane spacing (px)", _sm_lane_spacing],
			["Off-screen edge margin (px)", _sm_edge_margin],
		]
	)
	_add_section_header(sm_sc, "Monster sprite")
	_add_rows(
		sm_sc,
		[
			["Monster sprite size (px)", _sm_sprite_sz],
			["Mob walk animation (FPS)", _sm_mob_fps],
		]
	)
	_add_section_header(sm_sc, "Username label")
	_add_rows(
		sm_sc,
		[
			["Show username label", _sm_show_user],
			["Center username under sprite", _sm_user_center],
			["Username font size (px)", _sm_user_fs],
			["Username color", _sm_user_color],
			["Username offset X (px)", _sm_user_ox],
			["Username offset Y (px)", _sm_user_oy],
		]
	)
	_add_section_header(sm_sc, "Monster name label")
	_add_rows(
		sm_sc,
		[
			["Show monster name label", _sm_show_monster],
			["Monster name font size (px)", _sm_monster_fs],
			["Monster name color", _sm_monster_color],
			["Monster name offset X (px)", _sm_monster_ox],
			["Monster name offset Y (px)", _sm_monster_oy],
		]
	)
	_add_section_header(sm_sc, "Leader glow")
	_add_rows(
		sm_sc,
		[
			["Leader sprite scale", _sm_crown_scale],
			["Leader mob tint", _sm_crown_mob_mod],
			["Show leader glow (yellow / silver / bronze / red heat)", _sm_crown_glow_on],
			["Glow ray count", _sm_crown_glow_rays],
			["Glow spin (deg/sec)", _sm_crown_glow_spin],
			["Glow radius scale", _sm_crown_glow_rad],
		]
	)
	_add_section_header(sm_sc, "Crown badge")
	_add_rows(
		sm_sc,
		[
			["Show heat / gold / silver / bronze crown", _sm_crown_show],
			["Crown size (vs sprite)", _sm_crown_sz],
			["Crown Y offset (fraction)", _sm_crown_oy],
		]
	)
	_add_section_header(sm_sc, "Leader username")
	_add_rows(
		sm_sc,
		[
			["Leader username color", _sm_crown_user_color],
			["Leader username font (0=same)", _sm_crown_user_fs],
			["★ prefix on leader username", _sm_crown_star],
		]
	)

	# --- Bestiary (exp bar / sprint / heat HUD) ---
	var best_sc := _make_scroll_vbox()
	_add_settings_page("Bestiary", best_sc)

	_best_on = CheckBox.new()
	_best_url = _line()
	_best_poll = _spin_f(0.25, 10.0, 0.05)
	_best_sprint = CheckBox.new()
	_best_heat = CheckBox.new()
	_best_hall = CheckBox.new()
	_best_zx = _spin_i(0, 4000)
	_best_zy = _spin_i(0, 4000)
	_best_zw = _spin_i(64, 1200)
	_best_zh = _spin_i(0, 800)
	_best_zbm = _spin_i(0, 400)
	_best_pad = _spin_i(0, 64)
	_best_bar_w = _spin_i(64, 1600)
	_best_bar_hs = _spin_f(0.5, 4.0, 0.1)
	_best_hud_scale = _spin_f(0.5, 4.0, 0.05)
	_best_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_best_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_best_chrome_color = _chrome_color_picker()
	_best_chrome_orientation = _chrome_orientation_opt()
	_best_chrome_opacity = _chrome_opacity_spin()
	_best_compact = CheckBox.new()
	_best_zone_fs = _spin_i(8, 96)
	_best_header_fmt = _line()
	_best_chip_fs = _spin_i(8, 96)
	_best_chip_name_max = _spin_i(0, 32)
	_best_hall_name_max = _spin_i(0, 32)
	_best_trunc_names = CheckBox.new()
	_best_xp_text = CheckBox.new()
	_best_xp_over = CheckBox.new()
	_best_banner_sec = _spin_f(0.5, 15.0, 0.25)
	_best_banner_scale = _spin_f(0.25, 8.0, 0.05)
	_best_banner_fs = _spin_i(8, 96)
	_best_zone_color = _color_picker()
	_best_xp_color = _color_picker()
	_best_sprint_color = _color_picker()
	_best_heat_color = _color_picker()
	_best_hall_color = _color_picker()
	_best_banner_color = _color_picker()
	_best_pip_claimed_color = _color_picker()
	_best_pip_unclaimed_color = _color_picker()
	_add_section_header(best_sc, "Polling")
	_add_rows(
		best_sc,
		[
			["Enable Bestiary HUD", _best_on],
			["Server base URL", _best_url],
			["Poll interval (sec)", _best_poll],
		]
	)
	_add_section_header(best_sc, "Leader chips")
	_add_rows(
		best_sc,
		[
			["Show sprint leader chip", _best_sprint],
			["Show heat leader chip", _best_heat],
			["Show hall of fame strip", _best_hall],
		]
	)
	_add_section_header(best_sc, "Zone & scale")
	_add_rows(
		best_sc,
		[
			["HUD zone X (px)", _best_zx],
			["HUD zone Y (px)", _best_zy],
			["HUD zone width (px) — panel width", _best_zw],
			["HUD zone height (px, 0=fit content)", _best_zh],
			["Bottom margin from canvas edge (px)", _best_zbm],
			["Panel inner padding (px)", _best_pad],
			["HUD overall scale", _best_hud_scale],
			["Chrome style", _best_chrome_style],
			["Chrome scale (border only)", _best_chrome_scale],
			["Chrome color", _best_chrome_color],
			["Chrome orientation", _best_chrome_orientation],
			["Chrome opacity", _best_chrome_opacity],
		]
	)
	_add_section_header(best_sc, "Exp bar")
	_add_rows(
		best_sc,
		[
			["Exp bar width (px; panel uses zone width)", _best_bar_w],
			["Exp bar height scale", _best_bar_hs],
			["Use compact StatusPane exp art", _best_compact],
			["Show XP fraction text", _best_xp_text],
			["XP fraction over exp bar", _best_xp_over],
			["XP fraction font color", _best_xp_color],
			["Shatter pip claimed color", _best_pip_claimed_color],
			["Shatter pip unclaimed color", _best_pip_unclaimed_color],
		]
	)
	_add_section_header(best_sc, "Labels & colors")
	_add_rows(
		best_sc,
		[
			["Header text ({level} {zone})", _best_header_fmt],
			["Zone label font size (px)", _best_zone_fs],
			["Zone label font color", _best_zone_color],
			["Sprint/heat/hall font size (px)", _best_chip_fs],
			["Sprint font color", _best_sprint_color],
			["Heat font color", _best_heat_color],
			["Hall of fame font color", _best_hall_color],
			["Truncate long usernames", _best_trunc_names],
			["Sprint/heat name max chars (0=off)", _best_chip_name_max],
			["Hall name max chars (0=off)", _best_hall_name_max],
		]
	)
	_add_section_header(best_sc, "Level-up banner")
	_add_rows(
		best_sc,
		[
			["Level-up banner duration (sec)", _best_banner_sec],
			["Level-up banner image scale", _best_banner_scale],
			["Level-up banner text size (px)", _best_banner_fs],
			["Level-up banner text color", _best_banner_color],
		]
	)

	# --- Audio (device local; volume/mute remote) ---
	var audio_sc := _make_scroll_vbox()
	_add_settings_page("Audio", audio_sc)
	_audio_device = OptionButton.new()
	_audio_device.custom_minimum_size = Vector2(280, 0)
	_audio_volume = _spin_f(0.0, 1.5, 0.05)
	_audio_mute = CheckBox.new()
	_shatter_sfx_on = CheckBox.new()
	_add_section_header(audio_sc, "Output")
	var audio_note := _section_note()
	audio_note.text = (
		"Pick the Windows playback device that matches your stream SFX bus (interface 3/4). "
		+ "Device stays on this PC only; volume/mute sync via /points-config Companion."
	)
	(audio_sc.get_node("InnerVBox") as VBoxContainer).add_child(audio_note)
	_add_rows(
		audio_sc,
		[
			["Playback device", _audio_device],
			["Master volume (0–1.5)", _audio_volume],
			["Mute", _audio_mute],
			["Shatter Event SFX", _shatter_sfx_on],
		]
	)
	var audio_btns := HBoxContainer.new()
	audio_btns.add_theme_constant_override("separation", 8)
	var refresh_dev := Button.new()
	refresh_dev.text = "Refresh devices"
	refresh_dev.pressed.connect(_refresh_audio_devices)
	var test_sfx := Button.new()
	test_sfx.text = "Test shatter SFX"
	test_sfx.pressed.connect(_on_test_shatter_sfx)
	audio_btns.add_child(refresh_dev)
	audio_btns.add_child(test_sfx)
	(audio_sc.get_node("InnerVBox") as VBoxContainer).add_child(audio_btns)

	# --- Remote settings (Flask /points-config companion section) ---
	var remote_sc := _make_scroll_vbox()
	_add_settings_page("Remote", remote_sc)
	_remote_on = CheckBox.new()
	_remote_url = _line()
	_remote_poll = _spin_f(0.5, 60.0, 0.5)
	_remote_push = CheckBox.new()
	_remote_status = Label.new()
	_remote_status.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_add_section_header(remote_sc, "Flask companion settings")
	var remote_note := _section_note()
	remote_note.text = (
		"When poll is on, HTML (/points-config → Companion) is the day-to-day editor. "
		+ "Upload once to seed Flask, then leave Push on Apply off so HTML wins. "
		+ "Does not sync OBS password or file paths."
	)
	(remote_sc.get_node("InnerVBox") as VBoxContainer).add_child(remote_note)
	_add_rows(
		remote_sc,
		[
			["Enable remote settings poll", _remote_on],
			["Base URL (Flask)", _remote_url],
			["Poll interval (sec)", _remote_poll],
			["Push to Flask on Apply & save", _remote_push],
		]
	)
	var remote_vb := remote_sc.get_node("InnerVBox") as VBoxContainer
	remote_vb.add_child(_remote_status)
	var remote_btns := HBoxContainer.new()
	remote_btns.add_theme_constant_override("separation", 8)
	var pull_btn := Button.new()
	pull_btn.text = "Pull from Flask now"
	pull_btn.pressed.connect(_on_remote_pull)
	var push_btn := Button.new()
	push_btn.text = "Upload current to Flask"
	push_btn.pressed.connect(_on_remote_push)
	remote_btns.add_child(pull_btn)
	remote_btns.add_child(push_btn)
	remote_vb.add_child(remote_btns)

	# --- OBS (optional scene-driven title vs ID layer) ---
	var obs_sc := _make_scroll_vbox()
	_add_settings_page("OBS", obs_sc)

	_obs_on = CheckBox.new()
	_obs_host = _line()
	_obs_port = _spin_i(1, 65535)
	_obs_pw = _line()
	_obs_pw.secret = true
	_obs_scene = _line()
	_obs_main_scene = _line()
	_obs_log_scene = CheckBox.new()
	_obs_recon = _spin_f(0.5, 120.0, 0.5)
	_win_transparent = CheckBox.new()
	_win_chroma_h = CheckBox.new()
	_lw_bottom = _spin_i(0, 4000)
	_lw_left = _spin_i(0, 4000)
	_lw_left_top = _spin_i(0, 4000)
	_lw_grad_start = _spin_f(0.0, 1.0, 0.01)
	_lw_grad_end = _spin_f(0.0, 1.0, 0.01)
	_lw_feather_v = _spin_i(0, 512)
	_lw_top = _spin_i(0, 4000)
	_lw_top_grad_start = _spin_f(0.0, 1.0, 0.01)
	_lw_top_grad_end = _spin_f(0.0, 1.0, 0.01)
	_lw_top_feather_v = _spin_i(0, 512)
	_add_section_header(obs_sc, "obs-websocket")
	_add_rows(
		obs_sc,
		[
			["Sync title vs ID layer (obs-websocket v5)", _obs_on],
			["WebSocket host", _obs_host],
			["WebSocket port (default 4455)", _obs_port],
			["WebSocket password (if enabled in OBS)", _obs_pw],
			["LIVE - PAUSE if scene name contains", _obs_scene],
			["LIVE - MAIN if scene name contains", _obs_main_scene],
			["Log program scene to Output (debug)", _obs_log_scene],
			["Reconnect interval (sec)", _obs_recon],
		]
	)
	_add_section_header(obs_sc, "Window & live water")
	_add_rows(
		obs_sc,
		[
			["Transparent window (OBS sees layers beneath gaps)", _win_transparent],
			["Horizontal chroma fill (pink hole for BitBlt Color Key)", _win_chroma_h],
			["Live water: bottom bar height (px)", _lw_bottom],
			["Live water: top bar height (px)", _lw_top],
			["Live water: left strip width (px)", _lw_left],
			["Live water: left strip top inset (px, below chat)", _lw_left_top],
			["Live water: fade start Y (0=top, 1=bottom)", _lw_grad_start],
			["Live water: fade end Y (full black)", _lw_grad_end],
			["Live water: edge feather vertical (px)", _lw_feather_v],
			["Live water: top fade start Y (0=top)", _lw_top_grad_start],
			["Live water: top fade end Y (black at top)", _lw_top_grad_end],
			["Live water: top edge feather (px)", _lw_top_feather_v],
		]
	)

	_build_scene_gates_page()

	var paid_sc := _make_scroll_vbox()
	_add_settings_page("Paid notices", paid_sc)
	_paid_on = CheckBox.new()
	_paid_qmax = _spin_i(1, 32)
	_paid_ttl = _spin_f(0.5, 60.0, 0.25)
	_paid_fade_in = _spin_f(0.05, 5.0, 0.05)
	_paid_fade_out = _spin_f(0.05, 5.0, 0.05)
	_paid_zx = _spin_i(0, 4000)
	_paid_zy = _spin_i(0, 4000)
	_paid_zw = _spin_i(64, 1920)
	_paid_zh = _spin_i(0, 1080)
	_paid_zbm = _spin_i(0, 400)
	_paid_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_paid_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_paid_chrome_color = _chrome_color_picker()
	_paid_chrome_orientation = _chrome_orientation_opt()
	_paid_chrome_opacity = _chrome_opacity_spin()
	_paid_kind_fs = _spin_i(8, 96)
	_paid_title_fs = _spin_i(8, 96)
	_paid_body_fs = _spin_i(8, 96)
	_paid_kind_color = _color_picker()
	_paid_title_color = _color_picker()
	_paid_body_color = _color_picker()
	_paid_shadow = CheckBox.new()
	_paid_pad_h = _spin_i(0, 64)
	_paid_pad_v = _spin_i(0, 64)
	_paid_sep = _spin_i(0, 48)
	_paid_align = _opt(PackedStringArray(["Left", "Center"]))
	_paid_pop_scale = CheckBox.new()
	_paid_superchat = CheckBox.new()
	_paid_gifted = CheckBox.new()
	_paid_sub = CheckBox.new()
	_paid_highlight = CheckBox.new()
	var paid_note := _section_note()
	paid_note.text = (
		"Streamer.bot UDP JSON with a ui field (superchat, gifted_membership, sub, highlight). "
		+ "Does not go to the game — companion overlay only. Keep Speaker.bot as a separate sub-action. "
		+ "Even font sizes (16/24/32) look sharpest with the pixel font; leave pop-scale off for crisp text."
	)
	paid_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(paid_sc.get_node("InnerVBox") as VBoxContainer).add_child(paid_note)
	_add_section_header(paid_sc, "Timing")
	_add_rows(
		paid_sc,
		[
			["Enable paid / highlight notices", _paid_on],
			["Queue max", _paid_qmax],
			["Default hold (sec)", _paid_ttl],
			["Fade in (sec)", _paid_fade_in],
			["Fade out (sec)", _paid_fade_out],
		]
	)
	_add_section_header(paid_sc, "Position & chrome")
	_add_rows(
		paid_sc,
		[
			["Zone X (px)", _paid_zx],
			["Zone Y (px)", _paid_zy],
			["Zone width (px)", _paid_zw],
			["Zone height (0=auto)", _paid_zh],
			["Bottom margin if height is auto", _paid_zbm],
			["Chrome style", _paid_chrome_style],
			["Chrome scale (border)", _paid_chrome_scale],
			["Chrome color", _paid_chrome_color],
			["Chrome orientation", _paid_chrome_orientation],
			["Chrome opacity", _paid_chrome_opacity],
			["Padding horizontal (px)", _paid_pad_h],
			["Padding vertical (px)", _paid_pad_v],
			["Line separation (px)", _paid_sep],
			["Text align", _paid_align],
		]
	)
	_add_section_header(paid_sc, "Typography")
	_add_rows(
		paid_sc,
		[
			["Banner font size (px)", _paid_kind_fs],
			["Title font size (px)", _paid_title_fs],
			["Body font size (px)", _paid_body_fs],
			["Banner color", _paid_kind_color],
			["Title color", _paid_title_color],
			["Body color", _paid_body_color],
			["Text shadow", _paid_shadow],
			["Pop-in scale animation", _paid_pop_scale],
		]
	)
	_add_section_header(paid_sc, "Event types")
	_add_rows(
		paid_sc,
		[
			["YouTube Super Chat", _paid_superchat],
			["YouTube gifted membership / Twitch gift subs", _paid_gifted],
			["Twitch sub / YouTube new member", _paid_sub],
			["Twitch Highlight My Message", _paid_highlight],
		]
	)
	_paid_preview_kind = _opt(
		PackedStringArray(["Super Chat", "Gifted membership", "Subscription", "Highlight"])
	)
	_paid_preview_pin = CheckBox.new()
	var paid_test := Button.new()
	paid_test.text = "Test paid notice"
	paid_test.pressed.connect(_on_test_paid_preview)
	_paid_preview_pin.toggled.connect(_on_paid_preview_pin_toggled)
	_paid_preview_kind.item_selected.connect(_on_paid_preview_input_changed)
	_add_section_header(paid_sc, "Preview")
	_add_rows(
		paid_sc,
		[
			["Sample type", _paid_preview_kind],
			["Play once", paid_test],
			["Always show (session only)", _paid_preview_pin],
		]
	)
	_connect_preview_inputs(
		[
			_paid_zx, _paid_zy, _paid_zw, _paid_zh, _paid_zbm,
			_paid_chrome_style, _paid_chrome_scale, _paid_chrome_color,
			_paid_chrome_orientation, _paid_chrome_opacity, _paid_kind_fs, _paid_title_fs,
			_paid_body_fs, _paid_kind_color, _paid_title_color, _paid_body_color,
			_paid_shadow, _paid_pad_h, _paid_pad_v, _paid_sep, _paid_align,
		],
		_on_paid_preview_input_changed
	)
	var paid_scene_note := _section_note()
	paid_scene_note.text = (
		"When to show paid notices (LIVE - PAUSE / LIVE - MAIN / other) is under Scene gates "
		+ "for Horizontal and Vertical."
	)
	paid_scene_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(paid_sc.get_node("InnerVBox") as VBoxContainer).add_child(paid_scene_note)

	var first_words_sc := _make_scroll_vbox()
	_add_settings_page("Welcome toasts", first_words_sc)
	_first_words_on = CheckBox.new()
	_first_words_qmax = _spin_i(1, 32)
	_first_words_ttl = _spin_f(0.5, 60.0, 0.25)
	_first_words_fade_in = _spin_f(0.05, 5.0, 0.05)
	_first_words_fade_out = _spin_f(0.05, 5.0, 0.05)
	_first_words_zx = _spin_i(0, 4000)
	_first_words_zy = _spin_i(0, 4000)
	_first_words_zw = _spin_i(64, 1920)
	_first_words_zh = _spin_i(0, 1080)
	_first_words_zbm = _spin_i(0, 400)
	_first_words_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_first_words_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_first_words_chrome_color = _chrome_color_picker()
	_first_words_chrome_orientation = _chrome_orientation_opt()
	_first_words_chrome_opacity = _chrome_opacity_spin()
	_first_words_font_size = _spin_i(8, 96)
	_first_words_font_color = _color_picker()
	_first_words_shadow = CheckBox.new()
	_first_words_pad_h = _spin_i(0, 64)
	_first_words_pad_v = _spin_i(0, 64)
	_first_words_align = _opt(PackedStringArray(["Left", "Center"]))
	_first_words_pop_scale = CheckBox.new()
	var first_words_note := _section_note()
	first_words_note.text = (
		"Shared Streamer.bot UDP toast for First Words, Twitch follows/paid subs, and free "
		+ "YouTube subscribers. Send ui=first_words, ui=follow, ui=subscriber, or "
		+ "ui=youtube_subscriber with username and optional ttl_sec. "
		+ "Existing sounds remain in Streamer.bot."
	)
	first_words_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(first_words_sc.get_node("InnerVBox") as VBoxContainer).add_child(first_words_note)
	_add_section_header(first_words_sc, "Timing")
	_add_rows(
		first_words_sc,
		[
			["Enable welcome toasts", _first_words_on],
			["Queue max", _first_words_qmax],
			["Default hold (sec)", _first_words_ttl],
			["Fade in (sec)", _first_words_fade_in],
			["Fade out (sec)", _first_words_fade_out],
		]
	)
	_add_section_header(first_words_sc, "Position & chrome")
	_add_rows(
		first_words_sc,
		[
			["Zone X (px)", _first_words_zx],
			["Zone Y (px)", _first_words_zy],
			["Zone width (px)", _first_words_zw],
			["Zone height (0=auto)", _first_words_zh],
			["Bottom margin if height is auto", _first_words_zbm],
			["Chrome style", _first_words_chrome_style],
			["Chrome scale (border)", _first_words_chrome_scale],
			["Chrome color", _first_words_chrome_color],
			["Chrome orientation", _first_words_chrome_orientation],
			["Chrome opacity", _first_words_chrome_opacity],
			["Padding horizontal (px)", _first_words_pad_h],
			["Padding vertical (px)", _first_words_pad_v],
			["Text align", _first_words_align],
		]
	)
	_add_section_header(first_words_sc, "Typography")
	_add_rows(
		first_words_sc,
		[
			["Font size (px)", _first_words_font_size],
			["Font color", _first_words_font_color],
			["Text shadow", _first_words_shadow],
			["Pop-in scale animation", _first_words_pop_scale],
		]
	)
	_first_words_preview_kind = _opt(
		PackedStringArray(["First Words", "Follow", "Subscription", "YouTube subscriber"])
	)
	_first_words_preview_pin = CheckBox.new()
	var first_words_test := Button.new()
	first_words_test.text = "Test welcome toast"
	first_words_test.pressed.connect(_on_test_first_words_preview)
	_first_words_preview_pin.toggled.connect(_on_first_words_preview_pin_toggled)
	_first_words_preview_kind.item_selected.connect(_on_first_words_preview_input_changed)
	_add_section_header(first_words_sc, "Preview")
	_add_rows(
		first_words_sc,
		[
			["Sample type", _first_words_preview_kind],
			["Play once", first_words_test],
			["Always show (session only)", _first_words_preview_pin],
		]
	)
	_connect_preview_inputs(
		[
			_first_words_zx, _first_words_zy, _first_words_zw, _first_words_zh,
			_first_words_zbm, _first_words_chrome_style, _first_words_chrome_scale,
			_first_words_chrome_color, _first_words_chrome_orientation,
			_first_words_chrome_opacity, _first_words_font_size, _first_words_font_color,
			_first_words_shadow, _first_words_pad_h, _first_words_pad_v, _first_words_align,
		],
		_on_first_words_preview_input_changed
	)

	var al_sc := _make_scroll_vbox()
	_add_settings_page("Alerts", al_sc)

	_pending_udp = CheckBox.new()
	_aq_max = _spin_i(1, 99)
	_hold = _spin_f(0.0, 30.0, 0.25)
	_fade_in = _spin_f(0.05, 5.0, 0.05)
	_fade_out = _spin_f(0.05, 5.0, 0.05)
	_hold_free = _spin_f(0.0, 10.0, 0.05)
	_fade_in_free = _spin_f(0.05, 5.0, 0.05)
	_fade_out_free = _spin_f(0.05, 5.0, 0.05)
	_ping_alerts = CheckBox.new()
	_fail_alerts = CheckBox.new()
	_add_section_header(al_sc, "Queue & timing")
	_add_rows(
		al_sc,
		[
			["Show pending UDP alerts", _pending_udp],
			["Alert queue max", _aq_max],
			["Alert hold (sec)", _hold],
			["Alert fade in (sec)", _fade_in],
			["Alert fade out (sec)", _fade_out],
			["Hold when command is free (sec)", _hold_free],
			["Fade in when free (sec)", _fade_in_free],
			["Fade out when free (sec)", _fade_out_free],
		]
	)
	_add_section_header(al_sc, "Which alerts")
	_add_rows(
		al_sc,
		[
			["Show ping_result alerts", _ping_alerts],
			["Show failed command alerts", _fail_alerts],
		]
	)

	_az_x = _spin_i(0, 4000)
	_az_y = _spin_i(0, 4000)
	_az_w = _spin_i(32, 4000)
	_az_h = _spin_i(0, 4000)
	_az_bm = _spin_i(0, 400)
	_ata = _opt(["left", "center"])
	_alert_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_alert_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_alert_chrome_color = _chrome_color_picker()
	_alert_chrome_orientation = _chrome_orientation_opt()
	_alert_chrome_opacity = _chrome_opacity_spin()
	_alert_title_fs = _spin_i(6, 72)
	_alert_subtitle_fs = _spin_i(6, 72)
	_alert_pad_h = _spin_i(0, 64)
	_alert_pad_v = _spin_i(0, 64)
	_alert_icon_sz = _spin_i(24, 256)
	_mob_idle_fps = _spin_f(0.25, 24.0, 0.25)
	_add_section_header(al_sc, "Toast zone")
	_add_rows(
		al_sc,
		[
			["Toast zone X (px)", _az_x],
			["Toast zone Y (px)", _az_y],
			["Toast zone width (px)", _az_w],
			["Toast zone height (0=auto)", _az_h],
			["Bottom margin if height is auto", _az_bm],
		]
	)
	_add_section_header(al_sc, "Chrome & text")
	_add_rows(
		al_sc,
		[
			["Chrome style", _alert_chrome_style],
			["Chrome scale (border)", _alert_chrome_scale],
			["Chrome color", _alert_chrome_color],
			["Chrome orientation", _alert_chrome_orientation],
			["Chrome opacity", _alert_chrome_opacity],
			["Title/subtitle align", _ata],
			["Title font size (px)", _alert_title_fs],
			["Subtitle font size (px)", _alert_subtitle_fs],
			["Padding horizontal (px)", _alert_pad_h],
			["Padding vertical (px)", _alert_pad_v],
			["Command icon size (px, scroll + mob)", _alert_icon_sz],
			["Mob idle animation (FPS)", _mob_idle_fps],
		]
	)
	_alert_preview_pin = CheckBox.new()
	var alert_test := Button.new()
	alert_test.text = "Test command alert"
	alert_test.pressed.connect(_on_test_alert_preview)
	_alert_preview_pin.toggled.connect(_on_alert_preview_pin_toggled)
	_add_section_header(al_sc, "Command alert preview")
	_add_rows(
		al_sc,
		[
			["Play once", alert_test],
			["Always show (session only)", _alert_preview_pin],
		]
	)

	_custom_alerts_on = CheckBox.new()
	_custom_alerts_interval = _spin_f(5.0, 600.0, 1.0)
	_custom_alerts_hold = _spin_f(0.5, 30.0, 0.25)
	_add_section_header(al_sc, "Custom tip toasts")
	var tip_note := _section_note()
	tip_note.text = (
		"Rotating viewer tips in the alert zone (yields to command toasts). "
		+ "Scene show/hide is under Scene gates → Tip toasts (separate from Alerts). "
		+ "Also fire via Streamer.bot UDP: {\"ui\":\"tip\",\"title\":\"…\",\"message\":\"…\"}. "
		+ ("Max %d tips." % CompanionConfig.CUSTOM_ALERTS_MAX)
	)
	tip_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(al_sc.get_node("InnerVBox") as VBoxContainer).add_child(tip_note)
	_add_rows(
		al_sc,
		[
			["Enable custom tip toasts", _custom_alerts_on],
			["Rotate interval (sec)", _custom_alerts_interval],
			["Tip hold (sec)", _custom_alerts_hold],
		]
	)
	_custom_alerts_count_label = Label.new()
	(al_sc.get_node("InnerVBox") as VBoxContainer).add_child(_custom_alerts_count_label)
	var tip_btns := HBoxContainer.new()
	tip_btns.add_theme_constant_override("separation", 8)
	var add_tip := Button.new()
	add_tip.text = "Add tip"
	add_tip.pressed.connect(_on_add_custom_alert)
	tip_btns.add_child(add_tip)
	var rem_tip := Button.new()
	rem_tip.text = "Remove tip"
	rem_tip.pressed.connect(_on_remove_custom_alert)
	tip_btns.add_child(rem_tip)
	(al_sc.get_node("InnerVBox") as VBoxContainer).add_child(tip_btns)
	_custom_alerts_pick = OptionButton.new()
	_custom_alerts_pick.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_custom_alerts_pick.item_selected.connect(_on_custom_alert_picked)
	(al_sc.get_node("InnerVBox") as VBoxContainer).add_child(_form_row("Edit tip", _custom_alerts_pick))
	_custom_alerts_editor_host = VBoxContainer.new()
	_custom_alerts_editor_host.add_theme_constant_override("separation", 8)
	_custom_alerts_editor_host.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	(al_sc.get_node("InnerVBox") as VBoxContainer).add_child(_custom_alerts_editor_host)
	_tip_preview_pin = CheckBox.new()
	var tip_test := Button.new()
	tip_test.text = "Test selected tip"
	tip_test.pressed.connect(_on_test_tip_preview)
	_tip_preview_pin.toggled.connect(_on_tip_preview_pin_toggled)
	_add_section_header(al_sc, "Tip preview")
	_add_rows(
		al_sc,
		[
			["Play selected tip once", tip_test],
			["Always show selected tip (session only)", _tip_preview_pin],
		]
	)
	var preview_note := _section_note()
	preview_note.text = (
		"Always show is for layout only, updates while you edit, and clears on companion restart."
	)
	(al_sc.get_node("InnerVBox") as VBoxContainer).add_child(preview_note)
	var alert_preview_inputs: Array[Control] = [
		_az_x, _az_y, _az_w, _az_h, _az_bm, _ata, _alert_chrome_style,
		_alert_chrome_scale, _alert_chrome_color, _alert_chrome_orientation,
		_alert_chrome_opacity, _alert_title_fs, _alert_subtitle_fs, _alert_pad_h,
		_alert_pad_v, _alert_icon_sz, _mob_idle_fps,
	]
	_connect_preview_inputs(alert_preview_inputs, _on_alert_preview_input_changed)
	_connect_preview_inputs(alert_preview_inputs, _on_tip_preview_input_changed)
	_connect_preview_inputs([_custom_alerts_hold], _on_tip_preview_input_changed)

	var id_sc := _make_scroll_vbox()
	_add_settings_page("ID overlay", id_sc)

	_id_on = CheckBox.new()
	_iz_x = _spin_i(0, 4000)
	_iz_y = _spin_i(0, 4000)
	_iz_w = _spin_i(32, 4000)
	_iz_h = _spin_i(0, 4000)
	_iz_bm = _spin_i(0, 400)
	_add_section_header(id_sc, "Strip")
	_add_rows(
		id_sc,
		[
			["ID overlay enabled", _id_on],
			["Zone X (px)", _iz_x],
			["Zone Y (px)", _iz_y],
			["Zone width (px)", _iz_w],
			["Zone height (0=auto)", _iz_h],
			["Bottom margin if height is auto", _iz_bm],
		]
	)

	_id_cw = _spin_i(16, 200)
	_id_ch = _spin_i(16, 200)
	_id_pad = _spin_i(0, 32)
	_id_iconf = _spin_f(0.1, 0.95, 0.01)
	_id_flow = _spin_i(0, 48)
	_id_block = _spin_i(0, 80)
	_icon_cell_bg = ColorPickerButton.new()
	_icon_cell_bg.edit_alpha = true
	_icon_cell_bg.custom_minimum_size = Vector2(140, 28)
	_add_section_header(id_sc, "Cells")
	_add_rows(
		id_sc,
		[
			["Cell width (px)", _id_cw],
			["Cell height (px)", _id_ch],
			["Cell padding (px)", _id_pad],
			["Known icon fraction", _id_iconf],
			["Flow separation (px)", _id_flow],
			["Potion / scroll block gap (px)", _id_block],
			["Icon tile background (ID + alerts, A=0 = clear)", _icon_cell_bg],
		]
	)

	var talents_sc := _make_scroll_vbox() as ScrollContainer
	_add_settings_page("Talents", talents_sc)

	_talents_vis = CheckBox.new()
	_talents_pin_preview = CheckBox.new()
	_talents_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_talents_mx = _spin_i(0, 4000)
	_talents_my = _spin_i(0, 4000)
	_talents_scale = _spin_f(0.5, 6.0, 0.1)
	_talents_h_sep = _spin_i(0, 32)
	_talents_v_sep = _spin_i(0, 32)
	_talents_pad_h = _spin_i(0, 64)
	_talents_pad_v = _spin_i(0, 64)
	_talents_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_talents_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_talents_chrome_color = _chrome_color_picker()
	_talents_chrome_orientation = _chrome_orientation_opt()
	_talents_chrome_opacity = _chrome_opacity_spin()

	_talents_pin_preview.toggled.connect(_on_talents_preview_pin_toggled)

	_add_section_header(talents_sc, "Talents overlay")
	_add_rows(
		talents_sc,
		[
			["Show talents overlay", _talents_vis],
			["Pin sample preview (for positioning)", _talents_pin_preview],
			["Panel corner", _talents_corner],
			["Margin X (px)", _talents_mx],
			["Margin Y (px)", _talents_my],
			["Scale multiplier", _talents_scale],
			["Horizontal icon gap (px)", _talents_h_sep],
			["Vertical tier gap (px)", _talents_v_sep],
			["Padding horizontal (px)", _talents_pad_h],
			["Padding vertical (px)", _talents_pad_v],
			["Chrome background style", _talents_chrome_style],
			["Chrome scale (border)", _talents_chrome_scale],
			["Chrome color", _talents_chrome_color],
			["Chrome orientation", _talents_chrome_orientation],
			["Chrome opacity", _talents_chrome_opacity],
		]
	)
	_connect_preview_inputs(
		[
			_talents_vis, _talents_corner, _talents_mx, _talents_my, _talents_scale,
			_talents_h_sep, _talents_v_sep, _talents_pad_h, _talents_pad_v,
			_talents_chrome_style, _talents_chrome_scale, _talents_chrome_color,
			_talents_chrome_orientation, _talents_chrome_opacity,
		],
		_on_talents_preview_input_changed
	)

	# --- Monthly earnings (YouTube + Twitch goal & top 3 donors) ---
	var earn_sc := _make_scroll_vbox()
	_add_settings_page("Earnings", earn_sc)
	var earn_vb := earn_sc.get_node("InnerVBox") as VBoxContainer

	_earn_summary_label = Label.new()
	_earn_summary_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_earn_status_label = Label.new()
	_earn_status_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_earn_goal_usd = _spin_f(0.0, 100000.0, 5.0)
	_earn_manual_user = _line()
	_earn_manual_user.placeholder_text = "Donor username"
	_earn_manual_plat = _opt(PackedStringArray(["YouTube", "Twitch"]))
	_earn_manual_usd = _spin_f(0.01, 50000.0, 1.0)
	_earn_on = CheckBox.new()
	_earn_track_yt = CheckBox.new()
	_earn_track_tw = CheckBox.new()
	_earn_url = _line()
	_earn_poll = _spin_f(0.5, 60.0, 0.5)
	_earn_yt_mem_usd = _spin_f(0.0, 500.0, 0.5)
	_earn_tw_t1_usd = _spin_f(0.0, 500.0, 0.5)
	_earn_tw_t2_usd = _spin_f(0.0, 500.0, 0.5)
	_earn_tw_t3_usd = _spin_f(0.0, 500.0, 0.5)
	_earn_tw_prime_usd = _spin_f(0.0, 500.0, 0.5)
	_earn_header_txt = _line()
	_earn_sub_txt = _line()
	_earn_show_bar = CheckBox.new()
	_earn_show_goal_txt = CheckBox.new()
	_earn_goal_over = CheckBox.new()
	_earn_show_breakdown = CheckBox.new()
	_earn_show_donors = CheckBox.new()
	_earn_show_amounts = CheckBox.new()
	_earn_show_icons = CheckBox.new()
	_earn_hide_empty = CheckBox.new()
	_earn_name_max = _spin_i(0, 32)
	_earn_zx = _spin_i(0, 4000)
	_earn_zy = _spin_i(0, 4000)
	_earn_zw = _spin_i(64, 1920)
	_earn_zh = _spin_i(0, 1080)
	_earn_zbm = _spin_i(0, 400)
	_earn_hud_scale = _spin_f(0.5, 4.0, 0.05)
	_earn_chrome_style = _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	_earn_chrome_scale = _spin_f(0.5, 4.0, 0.05)
	_earn_chrome_color = _chrome_color_picker()
	_earn_chrome_orientation = _chrome_orientation_opt()
	_earn_chrome_opacity = _chrome_opacity_spin()
	_earn_pad_h = _spin_i(0, 64)
	_earn_pad_v = _spin_i(0, 64)
	_earn_sep = _spin_i(0, 48)
	_earn_align = _opt(PackedStringArray(["Left", "Center"]))
	_earn_bar_h = _spin_i(4, 64)
	_earn_spd_bar = CheckBox.new()
	_earn_bar_fill_col = _color_picker()
	_earn_bar_track_col = _color_picker()
	_earn_header_fs = _spin_i(8, 96)
	_earn_header_col = _color_picker()
	_earn_sub_fs = _spin_i(8, 96)
	_earn_sub_col = _color_picker()
	_earn_goal_fs = _spin_i(8, 96)
	_earn_goal_col = _color_picker()
	_earn_donors_fs = _spin_i(8, 96)
	_earn_donors_col = _color_picker()
	_earn_shadow = CheckBox.new()
	_earn_preview_pin = CheckBox.new()

	_add_section_header(earn_sc, "Monthly status & manual controls")
	earn_vb.add_child(_earn_summary_label)
	_add_rows(
		earn_sc,
		[
			["Monthly goal ($ USD)", _earn_goal_usd],
		]
	)
	var earn_goal_btns := HBoxContainer.new()
	earn_goal_btns.add_theme_constant_override("separation", 8)
	var btn_set_goal := Button.new()
	btn_set_goal.text = "Update goal now"
	btn_set_goal.pressed.connect(_on_earnings_set_goal_pressed)
	var btn_reset_month := Button.new()
	btn_reset_month.text = "Reset current month"
	btn_reset_month.pressed.connect(_on_earnings_reset_pressed)
	var btn_refresh_earn := Button.new()
	btn_refresh_earn.text = "Refresh from server"
	btn_refresh_earn.pressed.connect(_on_earnings_refresh_pressed)
	earn_goal_btns.add_child(btn_set_goal)
	earn_goal_btns.add_child(btn_reset_month)
	earn_goal_btns.add_child(btn_refresh_earn)
	earn_vb.add_child(earn_goal_btns)

	_add_rows(
		earn_sc,
		[
			["Manual add: donor name", _earn_manual_user],
			["Manual add: platform", _earn_manual_plat],
			["Manual add: amount ($ USD)", _earn_manual_usd],
		]
	)
	var btn_add_manual := Button.new()
	btn_add_manual.text = "Add donation"
	btn_add_manual.pressed.connect(_on_earnings_add_manual_pressed)
	earn_vb.add_child(btn_add_manual)
	earn_vb.add_child(_earn_status_label)

	_add_section_header(earn_sc, "Header & additional text")
	var earn_tpl_note := _section_note()
	earn_tpl_note.text = (
		"Placeholders: {month} {earned} {goal} {percent} {youtube} {twitch}. "
		+ "Leave additional text line empty to hide it."
	)
	earn_tpl_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	earn_vb.add_child(earn_tpl_note)
	_add_rows(
		earn_sc,
		[
			["Header text", _earn_header_txt],
			["Additional text line", _earn_sub_txt],
		]
	)

	_add_section_header(earn_sc, "Tracking & pricing")
	_add_rows(
		earn_sc,
		[
			["Enable earnings widget", _earn_on],
			["Track YouTube (Super Chat + memberships)", _earn_track_yt],
			["Track Twitch (Bits + subs/gifts)", _earn_track_tw],
			["Server base URL", _earn_url],
			["Poll interval (sec)", _earn_poll],
			["YouTube membership value ($)", _earn_yt_mem_usd],
			["Twitch Tier 1 sub value ($)", _earn_tw_t1_usd],
			["Twitch Tier 2 sub value ($)", _earn_tw_t2_usd],
			["Twitch Tier 3 sub value ($)", _earn_tw_t3_usd],
			["Twitch Prime sub value ($)", _earn_tw_prime_usd],
		]
	)

	_add_section_header(earn_sc, "Display")
	_add_rows(
		earn_sc,
		[
			["Show progress bar", _earn_show_bar],
			["Show goal amount text", _earn_show_goal_txt],
			["Draw goal text over bar", _earn_goal_over],
			["Show YT / Twitch breakdown", _earn_show_breakdown],
			["Show top 3 donors", _earn_show_donors],
			["Show donor amounts", _earn_show_amounts],
			["Show platform icons", _earn_show_icons],
			["Hide empty donors message", _earn_hide_empty],
			["Donor name max chars (0=off)", _earn_name_max],
		]
	)

	_add_section_header(earn_sc, "Position & chrome")
	_add_rows(
		earn_sc,
		[
			["Zone X (px)", _earn_zx],
			["Zone Y (px)", _earn_zy],
			["Zone width (px)", _earn_zw],
			["Zone height (0=fit content)", _earn_zh],
			["Bottom margin if height is auto", _earn_zbm],
			["Overall scale", _earn_hud_scale],
			["Chrome style", _earn_chrome_style],
			["Chrome scale (border)", _earn_chrome_scale],
			["Chrome color", _earn_chrome_color],
			["Chrome orientation", _earn_chrome_orientation],
			["Chrome opacity", _earn_chrome_opacity],
			["Padding horizontal (px)", _earn_pad_h],
			["Padding vertical (px)", _earn_pad_v],
			["Line separation (px)", _earn_sep],
			["Text align", _earn_align],
		]
	)

	_add_section_header(earn_sc, "Progress bar & typography")
	_add_rows(
		earn_sc,
		[
			["Progress bar height (px)", _earn_bar_h],
			["Use SPD exp bar art", _earn_spd_bar],
			["Bar fill color (solid mode)", _earn_bar_fill_col],
			["Bar track color", _earn_bar_track_col],
			["Header font size (px)", _earn_header_fs],
			["Header color", _earn_header_col],
			["Additional text font size (px)", _earn_sub_fs],
			["Additional text color", _earn_sub_col],
			["Goal font size (px)", _earn_goal_fs],
			["Goal color", _earn_goal_col],
			["Top donors font size (px)", _earn_donors_fs],
			["Top donors color", _earn_donors_col],
			["Text shadow", _earn_shadow],
		]
	)

	_add_section_header(earn_sc, "Preview")
	_earn_preview_pin.toggled.connect(_on_earnings_preview_pin_toggled)
	_add_rows(
		earn_sc,
		[
			["Pin sample preview (for positioning)", _earn_preview_pin],
		]
	)
	_connect_preview_inputs(
		[
			_earn_on, _earn_track_yt, _earn_track_tw, _earn_goal_usd,
			_earn_header_txt, _earn_sub_txt, _earn_show_bar, _earn_show_goal_txt,
			_earn_goal_over, _earn_show_breakdown, _earn_show_donors, _earn_show_amounts,
			_earn_show_icons, _earn_hide_empty, _earn_name_max,
			_earn_zx, _earn_zy, _earn_zw, _earn_zh, _earn_zbm, _earn_hud_scale,
			_earn_chrome_style, _earn_chrome_scale, _earn_chrome_color,
			_earn_chrome_orientation, _earn_chrome_opacity, _earn_pad_h, _earn_pad_v,
			_earn_sep, _earn_align, _earn_bar_h, _earn_spd_bar,
			_earn_bar_fill_col, _earn_bar_track_col, _earn_header_fs, _earn_header_col,
			_earn_sub_fs, _earn_sub_col, _earn_goal_fs, _earn_goal_col,
			_earn_donors_fs, _earn_donors_col, _earn_shadow,
		],
		_on_earnings_preview_input_changed
	)

	# --- Vertical companion (1080×1920 atlas pane) ---
	var vert_sc := _make_scroll_vbox() as ScrollContainer
	_add_settings_page("Vertical", vert_sc)
	_vert_enabled = CheckBox.new()
	_vert_show_live = CheckBox.new()
	_vert_show_title = CheckBox.new()
	_vert_show_chrome = CheckBox.new()
	_vert_show_id = CheckBox.new()
	_vert_show_alerts = CheckBox.new()
	_vert_show_tips = CheckBox.new()
	_vert_show_paid = CheckBox.new()
	_vert_show_first_words = CheckBox.new()
	_vert_show_bestiary = CheckBox.new()
	_vert_show_march = CheckBox.new()
	_vert_show_spend = CheckBox.new()
	_vert_hide_spend_off = CheckBox.new()
	_vert_show_free = CheckBox.new()
	_vert_show_double = CheckBox.new()
	_vert_show_nine = CheckBox.new()
	_vert_show_viewers = CheckBox.new()
	_vert_show_soon = CheckBox.new()
	_vert_show_talents = CheckBox.new()
	_vtalents_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vtalents_mx = _spin_i(0, 4000)
	_vtalents_my = _spin_i(0, 4000)
	_vert_show_earnings = CheckBox.new()
	_vez_x = _spin_i(0, 4000)
	_vez_y = _spin_i(0, 4000)
	_vez_w = _spin_i(64, 4000)
	_vez_h = _spin_i(0, 4000)
	_vez_bm = _spin_i(0, 4000)
	_vsoon_x = _spin_i(-2000, 4000)
	_vsoon_y = _spin_i(-2000, 4000)
	_vsoon_scale = _spin_f(0.25, 12.0, 0.05)
	_vaz_x = _spin_i(0, 4000)
	_vaz_y = _spin_i(0, 4000)
	_vaz_w = _spin_i(32, 4000)
	_vaz_h = _spin_i(0, 4000)
	_vaz_bm = _spin_i(0, 4000)
	_viz_x = _spin_i(0, 4000)
	_viz_y = _spin_i(0, 4000)
	_viz_w = _spin_i(32, 4000)
	_viz_h = _spin_i(0, 4000)
	_viz_bm = _spin_i(0, 4000)
	_vbz_x = _spin_i(0, 4000)
	_vbz_y = _spin_i(0, 4000)
	_vbz_w = _spin_i(32, 4000)
	_vbz_h = _spin_i(0, 4000)
	_vbz_bm = _spin_i(0, 4000)
	_vpz_x = _spin_i(0, 4000)
	_vpz_y = _spin_i(0, 4000)
	_vpz_w = _spin_i(32, 4000)
	_vpz_h = _spin_i(0, 4000)
	_vpz_bm = _spin_i(0, 4000)
	_vfwz_x = _spin_i(0, 4000)
	_vfwz_y = _spin_i(0, 4000)
	_vfwz_w = _spin_i(32, 4000)
	_vfwz_h = _spin_i(0, 4000)
	_vfwz_bm = _spin_i(0, 4000)
	_vlw_bottom = _spin_i(0, 4000)
	_vlw_left = _spin_i(0, 4000)
	_vlw_left_top = _spin_i(0, 4000)
	_vlw_grad_start = _spin_f(0.0, 1.0, 0.01)
	_vlw_grad_end = _spin_f(0.0, 1.0, 0.01)
	_vlw_feather_v = _spin_i(0, 512)
	_vlw_top = _spin_i(0, 4000)
	_vlw_top_grad_start = _spin_f(0.0, 1.0, 0.01)
	_vlw_top_grad_end = _spin_f(0.0, 1.0, 0.01)
	_vlw_top_feather_v = _spin_i(0, 512)
	_vspend_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vspend_mx = _spin_i(0, 4000)
	_vspend_my = _spin_i(0, 4000)
	_vfree_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vfree_mx = _spin_i(0, 4000)
	_vfree_my = _spin_i(0, 4000)
	_vdp_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vdp_mx = _spin_i(0, 4000)
	_vdp_my = _spin_i(0, 4000)
	_vnine_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vnine_mx = _spin_i(0, 4000)
	_vnine_my = _spin_i(0, 4000)
	_vviewers_corner = _opt(PackedStringArray(["Top-left", "Top-right", "Bottom-left", "Bottom-right"]))
	_vviewers_mx = _spin_i(0, 4000)
	_vviewers_my = _spin_i(0, 4000)
	var vert_note := _section_note()
	vert_note.text = (
		"Portrait pane on the single SPD Companion 3 atlas (F4). OBS Game Capture the "
		+ "one window, then Crop/Pad clones to 1080×1920 at x=1920. Per-scene show/hide "
		+ "is under Scene gates → Vertical. Master toggles below still enable/disable "
		+ "elements. Chrome boxes for vertical are edited under UI panels → layout Vertical."
	)
	vert_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(vert_sc.get_node("InnerVBox") as VBoxContainer).add_child(vert_note)
	_add_section_header(vert_sc, "Pane")
	_add_rows(vert_sc, [["Enable vertical companion pane", _vert_enabled]])
	_add_section_header(vert_sc, "Show elements")
	_add_rows(
		vert_sc,
		[
			["Live water", _vert_show_live],
			["Title (pause)", _vert_show_title],
			["Chrome boxes", _vert_show_chrome],
			["ID overlay", _vert_show_id],
			["Alerts", _vert_show_alerts],
			["Tip toasts", _vert_show_tips],
			["Paid notices", _vert_show_paid],
			["First words", _vert_show_first_words],
			["Bestiary", _vert_show_bestiary],
			["Summon march", _vert_show_march],
			["Chat spend", _vert_show_spend],
			["Hide chat spend when spending is off", _vert_hide_spend_off],
			["Free promos", _vert_show_free],
			["2x points countdown", _vert_show_double],
			["9c deaths", _vert_show_nine],
			["Viewer counts", _vert_show_viewers],
			["Starting soon", _vert_show_soon],
			["Talents", _vert_show_talents],
			["Earnings", _vert_show_earnings],
		]
	)
	_add_section_header(vert_sc, "Alert zone")
	_add_rows(
		vert_sc,
		[
			["X", _vaz_x],
			["Y", _vaz_y],
			["Width", _vaz_w],
			["Height (0 = auto)", _vaz_h],
			["Bottom margin", _vaz_bm],
		]
	)
	_add_section_header(vert_sc, "ID zone")
	_add_rows(
		vert_sc,
		[
			["X", _viz_x],
			["Y", _viz_y],
			["Width", _viz_w],
			["Height (0 = auto)", _viz_h],
			["Bottom margin", _viz_bm],
		]
	)
	_add_section_header(vert_sc, "Bestiary zone")
	_add_rows(
		vert_sc,
		[
			["X", _vbz_x],
			["Y", _vbz_y],
			["Width", _vbz_w],
			["Height (0 = auto)", _vbz_h],
			["Bottom margin", _vbz_bm],
		]
	)
	_add_section_header(vert_sc, "Paid notice zone")
	_add_rows(
		vert_sc,
		[
			["X", _vpz_x],
			["Y", _vpz_y],
			["Width", _vpz_w],
			["Height", _vpz_h],
			["Bottom margin", _vpz_bm],
		]
	)
	_add_section_header(vert_sc, "First Words zone")
	_add_rows(
		vert_sc,
		[
			["X", _vfwz_x],
			["Y", _vfwz_y],
			["Width", _vfwz_w],
			["Height", _vfwz_h],
			["Bottom margin", _vfwz_bm],
		]
	)
	_add_section_header(vert_sc, "Earnings zone")
	_add_rows(
		vert_sc,
		[
			["X", _vez_x],
			["Y", _vez_y],
			["Width", _vez_w],
			["Height (0 = auto)", _vez_h],
			["Bottom margin", _vez_bm],
		]
	)
	_add_section_header(vert_sc, "Live water")
	_add_rows(
		vert_sc,
		[
			["Bottom bar height (px)", _vlw_bottom],
			["Top bar height (px)", _vlw_top],
			["Left strip width (px)", _vlw_left],
			["Left strip top inset (px)", _vlw_left_top],
			["Gradient fade start", _vlw_grad_start],
			["Gradient fade end", _vlw_grad_end],
			["Edge feather vertical (px)", _vlw_feather_v],
			["Top fade start Y (0=top)", _vlw_top_grad_start],
			["Top fade end Y (black at top)", _vlw_top_grad_end],
			["Top edge feather (px)", _vlw_top_feather_v],
		]
	)
	_add_section_header(vert_sc, "Corners")
	_add_rows(
		vert_sc,
		[
			["Spend corner", _vspend_corner],
			["Spend margin X", _vspend_mx],
			["Spend margin Y", _vspend_my],
			["Free promos corner", _vfree_corner],
			["Free promos margin X", _vfree_mx],
			["Free promos margin Y", _vfree_my],
			["2x points corner", _vdp_corner],
			["2x points margin X", _vdp_mx],
			["2x points margin Y", _vdp_my],
			["9c deaths corner", _vnine_corner],
			["9c deaths margin X", _vnine_mx],
			["9c deaths margin Y", _vnine_my],
			["Viewer counts corner", _vviewers_corner],
			["Viewer counts margin X", _vviewers_mx],
			["Viewer counts margin Y", _vviewers_my],
			["Talents corner", _vtalents_corner],
			["Talents margin X", _vtalents_mx],
			["Talents margin Y", _vtalents_my],
		]
	)
	_add_section_header(vert_sc, "Starting soon")
	_add_rows(
		vert_sc,
		[
			["Position X (px)", _vsoon_x],
			["Position Y (px)", _vsoon_y],
			["Scale", _vsoon_scale],
		]
	)

	# --- Placeable UI panels (chrome boxes, etc.) ---
	_chrome_mgmt_sc = _make_scroll_vbox() as ScrollContainer
	_add_settings_page("UI panels", _chrome_mgmt_sc)
	_ui_panels_nav_index = _pages.size() - 1
	var chrome_vb := _chrome_mgmt_sc.get_node("InnerVBox") as VBoxContainer
	var mgmt_note := _section_note()
	mgmt_note.text = (
		"Add SPD chrome panels to the canvas. Pick a box below to edit "
		+ "(style, optional header/body text, zone, chrome scale, Live/Pause). "
		+ "Styles match in-game Chrome (window, toast, buttons, gem, scroll, tabs, …). "
		+ ("Leave header and body empty for a blank frame. Max %d. " % CompanionConfig.CHROME_BOXES_MAX)
		+ "Use Layout to edit Main vs Vertical chrome lists separately."
	)
	mgmt_note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	chrome_vb.add_child(mgmt_note)
	_chrome_layout_pick = _opt(PackedStringArray(["Main (1920×1080)", "Vertical (1080×1920)"]))
	_chrome_layout_pick.item_selected.connect(_on_chrome_layout_picked)
	chrome_vb.add_child(_form_row("Layout", _chrome_layout_pick))
	_chrome_count_label = Label.new()
	chrome_vb.add_child(_chrome_count_label)
	var add_chrome := Button.new()
	add_chrome.text = "Add chrome box"
	add_chrome.pressed.connect(_on_add_chrome_box)
	chrome_vb.add_child(add_chrome)
	_chrome_box_pick = OptionButton.new()
	_chrome_box_pick.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_chrome_box_pick.item_selected.connect(_on_chrome_box_picked)
	chrome_vb.add_child(_form_row("Edit box", _chrome_box_pick))
	_chrome_editor_host = VBoxContainer.new()
	_chrome_editor_host.add_theme_constant_override("separation", 8)
	_chrome_editor_host.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	chrome_vb.add_child(_chrome_editor_host)

	if _nav.item_count > 0:
		_nav.select(0)
		_show_settings_page(0)

	var path_l := Label.new()
	path_l.name = "PathHint"
	path_l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	outer.add_child(path_l)

	var row := HBoxContainer.new()
	row.add_theme_constant_override("separation", 10)
	outer.add_child(row)

	var apply := Button.new()
	apply.text = "Apply & save"
	apply.pressed.connect(_on_apply_pressed)
	row.add_child(apply)

	var reload := Button.new()
	reload.text = "Reload from disk"
	reload.pressed.connect(_on_reload_pressed)
	row.add_child(reload)

	if OS.has_feature("editor"):
		var ship := Button.new()
		ship.text = "Save as export defaults"
		ship.tooltip_text = (
			"Copy current settings into res://defaults/ and bump defaults_revision. "
			+ "Exported builds overwrite user:// when that revision changes."
		)
		ship.pressed.connect(_on_save_as_export_defaults)
		row.add_child(ship)

	var close_b := Button.new()
	close_b.text = "Close"
	close_b.pressed.connect(hide)
	row.add_child(close_b)


func _build_scene_gates_page() -> void:
	var sc := _make_scroll_vbox() as ScrollContainer
	_add_settings_page("Scene gates", sc)
	_scene_gate_cbs.clear()
	var note := _section_note()
	note.text = (
		"Per overlay: show on LIVE - PAUSE, LIVE - MAIN, or other OBS scenes. "
		+ "Horizontal = main 1920×1080 window; Vertical = F4 companion. "
		+ "Chrome boxes also have per-box scene toggles under UI panels."
	)
	note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	(sc.get_node("InnerVBox") as VBoxContainer).add_child(note)
	for layout_id in ["h", "v"]:
		var layout_title := (
			"Horizontal (main window)" if layout_id == "h" else "Vertical (F4 window)"
		)
		_add_section_header(sc, layout_title)
		for key in UiLayoutData.element_keys():
			var row := HBoxContainer.new()
			row.add_theme_constant_override("separation", 10)
			var lab := Label.new()
			lab.text = UiLayoutData.element_label(key)
			lab.custom_minimum_size = Vector2(160, 0)
			lab.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
			row.add_child(lab)
			for bucket in ["pause", "main", "other"]:
				var cb := CheckBox.new()
				cb.text = {
					"pause": "PAUSE",
					"main": "MAIN",
					"other": "Other",
				}[bucket]
				cb.size_flags_horizontal = Control.SIZE_EXPAND_FILL
				row.add_child(cb)
				_scene_gate_cbs["%s|%s|%s" % [layout_id, key, bucket]] = cb
			(sc.get_node("InnerVBox") as VBoxContainer).add_child(row)


func _sync_scene_gates_from_config() -> void:
	CompanionConfig.ensure_main_scene_show()
	var h: Dictionary = CompanionConfig.main_scene_show
	var L := CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()
	L.ensure_scene_show()
	var v: Dictionary = L.scene_show
	for key in UiLayoutData.element_keys():
		var he: Dictionary = UiLayoutData.normalize_scene_entry(
			h.get(key, null), {"pause": true, "main": true, "other": true}
		)
		var ve: Dictionary = UiLayoutData.normalize_scene_entry(
			v.get(key, null), {"pause": true, "main": true, "other": true}
		)
		for bucket in ["pause", "main", "other"]:
			var hcb: CheckBox = _scene_gate_cbs.get("h|%s|%s" % [key, bucket]) as CheckBox
			var vcb: CheckBox = _scene_gate_cbs.get("v|%s|%s" % [key, bucket]) as CheckBox
			if hcb:
				hcb.button_pressed = bool(he.get(bucket, true))
			if vcb:
				vcb.button_pressed = bool(ve.get(bucket, true))


func _apply_scene_gates_to_config() -> void:
	var h: Dictionary = {}
	var v: Dictionary = {}
	for key in UiLayoutData.element_keys():
		var he := {}
		var ve := {}
		for bucket in ["pause", "main", "other"]:
			var hcb: CheckBox = _scene_gate_cbs.get("h|%s|%s" % [key, bucket]) as CheckBox
			var vcb: CheckBox = _scene_gate_cbs.get("v|%s|%s" % [key, bucket]) as CheckBox
			he[bucket] = hcb.button_pressed if hcb else true
			ve[bucket] = vcb.button_pressed if vcb else true
		h[key] = he
		v[key] = ve
	CompanionConfig.main_scene_show = h
	CompanionConfig.ensure_main_scene_show()
	if CompanionConfig.vertical_layout == null:
		CompanionConfig.vertical_layout = UiLayoutData.default_vertical()
	CompanionConfig.vertical_layout.scene_show = v
	CompanionConfig.vertical_layout.ensure_scene_show()
	# Keep vertical master toggles in sync (any scene on → show_* true).
	var VL := CompanionConfig.vertical_layout
	VL.show_title = VL.allows_scene("title", CompanionConfig.SCENE_UNKNOWN)
	VL.show_live_water = VL.allows_scene("live_water", CompanionConfig.SCENE_UNKNOWN)
	VL.show_chrome_boxes = VL.allows_scene("chrome_boxes", CompanionConfig.SCENE_UNKNOWN)
	VL.show_id_overlay = VL.allows_scene("id_overlay", CompanionConfig.SCENE_UNKNOWN)
	VL.show_alerts = VL.allows_scene("alerts", CompanionConfig.SCENE_UNKNOWN)
	VL.show_tip_toasts = VL.allows_scene("tip_toasts", CompanionConfig.SCENE_UNKNOWN)
	VL.show_paid_notices = VL.allows_scene("paid_notices", CompanionConfig.SCENE_UNKNOWN)
	VL.show_first_words = VL.allows_scene("first_words", CompanionConfig.SCENE_UNKNOWN)
	VL.show_bestiary = VL.allows_scene("bestiary", CompanionConfig.SCENE_UNKNOWN)
	VL.show_summon_march = VL.allows_scene("summon_march", CompanionConfig.SCENE_UNKNOWN)
	VL.show_spend_indicator = VL.allows_scene("spend_indicator", CompanionConfig.SCENE_UNKNOWN)
	VL.show_free_promos = VL.allows_scene("free_promos", CompanionConfig.SCENE_UNKNOWN)
	VL.show_double_points = VL.allows_scene("double_points", CompanionConfig.SCENE_UNKNOWN)
	VL.show_nine_challenge_deaths = VL.allows_scene(
		"nine_challenge_deaths", CompanionConfig.SCENE_UNKNOWN
	)
	VL.show_viewer_counts = VL.allows_scene("viewer_counts", CompanionConfig.SCENE_UNKNOWN)
	VL.show_starting_soon = VL.allows_scene("starting_soon", CompanionConfig.SCENE_UNKNOWN)
	# Legacy paid fields ← horizontal paid_notices gates.
	var paid_h: Dictionary = CompanionConfig.main_scene_show.get("paid_notices", {})
	CompanionConfig.paid_notice_show_on_pause = bool(paid_h.get("pause", true))
	CompanionConfig.paid_notice_show_on_live = (
		bool(paid_h.get("main", true)) or bool(paid_h.get("other", true))
	)


func _make_scroll_vbox() -> Control:
	var sc := ScrollContainer.new()
	sc.name = "Scroll"
	sc.size_flags_vertical = Control.SIZE_EXPAND_FILL
	sc.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	var vb := VBoxContainer.new()
	vb.name = "InnerVBox"
	vb.add_theme_constant_override("separation", 12)
	vb.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	vb.custom_minimum_size = Vector2(620, 0)
	sc.add_child(vb)
	return sc


func _add_settings_page(page_title: String, page: Control) -> void:
	page.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	page.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	page.size_flags_vertical = Control.SIZE_EXPAND_FILL
	page.visible = _pages.is_empty()
	_page_host.add_child(page)
	_nav.add_item(page_title)
	_pages.append(page)


func _on_nav_selected(index: int) -> void:
	_show_settings_page(index)


func _show_settings_page(index: int) -> void:
	if index < 0 or index >= _pages.size():
		return
	for i in range(_pages.size()):
		(_pages[i] as Control).visible = (i == index)
	if _nav != null and _nav.item_count > index:
		var sel := _nav.get_selected_items()
		if sel.is_empty() or sel[0] != index:
			_nav.select(index)


func _add_rows(parent_sc: ScrollContainer, rows: Array) -> void:
	var vb: VBoxContainer = parent_sc.get_node("InnerVBox") as VBoxContainer
	for row in rows:
		var pair: Array = row
		vb.add_child(_form_row(str(pair[0]), pair[1] as Control))


func _add_section_header(parent_sc: ScrollContainer, text: String) -> void:
	var vb: VBoxContainer = parent_sc.get_node("InnerVBox") as VBoxContainer
	vb.add_child(_section_header(text))


func _connect_preview_inputs(controls: Array, callback: Callable) -> void:
	for control_v in controls:
		var control := control_v as Control
		if control is SpinBox:
			(control as SpinBox).value_changed.connect(callback)
		elif control is OptionButton:
			(control as OptionButton).item_selected.connect(callback)
		elif control is CheckBox:
			(control as CheckBox).toggled.connect(callback)
		elif control is ColorPickerButton:
			(control as ColorPickerButton).color_changed.connect(callback)


func _form_row(label_text: String, control: Control) -> HBoxContainer:
	var hb := HBoxContainer.new()
	hb.add_theme_constant_override("separation", 12)
	var lab := Label.new()
	lab.text = label_text
	lab.custom_minimum_size = Vector2(260, 0)
	lab.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	lab.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	hb.add_child(lab)
	if control is SpinBox:
		hb.add_child(_wrap_spin_with_slider(control as SpinBox))
	elif control is CheckBox:
		control.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		hb.add_child(control)
	else:
		control.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		hb.add_child(control)
	return hb


func _wrap_spin_with_slider(spin: SpinBox) -> HBoxContainer:
	var row := HBoxContainer.new()
	row.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	row.add_theme_constant_override("separation", 6)

	var slider := HSlider.new()
	slider.min_value = spin.min_value
	slider.max_value = spin.max_value
	slider.step = spin.step
	slider.value = spin.value
	slider.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	slider.size_flags_vertical = Control.SIZE_SHRINK_CENTER
	slider.custom_minimum_size = Vector2(100, 22)
	slider.scrollable = false
	row.add_child(slider)

	var minus := Button.new()
	minus.text = "−"
	minus.tooltip_text = "Decrease"
	minus.custom_minimum_size = Vector2(36, 0)
	minus.focus_mode = Control.FOCUS_NONE
	row.add_child(minus)

	spin.custom_minimum_size = Vector2(96, 0)
	spin.size_flags_horizontal = Control.SIZE_SHRINK_END
	row.add_child(spin)

	var plus := Button.new()
	plus.text = "+"
	plus.tooltip_text = "Increase"
	plus.custom_minimum_size = Vector2(36, 0)
	plus.focus_mode = Control.FOCUS_NONE
	row.add_child(plus)

	slider.value_changed.connect(_on_settings_slider_changed.bind(spin))
	spin.value_changed.connect(_on_settings_spin_changed.bind(slider))
	minus.pressed.connect(_nudge_settings_spin.bind(spin, -1.0))
	plus.pressed.connect(_nudge_settings_spin.bind(spin, 1.0))
	return row


func _on_settings_slider_changed(value: float, spin: SpinBox) -> void:
	if not is_equal_approx(spin.value, value):
		spin.value = value


func _on_settings_spin_changed(value: float, slider: HSlider) -> void:
	if not is_equal_approx(slider.value, value):
		slider.set_value_no_signal(value)


func _nudge_settings_spin(spin: SpinBox, direction: float) -> void:
	var step: float = spin.step if spin.step > 0.0 else 1.0
	spin.value = clampf(spin.value + direction * step, spin.min_value, spin.max_value)


func _line() -> LineEdit:
	var le := LineEdit.new()
	le.clear_button_enabled = true
	return le


func _section_header(text: String) -> Control:
	var header := VBoxContainer.new()
	header.add_theme_constant_override("separation", 4)
	header.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	var spacer := Control.new()
	spacer.custom_minimum_size = Vector2(0, 10)
	header.add_child(spacer)
	var lab := Label.new()
	lab.text = text
	lab.add_theme_font_size_override("font_size", 15)
	lab.modulate = Color(0.95, 0.92, 0.85, 1.0)
	lab.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	header.add_child(lab)
	var sep := HSeparator.new()
	sep.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	header.add_child(sep)
	return header


func _section_note() -> Label:
	var lab := Label.new()
	lab.text = ""
	lab.modulate = Color(0.75, 0.75, 0.8, 1.0)
	return lab


func _spin_i(mn: int, mx: int) -> SpinBox:
	var s := SpinBox.new()
	s.min_value = mn
	s.max_value = mx
	s.step = 1
	s.rounded = true
	s.custom_minimum_size = Vector2(96, 0)
	return s


func _spin_f(mn: float, mx: float, step: float) -> SpinBox:
	var s := SpinBox.new()
	s.min_value = mn
	s.max_value = mx
	s.step = step
	s.allow_greater = false
	s.allow_lesser = false
	s.update_on_text_changed = true
	s.custom_minimum_size = Vector2(96, 0)
	return s


func _opt(items: PackedStringArray) -> OptionButton:
	var o := OptionButton.new()
	for it in items:
		o.add_item(it)
	o.custom_minimum_size = Vector2(160, 0)
	return o


func _color_picker(allow_alpha: bool = true) -> ColorPickerButton:
	var cp := ColorPickerButton.new()
	cp.edit_alpha = allow_alpha
	cp.custom_minimum_size = Vector2(140, 28)
	return cp


func _chrome_color_picker() -> ColorPickerButton:
	return _color_picker(false)


func _chrome_orientation_opt() -> OptionButton:
	return _opt(PackedStringArray(_SpdUiArt.CHROME_ORIENTATION_LABELS))


func _chrome_opacity_spin() -> SpinBox:
	return _spin_f(0.0, 1.0, 0.05)


func _rgb_only(c: Color) -> Color:
	return Color(c.r, c.g, c.b, 1.0)


func _selected_chrome_orientation(ob: OptionButton) -> String:
	if ob and ob.selected >= 0 and ob.selected < _SpdUiArt.CHROME_ORIENTATION_IDS.size():
		return _SpdUiArt.CHROME_ORIENTATION_IDS[ob.selected]
	return "normal"


## Empty talents chrome is frameless. The style list has no empty entry, so show Blank.
func _talents_chrome_dropdown_index(style_id: String) -> int:
	if style_id.strip_edges().is_empty():
		return _SpdUiArt.chrome_style_id_index("blank")
	return _SpdUiArt.chrome_style_id_index(style_id)


## Keep a stored empty talents style empty while the dropdown is still on Blank.
func _selected_talents_chrome_style() -> String:
	if (
		_talents_chrome_style == null
		or _talents_chrome_style.selected < 0
		or _talents_chrome_style.selected >= _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		return CompanionConfig.talents_chrome_style
	var style_id: String = _SpdUiArt.CHROME_STYLE_IDS[_talents_chrome_style.selected]
	if style_id == "blank" and CompanionConfig.talents_chrome_style.strip_edges().is_empty():
		return ""
	return style_id


func _find_path_label() -> Label:
	var m: MarginContainer = get_node_or_null("MarginRoot") as MarginContainer
	if m == null:
		return null
	var vb: VBoxContainer = m.get_node_or_null("VBoxOuter") as VBoxContainer
	if vb == null:
		return null
	return vb.get_node_or_null("PathHint") as Label


func _sync_from_config() -> void:
	_net_host.text = CompanionConfig.game_ws_host
	_net_port.value = CompanionConfig.game_ws_port
	_udp_port.value = CompanionConfig.streamerbot_udp_port
	_ws_recon.value = CompanionConfig.ws_reconnect_sec
	_http_on.button_pressed = CompanionConfig.http_fallback_enabled
	_http_url.text = CompanionConfig.http_fallback_url
	_http_poll.value = CompanionConfig.http_poll_interval_sec
	_render_max_fps.value = CompanionConfig.render_max_fps
	_spawn_result_file.text = CompanionConfig.spawn_result_file_path
	_spawn_result_poll.value = CompanionConfig.spawn_result_file_poll_sec
	_spawn_result_icons.button_pressed = CompanionConfig.spawn_result_file_icons
	_spend_file.text = CompanionConfig.spend_lock_file_path
	_spend_poll.value = CompanionConfig.spend_lock_poll_sec
	_spend_ind.button_pressed = CompanionConfig.spend_indicator_visible
	_spend_corner.select(clampi(CompanionConfig.spend_indicator_corner, 0, 3))
	_spend_mx.value = CompanionConfig.spend_indicator_margin_x
	_spend_my.value = CompanionConfig.spend_indicator_margin_y
	_spend_label_fs.value = CompanionConfig.spend_indicator_font_size_px
	_spend_pad_h.value = CompanionConfig.spend_indicator_padding_h_px
	_spend_pad_v.value = CompanionConfig.spend_indicator_padding_v_px
	_spend_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.spend_indicator_chrome_style)
	)
	_spend_chrome_scale.value = CompanionConfig.spend_indicator_chrome_scale
	_spend_chrome_color.color = _rgb_only(CompanionConfig.spend_indicator_chrome_color)
	_spend_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.spend_indicator_chrome_orientation)
	)
	_spend_chrome_opacity.value = CompanionConfig.spend_indicator_chrome_opacity
	_free_url.text = CompanionConfig.free_promos_http_url
	_free_poll.value = CompanionConfig.free_promos_poll_sec
	_free_vis.button_pressed = CompanionConfig.free_promos_panel_visible
	_free_corner.select(clampi(CompanionConfig.free_promos_corner, 0, 3))
	_free_mx.value = CompanionConfig.free_promos_margin_x
	_free_my.value = CompanionConfig.free_promos_margin_y
	_free_fs.value = CompanionConfig.free_promos_font_size_px
	_free_pad_h.value = CompanionConfig.free_promos_padding_h_px
	_free_pad_v.value = CompanionConfig.free_promos_padding_v_px
	_free_mw.value = CompanionConfig.free_promos_max_width_px
	_free_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.free_promos_chrome_style)
	)
	_free_chrome_scale.value = CompanionConfig.free_promos_chrome_scale
	_free_chrome_color.color = _rgb_only(CompanionConfig.free_promos_chrome_color)
	_free_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.free_promos_chrome_orientation)
	)
	_free_chrome_opacity.value = CompanionConfig.free_promos_chrome_opacity
	_talents_vis.button_pressed = CompanionConfig.talents_overlay_enabled
	_talents_pin_preview.button_pressed = CompanionConfig.preview_pin_talents
	_talents_corner.select(clampi(CompanionConfig.talents_corner, 0, 3))
	_talents_mx.value = CompanionConfig.talents_margin_x
	_talents_my.value = CompanionConfig.talents_margin_y
	_talents_scale.value = CompanionConfig.talents_scale
	_talents_h_sep.value = CompanionConfig.talents_h_separation
	_talents_v_sep.value = CompanionConfig.talents_v_separation
	_talents_pad_h.value = CompanionConfig.talents_padding_h_px
	_talents_pad_v.value = CompanionConfig.talents_padding_v_px
	_talents_chrome_style.select(
		_talents_chrome_dropdown_index(CompanionConfig.talents_chrome_style)
	)
	_talents_chrome_scale.value = CompanionConfig.talents_chrome_scale
	_talents_chrome_color.color = _rgb_only(CompanionConfig.talents_chrome_color)
	_talents_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.talents_chrome_orientation)
	)
	_talents_chrome_opacity.value = CompanionConfig.talents_chrome_opacity
	_dp_vis.button_pressed = CompanionConfig.double_points_panel_visible
	_dp_poll.value = CompanionConfig.double_points_poll_sec
	_dp_corner.select(clampi(CompanionConfig.double_points_corner, 0, 3))
	_dp_mx.value = CompanionConfig.double_points_margin_x
	_dp_my.value = CompanionConfig.double_points_margin_y
	_dp_pad_h.value = CompanionConfig.double_points_padding_h_px
	_dp_pad_v.value = CompanionConfig.double_points_padding_v_px
	_dp_fs.value = CompanionConfig.double_points_font_size_px
	_dp_color.color = CompanionConfig.double_points_font_color
	_dp_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.double_points_chrome_style)
	)
	_dp_chrome_scale.value = CompanionConfig.double_points_chrome_scale
	_dp_chrome_color.color = _rgb_only(CompanionConfig.double_points_chrome_color)
	_dp_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.double_points_chrome_orientation)
	)
	_dp_chrome_opacity.value = CompanionConfig.double_points_chrome_opacity
	_nine_vis.button_pressed = CompanionConfig.nine_challenge_deaths_panel_visible
	_nine_poll.value = CompanionConfig.nine_challenge_deaths_poll_sec
	_nine_corner.select(clampi(CompanionConfig.nine_challenge_deaths_corner, 0, 3))
	_nine_mx.value = CompanionConfig.nine_challenge_deaths_margin_x
	_nine_my.value = CompanionConfig.nine_challenge_deaths_margin_y
	_nine_pad_h.value = CompanionConfig.nine_challenge_deaths_padding_h_px
	_nine_pad_v.value = CompanionConfig.nine_challenge_deaths_padding_v_px
	_nine_fs.value = CompanionConfig.nine_challenge_deaths_font_size_px
	_nine_color.color = CompanionConfig.nine_challenge_deaths_font_color
	_nine_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.nine_challenge_deaths_chrome_style)
	)
	_nine_chrome_scale.value = CompanionConfig.nine_challenge_deaths_chrome_scale
	_nine_chrome_color.color = _rgb_only(CompanionConfig.nine_challenge_deaths_chrome_color)
	_nine_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(
			CompanionConfig.nine_challenge_deaths_chrome_orientation
		)
	)
	_nine_chrome_opacity.value = CompanionConfig.nine_challenge_deaths_chrome_opacity
	_soon_vis.button_pressed = CompanionConfig.starting_soon_visible
	_soon_x.value = CompanionConfig.starting_soon_x_px
	_soon_y.value = CompanionConfig.starting_soon_y_px
	_soon_scale.value = CompanionConfig.starting_soon_scale
	_vc_vis.button_pressed = CompanionConfig.viewer_counts_panel_visible
	_vc_twitch.button_pressed = CompanionConfig.viewer_counts_show_twitch
	_vc_youtube.button_pressed = CompanionConfig.viewer_counts_show_youtube
	_vc_tiktok.button_pressed = CompanionConfig.viewer_counts_show_tiktok
	_select_option(_vc_layout, CompanionConfig.viewer_counts_layout_mode)
	_vc_icons.button_pressed = CompanionConfig.viewer_counts_show_icons
	_vc_corner.select(clampi(CompanionConfig.viewer_counts_corner, 0, 3))
	_vc_mx.value = CompanionConfig.viewer_counts_margin_x
	_vc_my.value = CompanionConfig.viewer_counts_margin_y
	_vc_pad_h.value = CompanionConfig.viewer_counts_padding_h_px
	_vc_pad_v.value = CompanionConfig.viewer_counts_padding_v_px
	_vc_fs.value = CompanionConfig.viewer_counts_font_size_px
	_vc_color.color = CompanionConfig.viewer_counts_font_color
	_vc_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.viewer_counts_chrome_style)
	)
	_vc_chrome_scale.value = CompanionConfig.viewer_counts_chrome_scale
	_vc_chrome_color.color = _rgb_only(CompanionConfig.viewer_counts_chrome_color)
	_vc_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.viewer_counts_chrome_orientation)
	)
	_vc_chrome_opacity.value = CompanionConfig.viewer_counts_chrome_opacity
	_vc_tw_poll.value = CompanionConfig.viewer_counts_twitch_poll_sec
	_vc_tw_id.text = CompanionConfig.viewer_counts_twitch_client_id
	_vc_tw_secret.text = CompanionConfig.viewer_counts_twitch_client_secret
	_vc_tw_channel.text = CompanionConfig.viewer_counts_twitch_channel
	_vc_yt_poll.value = CompanionConfig.viewer_counts_youtube_poll_sec
	_vc_yt_search.value = CompanionConfig.viewer_counts_youtube_search_sec
	_vc_yt_key.text = CompanionConfig.viewer_counts_youtube_api_key
	_vc_yt_channel.text = CompanionConfig.viewer_counts_youtube_channel_id
	_vc_tt_poll.value = CompanionConfig.viewer_counts_tiktok_poll_sec
	_vc_caster_url.text = CompanionConfig.viewer_counts_casterlabs_url
	_sm_on.button_pressed = CompanionConfig.summon_march_enabled
	_sm_url.text = CompanionConfig.summon_march_base_url
	_sm_poll.value = CompanionConfig.summon_march_poll_sec
	_sm_skip.button_pressed = CompanionConfig.summon_march_skip_backlog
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
	_best_on.button_pressed = CompanionConfig.bestiary_hud_enabled
	_best_url.text = CompanionConfig.bestiary_base_url
	_best_poll.value = CompanionConfig.bestiary_poll_sec
	_best_sprint.button_pressed = CompanionConfig.bestiary_show_sprint_chip
	_best_heat.button_pressed = CompanionConfig.bestiary_show_heat_chip
	_best_hall.button_pressed = CompanionConfig.bestiary_show_hall
	_best_zx.value = CompanionConfig.bestiary_zone_x_px
	_best_zy.value = CompanionConfig.bestiary_zone_y_px
	_best_zw.value = CompanionConfig.bestiary_zone_width_px
	_best_zh.value = CompanionConfig.bestiary_zone_height_px
	_best_zbm.value = CompanionConfig.bestiary_zone_bottom_margin_px
	_best_pad.value = CompanionConfig.bestiary_panel_pad_px
	_best_hud_scale.value = CompanionConfig.bestiary_hud_scale
	_best_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.bestiary_chrome_style)
	)
	_best_chrome_scale.value = CompanionConfig.bestiary_chrome_scale
	_best_chrome_color.color = _rgb_only(CompanionConfig.bestiary_chrome_color)
	_best_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.bestiary_chrome_orientation)
	)
	_best_chrome_opacity.value = CompanionConfig.bestiary_chrome_opacity
	_best_bar_w.value = CompanionConfig.bestiary_exp_bar_width_px
	_best_bar_hs.value = CompanionConfig.bestiary_exp_bar_height_scale
	_best_compact.button_pressed = CompanionConfig.bestiary_use_compact_exp_bar
	_best_header_fmt.text = CompanionConfig.bestiary_header_format
	_best_zone_fs.value = CompanionConfig.bestiary_zone_font_size_px
	_best_chip_fs.value = CompanionConfig.bestiary_chip_font_size_px
	_best_chip_name_max.value = CompanionConfig.bestiary_chip_name_max_chars
	_best_hall_name_max.value = CompanionConfig.bestiary_hall_name_max_chars
	_best_trunc_names.button_pressed = CompanionConfig.bestiary_truncate_names
	_best_xp_text.button_pressed = CompanionConfig.bestiary_show_xp_text
	_best_xp_over.button_pressed = CompanionConfig.bestiary_xp_text_over_bar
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
	_refresh_audio_devices()
	_audio_volume.value = CompanionConfig.audio_volume
	_audio_mute.button_pressed = CompanionConfig.audio_mute
	_shatter_sfx_on.button_pressed = CompanionConfig.shatter_sfx_enabled
	_remote_on.button_pressed = CompanionConfig.remote_settings_enabled
	_remote_url.text = CompanionConfig.remote_settings_base_url
	_remote_poll.value = CompanionConfig.remote_settings_poll_sec
	_remote_push.button_pressed = CompanionConfig.remote_settings_push_on_save
	_refresh_remote_status()
	_obs_on.button_pressed = CompanionConfig.obs_scene_sync_enabled
	_obs_host.text = CompanionConfig.obs_ws_host
	_obs_port.value = CompanionConfig.obs_ws_port
	_obs_pw.text = CompanionConfig.obs_ws_password
	_obs_scene.text = CompanionConfig.obs_pause_scene_name
	_obs_main_scene.text = CompanionConfig.obs_main_scene_name
	_obs_log_scene.button_pressed = CompanionConfig.obs_log_program_scene
	_obs_recon.value = CompanionConfig.obs_reconnect_sec
	_win_transparent.button_pressed = CompanionConfig.window_per_pixel_transparency_enabled
	_win_chroma_h.button_pressed = CompanionConfig.horizontal_chroma_fill_enabled
	_lw_bottom.value = CompanionConfig.live_water_bottom_bar_px
	_lw_left.value = CompanionConfig.live_water_left_strip_px
	_lw_left_top.value = CompanionConfig.live_water_left_strip_top_px
	_lw_grad_start.value = CompanionConfig.live_water_gradient_fade_start
	_lw_grad_end.value = CompanionConfig.live_water_gradient_fade_end
	_lw_feather_v.value = CompanionConfig.live_water_edge_feather_v_px
	_lw_top.value = CompanionConfig.live_water_top_bar_px
	_lw_top_grad_start.value = CompanionConfig.live_water_top_gradient_fade_start
	_lw_top_grad_end.value = CompanionConfig.live_water_top_gradient_fade_end
	_lw_top_feather_v.value = CompanionConfig.live_water_top_edge_feather_v_px

	_pending_udp.button_pressed = CompanionConfig.show_pending_udp_alerts
	_hud_status_panel.button_pressed = CompanionConfig.hud_status_panel_visible
	_aq_max.value = CompanionConfig.alert_queue_max
	_hold.value = CompanionConfig.alert_hold_sec
	_fade_in.value = CompanionConfig.alert_fade_in_sec
	_fade_out.value = CompanionConfig.alert_fade_out_sec
	_hold_free.value = CompanionConfig.alert_hold_sec_when_free
	_fade_in_free.value = CompanionConfig.alert_fade_in_sec_when_free
	_fade_out_free.value = CompanionConfig.alert_fade_out_sec_when_free
	_ping_alerts.button_pressed = CompanionConfig.show_ping_alerts
	_fail_alerts.button_pressed = CompanionConfig.show_failed_command_alerts
	_az_x.value = CompanionConfig.alert_zone_x_px
	_az_y.value = CompanionConfig.alert_zone_y_px
	_az_w.value = CompanionConfig.alert_zone_width_px
	_az_h.value = CompanionConfig.alert_zone_height_px
	_az_bm.value = CompanionConfig.alert_zone_bottom_margin_px
	_select_option(_ata, CompanionConfig.alert_text_align.to_lower())
	_alert_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.alert_chrome_style)
	)
	_alert_chrome_scale.value = CompanionConfig.alert_chrome_scale
	_alert_chrome_color.color = _rgb_only(CompanionConfig.alert_chrome_color)
	_alert_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.alert_chrome_orientation)
	)
	_alert_chrome_opacity.value = CompanionConfig.alert_chrome_opacity
	_alert_title_fs.value = CompanionConfig.alert_title_font_size_px
	_alert_subtitle_fs.value = CompanionConfig.alert_subtitle_font_size_px
	_alert_pad_h.value = CompanionConfig.alert_padding_h_px
	_alert_pad_v.value = CompanionConfig.alert_padding_v_px
	_alert_icon_sz.value = CompanionConfig.alert_command_icon_size_px
	_mob_idle_fps.value = CompanionConfig.alert_mob_idle_anim_fps

	_custom_alerts_on.button_pressed = CompanionConfig.custom_alerts_enabled
	_custom_alerts_interval.value = CompanionConfig.custom_alerts_interval_sec
	_custom_alerts_hold.value = CompanionConfig.custom_alerts_hold_sec
	_custom_alerts_draft = CompanionConfig.duplicate_custom_alerts()
	_custom_alerts_selected_index = 0
	_rebuild_custom_alerts_editor()
	_alert_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_alerts)
	_tip_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_tip_toasts)

	_paid_on.button_pressed = CompanionConfig.paid_notice_enabled
	_paid_qmax.value = CompanionConfig.paid_notice_queue_max
	_paid_ttl.value = CompanionConfig.paid_notice_default_ttl_sec
	_paid_fade_in.value = CompanionConfig.paid_notice_fade_in_sec
	_paid_fade_out.value = CompanionConfig.paid_notice_fade_out_sec
	_paid_zx.value = CompanionConfig.paid_notice_zone_x_px
	_paid_zy.value = CompanionConfig.paid_notice_zone_y_px
	_paid_zw.value = CompanionConfig.paid_notice_zone_width_px
	_paid_zh.value = CompanionConfig.paid_notice_zone_height_px
	_paid_zbm.value = CompanionConfig.paid_notice_zone_bottom_margin_px
	_paid_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.paid_notice_chrome_style)
	)
	_paid_chrome_scale.value = CompanionConfig.paid_notice_chrome_scale
	_paid_chrome_color.color = _rgb_only(CompanionConfig.paid_notice_chrome_color)
	_paid_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.paid_notice_chrome_orientation)
	)
	_paid_chrome_opacity.value = CompanionConfig.paid_notice_chrome_opacity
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
	_paid_superchat.button_pressed = CompanionConfig.paid_notice_enable_superchat
	_paid_gifted.button_pressed = CompanionConfig.paid_notice_enable_gifted_membership
	_paid_sub.button_pressed = CompanionConfig.paid_notice_enable_sub
	_paid_highlight.button_pressed = CompanionConfig.paid_notice_enable_highlight
	_paid_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_paid_notices)

	_first_words_on.button_pressed = CompanionConfig.first_words_enabled
	_first_words_qmax.value = CompanionConfig.first_words_queue_max
	_first_words_ttl.value = CompanionConfig.first_words_default_ttl_sec
	_first_words_fade_in.value = CompanionConfig.first_words_fade_in_sec
	_first_words_fade_out.value = CompanionConfig.first_words_fade_out_sec
	_first_words_zx.value = CompanionConfig.first_words_zone_x_px
	_first_words_zy.value = CompanionConfig.first_words_zone_y_px
	_first_words_zw.value = CompanionConfig.first_words_zone_width_px
	_first_words_zh.value = CompanionConfig.first_words_zone_height_px
	_first_words_zbm.value = CompanionConfig.first_words_zone_bottom_margin_px
	_first_words_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.first_words_chrome_style)
	)
	_first_words_chrome_scale.value = CompanionConfig.first_words_chrome_scale
	_first_words_chrome_color.color = _rgb_only(CompanionConfig.first_words_chrome_color)
	_first_words_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.first_words_chrome_orientation)
	)
	_first_words_chrome_opacity.value = CompanionConfig.first_words_chrome_opacity
	_first_words_font_size.value = CompanionConfig.first_words_font_size_px
	_first_words_font_color.color = CompanionConfig.first_words_font_color
	_first_words_shadow.button_pressed = CompanionConfig.first_words_text_shadow
	_first_words_pad_h.value = CompanionConfig.first_words_padding_h_px
	_first_words_pad_v.value = CompanionConfig.first_words_padding_v_px
	_first_words_align.select(1 if CompanionConfig.first_words_text_align == "center" else 0)
	_first_words_pop_scale.button_pressed = CompanionConfig.first_words_pop_scale
	_first_words_preview_pin.set_pressed_no_signal(CompanionConfig.preview_pin_first_words)

	_id_on.button_pressed = CompanionConfig.id_overlay_enabled
	_iz_x.value = CompanionConfig.id_zone_x_px
	_iz_y.value = CompanionConfig.id_zone_y_px
	_iz_w.value = CompanionConfig.id_zone_width_px
	_iz_h.value = CompanionConfig.id_zone_height_px
	_iz_bm.value = CompanionConfig.id_zone_bottom_margin_px
	_id_cw.value = CompanionConfig.id_cell_width_px
	_id_ch.value = CompanionConfig.id_cell_height_px
	_id_pad.value = CompanionConfig.id_cell_padding_px
	_id_iconf.value = CompanionConfig.id_known_icon_fraction
	_id_flow.value = CompanionConfig.id_flow_h_separation_px
	_id_block.value = CompanionConfig.id_block_separation_px
	_icon_cell_bg.color = CompanionConfig.icon_cell_background_color

	var active_goal_c := CompanionConfig.earnings_goal_cents
	if EarningsState and EarningsState.flask_connected and EarningsState.goal_cents > 0:
		active_goal_c = EarningsState.goal_cents
	_earn_goal_usd.value = float(active_goal_c) / 100.0
	_earn_on.button_pressed = CompanionConfig.earnings_enabled
	_earn_track_yt.button_pressed = CompanionConfig.earnings_track_youtube
	_earn_track_tw.button_pressed = CompanionConfig.earnings_track_twitch
	_earn_url.text = CompanionConfig.earnings_base_url
	_earn_poll.value = CompanionConfig.earnings_poll_sec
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
	_earn_zx.value = CompanionConfig.earnings_zone_x_px
	_earn_zy.value = CompanionConfig.earnings_zone_y_px
	_earn_zw.value = CompanionConfig.earnings_zone_width_px
	_earn_zh.value = CompanionConfig.earnings_zone_height_px
	_earn_zbm.value = CompanionConfig.earnings_zone_bottom_margin_px
	_earn_hud_scale.value = CompanionConfig.earnings_hud_scale
	_earn_chrome_style.select(
		_SpdUiArt.chrome_style_id_index(CompanionConfig.earnings_chrome_style)
	)
	_earn_chrome_scale.value = CompanionConfig.earnings_chrome_scale
	_earn_chrome_color.color = _rgb_only(CompanionConfig.earnings_chrome_color)
	_earn_chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(CompanionConfig.earnings_chrome_orientation)
	)
	_earn_chrome_opacity.value = CompanionConfig.earnings_chrome_opacity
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
	_refresh_earnings_status()

	_chrome_draft = CompanionConfig.duplicate_chrome_boxes_for_profile(_chrome_profile_name())
	if _chrome_layout_pick:
		_chrome_layout_pick.select(_chrome_layout_profile_idx)
	_rebuild_chrome_tabs()

	_sync_scene_gates_from_config()
	_sync_vertical_from_config()
	_refresh_profiles_list()

	var path_l := _find_path_label()
	if path_l:
		path_l.text = (
			"Saved to: %s — shipped defaults rev %d (%s) — F2 toggles this window · F4 vertical"
			% [
				CompanionConfig.SETTINGS_PATH,
				CompanionConfig.defaults_revision,
				CompanionConfig.SHIPPED_DEFAULTS_PATH,
			]
		)


func _chrome_profile_name() -> StringName:
	return (
		CompanionConfig.LAYOUT_VERTICAL
		if _chrome_layout_profile_idx == 1
		else CompanionConfig.LAYOUT_MAIN
	)


func _on_chrome_layout_picked(index: int) -> void:
	_flush_chrome_editors_into_draft()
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


func _sync_vertical_from_config() -> void:
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()
	_vert_enabled.button_pressed = CompanionConfig.vertical_window_enabled
	_vert_show_live.button_pressed = L.show_live_water
	_vert_show_title.button_pressed = L.show_title
	_vert_show_chrome.button_pressed = L.show_chrome_boxes
	_vert_show_id.button_pressed = L.show_id_overlay
	_vert_show_alerts.button_pressed = L.show_alerts
	_vert_show_tips.button_pressed = L.show_tip_toasts
	_vert_show_paid.button_pressed = L.show_paid_notices
	_vert_show_first_words.button_pressed = L.show_first_words
	_vert_show_bestiary.button_pressed = L.show_bestiary
	_vert_show_march.button_pressed = L.show_summon_march
	_vert_show_spend.button_pressed = L.show_spend_indicator
	_vert_hide_spend_off.button_pressed = L.hide_spend_when_off
	_vert_show_free.button_pressed = L.show_free_promos
	_vert_show_double.button_pressed = L.show_double_points
	_vert_show_nine.button_pressed = L.show_nine_challenge_deaths
	_vert_show_viewers.button_pressed = L.show_viewer_counts
	_vert_show_soon.button_pressed = L.show_starting_soon
	_vert_show_talents.button_pressed = L.show_talents
	_vtalents_corner.select(clampi(L.talents_corner, 0, 3))
	_vtalents_mx.value = L.talents_margin_x
	_vtalents_my.value = L.talents_margin_y
	_vert_show_earnings.button_pressed = L.show_earnings
	_vez_x.value = L.earnings_zone_x_px
	_vez_y.value = L.earnings_zone_y_px
	_vez_w.value = L.earnings_zone_width_px
	_vez_h.value = L.earnings_zone_height_px
	_vez_bm.value = L.earnings_zone_bottom_margin_px
	_vsoon_x.value = L.starting_soon_x_px
	_vsoon_y.value = L.starting_soon_y_px
	_vsoon_scale.value = L.starting_soon_scale
	_vaz_x.value = L.alert_zone_x_px
	_vaz_y.value = L.alert_zone_y_px
	_vaz_w.value = L.alert_zone_width_px
	_vaz_h.value = L.alert_zone_height_px
	_vaz_bm.value = L.alert_zone_bottom_margin_px
	_viz_x.value = L.id_zone_x_px
	_viz_y.value = L.id_zone_y_px
	_viz_w.value = L.id_zone_width_px
	_viz_h.value = L.id_zone_height_px
	_viz_bm.value = L.id_zone_bottom_margin_px
	_vbz_x.value = L.bestiary_zone_x_px
	_vbz_y.value = L.bestiary_zone_y_px
	_vbz_w.value = L.bestiary_zone_width_px
	_vbz_h.value = L.bestiary_zone_height_px
	_vbz_bm.value = L.bestiary_zone_bottom_margin_px
	_vpz_x.value = L.paid_notice_zone_x_px
	_vpz_y.value = L.paid_notice_zone_y_px
	_vpz_w.value = L.paid_notice_zone_width_px
	_vpz_h.value = L.paid_notice_zone_height_px
	_vpz_bm.value = L.paid_notice_zone_bottom_margin_px
	_vfwz_x.value = L.first_words_zone_x_px
	_vfwz_y.value = L.first_words_zone_y_px
	_vfwz_w.value = L.first_words_zone_width_px
	_vfwz_h.value = L.first_words_zone_height_px
	_vfwz_bm.value = L.first_words_zone_bottom_margin_px
	_vlw_bottom.value = L.live_water_bottom_bar_px
	_vlw_left.value = L.live_water_left_strip_px
	_vlw_left_top.value = L.live_water_left_strip_top_px
	_vlw_grad_start.value = L.live_water_gradient_fade_start
	_vlw_grad_end.value = L.live_water_gradient_fade_end
	_vlw_feather_v.value = L.live_water_edge_feather_v_px
	_vlw_top.value = L.live_water_top_bar_px
	_vlw_top_grad_start.value = L.live_water_top_gradient_fade_start
	_vlw_top_grad_end.value = L.live_water_top_gradient_fade_end
	_vlw_top_feather_v.value = L.live_water_top_edge_feather_v_px
	_vspend_corner.select(clampi(L.spend_indicator_corner, 0, 3))
	_vspend_mx.value = L.spend_indicator_margin_x
	_vspend_my.value = L.spend_indicator_margin_y
	_vfree_corner.select(clampi(L.free_promos_corner, 0, 3))
	_vfree_mx.value = L.free_promos_margin_x
	_vfree_my.value = L.free_promos_margin_y
	_vdp_corner.select(clampi(L.double_points_corner, 0, 3))
	_vdp_mx.value = L.double_points_margin_x
	_vdp_my.value = L.double_points_margin_y
	_vnine_corner.select(clampi(L.nine_challenge_deaths_corner, 0, 3))
	_vnine_mx.value = L.nine_challenge_deaths_margin_x
	_vnine_my.value = L.nine_challenge_deaths_margin_y
	_vviewers_corner.select(clampi(L.viewer_counts_corner, 0, 3))
	_vviewers_mx.value = L.viewer_counts_margin_x
	_vviewers_my.value = L.viewer_counts_margin_y


func _apply_vertical_to_config() -> void:
	CompanionConfig.vertical_window_enabled = _vert_enabled.button_pressed
	var L: UiLayoutData = CompanionConfig.vertical_layout
	if L == null:
		L = UiLayoutData.default_vertical()
		CompanionConfig.vertical_layout = L
	L.show_live_water = _vert_show_live.button_pressed
	L.show_title = _vert_show_title.button_pressed
	L.show_chrome_boxes = _vert_show_chrome.button_pressed
	L.show_id_overlay = _vert_show_id.button_pressed
	L.show_alerts = _vert_show_alerts.button_pressed
	L.show_tip_toasts = _vert_show_tips.button_pressed
	L.show_paid_notices = _vert_show_paid.button_pressed
	L.show_first_words = _vert_show_first_words.button_pressed
	L.show_bestiary = _vert_show_bestiary.button_pressed
	L.show_summon_march = _vert_show_march.button_pressed
	L.show_spend_indicator = _vert_show_spend.button_pressed
	L.hide_spend_when_off = _vert_hide_spend_off.button_pressed
	L.show_free_promos = _vert_show_free.button_pressed
	L.show_double_points = _vert_show_double.button_pressed
	L.show_nine_challenge_deaths = _vert_show_nine.button_pressed
	L.show_viewer_counts = _vert_show_viewers.button_pressed
	L.show_starting_soon = _vert_show_soon.button_pressed
	L.show_talents = _vert_show_talents.button_pressed
	L.talents_corner = clampi(_vtalents_corner.selected, 0, 3)
	L.talents_margin_x = int(_vtalents_mx.value)
	L.talents_margin_y = int(_vtalents_my.value)
	L.show_earnings = _vert_show_earnings.button_pressed
	L.earnings_zone_x_px = int(_vez_x.value)
	L.earnings_zone_y_px = int(_vez_y.value)
	L.earnings_zone_width_px = int(_vez_w.value)
	L.earnings_zone_height_px = int(_vez_h.value)
	L.earnings_zone_bottom_margin_px = int(_vez_bm.value)
	L.starting_soon_x_px = int(_vsoon_x.value)
	L.starting_soon_y_px = int(_vsoon_y.value)
	L.starting_soon_scale = clampf(float(_vsoon_scale.value), 0.25, 12.0)
	L.alert_zone_x_px = int(_vaz_x.value)
	L.alert_zone_y_px = int(_vaz_y.value)
	L.alert_zone_width_px = int(_vaz_w.value)
	L.alert_zone_height_px = int(_vaz_h.value)
	L.alert_zone_bottom_margin_px = int(_vaz_bm.value)
	L.id_zone_x_px = int(_viz_x.value)
	L.id_zone_y_px = int(_viz_y.value)
	L.id_zone_width_px = int(_viz_w.value)
	L.id_zone_height_px = int(_viz_h.value)
	L.id_zone_bottom_margin_px = int(_viz_bm.value)
	L.bestiary_zone_x_px = int(_vbz_x.value)
	L.bestiary_zone_y_px = int(_vbz_y.value)
	L.bestiary_zone_width_px = int(_vbz_w.value)
	L.bestiary_zone_height_px = int(_vbz_h.value)
	L.bestiary_zone_bottom_margin_px = int(_vbz_bm.value)
	L.paid_notice_zone_x_px = int(_vpz_x.value)
	L.paid_notice_zone_y_px = int(_vpz_y.value)
	L.paid_notice_zone_width_px = int(_vpz_w.value)
	L.paid_notice_zone_height_px = int(_vpz_h.value)
	L.paid_notice_zone_bottom_margin_px = int(_vpz_bm.value)
	L.first_words_zone_x_px = int(_vfwz_x.value)
	L.first_words_zone_y_px = int(_vfwz_y.value)
	L.first_words_zone_width_px = int(_vfwz_w.value)
	L.first_words_zone_height_px = int(_vfwz_h.value)
	L.first_words_zone_bottom_margin_px = int(_vfwz_bm.value)
	L.live_water_bottom_bar_px = int(_vlw_bottom.value)
	L.live_water_left_strip_px = int(_vlw_left.value)
	L.live_water_left_strip_top_px = int(_vlw_left_top.value)
	var gs := clampf(float(_vlw_grad_start.value), 0.0, 1.0)
	var ge := clampf(float(_vlw_grad_end.value), 0.0, 1.0)
	if ge < gs:
		ge = gs
	L.live_water_gradient_fade_start = gs
	L.live_water_gradient_fade_end = ge
	L.live_water_edge_feather_v_px = clampi(int(_vlw_feather_v.value), 0, 2048)
	L.live_water_top_bar_px = int(_vlw_top.value)
	var tgs := clampf(float(_vlw_top_grad_start.value), 0.0, 1.0)
	var tge := clampf(float(_vlw_top_grad_end.value), 0.0, 1.0)
	if tge > tgs:
		tge = tgs
	L.live_water_top_gradient_fade_start = tgs
	L.live_water_top_gradient_fade_end = tge
	L.live_water_top_edge_feather_v_px = clampi(int(_vlw_top_feather_v.value), 0, 2048)
	L.spend_indicator_corner = clampi(_vspend_corner.selected, 0, 3)
	L.spend_indicator_margin_x = int(_vspend_mx.value)
	L.spend_indicator_margin_y = int(_vspend_my.value)
	L.free_promos_corner = clampi(_vfree_corner.selected, 0, 3)
	L.free_promos_margin_x = int(_vfree_mx.value)
	L.free_promos_margin_y = int(_vfree_my.value)
	L.double_points_corner = clampi(_vdp_corner.selected, 0, 3)
	L.double_points_margin_x = int(_vdp_mx.value)
	L.double_points_margin_y = int(_vdp_my.value)
	L.nine_challenge_deaths_corner = clampi(_vnine_corner.selected, 0, 3)
	L.nine_challenge_deaths_margin_x = int(_vnine_mx.value)
	L.nine_challenge_deaths_margin_y = int(_vnine_my.value)
	L.viewer_counts_corner = clampi(_vviewers_corner.selected, 0, 3)
	L.viewer_counts_margin_x = int(_vviewers_mx.value)
	L.viewer_counts_margin_y = int(_vviewers_my.value)


func _select_option(ob: OptionButton, value: String) -> void:
	for i in range(ob.item_count):
		if ob.get_item_text(i).to_lower() == value:
			ob.select(i)
			return
	ob.select(0)


func _on_apply_pressed() -> void:
	CompanionConfig.game_ws_host = _net_host.text.strip_edges()
	CompanionConfig.game_ws_port = int(_net_port.value)
	CompanionConfig.streamerbot_udp_port = int(_udp_port.value)
	CompanionConfig.ws_reconnect_sec = float(_ws_recon.value)
	CompanionConfig.http_fallback_enabled = _http_on.button_pressed
	CompanionConfig.http_fallback_url = _http_url.text.strip_edges()
	CompanionConfig.http_poll_interval_sec = float(_http_poll.value)
	CompanionConfig.render_max_fps = clampi(int(_render_max_fps.value), 0, 480)
	CompanionConfig.spawn_result_file_path = _spawn_result_file.text.strip_edges()
	CompanionConfig.spawn_result_file_poll_sec = float(_spawn_result_poll.value)
	CompanionConfig.spawn_result_file_icons = _spawn_result_icons.button_pressed
	CompanionConfig.spend_lock_file_path = _spend_file.text.strip_edges()
	CompanionConfig.spend_lock_poll_sec = float(_spend_poll.value)
	CompanionConfig.spend_indicator_visible = _spend_ind.button_pressed
	CompanionConfig.spend_indicator_corner = clampi(_spend_corner.selected, 0, 3)
	CompanionConfig.spend_indicator_margin_x = int(_spend_mx.value)
	CompanionConfig.spend_indicator_margin_y = int(_spend_my.value)
	CompanionConfig.spend_indicator_font_size_px = clampi(int(_spend_label_fs.value), 8, 64)
	CompanionConfig.spend_indicator_padding_h_px = clampi(int(_spend_pad_h.value), 0, 64)
	CompanionConfig.spend_indicator_padding_v_px = clampi(int(_spend_pad_v.value), 0, 64)
	if (
		_spend_chrome_style.selected >= 0
		and _spend_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.spend_indicator_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_spend_chrome_style.selected]
		)
	CompanionConfig.spend_indicator_chrome_scale = clampf(
		float(_spend_chrome_scale.value), 0.5, 4.0
	)
	CompanionConfig.spend_indicator_chrome_color = _rgb_only(_spend_chrome_color.color)
	CompanionConfig.spend_indicator_chrome_orientation = _selected_chrome_orientation(
		_spend_chrome_orientation
	)
	CompanionConfig.spend_indicator_chrome_opacity = clampf(
		float(_spend_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.free_promos_http_url = _free_url.text.strip_edges()
	CompanionConfig.free_promos_poll_sec = maxf(0.5, float(_free_poll.value))
	CompanionConfig.free_promos_panel_visible = _free_vis.button_pressed
	CompanionConfig.free_promos_corner = clampi(_free_corner.selected, 0, 3)
	CompanionConfig.free_promos_margin_x = int(_free_mx.value)
	CompanionConfig.free_promos_margin_y = int(_free_my.value)
	CompanionConfig.free_promos_font_size_px = clampi(int(_free_fs.value), 8, 36)
	CompanionConfig.free_promos_padding_h_px = clampi(int(_free_pad_h.value), 0, 64)
	CompanionConfig.free_promos_padding_v_px = clampi(int(_free_pad_v.value), 0, 64)
	CompanionConfig.free_promos_max_width_px = clampi(int(_free_mw.value), 160, 1600)
	if (
		_free_chrome_style.selected >= 0
		and _free_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.free_promos_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_free_chrome_style.selected]
		)
	CompanionConfig.free_promos_chrome_scale = clampf(float(_free_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.free_promos_chrome_color = _rgb_only(_free_chrome_color.color)
	CompanionConfig.free_promos_chrome_orientation = _selected_chrome_orientation(
		_free_chrome_orientation
	)
	CompanionConfig.free_promos_chrome_opacity = clampf(
		float(_free_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.talents_overlay_enabled = _talents_vis.button_pressed
	CompanionConfig.set_preview_pin("talents", _talents_pin_preview.button_pressed)
	CompanionConfig.talents_corner = clampi(_talents_corner.selected, 0, 3)
	CompanionConfig.talents_margin_x = int(_talents_mx.value)
	CompanionConfig.talents_margin_y = int(_talents_my.value)
	CompanionConfig.talents_scale = clampf(float(_talents_scale.value), 0.5, 6.0)
	CompanionConfig.talents_h_separation = clampi(int(_talents_h_sep.value), 0, 32)
	CompanionConfig.talents_v_separation = clampi(int(_talents_v_sep.value), 0, 32)
	CompanionConfig.talents_padding_h_px = clampi(int(_talents_pad_h.value), 0, 64)
	CompanionConfig.talents_padding_v_px = clampi(int(_talents_pad_v.value), 0, 64)
	CompanionConfig.talents_chrome_style = _selected_talents_chrome_style()
	CompanionConfig.talents_chrome_scale = clampf(
		float(_talents_chrome_scale.value), 0.5, 4.0
	)
	CompanionConfig.talents_chrome_color = _rgb_only(_talents_chrome_color.color)
	CompanionConfig.talents_chrome_orientation = _selected_chrome_orientation(
		_talents_chrome_orientation
	)
	CompanionConfig.talents_chrome_opacity = clampf(
		float(_talents_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.double_points_panel_visible = _dp_vis.button_pressed
	CompanionConfig.double_points_poll_sec = maxf(0.5, float(_dp_poll.value))
	CompanionConfig.double_points_corner = clampi(_dp_corner.selected, 0, 3)
	CompanionConfig.double_points_margin_x = int(_dp_mx.value)
	CompanionConfig.double_points_margin_y = int(_dp_my.value)
	CompanionConfig.double_points_padding_h_px = clampi(int(_dp_pad_h.value), 0, 64)
	CompanionConfig.double_points_padding_v_px = clampi(int(_dp_pad_v.value), 0, 64)
	CompanionConfig.double_points_font_size_px = clampi(int(_dp_fs.value), 8, 48)
	CompanionConfig.double_points_font_color = _dp_color.color
	if _dp_chrome_style.selected >= 0 and _dp_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size():
		CompanionConfig.double_points_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_dp_chrome_style.selected]
		)
	CompanionConfig.double_points_chrome_scale = clampf(float(_dp_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.double_points_chrome_color = _rgb_only(_dp_chrome_color.color)
	CompanionConfig.double_points_chrome_orientation = _selected_chrome_orientation(
		_dp_chrome_orientation
	)
	CompanionConfig.double_points_chrome_opacity = clampf(
		float(_dp_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.nine_challenge_deaths_panel_visible = _nine_vis.button_pressed
	CompanionConfig.nine_challenge_deaths_poll_sec = maxf(0.5, float(_nine_poll.value))
	CompanionConfig.nine_challenge_deaths_corner = clampi(_nine_corner.selected, 0, 3)
	CompanionConfig.nine_challenge_deaths_margin_x = int(_nine_mx.value)
	CompanionConfig.nine_challenge_deaths_margin_y = int(_nine_my.value)
	CompanionConfig.nine_challenge_deaths_padding_h_px = clampi(int(_nine_pad_h.value), 0, 64)
	CompanionConfig.nine_challenge_deaths_padding_v_px = clampi(int(_nine_pad_v.value), 0, 64)
	CompanionConfig.nine_challenge_deaths_font_size_px = clampi(int(_nine_fs.value), 8, 48)
	CompanionConfig.nine_challenge_deaths_font_color = _nine_color.color
	if (
		_nine_chrome_style.selected >= 0
		and _nine_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.nine_challenge_deaths_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_nine_chrome_style.selected]
		)
	CompanionConfig.nine_challenge_deaths_chrome_scale = clampf(
		float(_nine_chrome_scale.value), 0.5, 4.0
	)
	CompanionConfig.nine_challenge_deaths_chrome_color = _rgb_only(_nine_chrome_color.color)
	CompanionConfig.nine_challenge_deaths_chrome_orientation = _selected_chrome_orientation(
		_nine_chrome_orientation
	)
	CompanionConfig.nine_challenge_deaths_chrome_opacity = clampf(
		float(_nine_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.starting_soon_visible = _soon_vis.button_pressed
	CompanionConfig.starting_soon_x_px = int(_soon_x.value)
	CompanionConfig.starting_soon_y_px = int(_soon_y.value)
	CompanionConfig.starting_soon_scale = clampf(float(_soon_scale.value), 0.25, 12.0)
	CompanionConfig.viewer_counts_panel_visible = _vc_vis.button_pressed
	CompanionConfig.viewer_counts_show_twitch = _vc_twitch.button_pressed
	CompanionConfig.viewer_counts_show_youtube = _vc_youtube.button_pressed
	CompanionConfig.viewer_counts_show_tiktok = _vc_tiktok.button_pressed
	CompanionConfig.viewer_counts_layout_mode = _vc_layout.get_item_text(_vc_layout.selected).to_lower()
	CompanionConfig.viewer_counts_show_icons = _vc_icons.button_pressed
	CompanionConfig.viewer_counts_corner = clampi(_vc_corner.selected, 0, 3)
	CompanionConfig.viewer_counts_margin_x = int(_vc_mx.value)
	CompanionConfig.viewer_counts_margin_y = int(_vc_my.value)
	CompanionConfig.viewer_counts_padding_h_px = clampi(int(_vc_pad_h.value), 0, 64)
	CompanionConfig.viewer_counts_padding_v_px = clampi(int(_vc_pad_v.value), 0, 64)
	CompanionConfig.viewer_counts_font_size_px = clampi(int(_vc_fs.value), 8, 64)
	CompanionConfig.viewer_counts_font_color = _vc_color.color
	if (
		_vc_chrome_style.selected >= 0
		and _vc_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.viewer_counts_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_vc_chrome_style.selected]
		)
	CompanionConfig.viewer_counts_chrome_scale = clampf(
		float(_vc_chrome_scale.value), 0.5, 4.0
	)
	CompanionConfig.viewer_counts_chrome_color = _rgb_only(_vc_chrome_color.color)
	CompanionConfig.viewer_counts_chrome_orientation = _selected_chrome_orientation(
		_vc_chrome_orientation
	)
	CompanionConfig.viewer_counts_chrome_opacity = clampf(
		float(_vc_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.viewer_counts_twitch_poll_sec = maxf(5.0, float(_vc_tw_poll.value))
	CompanionConfig.viewer_counts_twitch_client_id = _vc_tw_id.text.strip_edges()
	CompanionConfig.viewer_counts_twitch_client_secret = _vc_tw_secret.text.strip_edges()
	CompanionConfig.viewer_counts_twitch_channel = _vc_tw_channel.text.strip_edges()
	CompanionConfig.viewer_counts_youtube_poll_sec = maxf(60.0, float(_vc_yt_poll.value))
	CompanionConfig.viewer_counts_youtube_search_sec = maxf(
		60.0, float(_vc_yt_search.value)
	)
	CompanionConfig.viewer_counts_youtube_api_key = _vc_yt_key.text.strip_edges()
	CompanionConfig.viewer_counts_youtube_channel_id = _vc_yt_channel.text.strip_edges()
	CompanionConfig.viewer_counts_tiktok_poll_sec = maxf(5.0, float(_vc_tt_poll.value))
	CompanionConfig.viewer_counts_casterlabs_url = _vc_caster_url.text.strip_edges()
	CompanionConfig.summon_march_enabled = _sm_on.button_pressed
	CompanionConfig.summon_march_base_url = _sm_url.text.strip_edges()
	CompanionConfig.summon_march_poll_sec = maxf(0.15, float(_sm_poll.value))
	CompanionConfig.summon_march_skip_backlog = _sm_skip.button_pressed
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
	CompanionConfig.bestiary_hud_enabled = _best_on.button_pressed
	CompanionConfig.bestiary_base_url = _best_url.text.strip_edges()
	CompanionConfig.bestiary_poll_sec = maxf(0.25, float(_best_poll.value))
	CompanionConfig.bestiary_show_sprint_chip = _best_sprint.button_pressed
	CompanionConfig.bestiary_show_heat_chip = _best_heat.button_pressed
	CompanionConfig.bestiary_show_hall = _best_hall.button_pressed
	CompanionConfig.bestiary_zone_x_px = int(_best_zx.value)
	CompanionConfig.bestiary_zone_y_px = int(_best_zy.value)
	CompanionConfig.bestiary_zone_width_px = clampi(int(_best_zw.value), 64, 1200)
	CompanionConfig.bestiary_zone_height_px = clampi(int(_best_zh.value), 0, 800)
	CompanionConfig.bestiary_zone_bottom_margin_px = int(_best_zbm.value)
	CompanionConfig.bestiary_panel_pad_px = clampi(int(_best_pad.value), 0, 64)
	CompanionConfig.bestiary_hud_scale = clampf(float(_best_hud_scale.value), 0.5, 4.0)
	if (
		_best_chrome_style.selected >= 0
		and _best_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.bestiary_chrome_style = _SpdUiArt.CHROME_STYLE_IDS[_best_chrome_style.selected]
	CompanionConfig.bestiary_chrome_scale = clampf(float(_best_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.bestiary_chrome_color = _rgb_only(_best_chrome_color.color)
	CompanionConfig.bestiary_chrome_orientation = _selected_chrome_orientation(
		_best_chrome_orientation
	)
	CompanionConfig.bestiary_chrome_opacity = clampf(
		float(_best_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.bestiary_exp_bar_width_px = clampi(int(_best_bar_w.value), 64, 1600)
	CompanionConfig.bestiary_exp_bar_height_scale = clampf(float(_best_bar_hs.value), 0.5, 4.0)
	CompanionConfig.bestiary_use_compact_exp_bar = _best_compact.button_pressed
	var hdr := _best_header_fmt.text.strip_edges()
	CompanionConfig.bestiary_header_format = (
		hdr if not hdr.is_empty() else "Bestiary Lv {level} - {zone}"
	)
	CompanionConfig.bestiary_zone_font_size_px = clampi(int(_best_zone_fs.value), 8, 96)
	CompanionConfig.bestiary_chip_font_size_px = clampi(int(_best_chip_fs.value), 8, 96)
	CompanionConfig.bestiary_chip_name_max_chars = clampi(int(_best_chip_name_max.value), 0, 32)
	CompanionConfig.bestiary_hall_name_max_chars = clampi(int(_best_hall_name_max.value), 0, 32)
	CompanionConfig.bestiary_truncate_names = _best_trunc_names.button_pressed
	CompanionConfig.bestiary_show_xp_text = _best_xp_text.button_pressed
	CompanionConfig.bestiary_xp_text_over_bar = _best_xp_over.button_pressed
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
	CompanionConfig.audio_output_device = _selected_audio_device()
	CompanionConfig.audio_volume = clampf(float(_audio_volume.value), 0.0, 1.5)
	CompanionConfig.audio_mute = _audio_mute.button_pressed
	CompanionConfig.shatter_sfx_enabled = _shatter_sfx_on.button_pressed
	CompanionConfig.remote_settings_enabled = _remote_on.button_pressed
	CompanionConfig.remote_settings_base_url = _remote_url.text.strip_edges()
	CompanionConfig.remote_settings_poll_sec = maxf(0.5, float(_remote_poll.value))
	CompanionConfig.remote_settings_push_on_save = _remote_push.button_pressed
	CompanionConfig.obs_scene_sync_enabled = _obs_on.button_pressed
	CompanionConfig.obs_ws_host = _obs_host.text.strip_edges()
	CompanionConfig.obs_ws_port = int(_obs_port.value)
	CompanionConfig.obs_ws_password = _obs_pw.text
	CompanionConfig.obs_pause_scene_name = _obs_scene.text.strip_edges()
	CompanionConfig.obs_main_scene_name = _obs_main_scene.text.strip_edges()
	CompanionConfig.obs_log_program_scene = _obs_log_scene.button_pressed
	CompanionConfig.obs_reconnect_sec = float(_obs_recon.value)
	CompanionConfig.window_per_pixel_transparency_enabled = _win_transparent.button_pressed
	CompanionConfig.horizontal_chroma_fill_enabled = _win_chroma_h.button_pressed
	CompanionConfig.live_water_bottom_bar_px = int(_lw_bottom.value)
	CompanionConfig.live_water_left_strip_px = int(_lw_left.value)
	CompanionConfig.live_water_left_strip_top_px = int(_lw_left_top.value)
	var grad_start := clampf(float(_lw_grad_start.value), 0.0, 1.0)
	var grad_end := clampf(float(_lw_grad_end.value), 0.0, 1.0)
	if grad_end < grad_start:
		grad_end = grad_start
	CompanionConfig.live_water_gradient_fade_start = grad_start
	CompanionConfig.live_water_gradient_fade_end = grad_end
	CompanionConfig.live_water_edge_feather_v_px = clampi(int(_lw_feather_v.value), 0, 2048)
	CompanionConfig.live_water_top_bar_px = int(_lw_top.value)
	var top_grad_start := clampf(float(_lw_top_grad_start.value), 0.0, 1.0)
	var top_grad_end := clampf(float(_lw_top_grad_end.value), 0.0, 1.0)
	if top_grad_end > top_grad_start:
		top_grad_end = top_grad_start
	CompanionConfig.live_water_top_gradient_fade_start = top_grad_start
	CompanionConfig.live_water_top_gradient_fade_end = top_grad_end
	CompanionConfig.live_water_top_edge_feather_v_px = clampi(int(_lw_top_feather_v.value), 0, 2048)

	CompanionConfig.show_pending_udp_alerts = _pending_udp.button_pressed
	CompanionConfig.hud_status_panel_visible = _hud_status_panel.button_pressed
	CompanionConfig.alert_queue_max = int(_aq_max.value)
	CompanionConfig.alert_hold_sec = float(_hold.value)
	CompanionConfig.alert_fade_in_sec = float(_fade_in.value)
	CompanionConfig.alert_fade_out_sec = float(_fade_out.value)
	CompanionConfig.alert_hold_sec_when_free = float(_hold_free.value)
	CompanionConfig.alert_fade_in_sec_when_free = float(_fade_in_free.value)
	CompanionConfig.alert_fade_out_sec_when_free = float(_fade_out_free.value)
	CompanionConfig.show_ping_alerts = _ping_alerts.button_pressed
	CompanionConfig.show_failed_command_alerts = _fail_alerts.button_pressed
	CompanionConfig.alert_zone_x_px = int(_az_x.value)
	CompanionConfig.alert_zone_y_px = int(_az_y.value)
	CompanionConfig.alert_zone_width_px = int(_az_w.value)
	CompanionConfig.alert_zone_height_px = int(_az_h.value)
	CompanionConfig.alert_zone_bottom_margin_px = int(_az_bm.value)
	CompanionConfig.alert_text_align = _ata.get_item_text(_ata.selected).strip_edges()
	if (
		_alert_chrome_style.selected >= 0
		and _alert_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.alert_chrome_style = _SpdUiArt.CHROME_STYLE_IDS[_alert_chrome_style.selected]
	CompanionConfig.alert_chrome_scale = clampf(float(_alert_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.alert_chrome_color = _rgb_only(_alert_chrome_color.color)
	CompanionConfig.alert_chrome_orientation = _selected_chrome_orientation(
		_alert_chrome_orientation
	)
	CompanionConfig.alert_chrome_opacity = clampf(float(_alert_chrome_opacity.value), 0.0, 1.0)
	CompanionConfig.alert_title_font_size_px = int(_alert_title_fs.value)
	CompanionConfig.alert_subtitle_font_size_px = int(_alert_subtitle_fs.value)
	CompanionConfig.alert_padding_h_px = clampi(int(_alert_pad_h.value), 0, 64)
	CompanionConfig.alert_padding_v_px = clampi(int(_alert_pad_v.value), 0, 64)
	CompanionConfig.alert_command_icon_size_px = int(_alert_icon_sz.value)
	CompanionConfig.alert_mob_idle_anim_fps = float(_mob_idle_fps.value)

	_flush_custom_alerts_editor_into_draft()
	CompanionConfig.custom_alerts_enabled = _custom_alerts_on.button_pressed
	CompanionConfig.custom_alerts_interval_sec = maxf(5.0, float(_custom_alerts_interval.value))
	CompanionConfig.custom_alerts_hold_sec = maxf(0.5, float(_custom_alerts_hold.value))
	CompanionConfig.custom_alerts = _serialize_custom_alerts_draft()

	CompanionConfig.paid_notice_enabled = _paid_on.button_pressed
	CompanionConfig.paid_notice_queue_max = clampi(int(_paid_qmax.value), 1, 32)
	CompanionConfig.paid_notice_default_ttl_sec = maxf(0.5, float(_paid_ttl.value))
	CompanionConfig.paid_notice_fade_in_sec = maxf(0.05, float(_paid_fade_in.value))
	CompanionConfig.paid_notice_fade_out_sec = maxf(0.05, float(_paid_fade_out.value))
	CompanionConfig.paid_notice_zone_x_px = int(_paid_zx.value)
	CompanionConfig.paid_notice_zone_y_px = int(_paid_zy.value)
	CompanionConfig.paid_notice_zone_width_px = clampi(int(_paid_zw.value), 64, 1920)
	CompanionConfig.paid_notice_zone_height_px = clampi(int(_paid_zh.value), 0, 1080)
	CompanionConfig.paid_notice_zone_bottom_margin_px = int(_paid_zbm.value)
	if (
		_paid_chrome_style.selected >= 0
		and _paid_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.paid_notice_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_paid_chrome_style.selected]
		)
	CompanionConfig.paid_notice_chrome_scale = clampf(float(_paid_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.paid_notice_chrome_color = _rgb_only(_paid_chrome_color.color)
	CompanionConfig.paid_notice_chrome_orientation = _selected_chrome_orientation(
		_paid_chrome_orientation
	)
	CompanionConfig.paid_notice_chrome_opacity = clampf(
		float(_paid_chrome_opacity.value), 0.0, 1.0
	)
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
	CompanionConfig.paid_notice_text_align = (
		"center" if _paid_align.selected == 1 else "left"
	)
	CompanionConfig.paid_notice_pop_scale = _paid_pop_scale.button_pressed
	# Paid scene visibility is owned by Scene gates (main_scene_show.paid_notices).
	CompanionConfig.paid_notice_enable_superchat = _paid_superchat.button_pressed
	CompanionConfig.paid_notice_enable_gifted_membership = _paid_gifted.button_pressed
	CompanionConfig.paid_notice_enable_sub = _paid_sub.button_pressed
	CompanionConfig.paid_notice_enable_highlight = _paid_highlight.button_pressed

	CompanionConfig.first_words_enabled = _first_words_on.button_pressed
	CompanionConfig.first_words_queue_max = clampi(int(_first_words_qmax.value), 1, 32)
	CompanionConfig.first_words_default_ttl_sec = maxf(0.5, float(_first_words_ttl.value))
	CompanionConfig.first_words_fade_in_sec = maxf(0.05, float(_first_words_fade_in.value))
	CompanionConfig.first_words_fade_out_sec = maxf(0.05, float(_first_words_fade_out.value))
	CompanionConfig.first_words_zone_x_px = int(_first_words_zx.value)
	CompanionConfig.first_words_zone_y_px = int(_first_words_zy.value)
	CompanionConfig.first_words_zone_width_px = clampi(int(_first_words_zw.value), 64, 1920)
	CompanionConfig.first_words_zone_height_px = clampi(int(_first_words_zh.value), 0, 1080)
	CompanionConfig.first_words_zone_bottom_margin_px = int(_first_words_zbm.value)
	if (
		_first_words_chrome_style.selected >= 0
		and _first_words_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.first_words_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_first_words_chrome_style.selected]
		)
	CompanionConfig.first_words_chrome_scale = clampf(
		float(_first_words_chrome_scale.value), 0.5, 4.0
	)
	CompanionConfig.first_words_chrome_color = _rgb_only(_first_words_chrome_color.color)
	CompanionConfig.first_words_chrome_orientation = _selected_chrome_orientation(
		_first_words_chrome_orientation
	)
	CompanionConfig.first_words_chrome_opacity = clampf(
		float(_first_words_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.first_words_font_size_px = clampi(int(_first_words_font_size.value), 8, 96)
	CompanionConfig.first_words_font_color = _first_words_font_color.color
	CompanionConfig.first_words_text_shadow = _first_words_shadow.button_pressed
	CompanionConfig.first_words_padding_h_px = clampi(int(_first_words_pad_h.value), 0, 64)
	CompanionConfig.first_words_padding_v_px = clampi(int(_first_words_pad_v.value), 0, 64)
	CompanionConfig.first_words_text_align = (
		"center" if _first_words_align.selected == 1 else "left"
	)
	CompanionConfig.first_words_pop_scale = _first_words_pop_scale.button_pressed

	CompanionConfig.id_overlay_enabled = _id_on.button_pressed
	CompanionConfig.id_zone_x_px = int(_iz_x.value)
	CompanionConfig.id_zone_y_px = int(_iz_y.value)
	CompanionConfig.id_zone_width_px = int(_iz_w.value)
	CompanionConfig.id_zone_height_px = int(_iz_h.value)
	CompanionConfig.id_zone_bottom_margin_px = int(_iz_bm.value)
	CompanionConfig.id_cell_width_px = int(_id_cw.value)
	CompanionConfig.id_cell_height_px = int(_id_ch.value)
	CompanionConfig.id_cell_padding_px = int(_id_pad.value)
	CompanionConfig.id_known_icon_fraction = float(_id_iconf.value)
	CompanionConfig.id_flow_h_separation_px = int(_id_flow.value)
	CompanionConfig.id_block_separation_px = int(_id_block.value)
	CompanionConfig.icon_cell_background_color = _icon_cell_bg.color

	CompanionConfig.earnings_enabled = _earn_on.button_pressed
	CompanionConfig.earnings_track_youtube = _earn_track_yt.button_pressed
	CompanionConfig.earnings_track_twitch = _earn_track_tw.button_pressed
	CompanionConfig.earnings_base_url = _earn_url.text.strip_edges()
	CompanionConfig.earnings_poll_sec = maxf(0.5, float(_earn_poll.value))
	CompanionConfig.earnings_goal_cents = clampi(
		int(round(float(_earn_goal_usd.value) * 100.0)), 0, 100000000
	)
	CompanionConfig.earnings_yt_membership_cents = clampi(
		int(round(float(_earn_yt_mem_usd.value) * 100.0)), 0, 100000
	)
	CompanionConfig.earnings_tw_sub_t1_cents = clampi(
		int(round(float(_earn_tw_t1_usd.value) * 100.0)), 0, 100000
	)
	CompanionConfig.earnings_tw_sub_t2_cents = clampi(
		int(round(float(_earn_tw_t2_usd.value) * 100.0)), 0, 100000
	)
	CompanionConfig.earnings_tw_sub_t3_cents = clampi(
		int(round(float(_earn_tw_t3_usd.value) * 100.0)), 0, 100000
	)
	CompanionConfig.earnings_tw_sub_prime_cents = clampi(
		int(round(float(_earn_tw_prime_usd.value) * 100.0)), 0, 100000
	)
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
	CompanionConfig.earnings_zone_x_px = int(_earn_zx.value)
	CompanionConfig.earnings_zone_y_px = int(_earn_zy.value)
	CompanionConfig.earnings_zone_width_px = clampi(int(_earn_zw.value), 64, 1920)
	CompanionConfig.earnings_zone_height_px = clampi(int(_earn_zh.value), 0, 1080)
	CompanionConfig.earnings_zone_bottom_margin_px = int(_earn_zbm.value)
	CompanionConfig.earnings_hud_scale = clampf(float(_earn_hud_scale.value), 0.5, 4.0)
	if (
		_earn_chrome_style.selected >= 0
		and _earn_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.earnings_chrome_style = _SpdUiArt.CHROME_STYLE_IDS[_earn_chrome_style.selected]
	CompanionConfig.earnings_chrome_scale = clampf(float(_earn_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.earnings_chrome_color = _rgb_only(_earn_chrome_color.color)
	CompanionConfig.earnings_chrome_orientation = _selected_chrome_orientation(
		_earn_chrome_orientation
	)
	CompanionConfig.earnings_chrome_opacity = clampf(
		float(_earn_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.earnings_padding_h_px = clampi(int(_earn_pad_h.value), 0, 64)
	CompanionConfig.earnings_padding_v_px = clampi(int(_earn_pad_v.value), 0, 64)
	CompanionConfig.earnings_line_separation_px = clampi(int(_earn_sep.value), 0, 48)
	CompanionConfig.earnings_text_align = "center" if _earn_align.selected == 1 else "left"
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

	_apply_vertical_to_config()
	_apply_scene_gates_to_config()
	_commit_chrome_draft_to_config()

	CompanionConfig.save_settings()
	if EarningsService != null:
		EarningsService.sync_pricing_to_server()
	_chrome_draft = CompanionConfig.duplicate_chrome_boxes_for_profile(_chrome_profile_name())
	_rebuild_chrome_tabs()
	_refresh_remote_status()



func _refresh_audio_devices() -> void:
	if _audio_device == null:
		return
	var previous := ""
	if _audio_device.selected >= 0:
		previous = _audio_device.get_item_text(_audio_device.selected)
	if previous.is_empty():
		previous = CompanionConfig.audio_output_device
	_audio_device.clear()
	var devices := CompanionAudio.list_output_devices()
	var pick := 0
	for i in range(devices.size()):
		var device_name := str(devices[i])
		_audio_device.add_item(device_name)
		if device_name == previous:
			pick = i
	if _audio_device.item_count > 0:
		_audio_device.select(pick)


func _selected_audio_device() -> String:
	if _audio_device == null or _audio_device.selected < 0:
		return CompanionConfig.audio_output_device
	var device_name := _audio_device.get_item_text(_audio_device.selected).strip_edges()
	return device_name if not device_name.is_empty() else "Default"


func _on_test_shatter_sfx() -> void:
	# Preview uses current UI values without requiring Apply first.
	CompanionAudio.apply_output_device(_selected_audio_device())
	CompanionAudio.apply_volume(float(_audio_volume.value), _audio_mute.button_pressed)
	CompanionAudio.play_shatter(true)


func _toast_overlay_nodes(relative_path: String) -> Array[Node]:
	var out: Array[Node] = []
	var main := get_parent()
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
	var token := int(_preview_test_tokens.get(key, 0)) + 1
	_preview_test_tokens[key] = token
	CompanionConfig.set_preview_pin(key, true)
	for overlay in _toast_overlay_nodes(relative_path):
		overlay.call("show_preview", sample, false)
	await get_tree().create_timer(maxf(0.5, visible_sec)).timeout
	if (
		int(_preview_test_tokens.get(key, 0)) == token
		and not pin_checkbox.button_pressed
	):
		CompanionConfig.set_preview_pin(key, false)


func _apply_alert_preview_values() -> void:
	CompanionConfig.alert_hold_sec = float(_hold.value)
	CompanionConfig.alert_fade_in_sec = float(_fade_in.value)
	CompanionConfig.alert_fade_out_sec = float(_fade_out.value)
	CompanionConfig.custom_alerts_hold_sec = maxf(0.5, float(_custom_alerts_hold.value))
	CompanionConfig.alert_zone_x_px = int(_az_x.value)
	CompanionConfig.alert_zone_y_px = int(_az_y.value)
	CompanionConfig.alert_zone_width_px = int(_az_w.value)
	CompanionConfig.alert_zone_height_px = int(_az_h.value)
	CompanionConfig.alert_zone_bottom_margin_px = int(_az_bm.value)
	CompanionConfig.alert_text_align = _ata.get_item_text(_ata.selected).strip_edges()
	if (
		_alert_chrome_style.selected >= 0
		and _alert_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.alert_chrome_style = _SpdUiArt.CHROME_STYLE_IDS[_alert_chrome_style.selected]
	CompanionConfig.alert_chrome_scale = clampf(float(_alert_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.alert_chrome_color = _rgb_only(_alert_chrome_color.color)
	CompanionConfig.alert_chrome_orientation = _selected_chrome_orientation(
		_alert_chrome_orientation
	)
	CompanionConfig.alert_chrome_opacity = clampf(float(_alert_chrome_opacity.value), 0.0, 1.0)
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
	CompanionConfig.paid_notice_zone_x_px = int(_paid_zx.value)
	CompanionConfig.paid_notice_zone_y_px = int(_paid_zy.value)
	CompanionConfig.paid_notice_zone_width_px = clampi(int(_paid_zw.value), 64, 1920)
	CompanionConfig.paid_notice_zone_height_px = clampi(int(_paid_zh.value), 0, 1080)
	CompanionConfig.paid_notice_zone_bottom_margin_px = int(_paid_zbm.value)
	if (
		_paid_chrome_style.selected >= 0
		and _paid_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.paid_notice_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_paid_chrome_style.selected]
		)
	CompanionConfig.paid_notice_chrome_scale = clampf(float(_paid_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.paid_notice_chrome_color = _rgb_only(_paid_chrome_color.color)
	CompanionConfig.paid_notice_chrome_orientation = _selected_chrome_orientation(
		_paid_chrome_orientation
	)
	CompanionConfig.paid_notice_chrome_opacity = clampf(
		float(_paid_chrome_opacity.value), 0.0, 1.0
	)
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
	CompanionConfig.paid_notice_text_align = "center" if _paid_align.selected == 1 else "left"
	CompanionConfig.paid_notice_pop_scale = _paid_pop_scale.button_pressed


func _apply_first_words_preview_values() -> void:
	CompanionConfig.first_words_default_ttl_sec = maxf(0.5, float(_first_words_ttl.value))
	CompanionConfig.first_words_fade_in_sec = maxf(0.05, float(_first_words_fade_in.value))
	CompanionConfig.first_words_fade_out_sec = maxf(0.05, float(_first_words_fade_out.value))
	CompanionConfig.first_words_zone_x_px = int(_first_words_zx.value)
	CompanionConfig.first_words_zone_y_px = int(_first_words_zy.value)
	CompanionConfig.first_words_zone_width_px = clampi(int(_first_words_zw.value), 64, 1920)
	CompanionConfig.first_words_zone_height_px = clampi(int(_first_words_zh.value), 0, 1080)
	CompanionConfig.first_words_zone_bottom_margin_px = int(_first_words_zbm.value)
	if (
		_first_words_chrome_style.selected >= 0
		and _first_words_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.first_words_chrome_style = (
			_SpdUiArt.CHROME_STYLE_IDS[_first_words_chrome_style.selected]
		)
	CompanionConfig.first_words_chrome_scale = clampf(
		float(_first_words_chrome_scale.value), 0.5, 4.0
	)
	CompanionConfig.first_words_chrome_color = _rgb_only(_first_words_chrome_color.color)
	CompanionConfig.first_words_chrome_orientation = _selected_chrome_orientation(
		_first_words_chrome_orientation
	)
	CompanionConfig.first_words_chrome_opacity = clampf(
		float(_first_words_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.first_words_font_size_px = clampi(int(_first_words_font_size.value), 8, 96)
	CompanionConfig.first_words_font_color = _first_words_font_color.color
	CompanionConfig.first_words_text_shadow = _first_words_shadow.button_pressed
	CompanionConfig.first_words_padding_h_px = clampi(int(_first_words_pad_h.value), 0, 64)
	CompanionConfig.first_words_padding_v_px = clampi(int(_first_words_pad_v.value), 0, 64)
	CompanionConfig.first_words_text_align = (
		"center" if _first_words_align.selected == 1 else "left"
	)
	CompanionConfig.first_words_pop_scale = _first_words_pop_scale.button_pressed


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
	][clampi(_first_words_preview_kind.selected, 0, 3)]
	return {"text": text, "hold": float(_first_words_ttl.value)}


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
	_set_toast_preview(
		"paid_notices",
		"CanvasLayerPaidNotices/PaidNoticeOverlay",
		_paid_preview_sample(),
		pinned
	)


func _on_paid_preview_input_changed(_value: Variant) -> void:
	if _paid_preview_pin.button_pressed:
		_on_paid_preview_pin_toggled(true)


func _on_test_first_words_preview() -> void:
	_apply_first_words_preview_values()
	_play_toast_preview_once(
		"first_words",
		"CanvasLayerFirstWords/FirstWordsOverlay",
		_first_words_preview_sample(),
		_first_words_preview_pin,
		float(_first_words_ttl.value)
		+ float(_first_words_fade_in.value)
		+ float(_first_words_fade_out.value)
	)


func _on_first_words_preview_pin_toggled(pinned: bool) -> void:
	_apply_first_words_preview_values()
	_set_toast_preview(
		"first_words",
		"CanvasLayerFirstWords/FirstWordsOverlay",
		_first_words_preview_sample(),
		pinned
	)


func _on_first_words_preview_input_changed(_value: Variant) -> void:
	if _first_words_preview_pin.button_pressed:
		_on_first_words_preview_pin_toggled(true)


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
	_set_toast_preview(
		"alerts", "CanvasLayerAlerts/AlertPresenter", _alert_preview_sample(), pinned
	)


func _on_alert_preview_input_changed(_value: Variant) -> void:
	if _alert_preview_pin.button_pressed:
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
	_set_toast_preview(
		"tip_toasts",
		"CanvasLayerTipToasts/TipToastPresenter",
		_tip_preview_sample(),
		pinned
	)


func _on_tip_preview_input_changed(_value: Variant) -> void:
	if _tip_preview_pin.button_pressed:
		_on_tip_preview_pin_toggled(true)


func _refresh_earnings_status() -> void:
	if _earn_summary_label == null or EarningsState == null:
		return
	var m_lbl := EarningsState.month_label
	if m_lbl.is_empty():
		m_lbl = EarningsState.format_month_label(EarningsState.current_month_key())
	var earned := EarningsState.filtered_total_cents(
		CompanionConfig.earnings_track_youtube, CompanionConfig.earnings_track_twitch
	)
	var goal_c := EarningsState.goal_cents if EarningsState.flask_connected else CompanionConfig.earnings_goal_cents
	var top := EarningsState.filtered_top_donors(
		CompanionConfig.earnings_track_youtube, CompanionConfig.earnings_track_twitch, 3
	)
	var top_parts: PackedStringArray = []
	for i in range(top.size()):
		var d: Dictionary = top[i]
		top_parts.append(
			"%d. %s (%s)"
			% [i + 1, str(d.get("username", "")), EarningsState.format_usd(int(d.get("cents", 0)))]
		)
	var donors_str := ", ".join(top_parts) if not top_parts.is_empty() else "none yet"
	var src_str := "Flask connected" if EarningsState.flask_connected else "Local fallback"
	_earn_summary_label.text = (
		"%s: %s / %s (YT %s · TW %s) · %s\nTop 3: %s"
		% [
			m_lbl,
			EarningsState.format_usd(earned),
			EarningsState.format_usd(goal_c),
			EarningsState.format_usd(EarningsState.youtube_cents),
			EarningsState.format_usd(EarningsState.twitch_cents),
			src_str,
			donors_str,
		]
	)


func _on_earnings_set_goal_pressed() -> void:
	var cents := clampi(int(round(float(_earn_goal_usd.value) * 100.0)), 0, 100000000)
	if EarningsService != null:
		EarningsService.set_goal_cents(cents)
	if _earn_status_label:
		_earn_status_label.text = "Goal updated to %s." % EarningsState.format_usd(cents)


func _on_earnings_reset_pressed() -> void:
	if EarningsService != null:
		EarningsService.reset_current_month()
	if _earn_status_label:
		_earn_status_label.text = "Current month earnings & top donors reset."


func _on_earnings_refresh_pressed() -> void:
	if EarningsService != null:
		EarningsService.refresh_now()
	if _earn_status_label:
		_earn_status_label.text = "Refreshing from server..."


func _on_earnings_add_manual_pressed() -> void:
	var user := _earn_manual_user.text.strip_edges()
	var plat := "twitch" if _earn_manual_plat.selected == 1 else "youtube"
	var cents := clampi(int(round(float(_earn_manual_usd.value) * 100.0)), 1, 10000000)
	if EarningsService != null:
		EarningsService.add_manual_donation(user, plat, cents)
	if _earn_status_label:
		var who := user if not user.is_empty() else "Anonymous"
		_earn_status_label.text = "Added %s (%s, %s)." % [
			EarningsState.format_usd(cents),
			plat.capitalize(),
			who,
		]
	_earn_manual_user.text = ""


func _apply_earnings_preview_values() -> void:
	CompanionConfig.earnings_enabled = _earn_on.button_pressed
	CompanionConfig.earnings_track_youtube = _earn_track_yt.button_pressed
	CompanionConfig.earnings_track_twitch = _earn_track_tw.button_pressed
	CompanionConfig.earnings_goal_cents = clampi(
		int(round(float(_earn_goal_usd.value) * 100.0)), 0, 100000000
	)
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
	CompanionConfig.earnings_zone_x_px = int(_earn_zx.value)
	CompanionConfig.earnings_zone_y_px = int(_earn_zy.value)
	CompanionConfig.earnings_zone_width_px = clampi(int(_earn_zw.value), 64, 1920)
	CompanionConfig.earnings_zone_height_px = clampi(int(_earn_zh.value), 0, 1080)
	CompanionConfig.earnings_zone_bottom_margin_px = int(_earn_zbm.value)
	CompanionConfig.earnings_hud_scale = clampf(float(_earn_hud_scale.value), 0.5, 4.0)
	if (
		_earn_chrome_style.selected >= 0
		and _earn_chrome_style.selected < _SpdUiArt.CHROME_STYLE_IDS.size()
	):
		CompanionConfig.earnings_chrome_style = _SpdUiArt.CHROME_STYLE_IDS[_earn_chrome_style.selected]
	CompanionConfig.earnings_chrome_scale = clampf(float(_earn_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.earnings_chrome_color = _rgb_only(_earn_chrome_color.color)
	CompanionConfig.earnings_chrome_orientation = _selected_chrome_orientation(
		_earn_chrome_orientation
	)
	CompanionConfig.earnings_chrome_opacity = clampf(
		float(_earn_chrome_opacity.value), 0.0, 1.0
	)
	CompanionConfig.earnings_padding_h_px = clampi(int(_earn_pad_h.value), 0, 64)
	CompanionConfig.earnings_padding_v_px = clampi(int(_earn_pad_v.value), 0, 64)
	CompanionConfig.earnings_line_separation_px = clampi(int(_earn_sep.value), 0, 48)
	CompanionConfig.earnings_text_align = "center" if _earn_align.selected == 1 else "left"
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


func _apply_talents_preview_values() -> void:
	CompanionConfig.talents_overlay_enabled = _talents_vis.button_pressed
	CompanionConfig.talents_corner = clampi(_talents_corner.selected, 0, 3)
	CompanionConfig.talents_margin_x = int(_talents_mx.value)
	CompanionConfig.talents_margin_y = int(_talents_my.value)
	CompanionConfig.talents_scale = clampf(float(_talents_scale.value), 0.5, 6.0)
	CompanionConfig.talents_h_separation = clampi(int(_talents_h_sep.value), 0, 32)
	CompanionConfig.talents_v_separation = clampi(int(_talents_v_sep.value), 0, 32)
	CompanionConfig.talents_padding_h_px = clampi(int(_talents_pad_h.value), 0, 64)
	CompanionConfig.talents_padding_v_px = clampi(int(_talents_pad_v.value), 0, 64)
	CompanionConfig.talents_chrome_style = _selected_talents_chrome_style()
	CompanionConfig.talents_chrome_scale = clampf(float(_talents_chrome_scale.value), 0.5, 4.0)
	CompanionConfig.talents_chrome_color = _rgb_only(_talents_chrome_color.color)
	CompanionConfig.talents_chrome_orientation = _selected_chrome_orientation(
		_talents_chrome_orientation
	)
	CompanionConfig.talents_chrome_opacity = clampf(float(_talents_chrome_opacity.value), 0.0, 1.0)


func _on_talents_preview_pin_toggled(pinned: bool) -> void:
	if pinned:
		_apply_talents_preview_values()
	CompanionConfig.set_preview_pin("talents", pinned)


func _on_talents_preview_input_changed(_value: Variant) -> void:
	if _talents_pin_preview and _talents_pin_preview.button_pressed:
		_apply_talents_preview_values()
		CompanionConfig.preview_visibility_changed.emit()


func _refresh_remote_status() -> void:
	if _remote_status == null:
		return
	var connected := "—"
	if CompanionSettingsPollService != null:
		connected = "yes" if CompanionSettingsPollService.is_server_connected else "no"
		_remote_status.text = (
			"Applied revision: %d · Server revision: %d · Flask reachable: %s"
			% [
				CompanionConfig.remote_settings_applied_revision,
				CompanionSettingsPollService.last_server_revision,
				connected,
			]
		)
	else:
		_remote_status.text = (
			"Applied revision: %d" % CompanionConfig.remote_settings_applied_revision
		)


func _on_remote_pull() -> void:
	CompanionSettingsPollService.pull_now(true)
	# Status refreshes after HTTP completes; give a hint immediately.
	_remote_status.text = "Pulling from Flask…"


func _on_remote_push() -> void:
	_on_apply_pressed()
	if not CompanionConfig.remote_settings_push_on_save:
		CompanionSettingsPollService.push_now()
	_remote_status.text = "Uploading to Flask…"


func _on_reload_pressed() -> void:
	CompanionConfig.load_settings()
	_sync_from_config()


func _on_save_as_export_defaults() -> void:
	# Persist UI first so the snapshot matches what you see.
	_on_apply_pressed()
	var err: String = CompanionConfig.save_as_shipped_defaults()
	var path_l := _find_path_label()
	if path_l:
		if err.is_empty():
			path_l.text = (
				"Export defaults saved (revision %d) → %s — include this file in the next export"
				% [CompanionConfig.defaults_revision, CompanionConfig.SHIPPED_DEFAULTS_PATH]
			)
		else:
			path_l.text = "Export defaults failed: %s" % err
	_sync_from_config()


func _on_add_chrome_box() -> void:
	if _chrome_draft.size() >= CompanionConfig.CHROME_BOXES_MAX:
		return
	_flush_chrome_editors_into_draft()
	_chrome_draft.append(CompanionConfig.default_chrome_box(_chrome_draft.size() + 1))
	_chrome_selected_index = _chrome_draft.size() - 1
	_rebuild_chrome_tabs()
	if _ui_panels_nav_index >= 0:
		_show_settings_page(_ui_panels_nav_index)


func _on_add_custom_alert() -> void:
	if _custom_alerts_draft.size() >= CompanionConfig.CUSTOM_ALERTS_MAX:
		return
	_flush_custom_alerts_editor_into_draft()
	_custom_alerts_draft.append(CompanionConfig.default_custom_alert(_custom_alerts_draft.size() + 1))
	_custom_alerts_selected_index = _custom_alerts_draft.size() - 1
	_rebuild_custom_alerts_editor()


func _on_remove_custom_alert() -> void:
	if _custom_alerts_draft.is_empty():
		return
	_flush_custom_alerts_editor_into_draft()
	_custom_alerts_draft.remove_at(_custom_alerts_selected_index)
	_custom_alerts_selected_index = clampi(
		_custom_alerts_selected_index, 0, maxi(_custom_alerts_draft.size() - 1, 0)
	)
	_rebuild_custom_alerts_editor()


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
		_custom_alerts_count_label.text = (
			"Tips: %d / %d" % [_custom_alerts_draft.size(), CompanionConfig.CUSTOM_ALERTS_MAX]
		)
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
		var empty := Label.new()
		empty.text = "No tips yet. Click Add tip."
		_custom_alerts_editor_host.add_child(empty)
		return
	var tip := CompanionConfig.normalize_custom_alert(
		_custom_alerts_draft[_custom_alerts_selected_index], _custom_alerts_selected_index + 1
	)
	var enabled_cb := CheckBox.new()
	enabled_cb.text = "Enabled"
	enabled_cb.button_pressed = bool(tip.get("enabled", true))
	_custom_alerts_editor_host.add_child(enabled_cb)
	var title_le := LineEdit.new()
	title_le.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	title_le.text = str(tip.get("title", ""))
	title_le.placeholder_text = "Title (e.g. remember to !fard)"
	title_le.text_changed.connect(_on_tip_preview_input_changed)
	_custom_alerts_editor_host.add_child(_form_row("Title", title_le))
	var sub_le := LineEdit.new()
	sub_le.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	sub_le.text = str(tip.get("subtitle", ""))
	sub_le.placeholder_text = "Subtitle (optional)"
	sub_le.text_changed.connect(_on_tip_preview_input_changed)
	_custom_alerts_editor_host.add_child(_form_row("Subtitle", sub_le))
	_custom_alerts_editor = {
		"draft_index": _custom_alerts_selected_index,
		"enabled": enabled_cb,
		"title": title_le,
		"subtitle": sub_le,
	}


func _on_chrome_box_picked(index: int) -> void:
	if index == _chrome_selected_index:
		return
	_flush_chrome_editors_into_draft()
	_chrome_selected_index = index
	_rebuild_chrome_editor_only()


func _flush_chrome_editors_into_draft() -> void:
	_flush_active_chrome_editor_into_draft()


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
	var zx: SpinBox = ed.get("zx") as SpinBox
	var zy: SpinBox = ed.get("zy") as SpinBox
	var zw: SpinBox = ed.get("zw") as SpinBox
	var zh: SpinBox = ed.get("zh") as SpinBox
	var zbm: SpinBox = ed.get("zbm") as SpinBox
	var chrome_sc: SpinBox = ed.get("chrome_scale") as SpinBox
	var chrome_col: ColorPickerButton = ed.get("chrome_color") as ColorPickerButton
	var chrome_ori: OptionButton = ed.get("chrome_orientation") as OptionButton
	var chrome_opa: SpinBox = ed.get("chrome_opacity") as SpinBox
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
	var id_s := str(ed.get("id", ""))
	var style_id := "window"
	if style_ob and style_ob.selected >= 0 and style_ob.selected < _SpdUiArt.CHROME_STYLE_IDS.size():
		style_id = _SpdUiArt.CHROME_STYLE_IDS[style_ob.selected]
	var raw := {
		"id": id_s,
		"name": name_le.text if name_le else "",
		"enabled": enabled_cb.button_pressed if enabled_cb else true,
		"style": style_id,
		"zone_x_px": int(zx.value) if zx else 48,
		"zone_y_px": int(zy.value) if zy else 48,
		"zone_width_px": int(zw.value) if zw else 240,
		"zone_height_px": int(zh.value) if zh else 160,
		"zone_bottom_margin_px": int(zbm.value) if zbm else 0,
		"chrome_scale": float(chrome_sc.value) if chrome_sc else 1.0,
		"chrome_color": _rgb_only(chrome_col.color) if chrome_col else Color.WHITE,
		"chrome_orientation": _selected_chrome_orientation(chrome_ori),
		"chrome_opacity": float(chrome_opa.value) if chrome_opa else 1.0,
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


func _rebuild_chrome_editor_only() -> void:
	_clear_chrome_editor()
	if _chrome_editor_host == null:
		return
	if _chrome_draft.is_empty():
		var empty := Label.new()
		empty.text = "No chrome boxes yet. Click Add chrome box."
		empty.modulate = Color(0.75, 0.75, 0.8, 1.0)
		_chrome_editor_host.add_child(empty)
		return
	if _chrome_selected_index < 0 or _chrome_selected_index >= _chrome_draft.size():
		_chrome_selected_index = 0
	var i := _chrome_selected_index
	var entry: Dictionary = CompanionConfig.normalize_chrome_box(_chrome_draft[i], i + 1)

	var name_le := _line()
	name_le.text = str(entry.get("name", ""))
	var enabled_cb := CheckBox.new()
	enabled_cb.button_pressed = bool(entry.get("enabled", true))
	var style_ob := _opt(PackedStringArray(_SpdUiArt.CHROME_STYLE_LABELS))
	style_ob.select(_SpdUiArt.chrome_style_id_index(str(entry.get("style", "window"))))
	var zx := _spin_i(0, 1920)
	var zy := _spin_i(0, 1080)
	var zw := _spin_i(32, 1920)
	var zh := _spin_i(0, 1080)
	var zbm := _spin_i(0, 400)
	var chrome_scale := _spin_f(0.5, 4.0, 0.05)
	var chrome_color := _chrome_color_picker()
	var chrome_orientation := _chrome_orientation_opt()
	var chrome_opacity := _chrome_opacity_spin()
	var on_pause := CheckBox.new()
	var on_main := CheckBox.new()
	var on_other := CheckBox.new()
	zx.value = int(entry.get("zone_x_px", 48))
	zy.value = int(entry.get("zone_y_px", 48))
	zw.value = int(entry.get("zone_width_px", 240))
	zh.value = int(entry.get("zone_height_px", 160))
	zbm.value = int(entry.get("zone_bottom_margin_px", 0))
	chrome_scale.value = float(entry.get("chrome_scale", 1.0))
	chrome_color.color = _rgb_only(entry.get("chrome_color", Color.WHITE) as Color)
	chrome_orientation.select(
		_SpdUiArt.chrome_orientation_index(str(entry.get("chrome_orientation", "normal")))
	)
	chrome_opacity.value = float(entry.get("chrome_opacity", 1.0))
	on_pause.button_pressed = bool(entry.get("show_on_pause", false))
	on_main.button_pressed = bool(entry.get("show_on_main", entry.get("show_on_live", true)))
	on_other.button_pressed = bool(entry.get("show_on_other", entry.get("show_on_live", true)))

	var header_le := _line()
	header_le.text = str(entry.get("header_text", ""))
	var body_te := TextEdit.new()
	body_te.custom_minimum_size = Vector2(0, 88)
	body_te.wrap_mode = TextEdit.LINE_WRAPPING_BOUNDARY
	body_te.text = str(entry.get("body_text", ""))
	var header_fs := _spin_i(8, 96)
	var body_fs := _spin_i(8, 96)
	header_fs.value = int(entry.get("header_font_size_px", 24))
	body_fs.value = int(entry.get("body_font_size_px", 16))
	var header_col := _color_picker()
	var body_col := _color_picker()
	header_col.color = entry.get("header_font_color", Color(1.0, 1.0, 0.27, 1.0)) as Color
	body_col.color = entry.get("body_font_color", Color(0.95, 0.92, 0.85, 1.0)) as Color
	var align_ob := _opt(PackedStringArray(["Left", "Center"]))
	align_ob.select(1 if str(entry.get("text_align", "left")) == "center" else 0)
	var shadow_cb := CheckBox.new()
	shadow_cb.button_pressed = bool(entry.get("text_shadow", true))
	var pad_h := _spin_i(0, 64)
	var pad_v := _spin_i(0, 64)
	var sep := _spin_i(0, 48)
	pad_h.value = int(entry.get("padding_h_px", 14))
	pad_v.value = int(entry.get("padding_v_px", 10))
	sep.value = int(entry.get("line_separation_px", 6))

	_add_section_header_to(_chrome_editor_host, "Box settings")
	for pair in [
		["Name", name_le],
		["Enabled", enabled_cb],
		["Chrome style", style_ob],
		["Header text", header_le],
		["Body text", body_te],
		["Header font size (px)", header_fs],
		["Body font size (px)", body_fs],
		["Header color", header_col],
		["Body color", body_col],
		["Text align", align_ob],
		["Text shadow", shadow_cb],
		["Padding horizontal (px)", pad_h],
		["Padding vertical (px)", pad_v],
		["Line separation (px)", sep],
		["Zone X (px)", zx],
		["Zone Y (px)", zy],
		["Zone width (px)", zw],
		["Zone height (0=auto)", zh],
		["Bottom margin if height is auto", zbm],
		["Chrome scale (border)", chrome_scale],
		["Chrome color", chrome_color],
		["Chrome orientation", chrome_orientation],
		["Chrome opacity", chrome_opacity],
		["Show on LIVE - PAUSE", on_pause],
		["Show on LIVE - MAIN", on_main],
		["Show on other scenes", on_other],
	]:
		_chrome_editor_host.add_child(_form_row(str(pair[0]), pair[1] as Control))

	var del_btn := Button.new()
	del_btn.text = "Delete this chrome box"
	del_btn.pressed.connect(_on_delete_chrome_box.bind(i))
	_chrome_editor_host.add_child(del_btn)

	name_le.text_changed.connect(_on_chrome_name_changed)

	_chrome_editors.append(
		{
			"draft_index": i,
			"id": str(entry.get("id", "")),
			"name": name_le,
			"enabled": enabled_cb,
			"style": style_ob,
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
			"zx": zx,
			"zy": zy,
			"zw": zw,
			"zh": zh,
			"zbm": zbm,
			"chrome_scale": chrome_scale,
			"chrome_color": chrome_color,
			"chrome_orientation": chrome_orientation,
			"chrome_opacity": chrome_opacity,
			"show_on_pause": on_pause,
			"show_on_main": on_main,
			"show_on_other": on_other,
		}
	)


func _add_section_header_to(host: VBoxContainer, text: String) -> void:
	host.add_child(_section_header(text))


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
	_flush_chrome_editors_into_draft()
	if ed_index < 0 or ed_index >= _chrome_draft.size():
		return
	_chrome_draft.remove_at(ed_index)
	if _chrome_selected_index >= _chrome_draft.size():
		_chrome_selected_index = maxi(_chrome_draft.size() - 1, 0)
	_rebuild_chrome_tabs()
	if _ui_panels_nav_index >= 0:
		_show_settings_page(_ui_panels_nav_index)


func _build_profiles_page() -> void:
	var profiles_sc := _make_scroll_vbox() as ScrollContainer
	_add_settings_page("Profiles", profiles_sc)
	var vb := profiles_sc.get_node("InnerVBox") as VBoxContainer

	_add_section_header(profiles_sc, "Config profiles")
	var note := _section_note()
	note.text = (
		"Save and load full companion config snapshots (layout, overlays, audio, OBS, connections, "
		+ "vertical layout, and chrome boxes) as local .cfg files in user://profiles/. "
		+ "Double-click a profile or click Load selected (asks to confirm and saves a pre-load backup first)."
	)
	note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	vb.add_child(note)

	_profile_active_label = Label.new()
	vb.add_child(_profile_active_label)

	_profiles_list = ItemList.new()
	_profiles_list.custom_minimum_size = Vector2(0, 220)
	_profiles_list.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_profiles_list.select_mode = ItemList.SELECT_SINGLE
	_profiles_list.item_selected.connect(_on_profile_selected)
	_profiles_list.item_activated.connect(_on_profile_item_activated)
	vb.add_child(_profiles_list)

	var sel_btns := HBoxContainer.new()
	sel_btns.add_theme_constant_override("separation", 8)
	_profile_load_btn = Button.new()
	_profile_load_btn.text = "Load selected"
	_profile_load_btn.pressed.connect(_on_profile_load_pressed)
	_profile_update_btn = Button.new()
	_profile_update_btn.text = "Update selected"
	_profile_update_btn.tooltip_text = "Apply current F2 edits and overwrite the selected profile."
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
	vb.add_child(sel_btns)

	_add_section_header(profiles_sc, "Save or manage")
	_profile_name_edit = _line()
	_profile_name_edit.placeholder_text = "e.g. main, muted, vertical-only"
	vb.add_child(_form_row("Profile name", _profile_name_edit))

	var mgmt_btns := HBoxContainer.new()
	mgmt_btns.add_theme_constant_override("separation", 8)
	var save_btn := Button.new()
	save_btn.text = "Save current as profile"
	save_btn.tooltip_text = "Apply current F2 edits and save them under the profile name above."
	save_btn.pressed.connect(_on_profile_save_new_pressed)
	var refresh_btn := Button.new()
	refresh_btn.text = "Refresh"
	refresh_btn.pressed.connect(func() -> void: _refresh_profiles_list())
	var open_dir_btn := Button.new()
	open_dir_btn.text = "Open profiles folder"
	open_dir_btn.pressed.connect(_on_open_profiles_folder_pressed)
	_profile_restore_backup_btn = Button.new()
	_profile_restore_backup_btn.text = "Restore pre-load backup"
	_profile_restore_backup_btn.tooltip_text = "Restore the settings automatically saved before your last profile load."
	_profile_restore_backup_btn.pressed.connect(_on_profile_restore_backup_pressed)
	mgmt_btns.add_child(save_btn)
	mgmt_btns.add_child(refresh_btn)
	mgmt_btns.add_child(open_dir_btn)
	mgmt_btns.add_child(_profile_restore_backup_btn)
	vb.add_child(mgmt_btns)

	_profile_status_label = _section_note()
	_profile_status_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	vb.add_child(_profile_status_label)

	if _profile_confirm_dialog == null:
		_profile_confirm_dialog = ConfirmationDialog.new()
		if "force_native" in _profile_confirm_dialog:
			_profile_confirm_dialog.set("force_native", true)
		_profile_confirm_dialog.confirmed.connect(_on_profile_dialog_confirmed)
		_profile_confirm_dialog.canceled.connect(_on_profile_dialog_canceled)
		add_child(_profile_confirm_dialog)


func _on_profiles_changed() -> void:
	_refresh_profiles_list()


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


func _refresh_profiles_list(select_name: String = "") -> void:
	if _profiles_list == null:
		return
	var target_name := select_name
	if target_name.is_empty():
		target_name = _selected_profile_name()
	if target_name.is_empty():
		target_name = CompanionConfig.active_profile_name
	var names: PackedStringArray = CompanionConfig.list_profiles()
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
	action: String,
	target: String,
	dialog_title: String,
	body_text: String,
	ok_text: String,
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
	var err := CompanionConfig.load_profile(sel)
	if not err.is_empty():
		if _profile_status_label:
			_profile_status_label.text = err
		return
	var loaded_name := CompanionConfig.active_profile_name if not CompanionConfig.active_profile_name.is_empty() else sel
	_sync_from_config()
	_refresh_profiles_list(loaded_name)
	if _profile_name_edit:
		_profile_name_edit.text = loaded_name
	if _profile_status_label:
		_profile_status_label.text = "Loaded profile \"%s\" (previous setup backed up)." % loaded_name


func _on_profile_save_new_pressed() -> void:
	var raw_name := _profile_name_edit.text if _profile_name_edit else ""
	var safe := CompanionConfig.sanitize_profile_name(raw_name)
	if safe.is_empty():
		if _profile_status_label:
			_profile_status_label.text = "Enter a valid profile name (letters, numbers, spaces, '-', '_')."
		return
	var existing := CompanionConfig.resolve_profile_name(safe)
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
	_on_apply_pressed()
	var err := CompanionConfig.save_profile(target_name)
	if not err.is_empty():
		if _profile_status_label:
			_profile_status_label.text = err
		return
	var saved_name := CompanionConfig.active_profile_name if not CompanionConfig.active_profile_name.is_empty() else target_name
	_refresh_profiles_list(saved_name)
	if _profile_name_edit:
		_profile_name_edit.text = saved_name
	if _profile_status_label:
		_profile_status_label.text = (
			"Updated profile \"%s\"." % saved_name
			if is_update
			else "Saved profile \"%s\"." % saved_name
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
	_refresh_profiles_list(new_safe)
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
	var err := CompanionConfig.delete_profile(target)
	if not err.is_empty():
		if _profile_status_label:
			_profile_status_label.text = err
		return
	_refresh_profiles_list()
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
	_sync_from_config()
	_refresh_profiles_list(CompanionConfig.active_profile_name)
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
