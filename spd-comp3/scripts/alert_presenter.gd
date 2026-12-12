extends Control

const _ScrollArt := preload("res://scripts/scroll_command_art.gd")
const _MobArt := preload("res://scripts/mob_command_art.gd")
const _SpdUi := preload("res://scripts/spd_ui_art.gd")

@onready var _slot: Control = $AlertSlot
@onready var _row: HBoxContainer = $AlertSlot/AlertRow
@onready var _icons_row: HBoxContainer = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/CommandIcons
@onready var _alert_inner: HBoxContainer = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner
@onready var _icon_cell: Control = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/CommandIcons/CommandIconCell
@onready var _icon_cell_bg: ColorRect = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/CommandIcons/CommandIconCell/CellBg
@onready var _icon_margin: MarginContainer = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/CommandIcons/CommandIconCell/Margin
@onready var _icon_rune: TextureRect = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/CommandIcons/CommandIconCell/Margin/RuneIcon
@onready var _icon_item: TextureRect = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/CommandIcons/CommandIconCell/ItemIcon
@onready var _panel: PanelContainer = $AlertSlot/AlertRow/PanelContainer
@onready var _panel_margin: MarginContainer = $AlertSlot/AlertRow/PanelContainer/MarginContainer
@onready var _text_vbox: VBoxContainer = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/VBox
@onready var _title: Label = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/VBox/Title
@onready var _subtitle: Label = $AlertSlot/AlertRow/PanelContainer/MarginContainer/AlertInner/VBox/Subtitle
@onready var _fx: Node2D = $FxAnchor
@onready var _particles: CPUParticles2D = $FxAnchor/CPUParticles2D

var _queue: Array[Dictionary] = []
var _busy: bool = false
var _preview_pinned: bool = false
var _preview_sample: Dictionary = {}
var _playback_generation: int = 0
var _active_tween: Tween
## Emitted when command-toast busy state changes (tip toasts yield while true).
signal busy_changed(busy: bool)
## { "request_id", "username", "headline_hint", "command", "monster_hint", "scroll_hint", "slot", "amount", "msec" }
var _pending_tracker: Array[Dictionary] = []
var _mob_idle_frames: Array[Texture2D] = []
var _mob_anim_idx: int = 0
var _mob_anim_accum: float = 0.0
## "none" | "scroll" | "mob" — scroll matches ID strip (rune + corner item).
var _active_command_icon_layout: String = "none"


func _ready() -> void:
	GameWebSocketClient.command_result.connect(_on_command_result)
	GameWebSocketClient.typed_message_received.connect(_on_typed_message_received)
	StreamerBotUdp.command_attempt.connect(_on_streamerbot_command)
	get_node("/root/SpawnResultFileBridge").spawn_result_file_parsed.connect(
		_on_spawn_result_file_parsed
	)
	get_viewport().size_changed.connect(_on_viewport_size_changed)
	CompanionConfig.settings_saved.connect(_on_settings_saved)
	_row.modulate.a = 0.0
	_row.scale = Vector2.ONE
	_icon_rune.texture = null
	_icon_rune.visible = false
	_icon_item.texture = null
	_icon_item.visible = false
	_icons_row.visible = false
	_title.text = ""
	_subtitle.text = ""
	_icon_rune.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST
	_icon_item.texture_filter = CanvasItem.TEXTURE_FILTER_NEAREST
	_apply_command_icon_sizes()
	_configure_particles()
	_apply_alert_chrome()
	_apply_alert_padding()
	_apply_alert_layout()
	_apply_text_alignment()
	_apply_alert_font_sizes()
	_panel.pivot_offset = _panel.size * 0.5
	_row.pivot_offset = _row.size * 0.5
	set_process(true)


func _unhandled_input(event: InputEvent) -> void:
	if event is InputEventKey and event.pressed and not event.echo:
		if event.keycode == KEY_F5:
			CompanionConfig.load_settings()
			_apply_alert_chrome()
			_apply_alert_padding()
			_apply_alert_layout()
			_apply_text_alignment()
			_apply_alert_font_sizes()
			_apply_command_icon_sizes()
			get_viewport().set_input_as_handled()


func _on_viewport_size_changed() -> void:
	_apply_alert_layout()


func _on_settings_saved() -> void:
	_apply_alert_chrome()
	_apply_alert_padding()
	_apply_alert_layout()
	_apply_text_alignment()
	_apply_alert_font_sizes()
	_apply_command_icon_sizes()
	if _preview_pinned:
		_render_item(_preview_sample)


func is_busy() -> bool:
	return _busy or not _queue.is_empty()


func _set_busy(value: bool) -> void:
	if _busy == value:
		return
	_busy = value
	busy_changed.emit(_busy)


