#!/usr/bin/env python3
"""Persistent monthly earnings ledger for YouTube + Twitch companion widget."""

from __future__ import annotations

import datetime
import json
import os
import re
import threading
import time
from typing import Any, Optional

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
EARNINGS_FILE = os.path.join(SCRIPT_DIR, "monthly_earnings.json")

DEDUPE_WINDOW_SEC = 20.0
MAX_EVENTS_PER_MONTH = 500
DEFAULT_GOAL_CENTS = 10000  # $100.00

DEFAULT_PRICING: dict[str, int] = {
    "youtube_membership_cents": 499,
    "twitch_sub_tier1_cents": 499,
    "twitch_sub_tier2_cents": 999,
    "twitch_sub_tier3_cents": 2499,
    "twitch_sub_prime_cents": 499,
}

_SYMBOL_TO_CURRENCY = (
    ("US$", "USD"),
    ("CA$", "CAD"),
    ("C$", "CAD"),
    ("AU$", "AUD"),
    ("A$", "AUD"),
    ("NZ$", "NZD"),
    ("HK$", "HKD"),
    ("SG$", "SGD"),
    ("S$", "SGD"),
    ("MX$", "MXN"),
    ("R$", "BRL"),
    ("JP¥", "JPY"),
    ("CN¥", "CNY"),
    ("NT$", "TWD"),
    ("€", "EUR"),
    ("£", "GBP"),
    ("¥", "JPY"),
    ("₩", "KRW"),
    ("₹", "INR"),
    ("₱", "PHP"),
    ("฿", "THB"),
    ("₫", "VND"),
    ("₴", "UAH"),
    ("₺", "TRY"),
    ("₽", "RUB"),
    ("CHF", "CHF"),
    ("$", "USD"),
)

_earnings_lock = threading.Lock()


def current_month_key(now_ts: Optional[float] = None) -> str:
    """Return local calendar month key in YYYY-MM format."""
    dt = (
        datetime.datetime.fromtimestamp(now_ts)
        if now_ts is not None
        else datetime.datetime.now()
    )
    return dt.strftime("%Y-%m")


def normalize_month_key(raw: Any, fallback: Optional[str] = None) -> str:
    """Validate YYYY-MM month keys; fall back to current month if invalid."""
    text = str(raw or "").strip()
    if re.fullmatch(r"\d{4}-\d{2}", text):
        year, month = int(text[:4]), int(text[5:7])
        if 1970 <= year <= 2999 and 1 <= month <= 12:
            return text
    return fallback if fallback else current_month_key()


def format_month_label(ym: str) -> str:
    """Format YYYY-MM into 'Month YYYY'."""
    key = normalize_month_key(ym)
    try:
        dt = datetime.datetime.strptime(key, "%Y-%m")
        return dt.strftime("%B %Y")
    except ValueError:
        return key


def _sanitize_pricing(raw: Any, base: Optional[dict[str, int]] = None) -> dict[str, int]:
    ref = dict(base or DEFAULT_PRICING)
    src = raw if isinstance(raw, dict) else {}
    out: dict[str, int] = {}
    for k, default_val in DEFAULT_PRICING.items():
        fallback = int(ref.get(k, default_val))
        val = src.get(k, fallback)
        try:
            out[k] = max(0, min(1_000_000, int(val)))
        except (TypeError, ValueError):
            out[k] = max(0, fallback)
    return out


def _empty_month_bucket() -> dict[str, Any]:
    return {
        "total_cents": 0,
        "youtube_cents": 0,
        "twitch_cents": 0,
        "donors": {},
        "events": [],
        "reset_at": None,
    }


