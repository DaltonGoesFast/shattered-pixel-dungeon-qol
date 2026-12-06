extends Node

## Syncs monthly YouTube + Twitch earnings with Flask (/api/earnings) and listens to Streamer.bot UDP.
## Keeps a local fallback ledger at user://earnings_ledger.json when Flask is offline.

const LOCAL_LEDGER_PATH := "user://earnings_ledger.json"

const _FALLBACK_USD_RATES := {
	"USD": 1.0, "AUD": 0.65, "BRL": 0.18, "CAD": 0.72, "CHF": 1.13,
	"CNY": 0.138, "EUR": 1.05, "GBP": 1.27, "HKD": 0.128, "INR": 0.012,
	"JPY": 0.0067, "KRW": 0.00075, "MXN": 0.055, "NZD": 0.59, "PHP": 0.017,
	"PLN": 0.25, "RUB": 0.010, "SEK": 0.096, "SGD": 0.74, "THB": 0.029,
	"TRY": 0.0225, "TWD": 0.031, "UAH": 0.024, "VND": 0.000039,
}

const _SYMBOL_CURRENCIES := [
	["US$", "USD"], ["CA$", "CAD"], ["C$", "CAD"], ["AU$", "AUD"], ["A$", "AUD"],
	["NZ$", "NZD"], ["HK$", "HKD"], ["SG$", "SGD"], ["S$", "SGD"], ["MX$", "MXN"],
	["R$", "BRL"], ["JP¥", "JPY"], ["CN¥", "CNY"], ["NT$", "TWD"],
	["€", "EUR"], ["£", "GBP"], ["¥", "JPY"], ["₩", "KRW"], ["₹", "INR"],
	["₱", "PHP"], ["฿", "THB"], ["₫", "VND"], ["₴", "UAH"], ["₺", "TRY"],
	["₽", "RUB"], ["$", "USD"],
]

var _poll_http: HTTPRequest
var _post_http: HTTPRequest
var _poll_accum: float = 999.0
var _poll_in_flight: bool = false
var _post_in_flight: bool = false
var _active_op_id: String = ""
var _op_seq: int = 0
var _local_ledger: Dictionary = {}


func _ready() -> void:
	_poll_http = HTTPRequest.new()
	_poll_http.timeout = 5.0
	add_child(_poll_http)
	_poll_http.request_completed.connect(_on_poll_done)

	_post_http = HTTPRequest.new()
	_post_http.timeout = 6.0
	add_child(_post_http)
	_post_http.request_completed.connect(_on_post_done)

	_load_local_ledger()
	EarningsState.apply_payload(_local_snapshot(), false)

	if StreamerBotUdp and StreamerBotUdp.has_signal("ui_event"):
		StreamerBotUdp.ui_event.connect(_on_ui_event)
	CompanionConfig.settings_loaded.connect(_on_cfg)
	CompanionConfig.settings_saved.connect(_on_cfg)
	_on_cfg()


func _on_cfg() -> void:
	_poll_accum = 999.0
	_ensure_local_month()
	if not EarningsState.flask_connected:
		_local_ledger["goal_cents"] = maxi(0, CompanionConfig.earnings_goal_cents)
		_save_local_ledger()
		EarningsState.apply_payload(_local_snapshot(), false)
	if CompanionConfig.earnings_enabled:
		refresh_now()


func _process(delta: float) -> void:
	_ensure_local_month()
	if not CompanionConfig.earnings_enabled:
		return
	_poll_accum += delta
	var step := maxf(1.0, CompanionConfig.earnings_poll_sec)
	if _poll_accum >= step:
		_poll_accum = 0.0
		_request_poll()


func _base_url() -> String:
	var base := CompanionConfig.earnings_base_url.strip_edges().trim_suffix("/")
	if base.is_empty():
		base = CompanionConfig.bestiary_base_url.strip_edges().trim_suffix("/")
	if base.is_empty():
		base = "http://127.0.0.1:5000"
	return base


func refresh_now() -> void:
	_poll_accum = 0.0
	_request_poll()


