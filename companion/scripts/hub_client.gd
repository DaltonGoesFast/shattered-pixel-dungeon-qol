extends Node
## Single WebSocket client for SPD Stream Ecosystem 2.0 (ws://127.0.0.1:5000/ws/companion).
## Replaces all 9 legacy v1 bridges/pollers (Game WS, OBS WS, Streamer.bot UDP, file bridges, HTTP pollers).

const PROTOCOL_VERSION := 2
const PING_INTERVAL_SEC := 15.0

signal connected_to_hub
signal disconnected_from_hub
signal state_synced(payload: Dictionary)
signal connection_status_changed(connections: Dictionary)
signal game_snapshot_received(snapshot: Dictionary)
signal command_pending_received(payload: Dictionary)
signal command_result_received(payload: Dictionary)
signal play_sfx_requested(sound_id: String, volume_scale: float, force: bool)
signal paid_notice_received(payload: Dictionary)
signal welcome_toast_received(payload: Dictionary)
signal tip_toast_received(payload: Dictionary)
signal bestiary_updated(payload: Dictionary)
signal bestiary_level_up(payload: Dictionary)
signal bestiary_shatter_event(payload: Dictionary)
signal summon_march_received(payload: Dictionary)
signal earnings_updated(payload: Dictionary)
signal viewer_counts_updated(payload: Dictionary)
signal obs_scene_changed(scene_name: String, scene_kind: StringName, obs_connected: bool)
signal settings_synced(
	profile_name: String,
	profiles: PackedStringArray,
	revision: int,
	source: String
)
signal promo_state_updated(payload: Dictionary)
signal spend_state_changed(enabled: bool)
signal counters_updated(payload: Dictionary)
signal playalong_event_received(event_type: String, payload: Dictionary)
signal hub_error_received(code: String, message: String, ref_type: String)

var is_connected_to_hub: bool = false
var connected_url: String = ""
var connections: Dictionary = {
	"game_connected": false,
	"obs_connected": false,
	"streamerbot_connected": false,
	"casterlabs_connected": false,
}
var obs_scene_name: String = ""
var obs_scene_kind: StringName = CompanionConfig.SCENE_UNKNOWN
var obs_scene_known: bool = false
var last_game_snapshot: Dictionary = {}
var last_bestiary_payload: Dictionary = {}
var last_counters: Dictionary = {
	"total_fard": 0,
	"nine_challenge_deaths": 1314,
	"streamer_chat_score": {"streamer": 0, "chat": 0},
}
var last_hero_name: Dictionary = {
	"current": "",
	"poll_active": false,
}
var spend_enabled: bool = true
var active_profile: String = "default"
var profiles: PackedStringArray = PackedStringArray(["default"])
var settings_revision: int = 0
var last_error_message: String = ""
var last_pong_unix: int = 0

var _peer: WebSocketPeer
var _was_open: bool = false
var _reconnect_acc: float = 0.0
var _ping_acc: float = 0.0
var _target_url: String = ""
var _suppress_auto_push: bool = false


func _ready() -> void:
	_peer = WebSocketPeer.new()
	_peer.inbound_buffer_size = 1048576
	_peer.outbound_buffer_size = 524288
	CompanionConfig.settings_saved.connect(_on_local_settings_saved)
	CompanionConfig.settings_loaded.connect(_on_local_settings_loaded)
	_target_url = _resolve_hub_url()
	set_physics_process(true)
	call_deferred("_try_connect")


func is_game_connected() -> bool:
	return bool(connections.get("game_connected", false))


func is_obs_connected() -> bool:
	return bool(connections.get("obs_connected", false))


func is_streamerbot_connected() -> bool:
	return bool(connections.get("streamerbot_connected", false))


func is_casterlabs_connected() -> bool:
	return bool(connections.get("casterlabs_connected", false))


func set_suppress_auto_push(suppress: bool) -> void:
	_suppress_auto_push = suppress


