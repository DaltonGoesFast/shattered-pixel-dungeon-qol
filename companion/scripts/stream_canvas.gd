extends Control
## Shared stream overlay canvas (instanced under the 1080p and portrait atlas panes).

@export var layout_profile: StringName = &"ui"

## Saturated pink for chroma key (live / non-pause layout only); toggle with F9 on main.
const _LIVE_FILL_CHROMA_DEBUG := Color(1.0, 8.0 / 255.0, 147.0 / 255.0, 1.0)

@onready var _chroma_hole_fill: ColorRect = $ChromaHoleFill
@onready var _live_background: Control = $LiveBackground
@onready var _chroma_overlay: ColorRect = $LiveBackground/ChromaOverlay
@onready var _title_backdrop: Control = $TitleBackdrop
@onready var _chrome_layer: CanvasLayer = $CanvasLayerChromeBoxes
@onready var _id_layer: CanvasLayer = $CanvasLayerID
@onready var _summon_march_layer: CanvasLayer = $CanvasLayerSummonMarch
@onready var _bestiary_layer: CanvasLayer = $CanvasLayerBestiary
@onready var _spend_layer: CanvasLayer = $CanvasLayerSpendIndicator
@onready var _free_layer: CanvasLayer = $CanvasLayerFreePromos
@onready var _double_points_layer: CanvasLayer = $CanvasLayerDoublePoints
@onready var _nine_challenge_deaths_layer: CanvasLayer = $CanvasLayerNineChallengeDeaths
@onready var _viewer_counts_layer: CanvasLayer = $CanvasLayerViewerCounts
@onready var _starting_soon_layer: CanvasLayer = $CanvasLayerStartingSoon
@onready var _paid_layer: CanvasLayer = $CanvasLayerPaidNotices
@onready var _first_words_layer: CanvasLayer = $CanvasLayerFirstWords
@onready var _alerts_layer: CanvasLayer = $CanvasLayerAlerts
@onready var _tip_toasts_layer: CanvasLayer = $CanvasLayerTipToasts
@onready var _talents_layer: CanvasLayer = $CanvasLayerTalents
@onready var _earnings_layer: CanvasLayer = $CanvasLayerEarnings
@onready var _id_overlay: Control = $CanvasLayerID/IdentificationOverlay

var _debug_chroma_layout: bool = false
var _scene_kind: StringName = CompanionConfig.SCENE_UNKNOWN
var _obs_scene_known: bool = false


func get_layout_profile() -> StringName:
	return layout_profile


func is_vertical_profile() -> bool:
	return layout_profile == CompanionConfig.LAYOUT_VERTICAL


func _ready() -> void:
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	CompanionConfig.settings_loaded.connect(_on_settings_changed)
	CompanionConfig.settings_saved.connect(_on_settings_changed)
	CompanionConfig.preview_visibility_changed.connect(_on_settings_changed)
	if HubClient != null:
		HubClient.obs_scene_changed.connect(_on_hub_obs_scene_changed)
		HubClient.disconnected_from_hub.connect(_on_obs_disconnected)
		_obs_scene_known = HubClient.obs_scene_known
		_scene_kind = HubClient.obs_scene_kind
	call_deferred("_apply_obs_visibility")
	call_deferred("_apply_layer_z")


func _on_settings_changed() -> void:
	_apply_obs_visibility()
	_apply_layer_z()
	_sync_horizontal_chroma_fill()


func _apply_layer_z() -> void:
	if _title_backdrop:
		_title_backdrop.z_index = CompanionConfig.get_element_layer_z(self, "title")
	if _live_background:
		_live_background.z_index = CompanionConfig.get_element_layer_z(self, "live_water")
	var layer_map := {
		"chrome_boxes": _chrome_layer,
		"id_overlay": _id_layer,
		"talents": _talents_layer,
		"summon_march": _summon_march_layer,
		"free_promos": _free_layer,
		"double_points": _double_points_layer,
		"nine_challenge_deaths": _nine_challenge_deaths_layer,
		"viewer_counts": _viewer_counts_layer,
		"bestiary": _bestiary_layer,
		"earnings": _earnings_layer,
		"starting_soon": _starting_soon_layer,
		"spend_indicator": _spend_layer,
		"tip_toasts": _tip_toasts_layer,
		"alerts": _alerts_layer,
		"paid_notices": _paid_layer,
		"first_words": _first_words_layer,
	}
	for key in layer_map.keys():
		var cl: CanvasLayer = layer_map[key] as CanvasLayer
		if cl:
			cl.layer = CompanionConfig.get_element_layer_z(self, key)


func _sync_horizontal_chroma_fill() -> void:
	if _chroma_hole_fill == null:
		return
	var on := CompanionConfig.horizontal_chroma_fill_enabled and not is_vertical_profile()
	_chroma_hole_fill.visible = on
	if on:
		_chroma_hole_fill.color = _LIVE_FILL_CHROMA_DEBUG


func set_debug_chroma(on: bool) -> void:
	_debug_chroma_layout = on
	_sync_live_chroma_overlay()


func toggle_debug_chroma() -> void:
	_debug_chroma_layout = not _debug_chroma_layout
	_sync_live_chroma_overlay()


