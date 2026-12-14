extends Node

## Shared monthly YouTube + Twitch + TikTok + manual earnings state (driven by HubClient).

signal state_changed

const _MONTH_NAMES := [
	"January", "February", "March", "April", "May", "June",
	"July", "August", "September", "October", "November", "December",
]

var month: String = ""
var month_label: String = ""
var goal_cents: int = 10000
var total_cents: int = 0
var youtube_cents: int = 0
var twitch_cents: int = 0
var tiktok_cents: int = 0
var manual_cents: int = 0
var donors: Array = []
var hub_connected: bool = false
var last_error: String = ""


func _ready() -> void:
	month = current_month_key()
	month_label = format_month_label(month)
	if CompanionConfig:
		goal_cents = maxi(0, CompanionConfig.earnings_goal_cents)


static func current_month_key() -> String:
	var dt := Time.get_datetime_dict_from_system()
	return "%04d-%02d" % [int(dt.get("year", 2026)), int(dt.get("month", 1))]


static func format_month_label(ym: String) -> String:
	var parts := ym.strip_edges().split("-")
	if parts.size() != 2:
		return ym
	var year_s := parts[0]
	var month_idx := int(parts[1]) - 1
	if month_idx >= 0 and month_idx < _MONTH_NAMES.size():
		return "%s %s" % [_MONTH_NAMES[month_idx], year_s]
	return ym


static func format_usd(cents: int) -> String:
	var sign := "-" if cents < 0 else ""
	var abs_c := absi(cents)
	var dollars := abs_c / 100
	var rem := abs_c % 100
	return "%s$%d.%02d" % [sign, dollars, rem]


func apply_payload(data: Dictionary, from_hub: bool = false) -> void:
	if data.is_empty():
		return
	var next_month := str(data.get("month", month)).strip_edges()
	if next_month.is_empty():
		next_month = current_month_key()
	month = next_month
	var lbl := str(data.get("month_label", "")).strip_edges()
	month_label = lbl if not lbl.is_empty() else format_month_label(month)
	if data.has("goal_cents"):
		goal_cents = maxi(0, int(data.get("goal_cents", goal_cents)))
	youtube_cents = maxi(0, int(data.get("youtube_cents", 0)))
	twitch_cents = maxi(0, int(data.get("twitch_cents", 0)))
	tiktok_cents = maxi(0, int(data.get("tiktok_cents", 0)))
	manual_cents = maxi(0, int(data.get("manual_cents", 0)))
	total_cents = maxi(
		0,
		int(data.get("total_cents", youtube_cents + twitch_cents + tiktok_cents + manual_cents))
	)
	var raw_donors: Variant = data.get("donors", data.get("top_donors", []))
	var normalized: Array = []
	if typeof(raw_donors) == TYPE_ARRAY:
		for entry in raw_donors as Array:
			if typeof(entry) != TYPE_DICTIONARY:
				continue
			var d: Dictionary = entry
			var yt := maxi(0, int(d.get("youtube_cents", 0)))
			var tw := maxi(0, int(d.get("twitch_cents", 0)))
			var tt := maxi(0, int(d.get("tiktok_cents", 0)))
			var mn := maxi(0, int(d.get("manual_cents", 0)))
			var tot := maxi(0, int(d.get("total_cents", yt + tw + tt + mn)))
			var plat := str(d.get("platform", "")).strip_edges().to_lower()
			if plat.is_empty():
				if yt > 0 and tw > 0:
					plat = "both"
				elif tt > 0:
					plat = "tiktok"
				elif tw > 0:
					plat = "twitch"
				elif yt > 0:
					plat = "youtube"
				else:
					plat = "manual"
			if yt == 0 and tw == 0 and tt == 0 and mn == 0 and tot > 0:
				if plat == "twitch":
					tw = tot
				elif plat == "tiktok":
					tt = tot
				elif plat == "manual":
					mn = tot
				else:
					yt = tot
			normalized.append({
				"username": str(d.get("username", "")).strip_edges(),
				"total_cents": tot,
				"youtube_cents": yt,
				"twitch_cents": tw,
				"tiktok_cents": tt,
				"manual_cents": mn,
				"platform": plat,
				"events": maxi(0, int(d.get("events", 0))),
			})
	donors = normalized
	hub_connected = from_hub
	if from_hub:
		last_error = ""
	state_changed.emit()