func _resolve_hub_url() -> String:
	var url := CompanionConfig.hub_ws_url.strip_edges()
	if url.is_empty():
		url = CompanionConfig.DEFAULT_HUB_WS_URL
	return url


func _on_local_settings_loaded() -> void:
	var next_url := _resolve_hub_url()
	if next_url != _target_url:
		_target_url = next_url
		reconnect_now()
	_reclassify_obs_scene()


func _on_local_settings_saved() -> void:
	var next_url := _resolve_hub_url()
	if next_url != _target_url:
		_target_url = next_url
		reconnect_now()
		return
	_reclassify_obs_scene()
	if CompanionConfig.is_remote_apply_in_progress():
		return
	if _suppress_auto_push:
		return
	if is_connected_to_hub:
		send_settings_update()


func reconnect_now() -> void:
	_target_url = _resolve_hub_url()
	_reconnect_acc = 0.0
	_ping_acc = 0.0
	var was := is_connected_to_hub
	_was_open = false
	is_connected_to_hub = false
	_replace_peer()
	if was:
		_on_disconnected_cleanup()
	call_deferred("_try_connect")


func _replace_peer() -> void:
	if _peer != null:
		_peer.close()
	_peer = WebSocketPeer.new()
	_peer.inbound_buffer_size = 1048576
	_peer.outbound_buffer_size = 524288


func _log_ts() -> String:
	return Time.get_datetime_string_from_system(false, true)


func _try_connect() -> void:
	if _peer == null:
		_replace_peer()
	else:
		_peer.poll()
		var st := _peer.get_ready_state()
		if st == WebSocketPeer.STATE_OPEN or st == WebSocketPeer.STATE_CONNECTING:
			return
		if st == WebSocketPeer.STATE_CLOSING:
			return
		_replace_peer()
	_target_url = _resolve_hub_url()
	var err := _peer.connect_to_url(_target_url)
	if err != OK:
		last_error_message = "Connect failed (%s)" % error_string(err)
		push_warning("[%s] [HubClient] connect_to_url failed err=%d url=%s" % [_log_ts(), err, _target_url])


func _physics_process(delta: float) -> void:
	if _peer == null:
		_replace_peer()
	_peer.poll()
	var st := _peer.get_ready_state()

	if st == WebSocketPeer.STATE_OPEN:
		if not _was_open:
			_was_open = true
			is_connected_to_hub = true
			connected_url = _target_url
			_reconnect_acc = 0.0
			_ping_acc = 0.0
			last_error_message = ""
			print("[%s] [HubClient] Connected to %s" % [_log_ts(), connected_url])
			connected_to_hub.emit()
		while _peer.get_available_packet_count() > 0:
			var raw := _peer.get_packet().get_string_from_utf8()
			_handle_raw_frame(raw)
		_ping_acc += delta
		if _ping_acc >= PING_INTERVAL_SEC:
			_ping_acc = 0.0
			_send_ping()
		return

	if _was_open and (st == WebSocketPeer.STATE_CLOSING or st == WebSocketPeer.STATE_CLOSED):
		_was_open = false
		is_connected_to_hub = false
		print("[%s] [HubClient] Disconnected from %s" % [_log_ts(), connected_url])
		_on_disconnected_cleanup()

	if st == WebSocketPeer.STATE_CLOSED:
		_reconnect_acc += delta
		var interval := maxf(0.5, CompanionConfig.hub_reconnect_sec)
		if _reconnect_acc >= interval:
			_reconnect_acc = 0.0
			_try_connect()


func _on_disconnected_cleanup() -> void:
	connections = {
		"game_connected": false,
		"obs_connected": false,
		"streamerbot_connected": false,
		"casterlabs_connected": false,
	}
	obs_scene_known = false
	obs_scene_kind = CompanionConfig.SCENE_UNKNOWN
	EarningsState.set_error("Hub disconnected")
	connection_status_changed.emit(connections.duplicate(true))
	obs_scene_changed.emit(obs_scene_name, obs_scene_kind, false)
	disconnected_from_hub.emit()


