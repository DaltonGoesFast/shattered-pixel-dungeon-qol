extends Node
## Companion SFX: output device routing + unified Hub `play_sfx` playback.

const DEFAULT_DEVICE := "Default"
const PLAYER_POOL_SIZE := 6

## Randomized sound pools (sound_id -> array of clips). Every existing clip is loaded,
## and playback picks randomly without repeating the previous clip back-to-back.
const SOUND_POOLS: Dictionary = {
	"welcome": [
		"res://assets/sounds/badge.mp3",
		"res://assets/sounds/dewdrop.mp3",
		"res://assets/sounds/charms.mp3",
		"res://assets/sounds/secret.mp3",
		"res://assets/sounds/lullaby.mp3",
		"res://assets/sounds/mastery.mp3",
		"res://assets/sounds/beacon.mp3",
		"res://assets/sounds/levelup.mp3",
		"res://assets/sounds/read.mp3",
		"res://assets/sounds/sheep.mp3",
	],
	"alert": [
		"res://assets/sounds/alert.mp3",
		"res://assets/sounds/beacon.mp3",
		"res://assets/sounds/item.mp3",
		"res://assets/sounds/unlock.mp3",
		"res://assets/sounds/scan.mp3",
		"res://assets/sounds/levelup.mp3",
		"res://assets/sounds/mastery.mp3",
		"res://assets/sounds/read.mp3",
		"res://assets/sounds/secret.mp3",
		"res://assets/sounds/sheep.mp3",
	],
	"paid_notice": [
		"res://assets/sounds/gold.mp3",
		"res://assets/sounds/badge.mp3",
		"res://assets/sounds/secret.mp3",
		"res://assets/sounds/mastery.mp3",
		"res://assets/sounds/beacon.mp3",
		"res://assets/sounds/levelup.mp3",
		"res://assets/sounds/read.mp3",
		"res://assets/sounds/sheep.mp3",
	],
}

## Fixed single-clip sound_id -> ordered fallback candidate paths under res://assets/sounds/.
## Dedicated signature sounds always resolve to their first available clip (never randomized).
const SOUND_CANDIDATES: Dictionary = {
	"fard": [
		"res://assets/sounds/fart-with-reverb.mp3",
		"res://assets/sounds/fard.mp3",
		"res://assets/sounds/fard.wav",
		"res://assets/sounds/fard.ogg",
	],
	"summon": [
		"res://assets/sounds/summon.mp3",
		"res://assets/sounds/summon.wav",
		"res://assets/sounds/summon.ogg",
		"res://assets/sounds/teleport.mp3",
	],
	"shatter": [
		"res://assets/sounds/ShatterEvent1.mp3",
		"res://assets/sounds/shatter.mp3",
	],
	"teleport": [
		"res://assets/sounds/teleport.mp3",
		"res://assets/sounds/teleport.wav",
	],
	"level_up": [
		"res://assets/sounds/levelup.mp3",
		"res://assets/sounds/level_up.mp3",
		"res://assets/sounds/level_up.wav",
		"res://assets/sounds/ShatterEvent1.mp3",
	],
	"badge": [
		"res://assets/sounds/badge.mp3",
	],
	"gold": [
		"res://assets/sounds/gold.mp3",
	],
	"mimic": [
		"res://assets/sounds/mimic.mp3",
	],
	"tiktok": [
		"res://assets/sounds/tik-tok-button.mp3",
	],
}

var _players: Array[AudioStreamPlayer] = []
var _next_player_idx: int = 0
var _stream_pool_cache: Dictionary = {}  # sound_id -> Array[AudioStream]
var _last_played_idx: Dictionary = {}    # sound_id -> int
var _warned_missing: Dictionary = {}     # sound_id -> true
var _rng := RandomNumberGenerator.new()


func _log_ts() -> String:
	return Time.get_datetime_string_from_system(false, true)


func _ready() -> void:
	_rng.randomize()
	for i in range(PLAYER_POOL_SIZE):
		var p := AudioStreamPlayer.new()
		p.name = "CompanionSfxPlayer_%d" % i
		add_child(p)
		_players.append(p)
	_preload_known_sounds()
	CompanionConfig.settings_saved.connect(_on_settings_changed)
	CompanionConfig.settings_loaded.connect(_on_settings_changed)
	if HubClient != null:
		HubClient.play_sfx_requested.connect(_on_play_sfx_requested)
	_apply_from_config()


func _preload_known_sounds() -> void:
	for sound_id in SOUND_POOLS.keys():
		_resolve_stream_pool(str(sound_id), false)
	for sound_id in SOUND_CANDIDATES.keys():
		_resolve_stream_pool(str(sound_id), false)


