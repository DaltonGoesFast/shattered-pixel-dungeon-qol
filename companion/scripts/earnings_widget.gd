extends Control

## SPD-styled Monthly Earnings Goal + Top 3 Donors widget (YouTube + Twitch).

const _SpdUi := preload("res://scripts/spd_ui_art.gd")

const _RANK_COLORS := [
	Color(1.0, 0.84, 0.25, 1.0),   # 1st Gold
	Color(0.85, 0.88, 0.92, 1.0),  # 2nd Silver
	Color(0.88, 0.62, 0.40, 1.0),  # 3rd Bronze
]

var _panel: PanelContainer
var _margin: MarginContainer
var _vbox: VBoxContainer
var _header_label: Label
var _subtitle_label: Label
var _bar_holder: Control
var _bar_track: ColorRect
var _bar_fill_tex: TextureRect
var _bar_fill_atlas: AtlasTexture
var _bar_fill_solid: ColorRect
var _goal_label: Label
var _breakdown_label: Label
var _donors_box: VBoxContainer

var _current_fraction: float = 0.0
## Horizontal chrome+padding inset used to keep the progress bar inside the frame.
var _chrome_inset_h_px: int = 0


func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	_build()
	EarningsState.state_changed.connect(_on_state_changed)
	CompanionConfig.settings_saved.connect(_on_cfg)
	CompanionConfig.settings_loaded.connect(_on_cfg)
	CompanionConfig.preview_visibility_changed.connect(_on_cfg)
	get_viewport().size_changed.connect(_apply_layout)
	_on_cfg()


func _build() -> void:
	clip_contents = false

	_panel = PanelContainer.new()
	_panel.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_panel.clip_contents = true
	_panel.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST
	add_child(_panel)

	_margin = MarginContainer.new()
	_margin.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_panel.add_child(_margin)

	_vbox = VBoxContainer.new()
	_vbox.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_vbox.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_margin.add_child(_vbox)

	_header_label = Label.new()
	_header_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_header_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_SpdUi.apply_label_smooth(_header_label)
	_vbox.add_child(_header_label)

	_subtitle_label = Label.new()
	_subtitle_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_subtitle_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_SpdUi.apply_label_smooth(_subtitle_label)
	_vbox.add_child(_subtitle_label)

	_bar_holder = Control.new()
	_bar_holder.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_bar_holder.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_bar_holder.clip_contents = false
	_vbox.add_child(_bar_holder)

	_bar_track = ColorRect.new()
	_bar_track.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_bar_holder.add_child(_bar_track)

	_bar_fill_tex = TextureRect.new()
	_bar_fill_atlas = _SpdUi.exp_fill_texture(false)
	_bar_fill_tex.texture = _bar_fill_atlas
	_bar_fill_tex.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_bar_fill_tex.stretch_mode = TextureRect.STRETCH_SCALE
	_bar_fill_tex.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_SpdUi.apply_nearest(_bar_fill_tex)
	_bar_holder.add_child(_bar_fill_tex)

	_bar_fill_solid = ColorRect.new()
	_bar_fill_solid.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_bar_holder.add_child(_bar_fill_solid)

	_goal_label = Label.new()
	_goal_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_SpdUi.apply_label_smooth(_goal_label)
	_vbox.add_child(_goal_label)

	_breakdown_label = Label.new()
	_breakdown_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_SpdUi.apply_label_smooth(_breakdown_label)
	_vbox.add_child(_breakdown_label)

	_donors_box = VBoxContainer.new()
	_donors_box.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_donors_box.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_vbox.add_child(_donors_box)

	_bar_holder.resized.connect(_layout_progress_bar)


func _on_cfg() -> void:
	_apply_style()
	_refresh_content()
	_apply_layout()


func _on_state_changed() -> void:
	_refresh_content()
	_apply_layout()