func _request_poll() -> void:
	if _poll_in_flight or not CompanionConfig.earnings_enabled:
		return
	if _poll_http.get_http_client_status() != HTTPClient.STATUS_DISCONNECTED:
		return
	_poll_in_flight = true
	var err := _poll_http.request(_base_url() + "/api/earnings")
	if err != OK:
		_poll_in_flight = false


func _on_poll_done(
	result: int,
	response_code: int,
	_headers: PackedStringArray,
	body: PackedByteArray,
) -> void:
	_poll_in_flight = false
	if result != HTTPRequest.RESULT_SUCCESS or response_code != 200:
		var pending_count := _pending_ops().size()
		if pending_count > 0:
			EarningsState.set_error("Flask offline (%d pending, saved locally)" % pending_count)
		else:
			EarningsState.set_error("Flask offline (using local monthly ledger)")
		return
	var parsed := _parse_json_dict(body)
	if parsed.is_empty() or not bool(parsed.get("ok", true)):
		return
	if not _pending_ops().is_empty():
		_pump_post_queue()
		return
	_sync_local_from_server(parsed)
	EarningsState.apply_payload(parsed, true)


func _pending_ops() -> Array:
	var raw: Variant = _local_ledger.get("pending_ops", [])
	if typeof(raw) != TYPE_ARRAY:
		var empty_ops: Array = []
		_local_ledger["pending_ops"] = empty_ops
		return empty_ops
	return raw as Array


func _make_op_id() -> String:
	_op_seq += 1
	return "op_%d_%d_%d" % [int(Time.get_unix_time_from_system() * 1000.0), OS.get_process_id(), _op_seq]


func _find_op_index(ops: Array, op_id: String) -> int:
	if op_id.is_empty():
		return 0 if not ops.is_empty() else -1
	for i in range(ops.size()):
		var entry: Variant = ops[i]
		if typeof(entry) == TYPE_DICTIONARY and str((entry as Dictionary).get("id", "")) == op_id:
			return i
	return -1


func _enqueue_post(path: String, payload: Dictionary, applied_locally: bool = true, local_cents: int = 0) -> void:
	_ensure_local_month()
	var body: Dictionary = payload.duplicate(true)
	var op_id := _make_op_id()
	body["client_op_id"] = op_id
	if path == "/api/earnings/event":
		if not body.has("month"):
			body["month"] = EarningsState.current_month_key()
		if not body.has("event_ts"):
			body["event_ts"] = Time.get_unix_time_from_system()
	var ops := _pending_ops()
	ops.append({
		"id": op_id,
		"path": path,
		"payload": body,
		"applied_locally": applied_locally,
		"local_cents": local_cents,
	})
	_local_ledger["pending_ops"] = ops
	_save_local_ledger()
	_pump_post_queue()


func _pump_post_queue() -> void:
	var ops := _pending_ops()
	if _post_in_flight or ops.is_empty():
		return
	if _post_http.get_http_client_status() != HTTPClient.STATUS_DISCONNECTED:
		return
	var item_var: Variant = ops[0]
	if typeof(item_var) != TYPE_DICTIONARY:
		ops.remove_at(0)
		_local_ledger["pending_ops"] = ops
		_save_local_ledger()
		_pump_post_queue()
		return
	var item: Dictionary = item_var
	_active_op_id = str(item.get("id", ""))
	var url := _base_url() + str(item.get("path", "/api/earnings"))
	var body_str := JSON.stringify(item.get("payload", {}))
	var headers := PackedStringArray(["Content-Type: application/json"])
	_post_in_flight = true
	var err := _post_http.request(url, headers, HTTPClient.METHOD_POST, body_str)
	if err != OK:
		_post_in_flight = false
		_active_op_id = ""
		EarningsState.set_error("Request failed (%d pending): %s" % [ops.size(), error_string(err)])