func _sync_live_chroma_overlay() -> void:
	if _chroma_overlay == null or _live_background == null:
		return
	if _debug_chroma_layout and _live_background.visible:
		_chroma_overlay.visible = true
		var sm := _chroma_overlay.material as ShaderMaterial
		if sm:
			sm.set_shader_parameter("chroma_color", _LIVE_FILL_CHROMA_DEBUG)
		else:
			_chroma_overlay.color = _LIVE_FILL_CHROMA_DEBUG
	else:
		_chroma_overlay.visible = false


func _on_hub_obs_scene_changed(_scene_name: String, kind: StringName, obs_connected: bool) -> void:
	if obs_connected and kind != CompanionConfig.SCENE_UNKNOWN:
		_obs_scene_known = true
		_scene_kind = kind
	else:
		_obs_scene_known = false
		_scene_kind = CompanionConfig.SCENE_UNKNOWN
	_apply_obs_visibility()


func _on_obs_disconnected() -> void:
	_obs_scene_known = false
	_scene_kind = CompanionConfig.SCENE_UNKNOWN
	_apply_obs_visibility()


func _apply_obs_visibility() -> void:
	var kind := _scene_kind if _obs_scene_known else CompanionConfig.SCENE_UNKNOWN
	# Disconnected: treat like pause for title/live water defaults (historical).
	if not _obs_scene_known:
		kind = CompanionConfig.SCENE_PAUSE

	var show_title := CompanionConfig.element_visible_on_scene(self, "title", kind)
	var show_live := CompanionConfig.element_visible_on_scene(self, "live_water", kind)
	var show_id := CompanionConfig.element_visible_on_scene(self, "id_overlay", kind)
	var show_bestiary := CompanionConfig.element_visible_on_scene(self, "bestiary", kind)
	var show_march := CompanionConfig.element_visible_on_scene(self, "summon_march", kind)
	var show_chrome := CompanionConfig.element_visible_on_scene(self, "chrome_boxes", kind)
	var show_alerts := CompanionConfig.element_visible_on_scene(self, "alerts", kind)
	var show_tips := CompanionConfig.element_visible_on_scene(self, "tip_toasts", kind)
	var show_paid := CompanionConfig.element_visible_on_scene(self, "paid_notices", kind)
	var show_first_words := CompanionConfig.element_visible_on_scene(self, "first_words", kind)
	var show_spend := CompanionConfig.element_visible_on_scene(self, "spend_indicator", kind)
	var show_free := CompanionConfig.element_visible_on_scene(self, "free_promos", kind)
	var show_double := CompanionConfig.element_visible_on_scene(self, "double_points", kind)
	var show_nine_deaths := CompanionConfig.element_visible_on_scene(
		self, "nine_challenge_deaths", kind
	)
	var show_viewer_counts := CompanionConfig.element_visible_on_scene(
		self, "viewer_counts", kind
	)
	var show_starting_soon := CompanionConfig.element_visible_on_scene(
		self, "starting_soon", kind
	)
	var show_talents := CompanionConfig.element_visible_on_scene(
		self, "talents", kind
	)
	var show_earnings := CompanionConfig.element_visible_on_scene(
		self, "earnings", kind
	)

	if not _obs_scene_known:
		# Match prior disconnect: title on (if enabled), live water off, overlays follow gates with unknown→any.
		show_live = false
		show_id = CompanionConfig.element_enabled(self, "id_overlay")
		show_bestiary = CompanionConfig.element_enabled(self, "bestiary")
		show_march = CompanionConfig.element_enabled(self, "summon_march")
		show_chrome = CompanionConfig.element_enabled(self, "chrome_boxes")
		show_alerts = CompanionConfig.element_enabled(self, "alerts")
		show_tips = CompanionConfig.element_enabled(self, "tip_toasts")
		show_paid = CompanionConfig.element_enabled(self, "paid_notices")
		show_first_words = CompanionConfig.element_enabled(self, "first_words")
		show_spend = CompanionConfig.element_enabled(self, "spend_indicator")
		show_free = CompanionConfig.element_enabled(self, "free_promos")
		show_double = CompanionConfig.element_enabled(self, "double_points")
		show_nine_deaths = CompanionConfig.element_enabled(self, "nine_challenge_deaths")
		show_viewer_counts = CompanionConfig.element_enabled(self, "viewer_counts")
		show_starting_soon = CompanionConfig.element_enabled(self, "starting_soon")
		show_talents = CompanionConfig.element_enabled(self, "talents")
		show_earnings = CompanionConfig.element_enabled(self, "earnings")
		show_title = CompanionConfig.element_enabled(self, "title")

	_title_backdrop.visible = show_title
	_live_background.visible = show_live
	_id_layer.visible = show_id
	_bestiary_layer.visible = show_bestiary
	_summon_march_layer.visible = show_march
	_chrome_layer.visible = show_chrome
	_alerts_layer.visible = show_alerts
	_tip_toasts_layer.visible = show_tips
	_paid_layer.visible = show_paid
	_first_words_layer.visible = show_first_words
	_spend_layer.visible = show_spend
	_free_layer.visible = show_free
	_double_points_layer.visible = show_double
	_nine_challenge_deaths_layer.visible = show_nine_deaths
	_viewer_counts_layer.visible = show_viewer_counts
	_starting_soon_layer.visible = show_starting_soon
	if _talents_layer:
		_talents_layer.visible = show_talents
	if _earnings_layer:
		_earnings_layer.visible = show_earnings
	_sync_live_chroma_overlay()
	_sync_horizontal_chroma_fill()
	if show_id and _id_overlay and _id_overlay.has_method("sync_visibility_after_obs"):
		_id_overlay.sync_visibility_after_obs()
