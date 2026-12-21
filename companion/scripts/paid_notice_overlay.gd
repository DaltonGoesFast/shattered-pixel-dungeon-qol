extends Control
## Hub paid-notice overlays: YouTube superchat/membership, Twitch sub/resub/bits, TikTok gifts.

const _SpdUi := preload("res://scripts/spd_ui_art.gd")
const _FONT := preload("res://assets/fonts/pixel_font.ttf")

const KIND_SUPERCHAT := "superchat"
const KIND_GIFTED := "gifted_membership"
const KIND_GIFTED_SUBS := "gifted_subs"
const KIND_MEMBERSHIP := "membership"
const KIND_SUB := "sub"
const KIND_CHEER := "cheer"
const KIND_TIKTOK_GIFT := "tiktok_gift"
const KIND_YOUTUBE_JEWELS := "youtube_jewels"
const KIND_HIGHLIGHT := "highlight"

var _slot: Control
var _row: Control
var _panel: PanelContainer
var _margin: MarginContainer
var _vbox: VBoxContainer
var _kind_label: Label
var _title_label: Label
var _body_label: Label

var _queue: Array[Dictionary] = []
var _busy: bool = false
var _preview_pinned: bool = false
var _preview_sample: Dictionary = {}
var _playback_generation: int = 0
var _active_tween: Tween
var _obs_scene_known: bool = false
var _scene_kind: StringName = CompanionConfig.SCENE_UNKNOWN


func _ready() -> void:
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	_build()
	HubClient.paid_notice_received.connect(_on_paid_notice)
	HubClient.obs_scene_changed.connect(_on_hub_obs_scene_changed)
	HubClient.disconnected_from_hub.connect(_on_obs_disconnected)
	_obs_scene_known = HubClient.obs_scene_known
	_scene_kind = HubClient.obs_scene_kind
	CompanionConfig.settings_saved.connect(_on_cfg)
	CompanionConfig.settings_loaded.connect(_on_cfg)
	CompanionConfig.preview_visibility_changed.connect(_update_layer_visibility)
	get_viewport().size_changed.connect(_apply_layout)
	_on_cfg()


func _build() -> void:
	_slot = Control.new()
	_slot.name = "PaidNoticeSlot"
	_slot.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_slot.clip_contents = false
	add_child(_slot)

	_row = Control.new()
	_row.name = "PaidNoticeRow"
	_row.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_row.set_anchors_preset(Control.PRESET_TOP_WIDE)
	_row.offset_bottom = 180.0
	_row.modulate.a = 0.0
	_slot.add_child(_row)

	_panel = PanelContainer.new()
	_panel.name = "Panel"
	_panel.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_panel.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	_panel.custom_minimum_size = Vector2(280, 80)
	_panel.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST
	_row.add_child(_panel)

	_margin = MarginContainer.new()
	_margin.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_panel.add_child(_margin)

	_vbox = VBoxContainer.new()
	_vbox.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_margin.add_child(_vbox)

	_kind_label = Label.new()
	_kind_label.autowrap_mode = TextServer.AUTOWRAP_OFF
	_title_label = Label.new()
	_title_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	_body_label = Label.new()
	_body_label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	for lab in [_kind_label, _title_label, _body_label]:
		lab.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST
	_vbox.add_child(_kind_label)
	_vbox.add_child(_title_label)
	_vbox.add_child(_body_label)


func _on_cfg() -> void:
	_apply_chrome()
	_apply_padding()
	_apply_fonts()
	_apply_layout()
	_update_layer_visibility()
	if _preview_pinned:
		_render_item(_preview_sample)


func _on_hub_obs_scene_changed(_scene_name: String, kind: StringName, obs_connected: bool) -> void:
	if obs_connected and kind != CompanionConfig.SCENE_UNKNOWN:
		_obs_scene_known = true
		_scene_kind = kind
	else:
		_obs_scene_known = false
		_scene_kind = CompanionConfig.SCENE_UNKNOWN
	_update_layer_visibility()


func _on_obs_disconnected() -> void:
	_obs_scene_known = false
	_scene_kind = CompanionConfig.SCENE_UNKNOWN
	_update_layer_visibility()