def _normalize_month_bucket(raw: Any) -> dict[str, Any]:
    src = raw if isinstance(raw, dict) else {}
    donors_raw = src.get("donors") if isinstance(src.get("donors"), dict) else {}
    donors: dict[str, dict[str, Any]] = {}
    for k, v in donors_raw.items():
        if not isinstance(v, dict):
            continue
        key = str(k).strip().lower()
        if not key:
            continue
        yt = max(0, int(v.get("youtube_cents") or 0))
        tw = max(0, int(v.get("twitch_cents") or 0))
        tot = max(0, int(v.get("total_cents") or (yt + tw)))
        donors[key] = {
            "username": str(v.get("username") or k).strip() or key,
            "total_cents": tot,
            "youtube_cents": yt,
            "twitch_cents": tw,
            "events": max(0, int(v.get("events") or 0)),
        }
    events_raw = src.get("events") if isinstance(src.get("events"), list) else []
    events = [e for e in events_raw[-MAX_EVENTS_PER_MONTH:] if isinstance(e, dict)]
    yt_total = max(0, int(src.get("youtube_cents") or 0))
    tw_total = max(0, int(src.get("twitch_cents") or 0))
    tot_cents = max(0, int(src.get("total_cents") or (yt_total + tw_total)))
    return {
        "total_cents": tot_cents,
        "youtube_cents": yt_total,
        "twitch_cents": tw_total,
        "donors": donors,
        "events": events,
        "reset_at": src.get("reset_at"),
    }


def _default_state(now_ts: Optional[float] = None) -> dict[str, Any]:
    ym = current_month_key(now_ts)
    return {
        "active_month": ym,
        "auto_rollover": True,
        "goal_cents": DEFAULT_GOAL_CENTS,
        "pricing": dict(DEFAULT_PRICING),
        "months": {ym: _empty_month_bucket()},
        "updated_at": float(now_ts if now_ts is not None else time.time()),
    }


def _load_state_unlocked(now_ts: Optional[float] = None) -> dict[str, Any]:
    if not os.path.exists(EARNINGS_FILE):
        return _default_state(now_ts)
    try:
        with open(EARNINGS_FILE, encoding="utf-8") as f:
            raw = json.load(f)
    except (json.JSONDecodeError, OSError):
        return _default_state(now_ts)
    if not isinstance(raw, dict):
        return _default_state(now_ts)
    cur_ym = current_month_key(now_ts)
    auto_rollover = bool(raw.get("auto_rollover", True))
    active_month = normalize_month_key(raw.get("active_month"), cur_ym)
    if auto_rollover and active_month != cur_ym:
        active_month = cur_ym
    try:
        goal_cents = max(0, min(100_000_000, int(raw.get("goal_cents", DEFAULT_GOAL_CENTS))))
    except (TypeError, ValueError):
        goal_cents = DEFAULT_GOAL_CENTS
    pricing = _sanitize_pricing(raw.get("pricing"))
    months_raw = raw.get("months") if isinstance(raw.get("months"), dict) else {}
    months: dict[str, dict[str, Any]] = {}
    for m_key, m_val in months_raw.items():
        mk = normalize_month_key(m_key, "")
        if not mk:
            continue
        months[mk] = _normalize_month_bucket(m_val)
    if active_month not in months:
        months[active_month] = _empty_month_bucket()
    try:
        updated_at = float(raw.get("updated_at") or time.time())
    except (TypeError, ValueError):
        updated_at = time.time()
    return {
        "active_month": active_month,
        "auto_rollover": auto_rollover,
        "goal_cents": goal_cents,
        "pricing": pricing,
        "months": months,
        "updated_at": updated_at,
    }


def _save_state_unlocked(state: dict[str, Any]) -> None:
    tmp = EARNINGS_FILE + ".tmp"
    payload = json.dumps(state, indent=2)
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(payload)
        f.write("\n")
    os.replace(tmp, EARNINGS_FILE)


def _donor_platform(yt_cents: int, tw_cents: int) -> str:
    if yt_cents > 0 and tw_cents > 0:
        return "both"
    if tw_cents > 0:
        return "twitch"
    return "youtube"