func _send_envelope(msg_type: String, payload: Dictionary) -> bool:
	if _peer == null or _peer.get_ready_state() != WebSocketPeer.STATE_OPEN:
		return false
	var envelope := {
		"v": PROTOCOL_VERSION,
		"type": msg_type,
		"ts": int(Time.get_unix_time_from_system()),
		"payload": payload,
	}
	var err := _peer.send_text(JSON.stringify(envelope))
	if err != OK:
		push_warning("[%s] [HubClient] send_text(%s) failed err=%d" % [_log_ts(), msg_type, err])
		return false
	return true


func _send_ping() -> void:
	var now := int(Time.get_unix_time_from_system())
	_send_envelope("ping", {"client_ts": now})


func send_settings_update(profile_name: String = "", settings_override: Dictionary = {}) -> bool:
	var pname := profile_name.strip_edges()
	if pname.is_empty():
		pname = active_profile.strip_edges()
	if pname.is_empty():
		pname = "default"
	var settings_dict: Dictionary = (
		settings_override if not settings_override.is_empty() else CompanionConfig.to_remote_dict()
	)
	return _send_envelope(
		"settings_update",
		{
			"profile_name": pname,
			"base_revision": settings_revision,
			"settings": settings_dict,
		}
	)


func send_profile_select(profile_name: String) -> bool:
	var pname := profile_name.strip_edges()
	if pname.is_empty():
		return false
	return _send_envelope("profile_select", {"profile_name": pname})


func send_profile_save(profile_name: String, settings_override: Dictionary = {}) -> bool:
	var pname := profile_name.strip_edges()
	if pname.is_empty():
		return false
	var settings_dict: Dictionary = (
		settings_override if not settings_override.is_empty() else CompanionConfig.to_remote_dict()
	)
	return _send_envelope(
		"profile_save",
		{
			"profile_name": pname,
			"settings": settings_dict,
		}
	)


func send_profile_delete(profile_name: String) -> bool:
	var pname := profile_name.strip_edges()
	if pname.is_empty():
		return false
	return _send_envelope("profile_delete", {"profile_name": pname})


func send_earnings_set_goal(goal_cents: int) -> bool:
	return _send_envelope(
		"earnings_action",
		{
			"action": "set_goal",
			"goal_cents": maxi(0, goal_cents),
		}
	)


func send_earnings_add_manual(
	username: String,
	platform: String,
	amount_cents: int,
	note: String = "",
) -> bool:
	var plat := platform.strip_edges().to_lower()
	if plat not in ["youtube", "twitch", "tiktok", "manual"]:
		plat = "manual"
	return _send_envelope(
		"earnings_action",
		{
			"action": "add_manual",
			"username": username.strip_edges(),
			"platform": plat,
			"amount_cents": maxi(0, amount_cents),
			"note": note.strip_edges(),
		}
	)


func send_earnings_reset_month() -> bool:
	return _send_envelope("earnings_action", {"action": "reset_month"})


