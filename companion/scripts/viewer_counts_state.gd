extends Node

## Shared viewer-count state for the horizontal and vertical companion canvases (driven by HubClient).

signal counts_changed

var twitch: int = -1
var youtube: int = -1
var tiktok: int = -1
var stale: Dictionary = {
	"twitch": true,
	"youtube": true,
	"tiktok": true,
}
var errors: Dictionary = {}


func apply_payload(payload: Dictionary) -> void:
	if payload.is_empty():
		return
	var raw_stale: Variant = payload.get("stale", {})
	var stale_dict: Dictionary = raw_stale if typeof(raw_stale) == TYPE_DICTIONARY else {}
	var raw_errors: Variant = payload.get("errors", {})
	var err_dict: Dictionary = raw_errors if typeof(raw_errors) == TYPE_DICTIONARY else {}
	for platform in ["twitch", "youtube", "tiktok"]:
		var val: Variant = payload.get(platform, null)
		if val == null:
			set(platform, -1)
		else:
			var iv := int(val)
			set(platform, iv if iv >= 0 else -1)
		stale[platform] = bool(stale_dict.get(platform, int(get(platform)) < 0))
		if err_dict.has(platform) and not str(err_dict[platform]).strip_edges().is_empty():
			errors[platform] = str(err_dict[platform])
		else:
			errors.erase(platform)
	counts_changed.emit()


func set_count(platform: String, value: int) -> void:
	if platform not in ["twitch", "youtube", "tiktok"]:
		return
	var next := maxi(0, value)
	var changed := int(get(platform)) != next or bool(stale.get(platform, true))
	set(platform, next)
	stale[platform] = false
	errors.erase(platform)
	if changed:
		counts_changed.emit()


func set_error(platform: String, message: String) -> void:
	if platform not in ["twitch", "youtube", "tiktok"]:
		return
	var changed := not bool(stale.get(platform, false)) or str(errors.get(platform, "")) != message
	stale[platform] = true
	errors[platform] = message
	if changed:
		counts_changed.emit()


func count_for(platform: String) -> int:
	return int(get(platform))


func is_stale(platform: String) -> bool:
	return bool(stale.get(platform, true))
