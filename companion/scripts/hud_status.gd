extends PanelContainer

@onready var _ws: Label = $MarginContainer/VBox/WSRow/Value
@onready var _obs: Label = $MarginContainer/VBox/OBSRow/Value
@onready var _bridges: Label = $MarginContainer/VBox/UDPRow/Value
@onready var _snap: Label = $MarginContainer/VBox/SnapshotRow/Value
@onready var _summon: Label = $MarginContainer/VBox/SummonMarchRow/Value
@onready var _settings_btn: Button = $MarginContainer/VBox/HintRow/SettingsBtn
@onready var _settings_v2_btn: Button = $MarginContainer/VBox/HintRow/SettingsV2Btn

var _last_snap_keys: int = 0


func _ready() -> void:
	visible = CompanionConfig.hud_status_panel_visible
	HubClient.connected_to_hub.connect(_refresh_all)
	HubClient.disconnected_from_hub.connect(_refresh_all)
	HubClient.connection_status_changed.connect(_on_connections_changed)
	HubClient.obs_scene_changed.connect(_on_obs_scene_changed)
	HubClient.game_snapshot_received.connect(_on_snap)
	HubClient.summon_march_received.connect(_on_summon_received)
	HubClient.bestiary_updated.connect(_on_bestiary_updated)
	CompanionConfig.settings_saved.connect(_on_settings_saved)
	CompanionConfig.settings_loaded.connect(_on_settings_loaded)
	_settings_btn.pressed.connect(_on_settings_btn_pressed)
	if _settings_v2_btn:
		_settings_v2_btn.pressed.connect(_on_settings_v2_btn_pressed)
	_refresh_all()


func _refresh_all() -> void:
	_refresh_hub()
	_refresh_obs()
	_refresh_bridges()
	_refresh_summon()
	if not HubClient.last_game_snapshot.is_empty():
		_on_snap(HubClient.last_game_snapshot)


func _on_connections_changed(_conns: Dictionary) -> void:
	_refresh_obs()
	_refresh_bridges()


func _on_obs_scene_changed(_scene_name: String, _kind: StringName, _obs_connected: bool) -> void:
	_refresh_obs()


func _refresh_hub() -> void:
	if HubClient.is_connected_to_hub:
		_ws.text = "Connected (%s)" % HubClient.connected_url
	else:
		_ws.text = "Reconnecting (%s)..." % CompanionConfig.hub_ws_url


func _refresh_obs() -> void:
	if _obs == null:
		return
	if not CompanionConfig.obs_scene_sync_enabled:
		_obs.text = "scene sync disabled"
		return
	if not HubClient.is_connected_to_hub:
		_obs.text = "waiting for Hub"
		return
	if HubClient.is_obs_connected():
		var scene := HubClient.obs_scene_name.strip_edges()
		_obs.text = scene if not scene.is_empty() else "connected"
	else:
		_obs.text = "disconnected"


func _refresh_bridges() -> void:
	if _bridges == null:
		return
	if not HubClient.is_connected_to_hub:
		_bridges.text = "Hub offline"
		return
	var parts: PackedStringArray = [
		"Game:%s" % ("OK" if HubClient.is_game_connected() else "off"),
		"SB:%s" % ("OK" if HubClient.is_streamerbot_connected() else "off"),
		"KOI:%s" % ("OK" if HubClient.is_casterlabs_connected() else "off"),
	]
	_bridges.text = " · ".join(parts)


func _refresh_summon() -> void:
	if not CompanionConfig.summon_march_enabled and not CompanionConfig.bestiary_hud_enabled:
		_summon.text = "disabled"
		return
	var state_str := "Hub OK" if HubClient.is_connected_to_hub else "Hub off"
	var parts: PackedStringArray = []
	if CompanionConfig.summon_march_enabled:
		parts.append("march:%s" % state_str)
	if CompanionConfig.bestiary_hud_enabled:
		var lv := int(HubClient.last_bestiary_payload.get("level", 0))
		if lv > 0:
			parts.append("bestiary:Lv%d" % lv)
		else:
			parts.append("bestiary:%s" % state_str)
	_summon.text = " / ".join(parts)


func _on_bestiary_updated(_payload: Dictionary) -> void:
	_refresh_summon()


func _on_summon_received(event: Dictionary) -> void:
	_summon.text = "Last: %s (%s)" % [event.get("monster", "?"), event.get("username", "?")]


func _on_settings_saved() -> void:
	visible = CompanionConfig.hud_status_panel_visible
	_refresh_all()


func _on_settings_loaded() -> void:
	visible = CompanionConfig.hud_status_panel_visible
	_refresh_all()


func _on_settings_btn_pressed() -> void:
	var w: Window = get_node_or_null("../../SettingsWindow") as Window
	if w:
		w.visible = not w.visible


func _on_settings_v2_btn_pressed() -> void:
	var w: Window = get_node_or_null("../../SettingsWindowV2") as Window
	if w:
		w.visible = not w.visible


func _on_snap(data: Dictionary) -> void:
	_last_snap_keys = data.size()
	_snap.text = "Snapshot keys: %d" % _last_snap_keys
