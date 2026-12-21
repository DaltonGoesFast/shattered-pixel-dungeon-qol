"""Monthly earnings ledger, rollover, donor points, paid_notice, and TTS."""
from __future__ import annotations

import datetime
import re
import time
from typing import Any, Awaitable, Callable, Optional

from hub.app.db import DEFAULT_ECONOMY_CONFIG, HubDatabase

DEFAULT_GOAL_CENTS = 10000
IDEMPOTENCY_WINDOW_SEC = 60

FALLBACK_USD_RATES: dict[str, float] = {
    "USD": 1.0, "EUR": 1.05, "GBP": 1.27, "CAD": 0.72, "AUD": 0.65,
    "NZD": 0.59, "JPY": 0.0067, "KRW": 0.00075, "BRL": 0.18, "MXN": 0.055,
    "INR": 0.012, "PHP": 0.017, "VND": 0.000039, "PLN": 0.25, "SEK": 0.096,
    "NOK": 0.091, "DKK": 0.145, "CHF": 1.13, "HKD": 0.128, "SGD": 0.74,
    "TWD": 0.031, "TRY": 0.0225, "UAH": 0.024, "ZAR": 0.055, "CLP": 0.00105,
    "COP": 0.00025, "ARS": 0.00075, "CNY": 0.138, "RUB": 0.010, "THB": 0.029,
    "IDR": 0.000062, "MYR": 0.225, "CZK": 0.044, "HUF": 0.0028, "RON": 0.22,
    "ILS": 0.27, "AED": 0.27, "SAR": 0.27, "PEN": 0.27,
}


def current_month_key(now_ts: Optional[float] = None) -> str:
    dt = datetime.datetime.fromtimestamp(now_ts) if now_ts is not None else datetime.datetime.now()
    return dt.strftime("%Y-%m")


def normalize_month_key(raw: Any, fallback: Optional[str] = None) -> str:
    text = str(raw or "").strip()
    if re.fullmatch(r"\d{4}-\d{2}", text):
        year, month = int(text[:4]), int(text[5:7])
        if 1970 <= year <= 2999 and 1 <= month <= 12:
            return text
    return fallback if fallback else current_month_key()


def format_month_label(ym: str) -> str:
    key = normalize_month_key(ym)
    try:
        return datetime.datetime.strptime(key, "%Y-%m").strftime("%B %Y")
    except ValueError:
        return key


def format_cents_usd(cents: int) -> str:
    dollars = max(0, int(cents)) / 100.0
    return f"${dollars:,.2f}"


def currency_to_usd_cents(amount: float, currency: str = "USD") -> int:
    code = (currency or "USD").strip().upper()
    rate = FALLBACK_USD_RATES.get(code, 1.0)
    return max(0, int(round(float(amount) * rate * 100.0)))