func _handle_raw_frame(text: String) -> void:
	var parsed: Variant = JSON.parse_string(text)
	if typeof(parsed) != TYPE_DICTIONARY:
		push_warning("[%s] [HubClient] Ignoring non-object WS frame" % _log_ts())
		return
	var frame: Dictionary = parsed
	var msg_type := str(frame.get("type", "")).strip_edges()
	if msg_type.is_empty():
		return
	var payload_var: Variant = frame.get("payload", {})
	var payload: Dictionary = payload_var if typeof(payload_var) == TYPE_DICTIONARY else {}

	match msg_type:
		"state_sync":
			_handle_state_sync(payload)
		"connection_status":
			_handle_connection_status(payload)
		"game_snapshot":
			_handle_game_snapshot(payload)
		"command_pending":
			command_pending_received.emit(payload)
		"command_result":
			command_result_received.emit(payload)
		"play_sfx":
			_handle_play_sfx(payload)
		"paid_notice":
			paid_notice_received.emit(payload)
		"welcome_toast":
			welcome_toast_received.emit(payload)
		"tip_toast":
			tip_toast_received.emit(payload)
		"bestiary_update":
			_handle_bestiary_update(payload)
		"summon_march":
			summon_march_received.emit(payload)
		"earnings_update":
			_handle_earnings_update(payload)
		"viewer_counts":
			_handle_viewer_counts(payload)
		"obs_scene_changed":
			_handle_obs_scene_changed(payload)
		"settings_sync":
			_handle_settings_sync(payload)
		"promo_state":
			_handle_promo_state(payload)
		"spend_state":
			_handle_spend_state(payload)
		"counters_update":
			_handle_counters_update(payload)
		"playalong_wipe", "playalong_victory", "playalong_ankh":
			playalong_event_received.emit(msg_type, payload)
		"pong":
			last_pong_unix = int(Time.get_unix_time_from_system())
		"ping":
			_send_envelope("pong", {"client_ts": int(payload.get("client_ts", 0))})
		"error":
			var code := str(payload.get("code", "error"))
			var message := str(payload.get("message", ""))
			var ref_type := str(payload.get("ref_type", ""))
			last_error_message = "%s: %s" % [code, message] if not message.is_empty() else code
			push_warning("[%s] [HubClient] Hub error (%s / %s): %s" % [_log_ts(), code, ref_type, message])
			hub_error_received.emit(code, message, ref_type)
		_:
			pass


func _handle_state_sync(payload: Dictionary) -> void:
	var profile_name := str(payload.get("active_profile", active_profile)).strip_edges()
	if not profile_name.is_empty():
		active_profile = profile_name
	var raw_profiles: Variant = payload.get("profiles", [])
	if typeof(raw_profiles) == TYPE_ARRAY:
		_update_profiles_list(raw_profiles as Array)
	var rev := int(payload.get("settings_revision", settings_revision))
	settings_revision = rev
	var settings_var: Variant = payload.get("settings", {})
	if typeof(settings_var) == TYPE_DICTIONARY:
		_apply_remote_settings(
			active_profile,
			profiles,
			settings_revision,
			"hub",
			settings_var as Dictionary
		)

	var conn_var: Variant = payload.get("connections", {})
	if typeof(conn_var) == TYPE_DICTIONARY:
		_handle_connection_status(conn_var as Dictionary)

	var scene_str := str(payload.get("obs_scene", "")).strip_edges()
	_apply_obs_scene(scene_str, is_obs_connected())

	var snap_var: Variant = payload.get("game_snapshot", {})
	if typeof(snap_var) == TYPE_DICTIONARY and not (snap_var as Dictionary).is_empty():
		_handle_game_snapshot(snap_var as Dictionary)

	var best_var: Variant = payload.get("bestiary", {})
	if typeof(best_var) == TYPE_DICTIONARY and not (best_var as Dictionary).is_empty():
		_handle_bestiary_update(best_var as Dictionary, true)

	var earn_var: Variant = payload.get("earnings", {})
	if typeof(earn_var) == TYPE_DICTIONARY and not (earn_var as Dictionary).is_empty():
		_handle_earnings_update(earn_var as Dictionary)

	var vc_var: Variant = payload.get("viewer_counts", {})
	if typeof(vc_var) == TYPE_DICTIONARY and not (vc_var as Dictionary).is_empty():
		_handle_viewer_counts(vc_var as Dictionary)

	var promos_var: Variant = payload.get("promos", {})
	if typeof(promos_var) == TYPE_DICTIONARY:
		_handle_promo_state(promos_var as Dictionary)

	if payload.has("spend_enabled"):
		_handle_spend_state({"enabled": bool(payload.get("spend_enabled", true))})

	var counters_var: Variant = payload.get("counters", {})
	if typeof(counters_var) == TYPE_DICTIONARY and not (counters_var as Dictionary).is_empty():
		_handle_counters_update(counters_var as Dictionary)

	var hero_var: Variant = payload.get("hero_name", {})
	if typeof(hero_var) == TYPE_DICTIONARY:
		last_hero_name = (hero_var as Dictionary).duplicate(true)

	state_synced.emit(payload)