func _snap_font_size(fs: int) -> int:
	var n := clampi(fs, 8, 96)
	if n % 8 == 0:
		return n
	if n % 2 != 0:
		n += 1
	return clampi(n, 8, 96)


func _style_label(
	lab: Label,
	fs: int,
	color: Color,
	align: HorizontalAlignment,
	shadow: bool,
	outline: bool = false,
) -> void:
	if lab == null:
		return
	# Same soft HUD face as bestiary XP text — nearest pixel font + outline reads crunchy on bars.
	lab.add_theme_font_override("font", _SpdUi.hud_font())
	_SpdUi.apply_label_smooth(lab)
	lab.add_theme_font_size_override("font_size", _snap_font_size(fs))
	lab.add_theme_color_override("font_color", color)
	lab.horizontal_alignment = align
	if shadow or outline:
		lab.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.9 if outline else 0.75))
		lab.add_theme_constant_override("shadow_offset_x", 1)
		lab.add_theme_constant_override("shadow_offset_y", 1)
	else:
		lab.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0))
		lab.add_theme_constant_override("shadow_offset_x", 0)
		lab.add_theme_constant_override("shadow_offset_y", 0)
	if outline:
		lab.add_theme_constant_override("outline_size", 3)
		lab.add_theme_color_override("font_outline_color", Color(0, 0, 0, 0.95))
	else:
		lab.add_theme_constant_override("outline_size", 0)


func _apply_style() -> void:
	var sb: StyleBoxTexture = null
	if _panel:
		sb = _SpdUi.chrome_style(
			CompanionConfig.earnings_chrome_style,
			CompanionConfig.earnings_chrome_scale,
			CompanionConfig.earnings_chrome_color,
			CompanionConfig.earnings_chrome_orientation,
			CompanionConfig.earnings_chrome_opacity
		)
		if sb == null or sb.texture == null:
			sb = _SpdUi.chrome_style_window(
				CompanionConfig.earnings_chrome_scale,
				CompanionConfig.earnings_chrome_color,
				CompanionConfig.earnings_chrome_orientation,
				CompanionConfig.earnings_chrome_opacity
			)
		sb.content_margin_left = 0
		sb.content_margin_right = 0
		sb.content_margin_top = 0
		sb.content_margin_bottom = 0
		_panel.add_theme_stylebox_override("panel", sb)

	var pad_h := clampi(CompanionConfig.earnings_padding_h_px, 0, 64)
	var pad_v := clampi(CompanionConfig.earnings_padding_v_px, 0, 64)
	var sep := clampi(CompanionConfig.earnings_line_separation_px, 0, 48)
	var ml := maxi(pad_h, int(ceil(sb.texture_margin_left))) if sb else pad_h
	var mr := maxi(pad_h, int(ceil(sb.texture_margin_right))) if sb else pad_h
	_chrome_inset_h_px = ml + mr
	var mt := maxi(pad_v, int(ceil(sb.texture_margin_top))) if sb else pad_v
	var mb := maxi(pad_v, int(ceil(sb.texture_margin_bottom))) if sb else pad_v
	if _margin:
		_margin.add_theme_constant_override("margin_left", ml)
		_margin.add_theme_constant_override("margin_right", mr)
		_margin.add_theme_constant_override("margin_top", mt)
		_margin.add_theme_constant_override("margin_bottom", mb)
	if _vbox:
		_vbox.add_theme_constant_override("separation", sep)
	if _donors_box:
		_donors_box.add_theme_constant_override("separation", maxi(1, sep / 2))

	var align := (
		HORIZONTAL_ALIGNMENT_CENTER
		if CompanionConfig.earnings_text_align == "center"
		else HORIZONTAL_ALIGNMENT_LEFT
	)
	var shadow := CompanionConfig.earnings_text_shadow
	_style_label(
		_header_label,
		CompanionConfig.earnings_header_font_size_px,
		CompanionConfig.earnings_header_font_color,
		align,
		shadow
	)
	_style_label(
		_subtitle_label,
		CompanionConfig.earnings_subtitle_font_size_px,
		CompanionConfig.earnings_subtitle_font_color,
		align,
		shadow
	)
	var over_bar := CompanionConfig.earnings_goal_text_over_bar and CompanionConfig.earnings_show_progress_bar
	_style_label(
		_goal_label,
		CompanionConfig.earnings_goal_font_size_px,
		CompanionConfig.earnings_goal_font_color,
		HORIZONTAL_ALIGNMENT_CENTER if over_bar else align,
		shadow,
		over_bar
	)
	_style_label(
		_breakdown_label,
		maxi(8, CompanionConfig.earnings_goal_font_size_px - 2),
		CompanionConfig.earnings_subtitle_font_color,
		align,
		shadow
	)
	if _bar_track:
		_bar_track.color = CompanionConfig.earnings_bar_track_color
	if _bar_fill_solid:
		_bar_fill_solid.color = CompanionConfig.earnings_bar_fill_color