func _update_layer_visibility() -> void:
	## CanvasLayer visibility is owned by StreamCanvas scene gates; keep self in sync.
	var kind := _scene_kind if _obs_scene_known else CompanionConfig.SCENE_UNKNOWN
	visible = CompanionConfig.element_visible_on_scene(self, "paid_notices", kind)


func _apply_chrome() -> void:
	if _panel == null:
		return
	var sb: StyleBoxTexture = _SpdUi.chrome_style(
		CompanionConfig.paid_notice_chrome_style,
		CompanionConfig.paid_notice_chrome_scale,
		CompanionConfig.paid_notice_chrome_color,
		CompanionConfig.paid_notice_chrome_orientation,
		CompanionConfig.paid_notice_chrome_opacity
	)
	if sb == null or sb.texture == null:
		sb = _SpdUi.chrome_style_toast(
			CompanionConfig.paid_notice_chrome_scale,
			CompanionConfig.paid_notice_chrome_color,
			CompanionConfig.paid_notice_chrome_orientation,
			CompanionConfig.paid_notice_chrome_opacity
		)
	_panel.add_theme_stylebox_override("panel", sb)


func _apply_padding() -> void:
	if _margin == null or _vbox == null:
		return
	var pad_h := clampi(CompanionConfig.paid_notice_padding_h_px, 0, 64)
	var pad_v := clampi(CompanionConfig.paid_notice_padding_v_px, 0, 64)
	_margin.add_theme_constant_override("margin_left", pad_h)
	_margin.add_theme_constant_override("margin_right", pad_h)
	_margin.add_theme_constant_override("margin_top", pad_v)
	_margin.add_theme_constant_override("margin_bottom", pad_v)
	_vbox.add_theme_constant_override(
		"separation", clampi(CompanionConfig.paid_notice_line_separation_px, 0, 48)
	)


func _apply_fonts() -> void:
	# Even sizes keep SPD pixel font glyphs on the pixel grid.
	var kind_fs := _snap_pixel_font_size(CompanionConfig.paid_notice_kind_font_size_px)
	var title_fs := _snap_pixel_font_size(CompanionConfig.paid_notice_title_font_size_px)
	var body_fs := _snap_pixel_font_size(CompanionConfig.paid_notice_body_font_size_px)
	var align := (
		HORIZONTAL_ALIGNMENT_CENTER
		if CompanionConfig.paid_notice_text_align == "center"
		else HORIZONTAL_ALIGNMENT_LEFT
	)
	_style_label(_kind_label, kind_fs, CompanionConfig.paid_notice_kind_font_color, align)
	_style_label(_title_label, title_fs, CompanionConfig.paid_notice_title_font_color, align)
	_style_label(_body_label, body_fs, CompanionConfig.paid_notice_body_font_color, align)


func _snap_pixel_font_size(fs: int) -> int:
	var n := clampi(fs, 8, 96)
	# Prefer multiples of 8 (native SPD pixel steps); fall back to even.
	if n % 8 == 0:
		return n
	if n % 2 != 0:
		n += 1
	return clampi(n, 8, 96)


func _style_label(lab: Label, fs: int, color: Color, align: HorizontalAlignment) -> void:
	if lab == null:
		return
	lab.add_theme_font_override("font", _FONT)
	lab.add_theme_font_size_override("font_size", fs)
	lab.add_theme_color_override("font_color", color)
	lab.horizontal_alignment = align
	if CompanionConfig.paid_notice_text_shadow:
		lab.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.85))
		lab.add_theme_constant_override("shadow_offset_x", 1)
		lab.add_theme_constant_override("shadow_offset_y", 1)
	else:
		lab.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0))
		lab.add_theme_constant_override("shadow_offset_x", 0)
		lab.add_theme_constant_override("shadow_offset_y", 0)