def _build_snapshot(
    state: dict[str, Any],
    month: Optional[str] = None,
    extra: Optional[dict[str, Any]] = None,
) -> dict[str, Any]:
    target_month = normalize_month_key(month, state["active_month"]) if month else state["active_month"]
    bucket = state["months"].get(target_month) or _empty_month_bucket()
    donors_sorted = sorted(
        bucket["donors"].values(),
        key=lambda d: (-int(d["total_cents"]), str(d["username"]).lower()),
    )
    donors_out = [
        {
            "username": d["username"],
            "total_cents": int(d["total_cents"]),
            "youtube_cents": int(d["youtube_cents"]),
            "twitch_cents": int(d["twitch_cents"]),
            "platform": _donor_platform(int(d["youtube_cents"]), int(d["twitch_cents"])),
            "events": int(d["events"]),
        }
        for d in donors_sorted
    ]
    goal_cents = int(state["goal_cents"])
    total_cents = int(bucket["total_cents"])
    pct = round((total_cents / goal_cents) * 100.0, 2) if goal_cents > 0 else 0.0
    available = sorted(set(list(state["months"].keys()) + [state["active_month"]]), reverse=True)
    snap: dict[str, Any] = {
        "ok": True,
        "month": target_month,
        "month_label": format_month_label(target_month),
        "active_month": state["active_month"],
        "auto_rollover": bool(state["auto_rollover"]),
        "goal_cents": goal_cents,
        "total_cents": total_cents,
        "youtube_cents": int(bucket["youtube_cents"]),
        "twitch_cents": int(bucket["twitch_cents"]),
        "percent": pct,
        "top_donors": donors_out[:3],
        "donors": donors_out,
        "pricing": dict(state["pricing"]),
        "available_months": available,
        "reset_at": bucket.get("reset_at"),
        "updated_at": float(state.get("updated_at") or time.time()),
    }
    if extra:
        snap.update(extra)
    return snap


def _parse_number_token(text: str) -> float:
    cleaned = re.sub(r"[^0-9.,\-]", "", text or "")
    if not cleaned or cleaned in ("-", ".", ","):
        return 0.0
    if "," in cleaned and "." in cleaned:
        cleaned = cleaned.replace(",", "")
    elif "," in cleaned:
        parts = cleaned.split(",")
        if len(parts) == 2 and len(parts[1]) == 2:
            cleaned = parts[0] + "." + parts[1]
        else:
            cleaned = cleaned.replace(",", "")
    try:
        return max(0.0, float(cleaned))
    except ValueError:
        return 0.0


def parse_amount_to_usd_cents(
    raw_amount: Any = "",
    currency_code: str = "",
    micro_amount: Any = None,
) -> int:
    """Parse microAmount or formatted currency strings (e.g. '$5.00', 'EUR 5.00') to USD cents."""
    if micro_amount is not None and str(micro_amount).strip() not in ("", "0"):
        try:
            from points_command import superchat_usd_cents
            cents = superchat_usd_cents(micro_amount, currency_code or "USD")
            if cents > 0:
                return cents
        except Exception:
            pass

    if isinstance(raw_amount, (int, float)):
        val = max(0.0, float(raw_amount))
        cur = (currency_code or "USD").strip().upper()[:3] or "USD"
        rate = 1.0
        if cur != "USD":
            try:
                from points_command import fetch_usd_rate
                rate = fetch_usd_rate(cur)
            except Exception:
                rate = 1.0
        return max(0, int(round(val * rate * 100)))

    text = str(raw_amount or "").strip()
    if not text:
        return 0
    detected_cur = (currency_code or "").strip().upper()[:3]
    if not detected_cur:
        m = re.match(r"^\s*([A-Z]{3})\b", text.upper())
        if m:
            detected_cur = m.group(1)
        else:
            upper_t = text.upper()
            for sym, code in _SYMBOL_TO_CURRENCY:
                if sym in upper_t or sym in text:
                    detected_cur = code
                    break
    if not detected_cur:
        detected_cur = "USD"

    num = _parse_number_token(text)
    if num <= 0.0:
        return 0
    rate = 1.0
    if detected_cur != "USD":
        try:
            from points_command import fetch_usd_rate
            rate = fetch_usd_rate(detected_cur)
        except Exception:
            rate = 1.0
    return max(0, int(round(num * rate * 100)))