func _on_post_done(
	result: int,
	response_code: int,
	_headers: PackedStringArray,
	body: PackedByteArray,
) -> void:
	_post_in_flight = false
	var finished_id := _active_op_id
	_active_op_id = ""
	var ops := _pending_ops()
	var idx := _find_op_index(ops, finished_id)

	if result == HTTPRequest.RESULT_SUCCESS and response_code >= 200 and response_code < 300:
		if idx >= 0 and idx < ops.size():
			ops.remove_at(idx)
			_local_ledger["pending_ops"] = ops
			_save_local_ledger()
		var parsed := _parse_json_dict(body)
		if ops.is_empty():
			if not parsed.is_empty() and bool(parsed.get("ok", true)):
				_sync_local_from_server(parsed)
				EarningsState.apply_payload(parsed, true)
		else:
			_pump_post_queue()
	elif result == HTTPRequest.RESULT_SUCCESS and response_code >= 400 and response_code < 500:
		if idx >= 0 and idx < ops.size():
			ops.remove_at(idx)
			_local_ledger["pending_ops"] = ops
			_save_local_ledger()
		_pump_post_queue()
	else:
		if idx >= 0 and idx < ops.size():
			var item_var: Variant = ops[idx]
			if typeof(item_var) == TYPE_DICTIONARY:
				var item: Dictionary = item_var
				if not bool(item.get("applied_locally", true)) and str(item.get("path", "")) == "/api/earnings/event":
					var pl_var: Variant = item.get("payload", {})
					if typeof(pl_var) == TYPE_DICTIONARY:
						var pl: Dictionary = pl_var
						var ev_cents := int(pl.get("cents", item.get("local_cents", 0)))
						_record_local_event(
							str(pl.get("platform", "youtube")),
							str(pl.get("kind", "")),
							str(pl.get("username", "")),
							ev_cents
						)
					item["applied_locally"] = true
					ops[idx] = item
					_local_ledger["pending_ops"] = ops
					_save_local_ledger()
					EarningsState.apply_payload(_local_snapshot(), false)
		EarningsState.set_error("Flask unreachable (%d pending, saved locally)" % ops.size())


func set_goal_cents(cents: int) -> void:
	var clamped := maxi(0, cents)
	CompanionConfig.earnings_goal_cents = clamped
	CompanionConfig.save_settings_quiet()
	_ensure_local_month()
	_local_ledger["goal_cents"] = clamped
	_save_local_ledger()
	if not EarningsState.flask_connected or not _pending_ops().is_empty():
		EarningsState.apply_payload(_local_snapshot(), false)
	else:
		EarningsState.goal_cents = clamped
		EarningsState.state_changed.emit()
	_enqueue_post("/api/earnings", {"goal_cents": clamped}, true)


func sync_pricing_to_server() -> void:
	_ensure_local_month()
	var pricing := _pricing_dict()
	_local_ledger["pricing"] = pricing
	_save_local_ledger()
	_enqueue_post("/api/earnings", {
		"goal_cents": maxi(0, CompanionConfig.earnings_goal_cents),
		"pricing": pricing,
	}, true)


func add_manual_donation(username: String, platform: String, amount_cents: int) -> void:
	var clean_user := username.strip_edges()
	var clean_plat := "twitch" if platform.strip_edges().to_lower() == "twitch" else "youtube"
	var cents := maxi(0, amount_cents)
	if cents <= 0:
		return
	_record_local_event(clean_plat, "manual", clean_user, cents)
	if not EarningsState.flask_connected or not _pending_ops().is_empty():
		EarningsState.apply_payload(_local_snapshot(), false)
	_enqueue_post("/api/earnings/event", {
		"platform": clean_plat,
		"kind": "manual",
		"username": clean_user,
		"cents": cents,
		"source": "manual",
	}, true)


func reset_current_month() -> void:
	_ensure_local_month()
	var ym := EarningsState.current_month_key()
	var months: Dictionary = _local_ledger.get("months", {})
	months[ym] = _empty_month_bucket()
	_local_ledger["months"] = months
	_save_local_ledger()
	EarningsState.apply_payload(_local_snapshot(), EarningsState.flask_connected and _pending_ops().is_empty())
	_enqueue_post("/api/earnings/reset", {"month": ym}, true)