func _apply_layout() -> void:
	if _slot == null:
		return
	var canvas := CompanionConfig.layout_canvas_size(self)
	CompanionConfig.apply_paid_notice_zone_layout(_slot, canvas)
	# Keep the toast on whole pixels so the bitmap font stays sharp.
	_slot.position = Vector2(roundf(_slot.position.x), roundf(_slot.position.y))
	_slot.size = Vector2(roundf(_slot.size.x), roundf(_slot.size.y))
	if _row:
		_row.set_anchors_preset(Control.PRESET_TOP_WIDE)
		_row.offset_left = 0.0
		_row.offset_top = 0.0
		_row.offset_right = 0.0
		_row.offset_bottom = maxf(120.0, _slot.size.y)
		_row.scale = Vector2.ONE
		_row.pivot_offset = Vector2(roundf(_row.size.x * 0.5), roundf(_row.size.y * 0.5))


func _on_paid_notice(data: Dictionary) -> void:
	if not CompanionConfig.paid_notice_enabled:
		return
	var kind := _normalize_kind(data)
	if kind.is_empty():
		return
	if not _kind_enabled(kind):
		return
	var item := _build_item(kind, data)
	if str(item.get("title", "")).is_empty() and str(item.get("body", "")).is_empty():
		return
	var cap := clampi(CompanionConfig.paid_notice_queue_max, 1, 32)
	while _queue.size() >= cap:
		_queue.pop_front()
	_queue.append(item)
	if not _busy and not _preview_pinned:
		_play_next()


func _normalize_kind(data: Dictionary) -> String:
	var raw := str(data.get("kind", "")).strip_edges().to_lower()
	if raw.is_empty():
		raw = str(data.get("ui", "")).strip_edges().to_lower()
	match raw:
		"superchat", "super_chat", "yt_superchat", "youtube_superchat", "supersticker", "super_sticker", "yt_supersticker":
			return KIND_SUPERCHAT
		"gifted_membership", "gift_membership", "membership_gift", "gifted", "yt_gift":
			var plat_g := str(data.get("platform", data.get("eventSource", ""))).strip_edges().to_lower()
			if plat_g.contains("twitch"):
				return KIND_GIFTED_SUBS
			return KIND_GIFTED
		"gifted_subs", "gift_sub", "gift_subscription", "gifted_subscriptions", "twitch_gift":
			return KIND_GIFTED_SUBS
		"membership", "member", "new_sponsor", "yt_member", "yt_membership", "sponsor":
			return KIND_MEMBERSHIP
		"sub", "subscription", "twitch_sub", "subscribe", "resub":
			var plat := str(data.get("platform", data.get("eventSource", ""))).strip_edges().to_lower()
			if plat.contains("youtube") or plat == "yt":
				return KIND_MEMBERSHIP
			return KIND_SUB
		"cheer", "bits", "twitch_cheer":
			return KIND_CHEER
		"tiktok_gift", "gift", "tiktok_donation":
			return KIND_TIKTOK_GIFT
		"youtube_jewels", "jewels", "yt_jewels", "youtube_gift":
			return KIND_YOUTUBE_JEWELS
		"highlight", "highlighted_message", "highlight_my_message", "twitch_highlight":
			return KIND_HIGHLIGHT
		"paid_notice", "notice":
			return str(data.get("kind", "")).strip_edges().to_lower()
		_:
			return ""


func _kind_enabled(kind: String) -> bool:
	match kind:
		KIND_SUPERCHAT, KIND_CHEER, KIND_TIKTOK_GIFT, KIND_YOUTUBE_JEWELS:
			return CompanionConfig.paid_notice_enable_superchat
		KIND_GIFTED, KIND_GIFTED_SUBS:
			return CompanionConfig.paid_notice_enable_gifted_membership
		KIND_MEMBERSHIP, KIND_SUB:
			return CompanionConfig.paid_notice_enable_sub
		KIND_HIGHLIGHT:
			return CompanionConfig.paid_notice_enable_highlight
		_:
			return false