func _process(delta: float) -> void:
	var gr: Rect2 = _row.get_global_rect()
	if gr.size.x > 1.0 and gr.size.y > 1.0:
		_fx.global_position = gr.get_center()
	else:
		_fx.global_position = get_viewport_rect().get_center()
	if _mob_idle_frames.size() > 1 and _icon_item.visible:
		_mob_anim_accum += delta
		var fps: float = clampf(CompanionConfig.alert_mob_idle_anim_fps, 0.25, 30.0)
		var spf: float = 1.0 / fps
		while _mob_anim_accum >= spf:
			_mob_anim_accum -= spf
			_mob_anim_idx = (_mob_anim_idx + 1) % _mob_idle_frames.size()
			_icon_item.texture = _mob_idle_frames[_mob_anim_idx]


func _apply_text_alignment() -> void:
	var a: String = CompanionConfig.alert_text_align.to_lower()
	var h: HorizontalAlignment = (
		HORIZONTAL_ALIGNMENT_LEFT if a == "left" else HORIZONTAL_ALIGNMENT_CENTER
	)
	_title.horizontal_alignment = h
	_subtitle.horizontal_alignment = h


func _apply_alert_font_sizes() -> void:
	if _title == null or _subtitle == null:
		return
	var ts: int = maxi(6, CompanionConfig.alert_title_font_size_px)
	var ss: int = maxi(6, CompanionConfig.alert_subtitle_font_size_px)
	_title.add_theme_font_size_override("font_size", ts)
	_subtitle.add_theme_font_size_override("font_size", ss)


func _apply_alert_chrome() -> void:
	if _panel == null:
		return
	var style_id := str(CompanionConfig.alert_chrome_style)
	var chrome_scale := clampf(CompanionConfig.alert_chrome_scale, 0.5, 4.0)
	var chrome_color: Color = CompanionConfig.alert_chrome_color
	var chrome_orient := str(CompanionConfig.alert_chrome_orientation)
	var chrome_opacity := clampf(CompanionConfig.alert_chrome_opacity, 0.0, 1.0)
	var sb: StyleBoxTexture = _SpdUi.chrome_style(
		style_id, chrome_scale, chrome_color, chrome_orient, chrome_opacity
	)
	if sb == null or sb.texture == null:
		sb = _SpdUi.chrome_style_toast(chrome_scale, chrome_color, chrome_orient, chrome_opacity)
	_panel.add_theme_stylebox_override("panel", sb)


func _apply_alert_padding() -> void:
	if _panel_margin == null:
		return
	var pad_h := clampi(CompanionConfig.alert_padding_h_px, 0, 64)
	var pad_v := clampi(CompanionConfig.alert_padding_v_px, 0, 64)
	_panel_margin.add_theme_constant_override("margin_left", pad_h)
	_panel_margin.add_theme_constant_override("margin_right", pad_h)
	_panel_margin.add_theme_constant_override("margin_top", pad_v)
	_panel_margin.add_theme_constant_override("margin_bottom", pad_v)


func _apply_alert_layout() -> void:
	if _slot == null:
		return
	var canvas: Vector2 = CompanionConfig.layout_canvas_size(self)
	CompanionConfig.apply_alert_zone_layout(_slot, canvas)
	# Zone is a max area; toast itself hugs content (not stretched to full zone width).
	if _row:
		_slot.clip_contents = false
		_row.set_anchors_preset(Control.PRESET_TOP_WIDE)
		_row.offset_left = 0.0
		_row.offset_top = 0.0
		_row.offset_right = 0.0
		_row.offset_bottom = maxf(140.0, _slot.size.y)
		_row.alignment = BoxContainer.ALIGNMENT_CENTER
	_apply_command_icon_sizes()
	_fit_toast_to_content()
	if _panel:
		_panel.pivot_offset = _panel.size * 0.5
	if _row:
		_row.pivot_offset = _row.size * 0.5


## Shrink toast to icon+text width (capped by zone). Avoids a long empty chrome strip.
func _fit_toast_to_content() -> void:
	if _panel == null or _slot == null:
		return
	var zone_w := maxf(64.0, _slot.size.x)
	_panel.size_flags_horizontal = Control.SIZE_SHRINK_CENTER
	_panel.size_flags_vertical = Control.SIZE_SHRINK_BEGIN
	_panel.set("custom_maximum_size", Vector2(zone_w, 0.0))

	var pad_h := float(clampi(CompanionConfig.alert_padding_h_px, 0, 64) * 2)
	var sep := 12.0
	var icon_w := 0.0
	if _icons_row != null and _icons_row.visible:
		icon_w = float(maxi(16, CompanionConfig.alert_command_icon_size_px)) + sep
	var text_max := maxf(64.0, zone_w - pad_h - icon_w)

	if _alert_inner:
		_alert_inner.size_flags_horizontal = Control.SIZE_SHRINK_BEGIN
	if _text_vbox:
		_text_vbox.size_flags_horizontal = Control.SIZE_SHRINK_BEGIN
	var wrap_title := _size_toast_label(_title, text_max)
	var wrap_sub := _size_toast_label(_subtitle, text_max)
	# Long lines need a hard width; shrink+autowrap alone collapses to one glyph.
	if wrap_title or wrap_sub:
		_panel.custom_minimum_size = Vector2(zone_w, 0.0)
		if _text_vbox:
			_text_vbox.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	else:
		_panel.custom_minimum_size = Vector2.ZERO
	# Drop VBox gap when subtitle is unused (empty Label still reserved font height).
	if _text_vbox:
		_text_vbox.add_theme_constant_override(
			"separation", 4 if (_subtitle != null and _subtitle.visible) else 0
		)