func _on_ui_event(data: Dictionary) -> void:
	if not CompanionConfig.earnings_enabled:
		return
	var raw_kind := str(data.get("kind", "")).strip_edges().to_lower()
	if raw_kind.is_empty():
		raw_kind = str(data.get("ui", "")).strip_edges().to_lower()
	var plat_hint := str(data.get("platform", data.get("eventSource", ""))).strip_edges().to_lower()

	var norm_kind := ""
	var norm_plat := ""
	match raw_kind:
		"superchat", "super_chat", "yt_superchat", "youtube_superchat":
			norm_kind = "superchat"
			norm_plat = "youtube"
		"cheer", "bits", "twitch_cheer":
			norm_kind = "cheer"
			norm_plat = "twitch"
		"gifted_membership", "gift_membership", "membership_gift", "gifted", "yt_gift":
			if plat_hint.contains("twitch"):
				norm_kind = "gifted_subs"
				norm_plat = "twitch"
			else:
				norm_kind = "gifted_membership"
				norm_plat = "youtube"
		"gifted_subs", "gift_sub", "gift_subscription", "gifted_subscriptions", "twitch_gift":
			norm_kind = "gifted_subs"
			norm_plat = "twitch"
		"membership", "member", "new_sponsor", "yt_member", "yt_membership", "sponsor":
			norm_kind = "membership"
			norm_plat = "youtube"
		"sub", "subscription", "twitch_sub", "subscribe", "resub":
			if plat_hint.contains("youtube") or plat_hint == "yt":
				norm_kind = "membership"
				norm_plat = "youtube"
			else:
				norm_kind = "sub"
				norm_plat = "twitch"
		_:
			return

	var user := str(
		data.get("username", data.get("user", data.get("userName", data.get("gifterUserName", data.get("display_name", "")))))
	).strip_edges()
	var tier := str(data.get("tier", data.get("sub_tier", ""))).strip_edges()
	var count := maxi(1, int(str(data.get("count", data.get("gift_count", data.get("total", "1")))).strip_edges()))
	var paid_months := _extract_paid_months(data)
	var cents := _extract_event_cents(data, norm_kind, norm_plat, tier, count, paid_months)
	if cents <= 0:
		return

	var cur := _detect_currency_from_event(data)
	var amt_str := str(data.get("amount", data.get("value", ""))).strip_edges()
	var micro_raw := str(data.get("micro_amount", data.get("microAmount", ""))).strip_edges()
	var payload := {
		"platform": norm_plat,
		"kind": norm_kind,
		"username": user,
		"currency": cur,
		"count": count,
		"paid_months": paid_months,
		"tier": tier,
		"source": "udp",
	}
	if _has_explicit_money(data, norm_kind):
		payload["cents"] = cents
	if not amt_str.is_empty():
		payload["raw_amount"] = amt_str
	if not micro_raw.is_empty():
		payload["micro_amount"] = micro_raw

	var apply_now := (not EarningsState.flask_connected) or (not _pending_ops().is_empty())
	if apply_now:
		_record_local_event(norm_plat, norm_kind, user, cents)
		EarningsState.apply_payload(_local_snapshot(), false)

	_enqueue_post("/api/earnings/event", payload, apply_now, cents)


func _has_explicit_money(data: Dictionary, kind: String) -> bool:
	if data.has("cents") and int(data.get("cents", 0)) > 0:
		return true
	var micro_raw := str(data.get("micro_amount", data.get("microAmount", ""))).strip_edges()
	if not micro_raw.is_empty() and int(micro_raw) > 0:
		return true
	if kind == "cheer" and data.has("bits") and int(data.get("bits", 0)) > 0:
		return true
	var amt_str := str(data.get("amount", data.get("value", ""))).strip_edges()
	return not amt_str.is_empty()