func _build_item(kind: String, data: Dictionary) -> Dictionary:
	var user := str(
		data.get(
			"username",
			data.get("user", data.get("userName", data.get("display_name", "")))
		)
	).strip_edges()
	var message := str(
		data.get("message", data.get("text", data.get("msg", "")))
	).strip_edges()
	var amount := str(data.get("amount_display", data.get("amount", data.get("value", "")))).strip_edges()
	if amount.is_empty() and int(data.get("amount_cents", 0)) > 0:
		amount = EarningsState.format_usd(int(data.get("amount_cents", 0)))
	var tier := str(data.get("tier", data.get("sub_tier", ""))).strip_edges()
	var months_int := int(data.get("months", data.get("cumulative_months", 0)))
	var months := str(months_int) if months_int > 0 else ""
	var count_int := int(data.get("count", data.get("gift_count", data.get("total", 0))))
	var count := str(count_int) if count_int > 0 else ""
	var gift_name := str(data.get("gift_name", "")).strip_edges()
	var ttl := CompanionConfig.paid_notice_default_ttl_sec
	if data.has("ttl_sec"):
		ttl = maxf(0.5, float(data.get("ttl_sec")))
	elif data.has("duration_sec"):
		ttl = maxf(0.5, float(data.get("duration_sec")))

	var kind_title := _kind_banner(kind)
	var title := ""
	var body := message
	match kind:
		KIND_SUPERCHAT:
			if user.is_empty():
				title = "Super Chat"
			elif amount.is_empty():
				title = "%s — Super Chat" % user
			else:
				title = "%s — Super Chat %s" % [user, amount]
		KIND_CHEER:
			if user.is_empty():
				title = "Cheer %s" % amount if not amount.is_empty() else "Cheer"
			elif amount.is_empty():
				title = "%s cheered!" % user
			else:
				title = "%s cheered %s!" % [user, amount]
		KIND_TIKTOK_GIFT:
			var gift_desc := gift_name if not gift_name.is_empty() else "TikTok Gift"
			if count_int > 1:
				gift_desc = "%dx %s" % [count_int, gift_desc]
			if user.is_empty():
				title = gift_desc
			elif amount.is_empty():
				title = "%s sent %s" % [user, gift_desc]
			else:
				title = "%s sent %s (%s)" % [user, gift_desc, amount]
		KIND_YOUTUBE_JEWELS:
			var yt_gift_desc := gift_name if not gift_name.is_empty() else "YouTube Gift"
			if count_int > 1:
				yt_gift_desc = "%dx %s" % [count_int, yt_gift_desc]
			if user.is_empty():
				title = yt_gift_desc
			elif amount.is_empty():
				title = "%s sent %s" % [user, yt_gift_desc]
			else:
				title = "%s sent %s (%s)" % [user, yt_gift_desc, amount]
		KIND_GIFTED:
			if user.is_empty():
				title = "Gifted membership"
			elif count.is_empty() or count_int <= 1:
				title = "%s gifted a membership" % user
			else:
				title = "%s gifted %s memberships" % [user, count]
			body = ""
		KIND_GIFTED_SUBS:
			if user.is_empty():
				title = "Gifted subscriptions"
			elif count.is_empty() or count_int <= 1:
				title = "%s gifted a subscription" % user
			else:
				title = "%s gifted %s subscriptions" % [user, count]
			body = ""
		KIND_MEMBERSHIP:
			if user.is_empty():
				title = "New member"
			else:
				title = "%s became a member" % user
			body = ""
		KIND_SUB:
			if user.is_empty():
				title = "New subscriber"
			elif months.is_empty():
				title = "%s subscribed" % user
			else:
				title = "%s subscribed · %s months" % [user, months]
			if not tier.is_empty():
				if body.is_empty():
					body = tier
				else:
					body = "%s — %s" % [tier, body]
		KIND_HIGHLIGHT:
			if user.is_empty():
				title = "Highlighted message"
			else:
				title = "%s — Highlighted message" % user
		_:
			title = user if not user.is_empty() else kind_title

	return {
		"kind": kind,
		"kind_title": kind_title,
		"title": title,
		"body": body,
		"ttl": ttl,
	}


func _kind_banner(kind: String) -> String:
	match kind:
		KIND_SUPERCHAT:
			return "SUPER CHAT"
		KIND_CHEER:
			return "CHEER"
		KIND_TIKTOK_GIFT:
			return "TIKTOK GIFT"
		KIND_YOUTUBE_JEWELS:
			return "YOUTUBE GIFT"
		KIND_GIFTED:
			return "GIFTED MEMBERSHIP"
		KIND_GIFTED_SUBS:
			return "GIFTED SUBS"
		KIND_MEMBERSHIP:
			return "NEW MEMBER"
		KIND_SUB:
			return "SUBSCRIPTION"
		KIND_HIGHLIGHT:
			return "HIGHLIGHT"
		_:
			return "NOTICE"