## Returns true when the label is wrapping to text_max.
func _size_toast_label(label: Label, text_max: float) -> bool:
	if label == null or not label.visible or label.text.strip_edges().is_empty():
		if label != null:
			label.autowrap_mode = TextServer.AUTOWRAP_OFF
			label.custom_minimum_size = Vector2.ZERO
			label.set("custom_maximum_size", Vector2.ZERO)
		return false
	label.size_flags_horizontal = Control.SIZE_SHRINK_BEGIN
	var font := label.get_theme_font("font")
	var font_size := label.get_theme_font_size("font_size")
	var natural := 0.0
	if font != null:
		natural = font.get_string_size(
			label.text, HORIZONTAL_ALIGNMENT_LEFT, -1, font_size
		).x
	# Autowrap only when needed — otherwise min width becomes the full wrap cap
	# and the toast looks stretched empty again.
	if natural > text_max and text_max > 0.0:
		label.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		label.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		label.custom_minimum_size = Vector2(text_max, 0.0)
		label.set("custom_maximum_size", Vector2(text_max, 0.0))
		return true
	label.autowrap_mode = TextServer.AUTOWRAP_OFF
	label.custom_minimum_size = Vector2.ZERO
	label.set("custom_maximum_size", Vector2.ZERO)
	return false


func _apply_command_icon_sizes() -> void:
	if _icon_cell == null or _icon_rune == null or _icon_item == null:
		return
	# Keep mob/scroll art vertically centered beside title/subtitle (was SHRINK_END → bottom-left).
	if _alert_inner:
		_alert_inner.alignment = BoxContainer.ALIGNMENT_CENTER
	if _icons_row:
		_icons_row.size_flags_vertical = Control.SIZE_SHRINK_CENTER
	_icon_cell.size_flags_vertical = Control.SIZE_SHRINK_CENTER
	var s: int = maxi(16, CompanionConfig.alert_command_icon_size_px)
	if _active_command_icon_layout == "mob" or _active_command_icon_layout == "scroll":
		_icon_cell.custom_minimum_size = Vector2(float(s), float(s))
		match _active_command_icon_layout:
			"mob":
				_apply_mob_command_icon_geometry()
			"scroll":
				_apply_scroll_command_icon_geometry()
	else:
		_icon_cell.custom_minimum_size = Vector2.ZERO
	if _icon_cell_bg != null:
		_icon_cell_bg.color = CompanionConfig.icon_cell_background_color
func _apply_scroll_command_icon_geometry() -> void:
	if _icon_margin == null or _icon_item == null:
		return
	_icon_margin.visible = true
	var pad: int = maxi(0, CompanionConfig.id_cell_padding_px)
	_icon_margin.add_theme_constant_override("margin_left", pad)
	_icon_margin.add_theme_constant_override("margin_top", pad)
	_icon_margin.add_theme_constant_override("margin_right", pad)
	_icon_margin.add_theme_constant_override("margin_bottom", pad)
	var s: int = maxi(16, CompanionConfig.alert_command_icon_size_px)
	var inner: int = mini(s - 2 * pad, s - 2 * pad)
	var frac: float = clampf(CompanionConfig.id_known_icon_fraction, 0.15, 0.85)
	var icon_sz: int = maxi(8, int(round(float(inner) * frac)))
	var edge: float = float(maxi(1, pad)) * 0.35
	_icon_item.custom_minimum_size = Vector2.ZERO
	_icon_item.set_anchor(SIDE_LEFT, 1.0)
	_icon_item.set_anchor(SIDE_TOP, 0.0)
	_icon_item.set_anchor(SIDE_RIGHT, 1.0)
	_icon_item.set_anchor(SIDE_BOTTOM, 0.0)
	_icon_item.offset_left = float(-icon_sz) - edge * 0.5
	_icon_item.offset_right = edge * 0.5
	_icon_item.offset_top = edge
	_icon_item.offset_bottom = edge + float(icon_sz)


func _apply_mob_command_icon_geometry() -> void:
	if _icon_margin == null or _icon_item == null:
		return
	_icon_margin.visible = false
	_icon_item.custom_minimum_size = Vector2.ZERO
	_icon_item.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	_icon_item.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_icon_item.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED


func _configure_particles() -> void:
	_particles.emitting = false
	_particles.one_shot = true
	_particles.amount = 48
	_particles.lifetime = 0.85
	_particles.explosiveness = 0.95
	_particles.direction = Vector2(0, -1)
	_particles.spread = 120.0
	_particles.initial_velocity_min = 80.0
	_particles.initial_velocity_max = 180.0
	_particles.scale_amount_min = 2.0
	_particles.scale_amount_max = 5.0