func _apply_goal_text_placement() -> void:
	if _goal_label == null or _bar_holder == null or _vbox == null:
		return
	var over := CompanionConfig.earnings_goal_text_over_bar and CompanionConfig.earnings_show_progress_bar
	if over:
		if _goal_label.get_parent() != _bar_holder:
			if _goal_label.get_parent():
				_goal_label.get_parent().remove_child(_goal_label)
			_bar_holder.add_child(_goal_label)
		_goal_label.z_index = 4
		_goal_label.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	else:
		if _goal_label.get_parent() != _vbox:
			if _goal_label.get_parent():
				_goal_label.get_parent().remove_child(_goal_label)
			_vbox.add_child(_goal_label)
			_vbox.move_child(_goal_label, _bar_holder.get_index() + 1)
		_goal_label.z_index = 0
		_goal_label.set_anchors_and_offsets_preset(Control.PRESET_TOP_LEFT)
		_goal_label.size_flags_horizontal = Control.SIZE_EXPAND_FILL


func _format_template(tpl: String, tokens: Dictionary) -> String:
	var out := tpl
	for k in tokens.keys():
		out = out.replace("{" + str(k) + "}", str(tokens[k]))
	return out


func _short_name(raw: String, max_len: int) -> String:
	var s := raw.strip_edges()
	if s.is_empty():
		return "-"
	if max_len <= 0 or s.length() <= max_len:
		return s
	return s.substr(0, maxi(1, max_len - 2)) + ".."