def price_cents_for_event(
    kind: str,
    platform: str,
    tier: str,
    count: int,
    pricing: dict[str, int],
) -> int:
    """Compute USD cents for subscription/membership/gift events from configured pricing."""
    n = max(1, int(count or 1))
    k = (kind or "").strip().lower()
    p = (platform or "").strip().lower()
    t = (tier or "").strip().lower()

    if k in ("membership", "gifted_membership") or (p == "youtube" and k in ("sub", "gifted_subs")):
        unit = int(pricing.get("youtube_membership_cents", DEFAULT_PRICING["youtube_membership_cents"]))
        return unit * n

    if k in ("sub", "gifted_subs"):
        if "3" in t or "tier 3" in t or "3000" in t:
            unit = int(pricing.get("twitch_sub_tier3_cents", DEFAULT_PRICING["twitch_sub_tier3_cents"]))
        elif "2" in t or "tier 2" in t or "2000" in t:
            unit = int(pricing.get("twitch_sub_tier2_cents", DEFAULT_PRICING["twitch_sub_tier2_cents"]))
        elif "prime" in t:
            unit = int(pricing.get("twitch_sub_prime_cents", DEFAULT_PRICING["twitch_sub_prime_cents"]))
        else:
            unit = int(pricing.get("twitch_sub_tier1_cents", DEFAULT_PRICING["twitch_sub_tier1_cents"]))
        return unit * n

    return 0


def _normalize_platform(platform: str, kind: str) -> str:
    p = str(platform or "").strip().lower()
    if "youtube" in p or p == "yt":
        return "youtube"
    if "twitch" in p or p == "tw":
        return "twitch"
    k = str(kind or "").strip().lower()
    if k in ("superchat", "membership", "gifted_membership"):
        return "youtube"
    if k in ("cheer", "sub", "gifted_subs"):
        return "twitch"
    return "youtube"


def _normalize_kind(kind: str, platform: str) -> str:
    k = str(kind or "").strip().lower()
    if k in ("superchat", "super_chat", "yt_superchat", "youtube_superchat"):
        return "superchat"
    if k in ("cheer", "bits", "twitch_cheer"):
        return "cheer"
    if k in ("membership", "member", "new_sponsor", "yt_member", "yt_membership", "sponsor"):
        return "membership"
    if k in ("gifted_membership", "gift_membership", "membership_gift", "gifted", "yt_gift"):
        return "gifted_subs" if platform == "twitch" else "gifted_membership"
    if k in ("gifted_subs", "gift_sub", "gift_subscription", "gifted_subscriptions", "twitch_gift"):
        return "gifted_subs"
    if k in ("sub", "subscription", "twitch_sub", "subscribe", "resub"):
        return "membership" if platform == "youtube" else "sub"
    if k in ("manual", "adjustment"):
        return "manual"
    return k or "manual"


def _dedupe_bucket(kind: str, platform: str) -> str:
    if kind in ("gifted_membership", "gifted_subs"):
        return f"gift:{platform}"
    return kind


def _apply_donor_delta(bucket: dict[str, Any], username: str, platform: str, delta_cents: int, add_event: int = 0) -> None:
    clean_name = str(username or "").strip()
    key = clean_name.lower()
    if not key or key == "anonymous":
        return
    donors = bucket["donors"]
    entry = donors.get(key)
    if entry is None:
        if delta_cents <= 0:
            return
        entry = {
            "username": clean_name,
            "total_cents": 0,
            "youtube_cents": 0,
            "twitch_cents": 0,
            "events": 0,
        }
        donors[key] = entry
    elif clean_name and entry.get("username", "").lower() == key:
        entry["username"] = clean_name

    if platform == "twitch":
        entry["twitch_cents"] = max(0, int(entry["twitch_cents"]) + delta_cents)
    else:
        entry["youtube_cents"] = max(0, int(entry["youtube_cents"]) + delta_cents)
    entry["total_cents"] = max(0, int(entry["youtube_cents"]) + int(entry["twitch_cents"]))
    entry["events"] = max(0, int(entry["events"]) + add_event)