func _on_command_result(success: bool, type_name: String, data: Dictionary) -> void:
	if type_name == "ping_result" and not CompanionConfig.show_ping_alerts:
		return
	if not success and not CompanionConfig.show_failed_command_alerts:
		return
	var row := _pop_pending_row_for_request(data.get("request_id", null))
	var who_key := str(row.get("username", "")).strip_edges()
	if who_key.is_empty():
		for k in ["username", "chatter", "user", "display_name", "login"]:
			if data.has(k):
				var v := str(data[k]).strip_edges()
				if v != "":
					who_key = v
					break
	var who := _spectator_label(who_key)
	var err: String = str(data.get("error", "Unknown error"))
	var headline := ""
	var subtitle := ""
	if success:
		headline = _narration_success(who, type_name, data, row)
	else:
		headline = _narration_failure(who, type_name, err)
	var kind := "confirm" if success else "error"
	var icon_rune: Texture2D = null
	var icon_item: Texture2D = null
	var mob_frames: Array[Texture2D] = []
	if type_name == "scroll_result":
		var pair: Dictionary = _ScrollArt.rune_and_item_for_scroll_result(
			data, row, GameWebSocketClient.last_game_snapshot
		)
		icon_rune = pair.get("rune", null) as Texture2D
		icon_item = pair.get("item", null) as Texture2D
	elif success and (type_name == "spawn_result" or type_name == "champion_result"):
		mob_frames = _mob_idle_frames_for_result(type_name, data, row)
		if mob_frames.size() > 0:
			icon_item = mob_frames[0]
	var cmd_name := ""
	if type_name.ends_with("_result"):
		cmd_name = type_name.trim_suffix("_result")
	_enqueue(
		{
			"kind": kind,
			"headline": headline,
			"subtitle": subtitle,
			"command": cmd_name,
			"monster_hint": str(row.get("monster_hint", "")).strip_edges(),
			"command_icon_rune": icon_rune,
			"command_icon_item": icon_item,
			"mob_idle_frames": mob_frames,
		}
	)


func _is_trivial_spawn_file_ack_headline(headline: String) -> bool:
	var h: String = headline.strip_edges().to_lower()
	if h.is_empty():
		return false
	return (
		h == "ok"
		or h == "success"
		or h == "true"
		or h == "1"
		or h == "done"
		or h == "yes"
	)


func _on_spawn_result_file_parsed(spawn_text: String, item_name: String, points: String) -> void:
	var headline: String = spawn_text.strip_edges()
	var iname: String = item_name.strip_edges()
	var pts: String = points.strip_edges()
	if headline.is_empty() and iname.is_empty():
		return
	## Streamer.bot / file bridge often writes `ok|anything|points` as an ack while the real result already
	## came from WebSocket. Skipping **only** when the middle segment was empty missed `ok|leftovers|123`,
	## which still flashed "ok" + "Points remaining" under rapid successive commands.
	if headline.is_empty():
		headline = iname
	if headline.is_empty():
		return
	if _is_trivial_spawn_file_ack_headline(headline):
		return
	var subtitle: String = ""
	if pts != "":
		subtitle = "Points remaining: %s" % pts
	var icon_rune: Texture2D = null
	var icon_item: Texture2D = null
	var mob_frames_sb: Array[Texture2D] = []
	if CompanionConfig.spawn_result_file_icons and iname != "":
		var pair2: Dictionary = _ScrollArt.rune_and_item_for_scroll_hint(
			iname, GameWebSocketClient.last_game_snapshot
		)
		icon_rune = pair2.get("rune", null) as Texture2D
		icon_item = pair2.get("item", null) as Texture2D
	else:
		mob_frames_sb = _MobArt.idle_frames_for_monster_label(iname)
		if mob_frames_sb.size() > 0:
			icon_item = mob_frames_sb[0]
	_enqueue(
		{
			"kind": "confirm",
			"headline": headline,
			"subtitle": subtitle,
			"command": "",
			"monster_hint": iname,
			"command_icon_rune": icon_rune,
			"command_icon_item": icon_item,
			"mob_idle_frames": mob_frames_sb,
		}
	)


func _spectator_label(raw_username: String) -> String:
	var u := raw_username.strip_edges()
	if u.begins_with("@"):
		u = u.substr(1)
	if u.is_empty():
		return "Someone"
	return u


func _narration_failure(who: String, _type_name: String, err: String) -> String:
	if who == "Someone":
		return err
	return "%s — %s" % [who, err]