func _refresh_content() -> void:
	var is_preview := CompanionConfig.preview_pin_for_element("earnings")
	visible = CompanionConfig.element_enabled(self, "earnings")
	if not visible:
		return

	var track_yt := CompanionConfig.earnings_track_youtube
	var track_tw := CompanionConfig.earnings_track_twitch
	var month_label := EarningsState.month_label
	if month_label.is_empty():
		month_label = EarningsState.format_month_label(EarningsState.current_month_key())
	var goal_c := maxi(0, CompanionConfig.earnings_goal_cents)
	if EarningsState.hub_connected and EarningsState.goal_cents > 0:
		goal_c = EarningsState.goal_cents
	var yt_c := EarningsState.youtube_cents if track_yt else 0
	var tw_c := EarningsState.twitch_cents if track_tw else 0
	var tt_c := EarningsState.tiktok_cents
	var manual_c := EarningsState.manual_cents
	var earned_c := yt_c + tw_c + tt_c + manual_c
	var top_donors: Array = EarningsState.filtered_top_donors(track_yt, track_tw, 3, true)

	if is_preview:
		var sample := EarningsState.sample_preview_payload()
		month_label = str(sample.get("month_label", month_label))
		goal_c = maxi(goal_c, int(sample.get("goal_cents", 20000)))
		yt_c = int(sample.get("youtube_cents", 10000)) if track_yt else 0
		tw_c = int(sample.get("twitch_cents", 4250)) if track_tw else 0
		tt_c = int(sample.get("tiktok_cents", 1000))
		manual_c = int(sample.get("manual_cents", 0))
		earned_c = yt_c + tw_c + tt_c + manual_c
		top_donors = EarningsState.filter_donor_list(sample.get("donors", []), track_yt, track_tw, 3, true)

	_current_fraction = clampf(float(earned_c) / float(goal_c), 0.0, 1.0) if goal_c > 0 else 0.0
	var pct_int := int(round((float(earned_c) / float(goal_c)) * 100.0)) if goal_c > 0 else 0
	var tokens := {
		"month": month_label,
		"earned": EarningsState.format_usd(earned_c),
		"goal": EarningsState.format_usd(goal_c),
		"percent": "%d%%" % pct_int,
		"youtube": EarningsState.format_usd(yt_c),
		"twitch": EarningsState.format_usd(tw_c),
		"tiktok": EarningsState.format_usd(tt_c),
	}

	var header_txt := _format_template(CompanionConfig.earnings_header_text.strip_edges(), tokens)
	_header_label.text = header_txt
	_header_label.visible = not header_txt.is_empty()

	var sub_txt := _format_template(CompanionConfig.earnings_subtitle_text.strip_edges(), tokens)
	_subtitle_label.text = sub_txt
	_subtitle_label.visible = not sub_txt.is_empty()

	_bar_holder.visible = CompanionConfig.earnings_show_progress_bar
	_apply_goal_text_placement()

	_goal_label.visible = CompanionConfig.earnings_show_goal_text
	if goal_c > 0:
		_goal_label.text = "%s / %s (%d%%)" % [
			EarningsState.format_usd(earned_c),
			EarningsState.format_usd(goal_c),
			pct_int,
		]
	else:
		_goal_label.text = EarningsState.format_usd(earned_c)

	var show_bd := CompanionConfig.earnings_show_platform_breakdown and (track_yt or track_tw or tt_c > 0)
	_breakdown_label.visible = show_bd
	if show_bd:
		var parts: PackedStringArray = []
		if track_yt:
			parts.append("YT %s" % EarningsState.format_usd(yt_c))
		if track_tw:
			parts.append("TW %s" % EarningsState.format_usd(tw_c))
		if tt_c > 0:
			parts.append("TT %s" % EarningsState.format_usd(tt_c))
		_breakdown_label.text = " · ".join(parts)

	_rebuild_donors(top_donors)