func _detect_currency_from_event(data: Dictionary) -> String:
	var explicit := str(data.get("currency", data.get("currencyCode", ""))).strip_edges().to_upper().left(3)
	if not explicit.is_empty():
		return explicit
	var amt := str(data.get("amount", data.get("value", ""))).strip_edges()
	if not amt.is_empty():
		var upper := amt.to_upper()
		for code in _FALLBACK_USD_RATES.keys():
			if upper.begins_with(code):
				return code
		for pair in _SYMBOL_CURRENCIES:
			var sym: String = pair[0]
			if upper.contains(sym) or amt.contains(sym):
				return pair[1]
	return "USD"


func _extract_paid_months(data: Dictionary) -> int:
	for key in [
		"paid_months",
		"paidMonths",
		"multi_month_duration",
		"multiMonthDuration",
		"duration_months",
		"durationMonths",
		"months_paid",
		"monthsPaid",
	]:
		if data.has(key):
			var raw := str(data.get(key, "")).strip_edges()
			if not raw.is_empty():
				var val := int(raw)
				if val >= 1:
					return mini(24, val)
	return 1


func _extract_event_cents(
	data: Dictionary,
	kind: String,
	platform: String,
	tier: String,
	count: int,
	paid_months: int = 1,
) -> int:
	if data.has("cents"):
		var explicit := int(data.get("cents", 0))
		if explicit > 0:
			return explicit
	var micro_raw := str(data.get("micro_amount", data.get("microAmount", ""))).strip_edges()
	var currency := str(data.get("currency", data.get("currencyCode", ""))).strip_edges().to_upper()
	if not micro_raw.is_empty():
		var micro_val := int(micro_raw)
		if micro_val > 0:
			var rate := float(_FALLBACK_USD_RATES.get(currency if not currency.is_empty() else "USD", 1.0))
			return maxi(0, int(round((float(micro_val) / 1000000.0) * rate * 100.0)))
	if kind == "cheer" and data.has("bits"):
		return maxi(0, int(data.get("bits", 0)))
	var amt_str := str(data.get("amount", data.get("value", ""))).strip_edges()
	if not amt_str.is_empty():
		var parsed := parse_currency_string_to_cents(amt_str, currency)
		if parsed > 0:
			return parsed
	return _price_cents_for_event(kind, platform, tier, count * maxi(1, paid_months))


static func parse_currency_string_to_cents(raw_amount: String, currency_hint: String = "") -> int:
	var text := raw_amount.strip_edges()
	if text.is_empty():
		return 0
	var detected := currency_hint.strip_edges().to_upper().left(3)
	if detected.is_empty():
		var upper := text.to_upper()
		for code in _FALLBACK_USD_RATES.keys():
			if upper.begins_with(code):
				detected = code
				break
		if detected.is_empty():
			for pair in _SYMBOL_CURRENCIES:
				var sym: String = pair[0]
				if upper.contains(sym) or text.contains(sym):
					detected = pair[1]
					break
	if detected.is_empty():
		detected = "USD"

	var cleaned := ""
	for i in range(text.length()):
		var ch := text.substr(i, 1)
		if ch >= "0" and ch <= "9":
			cleaned += ch
		elif ch == "." or ch == ",":
			cleaned += ch
	if cleaned.is_empty():
		return 0
	if cleaned.contains(",") and cleaned.contains("."):
		cleaned = cleaned.replace(",", "")
	elif cleaned.contains(","):
		var parts := cleaned.split(",")
		if parts.size() == 2 and parts[1].length() == 2:
			cleaned = parts[0] + "." + parts[1]
		else:
			cleaned = cleaned.replace(",", "")
	var num := float(cleaned)
	if num <= 0.0:
		return 0
	var rate := float(_FALLBACK_USD_RATES.get(detected, 1.0))
	return maxi(0, int(round(num * rate * 100.0)))