func _narration_success(who: String, type_name: String, data: Dictionary, row: Dictionary) -> String:
	if type_name == "ping_result":
		var ver: String = str(data.get("version", "")).strip_edges()
		if ver != "":
			return "%s pinged the companion (%s)" % [who, ver]
		return "%s pinged the companion" % who
	if type_name == "spawn_result":
		var m := _readable_mob_name(_spawn_monster_label(data, row))
		if m.is_empty():
			m = "something"
		return "%s spawned %s" % [who, _with_article(m)]
	if type_name == "champion_result":
		var m := _readable_mob_name(
			str(data.get("monster", row.get("monster_hint", ""))).strip_edges()
		)
		if m.is_empty():
			m = _readable_mob_name(_monster_from_headline_hint(str(row.get("headline_hint", ""))))
		if m.is_empty():
			m = "champion"
		return "%s spawned a champion %s" % [who, m]
	if type_name == "gold_result":
		var amt_v: Variant = row.get("amount", null)
		if amt_v != null and str(amt_v).strip_edges() != "":
			return "%s dropped %s gold for you" % [who, str(amt_v)]
		return "%s dropped gold for you" % who
	if type_name == "gas_result":
		var g := str(data.get("gas_name", "gas")).strip_edges()
		return "%s released %s" % [who, g]
	if type_name == "curse_result":
		var slot := str(row.get("slot", "")).strip_edges().to_lower()
		var item := str(data.get("item_name", "")).strip_edges()
		if slot != "":
			if item != "":
				return "%s cursed your %s (%s)" % [who, slot, item]
			return "%s cursed your %s" % [who, slot]
		if item != "":
			return "%s cursed your gear (%s)" % [who, item]
		return "%s applied a curse" % who
	if type_name == "scroll_result":
		var s := str(data.get("scroll_name", "a scroll")).strip_edges()
		return "%s gave you %s" % [who, _with_article(s)]
	if type_name == "wand_result":
		var eff := str(data.get("effect_name", "an effect")).strip_edges()
		var rare := str(data.get("rarity", "")).strip_edges()
		if rare != "":
			return "%s triggered a cursed wand — %s (%s)" % [who, eff, rare]
		return "%s triggered a cursed wand — %s" % [who, eff]
	if type_name == "buff_result":
		var b := str(data.get("buff_name", "a buff")).strip_edges()
		return "%s gave you %s" % [who, _with_article(b)]
	if type_name == "debuff_result":
		var d := str(data.get("debuff_name", "a debuff")).strip_edges()
		return "%s hit you with %s" % [who, _with_article(d)]
	if type_name == "trap_result":
		var t := str(data.get("trap_name", "a trap")).strip_edges()
		return "%s placed %s" % [who, _with_article(t)]
	if type_name == "bomb_result":
		var b2 := str(data.get("bomb_name", "a bomb")).strip_edges()
		return "%s dropped %s" % [who, _with_article(b2)]
	if type_name == "transmute_result":
		var newn := str(data.get("item_name", "")).strip_edges()
		var oldn := str(
			data.get("original_item_name", data.get("original_name", data.get("from_item", "")))
		).strip_edges()
		if oldn != "" and newn != "":
			return "%s transmuted your %s into %s" % [who, oldn, newn]
		if newn != "":
			return "%s transmuted an item into %s" % [who, newn]
		return "%s transmuted an item" % who
	if type_name == "summon_bee_result":
		var ally := str(data.get("ally_name", "a bee")).strip_edges()
		return "%s summoned %s" % [who, _with_article(ally)]
	if type_name == "ward_result":
		var w := str(data.get("ward_name", "")).strip_edges()
		if w != "" and w.to_lower() != "ward":
			return "%s placed %s" % [who, _with_article(w)]
		return "%s placed a ward" % who
	if type_name == "heal_result":
		var h := str(data.get("buff_name", "")).strip_edges()
		if h != "":
			return "%s healed you (%s)" % [who, h]
		return "%s healed you" % who
	if type_name == "cleanse_result":
		var c := str(data.get("buff_name", "")).strip_edges()
		if c != "":
			return "%s cleansed you (%s)" % [who, c]
		return "%s cleansed you" % who
	if type_name == "dew_result":
		var d2 := str(data.get("item_name", "dew")).strip_edges()
		return "%s gave you %s" % [who, _with_article(d2)]
	if type_name == "corrupt_ally_result":
		var mob := str(data.get("mob_name", "an enemy")).strip_edges()
		return "%s corrupted an ally into %s" % [who, mob]
	if type_name == "hex_result":
		var hx := str(data.get("debuff_name", "hex")).strip_edges()
		return "%s hexed you with %s" % [who, hx]
	if type_name == "degrade_result":
		var dg := str(data.get("debuff_name", "misfortune")).strip_edges()
		return "%s degraded your gear (%s)" % [who, dg]
	if type_name == "sabotage_result":
		var sb := str(data.get("buff_name", "sabotage")).strip_edges()
		return "%s sabotaged you (%s)" % [who, sb]
	if type_name == "ring_of_wealth_result":
		var det := str(data.get("detail", "loot")).strip_edges()
		return "%s triggered Ring of Wealth — %s" % [who, det]
	return "%s — %s" % [who, _pretty_result_type(type_name)]


func _spawn_monster_label(data: Dictionary, row: Dictionary) -> String:
	for k in ["monster", "display", "entity", "spawn_name", "name", "mob"]:
		if data.has(k):
			var s := str(data[k]).strip_edges()
			if s != "":
				return s
	var mh := str(row.get("monster_hint", "")).strip_edges()
	if mh != "":
		return mh
	return _monster_from_headline_hint(str(row.get("headline_hint", "")))