func set_error(err: String) -> void:
	hub_connected = false
	last_error = err
	state_changed.emit()


func filtered_total_cents(track_yt: bool, track_tw: bool, track_tt: bool = true) -> int:
	var tot := manual_cents
	if track_yt:
		tot += youtube_cents
	if track_tw:
		tot += twitch_cents
	if track_tt:
		tot += tiktok_cents
	return tot


func filtered_top_donors(
	track_yt: bool,
	track_tw: bool,
	limit: int = 3,
	track_tt: bool = true,
) -> Array:
	return filter_donor_list(donors, track_yt, track_tw, limit, track_tt)


static func filter_donor_list(
	source_donors: Array,
	track_yt: bool,
	track_tw: bool,
	limit: int = 3,
	track_tt: bool = true,
) -> Array:
	var ranked: Array = []
	for entry in source_donors:
		if typeof(entry) != TYPE_DICTIONARY:
			continue
		var d: Dictionary = entry
		var uname := str(d.get("username", "")).strip_edges()
		if uname.is_empty():
			continue
		var yt := maxi(0, int(d.get("youtube_cents", 0)))
		var tw := maxi(0, int(d.get("twitch_cents", 0)))
		var tt := maxi(0, int(d.get("tiktok_cents", 0)))
		var mn := maxi(0, int(d.get("manual_cents", 0)))
		var c := (yt if track_yt else 0) + (tw if track_tw else 0) + (tt if track_tt else 0) + mn
		if c <= 0:
			continue
		var plat := str(d.get("platform", "")).strip_edges().to_lower()
		var active_plats: Array[String] = []
		if track_yt and yt > 0:
			active_plats.append("youtube")
		if track_tw and tw > 0:
			active_plats.append("twitch")
		if track_tt and tt > 0:
			active_plats.append("tiktok")
		if active_plats.size() == 2 and active_plats.has("youtube") and active_plats.has("twitch"):
			plat = "both"
		elif active_plats.size() >= 1:
			plat = active_plats[0]
		elif plat.is_empty():
			plat = "manual"
		ranked.append({
			"username": uname,
			"cents": c,
			"youtube_cents": yt if track_yt else 0,
			"twitch_cents": tw if track_tw else 0,
			"tiktok_cents": tt if track_tt else 0,
			"manual_cents": mn,
			"platform": plat,
		})
	ranked.sort_custom(func(a: Dictionary, b: Dictionary) -> bool:
		var ca := int(a.get("cents", 0))
		var cb := int(b.get("cents", 0))
		if ca != cb:
			return ca > cb
		return str(a.get("username", "")).to_lower() < str(b.get("username", "")).to_lower()
	)
	if limit > 0 and ranked.size() > limit:
		ranked.resize(limit)
	return ranked


static func sample_preview_payload() -> Dictionary:
	var ym := current_month_key()
	var goal := 20000
	return {
		"month": ym,
		"month_label": format_month_label(ym),
		"goal_cents": goal,
		"total_cents": 15250,
		"youtube_cents": 10000,
		"twitch_cents": 4250,
		"tiktok_cents": 1000,
		"manual_cents": 0,
		"donors": [
			{
				"username": "Alice",
				"total_cents": 7500,
				"youtube_cents": 7500,
				"twitch_cents": 0,
				"tiktok_cents": 0,
				"manual_cents": 0,
				"platform": "youtube",
				"events": 2,
			},
			{
				"username": "Bob",
				"total_cents": 4250,
				"youtube_cents": 0,
				"twitch_cents": 4250,
				"tiktok_cents": 0,
				"manual_cents": 0,
				"platform": "twitch",
				"events": 3,
			},
			{
				"username": "Carol",
				"total_cents": 1000,
				"youtube_cents": 0,
				"twitch_cents": 0,
				"tiktok_cents": 1000,
				"manual_cents": 0,
				"platform": "tiktok",
				"events": 1,
			},
		],
	}