func _rebuild_donors(top_donors: Array) -> void:
	if _donors_box == null:
		return
	for child in _donors_box.get_children():
		_donors_box.remove_child(child)
		child.queue_free()

	if not CompanionConfig.earnings_show_top_donors:
		_donors_box.visible = false
		return

	if top_donors.is_empty():
		if CompanionConfig.earnings_hide_empty_donors:
			_donors_box.visible = false
			return
		_donors_box.visible = true
		var empty_lab := Label.new()
		empty_lab.mouse_filter = Control.MOUSE_FILTER_IGNORE
		_SpdUi.apply_label_smooth(empty_lab)
		empty_lab.text = "No donors yet this month"
		var muted := CompanionConfig.earnings_donors_font_color
		muted.a *= 0.65
		var align := (
			HORIZONTAL_ALIGNMENT_CENTER
			if CompanionConfig.earnings_text_align == "center"
			else HORIZONTAL_ALIGNMENT_LEFT
		)
		_style_label(
			empty_lab,
			CompanionConfig.earnings_donors_font_size_px,
			muted,
			align,
			CompanionConfig.earnings_text_shadow
		)
		_donors_box.add_child(empty_lab)
		return

	_donors_box.visible = true
	var dfs := _snap_font_size(CompanionConfig.earnings_donors_font_size_px)
	var shadow := CompanionConfig.earnings_text_shadow
	var max_chars := CompanionConfig.earnings_donor_name_max_chars
	for i in range(top_donors.size()):
		var entry: Dictionary = top_donors[i]
		var row := HBoxContainer.new()
		row.mouse_filter = Control.MOUSE_FILTER_IGNORE
		row.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		row.add_theme_constant_override("separation", 6)

		var rank_lab := Label.new()
		rank_lab.mouse_filter = Control.MOUSE_FILTER_IGNORE
		_SpdUi.apply_label_smooth(rank_lab)
		rank_lab.text = "%d." % (i + 1)
		var rank_col: Color = _RANK_COLORS[mini(i, _RANK_COLORS.size() - 1)]
		_style_label(rank_lab, dfs, rank_col, HORIZONTAL_ALIGNMENT_LEFT, shadow)
		row.add_child(rank_lab)

		if CompanionConfig.earnings_show_platform_icons:
			var plat := str(entry.get("platform", "youtube")).to_lower()
			if plat == "both":
				_add_platform_icon(row, "youtube", dfs)
				_add_platform_icon(row, "twitch", dfs)
			else:
				_add_platform_icon(row, plat, dfs)

		var name_lab := Label.new()
		name_lab.mouse_filter = Control.MOUSE_FILTER_IGNORE
		_SpdUi.apply_label_smooth(name_lab)
		name_lab.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		name_lab.clip_text = true
		name_lab.text_overrun_behavior = TextServer.OVERRUN_TRIM_ELLIPSIS
		name_lab.text = _short_name(str(entry.get("username", "")), max_chars)
		_style_label(
			name_lab,
			dfs,
			CompanionConfig.earnings_donors_font_color,
			HORIZONTAL_ALIGNMENT_LEFT,
			shadow
		)
		row.add_child(name_lab)

		if CompanionConfig.earnings_show_donor_amounts:
			var amt_lab := Label.new()
			amt_lab.mouse_filter = Control.MOUSE_FILTER_IGNORE
			_SpdUi.apply_label_smooth(amt_lab)
			amt_lab.text = EarningsState.format_usd(int(entry.get("cents", 0)))
			_style_label(
				amt_lab,
				dfs,
				rank_col,
				HORIZONTAL_ALIGNMENT_RIGHT,
				shadow
			)
			row.add_child(amt_lab)

		_donors_box.add_child(row)


func _add_platform_icon(row: HBoxContainer, platform: String, font_px: int) -> void:
	var tex := _SpdUi.social_icon_for_platform(platform)
	if tex == null:
		return
	var icon := TextureRect.new()
	icon.texture = tex
	icon.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST
	icon.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	icon.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	var side := maxi(12, font_px)
	icon.custom_minimum_size = Vector2(side, side)
	icon.size_flags_vertical = Control.SIZE_SHRINK_CENTER
	icon.mouse_filter = Control.MOUSE_FILTER_IGNORE
	row.add_child(icon)


func _bar_inner_width() -> float:
	var inset := float(_chrome_inset_h_px)
	if inset <= 0.0:
		inset = float(clampi(CompanionConfig.earnings_padding_h_px, 0, 64) * 2)
	return maxf(48.0, _panel_layout_width() - inset - 16.0)


func _panel_layout_width() -> float:
	var L := CompanionConfig.layout_data_for(self)
	var zone_w := float(maxi(L.earnings_zone_width_px, 64))
	var hud_s := clampf(CompanionConfig.earnings_hud_scale, 0.5, 4.0)
	return maxf(64.0, zone_w / hud_s)


func _sync_bar_holder_min_size() -> void:
	if _bar_holder == null:
		return
	var bar_h := float(clampi(CompanionConfig.earnings_bar_height_px, 4, 64))
	var h := bar_h
	if CompanionConfig.earnings_goal_text_over_bar and CompanionConfig.earnings_show_goal_text:
		h = maxf(h, float(_snap_font_size(CompanionConfig.earnings_goal_font_size_px) + 6))
	var inner_w := _bar_inner_width()
	_bar_holder.custom_minimum_size = Vector2(inner_w, h)