func _mob_idle_frames_for_result(type_name: String, data: Dictionary, row: Dictionary) -> Array[Texture2D]:
	var label: String = ""
	if type_name == "spawn_result":
		label = _spawn_monster_label(data, row)
	elif type_name == "champion_result":
		label = str(data.get("monster", row.get("monster_hint", ""))).strip_edges()
		if label.is_empty():
			label = _monster_from_headline_hint(str(row.get("headline_hint", "")))
	return _MobArt.idle_frames_for_monster_label(label)


func _clear_mob_idle_anim() -> void:
	_mob_idle_frames.clear()
	_mob_anim_idx = 0
	_mob_anim_accum = 0.0


func _apply_mob_frames_from_item(item: Dictionary) -> void:
	_clear_mob_idle_anim()
	var v: Variant = item.get("mob_idle_frames", null)
	if v is Array:
		for el in v:
			if el is Texture2D:
				_mob_idle_frames.append(el)


## Best-effort pretty text for spawn ids from the game (e.g. sewer_crab → sewer crab).
func _readable_mob_name(s: String) -> String:
	return s.strip_edges().replace("_", " ").to_lower()


func _monster_from_headline_hint(hint: String) -> String:
	var h := hint.strip_edges()
	if h.is_empty():
		return ""
	for prefix in ["spawn:", "champion:"]:
		if h.to_lower().begins_with(prefix):
			return h.substr(prefix.length()).strip_edges()
	return ""


func _with_article(phrase: String) -> String:
	var p := phrase.strip_edges()
	if p.is_empty():
		return "something"
	var lower := p.to_lower()
	var c: String = lower.substr(0, 1)
	var article := "a"
	if c == "a" or c == "e" or c == "i" or c == "o" or c == "u":
		article = "an"
	# Seeds/items often start with "seed of" — use "a" not "an" for "a seed of …"
	if lower.begins_with("seed ") or lower.begins_with("scroll of"):
		article = "a"
	return "%s %s" % [article, p]


func _pretty_result_type(type_name: String) -> String:
	var stem := type_name.trim_suffix("_result")
	return stem.replace("_", " ").capitalize()


func _on_streamerbot_command(data: Dictionary) -> void:
	if not CompanionConfig.show_pending_udp_alerts:
		return
	var cmd := str(data.get("command", "")).to_lower()
	if cmd == "":
		if not data.has("text") or str(data["text"]).strip_edges() == "":
			return
	var headline := _headline_from_streamerbot(data)
	var who_raw := str(data.get("username", data.get("user", "")))
	var who := _spectator_label(who_raw)
	var rid: Variant = data.get("request_id", null)
	var monster_hint := ""
	var scroll_hint := ""
	if cmd == "scroll":
		if data.has("monster") and str(data["monster"]).strip_edges() != "":
			scroll_hint = str(data["monster"]).strip_edges()
		else:
			var args_s = data.get("args", null)
			if args_s is Array and args_s.size() > 0:
				scroll_hint = str(args_s[0]).strip_edges()
	else:
		if data.has("monster") and str(data["monster"]).strip_edges() != "":
			monster_hint = str(data["monster"]).strip_edges()
		else:
			var args0 = data.get("args", null)
			if args0 is Array and args0.size() > 0:
				monster_hint = str(args0[0]).strip_edges()
	var slot_s := str(data.get("slot", "")).strip_edges().to_lower()
	var amt_v: Variant = data.get("amount", null)
	_pending_tracker.append(
		{
			"request_id": rid,
			"username": who_raw,
			"headline_hint": headline,
			"command": cmd,
			"monster_hint": monster_hint,
			"scroll_hint": scroll_hint,
			"slot": slot_s,
			"amount": amt_v,
			"msec": Time.get_ticks_msec(),
		}
	)
	while _pending_tracker.size() > 32:
		_pending_tracker.pop_front()
	var sub := "Waiting for game…"
	if who != "Someone":
		sub = "%s — waiting for game…" % who
	var icon_rune: Texture2D = null
	var icon_item: Texture2D = null
	var mob_pending: Array[Texture2D] = []
	if cmd == "scroll":
		var pair3: Dictionary = _ScrollArt.rune_and_item_for_scroll_hint(
			scroll_hint, GameWebSocketClient.last_game_snapshot
		)
		icon_rune = pair3.get("rune", null) as Texture2D
		icon_item = pair3.get("item", null) as Texture2D
	elif cmd == "spawn" or cmd == "champion":
		mob_pending = _MobArt.idle_frames_for_monster_label(monster_hint)
		if mob_pending.size() > 0:
			icon_item = mob_pending[0]
	_enqueue(
		{
			"kind": "pending",
			"headline": headline,
			"subtitle": sub,
			"command": cmd,
			"monster_hint": monster_hint,
			"command_icon_rune": icon_rune,
			"command_icon_item": icon_item,
			"mob_idle_frames": mob_pending,
		}
	)