func _price_cents_for_event(kind: String, platform: String, tier: String, count: int) -> int:
	var n := maxi(1, count)
	var srv_pricing_var: Variant = _local_ledger.get("pricing", {})
	var srv_pricing: Dictionary = srv_pricing_var if typeof(srv_pricing_var) == TYPE_DICTIONARY else {}
	if kind == "membership" or kind == "gifted_membership" or (platform == "youtube" and (kind == "sub" or kind == "gifted_subs")):
		var yt_cents := int(srv_pricing.get("youtube_membership_cents", CompanionConfig.earnings_yt_membership_cents))
		return maxi(0, yt_cents) * n
	if kind == "sub" or kind == "gifted_subs":
		var t := tier.strip_edges().to_lower()
		if t.contains("3") or t == "3000":
			return maxi(0, int(srv_pricing.get("twitch_sub_tier3_cents", CompanionConfig.earnings_tw_sub_t3_cents))) * n
		if t.contains("2") or t == "2000":
			return maxi(0, int(srv_pricing.get("twitch_sub_tier2_cents", CompanionConfig.earnings_tw_sub_t2_cents))) * n
		if t.contains("prime"):
			return maxi(0, int(srv_pricing.get("twitch_sub_prime_cents", CompanionConfig.earnings_tw_sub_prime_cents))) * n
		return maxi(0, int(srv_pricing.get("twitch_sub_tier1_cents", CompanionConfig.earnings_tw_sub_t1_cents))) * n
	return 0


func _pricing_dict() -> Dictionary:
	return {
		"youtube_membership_cents": maxi(0, CompanionConfig.earnings_yt_membership_cents),
		"twitch_sub_tier1_cents": maxi(0, CompanionConfig.earnings_tw_sub_t1_cents),
		"twitch_sub_tier2_cents": maxi(0, CompanionConfig.earnings_tw_sub_t2_cents),
		"twitch_sub_tier3_cents": maxi(0, CompanionConfig.earnings_tw_sub_t3_cents),
		"twitch_sub_prime_cents": maxi(0, CompanionConfig.earnings_tw_sub_prime_cents),
	}


func _empty_month_bucket() -> Dictionary:
	return {
		"total_cents": 0,
		"youtube_cents": 0,
		"twitch_cents": 0,
		"donors": {},
	}


func _ensure_local_month() -> void:
	var cur := EarningsState.current_month_key()
	if _local_ledger.is_empty():
		_local_ledger = {
			"active_month": cur,
			"goal_cents": maxi(0, CompanionConfig.earnings_goal_cents),
			"months": {cur: _empty_month_bucket()},
			"pending_ops": [],
		}
		return
	if typeof(_local_ledger.get("pending_ops", [])) != TYPE_ARRAY:
		_local_ledger["pending_ops"] = []
	var months: Dictionary = _local_ledger.get("months", {})
	if str(_local_ledger.get("active_month", "")) != cur:
		_local_ledger["active_month"] = cur
		if not months.has(cur):
			months[cur] = _empty_month_bucket()
		_local_ledger["months"] = months
		_save_local_ledger()
	elif not months.has(cur):
		months[cur] = _empty_month_bucket()
		_local_ledger["months"] = months


func _record_local_event(platform: String, _kind: String, username: String, cents: int) -> void:
	if cents <= 0:
		return
	_ensure_local_month()
	var ym := str(_local_ledger.get("active_month", EarningsState.current_month_key()))
	var months: Dictionary = _local_ledger.get("months", {})
	var bucket: Dictionary = months.get(ym, _empty_month_bucket())
	if platform == "twitch":
		bucket["twitch_cents"] = int(bucket.get("twitch_cents", 0)) + cents
	else:
		bucket["youtube_cents"] = int(bucket.get("youtube_cents", 0)) + cents
	bucket["total_cents"] = int(bucket.get("youtube_cents", 0)) + int(bucket.get("twitch_cents", 0))

	var clean_name := username.strip_edges()
	var key := clean_name.to_lower()
	if not key.is_empty() and key != "anonymous":
		var donors: Dictionary = bucket.get("donors", {})
		var entry: Dictionary = donors.get(key, {
			"username": clean_name,
			"youtube_cents": 0,
			"twitch_cents": 0,
			"total_cents": 0,
			"events": 0,
		})
		entry["username"] = clean_name
		if platform == "twitch":
			entry["twitch_cents"] = int(entry.get("twitch_cents", 0)) + cents
		else:
			entry["youtube_cents"] = int(entry.get("youtube_cents", 0)) + cents
		entry["total_cents"] = int(entry.get("youtube_cents", 0)) + int(entry.get("twitch_cents", 0))
		entry["events"] = int(entry.get("events", 0)) + 1
		donors[key] = entry
		bucket["donors"] = donors

	months[ym] = bucket
	_local_ledger["months"] = months
	_save_local_ledger()