func show_preview(sample: Dictionary, pinned: bool) -> void:
	var kind := _normalize_kind(sample)
	var item := _build_item(KIND_SUPERCHAT if kind.is_empty() else kind, sample)
	if not pinned:
		if _preview_pinned:
			clear_preview()
		_queue.push_front(item)
		if not _busy:
			_play_next()
		return
	_cancel_playback()
	_preview_pinned = true
	_preview_sample = item
	_busy = true
	_render_item(_preview_sample)


func clear_preview() -> void:
	_cancel_playback()
	_preview_pinned = false
	_preview_sample.clear()
	_busy = false
	_hide()
	if not _queue.is_empty():
		_play_next()


func is_preview_pinned() -> bool:
	return _preview_pinned


func _cancel_playback() -> void:
	_playback_generation += 1
	if _active_tween and _active_tween.is_valid():
		_active_tween.kill()
	_active_tween = null


func _render_item(item: Dictionary) -> void:
	_apply_layout()
	_apply_chrome()
	_apply_padding()
	_apply_fonts()
	_kind_label.text = str(item.get("kind_title", "SUPER CHAT"))
	_title_label.text = str(item.get("title", "PreviewUser — Super Chat $5.00"))
	_body_label.text = str(item.get("body", "Layout preview message"))
	_body_label.visible = not _body_label.text.is_empty()
	_row.scale = Vector2.ONE
	_row.modulate.a = 1.0
	_row.pivot_offset = Vector2(roundf(_row.size.x * 0.5), roundf(_row.size.y * 0.5))


func _play_next() -> void:
	if _preview_pinned:
		return
	if _queue.is_empty():
		_busy = false
		_hide()
		return
	_busy = true
	var generation := _playback_generation
	_apply_layout()
	_apply_chrome()
	_apply_padding()
	_apply_fonts()
	var item: Dictionary = _queue.pop_front()
	_kind_label.text = str(item.get("kind_title", ""))
	_title_label.text = str(item.get("title", ""))
	_body_label.text = str(item.get("body", ""))
	_body_label.visible = not _body_label.text.is_empty()
	await get_tree().process_frame
	if generation != _playback_generation:
		return
	_row.scale = Vector2.ONE
	_row.pivot_offset = Vector2(roundf(_row.size.x * 0.5), roundf(_row.size.y * 0.5))
	var fade_in := maxf(0.05, CompanionConfig.paid_notice_fade_in_sec)
	var hold := maxf(0.5, float(item.get("ttl", CompanionConfig.paid_notice_default_ttl_sec)))
	var fade_out := maxf(0.05, CompanionConfig.paid_notice_fade_out_sec)
	_active_tween = create_tween().set_parallel(true)
	_active_tween.tween_property(_row, "modulate:a", 1.0, fade_in).from(0.0).set_trans(
		Tween.TRANS_SINE
	).set_ease(Tween.EASE_OUT)
	if CompanionConfig.paid_notice_pop_scale:
		_active_tween.tween_property(_row, "scale", Vector2.ONE, fade_in).from(Vector2(0.94, 0.94)).set_trans(
			Tween.TRANS_BACK
		).set_ease(Tween.EASE_OUT)
	await _active_tween.finished
	if generation != _playback_generation:
		return
	_row.scale = Vector2.ONE
	await get_tree().create_timer(hold).timeout
	if generation != _playback_generation:
		return
	_active_tween = create_tween()
	_active_tween.tween_property(_row, "modulate:a", 0.0, fade_out)
	await _active_tween.finished
	if generation != _playback_generation:
		return
	_active_tween = null
	_play_next()


func _hide() -> void:
	_row.modulate.a = 0.0
	_row.scale = Vector2.ONE
	_kind_label.text = ""
	_title_label.text = ""
	_body_label.text = ""