def _apply_month_delta(bucket: dict[str, Any], platform: str, delta_cents: int) -> None:
    if platform == "twitch":
        bucket["twitch_cents"] = max(0, int(bucket["twitch_cents"]) + delta_cents)
    else:
        bucket["youtube_cents"] = max(0, int(bucket["youtube_cents"]) + delta_cents)
    bucket["total_cents"] = max(0, int(bucket["youtube_cents"]) + int(bucket["twitch_cents"]))


def get_snapshot(month: Optional[str] = None, now_ts: Optional[float] = None) -> dict[str, Any]:
    with _earnings_lock:
        state = _load_state_unlocked(now_ts)
        return _build_snapshot(state, month=month)


def update_settings(
    goal_cents: Optional[int] = None,
    goal_usd: Optional[float] = None,
    pricing: Optional[dict[str, Any]] = None,
    active_month: Optional[str] = None,
    auto_rollover: Optional[bool] = None,
    now_ts: Optional[float] = None,
) -> dict[str, Any]:
    with _earnings_lock:
        state = _load_state_unlocked(now_ts)
        if goal_cents is not None:
            state["goal_cents"] = max(0, min(100_000_000, int(goal_cents)))
        elif goal_usd is not None:
            state["goal_cents"] = max(0, min(100_000_000, int(round(float(goal_usd) * 100))))
        if pricing is not None:
            state["pricing"] = _sanitize_pricing(pricing, state["pricing"])
        if auto_rollover is not None:
            state["auto_rollover"] = bool(auto_rollover)
        if active_month is not None:
            ym = normalize_month_key(active_month, state["active_month"])
            state["active_month"] = ym
            if ym not in state["months"]:
                state["months"][ym] = _empty_month_bucket()
        state["updated_at"] = float(now_ts if now_ts is not None else time.time())
        _save_state_unlocked(state)
        return _build_snapshot(state)


def reset_month(
    month: Optional[str] = None,
    goal_cents: Optional[int] = None,
    goal_usd: Optional[float] = None,
    now_ts: Optional[float] = None,
) -> dict[str, Any]:
    with _earnings_lock:
        state = _load_state_unlocked(now_ts)
        target_month = normalize_month_key(month, state["active_month"]) if month else state["active_month"]
        bucket = _empty_month_bucket()
        bucket["reset_at"] = float(now_ts if now_ts is not None else time.time())
        state["months"][target_month] = bucket
        if goal_cents is not None:
            state["goal_cents"] = max(0, min(100_000_000, int(goal_cents)))
        elif goal_usd is not None:
            state["goal_cents"] = max(0, min(100_000_000, int(round(float(goal_usd) * 100))))
        state["updated_at"] = float(now_ts if now_ts is not None else time.time())
        _save_state_unlocked(state)
        return _build_snapshot(state, month=target_month)