func _layout_progress_bar(_unused: Variant = null) -> void:
	if _bar_holder == null or _bar_track == null or not _bar_holder.visible:
		return
	var holder_w := _bar_holder.size.x
	if holder_w < 2.0:
		holder_w = _bar_inner_width()
	var bar_h := float(clampi(CompanionConfig.earnings_bar_height_px, 4, 64))
	var holder_h := maxf(bar_h, _bar_holder.size.y)
	if CompanionConfig.earnings_goal_text_over_bar and CompanionConfig.earnings_show_goal_text:
		holder_h = maxf(holder_h, float(_snap_font_size(CompanionConfig.earnings_goal_font_size_px) + 6))
	var y_off := roundf((holder_h - bar_h) * 0.5)

	_bar_track.position = Vector2(0.0, y_off)
	_bar_track.size = Vector2(holder_w, bar_h)

	var fill_w := holder_w * _current_fraction
	var use_art := CompanionConfig.earnings_use_spd_bar_art and _bar_fill_atlas != null
	if use_art:
		var region := _SpdUi.EXP_LARGE
		var src_w := maxf(1.0, float(region.size.x) * _current_fraction) if _current_fraction > 0.0 else 0.0
		_bar_fill_atlas.region = Rect2(
			float(region.position.x),
			float(region.position.y),
			src_w,
			float(region.size.y)
		)
		_bar_fill_tex.texture = _bar_fill_atlas
		_bar_fill_tex.position = Vector2(0.0, y_off)
		_bar_fill_tex.size = Vector2(fill_w, bar_h)
		_bar_fill_tex.visible = fill_w >= 0.5
		_bar_fill_solid.visible = false
	else:
		_bar_fill_tex.visible = false
		_bar_fill_solid.position = Vector2(0.0, y_off)
		_bar_fill_solid.size = Vector2(fill_w, bar_h)
		_bar_fill_solid.visible = fill_w >= 0.5

	if _goal_label and CompanionConfig.earnings_goal_text_over_bar:
		_goal_label.position = Vector2(0.0, 0.0)
		_goal_label.size = Vector2(holder_w, holder_h)


func _apply_layout() -> void:
	if not is_inside_tree():
		return
	var canvas := CompanionConfig.layout_canvas_size(self)
	CompanionConfig.apply_earnings_zone_layout(self, canvas)
	position = Vector2(roundf(position.x), roundf(position.y))

	var hud_s := clampf(CompanionConfig.earnings_hud_scale, 0.5, 4.0)
	var panel_w := _panel_layout_width()
	if _panel:
		_panel.custom_minimum_size = Vector2(panel_w, 0.0)
		_panel.size_flags_horizontal = Control.SIZE_SHRINK_BEGIN
		_panel.size_flags_vertical = Control.SIZE_SHRINK_BEGIN
		_panel.scale = Vector2(hud_s, hud_s)
		_panel.reset_size()
	_sync_bar_holder_min_size()
	_layout_progress_bar()

	var L := CompanionConfig.layout_data_for(self)
	var y := int(offset_top)
	var max_h := maxi(32, int(canvas.y) - y - L.earnings_zone_bottom_margin_px)
	var panel_h := 48.0
	if _panel:
		panel_h = maxf(32.0, _panel.get_combined_minimum_size().y * hud_s)
	var hh: int
	if L.earnings_zone_height_px <= 0:
		hh = clampi(int(ceil(panel_h)), 32, max_h)
		clip_contents = panel_h > float(max_h) + 0.5
	else:
		hh = clampi(L.earnings_zone_height_px, 32, max_h)
		clip_contents = true
	offset_bottom = offset_top + float(hh)