func _resolve_stream_pool(sound_id: String, warn_if_missing: bool) -> Array[AudioStream]:
	var key := sound_id.strip_edges().to_lower()
	if key.is_empty():
		return []
	if _stream_pool_cache.has(key):
		return _stream_pool_cache[key] as Array[AudioStream]
	var pool: Array[AudioStream] = []
	var checked: Array = []
	if SOUND_POOLS.has(key):
		checked = SOUND_POOLS[key] as Array
		for path_v in checked:
			var path := str(path_v)
			if ResourceLoader.exists(path):
				var loaded := load(path) as AudioStream
				if loaded != null:
					pool.append(loaded)
	else:
		if SOUND_CANDIDATES.has(key):
			checked = SOUND_CANDIDATES[key] as Array
		else:
			# Allow direct lookup by sound_id filename under res://assets/sounds/
			checked = [
				"res://assets/sounds/%s.mp3" % key,
				"res://assets/sounds/%s.wav" % key,
				"res://assets/sounds/%s.ogg" % key,
			]
		for path_v in checked:
			var path := str(path_v)
			if ResourceLoader.exists(path):
				var loaded := load(path) as AudioStream
				if loaded != null:
					pool.append(loaded)
					break
	if not pool.is_empty():
		_stream_pool_cache[key] = pool
		return pool
	if warn_if_missing and not _warned_missing.has(key):
		_warned_missing[key] = true
		push_warning(
			"[%s] [CompanionAudio] Missing audio asset for sound_id='%s' (checked: %s)"
			% [_log_ts(), key, ", ".join(PackedStringArray(checked))]
		)
	return []


func _pick_stream_from_pool(key: String, pool: Array[AudioStream]) -> AudioStream:
	var count := pool.size()
	if count <= 0:
		return null
	if count == 1:
		_last_played_idx[key] = 0
		return pool[0]
	var prev_idx: int = int(_last_played_idx.get(key, -1))
	var idx: int
	if prev_idx >= 0 and prev_idx < count:
		idx = _rng.randi_range(0, count - 2)
		if idx >= prev_idx:
			idx += 1
	else:
		idx = _rng.randi_range(0, count - 1)
	_last_played_idx[key] = idx
	return pool[idx]


func _resolve_stream(sound_id: String, warn_if_missing: bool) -> AudioStream:
	var key := sound_id.strip_edges().to_lower()
	if key.is_empty():
		return null
	var pool := _resolve_stream_pool(key, warn_if_missing)
	return _pick_stream_from_pool(key, pool)


func _on_settings_changed() -> void:
	_apply_from_config()


func _on_play_sfx_requested(sound_id: String, volume_scale: float, force: bool) -> void:
	play_sfx(sound_id, volume_scale, force)


func _apply_from_config() -> void:
	apply_output_device(CompanionConfig.audio_output_device)
	apply_volume(CompanionConfig.audio_volume, CompanionConfig.audio_mute)


func apply_output_device(device_name: String) -> void:
	var wanted := device_name.strip_edges()
	if wanted.is_empty():
		wanted = DEFAULT_DEVICE
	var devices := AudioServer.get_output_device_list()
	var resolved := DEFAULT_DEVICE
	if wanted == DEFAULT_DEVICE or wanted.to_lower() == "default":
		resolved = DEFAULT_DEVICE
	elif devices.has(wanted):
		resolved = wanted
	else:
		# Keep the stored name in config; fall back so audio still plays.
		resolved = DEFAULT_DEVICE
	AudioServer.output_device = resolved


func apply_volume(linear: float, muted: bool) -> void:
	var vol := clampf(linear, 0.0, 1.5)
	if muted or vol <= 0.0001:
		AudioServer.set_bus_mute(0, true)
		AudioServer.set_bus_volume_db(0, linear_to_db(0.0001))
	else:
		AudioServer.set_bus_mute(0, false)
		AudioServer.set_bus_volume_db(0, linear_to_db(vol))


func _pick_player() -> AudioStreamPlayer:
	if _players.is_empty():
		return null
	for p in _players:
		if not p.playing:
			return p
	var chosen := _players[_next_player_idx % _players.size()]
	_next_player_idx = (_next_player_idx + 1) % _players.size()
	return chosen


func play_sfx(sound_id: String, volume_scale: float = 1.0, force: bool = false) -> void:
	var key := sound_id.strip_edges().to_lower()
	if key.is_empty():
		return
	if not force:
		if CompanionConfig.audio_mute:
			return
		if key == "shatter" and not CompanionConfig.shatter_sfx_enabled:
			return
	var stream := _resolve_stream(key, true)
	if stream == null:
		return
	var player := _pick_player()
	if player == null:
		return
	var scale_clamped := clampf(volume_scale, 0.0, 2.0)
	if scale_clamped <= 0.0001:
		return
	player.stop()
	player.stream = stream
	player.volume_db = linear_to_db(scale_clamped)
	player.play()


func play_shatter(force: bool = false) -> void:
	play_sfx("shatter", 1.0, force)


func list_output_devices() -> PackedStringArray:
	var out := PackedStringArray()
	out.append(DEFAULT_DEVICE)
	for device_name in AudioServer.get_output_device_list():
		var s := str(device_name)
		if s.is_empty() or s == DEFAULT_DEVICE:
			continue
		if not out.has(s):
			out.append(s)
	return out