func _handle_connection_status(payload: Dictionary) -> void:
	var prev_obs := is_obs_connected()
	connections["game_connected"] = bool(payload.get("game_connected", connections.get("game_connected", false)))
	connections["obs_connected"] = bool(payload.get("obs_connected", connections.get("obs_connected", false)))
	connections["streamerbot_connected"] = bool(
		payload.get("streamerbot_connected", connections.get("streamerbot_connected", false))
	)
	connections["casterlabs_connected"] = bool(
		payload.get("casterlabs_connected", connections.get("casterlabs_connected", false))
	)
	connection_status_changed.emit(connections.duplicate(true))
	var now_obs := is_obs_connected()
	if prev_obs and not now_obs:
		obs_scene_known = false
		obs_scene_kind = CompanionConfig.SCENE_UNKNOWN
		obs_scene_changed.emit(obs_scene_name, obs_scene_kind, false)


func _handle_game_snapshot(payload: Dictionary) -> void:
	last_game_snapshot = payload.duplicate(true)
	game_snapshot_received.emit(last_game_snapshot)


func _handle_play_sfx(payload: Dictionary) -> void:
	var sound_id := str(payload.get("sound_id", "")).strip_edges().to_lower()
	if sound_id.is_empty():
		return
	var volume_scale := float(payload.get("volume_scale", 1.0))
	var force := bool(payload.get("force", false))
	play_sfx_requested.emit(sound_id, volume_scale, force)


func _handle_bestiary_update(payload: Dictionary, is_initial_sync: bool = false) -> void:
	var normalized := payload.duplicate(true)
	if not normalized.has("bar_fraction"):
		var bx := float(normalized.get("bar_xp", 0))
		var bt := float(normalized.get("bar_threshold", 0))
		normalized["bar_fraction"] = clampf(bx / bt, 0.0, 1.0) if bt > 0.0 else 0.0
	last_bestiary_payload = normalized
	bestiary_updated.emit(last_bestiary_payload)
	if is_initial_sync:
		return
	var ev_kind := str(normalized.get("event_kind", "")).strip_edges().to_lower()
	if ev_kind == "level_up":
		bestiary_level_up.emit(last_bestiary_payload)
	elif ev_kind == "shatter":
		bestiary_shatter_event.emit(last_bestiary_payload)


func _handle_earnings_update(payload: Dictionary) -> void:
	EarningsState.apply_payload(payload, true)
	earnings_updated.emit(payload)


func _handle_viewer_counts(payload: Dictionary) -> void:
	ViewerCountsState.apply_payload(payload)
	viewer_counts_updated.emit(payload)


func _handle_obs_scene_changed(payload: Dictionary) -> void:
	var scene_str := str(payload.get("scene_name", "")).strip_edges()
	var obs_ok := bool(payload.get("obs_connected", true))
	connections["obs_connected"] = obs_ok
	_apply_obs_scene(scene_str, obs_ok)


func _apply_obs_scene(scene_str: String, obs_ok: bool) -> void:
	obs_scene_name = scene_str
	if not CompanionConfig.obs_scene_sync_enabled or not obs_ok or scene_str.is_empty():
		obs_scene_known = false
		obs_scene_kind = CompanionConfig.SCENE_UNKNOWN
	else:
		obs_scene_known = true
		obs_scene_kind = CompanionConfig.classify_obs_scene(scene_str)
		if CompanionConfig.obs_log_program_scene:
			print(
				"[%s] [HubClient] OBS program scene '%s' -> kind=%s (pause='%s', main='%s')"
				% [
					_log_ts(),
					scene_str,
					String(obs_scene_kind),
					CompanionConfig.obs_pause_scene_name,
					CompanionConfig.obs_main_scene_name,
				]
			)
	obs_scene_changed.emit(obs_scene_name, obs_scene_kind, obs_ok)