class EarningsService:
    """Owns monthly earnings ledger, donor points awards, paid_notice, and TTS announcements."""

    def __init__(
        self,
        db: HubDatabase,
        *,
        on_earnings_update: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_paid_notice: Optional[Callable[[dict[str, Any]], Awaitable[None]]] = None,
        on_play_sfx: Optional[Callable[[str, float, bool], Awaitable[None]]] = None,
        on_tts_speak: Optional[Callable[[str, Optional[str], str], Awaitable[None]]] = None,
        get_donation_multiplier: Optional[Callable[[str, bool, bool], Awaitable[int]]] = None,
    ):
        self.db = db
        self._on_earnings_update = on_earnings_update
        self._on_paid_notice = on_paid_notice
        self._on_play_sfx = on_play_sfx
        self._on_tts_speak = on_tts_speak
        self._get_donation_multiplier = get_donation_multiplier
        self._recent_event_ids: dict[str, float] = {}

    async def get_config(self) -> dict[str, Any]:
        default_cfg = dict(DEFAULT_ECONOMY_CONFIG["earnings_config"])
        raw = await self.db.get_economy_value("earnings_config", default_cfg)
        cfg = dict(default_cfg)
        if isinstance(raw, dict):
            cfg.update(raw)
        cur_ym = current_month_key()
        active_month = normalize_month_key(cfg.get("active_month"), cur_ym)
        if bool(cfg.get("auto_rollover", True)) and active_month != cur_ym:
            active_month = cur_ym
            cfg["active_month"] = active_month
            await self.db.set_economy_value("earnings_config", cfg)
        else:
            cfg["active_month"] = active_month
        cfg["goal_cents"] = max(0, int(cfg.get("goal_cents", DEFAULT_GOAL_CENTS) or 0))
        return cfg

    async def update_config(self, updates: dict[str, Any]) -> dict[str, Any]:
        cfg = await self.get_config()
        if "goal_cents" in updates and updates["goal_cents"] is not None:
            cfg["goal_cents"] = max(0, min(100_000_000, int(updates["goal_cents"])))
        if "auto_rollover" in updates and updates["auto_rollover"] is not None:
            cfg["auto_rollover"] = bool(updates["auto_rollover"])
        if "active_month" in updates and updates["active_month"]:
            cfg["active_month"] = normalize_month_key(updates["active_month"], cfg["active_month"])
        if "pricing" in updates and isinstance(updates["pricing"], dict):
            pricing = dict(cfg.get("pricing") or {})
            for k, v in updates["pricing"].items():
                try:
                    pricing[str(k)] = max(0, int(v))
                except (TypeError, ValueError):
                    pass
            cfg["pricing"] = pricing
        if "tiktok_cents_per_coin" in updates and updates["tiktok_cents_per_coin"] is not None:
            cfg["tiktok_cents_per_coin"] = max(0.0, float(updates["tiktok_cents_per_coin"]))
        await self.db.set_economy_value("earnings_config", cfg)
        snap = await self.get_snapshot()
        if self._on_earnings_update is not None:
            await self._on_earnings_update(snap)
        return snap

    def _is_duplicate_event_id(self, event_id: Optional[str]) -> bool:
        ev = (event_id or "").strip()
        if not ev:
            return False
        now = time.time()
        # Prune expired entries
        stale = [k for k, ts in self._recent_event_ids.items() if (now - ts) > IDEMPOTENCY_WINDOW_SEC]
        for k in stale:
            self._recent_event_ids.pop(k, None)
        if ev in self._recent_event_ids:
            return True
        self._recent_event_ids[ev] = now
        return False

    def resolve_amount_cents(
        self,
        *,
        kind: str,
        amount_cents: Optional[int],
        count: int,
        tier: str,
        bits: int,
        pricing: dict[str, int],
    ) -> int:
        if amount_cents is not None and int(amount_cents) > 0:
            return int(amount_cents)
        k = (kind or "").strip().lower()
        cnt = max(1, int(count or 1))
        t = (tier or "").strip().lower()
        if k == "cheer":
            return max(0, int(bits or 0))
        if k in ("membership", "gifted_membership"):
            return cnt * int(pricing.get("youtube_membership_cents", 500))
        if k in ("sub", "resub", "gifted_subs"):
            if "3" in t or "3000" in t:
                unit = int(pricing.get("twitch_sub_tier3_cents", 2500))
            elif "2" in t or "2000" in t:
                unit = int(pricing.get("twitch_sub_tier2_cents", 1000))
            elif "prime" in t:
                unit = int(pricing.get("twitch_sub_prime_cents", 500))
            else:
                unit = int(pricing.get("twitch_sub_tier1_cents", 500))
            return cnt * unit
        return max(0, int(amount_cents or 0))

    async def record_donation(
        self,
        *,
        platform: str,
        kind: str,
        username: str,
        amount_cents: Optional[int] = None,
        count: int = 1,
        tier: str = "",
        months: int = 0,
        bits: int = 0,
        message: str = "",
        gift_name: str = "",
        event_id: Optional[str] = None,
        is_subscribed: bool = False,
        is_sponsor: bool = False,
        award_donor_points: bool = True,
        emit_notice: bool = True,
        emit_tts: bool = True,
        is_test: bool = False,
    ) -> dict[str, Any]:
        """Process a paid Twitch/YouTube/TikTok/manual donation event end-to-end."""
        if not is_test and self._is_duplicate_event_id(event_id):
            return {"ok": True, "duplicate": True, "donor_points_awarded": 0}

        plat = (platform or "manual").strip().lower()
        k = (kind or "manual").strip().lower()
        donor = (username or "").strip()
        cfg = await self.get_config()
        econ = await self.db.get_economy_config()
        pricing = cfg.get("pricing") or {}

        cents = self.resolve_amount_cents(
            kind=k,
            amount_cents=amount_cents,
            count=count,
            tier=tier,
            bits=bits,
            pricing=pricing,
        )
        month_key = cfg["active_month"]
        row_id: Optional[int] = None
        donor_pts_awarded = 0

        if not is_test:
            inserted, row_id = await self.db.insert_earnings_event(
                month_key=month_key,
                platform=plat,
                kind=k,
                donor_name=donor,
                amount_cents=cents,
                meta={
                    "count": max(1, int(count or 1)),
                    "tier": tier,
                    "months": int(months or 0),
                    "bits": int(bits or 0),
                    "gift_name": gift_name,
                    "message": message,
                },
                event_id=event_id,
            )
            if not inserted:
                return {"ok": True, "duplicate": True, "donor_points_awarded": 0}

            # Award donor points (donor_points_per_cent * cents * capped multiplier)
            if award_donor_points and donor and donor.lower() != "anonymous" and cents > 0:
                ppc = max(1, int(econ.get("donor_points_per_cent", 10) or 10))
                base_pts = cents * ppc
                mult = 1
                if self._get_donation_multiplier is not None:
                    mult = await self._get_donation_multiplier(donor, is_subscribed, is_sponsor)
                cap = max(1, int(econ.get("donation_multiplier_cap", 4) or 4))
                mult = min(cap, max(1, mult))
                donor_pts_awarded = base_pts * mult
                viewer = await self.db.get_or_create_viewer(plat, donor)
                viewer["donor_points"] = int(viewer["donor_points"]) + donor_pts_awarded
                viewer["last_activity_ts"] = int(time.time())
                await self.db.upsert_viewer(viewer)

        snap = await self.get_snapshot(month_key)
        if not is_test and self._on_earnings_update is not None:
            await self._on_earnings_update(snap)

        amount_display = format_cents_usd(cents)
        notice_payload = {
            "kind": k,
            "platform": plat,
            "username": donor or "Anonymous",
            "amount_cents": cents,
            "amount_display": amount_display,
            "count": max(1, int(count or 1)),
            "tier": tier,
            "months": int(months or 0),
            "gift_name": gift_name,
            "message": message,
            "donor_points_awarded": donor_pts_awarded,
            "ttl_sec": 6.0,
        }

        if emit_notice and k != "manual":
            if self._on_paid_notice is not None:
                await self._on_paid_notice(notice_payload)
            if self._on_play_sfx is not None:
                await self._on_play_sfx("paid_notice", 1.0, False)

        tts_text = ""
        if emit_tts and k != "manual":
            tts_text = self._build_tts_text(
                donor=donor or "Someone",
                kind=k,
                amount_display=amount_display,
                count=max(1, int(count or 1)),
                months=int(months or 0),
                gift_name=gift_name,
                message=message,
            )
            if tts_text and self._on_tts_speak is not None:
                await self._on_tts_speak(tts_text, None, "high")

        prefix = "[TEST] " if is_test else ""
        await self.db.append_audit(
            category="donation",
            source=plat,
            event_type=f"{k}_test" if is_test else k,
            platform=plat,
            username=donor,
            summary=f"{prefix}{donor or 'Anonymous'} {k} {amount_display} (+{donor_pts_awarded} donor pts)",
            payload={**notice_payload, "is_test": bool(is_test)},
        )

        return {
            "ok": True,
            "duplicate": False,
            "is_test": bool(is_test),
            "event_row_id": row_id,
            "amount_cents": cents,
            "donor_points_awarded": donor_pts_awarded,
            "paid_notice": notice_payload,
            "earnings": snap,
            "tts_text": tts_text,
        }

    def _build_tts_text(
        self,
        *,
        donor: str,
        kind: str,
        amount_display: str,
        count: int,
        months: int,
        gift_name: str,
        message: str,
    ) -> str:
        msg = (message or "").strip()
        suffix = f": {msg}" if msg else "!"
        if kind == "superchat":
            return f"{donor} sent a {amount_display} Super Chat{suffix}"
        if kind == "supersticker":
            return f"{donor} sent a {amount_display} Super Sticker{suffix}"
        if kind == "youtube_jewels":
            label = f"{count} {gift_name}" if gift_name and count > 1 else (gift_name or amount_display)
            return f"{donor} sent a YouTube gift ({label}){suffix}"
        if kind == "cheer":
            return f"{donor} cheered {amount_display}{suffix}"
        if kind == "tiktok_gift":
            label = f"{count} {gift_name}" if gift_name else amount_display
            return f"{donor} sent a TikTok gift ({label}){suffix}"
        if kind == "gifted_subs":
            return f"{donor} gifted {count} Twitch subscriptions{suffix}"
        if kind == "gifted_membership":
            return f"{donor} gifted {count} YouTube memberships{suffix}"
        if kind == "resub":
            m_txt = f" for {months} months" if months > 1 else ""
            return f"{donor} resubscribed{m_txt}{suffix}"
        if kind == "membership":
            return f"{donor} joined YouTube membership{suffix}"
        if kind == "sub":
            return f"{donor} subscribed{suffix}"
        return f"{donor} tipped {amount_display}{suffix}"

    async def list_events(self, month: Optional[str] = None) -> list[dict[str, Any]]:
        """List individual earnings ledger rows for a month, newest first."""
        cfg = await self.get_config()
        target_month = normalize_month_key(month, cfg["active_month"]) if month else cfg["active_month"]
        events = await self.db.list_earnings_events(target_month)
        return list(reversed(events))

    async def delete_event(self, row_id: int) -> Optional[dict[str, Any]]:
        """Delete a single earnings event by row ID and broadcast updated totals."""
        deleted = await self.db.delete_earnings_event(int(row_id))
        if deleted is None:
            return None
        cfg = await self.get_config()
        target_month = str(deleted.get("month_key") or cfg["active_month"])
        snap = await self.get_snapshot(target_month)
        if self._on_earnings_update is not None and target_month == cfg["active_month"]:
            await self._on_earnings_update(snap)
        donor = str(deleted.get("donor_name") or "").strip()
        amt = format_cents_usd(int(deleted.get("amount_cents", 0) or 0))
        await self.db.append_audit(
            category="donation",
            source="admin",
            event_type="delete_event",
            platform=str(deleted.get("platform") or ""),
            username=donor,
            summary=f"Deleted earnings #{row_id}: {donor or 'Manual/Anon'} ({deleted.get('kind')}) {amt}",
            payload=deleted,
        )
        return {
            "deleted": deleted,
            "earnings": snap,
            "events": await self.list_events(target_month),
        }

    async def set_progress(
        self,
        total_cents: int,
        *,
        month: Optional[str] = None,
        note: str = "Ad revenue / manual adjustment",
    ) -> dict[str, Any]:
        """Set the month's total goal progress without creating a donor entry.

        Maintains a single anonymous `manual_adjustment` row equal to
        `target_total - sum(recorded non-adjustment donations)`.
        """
        target_total = max(0, int(total_cents))
        cfg = await self.get_config()
        target_month = normalize_month_key(month, cfg["active_month"]) if month else cfg["active_month"]
        events = await self.db.list_earnings_events(target_month)
        recorded_cents = sum(
            int(ev.get("amount_cents", 0) or 0)
            for ev in events
            if str(ev.get("kind") or "").strip().lower() != "manual_adjustment"
        )
        delta = target_total - recorded_cents
        if delta < 0:
            raise ValueError(
                f"Cannot set total ({format_cents_usd(target_total)}) below recorded donations "
                f"({format_cents_usd(recorded_cents)}). Delete individual donations first."
            )
        await self.db.delete_earnings_by_kind(target_month, "manual_adjustment")
        if delta > 0:
            await self.db.insert_earnings_event(
                month_key=target_month,
                platform="manual",
                kind="manual_adjustment",
                donor_name="",
                amount_cents=delta,
                meta={"note": str(note or "Ad revenue / manual adjustment")},
            )
        snap = await self.get_snapshot(target_month)
        if self._on_earnings_update is not None and target_month == cfg["active_month"]:
            await self._on_earnings_update(snap)
        await self.db.append_audit(
            category="donation",
            source="admin",
            event_type="set_progress",
            platform="manual",
            username="",
            summary=(
                f"Set {target_month} goal progress to {format_cents_usd(target_total)} "
                f"(adjustment {format_cents_usd(delta)})"
            ),
            payload={
                "month": target_month,
                "target_total_cents": target_total,
                "recorded_cents": recorded_cents,
                "adjustment_cents": delta,
            },
        )
        return snap

    async def handle_companion_action(self, payload: dict[str, Any]) -> dict[str, Any]:
        """Handle Godot F2 `earnings_action` (`set_goal`, `set_progress`, `add_manual`, `reset_month`)."""
        action = str(payload.get("action") or "").strip().lower()
        if action == "set_goal":
            goal = max(0, int(payload.get("goal_cents", DEFAULT_GOAL_CENTS)))
            return await self.update_config({"goal_cents": goal})
        if action == "set_progress":
            return await self.set_progress(
                int(payload.get("total_cents", 0)),
                month=payload.get("month"),
                note=str(payload.get("note") or "Ad revenue / manual adjustment"),
            )
        if action == "add_manual":
            res = await self.record_donation(
                platform=str(payload.get("platform") or "manual"),
                kind="manual",
                username=str(payload.get("username") or "").strip(),
                amount_cents=int(payload.get("amount_cents", 0)),
                message=str(payload.get("note") or payload.get("message") or ""),
                award_donor_points=False,
                emit_notice=False,
                emit_tts=False,
            )
            return res.get("earnings") or await self.get_snapshot()
        if action == "reset_month":
            cfg = await self.get_config()
            month = normalize_month_key(payload.get("month"), cfg["active_month"])
            await self.db.delete_earnings_month(month)
            snap = await self.get_snapshot(month)
            if self._on_earnings_update is not None:
                await self._on_earnings_update(snap)
            return snap
        raise ValueError(f"Unknown earnings_action: {action!r}")

    async def get_snapshot(self, month: Optional[str] = None) -> dict[str, Any]:
        """Build WIRE_CONTRACT §1.1 `earnings_update` payload."""
        cfg = await self.get_config()
        target_month = normalize_month_key(month, cfg["active_month"]) if month else cfg["active_month"]
        events = await self.db.list_earnings_events(target_month)

        total_cents = 0
        youtube_cents = 0
        twitch_cents = 0
        tiktok_cents = 0
        manual_cents = 0
        donors: dict[str, dict[str, Any]] = {}

        for ev in events:
            c = int(ev.get("amount_cents", 0) or 0)
            plat = str(ev.get("platform") or "manual").strip().lower()
            total_cents += c
            if plat == "youtube":
                youtube_cents += c
            elif plat == "twitch":
                twitch_cents += c
            elif plat == "tiktok":
                tiktok_cents += c
            else:
                manual_cents += c

            name = str(ev.get("donor_name") or "").strip()
            if name:
                dkey = name.lower()
                entry = donors.setdefault(
                    dkey,
                    {
                        "username": name,
                        "total_cents": 0,
                        "youtube_cents": 0,
                        "twitch_cents": 0,
                        "tiktok_cents": 0,
                        "manual_cents": 0,
                        "platform": plat,
                        "events": 0,
                    },
                )
                entry["username"] = name
                entry["total_cents"] += c
                entry["events"] += 1
                if plat == "youtube":
                    entry["youtube_cents"] += c
                elif plat == "twitch":
                    entry["twitch_cents"] += c
                elif plat == "tiktok":
                    entry["tiktok_cents"] += c
                else:
                    entry["manual_cents"] += c

        donors_list = []
        for entry in sorted(donors.values(), key=lambda d: (-int(d["total_cents"]), d["username"].lower())):
            active_plats = [
                p
                for p, amt in (
                    ("youtube", entry["youtube_cents"]),
                    ("twitch", entry["twitch_cents"]),
                    ("tiktok", entry["tiktok_cents"]),
                    ("manual", entry["manual_cents"]),
                )
                if amt > 0
            ]
            if len(active_plats) > 1:
                entry["platform"] = "multi"
            elif active_plats:
                entry["platform"] = active_plats[0]
            donors_list.append(entry)

        return {
            "month": target_month,
            "month_label": format_month_label(target_month),
            "goal_cents": int(cfg["goal_cents"]),
            "total_cents": total_cents,
            "youtube_cents": youtube_cents,
            "twitch_cents": twitch_cents,
            "tiktok_cents": tiktok_cents,
            "manual_cents": manual_cents,
            "donors": donors_list,
        }