func _local_snapshot() -> Dictionary:
	_ensure_local_month()
	var ym := str(_local_ledger.get("active_month", EarningsState.current_month_key()))
	var months: Dictionary = _local_ledger.get("months", {})
	var bucket: Dictionary = months.get(ym, _empty_month_bucket())
	var donors_dict: Dictionary = bucket.get("donors", {})
	var donors_arr: Array = []
	for d in donors_dict.values():
		if typeof(d) == TYPE_DICTIONARY:
			donors_arr.append((d as Dictionary).duplicate(true))
	return {
		"month": ym,
		"month_label": EarningsState.format_month_label(ym),
		"goal_cents": int(_local_ledger.get("goal_cents", CompanionConfig.earnings_goal_cents)),
		"youtube_cents": int(bucket.get("youtube_cents", 0)),
		"twitch_cents": int(bucket.get("twitch_cents", 0)),
		"total_cents": int(bucket.get("total_cents", 0)),
		"donors": donors_arr,
	}


func _sync_local_from_server(payload: Dictionary) -> void:
	var ym := str(payload.get("month", EarningsState.current_month_key())).strip_edges()
	if ym.is_empty():
		ym = EarningsState.current_month_key()
	var months: Dictionary = _local_ledger.get("months", {})
	var donors_dict: Dictionary = {}
	var raw_donors: Variant = payload.get("donors", [])
	if typeof(raw_donors) == TYPE_ARRAY:
		for d in raw_donors as Array:
			if typeof(d) != TYPE_DICTIONARY:
				continue
			var dd: Dictionary = d
			var key := str(dd.get("username", "")).strip_edges().to_lower()
			if not key.is_empty():
				donors_dict[key] = dd.duplicate(true)
	months[ym] = {
		"youtube_cents": int(payload.get("youtube_cents", 0)),
		"twitch_cents": int(payload.get("twitch_cents", 0)),
		"total_cents": int(payload.get("total_cents", 0)),
		"donors": donors_dict,
	}
	_local_ledger["active_month"] = ym
	if payload.has("goal_cents"):
		_local_ledger["goal_cents"] = maxi(0, int(payload.get("goal_cents", 0)))
	if payload.has("pricing") and typeof(payload.get("pricing")) == TYPE_DICTIONARY:
		_local_ledger["pricing"] = (payload.get("pricing") as Dictionary).duplicate(true)
	_local_ledger["months"] = months
	if typeof(_local_ledger.get("pending_ops", [])) != TYPE_ARRAY:
		_local_ledger["pending_ops"] = []
	_save_local_ledger()


func _load_local_ledger() -> void:
	if not FileAccess.file_exists(LOCAL_LEDGER_PATH):
		_ensure_local_month()
		return
	var f := FileAccess.open(LOCAL_LEDGER_PATH, FileAccess.READ)
	if f == null:
		_ensure_local_month()
		return
	var text := f.get_as_text()
	f.close()
	var json := JSON.new()
	if json.parse(text) == OK and typeof(json.data) == TYPE_DICTIONARY:
		_local_ledger = (json.data as Dictionary).duplicate(true)
	_ensure_local_month()


func _save_local_ledger() -> void:
	var f := FileAccess.open(LOCAL_LEDGER_PATH, FileAccess.WRITE)
	if f == null:
		return
	f.store_string(JSON.stringify(_local_ledger))
	f.close()


func _parse_json_dict(body: PackedByteArray) -> Dictionary:
	var json := JSON.new()
	if json.parse(body.get_string_from_utf8()) != OK or typeof(json.data) != TYPE_DICTIONARY:
		return {}
	return json.data