func _headline_from_streamerbot(data: Dictionary) -> String:
	var cmd := str(data.get("command", "")).to_lower()
	match cmd:
		"spawn", "champion":
			if data.has("monster") and str(data["monster"]).strip_edges() != "":
				return "%s: %s" % [cmd, str(data["monster"])]
			var args = data.get("args", null)
			if args is Array and args.size() > 0:
				return "%s: %s" % [cmd, str(args[0])]
		"gold":
			var amt: Variant = data.get("amount", 5)
			return "Gold: %s" % str(amt)
		"curse":
			var slot: Variant = data.get("slot", "?")
			return "Curse: %s" % str(slot)
		"wand":
			var tier: Variant = data.get("tier", -1)
			if str(tier) != "-1" and tier != null:
				return "Wand (tier %s)" % str(tier)
			return "Wand"
		"ping":
			return "Ping"
		"gas":
			return "Gas"
		"scroll":
			if data.has("monster") and str(data["monster"]).strip_edges() != "":
				return "Scroll: %s" % str(data["monster"])
			var args_sc = data.get("args", null)
			if args_sc is Array and args_sc.size() > 0:
				return "Scroll: %s" % str(args_sc[0])
			return "Scroll"
		"buff":
			return "Buff"
		"debuff":
			return "Debuff"
		"trap":
			return "Trap"
		"bomb":
			return "Bomb"
		"transmute":
			return "Transmute"
		"summon_bee":
			return "Summon bee"
		"ward":
			return "Ward"
		"heal":
			return "Heal"
		"cleanse":
			return "Cleanse"
		"dew":
			return "Dew"
		"corrupt_ally":
			return "Corrupt ally"
		"hex":
			return "Hex"
		"degrade":
			return "Degrade"
		"sabotage":
			return "Sabotage"
		"ring_of_wealth":
			return "Ring of wealth"
		_:
			if cmd != "":
				return cmd.replace("_", " ").capitalize()
	if data.has("text") and str(data["text"]).strip_edges() != "":
		return str(data["text"])
	return "Command"


func _pop_pending_row_for_request(request_id: Variant) -> Dictionary:
	if request_id == null or str(request_id).is_empty():
		return {}
	for i in range(_pending_tracker.size() - 1, -1, -1):
		var row: Dictionary = _pending_tracker[i]
		if _ids_match(row.get("request_id", null), request_id):
			_pending_tracker.remove_at(i)
			return row
	return {}


func _ids_match(a: Variant, b: Variant) -> bool:
	return str(a) == str(b)


func _toast_timing_for_item(item: Dictionary) -> Dictionary:
	var fade_in: float = maxf(0.05, CompanionConfig.alert_fade_in_sec)
	var hold: float = maxf(0.0, CompanionConfig.alert_hold_sec)
	var fade_out: float = maxf(0.05, CompanionConfig.alert_fade_out_sec)
	var free_promo := _item_matches_free_promo(item)
	if free_promo:
		fade_in = maxf(0.05, CompanionConfig.alert_fade_in_sec_when_free)
		hold = maxf(0.0, CompanionConfig.alert_hold_sec_when_free)
		fade_out = maxf(0.05, CompanionConfig.alert_fade_out_sec_when_free)
	return {"fade_in": fade_in, "hold": hold, "fade_out": fade_out, "free_promo": free_promo}


func _item_matches_free_promo(item: Dictionary) -> bool:
	var cmd := str(item.get("command", "")).strip_edges().to_lower()
	var monster := str(item.get("monster_hint", "")).strip_edges()
	if cmd.is_empty():
		return FreePromosState.has_any_active()
	return FreePromosState.is_command_free(cmd, monster)


func _enqueue(item: Dictionary) -> void:
	var cap: int = maxi(1, CompanionConfig.alert_queue_max)
	while _queue.size() >= cap:
		_queue.pop_front()
	_queue.append(item)
	if not _busy and not _preview_pinned:
		_play_next()
	else:
		busy_changed.emit(true)


func show_preview(sample: Dictionary, pinned: bool) -> void:
	var item := sample.duplicate(true)
	if not item.has("headline"):
		item["headline"] = "spawn: rat"
	if not item.has("subtitle"):
		item["subtitle"] = "PreviewUser — layout preview"
	if not item.has("kind"):
		item["kind"] = "pending"
	if not item.has("mob_idle_frames"):
		var monster := str(item.get("monster_hint", "rat")).strip_edges()
		item["mob_idle_frames"] = _MobArt.idle_frames_for_monster_label(monster)
		var frames: Array = item["mob_idle_frames"]
		if not frames.is_empty():
			item["command_icon_item"] = frames[0]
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
	_set_busy(true)
	_render_item(_preview_sample)