def record_event(
    platform: str = "",
    kind: str = "",
    username: str = "",
    cents: Optional[int] = None,
    source: str = "http",
    count: int = 1,
    tier: str = "",
    raw_amount: Any = "",
    currency: str = "",
    micro_amount: Any = None,
    month: Optional[str] = None,
    now_ts: Optional[float] = None,
) -> dict[str, Any]:
    ts = float(now_ts if now_ts is not None else time.time())
    src = str(source or "http").strip().lower()
    if src not in ("http", "udp", "manual"):
        src = "http"

    norm_platform = _normalize_platform(platform, kind)
    norm_kind = _normalize_kind(kind, norm_platform)
    # Re-align platform when kind explicitly specifies one.
    if norm_kind in ("superchat", "membership", "gifted_membership"):
        norm_platform = "youtube"
    elif norm_kind in ("cheer", "sub", "gifted_subs"):
        norm_platform = "twitch"

    try:
        ev_count = max(1, int(count or 1))
    except (TypeError, ValueError):
        ev_count = 1

    with _earnings_lock:
        state = _load_state_unlocked(ts)
        target_month = normalize_month_key(month, state["active_month"]) if month else state["active_month"]
        if target_month not in state["months"]:
            state["months"][target_month] = _empty_month_bucket()
        bucket = state["months"][target_month]

        resolved_cents = 0
        if cents is not None:
            try:
                resolved_cents = max(0, int(cents))
            except (TypeError, ValueError):
                resolved_cents = 0
        elif micro_amount is not None and str(micro_amount).strip() not in ("", "0"):
            resolved_cents = parse_amount_to_usd_cents("", currency, micro_amount=micro_amount)
        elif str(raw_amount or "").strip():
            resolved_cents = parse_amount_to_usd_cents(raw_amount, currency)
        if resolved_cents <= 0:
            resolved_cents = price_cents_for_event(norm_kind, norm_platform, tier, ev_count, state["pricing"])

        if resolved_cents <= 0:
            return _build_snapshot(state, month=target_month, extra={"deduped": False, "added_cents": 0})

        clean_user = str(username or "").strip()
        user_key = clean_user.lower()
        dedupe_key = _dedupe_bucket(norm_kind, norm_platform)

        if src in ("http", "udp") and user_key and user_key != "anonymous":
            for ev in reversed(bucket["events"]):
                ev_ts = float(ev.get("ts") or 0.0)
                if ts - ev_ts > DEDUPE_WINDOW_SEC:
                    break
                if ev_ts - ts > DEDUPE_WINDOW_SEC:
                    continue
                if ev.get("user_key") != user_key:
                    continue
                if ev.get("dedupe_bucket") != dedupe_key:
                    continue
                merged_sources = ev.get("merged_sources")
                if not isinstance(merged_sources, list):
                    merged_sources = [str(ev.get("source") or "")]
                    ev["merged_sources"] = merged_sources
                if src in merged_sources:
                    continue

                # Cross-source match found! Merge instead of double counting.
                merged_sources.append(src)
                old_cents = int(ev.get("cents") or 0)
                delta = 0
                if src == "http" and norm_kind == "superchat" and resolved_cents > 0 and resolved_cents != old_cents:
                    delta = resolved_cents - old_cents
                    ev["cents"] = resolved_cents
                elif dedupe_key.startswith("gift:") and ev_count > int(ev.get("count") or 1):
                    new_cents = max(resolved_cents, old_cents)
                    delta = new_cents - old_cents
                    ev["count"] = ev_count
                    ev["cents"] = new_cents
                if delta != 0:
                    _apply_month_delta(bucket, norm_platform, delta)
                    _apply_donor_delta(bucket, clean_user, norm_platform, delta, add_event=0)
                state["updated_at"] = ts
                _save_state_unlocked(state)
                return _build_snapshot(
                    state,
                    month=target_month,
                    extra={"deduped": True, "added_cents": delta},
                )

        _apply_month_delta(bucket, norm_platform, resolved_cents)
        _apply_donor_delta(bucket, clean_user, norm_platform, resolved_cents, add_event=1)
        bucket["events"].append({
            "ts": ts,
            "platform": norm_platform,
            "kind": norm_kind,
            "dedupe_bucket": dedupe_key,
            "user_key": user_key,
            "username": clean_user,
            "cents": resolved_cents,
            "count": ev_count,
            "tier": str(tier or "").strip(),
            "source": src,
            "merged_sources": [src],
        })
        if len(bucket["events"]) > MAX_EVENTS_PER_MONTH:
            bucket["events"] = bucket["events"][-MAX_EVENTS_PER_MONTH:]
        state["updated_at"] = ts
        _save_state_unlocked(state)
        return _build_snapshot(
            state,
            month=target_month,
            extra={"deduped": False, "added_cents": resolved_cents},
        )