func _reclassify_obs_scene() -> void:
	if not obs_scene_name.is_empty() or obs_scene_known:
		_apply_obs_scene(obs_scene_name, is_obs_connected())


func _handle_settings_sync(payload: Dictionary) -> void:
	var pname := str(payload.get("profile_name", active_profile)).strip_edges()
	if not pname.is_empty():
		active_profile = pname
	var raw_profiles: Variant = payload.get("profiles", [])
	if typeof(raw_profiles) == TYPE_ARRAY:
		_update_profiles_list(raw_profiles as Array)
	var rev := int(payload.get("revision", settings_revision))
	settings_revision = rev
	var source := str(payload.get("source", "hub")).strip_edges()
	var settings_var: Variant = payload.get("settings", {})
	var settings_dict: Dictionary = settings_var if typeof(settings_var) == TYPE_DICTIONARY else {}
	_apply_remote_settings(active_profile, profiles, settings_revision, source, settings_dict)


func _apply_remote_settings(
	pname: String,
	profile_list: PackedStringArray,
	rev: int,
	source: String,
	settings_dict: Dictionary,
) -> void:
	CompanionConfig.begin_remote_apply()
	CompanionConfig.set_hub_profiles(profile_list)
	if not pname.is_empty():
		CompanionConfig.active_profile_name = pname
	CompanionConfig.hub_settings_revision = rev
	if not settings_dict.is_empty():
		CompanionConfig.apply_remote_dict(settings_dict)
	CompanionConfig.save_settings()
	CompanionConfig.end_remote_apply()
	settings_synced.emit(pname, profile_list, rev, source)


func _update_profiles_list(raw: Array) -> void:
	var names: Array[String] = []
	for item in raw:
		var s := str(item).strip_edges()
		if not s.is_empty() and not names.has(s):
			names.append(s)
	if names.is_empty():
		names.append("default")
	profiles = PackedStringArray(names)


func _handle_promo_state(payload: Dictionary) -> void:
	var clock_paused := bool(payload.get("paused", payload.get("free_until_paused", false)))
	FreePromosState.set_clock_paused(clock_paused)
	var active_rows: Array = []
	var raw_active: Variant = payload.get("active", [])
	var now := int(Time.get_unix_time_from_system())
	if typeof(raw_active) == TYPE_ARRAY:
		for item in raw_active as Array:
			if typeof(item) != TYPE_DICTIONARY:
				continue
			var d: Dictionary = item
			var key := str(d.get("key", "")).strip_edges()
			var end_ts := int(d.get("end_ts", d.get("end", 0)))
			if not key.is_empty() and (end_ts > now or clock_paused):
				active_rows.append({"key": key, "end": end_ts})
	active_rows.sort_custom(func(a: Dictionary, b: Dictionary) -> bool: return int(a["end"]) < int(b["end"]))
	FreePromosState.set_active(active_rows)

	var dp_var: Variant = payload.get("double_points", {})
	if typeof(dp_var) == TYPE_DICTIONARY:
		var dp: Dictionary = dp_var
		var dp_active := bool(dp.get("active", false))
		var dp_end := int(dp.get("end_ts", 0))
		var dp_secs := int(dp.get("seconds_remaining", dp.get("seconds_left", 0)))
		if dp_end > now:
			DoublePointsState.set_end_timestamp(dp_active, dp_end)
		else:
			DoublePointsState.set_countdown(dp_active, dp_secs)
	promo_state_updated.emit(payload)


func _handle_spend_state(payload: Dictionary) -> void:
	spend_enabled = bool(payload.get("enabled", true))
	spend_state_changed.emit(spend_enabled)


func _handle_counters_update(payload: Dictionary) -> void:
	for k in payload.keys():
		last_counters[k] = payload[k]
	if payload.has("nine_challenge_deaths"):
		NineChallengeDeathsState.set_count(int(payload.get("nine_challenge_deaths", 1314)))
	counters_updated.emit(last_counters.duplicate(true))