func clear_preview() -> void:
	_cancel_playback()
	_preview_pinned = false
	_preview_sample.clear()
	_set_busy(false)
	_hide_panel()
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
	_apply_alert_chrome()
	_apply_alert_padding()
	_apply_alert_layout()
	_apply_text_alignment()
	_apply_alert_font_sizes()
	_apply_mob_frames_from_item(item)
	_title.text = str(item.get("headline", ""))
	_subtitle.text = str(item.get("subtitle", ""))
	_title.visible = not _title.text.strip_edges().is_empty()
	_subtitle.visible = not _subtitle.text.strip_edges().is_empty()
	var tex_r: Texture2D = item.get("command_icon_rune", null) as Texture2D
	var tex_i: Texture2D = item.get("command_icon_item", null) as Texture2D
	if tex_r == null and tex_i == null:
		var legacy: Texture2D = item.get("command_icon", null) as Texture2D
		if legacy != null:
			tex_i = legacy
	_icon_rune.texture = tex_r
	_icon_rune.visible = tex_r != null
	_icon_item.texture = tex_i
	_icon_item.visible = tex_i != null
	if not _mob_idle_frames.is_empty():
		_active_command_icon_layout = "mob"
	elif tex_r != null or tex_i != null:
		_active_command_icon_layout = "scroll"
	else:
		_active_command_icon_layout = "none"
	if _active_command_icon_layout != "none":
		_apply_command_icon_sizes()
	_icons_row.visible = _active_command_icon_layout != "none"
	_fit_toast_to_content()
	call_deferred("_fit_toast_to_content")
	_panel.pivot_offset = _panel.size * 0.5
	_row.pivot_offset = _row.size * 0.5
	_row.scale = Vector2.ONE
	_row.modulate.a = 1.0


func _play_next() -> void:
	if _preview_pinned:
		return
	if _queue.is_empty():
		_set_busy(false)
		_hide_panel()
		return
	_set_busy(true)
	var generation := _playback_generation
	var item: Dictionary = _queue.pop_front()
	_render_item(item)
	_row.modulate.a = 0.0
	await get_tree().process_frame
	if generation != _playback_generation:
		return
	_fit_toast_to_content()
	_panel.pivot_offset = _panel.size * 0.5
	_row.pivot_offset = _row.size * 0.5
	var kind := str(item.get("kind", ""))
	_burst_fx(kind)
	var timing := _toast_timing_for_item(item)
	var fade_in: float = timing["fade_in"]
	var hold: float = timing["hold"]
	var fade_out: float = timing["fade_out"]
	if kind == "confirm" and not bool(timing.get("free_promo", false)):
		hold += 0.75
	elif kind == "error":
		hold = maxf(0.0, hold * 0.65)
	_active_tween = create_tween().set_parallel(true)
	_active_tween.set_trans(Tween.TRANS_BACK).set_ease(Tween.EASE_OUT)
	_active_tween.tween_property(_row, "modulate:a", 1.0, fade_in).from(0.0)
	_active_tween.tween_property(_row, "scale", Vector2.ONE, fade_in).from(Vector2(0.92, 0.92))
	await _active_tween.finished
	if generation != _playback_generation:
		return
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


func _hide_panel() -> void:
	_row.modulate.a = 0.0
	_row.scale = Vector2.ONE
	_clear_mob_idle_anim()
	_active_command_icon_layout = "none"
	if _icon_margin:
		_icon_margin.visible = true
	_icon_rune.texture = null
	_icon_rune.visible = false
	_icon_item.texture = null
	_icon_item.visible = false
	_icons_row.visible = false
	_title.text = ""
	_subtitle.text = ""


func _burst_fx(_kind: String) -> void:
	# Particle burst on command toasts is disabled.
	return


func _on_typed_message_received(type_name: String, data: Dictionary) -> void:
	if type_name == "playalong_wipe":
		CompanionAudio.play_shatter(true)
		var victims := int(data.get("victims", 0))
		var depth := int(data.get("depth", 1))
		var names := str(data.get("victim_names", "")).strip_edges()
		var sub := ("Depth %d • Victims: %s" % [depth, names]) if not names.is_empty() else ("Dalton fell on Depth %d!" % depth)
		_enqueue({
			"kind": "error",
			"headline": "☠ SOUL PACT BROKEN — %d PLAYERS KILLED ☠" % victims,
			"subtitle": sub,
			"command": "",
			"monster_hint": "",
			"command_icon_rune": null,
			"command_icon_item": null,
			"mob_idle_frames": [],
		})
	elif type_name == "playalong_victory":
		CompanionAudio.play_shatter(true)
		var username := str(data.get("username", "A chatter")).strip_edges()
		if username.is_empty():
			username = "A chatter"
		_enqueue({
			"kind": "confirm",
			"headline": "🏆 %s WON PLAY ALONG! 🏆" % username,
			"subtitle": "Secured the Amulet of Yendor before Dalton died!",
			"command": "",
			"monster_hint": "",
			"command_icon_rune": null,
			"command_icon_item": null,
			"mob_idle_frames": [],
		})
	elif type_name == "playalong_ankh":
		var active := int(data.get("active_players", 0))
		_enqueue({
			"kind": "confirm",
			"headline": "✨ DALTON'S ANKH POPPED! ✨",
			"subtitle": "%d Play Along racers spared!" % active,
			"command": "",
			"monster_hint": "",
			"command_icon_rune": null,
			"command_icon_item": null,
			"mob_idle_frames": [],
		})
